/*
 * Copyright (C) 2025 Viktor Alexander Hartung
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

import com.hartrusion.alarm.AlarmAction;
import com.hartrusion.alarm.AlarmState;
import com.hartrusion.alarm.AlarmUpdater;
import com.hartrusion.alarm.ValueAlarmMonitor;
import com.hartrusion.control.AutomationRunner;
import com.hartrusion.control.ControlCommand;
import com.hartrusion.control.Integrator;
import com.hartrusion.control.PIControl;
import com.hartrusion.control.Setpoint;
import com.hartrusion.control.TwoPointControl;
import com.hartrusion.control.ValveState;
import com.hartrusion.modeling.PhysicalDomain;
import com.hartrusion.modeling.automated.DummyValve;
import com.hartrusion.modeling.automated.HeatValve;
import com.hartrusion.modeling.automated.HeatValveControlled;
import com.hartrusion.modeling.automated.PumpState;
import com.hartrusion.modeling.general.EffortSource;
import com.hartrusion.modeling.general.GeneralNode;
import com.hartrusion.modeling.general.LinearDissipator;
import com.hartrusion.modeling.general.OpenOrigin;
import com.hartrusion.modeling.general.SelfCapacitance;
import com.hartrusion.modeling.heatfluid.HeatFlowSource;
import com.hartrusion.modeling.heatfluid.HeatFluidTank;
import com.hartrusion.modeling.heatfluid.HeatNode;
import com.hartrusion.modeling.heatfluid.HeatOrigin;
import com.hartrusion.modeling.heatfluid.HeatSimpleFlowResistance;
import com.hartrusion.modeling.heatfluid.HeatThermalExchanger;
import com.hartrusion.modeling.heatfluid.HeatVolumizedFlowResistance;
import com.hartrusion.modeling.initial.AbstractAC;
import com.hartrusion.modeling.initial.PumpAssembly;
import com.hartrusion.modeling.initial.ValveControlled;
import com.hartrusion.modeling.initial.ValveManual;
import com.hartrusion.modeling.solvers.DomainAnalogySolver;
import com.hartrusion.mvc.ActionCommand;
import com.hartrusion.rbmksim.pump.AbstractThermalPump;
import com.hartrusion.rbmksim.pump.ThermalHeatFluidPump;
import com.hartrusion.rbmksim.pump.ThermalHeatFluidPumpSimple;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyChangeListener;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Replacement model of the plant which runs instead of ThermalLayout and
 * ReactorCore after the reactor has exploded. The explosion ends the game, but
 * a few systems outside of the reactor building remain intact and can still be
 * operated with the same panels and mnemonics as before, while everything that
 * was connected to the reactor, the steam drums or the steam lines no longer
 * works.
 *
 * <p>
 * The model contains the following remaining systems as a small network of its
 * own: the four main cooling water pumps with the condenser cooling path, the
 * leaking cooling water of the blowdown aftercooler, the hotwell with the
 * hotwell and booster pumps, the condensate path into the two deaerator tanks,
 * the cold condensate storage with its pumps and the hotwell fill and drain
 * valves, the pressure suppression pool, and the spare feedwater pump 3 with
 * its suction valves from both deaerators and its two valves into the ECCS
 * lines. The leaking cooling water flows over the hot debris of the destroyed
 * reactor before it reaches the pool, which is modeled by a heat exchanger
 * that is connected to a temperature of 500 °C through a thermal resistance.
 * Feed pump 3 can still pump the water of the deaerators into the ECCS lines
 * in an attempt to cool the core, but as the core does not exist anymore, the
 * feed valves at the end of these lines lead the water directly into the
 * pool. As there is no more steam, the main ejectors keep only their
 * condensate side with the valves into and out of each ejector and the ejector
 * bypass, while the heat exchangers are replaced by flow resistances with
 * masses. The preheaters are replaced by a flow resistance with mass as well,
 * and the condenser vacuum is lost within one minute. The rotor and stator temperatures of the
 * turbine cool down towards the environment with a copy of the thermal model
 * of the turbine, because the original thermal model is part of the network of
 * ThermalLayout which is no longer solved. The turbine itself with its rotor
 * speed, lube oil and turning gear keeps running in the Turbine class, which
 * gets no more shaft power, so that it coasts down.
 *
 * <p>
 * All definitions such as pump characteristics, valve resistances, controller
 * parameters and parameter names are duplicated from ThermalLayout on purpose,
 * so that neither ThermalLayout nor any other class has to know about the
 * explosion. The model is created by MainLoop at the moment of the explosion,
 * and it is initialized with a snapshot that ThermalLayout writes into a
 * SaveGame object at that moment. Elements of the same class and with the same
 * name as in ThermalLayout, which are mostly pumps, valves and setpoints, get
 * their state from that snapshot by matching the names. Elements that replace
 * an element of a different class get names with the prefix PostExplosion#,
 * so that no initial condition of a different class is applied to them, and
 * they are initialized from the measured values in the value handler instead.
 *
 * <p>
 * Pumps and valves of ThermalLayout which do not exist in this model are shown
 * as switched off and closed on the GUI. Their state is taken from the
 * automation conditions of the snapshot, so no list of those elements has to
 * be maintained here. Values of the dropped systems are written once: flows
 * and pressures are set to zero, while temperatures keep their last value
 * because the value handler keeps sending the last written value.
 *
 * <p>
 * MainLoop has to call run() of this model after run() of the Turbine, because
 * this model overwrites the frozen turbine temperatures and expansions which
 * the Turbine still writes into the shared value handler. As the pumps and
 * valves send their states to the GUI only on change, this model remembers
 * which states were shown before it changed them, so that
 * restoreFrozenDisplayStates() can show them again before ThermalLayout
 * continues after loading a save game.
 *
 * <p>
 * LLM code generated with Claude Opus 5.5.
 *
 * @author Viktor Alexander Hartung
 */
public class PostExplosionModel extends Subsystem implements Runnable {

    /**
     * Name of the automation runner of ThermalLayout in the save game, which
     * holds the states of all its pumps, valves and setpoints.
     */
    private static final String THERMAL_LAYOUT_RUNNER = "thermalLayout";

    /**
     * Name of the solver of ThermalLayout in the save game, which holds the
     * initial conditions of all its network elements.
     */
    private static final String THERMAL_LAYOUT_SOLVER
            = "ThermalLayoutMainSolver";

    /**
     * Factor that converts the effort of a HeatFluidTank, which is the
     * hydrostatic pressure in Pa, into a fill height in meters.
     */
    private static final double TANK_PRESSURE_TO_METERS = 1.0224e-4;

    /**
     * Density of water which is used to convert the measured levels of the
     * replaced vessels into masses, in kg/m³. It matches the factor of
     * TANK_PRESSURE_TO_METERS.
     */
    private static final double WATER_DENSITY = 997.0;

    private static final double HOTWELL_BASE_AREA = 60.0;
    private static final double DEAERATOR_BASE_AREA = 40.0;
    private static final double POOL_BASE_AREA = 400.0;
    private static final double MAKEUP_STORAGE_BASE_AREA = 100.0;

    /**
     * Temperature of the debris of the destroyed reactor in K, over which the
     * leaking cooling water and the drained deaerator water flow into the
     * pressure suppression pool.
     */
    private static final double DEBRIS_TEMPERATURE = 273.15 + 500.0;

    /**
     * Level in cm of the deaerator from which feed pump 3 takes its suction,
     * below which the two-point control closes the valves from feed pump 3 to
     * the ECCS lines, so that the deaerator is not drained completely.
     */
    private static final double FP_FILL_VALVE_CLOSE_LEVEL = 30.0;

    /**
     * Level in cm of the deaerator from which feed pump 3 takes its suction,
     * above which the two-point control opens the valves from feed pump 3 to
     * the ECCS lines again.
     */
    private static final double FP_FILL_VALVE_OPEN_LEVEL = 80.0;

    /**
     * Level in cm of the deaerator from which feed pump 3 takes its suction,
     * below which the pump is switched off, which is the MIN2 alarm limit of
     * the deaerator levels in ThermalLayout.
     */
    private static final double FEED_PUMP_3_OFF_LEVEL = 10.0;

    // <editor-fold defaultstate="collapsed" desc="Model elements declaration">
    private final HeatOrigin coolantOrigin;
    private final HeatNode coolantOriginNode;
    private final ThermalHeatFluidPumpSimple[] coolantMainPumps
            = new ThermalHeatFluidPumpSimple[4];
    private final HeatNode coolantMainNode;
    private final HeatVolumizedFlowResistance condenserCoolantPath;
    private final HeatOrigin coolantSink;
    private final HeatNode coolantSinkNode;

    /**
     * The destroyed blowdown aftercooler, through which cooling water leaks
     * from the main cooling water node towards the debris and the pool.
     */
    private final HeatSimpleFlowResistance aftercoolerLeak;
    private final HeatNode debrisHeaterInNode;
    private final HeatThermalExchanger debrisHeater;
    private final GeneralNode debrisHeaterThermalNode;
    private final LinearDissipator debrisThermalResistance;
    private final GeneralNode debrisNode;
    private final EffortSource debrisTemperature;
    private final GeneralNode debrisZeroNode;
    private final OpenOrigin debrisOrigin;
    private final HeatNode poolInNode;
    private final HeatFluidTank pool;

    private final HeatFluidTank hotwell;

    /**
     * Inlet of the hotwell for the minimum flow return and the fill valve. It
     * is separate from hotwellNode, from which the hotwell pumps take their
     * suction, because water that returns into the suction node would flow
     * straight back into the pumps without mixing with the content of the
     * hotwell, so that the waste heat of the pumps would stay in that
     * circulation until they trip by over temperature.
     */
    private final HeatNode hotwellInNode;
    private final HeatNode hotwellNode;
    private final ThermalHeatFluidPump[] condensationHotwellPump
            = new ThermalHeatFluidPump[3];
    private final HeatNode condensationPumpOut;
    private final HeatValve condensationMinFlowValve;

