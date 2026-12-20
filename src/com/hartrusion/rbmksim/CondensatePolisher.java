/*
 * Copyright (C) 2026 Viktor Alexander Hartung
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */
package com.hartrusion.rbmksim;

import com.hartrusion.control.AutomationRunner;
import com.hartrusion.modeling.automated.DummyValve;
import com.hartrusion.modeling.automated.HeatValve;
import com.hartrusion.modeling.heatfluid.HeatNode;
import com.hartrusion.modeling.heatfluid.HeatVolumizedFlowResistance;
import com.hartrusion.modeling.initial.AbstractAC;
import com.hartrusion.modeling.material.MaterialFraction;
import com.hartrusion.modeling.material.MaterialLayer;
import com.hartrusion.mvc.ActionCommand;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * One line of the condensate polishing, which cleans the condensate between
 * the main ejectors and the booster pumps. ThermalLayout holds two instances,
 * which are the two parallel lines of the plant.
 *
 * <p>
 * The condensate passes a mechanical filter, a mixed bed filter with the ion
 * exchange resin and a resin trap. The model has only one element with the
 * mass and the flow resistance of all three vessels, which lies between the
 * intake and the outlet valve:
 *
 * <pre>
 *   o---[intakeValve]---o---XXXXXXXX---o---[outletValve]---o
 * common            intakeNode     outletNode           common
 * intake valve              filterLine            outlet valve
 * </pre>
 *
 * <p>
 * The two outer nodes belong to ThermalLayout and are handed over with
 * connectIntakeToNode and connectOutletToNode, where they connect both lines
 * with the two common valves of the polishing. A line that is not connected
 * does not take part in the simulation, so that only its valve positions are
 * calculated.
 *
 * <p>
 * The line removes the ions of the WaterChemistry from the condensate, for
 * which initFiltration has to be called after the materials were added. The
 * ions are removed in the intake valve, which has no mass. If the filter line
 * removed them, its whole content of 20 t would be cleaned at once and not
 * only the water that flows in. The gas is not removed, because dissolved
 * oxygen and nitrogen pass an ion exchanger. The resin is never exhausted, so
 * that the line can stay in service for an unlimited time without a
 * regeneration.
 *
 * <p>
 * The other valves of the line are only needed for the regeneration, which is
 * a step sequence with fixed times that opens two valves in each step. Wash
 * water, resin and nitrogen do not exist in the model, so those valves are
 * dummy valves that only have a position for the mnemonic display. The label
 * of each valve in MnemonicPolishing.svg is mentioned at its declaration,
 * where the second line uses the same labels with the suffix "-2".
 *
 * <p>
 * LLM code generated with Claude Opus 5.5
 *
 * @author Viktor Alexander Hartung
 */
public class CondensatePolisher extends Subsystem implements Runnable {

    /**
     * Calculation cycles per second, the MainLoop runs every 100 ms.
     */
    private static final int CYCLES_PER_SECOND = 10;

    /**
     * Number of transfer units of the resin for ions at the nominal flow. As
     * in a heat exchanger, the part of the ions that remains in the water is
     * exp(-NTU), which is 3 % at the nominal flow.
     */
    private static final double IONS_TRANSFER_UNITS = 3.5;

    /**
     * Flow in kg/s for which IONS_TRANSFER_UNITS is valid, which is the whole
     * condensate at full load. The water stays longer in the resin with a
     * lower flow, so that more ions are removed.
     */
    private static final double NOMINAL_FLOW = 914.0;

    /**
     * Steps of the regeneration in the order in which they are performed. The
     * last step is followed by IDLE again. The spent resin is not regenerated
     * in the mixed bed filter, it is replaced by a charge of fresh resin.
     */
    private enum RegenerationStep {
        /**
         * No regeneration is active and the line can be put into service.
         */
        IDLE(0),
        /**
         * Wash water flows upwards through the mechanical filter and carries
         * the retained particles into the waste water.
         */
        BACKWASH(120),
        /**
         * Water from below flushes the spent resin out of the mixed bed.
         */
        RESIN_DISCHARGE(240),
        /**
         * Fresh resin is flushed into the mixed bed, while the transport water
         * leaves through the resin trap.
         */
        RESIN_FILL(180),
        /**
         * Nitrogen from below mixes cation and anion resin, which have
         * separated during the filling because of their different density.
         */
        MIXING(120),
        /**
         * The vessel is filled up with water slowly, as the resins would
         * separate again otherwise.
         */
        WATER_FILL(60),
        /**
         * Water flows downwards through the resin into the waste water until
         * the resin is clean.
         */
        RINSING(180);

        /**
         * Duration of the step in seconds, including the valve movements.
         */
        private final int duration;

        RegenerationStep(int duration) {
            this.duration = duration;
        }
    }

