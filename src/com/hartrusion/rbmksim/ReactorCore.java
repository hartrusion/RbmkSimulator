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
import com.hartrusion.alarm.ValueAlarmMonitor;
import com.hartrusion.control.AutomationRunner;
import com.hartrusion.control.ControlCommand;
import java.beans.PropertyChangeEvent;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import com.hartrusion.values.ValueHandler;
import com.hartrusion.control.SerialRunner;
import com.hartrusion.control.Setpoint;
import com.hartrusion.control.ValveState;
import com.hartrusion.modeling.heatfluid.HeatNode;
import com.hartrusion.modeling.phasedfluid.PhasedClosedSteamedReservoir;
import com.hartrusion.modeling.phasedfluid.PhasedNode;
import com.hartrusion.mvc.ActionCommand;
import com.hartrusion.mvc.ModelListener;
import java.time.Duration;
import java.time.Instant;
import java.util.function.DoubleSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Models everything that has to do something with the reactor.
 *
 * <ul>
 * <li>Has a neutron flux model</li>
 * <li>Has lists and arrays with all fuel elements and rods</li>
 * <li>Handles control rod selection and movement commands</li>
 * </ul>
 *
 * @author Viktor Alexander Hartung
 */
public class ReactorCore extends Subsystem implements Runnable {

    private static final Logger LOGGER = Logger.getLogger(
            ReactorCore.class.getName());

    /**
     * Target neutron flux value to which the reactor should be driven to. This
     * value is displayed with a setpoint widget on the GUI. Its gradient is
     * only a feedback to the user to have a speed for the input that is visible
     * on the GUI. It will always keep its value.
     */
    private final Setpoint setpointTargetNeutronFlux;

    /**
     * Gradient for the setpointNeutronFlux, the setpointNeutronFlux will run to
     * the setpointTargetNeutronFlux with the gradient that is set here. This
     * setpoint is itself only an element providing the gradient as a value.
     */
    private final Setpoint setpointPowerGradient;

    /**
     * Setpoint value for the control elements, this setpoint is used by the
     * control loop and will use the gradient provided from the powerGradient
     * setpoint object. It will be cleared when disabling the automatic
     * regulators.
     */
    private final Setpoint setpointNeutronFlux;

    /**
     * Value that gets added to the setpointNeutronFlux inputs in units of
     * neutron flux. The value is obtained at the end of a cycle, thus the
     * previous value is used on each cycle. This also means the value is
     * included in the save file.
     */
    private double thermalPowerCorrection;

    private final int[][] rodIndex = new int[ChannelData.LENGTH][ChannelData.LENGTH];
    private final int[][] fuelIndex = new int[ChannelData.LENGTH][ChannelData.LENGTH];
    private final int[][] evaporatorIndex = new int[ChannelData.LENGTH][ChannelData.LENGTH];

    /**
     * Holds all fuel elements - including those which do the evaporation
     */
    private final List<FuelElement> fuelElements = new ArrayList<>();

    private final List<EvaporatorElement> evaporatorElements = new ArrayList<>();

    private final List<ControlRod> controlRods = new ArrayList<>();

    /**
     * Each rod has the possibility to absorb between 0 and 1.0, short rods will
     * do a smaller value. This is the total sum of those factors for all
     * control rods. This value is 100 % rodAbsorption. It can be calculated
     * that one rod with 1.0 makes 2.82 % rodAbsportion with this value.
     */
    private double maxAbsorption = 0.0; // should be inited to 35.40000

    private double avgRodPosition = 7.3;

    private double rodAbsorption = 100.0;

    /**
     * Operation Reactivity margin, calculated from rod absorption without
     * considering the rod tip effect.
     */
    private double orm;

    /**
     * Positive reactivity in 0..100 % which has same dimension as
     * rodAbsorption.
     */
    private double reactivity;

    private boolean choked;

    /**
     * Current voiding in the core as a percentage between 0 and 100 %, this is
     * calculated by using the density in the evaporator elements.
     */
    private double voiding = 0;

    /**
     * Core temperature in Kelvin, used to generate the negative temperature
     * effect, it's the average of all fuel rods.
     */
    private double coreTemp = 273.15 + 30.04;

    /**
     * A value between 0..100 % that describes the contribution of temperature
     * to the reactivity.
     */
    private double temperatureReactivity = 0;

    /**
     * A value between 0..100 % that describes the contribution of steam voids
     * to the reactivity.
     */
    private double voidingReactivity = 0;

    private double thermalPowerDisplay;

    /**
     * Total delayed power generation (in %N) from all fuel elements. Given in
     * same unit as neutron flux.
     */
    private double delayedPowerN;

    /**
     * Sum of all netron flux from all fuel elements that generate the heat.
     * Given in 0..100%N value. This is a sum of currently active neutron flux
     * and the delayed power generation.
     */
    private double actualHeatGenerationN;

    private final double downcomerTemperature[] = new double[2];

    private final NeutronFluxModel neutronFluxModel = new NeutronFluxModel();
    private final XenonModel xenonModel = new XenonModel();
    private final GraphiteEffectModel graphiteModel = new GraphiteEffectModel();

    private final SerialRunner alarmUpdater = new SerialRunner();

    /**
     * Holds the state of the Reactor protection system, uses the ControlCommand
     * which is used usually by control loops as a variable.
     */
    private ControlCommand rps = ControlCommand.AUTOMATIC;
    private ControlCommand oldRps = null;

    /**
     * Active in terms of not allowing the reactor to go critical.
     */
    private boolean rpsActive = false;
    private boolean oldRpsActive = false; // previous value

    /**
     * Holds the criteria that trigger the RPS or prevent its reset, together
     * with the cause of the last shutdown. Created in init() because it needs
     * the alarm manager.
     */
    private ProtectionCriteria rpsCriteria;

    /**
     * Average rod position in meters above which all rods count as inserted
     * for the reset of the RPS.
     */
    private static final double RPS_RESET_ROD_POSITION = 7.1;

    /**
     * Neutron flux in %N up to which the RPS can be reset.
     */
    private static final double RPS_RESET_NEUTRON_FLUX = 0.2;

    private boolean globalControlEnabled = false;
    private boolean oldGlobalControlEnabled = true; // previous value

    /**
     * Global control is in a state where it is allowed to be turned on
     */
    private boolean globalControlRodsAvailable = true;

    /**
     * Global control has active control over selected rods
     */
    private boolean globalControlActive = false;
    private boolean oldGlobalControlActive = true; // previous value

    private boolean thermalPowerCorrectionEnabled = false;
    private boolean oldThermalPowerCorrectionEnabled = true; // previous value

    /**
     * setpointNeutronFlux is following towards the target value
     */
    private boolean globalControlTransient = false;
    private boolean oldGlobalControlTransient = true; // previous value

    private int selectedAutoRods = 0;

    private AlarmState autoRodsPositionAlarmState;
    private AlarmState oldAutoRodsPositionAlarmState;

    /**
     * Use ValveState enum to describe the auto rods position, that way the
     * lights from the switch widgets can be controlled.
     */
    private ValveState autoRodsPositionState;
    private ValveState oldAutoRodsPositionState;

    private boolean localControlEnabled = false;
    private boolean oldLocalControlEnabled = true; // previous value

    /**
     * Local control is in a state where it is allowed to be turned on
     */
    private boolean localControlRodsAvailable = true;

    /**
     * Global control has active control over selected rods
     */
    private boolean localControlActive = false;
    private boolean oldLocalControlActive = true; // previous value

    // Aktuelle Affection-Summen der 4 Quadranten (0=LU, 1=LO, 2=RU, 3=RO)
    private final double[] localAffections = new double[4];
    private double averageAffection = 0.0;

    private final AutomationRunner runner = new AutomationRunner();

    /**
     * After loading a saved state, some calculations will be skipped and the
     * saved values which were written are used instead. This is just some bad
     * workaround to quickly solve the issue.
     */
    private boolean useLoadedValues = false;

    /**
     * The operator is a hidden test aid that withdraws or inserts the manual
     * control rods in place of a human operator, so that the automatic rods
     * of the global control stay within their control range. It is switched
     * on with a hidden menu entry and is switched off together with the
     * global control. It is not part of the save game.
     */
    private boolean operatorEnabled = false;

    /**
     * Number of cycles that have passed since the operator moved its last
     * manual rod. It starts at the action interval, so that the operator may
     * act in the first cycle after it was enabled.
     */
    private int operatorCyclesSinceAction = OPERATOR_ACTION_INTERVAL_CYCLES;

    /**
     * Average position of the active automatic rods in the previous cycle,
     * which the operator compares with the current one to see whether the
     * automatic rods are already moving back into their control range.
     */
    private double operatorPreviousAvgPosition = Double.NaN;

    /**
     * Holds the manual rods that the operator has selected as a marker on the
     * GUI, together with the number of cycles until the operator deselects
     * them again. Rods that were already selected by the user are not entered
     * here, so that the operator does not remove a selection of the user.
     */
    private final Map<ControlRod, Integer> operatorSelectedRods
            = new LinkedHashMap<>();

    /**
     * Minimum number of cycles between two rod movements of the operator,
     * which are 2 seconds with the cycle time of 100 ms.
     */
    private static final int OPERATOR_ACTION_INTERVAL_CYCLES = 20;

    /**
     * Number of cycles for which a rod that the operator moves stays selected,
     * which are 5 seconds with the cycle time of 100 ms. The selection has no
     * function for the operator and only shows the intervention on the GUI.
     */
    private static final int OPERATOR_SELECTION_CYCLES = 50;

    /**
     * Average position of the active automatic rods in meters below which the
     * operator withdraws a manual rod, because the automatic rods are about
     * to run out of their range for withdrawing.
     */
    private static final double OPERATOR_WITHDRAW_BELOW = 1.5;