    // Condensate side of the three main ejectors, which the condensate can
    // pass between the hotwell pumps and the booster pumps, or the ejector
    // bypass. The ejectors get no more steam, so each heat exchanger is
    // replaced by the flow resistance with mass that follows it in
    // ThermalLayout, which keeps its name there.
    private final HeatValve[] ejectorMainFlowIn = new HeatValve[3];
    private final HeatNode[] ejectorMainCondensateIn = new HeatNode[3];
    private final HeatVolumizedFlowResistance[] ejectorMainFlowResistance
            = new HeatVolumizedFlowResistance[3];
    private final HeatNode[] ejectorMainFlowResistanceNode = new HeatNode[3];
    private final HeatValve[] ejectorMainFlowOut = new HeatValve[3];
    private final HeatValve ejectorMainBypass;
    private final HeatNode condensationBoosterPumpIn;
    private final ThermalHeatFluidPump[] condensationCondensatePump
            = new ThermalHeatFluidPump[3];
    private final HeatValve condensationBoosterBypass;
    private final HeatNode preheaterCondensateIn;

    /**
     * Replaces the three low pressure preheaters, which get no more steam
     * from the turbine and therefore do not heat the condensate anymore.
     */
    private final HeatVolumizedFlowResistance preheaterReplacement;
    private final HeatNode preheaterCondensateOut;
    private final HeatValveControlled[] condensationValveToDA
            = new HeatValveControlled[2];
    private final HeatFluidTank[] deaerator = new HeatFluidTank[2];
    private final HeatNode[] deaeratorNode = new HeatNode[2];

    /**
     * Vents of the deaerators, which lead into the main condenser in
     * ThermalLayout. Neither the deaerators nor the hotwell have any steam or
     * gas pressure left in this model, so a vent would carry no flow, and the
     * vents are valves without a network element which can still be operated.
     */
    private final DummyValve[] deaeratorVent = new DummyValve[2];

    // Feed pump 3 takes its suction from one or both deaerators and is the
    // only pump of the feedwater system that is left. Its valves into the
    // feedwater collectors no longer exist, but its valves into the third
    // line of each ECCS side still work.
    private final HeatValve[] feedwaterSparePumpInValve = new HeatValve[2];
    private final HeatNode feedwaterSparePumpIn;
    private final ThermalHeatFluidPump feedwaterPump3;
    private final HeatNode feedwaterSparePumpOut;
    private final HeatValveControlled[] eccsFPFillValve
            = new HeatValveControlled[2];
    private final HeatNode[] eccsFeedIn = new HeatNode[2];

    /**
     * Feed valves of the third ECCS line of each side, ECCS13#FeedValve and
     * ECCS23#FeedValve, which keep the position that they had in ThermalLayout
     * at the moment of the explosion. The ECCS panel cannot operate them
     * anymore, they can only be opened with a menu entry, which represents
     * someone who opens them by hand in the reactor building. As the core
     * does not exist anymore, the water flows from there directly into the
     * pressure suppression pool. The feedwater is warm already, so it does
     * not pass the debris heater.
     */
    private final HeatValve[] eccsFeedValve = new HeatValve[2];

    private final HeatFluidTank makeupStorage;
    private final HeatNode makeupStorageNode;
    private final ThermalHeatFluidPump[] makeupPumps
            = new ThermalHeatFluidPump[2];
    private final HeatNode makeupPumpsOut;
    private final HeatOrigin makeupOrigin;
    private final HeatNode makeupOriginNode;
    private final HeatFlowSource makeupFillDrainSource;
    private final DummyValve makeupFillValve;
    private final DummyValve makeupDrainValve;
    private final HeatValveControlled hotwellFillValve;
    private final HeatValveControlled hotwellDrainValve;

    private final Setpoint setpointHotwellUpperLevel;
    private final Setpoint setpointHotwellLowerLevel;
    private final Setpoint[] setpointDALevel = new Setpoint[2];

    /**
     * Copy of the thermal model of the turbine without steam, with the same
     * index meaning as in Turbine: 0 is the high pressure inlet, 1 the high
     * pressure outlet, 2 the low pressure inlet and 3 the low pressure outlet.
     */
    private final OpenOrigin[] turbineThermalOrigin = new OpenOrigin[4];
    private final GeneralNode[] turbineNodeZero = new GeneralNode[4];
    private final EffortSource[] turbineEnvTemperature = new EffortSource[4];
    private final GeneralNode[] turbineNodeEnvTemperature
            = new GeneralNode[4];
    private final LinearDissipator[] turbineStatorToEnv
            = new LinearDissipator[4];
    private final GeneralNode[] turbineNodeStator = new GeneralNode[4];
    private final SelfCapacitance[] turbineMassStator
            = new SelfCapacitance[4];
    private final LinearDissipator[] turbineRotorToStator
            = new LinearDissipator[4];
    private final GeneralNode[] turbineNodeRotor = new GeneralNode[4];
    private final SelfCapacitance[] turbineMassRotor = new SelfCapacitance[4];

    /**
     * Steam valves of the turbine which are closed by the turbine trip. They
     * have no network element anymore, so they only move their position to
     * zero and do not receive any user action.
     */
    private final List<DummyValve> turbineClosingValves = new ArrayList<>();

    /**
     * Names of the closing turbine valves that had a controller in
     * ThermalLayout, whose control state is shown as manual operation.
     */
    private final List<String> turbineFormerlyControlledValves
            = new ArrayList<>();

    /**
     * The startup ejectors can still be operated, but as there is no more
     * steam, their valve position has no effect on anything.
     */
    private final DummyValve[] ejectorStartup = new DummyValve[2];
    // </editor-fold>

    private final DomainAnalogySolver solver = new DomainAnalogySolver();
    private final AutomationRunner runner = new AutomationRunner();
    private final AlarmUpdater alarmUpdater = new AlarmUpdater();

    /**
     * Absolute pressure of the condenser in Pa, which rises from its value at
     * the moment of the explosion to the ambient pressure within one minute
     * because the ejectors get no more steam.
     */
    private final Integrator condenserPressure = new Integrator();

    /**
     * Cavitation state of each booster pump as in ThermalLayout, which rises
     * with a constant rate from a start value while the pump is in operation
     * and the absolute pressure at its suction node is negative.
     */
    private final Integrator[] boosterCavitationState = new Integrator[3];

    /**
     * Value to which the cavitation state of a booster pump jumps when the
     * cavitation begins, as in ThermalLayout.
     */
    private static final double BOOSTER_CAVITATION_START_VALUE = 5.0;

    /**
     * Rise of the cavitation state of a booster pump per second while the
     * pump cavitates, which reaches the MAX1 alarm at 40 after 20 s.
     */
    private static final double BOOSTER_CAVITATION_RISE
            = (40.0 - BOOSTER_CAVITATION_START_VALUE) / 20.0;

    /**
     * Decrease of the cavitation state of a booster pump per second without
     * cavitation.
     */
    private static final double BOOSTER_CAVITATION_DECREASE = 20.0;

    /**
     * Number of cycles between the action that opens the feed valves of the
     * third ECCS line by hand and the moment at which they begin to open,
     * which is 8 s with the cycle time of 100 ms. ThermalLayout has the same
     * delay.
     */
    private static final int ECCS_FEED_OPEN_DELAY_CYCLES = 80;

    /**
     * Remaining cycles until both feed valves of the third ECCS line are
     * opened by hand, or 0 if nobody is on the way to open them.
     */
    private int eccsFeedOpenCountdown;

    private Turbine turbine;

    /**
     * Holds, for each GUI state that this model sent, the state that the GUI
     * showed before this model sent it for the first time. Those are the
     * states of ThermalLayout at the moment of the explosion, which are shown
     * again by restoreFrozenDisplayStates().
     */
    private final Map<String, Object> frozenDisplayStates
            = new LinkedHashMap<>();

    /**
     * Forwards all GUI states of this model to the controller and remembers
     * the state that the GUI showed before. All pumps and valves of this model
     * get this listener instead of the controller.
     * <p>
     * The feed valves of the third ECCS line are only shown when they are
     * open. In any other position they are shown as offline like the remaining
     * ECCS, so that the GUI does not reveal that they are closed and could
     * still be opened.
     */
    private final PropertyChangeListener recordingSignalListener
            = new PropertyChangeListener() {
        @Override
        public void propertyChange(PropertyChangeEvent evt) {
            String name = evt.getPropertyName();
            if (!frozenDisplayStates.containsKey(name)) {
                frozenDisplayStates.put(name,
                        controller.getOldChangeValue(name));
            }
            boolean eccsFeedValvePosition
                    = name.equals("ECCS13#FeedValve_Pos")
                    || name.equals("ECCS23#FeedValve_Pos");
            if (eccsFeedValvePosition
                    && evt.getNewValue() != ValveState.OPEN) {
                controller.propertyChange(new PropertyChangeEvent(
                        evt.getSource(), name,
                        controller.getOldChangeValue(name),
                        ValveState.OFFLINE));
                return;
            }
            controller.propertyChange(evt);
        }
    };

