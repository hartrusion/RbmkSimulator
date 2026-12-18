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
package com.hartrusion.rbmksim.pump;

import com.hartrusion.control.SetpointIntegrator;
import com.hartrusion.control.ValveActuatorMonitor;
import com.hartrusion.modeling.automated.PropertyChangeProvider;
import com.hartrusion.modeling.automated.PumpState;
import com.hartrusion.modeling.general.EffortSource;
import com.hartrusion.modeling.heatfluid.HeatLinearValve;
import com.hartrusion.modeling.heatfluid.HeatNode;
import com.hartrusion.modeling.initial.AbstractAC;
import com.hartrusion.modeling.initial.AutomatedConditions;
import com.hartrusion.modeling.initial.PumpAssembly;
import com.hartrusion.mvc.ActionCommand;
import java.beans.PropertyChangeListener;
import java.beans.PropertyChangeSupport;
import java.time.Duration;
import java.time.Instant;
import java.util.function.BooleanSupplier;

/**
 * Represents an assembly of a pump with suction and discharge valves and a
 * thermal model of the pump housing. A working point has to be specified as
 * well as the total head (all in SI units), the assembly will generate a
 * linear characteristic by those values.
 * <p>
 * The class replaces HeatFluidPump of PhxNetMod in the simulator and keeps its
 * elements, element names, state machine and saved states, so that the GUI
 * and the events still match. It is not derived from HeatFluidPump, because
 * its state machine also handles the temperature trip and its thermal
 * parameters are derived from the working point by AbstractThermalPump, which
 * also holds the pump element with the water mass. The flow path is the same
 * as in HeatFluidPump: suction valve, suctionNode, pump element, dischargeNode
 * and discharge valve.
 * <p>
 * It has some methods to allow controlling it and can process events itself.
 * <p>
 * The assembly also features a state machine that controls basic pump controls,
 * it is not allowed to do things that you must not do with such pumps. An over
 * temperature of the pump housing trips the pump and blocks the ready state
 * in the same way as a missing safe-off signal.
 * <p>
 * Rewritten from HeatFluidPump of PhxNetMod with LLM: LLM code generated with
 * Claude Opus 5.5.
 *
 * @author Viktor Alexander Hartung
 */