    /**
     * Average position of the active automatic rods in meters above which the
     * operator inserts a manual rod, because the automatic rods are about to
     * run out of their range for inserting.
     */
    private static final double OPERATOR_INSERT_ABOVE = 5.7;

    public static final double REACTIVITY_BASE = 82.7;
    public static final double REACTIVITY_XENON = 0.50;
    public static final double REACTIVITY_GRAPHITE = 0.68;
    public static final double REACTIVITY_TEMPERATURE = 0.0841;
    public static final double REACTIVITY_VOIDING = 0.094;

    /**
     * Highest excess of the reactivity over the rod absorption, in the same
     * dimension as both, that the global control of the automatic rods will
     * build up. The limit matters when the neutron flux can not follow its
     * setpoint, which happens in the choked state of the graphite effect,
     * because the controller would otherwise keep withdrawing rods until the
     * excess triggers the prompt excursion at 10 %. The test of the accident
     * sequence uses this value as well.
     */
    public static final double MAX_EXCESS_REACTIVITY = 6.0;

    /**
     * Will be true after the prompt neutron excursion and defines the end of
     * the simulation.
     */
    private boolean exploded;

    /**
     * Will be set to current time except if the excursion happens, then its
     * last value will be used for obtaining the time since excursion start.
     */
    private Instant excursionStartTime;

    ReactorCore() {
        setpointTargetNeutronFlux = new Setpoint();
        setpointTargetNeutronFlux.initName("Reactor#TargetNeutronFlux");

        setpointPowerGradient = new Setpoint();
        setpointPowerGradient.initName("Reactor#SetpointPowerGradient");

        setpointNeutronFlux = new Setpoint();
        setpointNeutronFlux.initName("Reactor#SetpointNeutronFlux");
    }