    public PostExplosionModel() {
        // <editor-fold defaultstate="collapsed" desc="Model elements instantiation">
        coolantOrigin = new HeatOrigin();
        coolantOrigin.setName("PostExplosion#CoolantOrigin");
        coolantOriginNode = new HeatNode();
        coolantOriginNode.setName("PostExplosion#CoolantOriginNode");
        for (int idx = 0; idx < 4; idx++) {
            coolantMainPumps[idx] = new ThermalHeatFluidPumpSimple();
            coolantMainPumps[idx].initName("Coolant" + (idx + 1)
                    + "#MainPump");
        }
        coolantMainNode = new HeatNode();
        coolantMainNode.setName("PostExplosion#CoolantMainNode");
        condenserCoolantPath = new HeatVolumizedFlowResistance();
        condenserCoolantPath.setName("PostExplosion#CondenserCoolantPath");
        coolantSink = new HeatOrigin();
        coolantSink.setName("PostExplosion#CoolantSink");
        coolantSinkNode = new HeatNode();
        coolantSinkNode.setName("PostExplosion#CoolantSinkNode");

        aftercoolerLeak = new HeatSimpleFlowResistance();
        aftercoolerLeak.setName("PostExplosion#AftercoolerLeak");
        debrisHeaterInNode = new HeatNode();
        debrisHeaterInNode.setName("PostExplosion#DebrisHeaterInNode");
        debrisHeater = new HeatThermalExchanger();
        debrisHeater.setName("PostExplosion#DebrisHeater");
        debrisHeaterThermalNode = new GeneralNode(PhysicalDomain.THERMAL);
        debrisHeaterThermalNode.setName("PostExplosion#DebrisHeaterThermal");
        debrisThermalResistance = new LinearDissipator(PhysicalDomain.THERMAL);
        debrisThermalResistance.setName("PostExplosion#DebrisResistance");
        debrisNode = new GeneralNode(PhysicalDomain.THERMAL);
        debrisNode.setName("PostExplosion#DebrisNode");
        debrisTemperature = new EffortSource(PhysicalDomain.THERMAL);
        debrisTemperature.setName("PostExplosion#DebrisTemperature");
        debrisZeroNode = new GeneralNode(PhysicalDomain.THERMAL);
        debrisZeroNode.setName("PostExplosion#DebrisZeroNode");
        debrisOrigin = new OpenOrigin(PhysicalDomain.THERMAL);
        debrisOrigin.setName("PostExplosion#DebrisOrigin");
        poolInNode = new HeatNode();
        poolInNode.setName("PostExplosion#PoolInNode");
        pool = new HeatFluidTank();
        pool.setName("PostExplosion#Pool");

        hotwell = new HeatFluidTank();
        hotwell.setName("PostExplosion#Hotwell");
        hotwellInNode = new HeatNode();
        hotwellInNode.setName("PostExplosion#HotwellInNode");
        hotwellNode = new HeatNode();
        hotwellNode.setName("PostExplosion#HotwellNode");
        for (int idx = 0; idx < 3; idx++) {
            condensationHotwellPump[idx] = new ThermalHeatFluidPump();
            condensationHotwellPump[idx].initName(
                    "Condensation" + (idx + 1) + "#HotwellPump");
            condensationCondensatePump[idx] = new ThermalHeatFluidPump();
            condensationCondensatePump[idx].initName(
                    "Condensation" + (idx + 1) + "#CondensatePump");
        }
        condensationPumpOut = new HeatNode();
        condensationPumpOut.setName("PostExplosion#CondensationPumpOut");
        condensationMinFlowValve = new HeatValve();
        condensationMinFlowValve.initName("Condensation#MinFlowValve");
        for (int idx = 0; idx < 3; idx++) {
            ejectorMainFlowIn[idx] = new HeatValve();
            ejectorMainFlowIn[idx].initName(
                    "EjectorMain" + (idx + 1) + "#FlowIn");
            ejectorMainCondensateIn[idx] = new HeatNode();
            ejectorMainCondensateIn[idx].setName(
                    "PostExplosion#EjectorMain" + (idx + 1) + "CondensateIn");
            ejectorMainFlowResistance[idx] = new HeatVolumizedFlowResistance();
            ejectorMainFlowResistance[idx].setName(
                    "EjectorMain" + (idx + 1) + "#FlowResistance");
            ejectorMainFlowResistanceNode[idx] = new HeatNode();
            ejectorMainFlowResistanceNode[idx].setName(
                    "EjectorMain" + (idx + 1) + "#FlowResistanceNode");
            ejectorMainFlowOut[idx] = new HeatValve();
            ejectorMainFlowOut[idx].initName(
                    "EjectorMain" + (idx + 1) + "#FlowOut");
        }
        ejectorMainBypass = new HeatValve();
        ejectorMainBypass.initName("EjectorMain#Bypass");
        condensationBoosterPumpIn = new HeatNode();
        condensationBoosterPumpIn.setName("PostExplosion#BoosterPumpIn");
        condensationBoosterBypass = new HeatValve();
        condensationBoosterBypass.initName("Condensation#BoosterBypass");
        preheaterCondensateIn = new HeatNode();
        preheaterCondensateIn.setName("PostExplosion#PreheaterIn");
        preheaterReplacement = new HeatVolumizedFlowResistance();
        preheaterReplacement.setName("PostExplosion#PreheaterReplacement");
        preheaterCondensateOut = new HeatNode();
        preheaterCondensateOut.setName("PostExplosion#PreheaterOut");
        for (int idx = 0; idx < 2; idx++) {
            condensationValveToDA[idx] = new HeatValveControlled();
            condensationValveToDA[idx].registerController(new PIControl());
            condensationValveToDA[idx].initName(
                    "Condensation" + (idx + 1) + "#ValveToDA");
            deaerator[idx] = new HeatFluidTank();
            deaerator[idx].setName("PostExplosion#Deaerator" + (idx + 1));
            deaeratorNode[idx] = new HeatNode();
            deaeratorNode[idx].setName(
                    "PostExplosion#Deaerator" + (idx + 1) + "Node");
            deaeratorVent[idx] = new DummyValve();
            deaeratorVent[idx].initName("Deaerator" + (idx + 1) + "#Vent");
            feedwaterSparePumpInValve[idx] = new HeatValve();
            feedwaterSparePumpInValve[idx].initName(
                    "Feedwater" + (idx + 1) + "#SparePumpInValve");
            eccsFPFillValve[idx] = new HeatValveControlled();
            eccsFPFillValve[idx].registerController(new TwoPointControl());
            eccsFPFillValve[idx].initName("ECCS" + (idx + 1) + "#FPFillValve");
            eccsFeedIn[idx] = new HeatNode();
            eccsFeedIn[idx].setName(
                    "PostExplosion#ECCS" + (idx + 1) + "3FeedIn");
            eccsFeedValve[idx] = new HeatValve();
            eccsFeedValve[idx].initName("ECCS" + (idx + 1) + "3#FeedValve");
        }
        feedwaterSparePumpIn = new HeatNode();
        feedwaterSparePumpIn.setName("Feedwater#SparePumpIn");
        feedwaterPump3 = new ThermalHeatFluidPump();
        feedwaterPump3.initName("Feedwater#Pump3");
        feedwaterSparePumpOut = new HeatNode();
        feedwaterSparePumpOut.setName("Feedwater#SparePumpOut");

        // The makeup storage keeps the name of ThermalLayout because it is a
        // HeatFluidTank there as well, so its mass and temperature are taken
        // over directly from the snapshot.
        makeupStorage = new HeatFluidTank();
        makeupStorage.setName("MakeupStorage");
        makeupStorageNode = new HeatNode();
        makeupStorageNode.setName("PostExplosion#MakeupStorageNode");
        for (int idx = 0; idx < 2; idx++) {
            makeupPumps[idx] = new ThermalHeatFluidPump();
            makeupPumps[idx].initName("Makeup" + (idx + 1) + "#Pumps");
        }
        makeupPumpsOut = new HeatNode();
        makeupPumpsOut.setName("PostExplosion#MakeupPumpsOut");
        makeupOrigin = new HeatOrigin();
        makeupOrigin.setName("PostExplosion#MakeupOrigin");
        makeupOriginNode = new HeatNode();
        makeupOriginNode.setName("PostExplosion#MakeupOriginNode");
        makeupFillDrainSource = new HeatFlowSource();
        makeupFillDrainSource.setName("PostExplosion#MakeupFillDrainSource");
        makeupFillValve = new DummyValve();
        makeupFillValve.initName("Makeup#FillValve");
        makeupDrainValve = new DummyValve();
        makeupDrainValve.initName("Makeup#DrainValve");
        hotwellFillValve = new HeatValveControlled();
        hotwellFillValve.registerController(new PIControl());
        hotwellFillValve.initName("Hotwell#FillValve");
        hotwellDrainValve = new HeatValveControlled();
        hotwellDrainValve.registerController(new PIControl());
        hotwellDrainValve.initName("Hotwell#DrainValve");

        setpointHotwellUpperLevel = new Setpoint();
        setpointHotwellUpperLevel.initName("Hotwell#UpperSetpoint");
        setpointHotwellLowerLevel = new Setpoint();
        setpointHotwellLowerLevel.initName("Hotwell#LowerSetpoint");
        for (int idx = 0; idx < 2; idx++) {
            setpointDALevel[idx] = new Setpoint();
            setpointDALevel[idx].initName(
                    "Deaerator" + (idx + 1) + "#LevelSetpoint");
        }

        for (int idx = 0; idx < 4; idx++) {
            turbineThermalOrigin[idx] = new OpenOrigin(PhysicalDomain.THERMAL);
            turbineThermalOrigin[idx].setName(
                    "PostExplosion#Turbine" + (idx + 1) + "Origin");
            turbineNodeZero[idx] = new GeneralNode(PhysicalDomain.THERMAL);
            turbineNodeZero[idx].setName(
                    "PostExplosion#Turbine" + (idx + 1) + "Zero");
            turbineEnvTemperature[idx]
                    = new EffortSource(PhysicalDomain.THERMAL);
            turbineEnvTemperature[idx].setName(
                    "PostExplosion#Turbine" + (idx + 1) + "EnvTemperature");
            turbineNodeEnvTemperature[idx]
                    = new GeneralNode(PhysicalDomain.THERMAL);
            turbineNodeEnvTemperature[idx].setName(
                    "PostExplosion#Turbine" + (idx + 1) + "EnvNode");
            turbineStatorToEnv[idx]
                    = new LinearDissipator(PhysicalDomain.THERMAL);
            turbineStatorToEnv[idx].setName(
                    "PostExplosion#Turbine" + (idx + 1) + "StatorToEnv");
            turbineNodeStator[idx] = new GeneralNode(PhysicalDomain.THERMAL);
            turbineNodeStator[idx].setName(
                    "PostExplosion#Turbine" + (idx + 1) + "StatorNode");
            turbineMassStator[idx]
                    = new SelfCapacitance(PhysicalDomain.THERMAL);
            turbineMassStator[idx].setName(
                    "PostExplosion#Turbine" + (idx + 1) + "MassStator");
            turbineRotorToStator[idx]
                    = new LinearDissipator(PhysicalDomain.THERMAL);
            turbineRotorToStator[idx].setName(
                    "PostExplosion#Turbine" + (idx + 1) + "RotorToStator");
            turbineNodeRotor[idx] = new GeneralNode(PhysicalDomain.THERMAL);
            turbineNodeRotor[idx].setName(
                    "PostExplosion#Turbine" + (idx + 1) + "RotorNode");
            turbineMassRotor[idx]
                    = new SelfCapacitance(PhysicalDomain.THERMAL);
            turbineMassRotor[idx].setName(
                    "PostExplosion#Turbine" + (idx + 1) + "MassRotor");
        }

        for (int idx = 0; idx < 2; idx++) {
            addTurbineClosingValve("Turbine" + (idx + 1) + "#TripValve",
                    false);
            addTurbineClosingValve("Turbine" + (idx + 1)
                    + "#StartupSteamValve", true);
            addTurbineClosingValve("Turbine" + (idx + 1)
                    + "#MainSteamValve", true);
            addTurbineClosingValve("Turbine" + (idx + 1)
                    + "#ReheaterSteamValve", true);
            addTurbineClosingValve("Turbine" + (idx + 1)
                    + "#ReheaterCondensateValve", true);
        }
        addTurbineClosingValve("Turbine#HighPressureTapValve", false);
        addTurbineClosingValve("Turbine#ReheaterTripValve", false);
        addTurbineClosingValve("Turbine#ReheaterTrimValve", false);
        addTurbineClosingValve("Turbine#ReheaterCondensateDrain", true);
        addTurbineClosingValve("Turbine#LowPressureTripValve", false);
        for (int idx = 0; idx < 4; idx++) {
            addTurbineClosingValve("Turbine" + (idx + 1)
                    + "#LowPressureTapValve", false);
        }

        for (int idx = 0; idx < 2; idx++) {
            ejectorStartup[idx] = new DummyValve();
            ejectorStartup[idx].initName("EjectorStartup" + (idx + 1));
        }
        // </editor-fold>
    }