public class ThermalHeatFluidPump extends AbstractThermalPump implements
        Runnable, PropertyChangeProvider, AutomatedConditions {

    private final HeatLinearValve suctionValve = new HeatLinearValve(false);
    private final HeatLinearValve dischargeValve = new HeatLinearValve(false);
    private final HeatNode suctionNode = new HeatNode();
    private final HeatNode dischargeNode = new HeatNode();

    protected final SetpointIntegrator suctionControl
            = new SetpointIntegrator();
    protected final SetpointIntegrator dischargeControl
            = new SetpointIntegrator();

    private final ValveActuatorMonitor suctionMonitor
            = new ValveActuatorMonitor();
    private final ValveActuatorMonitor dischargeMonitor
            = new ValveActuatorMonitor();

    protected final PropertyChangeSupport pcs = new PropertyChangeSupport(this);

    /**
     * State of the pump as it is shown to the operator. It starts as OFFLINE,
     * which matches state 0 of the state machine, and must never become null,
     * because every change is fired as a property change event and receivers
     * like the MVC controller store the new value in a map that rejects null.
     */
    protected PumpState pumpState = PumpState.OFFLINE;
    protected PumpState oldPumpState = null;

    private double totalHead;

    private boolean ready;
    private Instant stateTime; // for state machine control
    private Instant switchOnTime;

    private boolean safeOff = true;
    private BooleanSupplier safeOffProvider;

    /**
     * Describes the state of the startup (and shutdown) procedure.
     */
    private int state;

    public ThermalHeatFluidPump() {
        suctionValve.connectToVia(pump, suctionNode);
        dischargeValve.connectToVia(pump, dischargeNode);

        suctionControl.setMaxRate(15);
        suctionControl.setUpperLimit(100);
        suctionControl.setLowerLimit(-5.0);
        dischargeControl.setMaxRate(15);
        dischargeControl.setUpperLimit(100);
        dischargeControl.setLowerLimit(-5.0);

        pump.setEffort(0.0);
    }

    /**
     * Initializes the assembly. The thermal parameters of the pump housing are
     * derived from the working point as well.
     *
     * @param totalHead Pressure that will be applied by this pump assembly if
     * it pumps against a closed valve
     * @param workingPressure Pressure that the pump will add in its designed
     * working point
     * @param workingFlow Flow in the design working point.
     *
     */
    public void initCharacteristic(double totalHead,
            double workingPressure, double workingFlow) {
        if (workingPressure >= totalHead) {
            throw new IllegalArgumentException(
                    "totalHead has to be higher than the working pressure.");
        }
        if (workingFlow <= 0.0) {
            throw new IllegalArgumentException(
                    "workingFlow has to be a positive value.");
        }
        if (workingPressure <= 0.0) {
            throw new IllegalArgumentException(
                    "workingPressure has to be a positive value.");
        }

        this.totalHead = totalHead;
        double flowResistance = (totalHead - workingPressure) / workingFlow;
        suctionValve.setResistanceFullOpen(flowResistance * 0.5);
        dischargeValve.setResistanceFullOpen(flowResistance * 0.5);
        initThermalCharacteristic(workingPressure, workingFlow);
    }

    public void initName(String name) {
        this.name = name;
        suctionValve.setName(name + "SuctionValve");
        pump.setName(name + "Pump");
        dischargeValve.setName(name + "DischargeValve");
        suctionNode.setName(name + "SuctionNode");
        dischargeNode.setName(name + "DischargeNode");
        suctionMonitor.setName(name + "SuctionValve");
        dischargeMonitor.setName(name + "DischargeValve");
        initThermalName();
    }

    public void setInitialCondition(boolean pumpActive, boolean suctionOpen,
            boolean dischargeOpen) {
        if (dischargeOpen) {
            dischargeControl.forceOutputValue(105);
        }
        if (suctionOpen) {
            suctionControl.forceOutputValue(105);
        }
        if (pumpActive) {
            pumpState = PumpState.RUNNING;
        } else {
            pumpState = PumpState.OFFLINE;
        }
        if (pumpActive) {
            pump.setEffort(totalHead);
        } else {
            pump.setEffort(0);
        }
        if (pumpActive && suctionOpen && dischargeOpen) {
            state = 5;
        }
    }

    @Override
    public void registerSignalListener(PropertyChangeListener signalListener) {
        pcs.addPropertyChangeListener(signalListener);
        suctionMonitor.addPropertyChangeListener(signalListener);
        dischargeMonitor.addPropertyChangeListener(signalListener);
    }

    @Override
    public void run() {
        if (safeOffProvider != null) {
            safeOff = safeOffProvider.getAsBoolean();
        }
        updateTemperatureTrip();

        suctionControl.run();
        dischargeControl.run();

        suctionValve.setOpening(suctionControl.getOutput());

        if (pumpState == PumpState.RUNNING) {
            dischargeValve.setOpening(dischargeControl.getOutput());
        } else {
            // Such pumps always have a check valve. As we can not simulate or
            // calculate a check valve, just set this valve to closed to
            // mimic such a behaviour.
            dischargeValve.setOpening(0.0);
        }

        suctionMonitor.setInput(suctionControl.getOutput());
        dischargeMonitor.setInput(dischargeControl.getOutput());

        suctionMonitor.run();
        dischargeMonitor.run();

        // Fire changes in pump state
        if (pumpState != oldPumpState) {
            pcs.firePropertyChange(pump.toString() + "_State",
                    oldPumpState, pumpState);
        }
        oldPumpState = pumpState;

        // get current time
        Instant now = Instant.now();

        // An over temperature blocks the pump like a missing safe-off signal.
        if (!safeOff || temperatureTripped) {
            ready = false;
        } else if (switchOnTime == null) {
            ready = suctionControl.getOutput() >= 95
                    && dischargeControl.getOutput() <= 1.0;
        } else {
            // if there is a switch-on-time recorded, some time must pass as
            // its not allowed to turn on the pump immediately.
            ready = suctionControl.getOutput() >= 95
                    && dischargeControl.getOutput() <= 1.0
                    && Duration.between(switchOnTime, now).toMillis() >= 30000;
        }

        switch (state) {
            case 0: // inactive
                if (ready) {
                    state = 1;
                    stateTime = Instant.now();
                }
                break;
            case 1: // ready time delay
                if (Duration.between(stateTime, now).toMillis() >= 1500) {
                    pumpState = PumpState.READY;
                    state = 2;
                }
            case 2: // Pump ready to be switched on
                if (!ready) { // no more ready state
                    state = 0;
                    pumpState = PumpState.OFFLINE;
                }
                break;
            case 3: // Start the startup phase after short delay
                if (Duration.between(stateTime, now).toMillis() >= 800) {
                    stateTime = Instant.now();
                    pumpState = PumpState.STARTUP;
                    state = 4;
                } else if (!ready) { // abort
                    state = 0;
                    pumpState = PumpState.OFFLINE;
                }
                break;
            case 4: // Startup phase
                if (Duration.between(stateTime, now).toMillis() >= 3000) {
                    stateTime = Instant.now();
                    state = 5;
                    // Remember this time for restart lock time
                    switchOnTime = Instant.now();
                    // Switch on:
                    pumpState = PumpState.RUNNING;
                    pump.setEffort(totalHead);
                } else if (!ready) { // abort
                    state = 0;
                    pumpState = PumpState.OFFLINE;
                }
                break;
            case 5: // Pump is running
                if (!safeOff) { // safety failure
                    state = 0;
                    pumpState = PumpState.OFFLINE;
                    operateCloseSuctionValve();
                    operateCloseDischargeValve();
                } else if (temperatureTripped) {
                    // Over temperature only stops the pump, the valves stay
                    // in their position.
                    operateStopPump();
                } else if (suctionControl.getOutput() < 5.0) {
                    // closing of suction valve will shut off the pump
                    state = 0;
                    pumpState = PumpState.OFFLINE;
                }
                break;
        }

        updateMotorWasteHeat(pumpState == PumpState.RUNNING);
    }

    /**
     * Allows processing received events by the class itself. The Property name
     * must begin with the same name as this classes elements, which was
     * initialized with the initName function call.
     *
     * @param ac
     * @return true if event was processed by this instance.
     */
    public boolean handleAction(ActionCommand ac) {
        if (!ac.getPropertyName().startsWith(name)) {
            return false;
        } else if (ac.getPropertyName().equals(suctionValve.toString())) {
            if ((boolean) ac.getValue()) {
                operateOpenSuctionValve();
            } else {
                operateCloseSuctionValve();
            }
            return true;
        } else if (ac.getPropertyName().equals(pump.toString())) {
            if ((boolean) ac.getValue()) {
                operateStartPump();
            } else {
                operateStopPump();
            }
            return true;
        } else if (ac.getPropertyName().equals(dischargeValve.toString())) {
            if ((boolean) ac.getValue()) {
                operateOpenDischargeValve();
            } else {
                operateCloseDischargeValve();
            }
            return true;
        }
        return false;
    }

    public void operateOpenSuctionValve() {
        suctionControl.setInputMax();
    }

    public void operateCloseSuctionValve() {
        suctionControl.setInputMin();
    }

    public void operateOpenDischargeValve() {
        dischargeControl.setInputMax();
    }

    public void operateCloseDischargeValve() {
        dischargeControl.setInputMin();
    }

    public void operateStartPump() {
        if (state == 2 && dischargeControl.getOutput() <= 1.0) {
            state = 3; // switch state machine
            stateTime = Instant.now();
        }
    }

    public void operateStopPump() {
        state = 0;
        pumpState = PumpState.OFFLINE;
        pump.setEffort(0.0);
    }

    /**
     * Access to the effort source that represents the pump. Its effort is the
     * head that this assembly applies in the current cycle, which is zero
     * after the pump was stopped by the operator.
     * <p>
     * LLM code generated with Claude Opus 5.5.
     *
     * @return Effort source between suction and discharge valve
     */
    public EffortSource getPumpEffortSource() {
        return pump;
    }

    public HeatLinearValve getSuctionValve() {
        return suctionValve;
    }

    public HeatLinearValve getDischargeValve() {
        return dischargeValve;
    }

    /**
     * Get the pumps current state if it is pumping or not.
     *
     * @return true, if pump is running and discharge is not closed.
     */
    public boolean isPumpInOperation() {
        return state == 5 && dischargeControl.getOutput() > 1.0;
    }

    /**
     * Adds an external provider which defines criteria for safe off of this
     * pump assembly. This can be used with an anonymous class or lambda.
     *
     * @param safeOffProvider a BooleanSupplier which returns FALSE for OFF
     */
    public void addSafeOffProvider(BooleanSupplier safeOffProvider) {
        this.safeOffProvider = safeOffProvider;
    }

    public boolean isSafeOff() {
        return safeOff;
    }

    public void setSafeOff(boolean safeOff) {
        if (safeOffProvider != null) {
            throw new IllegalArgumentException("A safeOffProvider is set, "
                    + "using this method makes no sense.");
        }
        this.safeOff = safeOff;
    }

    @Override
    public String toString() {
        return name;
    }

    @Override
    public AbstractAC getState() {
        PumpAssembly pa = new PumpAssembly();
        pa.setObjectName(name);
        pa.setSuctionValvePosition(suctionControl.getOutput());
        pa.setSuctionValveTarget(suctionControl.getInput());
        pa.setDischargeValvePosition(dischargeControl.getOutput());
        pa.setDischargeValveTarget(dischargeControl.getInput());
        pa.setPumpState(pumpState);
        // export as diff time, if times are available
        if (stateTime != null) {
            pa.setStateTime(Duration.between(stateTime, Instant.now()));
        } else {
            pa.setStateTime(null);
        }
        if (switchOnTime != null) {
            pa.setSwitchOnTime(Duration.between(switchOnTime, Instant.now()));
        } else {
            pa.setSwitchOnTime(null);
        }
        return pa;
    }

    @Override
    public void setAutomationCondition(AbstractAC ac) {
        PumpAssembly pa = (PumpAssembly) ac;
        suctionControl.setInput(pa.getSuctionValveTarget());
        suctionControl.forceOutputValue(pa.getSuctionValveTarget());
        dischargeControl.setInput(pa.getDischargeValveTarget());
        dischargeControl.forceOutputValue(pa.getDischargeValveTarget());
        pumpState = pa.getPumpState();
        if (pumpState == null) {
            // Pumps that were never operated had no state before it was
            // initialized with OFFLINE, so older save games contain null
            // for them, which has the meaning of OFFLINE.
            pumpState = PumpState.OFFLINE;
        }
        if (pumpState.equals(PumpState.RUNNING)) {
            pump.setEffort(totalHead);
            state = 5;
        } else {
            pump.setEffort(0.0);
            if (pumpState.equals(PumpState.STARTUP)) {
                state = 4;
            } else if (pumpState.equals(PumpState.READY)) {
                state = 2;
            } else {
                state = 0;
            }
        }
        // apply diff times, if times are available
        if (pa.getStateTime() != null) {
            stateTime = Instant.now().minus(pa.getStateTime());
        }
        if (pa.getSwitchOnTime() != null) {
            switchOnTime = Instant.now().minus(pa.getSwitchOnTime());
        } else {
            // The pump was not switched on in the loaded state, so no
            // restart lock of a previously loaded state may remain.
            switchOnTime = null;
        }
    }
}