    @Override
    public void run() {
        setpointTargetNeutronFlux.run();

        if (!globalControlEnabled) {
            setpointNeutronFlux.forceOutputValue(0.0);
            // Deactivate everything to force the oeprator to flip switches 
            // after enabling
            globalControlTransient = false;
            globalControlActive = false;
        } else {
            // On enabling, force the currect setpoint once to the current
            // neutron flux value. After that, run to the target setpoint.
            // The first cycle after loading a saved state is excluded,
            // because load() inverts oldGlobalControlEnabled only to resend
            // the property change event, whereas the restored setpoint must
            // be kept. Forcing it to the neutron flux would remove the saved
            // control deviation and make the automatic rods jump.
            if (!oldGlobalControlEnabled && !useLoadedValues) {
                setpointNeutronFlux.forceOutputValue(
                        neutronFluxModel.getYNeutronFlux());
            } else {
                setpointNeutronFlux.setInput(
                        setpointTargetNeutronFlux.getOutput()
                        + thermalPowerCorrection);
            }
            // Transient switch: Stops or continues the setpoint integrator.
            if (globalControlTransient && globalControlActive) {
                setpointNeutronFlux.setMaxRate(
                        setpointPowerGradient.getOutput());
            } else {
                setpointNeutronFlux.setMaxRate(0.0);
            }
        }

        if (!localControlEnabled) {
            localControlActive = false;
        }
        
        setpointNeutronFlux.run();
        setpointPowerGradient.run();

        // Determine the average position of the automatic control rods and
        // use this value to set follow up and alarm values
        double avgPositionActiveAutomatic = 0.0;
        selectedAutoRods = 0;
        for (ControlRod rod : controlRods) {
            // sum up avg positons for all rods which are in selected auto mode
            if (rod.getRodType() == ChannelType.AUTOMATIC_CONTROLROD
                    && rod.isAutomatic()) {
                avgPositionActiveAutomatic += rod.getSwi().getOutput();
                selectedAutoRods += 1;
            }
        }
        if (selectedAutoRods >= 1) {
            globalControlRodsAvailable = true;
            avgPositionActiveAutomatic
                    = avgPositionActiveAutomatic / selectedAutoRods;
        } else {
            globalControlRodsAvailable = false;
            avgPositionActiveAutomatic = Double.NaN; // no value available
        }

        // Generate average position and an alarm state value to make the 
        // operator aware that the controller might not be able to work
        if (selectedAutoRods >= 1 && globalControlActive
                && neutronFluxModel.getYNeutronFlux() >= 0.01) {
            if (avgPositionActiveAutomatic < 0.4) {
                autoRodsPositionAlarmState = AlarmState.LOW2;
            } else if (avgPositionActiveAutomatic < 1.0) {
                autoRodsPositionAlarmState = AlarmState.LOW1;
            } else if (avgPositionActiveAutomatic >= 7.2) {
                autoRodsPositionAlarmState = AlarmState.MAX1;
                // All active auto rods fully inserted: no more control
                // possible, it should have been either deactivated or manual 
                // rods shoudl have been used to compensate. now its too late.
                triggerAutoShutdown("ReactorAutoRodsPosition",
                        AlarmState.MAX1);
            } else if (avgPositionActiveAutomatic > 6.8) {
                autoRodsPositionAlarmState = AlarmState.HIGH2;
            } else if (avgPositionActiveAutomatic > 6.5) {
                autoRodsPositionAlarmState = AlarmState.HIGH1;
            } else {
                autoRodsPositionAlarmState = AlarmState.NONE;
            }
        } else {
            autoRodsPositionAlarmState = AlarmState.NONE;
        }
        if (autoRodsPositionAlarmState != oldAutoRodsPositionAlarmState) {
            oldAutoRodsPositionAlarmState = autoRodsPositionAlarmState;
            alarmManager.fireAlarm("ReactorAutoRodsPosition",
                    autoRodsPositionAlarmState, false);
        }

        runOperator(avgPositionActiveAutomatic);

        // Position lights on GUI:
        // Todo - replace this somehow with a different thing.
//        if (selectedAutoRods >= 1 && globalControlEnabled) {
//            if (avgPositionActiveAutomatic < 1.4) {
//                autoRodsPositionState = ValveState.OPEN;
//            } else if (avgPositionActiveAutomatic > 6.0) {
//                autoRodsPositionState = ValveState.CLOSED;
//            } else {
//                autoRodsPositionState = ValveState.INTERMEDIATE;
//            }
//        } else {
//            autoRodsPositionState = ValveState.INTERMEDIATE;
//        }
//        // send a fake valve position enumeration for the indicator lights
//        if (oldAutoRodsPositionState != autoRodsPositionState) {
//            controller.propertyChange(new PropertyChangeEvent(
//                    this, "Reactor#AutoRodControl_Pos",
//                    oldAutoRodsPositionState, autoRodsPositionState));
//            oldAutoRodsPositionState = autoRodsPositionState;
//        } 
        // Reinit array
        for (int i = 0; i < 4; i++) {
            localAffections[i] = 0.0;
        }

        // 2. Affections der FuelElements aufsummieren anhand Koordinaten
        for (FuelElement f : fuelElements) {
            int x = f.getX();
            int y = f.getY();

            if (x >= 20 && x <= 30 && y >= 20 && y <= 30) {
                localAffections[0] += f.getAffection(); // Links Unten
            } else if (x >= 32 && x <= 42 && y >= 20 && y <= 30) {
                localAffections[1] += f.getAffection(); // Links Oben
            } else if (x >= 20 && x <= 30 && y >= 32 && y <= 42) {
                localAffections[2] += f.getAffection(); // Rechts Unten
            } else if (x >= 32 && x <= 42 && y >= 32 && y <= 42) {
                localAffections[3] += f.getAffection(); // Rechts Oben
            }
        }

        // 3. Mittelwert berechnen, der als Sollwert für alle dient
        averageAffection = (localAffections[0] + localAffections[1]
                + localAffections[2] + localAffections[3]) / 4.0;

        // Do a run of the affection calculation, each rod will distribute its
        // value to the surrounding fuel elemts when rod.run is called.
        for (FuelElement f : fuelElements) {
            f.prepareAffectionCalculation();
        }

        // Calling run at the end of this loop will make the control rods 
        // controller "grab" the values by the defined lambda expression from
        // the init part.
        // The Rods are also disabled here if the control loop gets disabled.
        // The enable is handled in the retrieval of the GUI commands below.
        // Note that "enabling" does not mean active.
        for (ControlRod rod : controlRods) {
            // control of selected rods by the global control
            if (!globalControlEnabled
                    && rod.getRodType() == ChannelType.AUTOMATIC_CONTROLROD
                    && rod.isAutomatic()) {
                // disable automatic mode selection for all rods when
                // global control is disabled. This means the operator has to
                // re-select them each time.
                rod.setAutomatic(false);
            } else if (!localControlEnabled
                    && rod.getRodType() == ChannelType.SHORT_CONTROLROD
                    && rod.isAutomatic()) {
                // same as abovce
                rod.setAutomatic(false);
            }
            // To stop the rods from working in case of propmt excursion, we 
            // just stop running it so the values stay the same and no more 
            // updates are sent. That way thes simply stop working.
            if (neutronFluxModel.isReactorIntact()) {
                rod.run(); // update all rods
            }
        }

        for (FuelElement f : fuelElements) {
            f.finalizeAffection();
        }

        // Calculate total absorption and average rod position
        double absorption = 0.0;
        double ormAbsorption = 0.0;
        double totalPosition = 0.0;
        double displacerBoost = 0.0;
        for (ControlRod rod : controlRods) {
            absorption += rod.getAbsorption();
            ormAbsorption += rod.getAbsorptionOrm();
            if (rod.getRodType() == ChannelType.SHORT_CONTROLROD) {
                totalPosition += (7.3 - rod.getSwi().getOutput());
            } else {
                totalPosition += rod.getSwi().getOutput();
            }
            // sum up all displacer boost values
            displacerBoost += rod.getDisplacerBoost();
        }
        // Total position is the total sum of control rod pull lengts. 
        avgRodPosition = totalPosition / (double) controlRods.size();

        // Generate a 0..100 % value from total rod absorption first. The
        // graphite effect gets this value before the displacer boost is
        // subtracted, because it depends on the rod positions only.
        rodAbsorption = absorption / maxAbsorption * 100;
        double plainRodAbsorption = rodAbsorption;

        // Make a ORM value out of this percentage value before the displacer
        // boost is added. Scale with the number of control rods (37)
        orm = ormAbsorption / maxAbsorption * 37;

        // To trigger the accident, a displacer boost value is obtained from 
        // the control rods. The accident is represented by having too many 
        // manual control rods going from top to bottom at the same time,
        // triggering a prompt neutron excursion by exactly this. As it was 
        // stated in dyatlovs how it was book, the positive void coefficient 
        // was there but the automatic regulators did take care of this and 
        // before AZ-5 was pressed, nothing happend and everything was calm.
        // We implement this by having the displacerBoost value from the rods
        // but the effect of this will ony be used if more than 16 of the 28 
        // manual rods are withdrawn. The effect will be visible with 16 rods 
        // and be fully fatal at 25 rods. The boost is 1.0 max per rod, so we 
        // hide a value of 16.0 and cap it. 7 rods then will then result in 16 %
        // absorption decrease so it's 16/7=2.3 as a factor. This is not adding
        // reactivity but removing the absorption as we have a DT1-part in the
        // neturon flux model that will help to kick the prompt neutron 
        // excursion that way. The factor 3.0 was modified afterwards to make 
        // it more sure the excursion happens.
        // To make sure the AZ-5 works also during half load and during normal
        // shutdown procedure, the effect will further be limited by the neutron
        // flux itself.
        double fluxMult = 0.0;
        if (neutronFluxModel.getYNeutronFlux() <= 5.0) {
            fluxMult = 1.0;
        } else if (neutronFluxModel.getYNeutronFlux() <= 10.0) {
            // linear thorugh 5.0|1.0 and 10.0|0.0
            fluxMult = -0.2 * neutronFluxModel.getYNeutronFlux() + 2;
        }
        rodAbsorption -= Math.max(0.0, displacerBoost * fluxMult - 16.0) * 3.5;

        /* This magic formula sets how the whole thing behaves. The reactivity
        * is given in same unit and dimension as the rods absorption, the 
        * difference is integrated by the neutron flux model to get the neutron
        * flux. We use unit %N as percentage of neturon flux here.
        * - The value of Absorption with all auto rods on 50 % and 4 man rods 
        *   out is 81.73 %. Those will be starting conditions for fresh start.
        *   This allows to pull 4 manual rods first and use the 4 auto rods at
        *   half pull distance to smootly control the initial reaction.
        * - The value of Absorption with all auto rods on 2.4 (about 70 % out)
        *   and 25 manual rods out (accident conditions) is 21.7 %
        * - Short control rods absorp 6.78 % if they are fully withdrawn (note 
        *   that they have an opposite direction!

        *   81.73 % - 5.5 % = 76.23 % reactivity remaining with hot core

        * - There is a total of 28 manual control rods.
        * - Steam voiding should be tackled by the automatic rods without bigger
        *   issues. 5 * 2.2 % = 11 % roughly by auto rods, lets assume to have
        *   15 % voiding meaning 11 %N so its *0.73
         */
        if (!useLoadedValues) {
            reactivity = REACTIVITY_BASE // generally present reactivity.
                    - xenonModel.getYXenonContribution() * REACTIVITY_XENON
                    - graphiteModel.getYGraphie() * REACTIVITY_GRAPHITE
                    - temperatureReactivity * REACTIVITY_TEMPERATURE
                    + voidingReactivity * REACTIVITY_VOIDING;
            choked = graphiteModel.isChoked();
        }

        // For testing the accident conditions and trigger, set reactivity to
        // 28 instead of 81.73 and remove 25 manual rods (but NOT at the same
        // time!). use auto rods for getting k=1 and press AZ5
        // pass reactivity to and get the neutron flux from state space model.
        if (!useLoadedValues) {
            neutronFluxModel.setInputs(rodAbsorption, reactivity, choked);
        }
        neutronFluxModel.run();

        useLoadedValues = false;

        // Pass neutron flux to xenon model and generate xenon poisoning value.
        // but ony if the reactor is intact.
        if (neutronFluxModel.isReactorIntact()) {
            xenonModel.setInputs(neutronFluxModel.getYNeutronFlux(), choked);
            xenonModel.run();
            graphiteModel.setInputs(neutronFluxModel.getYNeutronFlux(),
                    plainRodAbsorption);
            graphiteModel.run();
        }

        // Compute the true average affection over all fuel elements and make
        // it available so each element can normalize its affection based
        // fission power distribution.
        double totalAffection = 0.0;
        for (FuelElement f : fuelElements) {
            totalAffection += f.getAffection();
        }
        FuelElement.applyAverageAffection(
                totalAffection / fuelElements.size());

        thermalPowerDisplay = 0.0;
        delayedPowerN = 0.0;
        actualHeatGenerationN = 0.0;
        // flux is global for all so it's static
        FuelElement.applyNeutronFlux(neutronFluxModel.getYNeutronFlux());
        // Call calculation part which calculates heat generation and so on
        // in preparation for ThermalLayout. Also sum up some values in this 
        // loop as the values become available now.
        for (FuelElement f : fuelElements) {
            f.calculationStepPowerModel();
            delayedPowerN += f.getDelayedPower();
            actualHeatGenerationN += f.getRodHeatGeneration();
            thermalPowerDisplay += f.getFissionPowerForDisplay();
        }
        // Limit to some max value (only active on reactor explosion) to have
        // the value displayed that can be found in wiki
        if (thermalPowerDisplay > 30000.0) {
            thermalPowerDisplay = 30000.0;
        }

        // Calculate a thermal power correction factor - it will correct by the 
        // missing power from the delayed power generation. It could also be
        // some kind of control loop but I have chosen not to make it that 
        // complicated.
        if (thermalPowerCorrectionEnabled) {
            // Calculate the expeced delayed heat value and the actual one, 
            // this is the missing power that will be used for correction.
            thermalPowerCorrection
                    = (neutronFluxModel.getYNeutronFlux() * FuelElement.P_DECAY
                    - delayedPowerN) * 1.065; // whatever correction is this?
        } else {
            thermalPowerCorrection = 0.0;
        }

        // The explosion is happening after a certain, fixed time on the prompt
        // neutron excursion.
        Instant now = Instant.now(); // get current time
        if (!neutronFluxModel.isReactorIntact() && !exploded) {
            if (Duration.between(excursionStartTime, now).toMillis() >= 2500) {
                reactorExplosion();
                exploded = true;
                controller.propertyChange("Explosion", null);
            }
        } else {
            excursionStartTime = now;
        }
        
        // Disable control loops on low flux
        if (neutronFluxModel.getYNeutronFlux() <= 1.0) {
            globalControlEnabled = false;
            localControlEnabled = false;
        }

        alarmUpdater.invokeAll();

        // Send the RPS state to controller
        if (rps != oldRps) {
            controller.propertyChange(new PropertyChangeEvent(
                    this, "Reactor#RPSState", oldRps, rps));
            oldRps = rps;
        }

        // Send the RPS alarm message on change
        if (rpsActive != oldRpsActive) {
            oldRpsActive = rpsActive;
            if (rpsActive) {
                alarmManager.fireAlarm("ReactorProtection",
                        AlarmState.ACTIVE, false);
            } else {
                alarmManager.fireAlarm("ReactorProtection",
                        AlarmState.NONE, false);
            }
            controller.propertyChange(new PropertyChangeEvent(
                    this, "Reactor#ProtectionLock", oldRpsActive, rpsActive));
        }
        rpsCriteria.update(rpsActive, controller);

        // Make property change events that describe the current state of the
        // global control
        if (globalControlEnabled != oldGlobalControlEnabled) {
            controller.propertyChange(new PropertyChangeEvent(
                    this, "Reactor#GlobalControlEnabled",
                    oldGlobalControlEnabled, globalControlEnabled));
            oldGlobalControlEnabled = globalControlEnabled;
        }
        if (globalControlActive != oldGlobalControlActive) {
            controller.propertyChange(new PropertyChangeEvent(
                    this, "Reactor#GlobalControlActive",
                    oldGlobalControlActive, globalControlActive));
            oldGlobalControlActive = globalControlActive;
        }
        if (globalControlTransient != oldGlobalControlTransient) {
            controller.propertyChange(new PropertyChangeEvent(
                    this, "Reactor#GlobalControlTransient",
                    oldGlobalControlTransient, globalControlTransient));
            oldGlobalControlTransient = globalControlTransient;
        }

        // local control
        if (localControlEnabled != oldLocalControlEnabled) {
            controller.propertyChange(new PropertyChangeEvent(
                    this, "Reactor#LocalControlEnabled",
                    oldLocalControlEnabled, localControlEnabled));
            oldLocalControlEnabled = localControlEnabled;
        }
        if (localControlActive != oldLocalControlActive) {
            controller.propertyChange(new PropertyChangeEvent(
                    this, "Reactor#LocalControlActive",
                    oldLocalControlActive, localControlActive));
            oldLocalControlActive = localControlActive;
        }
        if (thermalPowerCorrectionEnabled != oldThermalPowerCorrectionEnabled) {
            controller.propertyChange(new PropertyChangeEvent(
                    this, "Reactor#ThermalPowerCorrection",
                    oldThermalPowerCorrectionEnabled,
                    thermalPowerCorrectionEnabled));
            oldThermalPowerCorrectionEnabled = thermalPowerCorrectionEnabled;
        }

        if (exploded) {
            return;
        }

        // Send the neutron values to the gui
        outputValues.setParameterValue("Reactor#NeutronFlux",
                neutronFluxModel.getYNeutronFlux());
        outputValues.setParameterValue("Reactor#NeutronFluxLog",
                neutronFluxModel.getYNeutronFluxLog());
        outputValues.setParameterValue("Reactor#NeutronRate",
                neutronFluxModel.getYNeutronRate());
        outputValues.setParameterValue("Reactor#AvgRodPos",
                avgRodPosition);
        outputValues.setParameterValue("Reactor#Xenon",
                xenonModel.getYXenon());
        outputValues.setParameterValue("Reactor#ThermalPowerDisplay",
                thermalPowerDisplay);
        outputValues.setParameterValue("Reactor#k",
                neutronFluxModel.getYK());
        outputValues.setParameterValue("Reactor#Reactivity",
                neutronFluxModel.getYReactivity());
        outputValues.setParameterValue("Reactor#Graphite",
                graphiteModel.getYGraphie());
        outputValues.setParameterValue("Reactor#ORM", orm);

        outputValues.setParameterValue("Reactor#Voiding", voiding);
        outputValues.setParameterValue("Reactor#CoreTemperature", coreTemp);

        outputValues.setParameterValue("GlobalControl#AvgActiveAutoRodsPos",
                avgPositionActiveAutomatic);

        // Values designed for debug only:
        outputValues.setParameterValue("Reactor#ReactivityXenon",
                xenonModel.getYXenonContribution());
        outputValues.setParameterValue("Reactor#ReactivityGraphite",
                graphiteModel.getYGraphie());
        outputValues.setParameterValue("Reactor#ReactivityTemperature",
                temperatureReactivity);
        outputValues.setParameterValue("Reactor#ReactivityVoding",
                voidingReactivity);
        outputValues.setParameterValue("Reactor#RodAbsorption",
                rodAbsorption);
    }