    private final HeatValve intakeValve = new HeatValve(); // V1
    private final HeatNode intakeNode = new HeatNode();
    private final HeatVolumizedFlowResistance filterLine
            = new HeatVolumizedFlowResistance();
    private final HeatNode outletNode = new HeatNode();
    private final HeatValve outletValve = new HeatValve(); // V2

    /**
     * Removal of the ions, which acts on the water that flows through the
     * intake valve.
     */
    private MaterialFraction ionsRemoval;

    /**
     * Name under which the positions of all valves of this line are saved.
     */
    private final String runnerName;

    /**
     * Property name of the action that starts the regeneration of this line.
     */
    private final String regenerateActionName;

    /**
     * V3, leads water between mechanical filter and mixed bed filter. It
     * supplies the backwash of the mechanical filter upwards as well as the
     * filling and rinsing of the mixed bed filter downwards.
     */
    private final DummyValve washWaterValve = new DummyValve();

    /**
     * V4, leads the water of the backwash from the inlet of the mechanical
     * filter into the waste water.
     */
    private final DummyValve backwashDrainValve = new DummyValve();

    /**
     * V5, leads water from below into the mixed bed filter to flush the resin
     * out.
     */
    private final DummyValve resinFlushValve = new DummyValve();

    private final DummyValve resinDischargeValve = new DummyValve(); // V6
    private final DummyValve resinFillValve = new DummyValve(); // V7
    private final DummyValve nitrogenValve = new DummyValve(); // V8

    /**
     * V9, lets nitrogen and air escape from the top of the mixed bed filter.
     */
    private final DummyValve ventValve = new DummyValve();

    /**
     * V10, leads water behind the resin trap into the waste water, so that no
     * resin can be lost with it.
     */
    private final DummyValve drainValve = new DummyValve();

    /**
     * All valves that are operated by the regeneration sequence.
     */
    private final List<DummyValve> regenerationValves = List.of(
            washWaterValve, backwashDrainValve, resinFlushValve,
            resinDischargeValve, resinFillValve, nitrogenValve, ventValve,
            drainValve);

    /**
     * Valves that are open during each step, all others are closed.
     */
    private final Map<RegenerationStep, List<DummyValve>> openValves
            = new EnumMap<>(RegenerationStep.class);

    private RegenerationStep step = RegenerationStep.IDLE;

    /**
     * Cycles until the current step of the regeneration ends.
     */
    private int remainingCycles;

    private final AutomationRunner runner = new AutomationRunner();

    /**
     * Creates all elements of the line and the connections between them.
     *
     * @param lineNumber Number of the line, 1 or 2. It is part of the names of
     * all elements, as in "Polisher1#IntakeValve".
     */
    public CondensatePolisher(int lineNumber) {
        String prefix = "Polisher" + lineNumber + "#";
        runnerName = "condensatePolisher" + lineNumber;
        regenerateActionName = prefix + "Regenerate";

        intakeValve.initName(prefix + "IntakeValve");
        intakeNode.setName(prefix + "IntakeNode");
        filterLine.setName(prefix + "FilterLine");
        outletNode.setName(prefix + "OutletNode");
        outletValve.initName(prefix + "OutletValve");
        washWaterValve.initName(prefix + "WashWaterValve");
        backwashDrainValve.initName(prefix + "BackwashDrainValve");
        resinFlushValve.initName(prefix + "ResinFlushValve");
        resinDischargeValve.initName(prefix + "ResinDischargeValve");
        resinFillValve.initName(prefix + "ResinFillValve");
        nitrogenValve.initName(prefix + "NitrogenValve");
        ventValve.initName(prefix + "VentValve");
        drainValve.initName(prefix + "DrainValve");

        filterLine.connectBetween(intakeNode, outletNode);

        // Together with the two common valves of 25 each, the path through one
        // line has 350 Pa s/kg, which are 3.2 bar at 914 kg/s.
        intakeValve.initCharacteristicSimple(50);
        filterLine.setResistanceParameter(200);
        filterLine.setMass(20000);
        filterLine.getHeatHandler().setInitialTemperature(273.15 + 20.0);
        outletValve.initCharacteristicSimple(50);

        openValves.put(RegenerationStep.IDLE, List.of());
        openValves.put(RegenerationStep.BACKWASH,
                List.of(washWaterValve, backwashDrainValve));
        openValves.put(RegenerationStep.RESIN_DISCHARGE,
                List.of(resinFlushValve, resinDischargeValve));
        openValves.put(RegenerationStep.RESIN_FILL,
                List.of(resinFillValve, drainValve));
        openValves.put(RegenerationStep.MIXING,
                List.of(nitrogenValve, ventValve));
        openValves.put(RegenerationStep.WATER_FILL,
                List.of(washWaterValve, ventValve));
        openValves.put(RegenerationStep.RINSING,
                List.of(washWaterValve, drainValve));

        // Resin and wash water must not get into the condensate.
        intakeValve.addSafeClosedProvider(
                () -> step == RegenerationStep.IDLE);
        outletValve.addSafeClosedProvider(
                () -> step == RegenerationStep.IDLE);

        runner.submit(intakeValve);
        runner.submit(outletValve);
        for (DummyValve valve : regenerationValves) {
            runner.submit(valve);
        }
    }