    /**
     * Creates one of the steam valves of the turbine as a valve without a
     * network element, which takes over its position from ThermalLayout and
     * closes from there.
     *
     * @param name Name of the valve, which is the same as in ThermalLayout.
     * @param formerlyControlled true if the valve had a controller in
     * ThermalLayout, whose control state has to be shown as manual operation.
     */
    private void addTurbineClosingValve(String name,
            boolean formerlyControlled) {
        DummyValve valve = new DummyValve();
        valve.initName(name);
        turbineClosingValves.add(valve);
        if (formerlyControlled) {
            turbineFormerlyControlledValves.add(name);
        }
    }

    public void registerTurbine(Turbine turbine) {
        this.turbine = turbine;
    }

    /**
     * Builds the model and takes over the state of the plant at the moment of
     * the explosion. Controller, value handler, alarm manager and turbine have
     * to be registered before, and the value handler must still hold the last
     * values of ThermalLayout, from which the replaced vessels and the turbine
     * temperatures are initialized.
     *
     * @param explosionState Snapshot of ThermalLayout at the moment of the
     * explosion, as written by its saveTo method.
     */
    public void init(SaveGame explosionState) {
        // <editor-fold defaultstate="collapsed" desc="Connections">
        coolantOrigin.connectTo(coolantOriginNode);
        for (int idx = 0; idx < 4; idx++) {
            coolantMainPumps[idx].getPumpEffortSource()
                    .connectTo(coolantOriginNode);
            coolantMainPumps[idx].getDischargeValve()
                    .connectTo(coolantMainNode);
        }
        condenserCoolantPath.connectBetween(coolantMainNode, coolantSinkNode);
        coolantSink.connectTo(coolantSinkNode);

        // Leak through the destroyed aftercooler over the debris into the
        // pool.
        aftercoolerLeak.connectBetween(coolantMainNode, debrisHeaterInNode);
        debrisHeater.connectBetween(debrisHeaterInNode, poolInNode);
        pool.connectTo(poolInNode);
        debrisHeater.initComponent();
        debrisHeater.getInnerThermalEffortSource()
                .connectTo(debrisHeaterThermalNode);
        debrisThermalResistance.connectBetween(debrisHeaterThermalNode,
                debrisNode);
        debrisTemperature.connectBetween(debrisZeroNode, debrisNode);
        debrisOrigin.connectTo(debrisZeroNode);

        hotwell.connectTo(hotwellInNode);
        hotwell.connectTo(hotwellNode);
        for (int idx = 0; idx < 3; idx++) {
            condensationHotwellPump[idx].getSuctionValve()
                    .connectTo(hotwellNode);
            condensationHotwellPump[idx].getDischargeValve()
                    .connectTo(condensationPumpOut);
            condensationCondensatePump[idx].getSuctionValve()
                    .connectTo(condensationBoosterPumpIn);
            condensationCondensatePump[idx].getDischargeValve()
                    .connectTo(preheaterCondensateIn);
        }
        condensationMinFlowValve.getValveElement().connectBetween(
                condensationPumpOut, hotwellInNode);
        for (int idx = 0; idx < 3; idx++) {
            ejectorMainFlowIn[idx].getValveElement().connectBetween(
                    condensationPumpOut, ejectorMainCondensateIn[idx]);
            ejectorMainFlowResistance[idx].connectBetween(
                    ejectorMainCondensateIn[idx],
                    ejectorMainFlowResistanceNode[idx]);
            ejectorMainFlowOut[idx].getValveElement().connectBetween(
                    ejectorMainFlowResistanceNode[idx],
                    condensationBoosterPumpIn);
        }
        ejectorMainBypass.getValveElement().connectBetween(
                condensationPumpOut, condensationBoosterPumpIn);
        condensationBoosterBypass.getValveElement().connectBetween(
                condensationBoosterPumpIn, preheaterCondensateIn);
        preheaterReplacement.connectBetween(preheaterCondensateIn,
                preheaterCondensateOut);
        for (int idx = 0; idx < 2; idx++) {
            condensationValveToDA[idx].getValveElement().connectBetween(
                    preheaterCondensateOut, deaeratorNode[idx]);
            deaerator[idx].connectTo(deaeratorNode[idx]);
            feedwaterSparePumpInValve[idx].getValveElement().connectBetween(
                    deaeratorNode[idx], feedwaterSparePumpIn);
            eccsFPFillValve[idx].getValveElement().connectBetween(
                    feedwaterSparePumpOut, eccsFeedIn[idx]);
            eccsFeedValve[idx].getValveElement().connectBetween(
                    eccsFeedIn[idx], poolInNode);
        }
        feedwaterPump3.getSuctionValve().connectTo(feedwaterSparePumpIn);
        feedwaterPump3.getDischargeValve().connectTo(feedwaterSparePumpOut);

        makeupStorage.connectTo(makeupStorageNode);
        makeupOrigin.connectTo(makeupOriginNode);
        makeupFillDrainSource.connectBetween(makeupOriginNode,
                makeupStorageNode);
        for (int idx = 0; idx < 2; idx++) {
            makeupPumps[idx].getSuctionValve().connectTo(makeupStorageNode);
            makeupPumps[idx].getDischargeValve().connectTo(makeupPumpsOut);
        }
        hotwellFillValve.getValveElement().connectBetween(
                makeupPumpsOut, hotwellInNode);
        hotwellDrainValve.getValveElement().connectBetween(
                condensationPumpOut, makeupStorageNode);

        // Turbine thermal model as in Turbine, but without the steam. The
        // former two conductances from the steam to the rotor and to the
        // stator now form a series connection between rotor and stator
        // through the remaining gas in the turbine.
        for (int idx = 0; idx < 4; idx++) {
            turbineThermalOrigin[idx].connectTo(turbineNodeZero[idx]);
            turbineEnvTemperature[idx].connectBetween(turbineNodeZero[idx],
                    turbineNodeEnvTemperature[idx]);
            turbineStatorToEnv[idx].connectBetween(
                    turbineNodeEnvTemperature[idx], turbineNodeStator[idx]);
            turbineMassStator[idx].connectTo(turbineNodeStator[idx]);
            turbineRotorToStator[idx].connectBetween(
                    turbineNodeStator[idx], turbineNodeRotor[idx]);
            turbineMassRotor[idx].connectTo(turbineNodeRotor[idx]);
        }
        // </editor-fold>
        // <editor-fold defaultstate="collapsed" desc="Element properties">
        coolantOrigin.setOriginTemperature(273.15 + 22.0);
        for (int idx = 0; idx < 4; idx++) {
            coolantMainPumps[idx].initCharacteristic(12.0e5, 5.0e5, 25000);
        }
        // Same resistance as the coolant collector behind the condensers of
        // ThermalLayout, so that the main pumps deliver the same flow. The
        // mass gives the condenser outlet temperature a delay.
        condenserCoolantPath.setResistanceParameter(7.6);
        condenserCoolantPath.setMass(20000);

        // With the two main cooling water pumps that run at low power, the
        // main node has about 4.1 bar, so that this resistance lets about
        // 200 kg/s leak. With all four pumps running, the leak rises to about
        // 300 kg/s.
        aftercoolerLeak.setResistanceParameter(2070);

        // The debris heats 200 kg/s from 22 °C to 100 °C, which needs
        // 200 kg/s * 4186 J/kg/K * 78 K = 65.3 MW. With 100 °C at the outlet,
        // 400 K remain between the debris and the water, which requires a
        // conductance of 65.3 MW / 400 K = 1.6e5 W/K.
        debrisHeater.setMass(2000);
        debrisThermalResistance.setConductanceParameter(1.6e5);
        debrisTemperature.setEffort(DEBRIS_TEMPERATURE);
        debrisOrigin.setEffort(0.0);

        pool.setTimeConstant(POOL_BASE_AREA / 9.81);
        pool.setStaticMass(4000);

        hotwell.setTimeConstant(HOTWELL_BASE_AREA / 9.81);
        hotwell.setStaticMass(600);
        for (int idx = 0; idx < 3; idx++) {
            condensationHotwellPump[idx].initCharacteristic(16e5, 8e5, 600);
            condensationCondensatePump[idx].initCharacteristic(22e5, 9e5, 600);
        }
        condensationMinFlowValve.initCharacteristicSimple(10700);
        // The flow resistance of each ejector gets the 95 Pa s/kg and the
        // 300 kg of ThermalLayout together with the default resistance of
        // 10 Pa s/kg of the secondary side of the heat exchanger that it
        // replaces. The valves into and out of the ejectors keep the default
        // resistance of 500 Pa s/kg as in ThermalLayout.
        for (int idx = 0; idx < 3; idx++) {
            ejectorMainFlowResistance[idx].setResistanceParameter(105);
            ejectorMainFlowResistance[idx].setMass(300);
        }
        ejectorMainBypass.initCharacteristicSimple(200);
        condensationBoosterBypass.initCharacteristicSimple(200);
        // Three preheaters in series with 133 and 600 kg each.
        preheaterReplacement.setResistanceParameter(400);
        preheaterReplacement.setMass(1800);
        for (int idx = 0; idx < 2; idx++) {
            condensationValveToDA[idx].initCharacteristicAdvanced(
                    620, 2e6, 2500);
            deaerator[idx].setTimeConstant(DEAERATOR_BASE_AREA / 9.81);
            deaerator[idx].setStaticMass(400);
            feedwaterSparePumpInValve[idx].initCharacteristicSimple(200);
            eccsFPFillValve[idx].initCharacteristicSimple(5000);
            // In ThermalLayout, the ECCS lines end in the core against the
            // drum pressure. Without that counter pressure, the feed valves
            // get a higher resistance than there to limit the flow, so that
            // feed pump 3 delivers its design flow of 388 kg/s at 65 bar with
            // both lines open. Both lines in parallel
            // then need (5000 + R) / 2 = 65e5 / 388, which gives R = 28500.
            // With one line open, the pump delivers
            // 95e5 / (7732 + 5000 + 28500) = 230 kg/s.
            eccsFeedValve[idx].initCharacteristicSimple(28500);
        }
        feedwaterPump3.initCharacteristic(95e5, 65e5, 388);

        makeupStorage.setTimeConstant(MAKEUP_STORAGE_BASE_AREA / 9.81);
        makeupStorage.setStaticMass(1000);
        for (int idx = 0; idx < 2; idx++) {
            makeupPumps[idx].initCharacteristic(7e5, 4e5, 800);
        }
        hotwellFillValve.initCharacteristicSimple(500);
        hotwellDrainValve.initCharacteristicSimple(2000);

        for (int idx = 0; idx < 4; idx++) {
            turbineThermalOrigin[idx].setEffort(0.0);
            turbineMassRotor[idx].setTimeConstant(4200 * 200); // this is C
            turbineMassStator[idx].setTimeConstant(4200 * 600);
            turbineRotorToStator[idx].setConductanceParameter(2.5e4);
            turbineEnvTemperature[idx].setEffort(273.15 + 24.0);
            turbineStatorToEnv[idx].setConductanceParameter(3e3);
        }
        // </editor-fold>
        // <editor-fold defaultstate="collapsed" desc="Initial conditions">
        initTankFromMeasurement(hotwell, HOTWELL_BASE_AREA,
                outputValues.getParameterDouble("Hotwell#Level") / 100,
                outputValues.getParameterDouble("Hotwell#Temperature"));
        for (int idx = 0; idx < 2; idx++) {
            initTankFromMeasurement(deaerator[idx], DEAERATOR_BASE_AREA,
                    outputValues.getParameterDouble(
                            "Deaerator" + (idx + 1) + "#Level") / 100,
                    outputValues.getParameterDouble(
                            "Deaerator" + (idx + 1) + "#Temperature"));
        }
        initTankFromMeasurement(pool, POOL_BASE_AREA,
                outputValues.getParameterDouble("BubblerPool#Level"),
                outputValues.getParameterDouble("BubblerPool#Temperature"));
        // The makeup storage gets its values from the snapshot, this is only
        // a fallback in case the snapshot has no condition for it.
        initTankFromMeasurement(makeupStorage, MAKEUP_STORAGE_BASE_AREA,
                outputValues.getParameterDouble("MakeupStorage#Level"),
                outputValues.getParameterDouble("MakeupStorage#Temperature"));
        debrisHeater.getHeatHandler().setInitialTemperature(273.15 + 22.0);
        condenserCoolantPath.getHeatHandler()
                .setInitialTemperature(273.15 + 22.0);
        preheaterReplacement.getHeatHandler().setInitialTemperature(
                273.15 + outputValues.getParameterDouble(
                        "Condensate#TemperatureAfterBoosterPumps"));

        initTurbineTemperature(0, "Hp", "In");
        initTurbineTemperature(1, "Hp", "Out");
        initTurbineTemperature(2, "Lp", "In");
        initTurbineTemperature(3, "Lp", "Out");

        condenserPressure.setMinOutput(0.0);
        condenserPressure.setMaxOutput(1e5);
        condenserPressure.setTi(1.0);
        condenserPressure.setInput(1e5 / 60.0); // 1 bar in 60 seconds
        condenserPressure.forceOutputValue(
                explosionState.getCondenserVacuum());
        // With Ti = 1 s, the input of the booster cavitation states is their
        // change per second.
        for (int idx = 0; idx < 3; idx++) {
            boosterCavitationState[idx] = new Integrator();
            boosterCavitationState[idx].setMaxOutput(100);
            boosterCavitationState[idx].setMinOutput(0);
            boosterCavitationState[idx].setTi(1.0);
        }
        explosionState.writeBoosterCavitationState(boosterCavitationState);
        // </editor-fold>

        // All remaining elements are connected with each other through the
        // pool, into which both the leak and the ECCS feed valves lead, only
        // the four turbine thermal models are separate.
        solver.setString("PostExplosionSolver");
        solver.addNetwork(coolantMainNode);
        for (int idx = 0; idx < 4; idx++) {
            solver.addNetwork(turbineNodeStator[idx]);
        }
        solver.setNetworkInitialCondition(
                explosionState.getSolverState(THERMAL_LAYOUT_SOLVER));

        // <editor-fold defaultstate="collapsed" desc="Runner">
        runner.setParameterHandler(outputValues);
        runner.setSignalListener(recordingSignalListener);
        for (int idx = 0; idx < 4; idx++) {
            runner.submit(coolantMainPumps[idx]);
        }
        for (int idx = 0; idx < 3; idx++) {
            runner.submit(condensationHotwellPump[idx]);
            runner.submit(condensationCondensatePump[idx]);
        }
        runner.submit(feedwaterPump3);
        for (int idx = 0; idx < 3; idx++) {
            runner.submit(ejectorMainFlowIn[idx]);
            runner.submit(ejectorMainFlowOut[idx]);
        }
        runner.submit(ejectorMainBypass);
        runner.submit(condensationMinFlowValve);
        runner.submit(condensationBoosterBypass);
        for (int idx = 0; idx < 2; idx++) {
            runner.submit(condensationValveToDA[idx]);
            runner.submit(deaeratorVent[idx]);
            runner.submit(feedwaterSparePumpInValve[idx]);
            runner.submit(eccsFPFillValve[idx]);
            runner.submit(eccsFeedValve[idx]);
            runner.submit(makeupPumps[idx]);
            runner.submit(setpointDALevel[idx]);
            runner.submit(ejectorStartup[idx]);
        }
        runner.submit(makeupFillValve);
        runner.submit(makeupDrainValve);
        runner.submit(hotwellFillValve);
        runner.submit(hotwellDrainValve);
        runner.submit(setpointHotwellUpperLevel);
        runner.submit(setpointHotwellLowerLevel);
        for (DummyValve valve : turbineClosingValves) {
            runner.submit(valve);
        }
        // </editor-fold>
        // <editor-fold defaultstate="collapsed" desc="Control loops and setpoints">
        for (int idx = 0; idx < 2; idx++) {
            final int deaeratorIndex = idx;
            setpointDALevel[idx].setLowerLimit(50);
            setpointDALevel[idx].setUpperLimit(220);
            setpointDALevel[idx].setMaxRate(10.0);
            condensationValveToDA[idx].getController().addInputProvider(()
                    -> setpointDALevel[deaeratorIndex].getOutput()
                    - getDeaeratorLevel(deaeratorIndex));
            ((PIControl) condensationValveToDA[idx].getController())
                    .setParameterK(10);
            ((PIControl) condensationValveToDA[idx].getController())
                    .setParameterTN(20);
        }

        // The valves from feed pump 3 into the ECCS lines have a two-point
        // controller, which follows the drum level in ThermalLayout. As the
        // drums do not exist anymore, it closes the
        // valves before the deaerator runs empty and opens them again when
        // the condensate pumps have refilled it, so that the input is the
        // level above the middle between both switching levels.
        for (int idx = 0; idx < 2; idx++) {
            eccsFPFillValve[idx].getController().addInputProvider(()
                    -> getFeedPump3SuctionLevel()
                    - 0.5 * (FP_FILL_VALVE_CLOSE_LEVEL
                    + FP_FILL_VALVE_OPEN_LEVEL));
            ((TwoPointControl) eccsFPFillValve[idx].getController())
                    .setHysteresis(FP_FILL_VALVE_OPEN_LEVEL
                            - FP_FILL_VALVE_CLOSE_LEVEL);
        }

        setpointHotwellUpperLevel.setMaxRate(8.0);
        setpointHotwellUpperLevel.setLowerLimit(10);
        setpointHotwellUpperLevel.setUpperLimit(90);
        setpointHotwellLowerLevel.setMaxRate(8.0);
        setpointHotwellLowerLevel.setLowerLimit(10);
        setpointHotwellLowerLevel.setUpperLimit(90);

        hotwellFillValve.getController().addInputProvider(()
                -> setpointHotwellLowerLevel.getOutput() - getHotwellLevel());
        ((PIControl) hotwellFillValve.getController()).setParameterK(2.0);
        ((PIControl) hotwellFillValve.getController()).setParameterTN(5.0);

        // Negative control error opens the drain valve to lower the level.
        hotwellDrainValve.getController().addInputProvider(()
                -> getHotwellLevel() - setpointHotwellUpperLevel.getOutput());
        // Closes the drain valve if both valves are on automatic and open.
        ((PIControl) hotwellDrainValve.getController())
                .addIntegralAdaptionProvider(() -> {
                    if (hotwellDrainValve.getController().isManualMode()) {
                        return 0.0;
                    }
                    return -0.5 * hotwellFillValve
                            .getValveElement().getOpening();
                });
        // Let the controller run away to keep the valve shut.
        hotwellDrainValve.getController().setMinOutput(-5.0);
        // </editor-fold>
        // <editor-fold defaultstate="collapsed" desc="Pump alarms and safety">
        // Same temperature limits as the cold pump group of ThermalLayout.
        List<AbstractThermalPump> coldPumps = new ArrayList<>();
        coldPumps.addAll(List.of(makeupPumps));
        coldPumps.addAll(List.of(coolantMainPumps));
        coldPumps.addAll(List.of(condensationHotwellPump));
        coldPumps.addAll(List.of(condensationCondensatePump));
        for (AbstractThermalPump pump : coldPumps) {
            pump.setTemperatureAlarmLimits(80.0, 95.0, 110.0);
            pump.registerAlarm(alarmManager, alarmUpdater);
        }

        // Same temperature limits as the feedwater pump group of
        // ThermalLayout.
        feedwaterPump3.setTemperatureAlarmLimits(195.0, 210.0, 225.0);
        feedwaterPump3.registerAlarm(alarmManager, alarmUpdater);

        // Booster pump cavitation with the same alarms and trip as in
        // ThermalLayout.
        for (int idx = 0; idx < 3; idx++) {
            final int pumpIndex = idx;
            ValueAlarmMonitor am = new ValueAlarmMonitor();
            am.setName("Condensation" + (idx + 1)
                    + "#CondensatePumpCavitation");
            am.addInputProvider(()
                    -> boosterCavitationState[pumpIndex].getOutput());
            am.defineAlarm(40.0, AlarmState.MAX1);
            am.defineAlarm(25.0, AlarmState.HIGH2);
            am.defineAlarm(10.0, AlarmState.HIGH1);
            am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
                @Override
                public void run() {
                    boosterCavitationState[pumpIndex].forceOutputValue(100);
                    condensationCondensatePump[pumpIndex].operateStopPump();
                    condensationCondensatePump[pumpIndex]
                            .operateCloseDischargeValve();
                }
            });
            am.registerAlarmManager(alarmManager);
            alarmUpdater.submit(am);
        }

        // The limits of the level alarms of ThermalLayout are used directly,
        // as this model has no alarms for the levels: 0.1 m and 10 m for the
        // makeup storage and 5 cm for the hotwell.
        makeupFillValve.addSafeClosedProvider(()
                -> getMakeupStorageLevel() < 10.0);
        makeupDrainValve.addSafeClosedProvider(()
                -> getMakeupStorageLevel() > 0.1);
        for (int idx = 0; idx < 2; idx++) {
            makeupPumps[idx].addSafeOffProvider(()
                    -> getMakeupStorageLevel() > 0.1);
        }
        hotwellDrainValve.addSafeClosedProvider(()
                -> getHotwellLevel() > 5.0);
        for (int idx = 0; idx < 3; idx++) {
            condensationHotwellPump[idx].addSafeOffProvider(()
                    -> getHotwellLevel() > 5.0);
            condensationCondensatePump[idx].addSafeOffProvider(()
                    -> getHotwellLevel() > 5.0);
        }
        feedwaterPump3.addSafeOffProvider(()
                -> getFeedPump3SuctionLevel() > FEED_PUMP_3_OFF_LEVEL);
        // Both suction valves of feed pump 3 connect the two deaerators with
        // each other, which pushes water from one deaerator into the other
        // if their levels differ.
        feedwaterSparePumpInValve[0].addSafeClosedProvider(()
                -> isSparePumpInValveSafeToOpen(0));
        feedwaterSparePumpInValve[1].addSafeClosedProvider(()
                -> isSparePumpInValveSafeToOpen(1));
        // </editor-fold>

        // Take over the states of pumps, valves and setpoints. The steam
        // valves of the turbine are dummy valves here, which accept the
        // states of the former valves because those are of the same kind.
        List<AbstractAC> thermalLayoutStates
                = explosionState.getRunnerState(THERMAL_LAYOUT_RUNNER);
        runner.setRunnablesAutomationCondition(thermalLayoutStates);

        // The pumps of the condensate system and feed pump 3 lose their
        // power supply, but their valves stay where they were, as if the
        // pumps were switched off by hand.
        for (int idx = 0; idx < 3; idx++) {
            condensationHotwellPump[idx].operateStopPump();
            condensationCondensatePump[idx].operateStopPump();
        }
        feedwaterPump3.operateStopPump();
        // Turbine trip: The trip valves are closed immediately, all other
        // steam valves of the turbine move to closed with their own speed.
        for (DummyValve valve : turbineClosingValves) {
            valve.operateCloseValve();
        }
        for (int idx = 0; idx < 2; idx++) {
            ((DummyValve) findTurbineClosingValve(
                    "Turbine" + (idx + 1) + "#TripValve")).initOpening(0.0);
        }
        for (String name : turbineFormerlyControlledValves) {
            sendDisplayState(name + "ControlState",
                    ControlCommand.MANUAL_OPERATION);
        }

        // The polishing lines have runners of their own in the snapshot.
        for (List<AbstractAC> states
                : explosionState.getAllRunnerStates().values()) {
            sendUnavailableStates(states);
        }
        for (int idx = 0; idx < 2; idx++) {
            sendDisplayState("Polisher" + (idx + 1) + "#State", "OFFLINE");
        }
        sendDisplayState("Polishing#RegenerationControlState",
                ControlCommand.MANUAL_OPERATION);
        writeFrozenValues();
        turbine.setShaftPower(0.0);

        // The explosion has broken the burst disc of the reactor. Nothing
        // changes this alarm anymore, so it stays active.
        alarmManager.fireAlarm("OverpressureRelief", AlarmState.DAMAGED,
                false);
    }

    /**
     * Sets mass and temperature of a vessel that replaces a vessel of a
     * different class in ThermalLayout from its measured level and
     * temperature.
     *
     * @param tank Vessel of this model
     * @param baseArea Base area of the vessel in m²
     * @param level Measured fill height in m
     * @param temperature Measured temperature in °C
     */
    private void initTankFromMeasurement(HeatFluidTank tank, double baseArea,
            double level, double temperature) {
        tank.setInitialMass(Math.max(level, 0.0) * baseArea * WATER_DENSITY);
        tank.getHeatHandler().setInitialTemperature(temperature + 273.15);
    }

    /**
     * Sets the rotor and stator temperature of one section of the turbine
     * thermal model to the last temperatures of the Turbine.
     *
     * @param idx Index of the section in the thermal model
     * @param part "Hp" or "Lp" as in the parameter names of the Turbine
     * @param side "In" or "Out" as in the parameter names of the Turbine
     */
    private void initTurbineTemperature(int idx, String part, String side) {
        turbineMassStator[idx].setInitialEffort(273.15
                + outputValues.getParameterDouble(
                        "Turbine#Temperature" + part + "Stator" + side));
        turbineMassRotor[idx].setInitialEffort(273.15
                + outputValues.getParameterDouble(
                        "Turbine#Temperature" + part + "Rotor" + side));
    }

    private DummyValve findTurbineClosingValve(String name) {
        for (DummyValve valve : turbineClosingValves) {
            if (valve.toString().equals(name)) {
                return valve;
            }
        }
        throw new IllegalArgumentException("Unknown turbine valve: " + name);
    }

    /**
     * Shows all pumps and valves of ThermalLayout which do not exist in this
     * model as offline, so that the panels show neither an open nor a closed
     * valve and the mnemonics show them dark. The names are taken from the
     * automation conditions of ThermalLayout, from which all elements with
     * the same name as an element of this model are excluded. Setpoints keep
     * their last value.
     *
     * @param snapshotStates Automation conditions of one runner of the snapshot
     */
    private void sendUnavailableStates(List<AbstractAC> snapshotStates) {
        Set<String> ownNames = new HashSet<>();
        for (AbstractAC ac : runner.getCurrentAutomationCondition()) {
            ownNames.add(ac.getObjectName());
        }
        for (AbstractAC ac : snapshotStates) {
            String name = ac.getObjectName();
            if (ownNames.contains(name)) {
                continue;
            }
            if (ac instanceof PumpAssembly) {
                sendDisplayState(name + "Pump_State", PumpState.OFFLINE);
                sendDisplayState(name + "SuctionValve_Pos",
                        ValveState.OFFLINE);
                sendDisplayState(name + "DischargeValve_Pos",
                        ValveState.OFFLINE);
            } else if (ac instanceof ValveManual) {
                sendDisplayState(name + "_Pos", ValveState.OFFLINE);
                outputValues.setParameterValue(name, 0.0);
                if (ac instanceof ValveControlled) {
                    sendDisplayState(name + "ControlState",
                            ControlCommand.MANUAL_OPERATION);
                }
            }
        }
    }

    /**
     * Sends a state to the GUI through the recording listener, so that the
     * state before can be shown again by restoreFrozenDisplayStates().
     *
     * @param name Name of the property
     * @param state New state of the property
     */
    private void sendDisplayState(String name, Object state) {
        recordingSignalListener.propertyChange(new PropertyChangeEvent(this,
                name, controller.getOldChangeValue(name), state));
    }

    /**
     * Writes all flows and pressures of the systems that do not exist anymore
     * as zero. Those values are written only once, because the value handler
     * keeps sending the last value of each parameter. Temperatures of those
     * systems are not written at all, so they keep their last value.
     */
    private void writeFrozenValues() {
        for (int idx = 0; idx < 2; idx++) {
            String loop = "Loop" + (idx + 1);
            outputValues.setParameterValue(loop + "#DrumLevel", -115.0);
            outputValues.setParameterValue(loop + "#DrumPressure", 0.0);
            outputValues.setParameterValue(loop + "#McpInPressure", 0.0);
            outputValues.setParameterValue(loop + "#FuelInPressure", 0.0);
            outputValues.setParameterValue(loop + "#McpCooldown", 0.0);
            outputValues.setParameterValue(loop + "#DownFlow", 0.0);
            outputValues.setParameterValue(
                    loop + "#BlowdownFlowToFeedwaterIn", 0.0);
            outputValues.setParameterValue(
                    "Main" + (idx + 1) + "#SteamFromDrumFlow", 0.0);
            outputValues.setParameterValue(
                    "Main" + (idx + 1) + "#BypassFlow", 0.0);
            outputValues.setParameterValue(
                    "Feedwater" + (idx + 1) + "#Flow", 0.0);
            outputValues.setParameterValue(
                    "Feedwater" + (idx + 1) + "#Pressure", 0.0);
            outputValues.setParameterValue(
                    "Deaerator" + (idx + 1) + "#Pressure", 0.0);
            outputValues.setParameterValue(
                    "Deaerator" + (idx + 1) + "#SteamFlow", 0.0);
            outputValues.setParameterValue(
                    "AuxCond" + (idx + 1) + "#SteamFlow", 0.0);
            outputValues.setParameterValue(
                    "AuxCond" + (idx + 1) + "#CoolantFlow", 0.0);
            outputValues.setParameterValue(
                    "Bubbler" + (idx + 1) + "#SprinklerCoolantFlow", 0.0);
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#DrainCoolerCoolantFlow", 0.0);
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#PVPressure", 0.0);
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#PVOutFlow", 0.0);
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#DrainFlow", 0.0);
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#SteamToPoolFlow", 0.0);
            outputValues.setParameterValue(
                    "PRV" + (idx + 1) + "#ToPoolFlow", 0.0);
            outputValues.setParameterValue(
                    "PRV" + (idx + 1) + "#ToEnvironmentFlow", 0.0);
            outputValues.setParameterValue(
                    "Turbine" + (idx + 1) + "#MainSteamFlow", 0.0);
            outputValues.setParameterValue(
                    "Turbine" + (idx + 1) + "#MainSteamValveFlow", 0.0);
            outputValues.setParameterValue(
                    "Turbine" + (idx + 1) + "#ReheaterToDAFlow", 0.0);
            outputValues.setParameterValue(
                    "EjectorStartup" + (idx + 1) + "#Flow", 0.0);
            outputValues.setParameterValue(
                    "Polisher" + (idx + 1) + "#OutletFlow", 0.0);
        }
        for (int idx = 0; idx < 3; idx++) {
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#PspCoolantFlow", 0.0);
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#PspPumpFlow", 0.0);
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#CcsPumpFlow", 0.0);
            outputValues.setParameterValue(
                    "Preheater" + (idx + 1) + "#SteamFlow", 0.0);
        }
        // The temperatures of these collecting lines are only measured while
        // water flows through them, so they are written as missing values.
        outputValues.setParameterValue("ECCS#PspPumpsInFlow", 0.0);
        outputValues.setParameterValue("ECCS#PspPumpsInTemp", Double.NaN);
        outputValues.setParameterValue("ECCS#CcsPumpsInFlow", 0.0);
        outputValues.setParameterValue("ECCS#CcsPumpsInTemp", Double.NaN);
        outputValues.setParameterValue("Bubbler#SprinklerOutFlow", 0.0);
        outputValues.setParameterValue("Bubbler#SprinklerOutTemp", Double.NaN);
        for (int idx = 0; idx < 4; idx++) {
            outputValues.setParameterValue(
                    "Turbine" + (idx + 1) + "#LowPressurePressure", 0.0);
        }
        outputValues.setParameterValue("Blowdown#PassiveFlow", 0.0);
        outputValues.setParameterValue("Blowdown#CoolerPrimaryFlow", 0.0);
        outputValues.setParameterValue("Blowdown#TreatmentFlow", 0.0);
        outputValues.setParameterValue("Blowdown#ValveDrainFlow", 0.0);
        outputValues.setParameterValue("Blowdown#SumFlowToDrums", 0.0);
        outputValues.setParameterValue("Turbine#HighPressureFlow", 0.0);
        outputValues.setParameterValue("Turbine#LowPressureFlow", 0.0);
        outputValues.setParameterValue("Turbine#ReheaterSteamInFlow", 0.0);
        outputValues.setParameterValue("EjectorMain#SteamPressure", 0.0);
        outputValues.setParameterValue("EjectorMain#SteamFlow", 0.0);
        outputValues.setParameterValue("MainEjectors#SteamFlow", 0.0);
        outputValues.setParameterValue("Coolant#AuxPumpFlow", 0.0);
        outputValues.setParameterValue("Coolant#MainToAuxFlow", 0.0);
    }

    @Override
    public void run() {
        if (eccsFeedOpenCountdown > 0) {
            eccsFeedOpenCountdown--;
            if (eccsFeedOpenCountdown == 0) {
                eccsFeedValve[0].operateOpenValve();
                eccsFeedValve[1].operateOpenValve();
            }
        }

        runner.invokeAll();

        makeupFillDrainSource.setFlow(
                makeupFillValve.getOpening() * 5.0
                - makeupDrainValve.getOpening() * 3.0);

        condenserPressure.run();

        solver.prepareCalculation();
        solver.doCalculation();

        // The efforts of this network do not contain the gas pressure above
        // the hotwell, which is added to get the absolute suction pressure.
        for (int idx = 0; idx < 3; idx++) {
            updateBoosterCavitationState(idx,
                    condensationBoosterPumpIn.getEffort()
                    + condenserPressure.getOutput());
        }

        alarmUpdater.invokeAll();

        // <editor-fold defaultstate="collapsed" desc="Output values">
        outputValues.setParameterValue("MakeupStorage#Level",
                getMakeupStorageLevel());
        outputValues.setParameterValue("MakeupStorage#Temperature",
                makeupStorage.getHeatHandler().getTemperature() - 273.15);

        double coolantMainPumpsFlow = 0.0;
        for (ThermalHeatFluidPumpSimple pump : coolantMainPumps) {
            coolantMainPumpsFlow += pump.getDischargeValve().getFlow();
        }
        // The leak does not end in the coolant sink, so the total flow is
        // the flow of the pumps.
        outputValues.setParameterValue("Coolant#TotalFlow",
                coolantMainPumpsFlow);
        outputValues.setParameterValue("Coolant#MainPumpsFlow",
                coolantMainPumpsFlow);
        outputValues.setParameterValue("Coolant#OutTemperature",
                coolantSinkNode.getTemperature() - 273.15);
        outputValues.setParameterValue("CircCoolant#CondenserFlow",
                condenserCoolantPath.getFlow());
        outputValues.setParameterValue("CircCoolant#CondensorOutTemp",
                coolantSinkNode.getTemperature() - 273.15);
        // The cooling water that leaks through the destroyed aftercooler is
        // the only flow that is left in the blowdown system.
        outputValues.setParameterValue("Blowdown#CoolantOutFlow",
                aftercoolerLeak.getFlow());

        outputValues.setParameterValue("Hotwell#Level", getHotwellLevel());
        outputValues.setParameterValue("Hotwell#Pressure",
                condenserPressure.getOutput() / 100000); // bar absolute
        outputValues.setParameterValue("Hotwell#Temperature",
                hotwell.getHeatHandler().getTemperature() - 273.15);
        outputValues.setParameterValue("Hotwell#FillFlow",
                hotwellFillValve.getValveElement().getFlow());
        outputValues.setParameterValue("Hotwell#DrainFlow",
                hotwellDrainValve.getValveElement().getFlow());
        outputValues.setParameterValue("Condenser#Vacuum",
                (1e5 - condenserPressure.getOutput()) * 1e-3);

        // The efforts of this network do not contain the gas pressure above
        // the hotwell, which is added here to get the same relative pressure
        // as in ThermalLayout.
        outputValues.setParameterValue("Condensation#HotwellPumpsPressure",
                (condensationPumpOut.getEffort()
                + condenserPressure.getOutput()) / 100000 - 1.0);
        outputValues.setParameterValue("Condensation#HotwellPumpsOutTemp",
                condensationPumpOut.getTemperature() - 273.15);
        // Total flow from the hotwell to the hotwell pumps, which are called
        // condensate pumps on the GUI. LLM code generated with Claude Opus 5.6
        double hotwellPumpsFlow = 0.0;
        for (ThermalHeatFluidPump pump : condensationHotwellPump) {
            hotwellPumpsFlow += pump.getDischargeValve().getFlow();
        }
        outputValues.setParameterValue("Condensation#HotwellPumpsFlow",
                hotwellPumpsFlow);
        outputValues.setParameterValue("EjectorMain#FeedwaterTemperature",
                condensationBoosterPumpIn.getTemperature() - 273.15);
        outputValues.setParameterValue("EjectorMain#FeedwaterPressure",
                (condensationBoosterPumpIn.getEffort()
                + condenserPressure.getOutput()) / 100000 - 1.0);
        outputValues.setParameterValue("EjectorMain#FeedwaterFlow",
                ejectorMainBypass.getValveElement().getFlow()
                + ejectorMainFlowOut[0].getValveElement().getFlow()
                + ejectorMainFlowOut[1].getValveElement().getFlow()
                + ejectorMainFlowOut[2].getValveElement().getFlow());
        outputValues.setParameterValue(
                "Condensate#TemperatureAfterBoosterPumps",
                preheaterCondensateIn.getTemperature() - 273.15);
        for (int idx = 0; idx < 2; idx++) {
            outputValues.setParameterValue(
                    "Condensation" + (idx + 1) + "#FlowToDA",
                    condensationValveToDA[idx].getValveElement().getFlow());
            outputValues.setParameterValue(
                    "Deaerator" + (idx + 1) + "#Level",
                    getDeaeratorLevel(idx));
            outputValues.setParameterValue(
                    "Deaerator" + (idx + 1) + "#Temperature",
                    deaerator[idx].getHeatHandler().getTemperature()
                    - 273.15);
            // Only feed pump 3 takes water from the deaerators, which is
            // shown on the feedwater mnemonic.
            outputValues.setParameterValue(
                    "Deaerator" + (idx + 1) + "#FeedFlow",
                    deaeratorNode[idx].getFlow(
                            feedwaterSparePumpInValve[idx].getValveElement()));
            // The third line is the only ECCS line that is left, so that its
            // feed valve carries the whole feed flow of the loop.
            outputValues.setParameterValue(
                    "Loop" + (idx + 1) + "#EccsFeedFlow",
                    eccsFeedValve[idx].getValveElement().getFlow());
        }

        outputValues.setParameterValue("BubblerPool#Level",
                pool.getEffort() * TANK_PRESSURE_TO_METERS);
        outputValues.setParameterValue("BubblerPool#Temperature",
                pool.getHeatHandler().getTemperature() - 273.15);
        // Not shown on the GUI, but useful to check the debris heater.
        outputValues.setParameterValue("PostExplosion#DebrisOutTemperature",
                poolInNode.getTemperature() - 273.15);
        outputValues.setParameterValue("PostExplosion#PoolInFlow",
                poolInNode.getFlow(pool));

        writeTurbineTemperatures();
        // </editor-fold>
    }

    /**
     * Runs the cavitation state of one booster pump for one cycle in the same
     * way as ThermalLayout. While the pump is in operation and the absolute
     * suction pressure is negative, the state starts at least at its start
     * value and rises with a constant rate, without depending on the amount
     * of the pressure. Otherwise it falls back to zero.
     *
     * @param idx Index of the booster pump
     * @param suctionPressure Absolute pressure at the suction node in Pa
     */
    private void updateBoosterCavitationState(int idx,
            double suctionPressure) {
        if (condensationCondensatePump[idx].isPumpInOperation()
                && suctionPressure < 0.0) {
            boosterCavitationState[idx].forceOutputValue(Math.max(
                    BOOSTER_CAVITATION_START_VALUE,
                    boosterCavitationState[idx].getOutput()));
            boosterCavitationState[idx].setInput(BOOSTER_CAVITATION_RISE);
        } else {
            boosterCavitationState[idx].setInput(
                    -BOOSTER_CAVITATION_DECREASE);
        }
        boosterCavitationState[idx].run();
    }

    /**
     * Writes the temperatures and expansions of the turbine thermal model.
     * The expansion is calculated in the same way as in Turbine, with the
     * lengths and corrections of the stator copied from there, and overwrites
     * the frozen values that Turbine writes in the same cycle.
     */
    private void writeTurbineTemperatures() {
        final double hpLength = 6.0;
        final double lpLength = 17.0;
        final double expansionCoefficient = 1.2e-2;
        String[] sectionNames = {"HpStatorIn", "HpRotorIn", "HpStatorOut",
            "HpRotorOut", "LpStatorIn", "LpRotorIn", "LpStatorOut",
            "LpRotorOut"};
        for (int idx = 0; idx < 4; idx++) {
            outputValues.setParameterValue(
                    "Turbine#Temperature" + sectionNames[2 * idx],
                    turbineNodeStator[idx].getEffort() - 273.15);
            outputValues.setParameterValue(
                    "Turbine#Temperature" + sectionNames[2 * idx + 1],
                    turbineNodeRotor[idx].getEffort() - 273.15);
        }

        double hpRotorTemperature = (turbineNodeRotor[0].getEffort()
                + turbineNodeRotor[1].getEffort()) / 2.0;
        double hpStatorTemperature = (turbineNodeStator[0].getEffort()
                + turbineNodeStator[1].getEffort()) / 2.0;
        double lpRotorTemperature = (turbineNodeRotor[2].getEffort()
                + turbineNodeRotor[3].getEffort()) / 2.0;
        double lpStatorTemperature = (turbineNodeStator[2].getEffort()
                + turbineNodeStator[3].getEffort()) / 2.0;
        // Turbine writes the low pressure averages under the high pressure
        // names, so that those are the values shown on the GUI.
        outputValues.setParameterValue("Turbine#TemperatureHpRotorAvg",
                lpRotorTemperature - 273.15);
        outputValues.setParameterValue("Turbine#TemperatureHpStatorAvg",
                lpStatorTemperature - 273.15);

        double hpRotorLength = hpLength
                * (1 + (hpRotorTemperature - 293.15) * expansionCoefficient);
        double hpStatorLength = hpLength
                * (1 + (hpStatorTemperature - 293.15) * expansionCoefficient);
        double lpRotorLength = lpLength
                * (1 + (lpRotorTemperature - 293.15) * expansionCoefficient);
        double lpStatorLength = lpLength
                * (1 + (lpStatorTemperature - 293.15) * expansionCoefficient);
        outputValues.setParameterValue("Turbine#HPDiffExpansion",
                hpRotorLength - hpStatorLength * 1.03980254387591);
        outputValues.setParameterValue("Turbine#LPDiffExpansion",
                lpRotorLength - lpStatorLength * 1.03397295439119);
        outputValues.setParameterValue("Turbine#AbsExpansion",
                hpStatorLength + lpStatorLength - lpLength - hpLength);
    }

    /**
     * @return Level of the hotwell in cm
     */
    private double getHotwellLevel() {
        return hotwell.getEffort() * TANK_PRESSURE_TO_METERS * 100;
    }

    /**
     * @param idx Index of the deaerator, 0 or 1
     * @return Level of the deaerator in cm
     */
    private double getDeaeratorLevel(int idx) {
        return deaerator[idx].getEffort() * TANK_PRESSURE_TO_METERS * 100;
    }

    /**
     * Returns the level of the deaerator from which feed pump 3 takes its
     * suction, which is the input of the two-point control of the valves into
     * the ECCS lines and of the protection of the pump. If the pump takes its
     * suction from both deaerators, the lower level is returned, because that
     * deaerator runs empty first. With both suction valves closed, the pump
     * cannot take any water, and the lower level of both deaerators is
     * returned as well.
     *
     * @return Level in cm
     */
    private double getFeedPump3SuctionLevel() {
        double level = Double.MAX_VALUE;
        for (int idx = 0; idx < 2; idx++) {
            if (feedwaterSparePumpInValve[idx].getOpening() > 1.0) {
                level = Math.min(level, getDeaeratorLevel(idx));
            }
        }
        if (level == Double.MAX_VALUE) {
            level = Math.min(getDeaeratorLevel(0), getDeaeratorLevel(1));
        }
        return level;
    }

    /**
     * Decides whether a suction valve of feed pump 3 may be open, with the
     * same rule as in ThermalLayout. Both suction valves together connect the
     * two deaerators, so that both may only be open at the same time while
     * the cross flow between the deaerators would stay below 20 kg/s. Each
     * valve has a resistance of 200 Pa s/kg when it is fully open, so the
     * cross flow through both is the pressure difference divided by 400. In
     * this model, the deaerators have no gas pressure, so that the pressure
     * difference only comes from their levels and 20 kg/s are reached at a
     * level difference of about 82 cm.
     * <p>
     * As a missing safety signal keeps closing the valve, only the valve that
     * is less open and was therefore opened last gets it. If both are equally
     * open, the valve of the deaerator with the lower pressure, which
     * receives the cross flow, is closed.
     *
     * @param idx Index of the suction valve and of its deaerator
     * @return true if the valve may be opened or stay open
     */
    private boolean isSparePumpInValveSafeToOpen(int idx) {
        int otherIdx = 1 - idx;
        double otherOpening = feedwaterSparePumpInValve[otherIdx].getOpening();
        if (otherOpening <= 1.0) {
            return true;
        }
        double pressureDifference = deaeratorNode[idx].getEffort()
                - deaeratorNode[otherIdx].getEffort();
        if (Math.abs(pressureDifference) / 400.0 <= 20.0) {
            return true;
        }
        double opening = feedwaterSparePumpInValve[idx].getOpening();
        if (opening != otherOpening) {
            return opening > otherOpening;
        }
        return pressureDifference > 0.0;
    }

    /**
     * @return Level of the makeup storage in m
     */
    private double getMakeupStorageLevel() {
        return makeupStorage.getEffort() * TANK_PRESSURE_TO_METERS;
    }

    /**
     * Receives the user actions for the remaining systems. Actions for the
     * pumps and valves that do not exist in this model are ignored, so those
     * cannot be operated anymore. The actions of the ECCS panel for the feed
     * valves of the third ECCS line are ignored as well, although these valves
     * exist, because only the menu entry can open them after the explosion.
     */
    @Override
    public void handleAction(ActionCommand ac) {
        if (ac.getPropertyName().equals("ECCS#ManuallyOpenFeeds3")) {
            // A repeated action does not restart the running delay.
            if (eccsFeedOpenCountdown == 0) {
                eccsFeedOpenCountdown = ECCS_FEED_OPEN_DELAY_CYCLES;
            }
            return;
        }
        if (feedwaterPump3.handleAction(ac)) {
            return;
        }
        for (ThermalHeatFluidPumpSimple pump : coolantMainPumps) {
            if (pump.handleAction(ac)) {
                return;
            }
        }
        for (int idx = 0; idx < 3; idx++) {
            if (condensationHotwellPump[idx].handleAction(ac)
                    || condensationCondensatePump[idx].handleAction(ac)
                    || ejectorMainFlowIn[idx].handleAction(ac)
                    || ejectorMainFlowOut[idx].handleAction(ac)) {
                return;
            }
        }
        for (int idx = 0; idx < 2; idx++) {
            if (makeupPumps[idx].handleAction(ac)
                    || condensationValveToDA[idx].handleAction(ac)
                    || setpointDALevel[idx].handleAction(ac)
                    || ejectorStartup[idx].handleAction(ac)
                    || deaeratorVent[idx].handleAction(ac)
                    || feedwaterSparePumpInValve[idx].handleAction(ac)
                    || eccsFPFillValve[idx].handleAction(ac)) {
                return;
            }
        }
        if (ejectorMainBypass.handleAction(ac)
                || condensationMinFlowValve.handleAction(ac)
                || condensationBoosterBypass.handleAction(ac)
                || makeupFillValve.handleAction(ac)
                || makeupDrainValve.handleAction(ac)
                || hotwellFillValve.handleAction(ac)
                || hotwellDrainValve.handleAction(ac)
                || setpointHotwellUpperLevel.handleAction(ac)
                || setpointHotwellLowerLevel.handleAction(ac)) {
            return;
        }
    }

    @Override
    public void updateNotification(String propertyName) {
        // Not used, this model does not receive notifications.
    }

    /**
     * Shows the states of ThermalLayout at the moment of the explosion again
     * on the GUI for all pumps, valves and control states that this model
     * changed. Called from MainLoop before a save game is loaded, because the
     * pumps and valves of ThermalLayout send their states only on change and
     * would otherwise leave the states of this model on the GUI.
     */
    public void restoreFrozenDisplayStates() {
        for (Map.Entry<String, Object> entry
                : frozenDisplayStates.entrySet()) {
            Object frozenState = entry.getValue();
            if (frozenState == null) {
                continue;
            }
            String name = entry.getKey();
            Object currentState = controller.getOldChangeValue(name);
            if (!frozenState.equals(currentState)) {
                controller.propertyChange(new PropertyChangeEvent(this,
                        name, currentState, frozenState));
            }
        }
    }
}