    /**
     * Called after the thermal layout has finished its calculations and the
     * temperature and flow data is available. Calls all fuel rods and lets them
     * send the model data which is obtained from the dynamic model of the
     * thermal hydraulic behavior.
     * <p>
     * Also, as this is called after the thermal layouts update (which includes
     * the calculation step of each single control rods fuel thermal model), the
     * calculations of voiding and average core temperature is done here.
     */
    public void runProcessResults() {
        double avgVoiding = 0.0;
        double avgTemperature = 0.0;
        double loop1Flow = 0.0;
        double loop2Flow = 0.0;
        double maxCpr = 0.0;
        double minCpr = 9.990;
        double maxPth = 0.0;
        double minPth = 1000.0;

        for (FuelElement f : fuelElements) {
            f.runProcessResults();

            avgTemperature += f.getFuelTemperature();
            if (f.getFissionPowerForDisplay() > maxPth) {
                maxPth = f.getFissionPowerForDisplay();
            } else if (f.getFissionPowerForDisplay() < minPth) {
                minPth = f.getFissionPowerForDisplay();
            }
        }
        coreTemp = avgTemperature / fuelElements.size();
        updateTemperatureReactivity();

        for (EvaporatorElement evp : evaporatorElements) {
            // runProcessResults was already called above as each evp is 
            // also a FuelElement.

            avgVoiding += evp.getSteamVoiding();

            // Get min and max values from all channels
            if (evp.getCriticalPowerRatio() > maxCpr) {
                maxCpr = evp.getCriticalPowerRatio();
            } else if (evp.getCriticalPowerRatio() < minCpr) {
                minCpr = evp.getCriticalPowerRatio();
            }
            switch (evp.getLoop()) {
                case 1 ->
                    loop1Flow += evp.getFlow();
                case 2 ->
                    loop2Flow += evp.getFlow();
            }
        }
        voiding = avgVoiding / evaporatorElements.size();
        updateVoidingReactivity();

        outputValues.setParameterValue("Loop1#ReactorOutFlow",
                loop1Flow);
        outputValues.setParameterValue("Loop2#ReactorOutFlow",
                loop2Flow);

        outputValues.setParameterValue("Reactor#MinimumCriticalPowerRatio",
                minCpr);
        outputValues.setParameterValue("Reactor#MaximumCriticalPowerRatio",
                maxCpr);
        outputValues.setParameterValue("Reactor#MinimumFuelThermalPower",
                minPth);
        outputValues.setParameterValue("Reactor#MaximumFuelThermalPower",
                maxPth);
    }

    /**
     * Calculates temperatureReactivity, is a separate function as it' also
     * called when loading a state.
     */
    private void updateTemperatureReactivity() {
        // kT = 100 * (1 - e^(-(T-310) / 100))
        temperatureReactivity = 100.0 * (1.0 - Math.exp((310.0 - coreTemp) / 100.0));
    }

    /**
     * Calculates the void contribution (0..100 %) from the raw voiding value,
     * this is a separate function as it's also called when loading a state.
     */
    private void updateVoidingReactivity() {
        if (voiding <= 8.0) {
            voidingReactivity = 0.0;
        } else {
            voidingReactivity = 0.541 * (voiding - 8.0) * (voiding - 8.0);
        }
    }

    /**
     * Called from run() on explosion event once. It's a separate method to keep
     * the method that is already way too long a bit shorter. As MainLoop stops
     * calling the core after the explosion, the values written here stay
     * displayed, together with the last rod positions, which can no longer be
     * moved. The fission power of the fuel and the flow through the reactor are
     * written as zero because the fuel does not exist anymore. All rods are
     * deselected, so that none of them looks as if it was still available.
     */
    private void reactorExplosion() {
        outputValues.setParameterValue("Reactor#NeutronFlux", 0.0);
        outputValues.setParameterValue("Reactor#NeutronFluxLog", -6.0);
        outputValues.setParameterValue("Reactor#NeutronRate", 0.0);
        outputValues.setParameterValue("Reactor#Xenon", 0.0);
        outputValues.setParameterValue("Reactor#ThermalPowerDisplay", Double.NaN);
        outputValues.setParameterValue("Reactor#k", 1.0);
        outputValues.setParameterValue("Reactor#Reactivity", 0.0);
        outputValues.setParameterValue("Reactor#Graphite", 0.0);
        outputValues.setParameterValue("Reactor#CoreTemperature", 273.15);
        for (FuelElement f : fuelElements) {
            f.writeNoFissionPower();
        }
        outputValues.setParameterValue("Reactor#MinimumFuelThermalPower", 0.0);
        outputValues.setParameterValue("Reactor#MaximumFuelThermalPower", 0.0);
        outputValues.setParameterValue("Loop1#ReactorOutFlow", 0.0);
        outputValues.setParameterValue("Loop2#ReactorOutFlow", 0.0);
        for (ControlRod cRod : controlRods) {
            cRod.deselectImmediately();
        }
    }