    /**
     * Makes the valves send their positions. Has to be called after the
     * controller and the parameter output were registered.
     */
    public void init() {
        runner.setParameterHandler(outputValues);
        runner.setSignalListener(controller);
    }

    /**
     * Connects the intake valve to the node from which the line takes the
     * condensate.
     *
     * @param node Node in flow direction behind the common intake valve
     */
    public void connectIntakeToNode(HeatNode node) {
        intakeValve.getValveElement().connectBetween(node, intakeNode);
    }

    /**
     * Connects the outlet valve to the node to which the line returns the
     * clean condensate.
     *
     * @param node Node in flow direction in front of the common outlet valve
     */
    public void connectOutletToNode(HeatNode node) {
        outletValve.getValveElement().connectBetween(outletNode, node);
    }

    /**
     * Opens both valves of the line before the simulation starts, so that the
     * line is in service from the beginning.
     */
    public void initInService() {
        intakeValve.initOpening(100);
        outletValve.initOpening(100);
    }

    /**
     * Lets the line remove ions. Must only be called for a connected line and
     * after the materials were added to the network.
     */
    public void initFiltration() {
        ionsRemoval = MaterialLayer.addFraction(
                intakeValve.getValveElement(), "ions");
    }

    /**
     * Sets the efficiency of the line from the flow of the current cycle.
     * Called from the thermal layout in each cycle after the network was
     * solved and only for a line with initFiltration. Without any flow, the
     * efficiency gets 1.0, which has no effect.
     */
    public void updateFiltration() {
        double flow = Math.abs(intakeValve.getValveElement().getFlow());
        ionsRemoval.setFraction(1.0 - Math.exp(
                -IONS_TRANSFER_UNITS * NOMINAL_FLOW / flow));
    }

    /**
     * Returns the conductivity of the water in the line, which is also the
     * conductivity at its outlet.
     *
     * @return Conductivity in µS/cm
     */
    public double getConductivity() {
        return WaterChemistry.getConductivity(filterLine);
    }

    @Override
    public void run() {
        if (step != RegenerationStep.IDLE) {
            remainingCycles--;
            if (remainingCycles <= 0) {
                RegenerationStep[] steps = RegenerationStep.values();
                enterStep(steps[(step.ordinal() + 1) % steps.length]);
            }
        }
        operateRegenerationValves();
        runner.invokeAll();
    }

    private void enterStep(RegenerationStep nextStep) {
        step = nextStep;
        remainingCycles = nextStep.duration * CYCLES_PER_SECOND;
    }

    /**
     * Moves the valves to the positions of the current step. The valves of the
     * step do not open before all others are closed, because two steps that
     * overlap would connect paths which must stay separated, like the resin
     * inlet and the resin outlet.
     */
    private void operateRegenerationValves() {
        List<DummyValve> valvesToOpen = openValves.get(step);
        boolean othersClosed = true;
        for (DummyValve valve : regenerationValves) {
            if (!valvesToOpen.contains(valve)) {
                valve.operateCloseValve();
                othersClosed = othersClosed && valve.getOpening() <= 0;
            }
        }
        if (othersClosed) {
            for (DummyValve valve : valvesToOpen) {
                valve.operateOpenValve();
            }
        }
    }

    /**
     * Starts the regeneration, which then runs through all steps on its own.
     * The call has no effect while a regeneration is active or as long as one
     * of the valves of the line is not closed.
     */
    public void startRegeneration() {
        if (step != RegenerationStep.IDLE || intakeValve.getOpening() > 0
                || outletValve.getOpening() > 0) {
            return;
        }
        for (DummyValve valve : regenerationValves) {
            if (valve.getOpening() > 0) {
                return;
            }
        }
        enterStep(RegenerationStep.BACKWASH);
    }

    @Override
    public void updateNotification(String propertyName) {

    }

    @Override
    public void handleAction(ActionCommand ac) {
        intakeValve.handleAction(ac);
        outletValve.handleAction(ac);
        if (ac.getPropertyName().equals(regenerateActionName)) {
            startRegeneration();
        }
    }

    @Override
    public void saveTo(SaveGame save) {
        save.addRunnerState(runnerName, runner.getCurrentAutomationCondition());
    }

    @Override
    public void load(SaveGame save) {
        List<AbstractAC> states = save.getRunnerState(runnerName);
        // Save games from before the polishing existed do not contain the
        // line, which then keeps its current valve positions.
        if (states != null) {
            runner.setRunnablesAutomationCondition(states);
        }
        // The regeneration is not part of the save game.
        step = RegenerationStep.IDLE;
    }
}