    /**
     * Receive events from GUI. This receives rod selection commands and other
     * commands.
     */
    @Override
    public void handleAction(ActionCommand ac) {
        ControlRod rod;
        if (setpointTargetNeutronFlux.handleAction(ac)) {
            return;
        } else if (setpointNeutronFlux.handleAction(ac)) {
            return;
        } else if (setpointPowerGradient.handleAction(ac)) {
            return;
        }
        if (ac.getPropertyName().equals("RepairAllChannels")) {
            for (FuelElement f : fuelElements) {
                f.repair();
            }
        }
        if (ac.getPropertyName().startsWith("Fuel")
                && ac.getPropertyName().endsWith("#TestRupture")) {
            // The name contains the coordinate, e.g. "Fuel2634#TestRupture".
            int identifier = Integer.parseInt(ac.getPropertyName().substring(
                    "Fuel".length(), ac.getPropertyName().indexOf('#')));
            ((FuelElement) getElement(ChannelData.getRow(identifier),
                    ChannelData.getColumn(identifier))).testRupture();
            return;
        }
        if (!ac.getPropertyName().startsWith("Reactor#")) {
            return;
        }
        if (ac.getPropertyName().equals("Reactor#AZ5")) {
            shutdown();
            LOGGER.log(Level.INFO, "Received AZ-5 Command");
            return;
        }
        if (ac.getPropertyName().equals("Reactor#TriggerPromptExcursion")) {
            neutronFluxModel.setPromptExcursion(true);
            return;
        }
        if (ac.getPropertyName().equals("Reactor#TestPower")) {
            // The GUI states the test power for the whole core in MW, while
            // each fuel element adds its share to its own fission power.
            double totalTestPower = (double) ac.getValue();
            FuelElement.applyTestPower(totalTestPower / fuelElements.size());
            LOGGER.log(Level.INFO, "Additional test power set to "
                    + totalTestPower + " MW for the whole core.");
            return;
        }
        if (ac.getPropertyName().equals("Reactor#RPS")) {
            // translate boolean on/off into ControlCommand state
            if ((boolean) ac.getValue()) {
                rps = ControlCommand.AUTOMATIC;
            } else {
                rps = ControlCommand.MANUAL_OPERATION;
            }
            if (rps.equals(ControlCommand.MANUAL_OPERATION)) {
                rpsActive = false; // skip the need for reset when turning off
                rpsCriteria.release(false);
            } else {
                // When switching on, check conditions if reactor can be
                // started up, otherwise block immediately. The reset criteria
                // are not checked, so that the RPS can be switched on while
                // the reactor is in operation.
                if (rpsCriteria.recordTripByPresentAlarms()) {
                    rpsActive = true;
                    shutdown();
                }
            }
            return;
        }
        if (ac.getPropertyName().equals("Reactor#RPSReset")) {
            // allow reset only after rods are in and there's no neutron flux.
            if (rpsCriteria.isResetPossible()) {
                rpsActive = false;
            } else {
                LOGGER.log(Level.INFO, "Command refused, RPS still active.");
            }
            rpsCriteria.release(rpsActive);
        }
        if (ac.getPropertyName().equals("Reactor#GlobalControlEnabled")) {
            if (!rpsActive) {
                if ((boolean) ac.getValue()) {
                    // Request of turning it on
                    if (neutronFluxModel.getYNeutronFlux() <= 1.0) {
                        LOGGER.log(Level.INFO, "Command refused, global " + 
                                "control needs at least 1 %N.");
                    } else {
                        globalControlEnabled = true;
                    }
                } else {
                    globalControlEnabled = false;
                }
                if (!globalControlEnabled) { // also switch off TPC
                    thermalPowerCorrectionEnabled = false;
                }
            } else if ((boolean) ac.getValue()) {
                // rps is present and trying to switch on global control:
                LOGGER.log(Level.INFO, "Command refused due to RPS active");
            }
            return;
        }
        if (ac.getPropertyName().equals("Reactor#GlobalControlAuto")) {
            // Button press to start control operation
            if (globalControlRodsAvailable && globalControlEnabled) {
                globalControlActive = true;
                LOGGER.log(Level.INFO, "Global Control activated.");
            } else {
                LOGGER.log(Level.INFO, "Command refused (not enabled or no"
                        + " rods in auto mode).");
            }
            return;
        }
        if (ac.getPropertyName().equals("Reactor#GlobalControlTransient")) {
            // do not accept enabling without enabled system, so its sure it 
            // never starts with transient.
            if (globalControlEnabled) {
                globalControlTransient = (boolean) ac.getValue();
                LOGGER.log(Level.INFO, "Global Control Transient: "
                        + globalControlTransient);
            } else {
                LOGGER.log(Level.INFO, "Command refused (Global Control not "
                        + "enabled.");
            }
            return;
        }
        if (ac.getPropertyName().equals("Reactor#OperatorEnable")) {
            if (globalControlEnabled) {
                operatorEnabled = true;
                LOGGER.log(Level.INFO, "Operator enabled.");
            } else {
                LOGGER.log(Level.INFO, "Command refused, the operator "
                        + "requires enabled global control.");
            }
            return;
        }
        if (ac.getPropertyName().equals("Reactor#LocalControlEnabled")) {
            if (!rpsActive) {
                localControlEnabled = (boolean) ac.getValue();
            } else if ((boolean) ac.getValue()) {
                // rps is present and trying to switch on global control:
                LOGGER.log(Level.INFO, "Command refused due to RPS active");
            }
            return;
        }
        if (ac.getPropertyName().equals("Reactor#LocalControlAuto")) {
            // Button press to start control operation
            if (localControlEnabled) {
                localControlActive = true;
                LOGGER.log(Level.INFO, "Local Control activated.");
            } else {
                LOGGER.log(Level.INFO, "Command refused (not enabled yet).");
            }
            return;
        }
        if (ac.getPropertyName().equals("Reactor#ThermalPowerCorrection")) {
            // Button press to start control operation
            if (globalControlActive) {
                if ((boolean) ac.getValue()) {
                    if (!thermalPowerCorrectionEnabled
                            && neutronFluxModel.getYNeutronFlux() > 10.0) {
                        thermalPowerCorrectionEnabled = true;
                        LOGGER.log(Level.INFO, "Thermal Power Correction "
                                + "enabled.");
                    } else if (!thermalPowerCorrectionEnabled) {
                        LOGGER.log(Level.INFO, "Command refused, not available "
                                + "on low neutron flux level.");
                    }
                } else if (thermalPowerCorrectionEnabled) {
                    thermalPowerCorrectionEnabled = false;
                    LOGGER.log(Level.INFO, "Thermal Power Correction "
                            + "sucessfully deactivated.");
                }
            } else {
                LOGGER.log(Level.INFO, "Command refused, global control is "
                        + "not active but required.");
            }
            return;
        }
        int identifier, x, y;
        boolean value;

        switch (ac.getPropertyName()) {
            case "Reactor#RodSelect": // Manual selection of single rod
                identifier = (int) ac.getValue();
                x = identifier / 100;
                y = identifier % 100;
                rod = (ControlRod) getElement(x, y);
                rod.setSelected(!rod.isSelected());
                break;
            case "Reactor#RodAutoEnable": // Control Auto selection (both)
                identifier = (int) ac.getValue();
                x = identifier / 100;
                y = identifier % 100;
                rod = (ControlRod) getElement(x, y);
                if (rod.getRodType() == ChannelType.AUTOMATIC_CONTROLROD
                        && globalControlEnabled) {
                    rod.setAutomatic(true);
                } else if (rod.getRodType() == ChannelType.SHORT_CONTROLROD
                        && localControlEnabled) {
                    rod.setAutomatic(true);
                }
                break;
            case "Reactor#RodAutoDisable": // Global control Auto selection
                identifier = (int) ac.getValue();
                x = identifier / 100;
                y = identifier % 100;
                rod = (ControlRod) getElement(x, y);
                rod.setAutomatic(false);
                break;
            case "Reactor#RodSelectAllManual": // not used anymore, bad idea
                for (ControlRod cRod : controlRods) {
                    if (cRod.getRodType() == ChannelType.MANUAL_CONTROLROD
                            && !cRod.isSelected()) {
                        cRod.setSelected(true);
                    }
                }
                break;
            case "Reactor#RodSelectAllAutomatic":
                for (ControlRod cRod : controlRods) {
                    if (cRod.getRodType() == ChannelType.AUTOMATIC_CONTROLROD
                            && !cRod.isSelected()) {
                        cRod.setSelected(true);
                    }
                }
                break;
            case "Reactor#RodSelectAllShort":
                for (ControlRod cRod : controlRods) {
                    if (cRod.getRodType() == ChannelType.SHORT_CONTROLROD
                            && !cRod.isSelected()) {
                        cRod.setSelected(true);
                    }
                }
                break;
            case "Reactor#RodSelectNone":
                for (ControlRod cRod : controlRods) {
                    if (cRod.isSelected()) {
                        cRod.setSelected(false);
                    }
                }
                break;
            case "Reactor#IncreaseRodSpeed":
                if (rpsActive) {
                    LOGGER.log(Level.INFO, "Command refused due to RPS active");
                    return;
                }
                for (ControlRod cRod : controlRods) {
                    if (cRod.isSelected()) {
                        cRod.rodSpeedIncrease();
                    }
                }
                break;
            case "Reactor#DecreaseRodSpeed":
                if (rpsActive) {
                    LOGGER.log(Level.INFO, "Command refused due to RPS active");
                    return;
                }
                for (ControlRod cRod : controlRods) {
                    if (cRod.isSelected()) {
                        cRod.rodSpeedDecrease();
                    }
                }
                break;
            case "Reactor#RodStop":
                if (rpsActive) {
                    LOGGER.log(Level.INFO, "Command refused due to RPS active");
                    return;
                }
                // This command stops all selected control rods 
                for (ControlRod cRod : controlRods) {
                    if (cRod.isSelected()) {
                        cRod.getSwi().setStop();
                    }
                }
                break;
            case "Reactor#RodManualUp":
                if (rpsActive) {
                    LOGGER.log(Level.INFO, "Command refused due to RPS active");
                    return;
                }
                // this event passes the new switch state.
                value = (boolean) ac.getValue();
                // All selected rods (and only those) will either be 
                // stopped on button out or moved up, out of core on button in.
                for (ControlRod cRod : controlRods) {
                    if (cRod.isSelected()) {
                        if (value) {
                            cRod.getSwi().setInputMin();
                        } else {
                            cRod.getSwi().setStop();
                        }
                    }
                }
                break;
            case "Reactor#RodManualDown":
                if (rpsActive) {
                    LOGGER.log(Level.INFO, "Command refused due to RPS active");
                    return;
                }
                // this event passes the new switch state.
                value = (boolean) ac.getValue();
                // All selected rods (and only those) will either be 
                // stopped on button out or moved down into core on button in.
                for (ControlRod cRod : controlRods) {
                    if (cRod.isSelected()) {
                        if (value) {
                            cRod.getSwi().setInputMax();
                        } else {
                            cRod.getSwi().setStop();
                        }
                    }
                }
                break;
        }
    }

    public void init() {
        int idx, jdx;
        int evapId, evapX, evapY;
        FuelElement fe;
        EvaporatorElement evp;

        neutronFluxModel.setInitialConditions(100, 80.144, 0);

        setpointNeutronFlux.setLowerLimit(0.0);
        setpointNeutronFlux.setUpperLimit(120.0);
        setpointTargetNeutronFlux.setLowerLimit(1.0);
        setpointTargetNeutronFlux.setUpperLimit(110.0);
        setpointTargetNeutronFlux.setMaxRate(2.0);

        runner.submit(setpointNeutronFlux);
        runner.submit(setpointTargetNeutronFlux);

        // Initialize some fast access arrays so we dont need to search in
        // the arraylist if both indizies are given.
        for (idx = 0; idx < ChannelData.LENGTH; idx++) {
            for (jdx = 0; jdx < ChannelData.LENGTH; jdx++) {
                rodIndex[idx][jdx] = -1;
                fuelIndex[idx][jdx] = -1;
                evaporatorIndex[idx][jdx] = -1;
            }
        }

        // Iterate over known core structure and create rods and fuel
        for (idx = ChannelData.MIN_NUMBER; idx <= ChannelData.MAX_NUMBER; idx++) {
            for (jdx = ChannelData.MIN_NUMBER; jdx <= ChannelData.MAX_NUMBER; jdx++) {
                switch (ChannelData.getChannelType(idx, jdx)) {
                    case FUEL -> {
                        // Not all fuel elements do have an evaporator, it is 
                        // defined in ChannelData class which channels are also
                        // used by the water/steam logic.
                        if (ChannelData.isEvaporatorChannel(idx, jdx)) {
                            fe = new EvaporatorElement(idx, jdx);
                            evaporatorIndex[idx - ChannelData.MIN_NUMBER][jdx - ChannelData.MIN_NUMBER] = evaporatorElements.size();
                            evaporatorElements.add((EvaporatorElement) fe);
                        } else {
                            fe = new FuelElement(idx, jdx);
                        }
                        fuelIndex[idx - ChannelData.MIN_NUMBER][jdx - ChannelData.MIN_NUMBER] = fuelElements.size();
                        fuelElements.add(fe);
                    }
                    case AUTOMATIC_CONTROLROD -> {
                        rodIndex[idx - ChannelData.MIN_NUMBER][jdx - ChannelData.MIN_NUMBER] = controlRods.size();
                        controlRods.add(new ControlRod(
                                idx, jdx, ChannelType.AUTOMATIC_CONTROLROD));
                        controlRods.get(controlRods.size() - 1).setAffectionRadius(4.5);
                    }
                    case SHORT_CONTROLROD -> {
                        rodIndex[idx - ChannelData.MIN_NUMBER][jdx - ChannelData.MIN_NUMBER] = controlRods.size();
                        controlRods.add(new ControlRod(
                                idx, jdx, ChannelType.SHORT_CONTROLROD));
                        controlRods.get(controlRods.size() - 1).setAffectionRadius(8.2);
                    }
                    case MANUAL_CONTROLROD -> {
                        rodIndex[idx - ChannelData.MIN_NUMBER][jdx - ChannelData.MIN_NUMBER] = controlRods.size();
                        controlRods.add(new ControlRod(
                                idx, jdx, ChannelType.MANUAL_CONTROLROD));
                        controlRods.get(controlRods.size() - 1).setAffectionRadius(3.8);
                    }
                }
            }
        }

        // Iterate over all created fuel channels and connect them with the 
        // corresponding evaporator.
        for (FuelElement f : fuelElements) {
            // Get the corresponding evaporator channel
            evapId = ChannelData.getEvaporatorChannel(f.getX(), f.getY());
            evapX = evapId / 100;
            evapY = evapId % 100;
            idx = evaporatorIndex[evapX - ChannelData.MIN_NUMBER][evapY - ChannelData.MIN_NUMBER];
            evp = evaporatorElements.get(idx);

            // make the evaporator element konwn to the fuel element.
            evp.addFuelElementToEvaporator(f);

            f.connectToEvaporator(evp.getEvapInNode());
        }

        // After links between evaporator and surrounding elements are set,
        // the steam/water part can be set up with its values
        for (EvaporatorElement evap : evaporatorElements) {
            evap.initEvaporator();
        }

        // Define controler input for automatic rods. e = -(setpoing - flux)
        // is negative, inserting rods means positive output values, removing is
        // negtive.
        // Use a limitation for positive or negative neutron flux rate on the
        // controller input value to prevent scram or shutoff. The excess
        // reactivity is limited the same way, so that the rods are not
        // withdrawn further when the flux does not rise anymore.
        for (ControlRod cRod : controlRods) {
            if (cRod.getRodType() == ChannelType.AUTOMATIC_CONTROLROD) {
                cRod.getController().addInputProvider(new DoubleSupplier() {
                    @Override
                    public double getAsDouble() {
                        if (!globalControlActive) {
                            // just hold the output of the controller. The rod
                            // is still in auto mode and manual override is 
                            // not possible.
                            return 0.0;
                        }
                        return - // Limit negative neutron rate
                                Math.max(-11 * (neutronFluxModel
                                        .getYNeutronRateFiltered() + 3.8),
                                        // Limit positive neutron rate
                                        Math.min(-11 * (neutronFluxModel
                                                .getYNeutronRateFiltered()
                                                - 4.5),
                                                // Limit excess reactivity
                                                Math.min(-11 * (reactivity
                                                        - rodAbsorption
                                                        - MAX_EXCESS_REACTIVITY),
                                                        (setpointNeutronFlux
                                                                .getOutput()
                                                        - neutronFluxModel
                                                                .getYNeutronFlux()))));
                    }
                });
                cRod.getController().setMaxOutput(7.4);
                cRod.getController().setParameterK(2.5);
                cRod.getController().setParameterTN(20);
                cRod.getController().setName("Reactor#GlobalControl"
                        + (100 * cRod.getX() + cRod.getY()));
            }
        }

        // Local control: This is used for kind of balance control. It uses the
        // short rods to keep the overall distribution of neutron kind of equal
        // in all 4 quadrants of the core.
        ((ControlRod) getElement(28, 28))
                .getController().addInputProvider(new DoubleSupplier() {
                    @Override
                    public double getAsDouble() {
                        if (!localControlActive) {
                            // just hold the output of the controller.
                            return 0.0;
                        }
                        return averageAffection - localAffections[0];
                    }
                });
        ((ControlRod) getElement(34, 28))
                .getController().addInputProvider(new DoubleSupplier() {
                    @Override
                    public double getAsDouble() {
                        if (!localControlActive) {
                            // just hold the output of the controller.
                            return 0.0;
                        }
                        return averageAffection - localAffections[1];
                    }
                });
        ((ControlRod) getElement(28, 34))
                .getController().addInputProvider(new DoubleSupplier() {
                    @Override
                    public double getAsDouble() {
                        if (!localControlActive) {
                            // just hold the output of the controller.
                            return 0.0;
                        }
                        return averageAffection - localAffections[2];
                    }
                });
        ((ControlRod) getElement(34, 34))
                .getController().addInputProvider(new DoubleSupplier() {
                    @Override
                    public double getAsDouble() {
                        if (!localControlActive) {
                            // just hold the output of the controller.
                            return 0.0;
                        }
                        return averageAffection - localAffections[3];
                    }
                });

        for (ControlRod cRod : controlRods) {
            if (cRod.getRodType() == ChannelType.SHORT_CONTROLROD) {
                cRod.getController().setMaxOutput(7.2);
                cRod.getController().setParameterK(0);
                cRod.getController().setParameterTN(40);
                cRod.getController().setName("Reactor#LocalControl"
                        + (100 * cRod.getX() + cRod.getY()));
            }
        }

        // Sum up to get the max possible absorption with all rods inserted.
        for (ControlRod rod : controlRods) {
            maxAbsorption += rod.getMaxAbsorption();
        }

        for (ControlRod rod : controlRods) {
            rod.initAffection(fuelElements);
        }

        // Initialize the static radial power distribution weights so the core
        // center generates more power than the edges.
        FuelElement.initRadialWeights(fuelElements);

        // Make the temperature of the downcomers available to all fuel elements
        // by passing the reference to the array to the fuel elements.
        for (EvaporatorElement evap : evaporatorElements) {
            evap.setDowncomerTemperatureReference(downcomerTemperature);
        }

        downcomerTemperature[0] = 260;
        downcomerTemperature[1] = 260;

        setpointPowerGradient.setUpperLimit(0.35);
        setpointPowerGradient.setMaxRate(0.06);
        setpointPowerGradient.forceOutputValue(0.2); // initial value

        runner.submit(setpointPowerGradient);

        initRpsCriteria();

        // Define alarms and consequences
        ValueAlarmMonitor am;
        am = new ValueAlarmMonitor();
        am.setName("NeutronRate");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return neutronFluxModel.getYNeutronRate();
            }
        });
        am.defineAlarm(5.5, AlarmState.MAX1);
        am.defineAlarm(4.0, AlarmState.HIGH2);
        am.defineAlarm(2.5, AlarmState.HIGH1);
        am.defineAlarm(-2.5, AlarmState.LOW1);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                triggerAutoShutdown("NeutronRate", AlarmState.MAX1);
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("Reactivity");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return neutronFluxModel.getYReactivity();
            }
        });
        am.defineAlarm(0.0034, AlarmState.MAX1);
        am.defineAlarm(0.0026, AlarmState.HIGH2);
        am.defineAlarm(0.0018, AlarmState.HIGH1);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                triggerAutoShutdown("Reactivity", AlarmState.MAX1);
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);
    }

    /**
     * A value that does not show the idle heat but goes from 0 to 3200.
     *
     * @return value in Megawatts
     */
    public double getThermalPowerDisplayed() {
        return thermalPowerDisplay;
    }

    /**
     * Makes the connection from the thermal layout class to the dynamic model
     * of the thermal hydraulic behavior of the fuel rods. This gets called in
     * the initialization of the thermal layout while connecting all those
     * elements.
     *
     * @param loop Identifies loop number (1 or 2)
     * @param distributorNode
     * @param drumNode
     * @param poolNode To pressure suppression pool (for leaks)
     */
    public void initConnectLoop(int loop,
            HeatNode distributorNode, PhasedClosedSteamedReservoir steamDrum,
            PhasedNode poolNode) {
        // Iterate through all generated fuel elements and call for those which
        // loop number matches
        for (EvaporatorElement evp : evaporatorElements) {
            if (evp.getLoop() == loop) {
                evp.connectTo(distributorNode, steamDrum, poolNode);
            }
        }
    }

    public ReactorElement getElement(int x, int y) {
        if (x < 20 || x > 42 || y < 20 || y > 42) {
            return null; // invalid range
        }
        x = x - 20; // index in array starts with 0 for element nr. 20.
        y = y - 20;
        if (rodIndex[x][y] >= 0) {
            return controlRods.get(rodIndex[x][y]);
        } else if (fuelIndex[x][y] >= 0) {
            return fuelElements.get(fuelIndex[x][y]);
        }
        return null;
    }

    @Override
    public void updateNotification(String propertyName) {

    }

    /**
     * Can be invoked by this or externally, this is the RPS (reactor protection
     * system) shutdown command that is supposed to turn off the reactor. It can
     * be overridden however.
     *
     * @param alarm name of the alarm that triggers the shutdown, which has to
     * be defined as a trip criterion in initRpsCriteria()
     * @param state alarm state of that trip criterion
     */
    public void triggerAutoShutdown(String alarm, AlarmState state) {
        if (rps.equals(ControlCommand.MANUAL_OPERATION)) {
            return;
        }
        rpsCriteria.recordTrip(alarm + state);
        shutdown();
        rpsActive = true;
    }

    /**
     * Shutdown makes all rods move into the core immediately with maximum speed
     * (this is the AZ5 command).
     */
    private void shutdown() {
        if (globalControlEnabled) {
            LOGGER.log(Level.INFO, "Deactivated Global Control (Shutdown)");
        }
        globalControlEnabled = false;
        if (localControlEnabled) {
            LOGGER.log(Level.INFO, "Deactivated Local Control (Shutdown)");
        }
        localControlEnabled = false;
        if (thermalPowerCorrectionEnabled) {
            LOGGER.log(Level.INFO, "Deactivated Thermal Power Correction"
                    + " (Shutdown)");
        }
        thermalPowerCorrectionEnabled = false;
        for (ControlRod c : controlRods) {
            c.setAutomatic(false);
            c.rodSpeedMax();
            if (c.getRodType() == ChannelType.SHORT_CONTROLROD) {
                // Short control rods need to be pushed upwards into the core.
                // As they do not have any effect in positions lower than 3.0
                // meters, they will not be moved but stopped in their 
                // current position. 
                if (c.getSwi().getOutput() <= 2.8) {
                    c.getSwi().setStop();
                } else {
                    c.getSwi().setInputMin(); // pull upwards
                }
            } else {
                c.getSwi().setInputMax(); // fully insert
            }
        }
    }

    /**
     * Runs the operator, which is a hidden test aid that takes over the task
     * of a human operator to keep the automatic rods of the global control
     * within their control range by moving the manual rods. As the automatic
     * rods compensate any reactivity change, their average position shows how
     * much control range is left. When it falls below OPERATOR_WITHDRAW_BELOW,
     * the operator withdraws one manual rod completely, and when it rises
     * above OPERATOR_INSERT_ABOVE, the operator inserts one manual rod
     * completely, so that the automatic rods move back into their range while
     * the manual rod travels. If they are still outside of the range after
     * OPERATOR_ACTION_INTERVAL_CYCLES and do not move back yet, the operator
     * moves the next rod.
     * <p>
     * The operator withdraws a rod in the quadrant with the lowest affection
     * sum and inserts a rod in the quadrant with the highest one, using the
     * same quadrants as the local control. Within the quadrant, it takes the
     * rod whose neighborhood has the lowest or highest affection, which keeps
     * the withdrawn rods spread over the core and the power distribution
     * balanced. A moved rod is selected for
     * OPERATOR_SELECTION_CYCLES as a marker on the GUI, which also means that
     * a manual rod command of the user moves this rod as well during this
     * time.
     * <p>
     * The operator is switched off as soon as the global control is disabled,
     * which also happens on a shutdown of the reactor. It only acts while the
     * global control is active, because the automatic rods do not move
     * otherwise.
     * <p>
     * LLM code generated with Claude Opus 5.5
     *
     * @param avgPositionActiveAutomatic average position of the automatic
     * rods that are in automatic mode in meters, NaN if there is none
     */
    private void runOperator(double avgPositionActiveAutomatic) {
        // The markers are counted down independently of the operator state,
        // so that no rod stays selected after the operator was switched off.
        Iterator<Map.Entry<ControlRod, Integer>> selectionIterator
                = operatorSelectedRods.entrySet().iterator();
        while (selectionIterator.hasNext()) {
            Map.Entry<ControlRod, Integer> selection = selectionIterator.next();
            int remainingCycles = selection.getValue() - 1;
            if (remainingCycles <= 0) {
                selection.getKey().setSelected(false);
                selectionIterator.remove();
            } else {
                selection.setValue(remainingCycles);
            }
        }

        if (operatorEnabled && !globalControlEnabled) {
            operatorEnabled = false;
            LOGGER.log(Level.INFO, "Operator disabled together with global "
                    + "control.");
        }
        if (!operatorEnabled) {
            return;
        }

        double previousAvgPosition = operatorPreviousAvgPosition;
        operatorPreviousAvgPosition = avgPositionActiveAutomatic;
        if (operatorCyclesSinceAction < OPERATOR_ACTION_INTERVAL_CYCLES) {
            operatorCyclesSinceAction++;
        }
        if (operatorCyclesSinceAction < OPERATOR_ACTION_INTERVAL_CYCLES
                || !globalControlActive || selectedAutoRods < 1) {
            return;
        }

        // A manual rod takes more than 30 seconds for its full travel, so
        // the automatic rods are usually still outside of their range when
        // the action interval has passed. The operator therefore only moves
        // the next rod while the automatic rods are not yet moving back,
        // because further rods would otherwise add up to an overshoot which
        // can end in a shutdown by the neutron rate.
        boolean withdraw;
        if (avgPositionActiveAutomatic < OPERATOR_WITHDRAW_BELOW) {
            if (avgPositionActiveAutomatic > previousAvgPosition) {
                return;
            }
            withdraw = true;
        } else if (avgPositionActiveAutomatic > OPERATOR_INSERT_ABOVE) {
            if (avgPositionActiveAutomatic < previousAvgPosition) {
                return;
            }
            withdraw = false;
        } else {
            return;
        }

        // The rod is chosen from the quadrant whose affection sum deviates
        // most in the direction that the action corrects, and within this
        // quadrant by the affection of its neighborhood. Rods on the center
        // lines belong to two or four quadrants and get their average. Rods
        // whose target is already the end stop in the desired direction are
        // excluded, which also excludes the rods that are still travelling
        // after a previous action.
        ControlRod chosenRod = null;
        double chosenQuadrantRank = 0.0;
        double chosenSurroundingRank = 0.0;
        for (ControlRod rod : controlRods) {
            if (rod.getRodType() != ChannelType.MANUAL_CONTROLROD) {
                continue;
            }
            double targetPosition = rod.getSwi().getInput();
            if (withdraw
                    && targetPosition <= ControlRod.POSITION_UPPER_END_STOP) {
                continue;
            }
            if (!withdraw
                    && targetPosition >= ControlRod.POSITION_LOWER_END_STOP) {
                continue;
            }
            double quadrantSum = 0.0;
            int quadrantCount = 0;
            if (rod.getX() <= ChannelData.CENTER
                    && rod.getY() <= ChannelData.CENTER) {
                quadrantSum += localAffections[0];
                quadrantCount++;
            }
            if (rod.getX() >= ChannelData.CENTER
                    && rod.getY() <= ChannelData.CENTER) {
                quadrantSum += localAffections[1];
                quadrantCount++;
            }
            if (rod.getX() <= ChannelData.CENTER
                    && rod.getY() >= ChannelData.CENTER) {
                quadrantSum += localAffections[2];
                quadrantCount++;
            }
            if (rod.getX() >= ChannelData.CENTER
                    && rod.getY() >= ChannelData.CENTER) {
                quadrantSum += localAffections[3];
                quadrantCount++;
            }
            double quadrantAffection = quadrantSum / quadrantCount;
            double surroundingAffection = rod.getSurroundingAffection();
            // For a withdrawal, the lowest values are preferred, for an
            // insertion the highest, so the values are compared negated.
            double quadrantRank = quadrantAffection;
            double surroundingRank = surroundingAffection;
            if (!withdraw) {
                quadrantRank = -quadrantAffection;
                surroundingRank = -surroundingAffection;
            }
            if (chosenRod == null
                    || quadrantRank < chosenQuadrantRank
                    || (quadrantRank == chosenQuadrantRank
                    && surroundingRank < chosenSurroundingRank)) {
                chosenRod = rod;
                chosenQuadrantRank = quadrantRank;
                chosenSurroundingRank = surroundingRank;
            }
        }
        if (chosenRod == null) {
            return; // all manual rods already move towards this end stop
        }

        if (withdraw) {
            chosenRod.getSwi().setInputMin();
        } else {
            chosenRod.getSwi().setInputMax();
        }
        operatorCyclesSinceAction = 0;
        if (!chosenRod.isSelected()
                || operatorSelectedRods.containsKey(chosenRod)) {
            chosenRod.setSelected(true);
            operatorSelectedRods.put(chosenRod, OPERATOR_SELECTION_CYCLES);
        }
        if (withdraw) {
            LOGGER.log(Level.INFO, "Operator withdraws manual rod "
                    + (100 * chosenRod.getX() + chosenRod.getY()));
        } else {
            LOGGER.log(Level.INFO, "Operator inserts manual rod "
                    + (100 * chosenRod.getX() + chosenRod.getY()));
        }
    }

    /**
     * Called from the thermal layout as soon as the temperature in the down
     * pipes from drum to MCPs is known, will be used by all the fuel cells to
     * determine the thermal lift.
     *
     * @param value Temperature in K
     * @param loopIndex 0: Loop 1, 1: Loop 2
     */
    public void setDowncomerTemperature(double value, int loopIndex) {
        downcomerTemperature[loopIndex] = value;
    }

    /**
     * Sets the concentration of a material in the water of all fuel channels
     * before the simulation starts. Called from the thermal layout, which adds
     * the materials to the network.
     * <p>
     * LLM code generated with Claude Opus 5.5.
     *
     * @param materialName Name of the material, see WaterChemistry
     * @param concentration Concentration in the unit of the material
     */
    public void setInitialConcentration(String materialName,
            double concentration) {
        for (EvaporatorElement evap : evaporatorElements) {
            evap.setInitialConcentration(materialName, concentration);
        }
    }

    /**
     * Called from the thermal layout in each cycle after the pumps and valves
     * were updated and before the solver runs, so that the thermal lift of all
     * evaporators uses the power and the pump state of the same cycle.
     * <p>
     * LLM code generated with Claude Opus 5.5.
     *
     * @param forcedFlowFactor One value per loop, 1.0 without main circulation
     * pumps and 0.0 if they deliver the flow of full load
     */
    public void updateThermalLift(double[] forcedFlowFactor) {
        for (EvaporatorElement evap : evaporatorElements) {
            evap.updateThermalLift(forcedFlowFactor[evap.getLoop() - 1]);
        }
    }

    /**
     * Defines all criteria of the RPS. Each alarm that calls
     * triggerAutoShutdown needs a trip criterion here, because the alarm system
     * only triggers the shutdown once when the alarm occurs and the reset has
     * to be refused as long as the alarm is present. The reset criteria make
     * sure that the reactor is shut down before the RPS can be reset.
     * <p>
     * LLM code generated with Claude Opus 5.6
     */
    private void initRpsCriteria() {
        rpsCriteria = new ProtectionCriteria("ReactorProtection",
                alarmManager);
        rpsCriteria.addTripCriterion("Loop1Flow", AlarmState.MIN1);
        rpsCriteria.addTripCriterion("Loop2Flow", AlarmState.MIN1);
        rpsCriteria.addTripCriterion("Drum1Level", AlarmState.MAX1);
        rpsCriteria.addTripCriterion("Drum2Level", AlarmState.MAX1);
        rpsCriteria.addTripCriterion("Drum1Level", AlarmState.MIN1);
        rpsCriteria.addTripCriterion("Drum2Level", AlarmState.MIN1);
        rpsCriteria.addTripCriterion("Drum1Pressure", AlarmState.MAX1);
        rpsCriteria.addTripCriterion("Drum2Pressure", AlarmState.MAX1);
        rpsCriteria.addTripCriterion("Feed1Pressure", AlarmState.MIN1);
        rpsCriteria.addTripCriterion("Feed2Pressure", AlarmState.MIN1);
        rpsCriteria.addTripCriterion("HotwellLevel", AlarmState.MAX1);
        rpsCriteria.addTripCriterion("HotwellLevel", AlarmState.MIN1);
        rpsCriteria.addTripCriterion("CondenserCoolantFlow", AlarmState.MIN1);
        rpsCriteria.addTripCriterion("NeutronRate", AlarmState.MAX1);
        rpsCriteria.addTripCriterion("Reactivity", AlarmState.MAX1);
        rpsCriteria.addTripCriterion("ReactorAutoRodsPosition",
                AlarmState.MAX1);
        rpsCriteria.addResetCriterion("RodsNotInserted",
                () -> avgRodPosition < RPS_RESET_ROD_POSITION);
        rpsCriteria.addResetCriterion("NeutronFluxPresent",
                () -> neutronFluxModel.getYNeutronFlux()
                > RPS_RESET_NEUTRON_FLUX);
    }

    /**
     * Get the state of the reactor. This must never be true as RBMKs can not
     * explode.
     *
     * @return true after disaster happened
     */
    public boolean isExploded() {
        return exploded;
    }

    /**
     * LLM code generated with Claude Opus 5.6
     *
     * @return true while at least one fuel channel is ruptured, which breaks
     * the burst disc of the reactor in ThermalLayout
     */
    public boolean hasRupturedChannel() {
        for (FuelElement f : fuelElements) {
            if (f.isRuptured()) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void registerController(ModelListener controller) {
        // Will be called after init() - note that it is the other way round in
        // the ThermalLayout!
        super.registerController(controller);
        for (ControlRod r : controlRods) {
            r.registerSignalListener(controller);
        }
    }

    @Override
    public void registerParameterOutput(ValueHandler output) {
        super.registerParameterOutput(output);
        setpointTargetNeutronFlux.registerParameterHandler(output);
        setpointNeutronFlux.registerParameterHandler(output);
        setpointPowerGradient.registerParameterHandler(output);
        for (ControlRod r : controlRods) {
            r.registerValueHandler(output);
        }
        for (FuelElement f : fuelElements) {
            f.registerValueHandler(output);
        }
    }

    public NeutronFluxModel getNeutronModel() {
        return neutronFluxModel;
    }

    @Override
    public void saveTo(SaveGame save) {
        // Generate a save object containint the reactor state
        ReactorState s = new ReactorState();
        for (int idx = 0; idx < 8; idx++) {
            s.setxNeutronFluxModel(
                    neutronFluxModel.getStateSpaceVariable(idx), idx);
        }
        for (int idx = 0; idx < 3; idx++) {
            s.setxXenonModel(
                    xenonModel.getStateSpaceVariable(idx), idx);
        }
        for (int idx = 0; idx < 4; idx++) {
            s.setxGraphiteModel(
                    graphiteModel.getStateSpaceVariable(idx), idx);
        }
        s.setRps(rps);
        s.setRpsActive(rpsActive);
        s.setRpsFrozenCriteria(rpsCriteria.getFrozenCriteria());
        s.setGlobalControlEnabled(globalControlEnabled);
        s.setGlobalControlActive(globalControlActive);
        s.setGlobalControlTransient(globalControlTransient);
        s.setLocalControlEnabled(localControlEnabled);
        s.setLocalControlActive(localControlActive);
        s.setThermalPowerCorrectionEnabled(thermalPowerCorrectionEnabled);
        s.setThermalPowerCorrection(thermalPowerCorrection);
        s.setCoreTemp(coreTemp);
        s.setVoiding(voiding);

        for (ControlRod r : controlRods) {
            // generate RodState object and pass it to each control rod.
            RodState rs = new RodState();
            r.writeToRodStateObject(rs);
            s.getRodStates().add(rs);
        }

        for (FuelElement f : fuelElements) {
            // generate FuelElement object and pass it to each fuel rod.
            FuelState fs = new FuelState();
            f.writeToFuelStateObject(fs);
            s.getFuelStates().add(fs);
        }

        save.addReactorState(s);

        // Add setpoint object properties
        save.addRunnerState("reactorRunner",
                runner.getCurrentAutomationCondition());
    }

    @Override
    public void load(SaveGame save) {
        exploded = false;

        ReactorState rs = save.getReactorState();

        for (int idx = 0; idx < 8; idx++) {
            neutronFluxModel.setStateSpaceVariable(idx, rs.getxNeutronFluxModel(idx));
        }
        // The global control reads the excess reactivity from these fields
        // before the first cycle after loading calculates them, and the
        // reactivity is not calculated at all in that cycle. Without restoring
        // them from the loaded inputs of the neutron flux model, the control
        // would see the values from before loading and move the automatic
        // rods at full speed.
        rodAbsorption = rs.getxNeutronFluxModel(4);
        reactivity = rs.getxNeutronFluxModel(5);
        neutronFluxModel.setPromptExcursion(false);
        for (int idx = 0; idx < 3; idx++) {
            xenonModel.setStateSpaceVariable(idx, rs.getxXenonModel(idx));
        }
        for (int idx = 0; idx < 4; idx++) {
            graphiteModel.setStateSpaceVariable(idx, rs.getxGraphiteModel(idx));
        }
        // The first run after loading does not update choked, because it
        // uses the loaded inputs of the neutron flux model, and the xenon
        // model gets choked as its input in that run as well.
        choked = graphiteModel.isChoked();
        rps = rs.getRps();
        rpsActive = rs.isRpsActive();
        rpsCriteria.restore(rs.getRpsFrozenCriteria(), rpsActive);
        globalControlEnabled = rs.isGlobalControlEnabled();
        globalControlActive = rs.isGlobalControlActive();
        globalControlTransient = rs.isGlobalControlTransient();
        localControlEnabled = rs.isLocalControlEnabled();
        localControlActive = rs.isLocalControlActive();
        thermalPowerCorrectionEnabled = rs.isThermalPowerCorrectionEnabled();
        thermalPowerCorrection = rs.getThermalPowerCorrection();
        // those values get assigned from previous cycle from thermal layout.
        // as there is no previous cycle, we need to restore them.
        coreTemp = rs.getCoreTemp();
        updateTemperatureReactivity(); // writes temperatureReactivity
        voiding = rs.getVoiding();
        updateVoidingReactivity();

        for (int idx = 0; idx < controlRods.size(); idx++) {
            // get RodState object and pass it to each control rod.
            controlRods.get(idx).applyRodState(rs.getRodStates().get(idx));
        }

        for (int idx = 0; idx < fuelElements.size(); idx++) {
            fuelElements.get(idx).applyFuelState(rs.getFuelStates().get(idx));
        }

        // sot old-variables to trigger all those property change events.
        oldGlobalControlTransient = !globalControlTransient;
        oldGlobalControlActive = !globalControlActive;
        oldGlobalControlEnabled = !globalControlEnabled;
        oldLocalControlActive = !localControlActive;
        oldLocalControlEnabled = !localControlEnabled;
        oldThermalPowerCorrectionEnabled = !thermalPowerCorrectionEnabled;
        oldRpsActive = !rpsActive;
        oldRps = null;
        oldAutoRodsPositionAlarmState = null;
        oldAutoRodsPositionState = null;

        // write back setpoint object states
        runner.setRunnablesAutomationCondition(
                save.getRunnerState("reactorRunner"));

        useLoadedValues = true;
    }
}
