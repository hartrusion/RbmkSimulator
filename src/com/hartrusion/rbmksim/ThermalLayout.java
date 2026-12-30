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
import com.hartrusion.control.AbstractController;
import com.hartrusion.control.AutomationRunner;
import com.hartrusion.control.ControlCommand;
import com.hartrusion.control.Integrator;
import com.hartrusion.control.PControl;
import com.hartrusion.control.PIControl;
import com.hartrusion.control.PIDControl;
import com.hartrusion.control.Setpoint;
import com.hartrusion.control.TwoPointControl;
import com.hartrusion.modeling.assemblies.HeatExchangerNoMass;
import com.hartrusion.modeling.automated.HeatValve;
import com.hartrusion.modeling.automated.HeatValveControlled;
import com.hartrusion.modeling.assemblies.PhasedCondenserNoMass;
import com.hartrusion.modeling.assemblies.PhasedHeatExchangerNoMass;
import com.hartrusion.modeling.assemblies.PhasedSuperheater;
import com.hartrusion.modeling.automated.BaseAutomatedValve;
import com.hartrusion.modeling.automated.DummyValve;
import com.hartrusion.modeling.automated.HeatFluidPump;
import com.hartrusion.modeling.automated.PhasedValve;
import com.hartrusion.modeling.automated.PhasedValveControlled;
import com.hartrusion.modeling.converters.PhasedHeatFluidConverter;
import com.hartrusion.modeling.general.AbstractElement;
import com.hartrusion.modeling.heatfluid.HeatClosedFluidTank;
import com.hartrusion.modeling.heatfluid.HeatEffortSource;
import com.hartrusion.modeling.heatfluid.HeatFlowSource;
import com.hartrusion.modeling.heatfluid.HeatFluidTank;
import com.hartrusion.modeling.heatfluid.HeatNode;
import com.hartrusion.modeling.heatfluid.HeatOrigin;
import com.hartrusion.modeling.heatfluid.HeatSimpleFlowResistance;
import com.hartrusion.modeling.heatfluid.HeatVolumizedFlowResistance;
import com.hartrusion.modeling.material.MaterialLayer;
import com.hartrusion.modeling.phasedfluid.PhasedClosedSteamedReservoir;
import com.hartrusion.modeling.phasedfluid.PhasedEffortSource;
import com.hartrusion.modeling.phasedfluid.PhasedTurbineStage;
import com.hartrusion.modeling.phasedfluid.PhasedNode;
import com.hartrusion.modeling.phasedfluid.PhasedOrigin;
import com.hartrusion.modeling.phasedfluid.Water;
import com.hartrusion.modeling.phasedfluid.PhasedSimpleFlowResistance;
import com.hartrusion.modeling.phasedfluid.PhasedThermalExchanger;
import com.hartrusion.modeling.phasedfluid.PhasedVolumizedFlowResistance;
import com.hartrusion.modeling.solvers.DomainAnalogySolver;
import com.hartrusion.mvc.ActionCommand;
import com.hartrusion.rbmksim.pump.AbstractThermalPump;
import com.hartrusion.rbmksim.pump.ThermalHeatFluidPump;
import com.hartrusion.rbmksim.pump.ThermalHeatFluidPumpSimple;
import java.beans.PropertyChangeEvent;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.DoubleSupplier;

/**
 * Describes the thermal process layout of the plant.
 *
 * <p>
 * Pump assembly: Define, init signal listener, connect suction and discharge
 * valves by getting the valve elements, call initCharacteristic to set
 * properties, set initial conditions if necessary, submit runnable to runner,
 * redirect received user actions to assembly.
 * <p>
 * Control Loops: Define as P or PI or whatever, submit runnable to runner, add
 * new DataProvider to define method that gets input value, set parameters,
 *
 *
 * @author Viktor Alexander Hartung
 */
public class ThermalLayout extends Subsystem implements Runnable {

    // Reference to the used reactor core part
    private ReactorCore core;

    // Reference to the turbine class that holds the network elements and 
    // controls for the turbine that are not part of the steam flow.
    private Turbine turbine;

    // <editor-fold defaultstate="collapsed" desc="Model elements declaration and array instantiation">
    // Cold condensate storage
    private final HeatFluidTank makeupStorage;
    private final HeatNode makeupStorageDrainCollector;
    private final HeatNode makeupStorageOut;
    private final ThermalHeatFluidPump[] makeupPumps
            = new ThermalHeatFluidPump[2];
    private final HeatNode makeupPumpsOut;
    private final HeatOrigin makeupOrigin;
    private final HeatNode makeupOriginNode;
    private final HeatFlowSource makeupFillDrainSource;
    private final DummyValve makeupFillValve;
    private final DummyValve makeupDrainValve;

    // Coolant system
    private final HeatOrigin coolantOrigin;
    private final HeatNode coolantOriginNode;
    private final ThermalHeatFluidPumpSimple coolantAuxPump;
    private final HeatNode coolantAuxNode;
    private final ThermalHeatFluidPumpSimple[] coolantMainPumps
            = new ThermalHeatFluidPumpSimple[4];
    private final HeatNode coolantMainNode;
    private final HeatValve coolantMainToAux;
    private final HeatOrigin coolantSink;
    private final HeatNode coolantSinkNode;

    private final PhasedNode[] mainSteamDrumNode = new PhasedNode[2];
    private final PhasedValve[] mainSteamShutoffValve = new PhasedValve[2];
    private final PhasedNode[] mainSteam = new PhasedNode[2];

    private final PhasedClosedSteamedReservoir[] loopSteamDrum
            = new PhasedClosedSteamedReservoir[2];
    private final PhasedNode[] loopNodeDrumWaterOut = new PhasedNode[2];
    private final PhasedNode[] loopNodeDrumBlowdownOut = new PhasedNode[2];
    private final PhasedHeatFluidConverter[] loopFromDrumConverter
            = new PhasedHeatFluidConverter[2];
    private final PhasedHeatFluidConverter[] loopFromDrumBlowdownConverter
            = new PhasedHeatFluidConverter[2];
    private final HeatNode[] loopNodeDrumBlowdownHeatOut = new HeatNode[2];
    private final HeatNode[] loopFeedwaterIn = new HeatNode[2];
    private final HeatVolumizedFlowResistance[] loopDownflow
            = new HeatVolumizedFlowResistance[2];
    private final HeatNode[] loopCollector = new HeatNode[2];
    private final ThermalHeatFluidPump[][] loopMcpAssembly
            = new ThermalHeatFluidPump[2][4];
    private final HeatNode[][] loopTrimNode = new HeatNode[2][4];
    private final HeatValve[][] loopTrimValve = new HeatValve[2][4];
    private final HeatNode[] loopMcpCollector = new HeatNode[2];
    private final HeatVolumizedFlowResistance[] loopMcpMass
            = new HeatVolumizedFlowResistance[2];
    private final HeatValve[] loopBypass = new HeatValve[2];
    private final HeatNode[] loopDistributor = new HeatNode[2]; // to channels

    // Blowdown and cooldown system
    private final HeatValve[] blowdownValveFromDrum = new HeatValve[2];
    private final HeatVolumizedFlowResistance[] blowdownPipeFromMcp
            = new HeatVolumizedFlowResistance[2];
    private final HeatNode[] blowdownFromLoopNode = new HeatNode[2];
    private final HeatValve[] blowdownValveFromLoop = new HeatValve[2];
    private final HeatNode blowdownInCollectorNode; // lower line
    private final ThermalHeatFluidPump[] blowdownCooldownPumps
            = new ThermalHeatFluidPump[2];
    private final HeatNode blowdownPumpCollectorNode; // line above pumps
    // Placed before the first input into regenerator above the valve from pumps
    private final HeatVolumizedFlowResistance blowdownToRegeneratorFirstResistance;
    // Placed after the water treatment towards the regenerator
    private final HeatVolumizedFlowResistance blowdownToRegeneratorSecondResistance;
    private final HeatNode blowdownRegeneratorInCollectorNode;
    private final HeatValve blowdownValvePassiveFlow;
    private final HeatValve blowdownValvePumpsToRegenerator;
    private final HeatValve blowdownValvePumpsToCooler;
    private final HeatExchangerNoMass blowdownRegenerator;
    private final HeatValve blowdownValveRegeneratorToCooler;
    private final HeatValve blowdownValveTreatmentBypass;
    private final HeatNode blowdownToCooldownNode;
    private final HeatSimpleFlowResistance blowdownCooldownResistance;
    private final HeatExchangerNoMass blowdownCooldown;
    // Coolant is connected to coolant, just the valve and one node is part
    // of the blowdown system here
    private final HeatValve blowdownValveCoolant;
    private final HeatSimpleFlowResistance blowdownCoolantCollector;
    // water treatment is just a large volume for now
    private final HeatVolumizedFlowResistance blowdownTreatment;
    private final HeatNode blowdownTreatedOutNode;
    private final HeatValve blowdownValveRegeneratedToDrums;
    private final HeatValve blowdownValveDrain;
    private final HeatNode blowdownOutNode;
    private final HeatValve[] blowdownReturnValve = new HeatValve[2];
    private final HeatNode[] blowdownReturnNode = new HeatNode[2];
    private final HeatVolumizedFlowResistance[] blowdownReturn
            = new HeatVolumizedFlowResistance[2];

    // Deaerators
    private final PhasedClosedSteamedReservoir[] deaerator
            = new PhasedClosedSteamedReservoir[2];
    private final PhasedNode[] deaeratorOutNode = new PhasedNode[2];
    private final PhasedNode[] deaeratorInNode = new PhasedNode[2];
    private final PhasedHeatFluidConverter[] deaeratorToFeedwaterConverter
            = new PhasedHeatFluidConverter[2];
    private final HeatNode[] deaeratorFeedwaterOutHeatNode = new HeatNode[2];
    private final PhasedValveControlled[] deaeratorSteamInRegValve
            = new PhasedValveControlled[2];
    private final PhasedNode[] deaeratorSteamInNode = new PhasedNode[2];
    private final PhasedValve[] deaeratorSteamFromMain = new PhasedValve[2];
    private final PhasedNode deaeratorSteamMiddle;
    private final PhasedSimpleFlowResistance[] deaeratorSteamDistribution
            = new PhasedSimpleFlowResistance[2];
    private final PhasedHeatFluidConverter[] deaeratorToDrainConverter
            = new PhasedHeatFluidConverter[2];
    private final HeatNode[] deaeratorDrainOutHeatNode = new HeatNode[2];
    private final HeatValve[] deaeratorDrain = new HeatValve[2];
    // The vent of each deaerator leads steam from the steam space of the
    // deaerator into the main condenser. It is a strong simplification which
    // only models the steam part as a valve, in the same way as the startup
    // ejectors, while the gases that the vent removes in reality are not part
    // of the model.
    private final PhasedNode[] deaeratorVentNode = new PhasedNode[2];
    private final PhasedValve[] deaeratorVent = new PhasedValve[2];

    // Feedwater pumps system
    // Two feedwater pumps per side
    private final ThermalHeatFluidPump[][] feedwaterPump
            = new ThermalHeatFluidPump[2][2];
    // the spare pump can be used on both sides so it has some valves allowing 
    // to connect it to both sides.
    private final HeatValve[] feedwaterSparePumpInValve = new HeatValve[2];
    private final HeatNode feedwaterSparePumpIn;
    private final ThermalHeatFluidPump feedwaterPump3;
    private final HeatNode feedwaterSparePumpOut;
    private final HeatValve[] feedwaterSparePumpOutValve = new HeatValve[2];
    // Main feed pumps go to this nodes:
    private final HeatNode[] feedwaterPumpCollectorNodes = new HeatNode[2];

    // Minimum flow valves of the feed pumps lead the feedwater from the
    // collector node of each side back into the deaerator of the same side,
    // so that the running pumps of a side always have a flow that removes the
    // heat of their housing even if all valves towards the drum are closed.
    // The converter allows the solver to treat the return as a separate
    // transfer subnet towards the deaerator.
    private final HeatValve[] feedwaterMinFlowValve = new HeatValve[2];
    private final HeatNode[] feedwaterMinFlowNode = new HeatNode[2];
    private final PhasedHeatFluidConverter[] feedwaterMinFlowConverter
            = new PhasedHeatFluidConverter[2];

    // There are three flow regulation valves with shutoff valves before them,
    // the third one is used for startup and has higher flow resistance. 
    // The startup valve has another flow reduction valve before to achieve even
    // lower flow rates by using both valves to reduce flow.
    private final HeatValve[] feedwaterStartupReductionValve = new HeatValve[2];
    private final HeatNode[] feedwaterAfterStartupNode = new HeatNode[2];
    private final HeatValve[][] feedwaterShutoffValve = new HeatValve[2][3];
    private final HeatNode[][] feedwaterIntoFlowRegNode = new HeatNode[2][3];
    private final HeatValveControlled[][] feedwaterFlowRegulationValve
            = new HeatValveControlled[2][3];

    // Auxiliary Condensation
    private final PhasedValveControlled[] auxCondSteamValve
            = new PhasedValveControlled[2];
    private final PhasedCondenserNoMass[] auxCondensers
            = new PhasedCondenserNoMass[2];
    private final HeatValve[] auxCondCoolantValve
            = new HeatValve[2];
    private final HeatSimpleFlowResistance[] auxCondCoolantCollector
            = new HeatSimpleFlowResistance[2];
    private final PhasedHeatFluidConverter[] auxCondOutConverter
            = new PhasedHeatFluidConverter[2];
    private final HeatNode[] auxCondCondenserOutNode = new HeatNode[2];
    private final HeatValveControlled[] auxCondCondensateValve
            = new HeatValveControlled[2];
    private final HeatNode auxCondCondInNode;
    private final HeatValve auxCondBypass;
    private final ThermalHeatFluidPumpSimple[] auxCondPumps
            = new ThermalHeatFluidPumpSimple[2];
    private final HeatNode auxCondCollectorNode;
    private final HeatEffortSource auxCondHeightDifference;
    private final HeatNode auxCondDistributorNode;
    private final HeatValve auxCondValveToHotwell;
    private final HeatNode auxCondValveToHotwellHeatNode;
    private final PhasedHeatFluidConverter auxCondValveToHotwellConverter;
    // private final PhasedNode auxCondValveToHotwellPhasedNode;
    private final HeatValve auxCondValveToDrain;

    // Steam Dump
    private final PhasedValveControlled[] mainSteamDump
            = new PhasedValveControlled[2];

    // Condensation
    private final PhasedCondenserNoMass hotwell;
    private final PhasedHeatFluidConverter hotwellOutConverter;
    private final HeatNode hotwellOutNode;
    private final ThermalHeatFluidPump[] condensationHotwellPump
            = new ThermalHeatFluidPump[3];
    private final HeatNode condensationPumpOut;
    // private final HeatVolumizedFlowResistance condensationEjectorDummy;
    private final HeatNode condensationBoosterPumpIn;
    private final ThermalHeatFluidPump[] condensationCondensatePump
            = new ThermalHeatFluidPump[3];

    // The minimum flow valve leads the condensate from the common discharge
    // node of the hotwell pumps back into the hotwell, so that the pumps keep
    // a flow that removes the heat of their housing while the condensate path
    // is closed. The return enters the hotwell through its own condenser
    // cooler, so that the heat is only removed if the main condenser has a
    // coolant flow.
    private final HeatValve condensationMinFlowValve;
    private final HeatNode condensationMinFlowNode;
    private final PhasedHeatFluidConverter condensationMinFlowConverter;

    // The booster bypass connects the outlet of the main ejectors directly
    // with the discharge side of the booster pumps, so that the hotwell pumps
    // can supply the preheaters without running booster pumps. It also leads
    // around the condensate polishing, which gets no flow while the condensate
    // takes this way. LLM code generated with Claude Opus 5.5.
    private final HeatValve condensationBoosterBypass;
    private final HeatValveControlled[] condensationValveToDA
            = new HeatValveControlled[2];
    private final HeatNode[] condensationValveOut = new HeatNode[2];
    private final PhasedHeatFluidConverter[] condensationToDeaeratorConverter
            = new PhasedHeatFluidConverter[2];

    // Hotwell fill and drain valves with converters (less model complexity)
    private final PhasedHeatFluidConverter hotwellFillValveConverter;
    private final HeatNode hotwellFillNode;
    private final HeatValveControlled hotwellFillValve;
    private final HeatValveControlled hotwellDrainValve;

    // Instead of letting all kinds of flows going straight into the condenser  
    // use individual coolers which cool the fluid down first using the main 
    // coolant flow (heat domain). This allows the TransferSubnet solver to 
    // view those networks all as separate networks towards the pressure 
    // defining reservoir part of the hotwell. This will be used for
    // Ejectors, Reheater Drain, Aux Cond, Preheater condensate, the
    // minimum flow return of the hotwell pumps and the deaerator vents, which
    // share the cooler of the startup ejectors.
    private final PhasedHeatExchangerNoMass[] condenserCooler
            = new PhasedHeatExchangerNoMass[6];
    private final PhasedNode[] condenserCoolerIn = new PhasedNode[6];
    private final HeatNode[] condenserCoolerSecondaryNode = new HeatNode[5];
    private final HeatSimpleFlowResistance condenserCoolantCollector;

    // Ejectors (both startup and main)
    private final PhasedNode ejectorTurbineTapNode;
    private final PhasedValve[] ejectorStartup = new PhasedValve[2];
    private final PhasedValve[] ejectorMainSteamValve = new PhasedValve[3];
    private final DummyValve[] ejectorSuctionValve = new DummyValve[3];
    private final PhasedHeatExchangerNoMass[] ejectorMain = new PhasedHeatExchangerNoMass[3];
    private final PhasedHeatFluidConverter[] ejectorMainCondensate
            = new PhasedHeatFluidConverter[3];
    private final HeatNode[] ejectorMainCondensateOut = new HeatNode[3];
    // to rause pressure a bit and allow flow without any pump:
    private final HeatEffortSource[] ejectorLevel = new HeatEffortSource[3];
    private final HeatNode[] ejectorMainCondensateUp = new HeatNode[3];
    private final HeatValve[] ejectorMainCondensateValve
            = new HeatValve[3];
    private final HeatValve[] ejectorMainFlowIn = new HeatValve[3];
    private final HeatVolumizedFlowResistance[] ejectorMainFlowReistance
            = new HeatVolumizedFlowResistance[3];
    private final HeatNode[] ejectorMainFlowReistanceNode = new HeatNode[3];
    private final HeatValve[] ejectorMainFlowOut = new HeatValve[3];
    private final HeatValve ejectorMainBypass;
    private final HeatNode ejectorMainFlowOutNode; // outlet of all ejectors
    private final HeatNode ejectorToHotwellHeatNode;
    private final PhasedHeatFluidConverter ejectorToHotwellConverter;
    // private final PhasedNode ejectorToHotwellPhasedNode;

    // Condensate polishing between the main ejectors and the booster pumps.
    // The two common valves isolate the whole polishing, and the bypass leads
    // around them. The valve to the storage returns the clean condensate into
    // the makeup storage, so that the hotwell pumps can circulate the cold
    // condensate through the polishing.
    private final HeatValve polishingIntakeValve;
    private final HeatNode polishingIntakeNode;
    private final CondensatePolisher[] condensatePolisher
            = new CondensatePolisher[2];
    private final HeatNode polishingOutletNode;
    private final HeatValve polishingOutletValve;
    private final HeatValve polishingBypass;
    private final HeatValve polishingToStorageValve;

    /**
     * Load in percent above which the automatic regeneration considers a
     * polishing line as spent.
     */
    private static final double POLISHING_AUTOMATIC_SPENT_LOAD = 75.0;

    /**
     * Load in percent below which the automatic regeneration considers a
     * polishing line as fresh enough to replace the spent line.
     */
    private static final double POLISHING_AUTOMATIC_FRESH_LOAD = 20.0;

    /**
     * Steps of the automatic regeneration of the condensate polishing, which
     * are performed in this order. The fresh line is put into service by
     * opening its outlet valve before its intake valve, and the spent line is
     * taken out of service by closing its intake valve before its outlet
     * valve.
     */
    private enum PolishingAutomaticStep {
        /**
         * Only this step decides what happens next. All other steps run until
         * the automatic regeneration returns to this step.
         */
        WAITING,
        OPEN_FRESH_OUTLET,
        OPEN_FRESH_INTAKE,
        CLOSE_SPENT_INTAKE,
        CLOSE_SPENT_OUTLET,
        /**
         * Waits until the regeneration of the spent line has finished, which
         * the line performs on its own.
         */
        REGENERATE_SPENT
    }

    private boolean polishingAutomaticActive;
    private PolishingAutomaticStep polishingAutomaticStep
            = PolishingAutomaticStep.WAITING;

    /**
     * Index of the line that is taken out of service and regenerated, the
     * other line is the fresh one. It has no meaning in the step WAITING.
     */
    private int polishingSpentLine;

    /**
     * State of the automatic regeneration that was sent last, or null if the
     * state has to be sent again.
     */
    private ControlCommand sentPolishingControlState;

    private final PhasedCondenserNoMass[] preheater
            = new PhasedCondenserNoMass[3];
    private final PhasedHeatExchangerNoMass[] preheaterCondensateCooler
            = new PhasedHeatExchangerNoMass[2];
    private final HeatNode preheaterCondensateIn;
    private final PhasedNode[] preheaterCondensateCoolerIn
            = new PhasedNode[2];
    private final HeatVolumizedFlowResistance[] preheaterPiping
            = new HeatVolumizedFlowResistance[3];
    private final HeatNode[] preheaterPipingOut
            = new HeatNode[2];
    private final PhasedValveControlled[] preheaterCondensateValve
            = new PhasedValveControlled[3];
    private final PhasedEffortSource[] preheaterCondensateHeight
            = new PhasedEffortSource[3];
    private final PhasedNode[] preheaterCondensateHeightNode = new PhasedNode[3];

    // Valves to turbine inlet
    private final PhasedValve[] turbineTripValve
            = new PhasedValve[2];
    private final PhasedNode[] turbineSteamIn = new PhasedNode[2];
    private final PhasedValveControlled[] turbineStartupSteamValve
            = new PhasedValveControlled[2];
    private final PhasedValveControlled[] turbineMainSteamValve
            = new PhasedValveControlled[2];
    private final PhasedValveControlled[] turbineReheaterSteamValve
            = new PhasedValveControlled[2];
    private final PhasedNode turbineHighPressureIn;
    private final PhasedThermalExchanger turbineHighPressureInMass;
    private final PhasedNode turbineHighPressureMidIn;
    private final PhasedTurbineStage turbineHighPressureFirst;
    private final PhasedNode turbineHighPressureInside;
    private final PhasedValve turbineHighPressureTapValve;
    private final PhasedTurbineStage turbineHighPressureSecond;
    private final PhasedNode turbineHighPressureMidOut;
    private final PhasedThermalExchanger turbineHighPressureOutMass;
    private final PhasedNode turbineReheaterSteam;
    private final PhasedValve turbineReheaterTripValve;
    private final PhasedNode turbineReheaterPriValvesMidNode;
    private final PhasedValve turbineReheaterTrimValve;
    private final PhasedSuperheater turbineReheater;
    private final PhasedVolumizedFlowResistance turbineRehasterMass;
    private final PhasedNode turbineRehasterMassOut;
    private final PhasedValveControlled[] turbineReheaterCondensateValve
            = new PhasedValveControlled[2];
    private final PhasedNode[] turbineReheaterCondensateToHeight
            = new PhasedNode[2];
    private final PhasedEffortSource[] turbineReheaterToDaCondensateHeight
            = new PhasedEffortSource[2];
    private final PhasedNode[] turbineReheaterCondensateNode
            = new PhasedNode[2];
    private final PhasedValveControlled turbineReheaterCondensateDrain;
    private final PhasedNode turbineReheaterCondensateDrainOut;
    private final PhasedEffortSource turbineReheaterCondensateHeight;
    private final PhasedValve turbineLowPressureTripValve;
    private final PhasedNode turbineLowPressureIn;
    private final PhasedThermalExchanger turbineLowPressureInMass;
    private final PhasedNode turbineLowPressureMidIn;
    private final PhasedTurbineStage[] turbineLowPressureStage
            = new PhasedTurbineStage[5];
    private final PhasedNode[] turbineLowPressureStageOut
            = new PhasedNode[4];
    private final PhasedValve[] turbineLowPressureTapValve = new PhasedValve[4];
    private final PhasedNode turbineLowPressureMidOut;
    private final PhasedThermalExchanger turbineLowPressureOutMass;

    private final PhasedClosedSteamedReservoir bubblerPool;
    // To make the model easier to simplify, there are converters for each 
    // connection to bubbler pool (in and out) and more additonal in-nodes 
    // for direct phased fluid connection (this is the explaination of the
    // usage of the converter array length as loop end.
    private final PhasedNode[] bubblerPoolIn = new PhasedNode[10];
    private final PhasedHeatFluidConverter[] bubblerPoolInConverter
            = new PhasedHeatFluidConverter[2];
    private final HeatNode[] bubblerPoolHeatIn = new HeatNode[2];
    private final PhasedNode[] makeupInFromEccs = new PhasedNode[2];
    private final PhasedHeatFluidConverter[] makeupInConverter
            = new PhasedHeatFluidConverter[2];
    private final HeatNode[] makeupHeatInFromEccs = new HeatNode[2];
    private final PhasedNode[] bubblerPoolOut = new PhasedNode[5];
    private final PhasedHeatFluidConverter[] bubblerPoolOutConverter
            = new PhasedHeatFluidConverter[5];
    private final HeatNode[] bubblerPoolHeatOut = new HeatNode[5];
    private final PhasedValve[] pressureReliefValveToPool = new PhasedValve[2];

    private final PhasedOrigin environmentOrigin;
    private final PhasedNode environment;
    private final PhasedValve[] pressureReliefValveToEnvironment
            = new PhasedValve[2];

    // private final HeatNode eccsCoolantDistributionNode;
    // private final HeatNode eccsCoolantCollectorNode;
    // Sprinkler coolant loop for pressure suppression pool
    private final ThermalHeatFluidPumpSimple[] bubblerSprinklerPump
            = new ThermalHeatFluidPumpSimple[2];
    private final HeatNode[] bubblerSprinklerPumpOut = new HeatNode[2];
    private final HeatExchangerNoMass[] bubblerSprinklerCooler
            = new HeatExchangerNoMass[2];
    private final HeatNode[] bubblerSprinklerCoolerIn = new HeatNode[2];
    private final HeatValve[] bubblerSprinklerCoolerValve = new HeatValve[2];

    // Collects ECCS feed towards core
    private final HeatValve[][] eccsFeedValve = new HeatValve[2][3];
    private final HeatNode[][] eccsFeedIn = new HeatNode[2][3];
    private final HeatVolumizedFlowResistance[][] eccsFeedLine
            = new HeatVolumizedFlowResistance[2][3];
    private final HeatNode[][] eccsFeedLineIn = new HeatNode[2][3];

    // Pumps for damaged half of reactor
    private final HeatValveControlled[][] eccsPspPumpValve
            = new HeatValveControlled[2][3];
    private final HeatNode[] eccsPspPumpOut = new HeatNode[3];
    private final HeatFluidPump[] eccsPspPump
            = new HeatFluidPump[3];
    private final HeatExchangerNoMass[] eccsPspCooler
            = new HeatExchangerNoMass[3];
    private final HeatNode[] eccsPspPumpCoolerOut = new HeatNode[3];
    private final HeatNode[] eccsPspPumpCoolerIn = new HeatNode[3];
    private final HeatValve[] eccsPspCoolantValve = new HeatValve[3];
    // Pumps for intact half of reactor
    private final HeatValveControlled[][] eccsCcsPumpValve
            = new HeatValveControlled[2][3];
    private final HeatNode[] eccsCcsPumpOut = new HeatNode[3];
    private final HeatFluidPump[] eccsCcsPump
            = new HeatFluidPump[3];
    // Pressure vessels
    private final ThermalHeatFluidPumpSimple eccsPvFillPump;
    private final HeatNode eccsPvFillPumpOut;
    private final HeatValve[] eccsPvFillValve = new HeatValve[2];
    private final HeatClosedFluidTank[] eccsPressureVessel
            = new HeatClosedFluidTank[2];
    private final HeatNode[] eccsPvNode = new HeatNode[2];
    private final HeatValveControlled[][] eccsPvValve
            = new HeatValveControlled[2][2];
    // Feed pump 3 to EECS lines
    private final HeatValveControlled[] eccsFPFillValve
            = new HeatValveControlled[2];
    // Steam drum steam pressure release and feedwater drain
    private final PhasedValve[] eccsPRValve = new PhasedValve[2];
    private final PhasedValve[] eccsDrainValve = new PhasedValve[2];
    private final PhasedNode[] eccsDrainValveOutNode = new PhasedNode[2];
    private final PhasedHeatExchangerNoMass[] eccsDrainCooler
            = new PhasedHeatExchangerNoMass[2];
    private final HeatValve[] eccsDrainCoolerValve = new HeatValve[2];
    private final HeatNode[] eccsDrainCoolerCoolantInNode = new HeatNode[2];

    // </editor-fold>
    private final WaterChemistry waterChemistry = new WaterChemistry();

    /**
     * All pumps of the water-steam circuit that release corrosion products
     * into the water.
     */
    private final List<AbstractThermalPump> corrodingPumps = new ArrayList<>();

    /**
     * Concentration of the ions in µS/cm that the standstill has left in the
     * reactor circuit when the simulation starts. It practically stays at this
     * value until the main circulation pumps raise it or the treatment of the
     * blowdown system is taken into service.
     */
    private static final double INITIAL_CIRCUIT_IONS = 0.8;

    private final Setpoint[] setpointDrumLevel = new Setpoint[2];
    private final Setpoint[] setpointDAPressure = new Setpoint[2];
    private final Setpoint[] setpointDALevel = new Setpoint[2];
    private final Setpoint[] setpointAuxCondLevel = new Setpoint[2];
    private final Setpoint setpointDrumPressure;
    private final Setpoint setpointDrumPressureOffset;
    private final Setpoint setpointHotwellUpperLevel;
    private final Setpoint setpointHotwellLowerLevel;
    private final Setpoint setpointTurbineReheaterTemperature;
    private final Setpoint setpointTurbineReheaterLevel;
    private final Setpoint[] setpointPreheaterLevel = new Setpoint[3];

    private final DomainAnalogySolver solver = new DomainAnalogySolver();
    private final AutomationRunner runner = new AutomationRunner();
    private final AlarmUpdater alarmUpdater = new AlarmUpdater();

    private final AbstractController blowdownBalanceControlLoop
            = new PControl();

    private final double[] steamOutToTurbine = new double[2];

    private double turbineDebugHPInTemp;
    private double turbineDebugHPOutTemp;
    private double turbineDebugLPInTemp;

    /**
     * Saturation temperature of the HP turbine out. This was used for
     * generating a setpoint for superheating. Value had to be saved to be
     * available on calculation start.
     * <p>
     * This was removed in 0.3.4 but will value will be kept for diagnostics
     */
    private double turbineHPOutSatTemp;

    private double turbineShaftPower = 0.0;
    private double reheaterOutTemperature = 22.5 + 273.15;
    private double reheaterOutQuality = 0.0;

    /**
     * Made up number to decide on the condenser vacuum change.
     */
    private double condenserVacuumFactor = 0.0;

    /**
     * Holds the vacuum value for the condenser. This is made up from the
     * expected behavior and not actually modeled by any physical behavior.
     */
    private final Integrator condenserVacuum = new Integrator();

    /**
     * Gas in the hotwell in µS/cm up to which the full vacuum can be reached.
     * The gas is about 0.016 at full load, 0.034 at 50 % load and 0.026 during
     * the startup with one startup ejector, so that none of these states
     * limits the vacuum.
     */
    private static final double VACUUM_GAS_ONSET = 0.04;

    /**
     * Rise of the lowest condenser pressure in Pa for each µS/cm of gas above
     * VACUUM_GAS_ONSET. The alarm LOW1 of the vacuum, which is raised at an
     * absolute pressure of 10 kPa, therefore stays active above 0.06 µS/cm.
     */
    private static final double VACUUM_GAS_FACTOR = 5e5;

    /**
     * Highest value in Pa to which the gas can raise the lowest condenser
     * pressure. It is below the 30 kPa of the alarm LOW2, so that the gas alone
     * never leads to a trip of the turbine.
     */
    private static final double VACUUM_GAS_MAX_PRESSURE = 2.5e4;

    /**
     * Highest rise of the condenser pressure in Pa per cycle that the gas
     * causes. The exhaust steam gets hotter with the pressure, and the low
     * pressure turbine is tripped by its differential expansion if this happens
     * as fast as 50 Pa per cycle, for example after loading a state with a
     * better vacuum than its gas allows.
     */
    private static final double VACUUM_GAS_MAX_RISE = 10.0;

    private ControlCommand balanceControlState;
    private ControlCommand oldBalanceControlState;

    public static final double PRESSURE_SETPOINT_POWER_START = 90; // 40 MWth
    public static final double PRESSURE_SETPOINT_POWER_END = 400; // 300 MWth
    public static final double PRESSURE_SETPOINT_LOWER = 5.0; // bar
    public static final double PRESSURE_SETPOINT_UPPER = 64.0; // bar

    public final double PRESSURE_SETPOINT_M;

    /**
     * Additional pressure for the main steam bypass, the bypass will hold a
     * slightly higher pressure than the turbine.
     */
    public static final double PRESSURE_SETPOINT_BYPASS_OFFSET = 1.0;
    public final double PRESSURE_SETPOINT_BYPASS_POWEREND;

    private boolean startupPressureSetpointActive;
    private boolean oldStartupPressureSetpointActive;
    private boolean startupPressureSetpointAlarmFired;

    private final double[][] mcpCavitaionFactor = new double[2][4];
    private final Integrator[][] mcpCavitaionState = new Integrator[2][4];
    private final double[] mcpCavitaionTemperatureDiff = new double[2];

    /**
     * Cavitation state of each booster pump, which only rises while the pump
     * is in operation and the absolute pressure at its suction node is
     * negative. In contrast to the MCPs, the state does not depend on the
     * amount of the pressure, but rises with a constant rate from a start
     * value, so that the HIGH1 alarm comes after about 3 s and the pump is
     * tripped by the MAX1 alarm after 20 s.
     */
    private final Integrator[] boosterCavitationState = new Integrator[3];

    /**
     * Value to which the cavitation state of a booster pump jumps when the
     * cavitation begins.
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
     * Control error in cm that closes the valves from feed pump 3 and from the
     * pressure vessels into the ECCS lines while the pressure of their source
     * is too low. It only has to be below the negative hysteresis of their
     * two-point controllers.
     */
    private static final double ECCS_FILL_CLOSE_ERROR = -100.0;

    /**
     * Pressure difference in Pa between the source of an ECCS line, which is
     * feed pump 3 or a pressure vessel, and the line itself, below which both
     * pressures are regarded as equal. An open valve passes 0.2 kg/s from feed
     * pump 3 or 0.5 kg/s from a pressure vessel with this difference.
     */
    private static final double ECCS_FILL_PRESSURE_BAND = 1000.0;

    /**
     * Pressure difference in Pa between a pressure vessel and the ECCS line
     * from which the two-point controller opens the valve between them.
     */
    private static final double ECCS_PV_OPEN_PRESSURE = 5e5;

    /**
     * Number of cycles between the action that opens the feed valves of the
     * third ECCS line by hand and the moment at which they begin to open,
     * which is 8 s with the cycle time of 100 ms.
     */
    private static final int ECCS_FEED_OPEN_DELAY_CYCLES = 80;

    /**
     * Remaining cycles until both feed valves of the third ECCS line are
     * opened by hand, or 0 if nobody is on the way to open them.
     */
    private int eccsFeedOpenCountdown;

    /**
     * Valve opening in percent up to which a valve is regarded as closed. It is
     * the limit of ValveActuatorMonitor, so that the alarms of the ECCS feed
     * valves match the valve positions on the GUI.
     */
    private static final double VALVE_CLOSED_OPENING = 5.0;

    /**
     * Burst disc of the reactor, which releases the steam of a ruptured fuel
     * channel into the pressure suppression pool. It is true after the disc has
     * broken and stays true, even if the channels are repaired. The disc has no
     * element in the model, as the leak of the channels always leads into the
     * pool.
     */
    private boolean reactorBurstDisc;

    ThermalLayout() {
        // calculate linear factor for pressure setpoint y=m(x-x1)+y1
        // with m = (y2-y1)/(x2-x1) with x power and y pressure
        PRESSURE_SETPOINT_M
                = (PRESSURE_SETPOINT_UPPER - PRESSURE_SETPOINT_LOWER)
                / (PRESSURE_SETPOINT_POWER_END - PRESSURE_SETPOINT_POWER_START);
        // The line for the bypass is slightly longer, where does it end?
        // y = m(x-x1)+y1 -> x = (y-y1)/m + x1
        PRESSURE_SETPOINT_BYPASS_POWEREND
                = (PRESSURE_SETPOINT_UPPER - PRESSURE_SETPOINT_LOWER
                + PRESSURE_SETPOINT_BYPASS_OFFSET)
                / PRESSURE_SETPOINT_M + PRESSURE_SETPOINT_POWER_START;

        // <editor-fold defaultstate="collapsed" desc="Model elements instantiation">
        // Generate all instances and name them. This is done here and not in
        // variables declaration so we can both instanciate single and array
        // elements in a common way.
        makeupStorage = new HeatFluidTank();
        makeupStorage.setName("MakeupStorage");
        makeupStorageDrainCollector = new HeatNode();
        makeupStorageDrainCollector.setName("MakeupStorage#DrainCollector");
        makeupStorageOut = new HeatNode();
        makeupStorageOut.setName("MakeupStorage#Out");
        for (int idx = 0; idx < 2; idx++) {
            makeupPumps[idx] = new ThermalHeatFluidPump();
            makeupPumps[idx].initName("Makeup" + (idx + 1)
                    + "#Pumps");
        }
        makeupPumpsOut = new HeatNode();
        makeupPumpsOut.setName("Makeup#PumpsOut");
        makeupOrigin = new HeatOrigin();
        makeupOrigin.setName("Makeup#Origin");
        makeupOriginNode = new HeatNode();
        makeupOriginNode.setName("Makeup#OriginNode");
        makeupFillDrainSource = new HeatFlowSource();
        makeupFillDrainSource.setName("Makeup#FillDrainSource");
        makeupFillValve = new DummyValve();
        makeupFillValve.initName("Makeup#FillValve");
        makeupDrainValve = new DummyValve();
        makeupDrainValve.initName("Makeup#DrainValve");

        coolantOrigin = new HeatOrigin();
        coolantOrigin.setName("Coolant#Origin");
        coolantOriginNode = new HeatNode();
        coolantOriginNode.setName("Coolant#OriginNode");
        coolantAuxPump = new ThermalHeatFluidPumpSimple();
        coolantAuxPump.initName("Coolant#AuxPump");
        coolantAuxNode = new HeatNode();
        coolantAuxNode.setName("Coolant#AuxNode");
        for (int idx = 0; idx < 4; idx++) {
            coolantMainPumps[idx] = new ThermalHeatFluidPumpSimple();
            coolantMainPumps[idx].initName("Coolant" + (idx + 1)
                    + "#MainPump");
        }
        coolantMainNode = new HeatNode();
        coolantMainNode.setName("Coolant#MainNode");
        coolantMainToAux = new HeatValve();
        coolantMainToAux.initName("Coolant#MainToAuxValve");
        coolantSink = new HeatOrigin();
        coolantSink.setName("Coolant#Sink");
        coolantSinkNode = new HeatNode();
        coolantSinkNode.setName("Coolant#SinkNode");

        for (int idx = 0; idx < 2; idx++) {
            mainSteamDrumNode[idx] = new PhasedNode();
            mainSteamDrumNode[idx].setName("Main" + (idx + 1)
                    + "#SteamDrumNode");
            mainSteamShutoffValve[idx] = new PhasedValve();
            mainSteamShutoffValve[idx].initName("Main" + (idx + 1)
                    + "#SteamShutoffValve");
            mainSteam[idx] = new PhasedNode();
            mainSteam[idx].setName("Main" + (idx + 1) + "Steam");
        }

        for (int idx = 0; idx < 2; idx++) {
            loopSteamDrum[idx] = new PhasedClosedSteamedReservoir(Water.INSTANCE);
            loopSteamDrum[idx].setName("Loop" + (idx + 1) + "SteamDrum");
            loopNodeDrumWaterOut[idx] = new PhasedNode();
            loopNodeDrumWaterOut[idx].setName("Loop" + (idx + 1)
                    + "#NodeDrumWaterOut");
            loopNodeDrumBlowdownOut[idx] = new PhasedNode();
            loopNodeDrumBlowdownOut[idx].setName("Loop" + (idx + 1)
                    + "#NodeDrumBlowdownOut");
            loopFromDrumConverter[idx]
                    = new PhasedHeatFluidConverter(Water.INSTANCE);
            loopFromDrumConverter[idx].setName("Loop" + (idx + 1)
                    + "#FromDrumConverter");
            loopFromDrumBlowdownConverter[idx]
                    = new PhasedHeatFluidConverter(Water.INSTANCE);
            loopFromDrumBlowdownConverter[idx].setName("Loop" + (idx + 1)
                    + "#FromDrumBlowdownConverter");
            loopNodeDrumBlowdownHeatOut[idx] = new HeatNode();
            loopNodeDrumBlowdownHeatOut[idx].setName("Loop" + (idx + 1)
                    + "#NodeDrumBlowdownHeatOut");
            loopDownflow[idx] = new HeatVolumizedFlowResistance();
            loopDownflow[idx].setName("Loop" + (idx + 1) + "#Downdflow");
            loopFeedwaterIn[idx] = new HeatNode();
            loopFeedwaterIn[idx].setName("Loop" + (idx + 1) + "#FeedwaterIn");
            loopCollector[idx] = new HeatNode();
            loopCollector[idx].setName("Loop" + (idx + 1) + "#Collector");
            for (int jdx = 0; jdx < 4; jdx++) {
                loopMcpAssembly[idx][jdx] = new ThermalHeatFluidPump();
                // Will be named something like Loop1#mcp3DischargeValve
                loopMcpAssembly[idx][jdx].initName("Loop" + (idx + 1)
                        + "#mcp" + (jdx + 1));
                loopTrimNode[idx][jdx] = new HeatNode();
                loopTrimNode[idx][jdx].setName("Loop" + (idx + 1)
                        + "#TrimNode" + (jdx + 1));
                loopTrimValve[idx][jdx] = new HeatValve();
                loopTrimValve[idx][jdx].initName("Loop" + (idx + 1)
                        + "#mcp" + (jdx + 1) + "TrimValve");
            }
            loopMcpCollector[idx] = new HeatNode();
            loopMcpCollector[idx].setName("Loop" + (idx + 1) + "#McpCollector");
            loopMcpMass[idx] = new HeatVolumizedFlowResistance();
            loopMcpMass[idx].setName("Loop" + (idx + 1) + "#McpMass");
            loopBypass[idx] = new HeatValve();
            loopBypass[idx].initName("Loop" + (idx + 1) + "#Bypass");
            loopDistributor[idx] = new HeatNode();
            loopDistributor[idx].setName("Loop" + (idx + 1) + "#Distributor");
        }

        for (int idx = 0; idx < 2; idx++) {
            blowdownValveFromDrum[idx] = new HeatValve();
            blowdownValveFromDrum[idx].initName(
                    "Blowdown#ValveFromDrum" + (idx + 1));
            blowdownFromLoopNode[idx] = new HeatNode();
            blowdownFromLoopNode[idx].setName(
                    "Blowdown#FromloopNode" + (idx + 1));
            blowdownPipeFromMcp[idx] = new HeatVolumizedFlowResistance();
            blowdownPipeFromMcp[idx].setName(
                    "Blowdown#PipeFromMcp" + (idx + 1));
            blowdownValveFromLoop[idx] = new HeatValve();
            blowdownValveFromLoop[idx].initName(
                    "Blowdown#ValveFromLoop" + (idx + 1));
        }
        blowdownInCollectorNode = new HeatNode();
        blowdownInCollectorNode.setName("Blowdown#InCollectorNode");
        for (int idx = 0; idx < 2; idx++) {
            blowdownCooldownPumps[idx] = new ThermalHeatFluidPump();
            blowdownCooldownPumps[idx].initName(
                    "Blowdown#CooldownPump" + (idx + 1));
        }
        blowdownOutNode = new HeatNode();
        blowdownOutNode.setName("Blowdown#OutNode");
        blowdownPumpCollectorNode = new HeatNode();
        blowdownPumpCollectorNode.setName("Blowdown#PumpCollectorNode");
        blowdownToRegeneratorFirstResistance
                = new HeatVolumizedFlowResistance();
        blowdownToRegeneratorFirstResistance.setName(
                "Blowdown#RegeneratorFirstResistance");
        blowdownToRegeneratorSecondResistance
                = new HeatVolumizedFlowResistance();
        blowdownToRegeneratorSecondResistance.setName(
                "Blowdown#RegeneratorSecondResistance");
        blowdownRegeneratorInCollectorNode = new HeatNode();
        blowdownRegeneratorInCollectorNode.setName(
                "Blowdown#RegeneratorInCollectorNode");
        blowdownValvePassiveFlow = new HeatValve();
        blowdownValvePassiveFlow.initName(
                "Blowdown#ValvePassiveFlow");
        blowdownValvePumpsToRegenerator = new HeatValve();
        blowdownValvePumpsToRegenerator.initName(
                "Blowdown#ValvePumpsToRegenerator");
        blowdownValvePumpsToCooler = new HeatValve();
        blowdownValvePumpsToCooler.initName("Blowdown#ValvePumpsToCooler");
        blowdownRegenerator = new HeatExchangerNoMass();
        blowdownRegenerator.initGenerateNodes();
        blowdownRegenerator.initName("Blowdown#Regenerator");
        blowdownValveRegeneratorToCooler = new HeatValve();
        blowdownValveRegeneratorToCooler.initName(
                "Blowdown#ValveRegeneratorToCooler");
        blowdownValveTreatmentBypass = new HeatValve();
        blowdownValveTreatmentBypass.initName("Blowdown#ValveTreatmentBypass");
        blowdownToCooldownNode = new HeatNode();
        blowdownToCooldownNode.setName(
                "Blowdown#ToCooldownNode");
        blowdownCooldownResistance = new HeatSimpleFlowResistance();
        blowdownCooldownResistance.setName(
                "Blowdown#CooldownResistance");
        blowdownCooldown = new HeatExchangerNoMass();
        blowdownCooldown.initGenerateNodes();
        blowdownCooldown.initName("Blowdown#Cooldown");
        blowdownValveCoolant = new HeatValve();
        blowdownValveCoolant.initName("Blowdown#ValveCoolant");
        blowdownCoolantCollector = new HeatSimpleFlowResistance();
        blowdownCoolantCollector.setName("Blowdown#CoolantCollector");
        blowdownTreatment = new HeatVolumizedFlowResistance();
        blowdownTreatment.setName("Blowdown#Treatment");
        blowdownTreatedOutNode = new HeatNode();
        blowdownTreatedOutNode.setName("Blowdown#TreatedOutNode");
        blowdownValveRegeneratedToDrums = new HeatValve();
        blowdownValveRegeneratedToDrums.initName(
                "Blowdown#ValveRegeneratedToDrums");
        blowdownValveDrain = new HeatValve();
        blowdownValveDrain.initName("Blowdown#ValveDrain");
        for (int idx = 0; idx < 2; idx++) {
            blowdownReturnValve[idx] = new HeatValve();
            blowdownReturnValve[idx].initName(
                    "Blowdown#ReturnValve" + (idx + 1));
            blowdownReturnNode[idx] = new HeatNode();
            blowdownReturnNode[idx].setName("Blowdown#ReturnNode" + (idx + 1));
            blowdownReturn[idx] = new HeatVolumizedFlowResistance();
            blowdownReturn[idx].setName("Blowdown#Return" + (idx + 1));
        }

        for (int idx = 0; idx < 2; idx++) {
            deaerator[idx] = new PhasedClosedSteamedReservoir(Water.INSTANCE);
            deaerator[idx].setName("Deaerator" + (idx + 1));
            deaeratorOutNode[idx] = new PhasedNode();
            deaeratorOutNode[idx].setName(
                    "Deaerator" + (idx + 1) + "#OutNode");
            deaeratorInNode[idx] = new PhasedNode();
            deaeratorInNode[idx].setName(
                    "Deaerator" + (idx + 1) + "#InNode");
            deaeratorToFeedwaterConverter[idx]
                    = new PhasedHeatFluidConverter(Water.INSTANCE);
            deaeratorToFeedwaterConverter[idx].setName(
                    "Deaerator" + (idx + 1) + "#ToFeedwaterConverter");
            deaeratorFeedwaterOutHeatNode[idx] = new HeatNode();
            deaeratorFeedwaterOutHeatNode[idx].setName(
                    "Deaerator" + (idx + 1) + "#FeedwaterOutHeatNode");
            deaeratorSteamInRegValve[idx] = new PhasedValveControlled();
            deaeratorSteamInRegValve[idx].registerController(new PIControl());
            deaeratorSteamInRegValve[idx].initName(
                    "Deaerator" + (idx + 1) + "#SteamInRegValve");
            deaeratorSteamInNode[idx] = new PhasedNode();
            deaeratorSteamInNode[idx].setName(
                    "Deaerator" + (idx + 1) + "#SteaminNode");
            deaeratorSteamFromMain[idx] = new PhasedValve();
            deaeratorSteamFromMain[idx].initName(
                    "Deaerator" + (idx + 1) + "#SteamFromMain");
        }
        deaeratorSteamMiddle = new PhasedNode();
        deaeratorSteamMiddle.setName("Deaerator#SteamMiddle");
        for (int idx = 0; idx < 2; idx++) {
            deaeratorSteamDistribution[idx]
                    = new PhasedSimpleFlowResistance();
            deaeratorSteamDistribution[idx].setName(
                    "Deaerator" + (idx + 1) + "#SteamDistribution");
            deaeratorToDrainConverter[idx]
                    = new PhasedHeatFluidConverter(Water.INSTANCE);
            deaeratorToDrainConverter[idx].setName(
                    "Deaerator" + (idx + 1) + "#ToDrainConverter");
            deaeratorDrainOutHeatNode[idx] = new HeatNode();
            deaeratorDrainOutHeatNode[idx].setName(
                    "Deaerator" + (idx + 1) + "#DrainOutHeatNode");
            deaeratorDrain[idx] = new HeatValve();
            deaeratorDrain[idx].initName("Deaerator" + (idx + 1) + "#Drain");
            deaeratorVentNode[idx] = new PhasedNode();
            deaeratorVentNode[idx].setName(
                    "Deaerator" + (idx + 1) + "#VentNode");
            deaeratorVent[idx] = new PhasedValve();
            deaeratorVent[idx].initName("Deaerator" + (idx + 1) + "#Vent");
        }

        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 2; jdx++) {
                feedwaterPump[idx][jdx] = new ThermalHeatFluidPump();
                feedwaterPump[idx][jdx].initName(
                        "Feedwater" + (idx + 1) + "#Pump" + (jdx + 1));
            }
            feedwaterSparePumpInValve[idx] = new HeatValve();
            feedwaterSparePumpInValve[idx].initName(
                    "Feedwater" + (idx + 1) + "#SparePumpInValve");
        }
        feedwaterSparePumpIn = new HeatNode();
        feedwaterSparePumpIn.setName("Feedwater#SparePumpIn");
        feedwaterPump3 = new ThermalHeatFluidPump();
        feedwaterPump3.initName("Feedwater#Pump3");
        feedwaterSparePumpOut = new HeatNode();
        feedwaterSparePumpOut.setName("Feedwater#SparePumpOut");
        for (int idx = 0; idx < 2; idx++) {
            feedwaterSparePumpOutValve[idx] = new HeatValve();
            feedwaterSparePumpOutValve[idx].initName(
                    "Feedwater" + (idx + 1) + "#SparePumpOutValve");
            feedwaterPumpCollectorNodes[idx] = new HeatNode();
            feedwaterPumpCollectorNodes[idx].setName(
                    "Feedwater" + (idx + 1) + "#PumpCollectorNodes");
            feedwaterMinFlowValve[idx] = new HeatValve();
            feedwaterMinFlowValve[idx].initName(
                    "Feedwater" + (idx + 1) + "#MinFlowValve");
            feedwaterMinFlowNode[idx] = new HeatNode();
            feedwaterMinFlowNode[idx].setName(
                    "Feedwater" + (idx + 1) + "#MinFlowNode");
            feedwaterMinFlowConverter[idx]
                    = new PhasedHeatFluidConverter(Water.INSTANCE);
            feedwaterMinFlowConverter[idx].setName(
                    "Feedwater" + (idx + 1) + "#MinFlowConverter");
            feedwaterStartupReductionValve[idx] = new HeatValve();
            feedwaterStartupReductionValve[idx].initName(
                    "Feedwater" + (idx + 1) + "#StartupReductionValve");
            feedwaterAfterStartupNode[idx] = new HeatNode();
            feedwaterAfterStartupNode[idx].setName(
                    "Feedwater" + (idx + 1) + "#AfterStartupNode");
            for (int jdx = 0; jdx < 3; jdx++) {
                feedwaterShutoffValve[idx][jdx] = new HeatValve();
                feedwaterShutoffValve[idx][jdx]
                        .initName("Feedwater" + (idx + 1)
                                + "#ShutoffValve" + (jdx + 1));
                feedwaterIntoFlowRegNode[idx][jdx] = new HeatNode();
                feedwaterIntoFlowRegNode[idx][jdx].setName(
                        "Feedwater" + (idx + 1)
                        + "#IntoFlowRegNode" + (jdx + 1));
                feedwaterFlowRegulationValve[idx][jdx]
                        = new HeatValveControlled();
                // Name has to match the designator on the GUI element. like:
                // Feedwater1#FlowRegulationValve3
                feedwaterFlowRegulationValve[idx][jdx].registerController(
                        new PIDControl());
                feedwaterFlowRegulationValve[idx][jdx]
                        .initName("Feedwater" + (idx + 1)
                                + "#FlowRegulationValve" + (jdx + 1));
            }
        }

        // Auxiliary Condensation
        for (int idx = 0; idx < 2; idx++) {
            auxCondSteamValve[idx] = new PhasedValveControlled();
            auxCondSteamValve[idx].registerController(new PIControl());
            auxCondSteamValve[idx].initName(
                    "AuxCond" + (idx + 1) + "#SteamValve");
            auxCondensers[idx] = new PhasedCondenserNoMass(Water.INSTANCE);
            auxCondensers[idx].initGenerateNodes();
            auxCondensers[idx].initName("AuxCond" + (idx + 1) + "#Condenser");
            auxCondCoolantValve[idx] = new HeatValve();
            auxCondCoolantValve[idx].initName(
                    "AuxCond" + (idx + 1) + "#CoolantValve");
            auxCondCoolantCollector[idx] = new HeatSimpleFlowResistance();
            auxCondCoolantCollector[idx].setName(
                    "AuxCond" + (idx + 1) + "#CoolantCollector");
            auxCondOutConverter[idx]
                    = new PhasedHeatFluidConverter(Water.INSTANCE);
            auxCondOutConverter[idx].setName(
                    "AuxCond" + (idx + 1) + "#CondOutConverter");
            auxCondCondenserOutNode[idx] = new HeatNode();
            auxCondCondenserOutNode[idx].setName(
                    "AuxCond" + (idx + 1) + "#CondenserOutNode");
            auxCondCondensateValve[idx] = new HeatValveControlled();
            auxCondCondensateValve[idx].registerController(new PIControl());
            auxCondCondensateValve[idx].initName(
                    "AuxCond" + (idx + 1) + "#CondensateValve");
        }
        auxCondCondInNode = new HeatNode();
        auxCondCondInNode.setName("AuxCond#CondInNode");
        auxCondBypass = new HeatValve();
        auxCondBypass.initName("AuxCond#Bypass");
        for (int idx = 0; idx < 2; idx++) {
            auxCondPumps[idx] = new ThermalHeatFluidPumpSimple();
            auxCondPumps[idx].initName("AuxCond" + (idx + 1) + "#CondPumps");
        }
        auxCondCollectorNode = new HeatNode();
        auxCondCollectorNode.setName("AuxCond#ConllectorNode");
        auxCondHeightDifference = new HeatEffortSource();
        auxCondHeightDifference.setName("AuxCond#HeightDifference");
        auxCondDistributorNode = new HeatNode();
        auxCondDistributorNode.setName("AuxCond#DistributorNode");
        auxCondValveToHotwell = new HeatValve();
        auxCondValveToHotwell.initName("AuxCond#ToHotwell");
        auxCondValveToHotwellHeatNode = new HeatNode();
        auxCondValveToHotwellHeatNode.setName("AuxCond#ToHotwellHeatNode");
        auxCondValveToHotwellConverter = new PhasedHeatFluidConverter(Water.INSTANCE);
        auxCondValveToHotwellConverter.setName("AuxCond#ToHotwellConverter");
        // auxCondValveToHotwellPhasedNode = new PhasedNode();
        // auxCondValveToHotwellPhasedNode.setName("AuxCond#ToHotwellPhasedNode");
        auxCondValveToDrain = new HeatValve();
        auxCondValveToDrain.initName("AuxCond#ToDrain");

        // Steam Dump
        for (int idx = 0; idx < mainSteamDump.length; idx++) {
            mainSteamDump[idx] = new PhasedValveControlled();
            mainSteamDump[idx].registerController(new PIDControl());
            mainSteamDump[idx].initName(
                    "Main" + (idx + 1) + "#SteamDump");
        }

        // Condensation
        hotwell = new PhasedCondenserNoMass(Water.INSTANCE);
        hotwell.initName("Hotwell");
        hotwell.initGenerateNodes();
        hotwellOutConverter = new PhasedHeatFluidConverter(Water.INSTANCE);
        hotwellOutConverter.setName("Hotwell#OutConverter");
        hotwellOutNode = new HeatNode();
        hotwellOutNode.setName("Hotwell#OutNode");
        for (int idx = 0; idx < 3; idx++) {
            condensationHotwellPump[idx] = new ThermalHeatFluidPump();
            condensationHotwellPump[idx].initName(
                    "Condensation" + (idx + 1) + "#HotwellPump");
        }
        condensationPumpOut = new HeatNode();
        condensationPumpOut.setName("Condensation#PumpOut");
        condensationMinFlowValve = new HeatValve();
        condensationMinFlowValve.initName("Condensation#MinFlowValve");
        condensationMinFlowNode = new HeatNode();
        condensationMinFlowNode.setName("Condensation#MinFlowNode");
        condensationMinFlowConverter
                = new PhasedHeatFluidConverter(Water.INSTANCE);
        condensationMinFlowConverter.setName("Condensation#MinFlowConverter");
        condensationBoosterBypass = new HeatValve();
        condensationBoosterBypass.initName("Condensation#BoosterBypass");
        // condensationEjectorDummy = new HeatVolumizedFlowResistance();
        // condensationEjectorDummy.setName("Condensation#EjectorDummy");
        condensationBoosterPumpIn = new HeatNode();
        condensationBoosterPumpIn.setName("Condensation#BoosterPumpIn");
        for (int idx = 0; idx < 3; idx++) {
            condensationCondensatePump[idx] = new ThermalHeatFluidPump();
            condensationCondensatePump[idx].initName(
                    "Condensation" + (idx + 1) + "#CondensatePump");
        }
        for (int idx = 0; idx < 2; idx++) {
            condensationValveToDA[idx] = new HeatValveControlled();
            condensationValveToDA[idx].registerController(new PIControl());
            condensationValveToDA[idx].initName(
                    "Condensation" + (idx + 1) + "#ValveToDA");
            condensationValveOut[idx] = new HeatNode();
            condensationValveOut[idx].setName(
                    "Condensation" + (idx + 1) + "#ValveOut");
            condensationToDeaeratorConverter[idx]
                    = new PhasedHeatFluidConverter(Water.INSTANCE);
            condensationToDeaeratorConverter[idx].setName(
                    "Condensation" + (idx + 1) + "#ToDeaeratorConverter");
        }

        hotwellFillValveConverter = new PhasedHeatFluidConverter(Water.INSTANCE);
        hotwellFillValveConverter.setName("Hotwell#FillValveConverter");
        hotwellFillNode = new HeatNode();
        hotwellFillNode.setName("Hotwell#FillNode");
        hotwellFillValve = new HeatValveControlled();
        hotwellFillValve.registerController(new PIControl());
        hotwellFillValve.initName("Hotwell#FillValve");
        hotwellDrainValve = new HeatValveControlled();
        hotwellDrainValve.registerController(new PIControl());
        hotwellDrainValve.initName("Hotwell#DrainValve");

        for (int idx = 0; idx < condenserCooler.length; idx++) {
            condenserCooler[idx] = new PhasedHeatExchangerNoMass(Water.INSTANCE);
            condenserCooler[idx].initName(
                    "Condenser#Cooler" + (idx + 1));
            condenserCoolerIn[idx] = new PhasedNode();
            condenserCoolerIn[idx].setName(
                    "Condenser#Cooler" + (idx + 1) + "#In");
        }
        for (int idx = 0; idx < condenserCoolerSecondaryNode.length; idx++) {
            condenserCoolerSecondaryNode[idx] = new HeatNode();
            condenserCoolerSecondaryNode[idx].setName(
                    "Condenser" + (idx + 1) + "#SecondaryNode");
        }
        condenserCoolantCollector = new HeatSimpleFlowResistance();
        condenserCoolantCollector.setName("Condenser#CoolantCollector");

        // Ejectors (both startup and main)
        ejectorTurbineTapNode = new PhasedNode();
        ejectorTurbineTapNode.setName("EjectorDummyTurbineTap");
        for (int idx = 0; idx < 2; idx++) {
            ejectorStartup[idx] = new PhasedValve();
            ejectorStartup[idx].initName(
                    "EjectorStartup" + (idx + 1));
        }
        for (int idx = 0; idx < 3; idx++) {
            ejectorMainSteamValve[idx] = new PhasedValve();
            ejectorMainSteamValve[idx].initName(
                    "EjectorMain" + (idx + 1) + "#SteamValve");
            ejectorSuctionValve[idx] = new DummyValve();
            ejectorSuctionValve[idx].initName(
                    "EjectorMain" + (idx + 1) + "#SuctionValve");
            ejectorMain[idx] = new PhasedHeatExchangerNoMass(Water.INSTANCE);
            ejectorMain[idx].initGenerateNodes();
            ejectorMain[idx].initName("EjectorMain" + (idx + 1));
            ejectorMainCondensate[idx]
                    = new PhasedHeatFluidConverter(Water.INSTANCE);
            ejectorMainCondensate[idx].setName(
                    "EjectorMain" + (idx + 1) + "#Condensate");
            ejectorMainCondensateOut[idx] = new HeatNode();
            ejectorMainCondensateOut[idx].setName(
                    "EjectorMain" + (idx + 1) + "#CondensateOut");
            ejectorLevel[idx] = new HeatEffortSource();
            ejectorLevel[idx].setName("EjectorMain" + (idx + 1) + "#Level");
            ejectorMainCondensateUp[idx] = new HeatNode();
            ejectorMainCondensateUp[idx].setName(
                    "EjectorMain" + (idx + 1) + "#CondensateUp");
            ejectorMainCondensateValve[idx] = new HeatValve();
            ejectorMainCondensateValve[idx].initName("EjectorMain"
                    + (idx + 1) + "#CondensateValve");
            ejectorMainFlowIn[idx] = new HeatValve();
            ejectorMainFlowIn[idx].initName(
                    "EjectorMain" + (idx + 1) + "#FlowIn");
            ejectorMainFlowReistance[idx] = new HeatVolumizedFlowResistance();
            ejectorMainFlowReistance[idx].setName(
                    "EjectorMain" + (idx + 1) + "#FlowResistance");
            ejectorMainFlowReistanceNode[idx] = new HeatNode();
            ejectorMainFlowReistanceNode[idx].setName(
                    "EjectorMain" + (idx + 1) + "#FlowResistanceNode");
            ejectorMainFlowOut[idx] = new HeatValve();
            ejectorMainFlowOut[idx].initName(
                    "EjectorMain" + (idx + 1) + "#FlowOut");
        }
        ejectorMainBypass = new HeatValve();
        ejectorMainBypass.initName("EjectorMain#Bypass");
        ejectorMainFlowOutNode = new HeatNode();
        ejectorMainFlowOutNode.setName("EjectorMain#FlowOutNode");
        ejectorToHotwellHeatNode = new HeatNode();
        ejectorToHotwellHeatNode.setName("Ejector#ToHotwellHeatNode");
        ejectorToHotwellConverter = new PhasedHeatFluidConverter(Water.INSTANCE);
        ejectorToHotwellConverter.setName("Ejector#ToHotwellConverter");
        //ejectorToHotwellPhasedNode = new PhasedNode();
        // ejectorToHotwellPhasedNode.setName("Ejector#ToHotwellPhasedNode");

        polishingIntakeValve = new HeatValve();
        polishingIntakeValve.initName("Polishing#IntakeValve");
        polishingIntakeNode = new HeatNode();
        polishingIntakeNode.setName("Polishing#IntakeNode");
        for (int idx = 0; idx < 2; idx++) {
            condensatePolisher[idx] = new CondensatePolisher(idx + 1);
        }
        polishingOutletNode = new HeatNode();
        polishingOutletNode.setName("Polishing#OutletNode");
        polishingOutletValve = new HeatValve();
        polishingOutletValve.initName("Polishing#OutletValve");
        polishingBypass = new HeatValve();
        polishingBypass.initName("Polishing#Bypass");
        polishingToStorageValve = new HeatValve();
        polishingToStorageValve.initName("Polishing#ToCondensateStorageValve");

        for (int idx = 0; idx < 3; idx++) {
            preheater[idx] = new PhasedCondenserNoMass(Water.INSTANCE);
            preheater[idx].initGenerateNodes();
            preheater[idx].initName(
                    "Preheater" + (idx + 1));
        }
        for (int idx = 0; idx < 2; idx++) {
            preheaterCondensateCooler[idx]
                    = new PhasedHeatExchangerNoMass(Water.INSTANCE);
            preheaterCondensateCooler[idx].initName("Preheater"
                    + (idx + 1) + "#CondensateCooler");
        }

        preheaterCondensateIn = new HeatNode();
        preheaterCondensateIn.setName("preheaterCondensateIn");

        for (int idx = 0; idx < 2; idx++) {
            preheaterCondensateCoolerIn[idx] = new PhasedNode();
            preheaterCondensateCoolerIn[idx].setName("Preheater"
                    + (idx + 1) + "#CondensateCoolerIn");
        }
        for (int idx = 0; idx < 3; idx++) {
            preheaterPiping[idx] = new HeatVolumizedFlowResistance();
            preheaterPiping[idx].setName("Preheater"
                    + (idx + 1) + "#Piping");
        }
        for (int idx = 0; idx < 2; idx++) {
            preheaterPipingOut[idx] = new HeatNode();
            preheaterPipingOut[idx].setName("Preheater"
                    + (idx + 1) + "#PipingOut");
        }
        for (int idx = 0; idx < 3; idx++) {
            preheaterCondensateValve[idx]
                    = new PhasedValveControlled();
            preheaterCondensateValve[idx]
                    .registerController(new PIControl());
            preheaterCondensateValve[idx].initName(
                    "Preheater" + (idx + 1) + "#CondensateValve");

            preheaterCondensateHeight[idx] = new PhasedEffortSource();
            preheaterCondensateHeight[idx].setName(
                    "Preheater" + (idx + 1) + "#CondensateHeight");
            preheaterCondensateHeightNode[idx] = new PhasedNode();
            preheaterCondensateHeightNode[idx].setName(
                    "Preheater" + (idx + 1) + "#CondensateHeightNode");
        }

        // Valves to turbine inlet
        for (int idx = 0; idx < 2; idx++) {
            turbineTripValve[idx] = new PhasedValve();
            turbineTripValve[idx].initName(
                    "Turbine" + (idx + 1) + "#TripValve");
            turbineSteamIn[idx] = new PhasedNode();
            turbineSteamIn[idx].setName(
                    "Turbine" + (idx + 1) + "#SteamIn");
            turbineStartupSteamValve[idx] = new PhasedValveControlled();
            turbineStartupSteamValve[idx].registerController(new PIControl());
            turbineStartupSteamValve[idx].initName(
                    "Turbine" + (idx + 1) + "#StartupSteamValve");
            turbineMainSteamValve[idx] = new PhasedValveControlled();
            turbineMainSteamValve[idx].registerController(new PIDControl());
            turbineMainSteamValve[idx].initName(
                    "Turbine" + (idx + 1) + "#MainSteamValve");
            turbineReheaterSteamValve[idx] = new PhasedValveControlled();
            turbineReheaterSteamValve[idx].registerController(new PIControl());
            turbineReheaterSteamValve[idx].initName(
                    "Turbine" + (idx + 1) + "#ReheaterSteamValve");
        }
        turbineHighPressureIn = new PhasedNode();
        turbineHighPressureIn.setName("Turbine#HighPressureIn");
        turbineHighPressureInMass = new PhasedThermalExchanger(Water.INSTANCE);
        turbineHighPressureInMass.setName("Turbine#HighPressureInMass");
        turbineHighPressureMidIn = new PhasedNode();
        turbineHighPressureMidIn.setName("Turbine#HighPressureMidIn");
        turbineHighPressureFirst = new PhasedTurbineStage(Water.INSTANCE);
        turbineHighPressureFirst.setName("Turbine#HighPressureFirst");
        turbineHighPressureInside = new PhasedNode();
        turbineHighPressureInside.setName("Turbine#HighPressureInside");
        turbineHighPressureTapValve = new PhasedValve();
        turbineHighPressureTapValve.initName("Turbine#HighPressureTapValve");
        turbineHighPressureSecond = new PhasedTurbineStage(Water.INSTANCE);
        turbineHighPressureSecond.setName("Turbine#HighPressureSecond");
        turbineHighPressureMidOut = new PhasedNode();
        turbineHighPressureMidOut.setName("Turbine#HighPressureMidOut");
        turbineHighPressureOutMass = new PhasedThermalExchanger(Water.INSTANCE);
        turbineHighPressureOutMass.setName("Turbine#HighPressureOutMass");
        turbineReheaterSteam = new PhasedNode();
        turbineReheaterSteam.setName("Turbine#ReheaterSteam");
        turbineReheaterTripValve = new PhasedValve();
        turbineReheaterTripValve.initName("Turbine#ReheaterTripValve");
        turbineReheaterPriValvesMidNode = new PhasedNode();
        turbineReheaterPriValvesMidNode.setName(
                "Turbine#ReheaterPriValvesMidNode");
        turbineReheaterTrimValve = new PhasedValve();
        turbineReheaterTrimValve.initName("Turbine#ReheaterTrimValve");
        turbineReheater = new PhasedSuperheater(Water.INSTANCE);
        turbineReheater.initGenerateNodes();
        turbineReheater.initName("Turbine#Superheater");
        turbineRehasterMass = new PhasedVolumizedFlowResistance(Water.INSTANCE);
        turbineRehasterMass.setName("Turbine#ReheaterMass");
        turbineRehasterMassOut = new PhasedNode();
        turbineRehasterMassOut.setName("Turbine#ReheaterMassOut");
        for (int idx = 0; idx < 2; idx++) {
            turbineReheaterCondensateValve[idx] = new PhasedValveControlled();
            turbineReheaterCondensateValve[idx].registerController(
                    new PIControl());
            turbineReheaterCondensateValve[idx].initName(
                    "Turbine" + (idx + 1) + "#ReheaterCondensateValve");
            turbineReheaterCondensateToHeight[idx] = new PhasedNode();
            turbineReheaterCondensateToHeight[idx].setName(
                    "Turbine" + (idx + 1) + "#ReheaterCondensateToHeight");
            turbineReheaterToDaCondensateHeight[idx] = new PhasedEffortSource();
            turbineReheaterToDaCondensateHeight[idx].setName(
                    "Turbine" + (idx + 1) + "#ReheaterCondensateHeight");
            turbineReheaterCondensateNode[idx] = new PhasedNode();
            turbineReheaterCondensateNode[idx].setName(
                    "Turbine" + (idx + 1) + "#ReheaterCondensateNode");
        }
        turbineReheaterCondensateDrain = new PhasedValveControlled();
        turbineReheaterCondensateDrain.registerController(new PIControl());
        turbineReheaterCondensateDrain.initName("Turbine#ReheaterCondensateDrain");
        turbineReheaterCondensateDrainOut = new PhasedNode();
        turbineReheaterCondensateDrainOut.setName("Turbine#ReheaterCondensateDrainOut");
        turbineReheaterCondensateHeight = new PhasedEffortSource();
        turbineReheaterCondensateHeight.setName("Turbine#ReheaterCondensateHeight");
        turbineLowPressureTripValve = new PhasedValve();
        turbineLowPressureTripValve.initName("Turbine#LowPressureTripValve");
        turbineLowPressureIn = new PhasedNode();
        turbineLowPressureIn.setName("Turbine#LowPressureIn");
        turbineLowPressureInMass = new PhasedThermalExchanger(Water.INSTANCE);
        turbineLowPressureInMass.setName("Turbine#LowPressureInMass");
        turbineLowPressureMidIn = new PhasedNode();
        turbineLowPressureMidIn.setName("Turbine#LowPressureMidIn");
        for (int idx = 0; idx < 5; idx++) {
            turbineLowPressureStage[idx]
                    = new PhasedTurbineStage(Water.INSTANCE);
            turbineLowPressureStage[idx].setName(
                    "Turbine" + (idx + 1) + "#LowPressureStage");
        }
        for (int idx = 0; idx < 4; idx++) {
            turbineLowPressureStageOut[idx] = new PhasedNode();
            turbineLowPressureStageOut[idx].setName(
                    "Turbine" + (idx + 1) + "#LowPressureStageOut");
            turbineLowPressureTapValve[idx] = new PhasedValve();
            turbineLowPressureTapValve[idx].initName(
                    "Turbine" + (idx + 1) + "#LowPressureTapValve");
        }
        turbineLowPressureMidOut = new PhasedNode();
        turbineLowPressureMidOut.setName("Turbine#LowPressureMidOut");
        turbineLowPressureOutMass = new PhasedThermalExchanger(Water.INSTANCE);
        turbineLowPressureOutMass.setName("Turbine#LowPressureOutMass");

        bubblerPool = new PhasedClosedSteamedReservoir(Water.INSTANCE);
        bubblerPool.setName("Bubbler#Pool");
        for (int idx = 0; idx < bubblerPoolIn.length; idx++) {
            bubblerPoolIn[idx] = new PhasedNode();
            bubblerPoolIn[idx].setName("Bubbler"
                    + (idx + 1) + "#PoolIn");
        }
        for (int idx = 0; idx < bubblerPoolInConverter.length; idx++) {
            bubblerPoolInConverter[idx] = new PhasedHeatFluidConverter(
                    Water.INSTANCE);
            bubblerPoolInConverter[idx].setName("Bubbler"
                    + (idx + 1) + "#PoolInConverter");
            bubblerPoolHeatIn[idx] = new HeatNode();
            bubblerPoolHeatIn[idx].setName("Bubbler"
                    + (idx + 1) + "#PoolHeatIn");
        }
        for (int idx = 0; idx < bubblerPoolOut.length; idx++) {
            bubblerPoolOut[idx] = new PhasedNode();
            bubblerPoolOut[idx].setName("Bubbler"
                    + (idx + 1) + "#PoolOut");
        }
        for (int idx = 0; idx < bubblerPoolOutConverter.length; idx++) {
            bubblerPoolOutConverter[idx] = new PhasedHeatFluidConverter(
                    Water.INSTANCE);
            bubblerPoolOutConverter[idx].setName("Bubbler"
                    + (idx + 1) + "#PoolOutConverter");
            bubblerPoolHeatOut[idx] = new HeatNode();
            bubblerPoolHeatOut[idx].setName("Bubbler"
                    + (idx + 1) + "#PoolHeatOut");
        }
        for (int idx = 0; idx < makeupInFromEccs.length; idx++) {
            makeupInFromEccs[idx] = new PhasedNode();
            makeupInFromEccs[idx].setName("Makeup"
                    + (idx + 1) + "#InFromECCS");
            makeupInConverter[idx] = new PhasedHeatFluidConverter(
                    Water.INSTANCE);
            makeupInConverter[idx].setName("Makeup"
                    + (idx + 1) + "#InConverterFromECCS");
            makeupHeatInFromEccs[idx] = new HeatNode();
            makeupHeatInFromEccs[idx].setName("Makeup"
                    + (idx + 1) + "#HeatInFromECCS");
        }

        // The environment to dispose excess steam is modeled as an model origin
        // boundary. There are people in this world who have such a small mind 
        // that this actually is the way they think it could work. 
        environmentOrigin = new PhasedOrigin();
        environmentOrigin.setName("EnvironmentOrigin");
        environment = new PhasedNode();
        environment.setName("Environment");

        for (int idx = 0; idx < 2; idx++) {
            pressureReliefValveToPool[idx] = new PhasedValve();
            pressureReliefValveToPool[idx].initName(
                    "PRV" + (idx + 1) + "#ToPool");
            pressureReliefValveToEnvironment[idx] = new PhasedValve();
            pressureReliefValveToEnvironment[idx].initName(
                    "PRV" + (idx + 1) + "#ToEnvironment");
        }

        for (int idx = 0; idx < 2; idx++) {
            bubblerSprinklerPump[idx] = new ThermalHeatFluidPumpSimple();
            bubblerSprinklerPump[idx].initName("Bubbler"
                    + (idx + 1) + "#SprinklerPump");
            bubblerSprinklerPumpOut[idx] = new HeatNode();
            bubblerSprinklerPumpOut[idx].setName("Bubbler"
                    + (idx + 1) + "#SprinklerPumpOut");
            bubblerSprinklerCooler[idx] = new HeatExchangerNoMass();
            bubblerSprinklerCooler[idx].initName("Bubbler"
                    + (idx + 1) + "#SprinklerCooler");
            bubblerSprinklerCoolerIn[idx] = new HeatNode();
            bubblerSprinklerCoolerIn[idx].setName("Bubbler"
                    + (idx + 1) + "#SprinklerCoolerIn");
            bubblerSprinklerCoolerValve[idx] = new HeatValve();
            bubblerSprinklerCoolerValve[idx].initName("Bubbler"
                    + (idx + 1) + "#SprinklerCoolerValve");
        }

        // eccsCoolantDistributionNode = new HeatNode();
        // eccsCoolantDistributionNode.setName("ECCS#CoolantDistributionNode");
        // eccsCoolantCollectorNode = new HeatNode();
        // eccsCoolantCollectorNode.setName("ECCS#CoolantCollectorNode");
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 3; jdx++) {
                eccsFeedValve[idx][jdx] = new HeatValve();
                eccsFeedValve[idx][jdx].initName("ECCS"
                        + (10 * (idx + 1) + jdx + 1) + "#FeedValve");
                eccsFeedIn[idx][jdx] = new HeatNode();
                eccsFeedIn[idx][jdx].setName("ECCS"
                        + (10 * (idx + 1) + jdx + 1) + "#FeedIn");
                eccsFeedLine[idx][jdx] = new HeatVolumizedFlowResistance();
                eccsFeedLine[idx][jdx].setName("ECCS"
                        + (10 * (idx + 1) + jdx + 1) + "#FeedLine");
                eccsFeedLineIn[idx][jdx] = new HeatNode();
                eccsFeedLineIn[idx][jdx].setName("ECCS"
                        + (10 * (idx + 1) + jdx + 1) + "#FeedIn");
                eccsPspPumpValve[idx][jdx] = new HeatValveControlled();
                eccsPspPumpValve[idx][jdx].registerController(new TwoPointControl());
                eccsPspPumpValve[idx][jdx].initName("ECCS"
                        + (10 * (idx + 1) + jdx + 1) + "#PspPumpValve");
            }
        }
        for (int idx = 0; idx < 3; idx++) {
            eccsPspPumpOut[idx] = new HeatNode();
            eccsPspPumpOut[idx].setName("ECCS"
                    + (idx + 1) + "#PspPumpOut");
            eccsPspPump[idx] = new HeatFluidPump();
            eccsPspPump[idx].initName("ECCS"
                    + (idx + 1) + "#PspPump");
            eccsPspCooler[idx] = new HeatExchangerNoMass();
            eccsPspCooler[idx].initName("ECCS"
                    + (idx + 1) + "#PspCooler");
            eccsPspPumpCoolerOut[idx] = new HeatNode();
            eccsPspPumpCoolerOut[idx].setName("ECCS"
                    + (idx + 1) + "#PspPumpCoolerOut");
            eccsPspPumpCoolerIn[idx] = new HeatNode();
            eccsPspPumpCoolerIn[idx].setName("ECCS"
                    + (idx + 1) + "#PspPumpCoolerOut");
            eccsPspCoolantValve[idx] = new HeatValve();
            eccsPspCoolantValve[idx].initName("ECCS"
                    + (idx + 1) + "#PspCoolantValve");
        }
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 3; jdx++) {
                eccsCcsPumpValve[idx][jdx] = new HeatValveControlled();
                eccsCcsPumpValve[idx][jdx].registerController(new TwoPointControl());
                eccsCcsPumpValve[idx][jdx].initName("ECCS"
                        + (10 * (idx + 1) + jdx + 1) + "#CcsPumpValve");
            }
        }
        for (int idx = 0; idx < 3; idx++) {
            eccsCcsPumpOut[idx] = new HeatNode();
            eccsCcsPumpOut[idx].setName("ECCS"
                    + (idx + 1) + "#CcsPumpOut");
            eccsCcsPump[idx] = new HeatFluidPump();
            eccsCcsPump[idx].initName("ECCS"
                    + (idx + 1) + "#CcsPump");
        }
        eccsPvFillPump = new ThermalHeatFluidPumpSimple();
        eccsPvFillPump.initName("ECCS#PvFillPump");
        eccsPvFillPumpOut = new HeatNode();
        eccsPvFillPumpOut.setName("ECCS#PvFillPumpOut");
        for (int idx = 0; idx < 2; idx++) {
            eccsPvFillValve[idx] = new HeatValve();
            eccsPvFillValve[idx].initName("ECCS" + (idx + 1) + "#PvFillValve");
            eccsPressureVessel[idx] = new HeatClosedFluidTank();
            eccsPressureVessel[idx].setName("ECCS"
                    + (idx + 1) + "#PressureVessel");
            eccsPvNode[idx] = new HeatNode();
            eccsPvNode[idx].setName("ECCS" + (idx + 1) + "#PvNode");
            for (int jdx = 0; jdx < 2; jdx++) {
                eccsPvValve[idx][jdx] = new HeatValveControlled();
                eccsPvValve[idx][jdx].registerController(new TwoPointControl());
                eccsPvValve[idx][jdx].initName("ECCS"
                        + (10 * (idx + 1) + jdx + 1) + "#PvValve");
            }
            eccsFPFillValve[idx] = new HeatValveControlled();
            eccsFPFillValve[idx].registerController(new TwoPointControl());
            eccsFPFillValve[idx].initName("ECCS"
                    + (idx + 1) + "#FPFillValve");
            eccsPRValve[idx] = new PhasedValve();
            eccsPRValve[idx].initName("ECCS"
                    + (idx + 1) + "#PRValve");
            eccsDrainValve[idx] = new PhasedValve();
            eccsDrainValve[idx].initName("ECCS"
                    + (idx + 1) + "#DrainValve");
            eccsDrainValveOutNode[idx] = new PhasedNode();
            eccsDrainValveOutNode[idx].setName("ECCS"
                    + (idx + 1) + "#DrainValveOutNode");
            eccsDrainCooler[idx] = new PhasedHeatExchangerNoMass(Water.INSTANCE);
            eccsDrainCooler[idx].initName("ECCS"
                    + (idx + 1) + "DrainCooler");
            eccsDrainCoolerCoolantInNode[idx] = new HeatNode();
            eccsDrainCoolerCoolantInNode[idx].setName("ECCS"
                    + (idx + 1) + "#DrainCoolerCoolantInNode");
            eccsDrainCoolerValve[idx] = new HeatValve();
            eccsDrainCoolerValve[idx].initName("ECCS"
                    + (idx + 1) + "#DrainCoolerValve");
        }

        //</editor-fold>      
        blowdownBalanceControlLoop.setName("Blowdown#BalanceControl");
        solver.setString("ThermalLayoutMainSolver");

        // <editor-fold defaultstate="collapsed" desc="Control Setpoint instances">
        for (int idx = 0; idx < 2; idx++) {
            setpointDrumLevel[idx] = new Setpoint();
            setpointDrumLevel[idx].initName(
                    "Loop" + (idx + 1) + "#DrumLevelSetpoint");
            setpointDAPressure[idx] = new Setpoint();
            setpointDAPressure[idx].initName(
                    "Deaerator" + (idx + 1) + "#PressureSetpoint");
            setpointDALevel[idx] = new Setpoint();
            setpointDALevel[idx].initName(
                    "Deaerator" + (idx + 1) + "#LevelSetpoint");
            setpointAuxCondLevel[idx] = new Setpoint();
            setpointAuxCondLevel[idx].initName(
                    "AuxCond" + (idx + 1) + "#LevelSetpoint");
        }
        setpointHotwellUpperLevel = new Setpoint();
        setpointHotwellUpperLevel.initName("Hotwell#UpperSetpoint");
        setpointHotwellLowerLevel = new Setpoint();
        setpointHotwellLowerLevel.initName("Hotwell#LowerSetpoint");
        setpointDrumPressure = new Setpoint();
        setpointDrumPressure.initName("LoopPressureSetpoint");
        setpointDrumPressureOffset = new Setpoint();
        setpointDrumPressureOffset.initName("Loop#PressureSetpointOffset");
        setpointTurbineReheaterTemperature = new Setpoint();
        setpointTurbineReheaterTemperature.initName(
                "Turbine#SetpointReheaterTemperature");
        setpointTurbineReheaterLevel = new Setpoint();
        setpointTurbineReheaterLevel.initName(
                "Turbine#SetpointReheaterLevel");
        for (int idx = 0; idx < 3; idx++) {
            setpointPreheaterLevel[idx] = new Setpoint();
            setpointPreheaterLevel[idx].initName(
                    "Preheater" + (idx + 1) + "#LevelSetpoint");
        }

        // </editor-fold>
        // Generate integrators for cavitation status
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 4; jdx++) {
                mcpCavitaionState[idx][jdx] = new Integrator();
            }
        }
        for (int idx = 0; idx < 3; idx++) {
            boosterCavitationState[idx] = new Integrator();
        }
    }

    public void init() {
        turbine.initConnections();
        // <editor-fold defaultstate="collapsed" desc="Node-element connections">
        // Cold condensate storage
        makeupStorage.connectTo(makeupStorageDrainCollector);
        makeupStorage.connectTo(makeupStorageOut);
        // Fill / Drain is just done with a flow source.
        makeupOrigin.connectTo(makeupOriginNode);
        makeupFillDrainSource.connectBetween(makeupOriginNode, makeupStorageOut);
        for (int idx = 0; idx < 2; idx++) {
            makeupPumps[idx].getSuctionValve().connectTo(makeupStorageOut);
            makeupPumps[idx].getDischargeValve()
                    .connectTo(makeupPumpsOut);
        }

        // Coolant system: This distributes water to aux cond, aftercooler and
        // main condenser. 4 Main pumps and one aux pump are available.
        coolantOrigin.connectTo(coolantOriginNode);
        coolantAuxPump.getPumpEffortSource().connectTo(coolantOriginNode);
        coolantAuxPump.getDischargeValve().connectTo(coolantAuxNode);
        for (int idx = 0; idx < 4; idx++) {
            coolantMainPumps[idx].getPumpEffortSource()
                    .connectTo(coolantOriginNode);
            coolantMainPumps[idx].getDischargeValve()
                    .connectTo(coolantMainNode);
        }
        // A valve can be used to supply the blowdowncooldown or the aux 
        // condensers from the main pumps.
        coolantMainToAux.getValveElement().connectBetween(
                coolantAuxNode, coolantMainNode);

        // All element connections are made where the elements of that group
        // are configured. They all end in a sink node.
        coolantSink.connectTo(coolantSinkNode);

        // Define the primary loop from drum through mcps and reactor and back.
        for (int idx = 0; idx < 2; idx++) {
            // Steam Drum Blowdown (will be continued later at blowdown system)
            loopSteamDrum[idx].connectToVia(
                    loopFromDrumBlowdownConverter[idx],
                    loopNodeDrumBlowdownOut[idx]);
            loopFromDrumBlowdownConverter[idx].connectTo(
                    loopNodeDrumBlowdownHeatOut[idx]);
            // From steam drum through converter down to mcp suction header:
            loopSteamDrum[idx].connectToVia(
                    loopFromDrumConverter[idx], loopNodeDrumWaterOut[idx]);
            loopFromDrumConverter[idx].connectToVia(
                    loopDownflow[idx], loopFeedwaterIn[idx]);
            loopDownflow[idx].connectTo(loopCollector[idx]);
            // Place 4 MCPs parallel, each has a trim valve after it,
            for (int jdx = 0; jdx < 4; jdx++) {
                loopMcpAssembly[idx][jdx].getSuctionValve()
                        .connectTo(loopCollector[idx]);
                loopMcpAssembly[idx][jdx].getDischargeValve().connectToVia(
                        loopTrimValve[idx][jdx].getValveElement(),
                        loopTrimNode[idx][jdx]);
                loopTrimValve[idx][jdx].getValveElement()
                        .connectTo(loopMcpCollector[idx]);
            }
            loopMcpMass[idx].connectBetween(loopMcpCollector[idx],
                    loopDistributor[idx]);
            // Place bypass valve parallel to the MPCs
            loopBypass[idx].getValveElement().connectBetween(
                    loopCollector[idx], loopDistributor[idx]);
            // Connect the fuel elements - this is organized in the ReactorCore
            // class to not bloat this already bloated method too much. Each 
            // fuel channel has a connection between the distributor and the 
            // steam drum in and an additional connection to the bubbler pool
            // for leakage simulation.
            core.initConnectLoop(idx + 1,
                    loopDistributor[idx], loopSteamDrum[idx],
                    bubblerPoolIn[6 + idx]);
        }

        // Connect steam shutoff valves to drum 
        for (int idx = 0; idx < 2; idx++) {
            loopSteamDrum[idx].connectTo(mainSteamDrumNode[idx]);
            loopSteamDrum[idx].setSteamOut(mainSteamDrumNode[idx]);
            mainSteamShutoffValve[idx].getValveElement().connectBetween(
                    mainSteamDrumNode[idx], mainSteam[idx]);
        }

        // Build the blowdown system: 
        // 1st: Each steam drum has a designated blowdown out.
        // 2nd: a connection to a large pipe that goes to a trim valve 
        // connected to each distributor (thats the part that distributes 
        // coolant to fuel channels), connected to a common node.
        for (int idx = 0; idx < 2; idx++) {
            blowdownValveFromDrum[idx].getValveElement().connectBetween(
                    loopNodeDrumBlowdownHeatOut[idx], blowdownInCollectorNode);

            // From MCPs:
            blowdownPipeFromMcp[idx].connectBetween(
                    loopDistributor[idx], blowdownFromLoopNode[idx]);
            blowdownValveFromLoop[idx].getValveElement().connectBetween(
                    blowdownFromLoopNode[idx], blowdownInCollectorNode);
        }
        // Passive flow without pumps
        blowdownValvePassiveFlow.getValveElement().connectBetween(
                blowdownInCollectorNode, blowdownRegeneratorInCollectorNode);
        // Two parallel cooldown pumps are connected there
        for (int idx = 0; idx < 2; idx++) {
            blowdownCooldownPumps[idx].getSuctionValve().connectTo(
                    blowdownInCollectorNode);
            blowdownCooldownPumps[idx].getDischargeValve().connectTo(
                    blowdownPumpCollectorNode);
        }
        // valve on the left lower side
        blowdownValvePumpsToRegenerator.getValveElement().connectBetween(
                blowdownRegeneratorInCollectorNode, blowdownPumpCollectorNode);
        // Resistance on the input side of the regenerator
        blowdownToRegeneratorFirstResistance.connectTo(
                blowdownRegeneratorInCollectorNode);
        blowdownToRegeneratorFirstResistance.connectTo(
                blowdownRegenerator.getPrimarySide().getNode(0));
        blowdownValveRegeneratorToCooler.getValveElement().connectTo(
                blowdownRegenerator.getPrimarySide().getNode(1));
        blowdownValveRegeneratorToCooler.getValveElement().connectTo(
                blowdownToCooldownNode);
        // Valve richt to the pump collector node
        blowdownValvePumpsToCooler.getValveElement().connectBetween(
                blowdownPumpCollectorNode,
                blowdownToCooldownNode);
        blowdownCooldownResistance.connectBetween(blowdownToCooldownNode,
                blowdownCooldown.getPrimarySide().getNode(0));
        // Treatment bypass
        blowdownValveTreatmentBypass.getValveElement().connectBetween(
                blowdownCooldown.getPrimarySide().getNode(1),
                blowdownOutNode);
        // Flow path from cooldown out through regenerator to out node        
        blowdownTreatment.connectBetween(
                blowdownCooldown.getPrimarySide().getNode(1),
                blowdownTreatedOutNode);
        blowdownToRegeneratorSecondResistance.connectBetween(
                blowdownTreatedOutNode,
                blowdownRegenerator.getSecondarySide().getNode(0));
        blowdownValveRegeneratedToDrums.getValveElement().connectBetween(
                blowdownRegenerator.getSecondarySide().getNode(1),
                blowdownOutNode);
        // Add the drain back to makeup storage
        blowdownValveDrain.getValveElement().connectBetween(
                blowdownTreatedOutNode, makeupStorageDrainCollector);
        // Secondary coolant flow
        blowdownValveCoolant.getValveElement().connectBetween(
                coolantAuxNode,
                blowdownCooldown.getSecondarySide().getNode(1));
        // a simple bridged element is used as we have generated nodes already
        blowdownCoolantCollector.connectBetween(
                blowdownCooldown.getSecondarySide().getNode(0),
                coolantSinkNode);
        // Connect blowdown out valves to the feedwater collector via pipes
        for (int idx = 0; idx < 2; idx++) {
            blowdownReturnValve[idx].getValveElement().connectTo(
                    blowdownOutNode);
            blowdownReturnValve[idx].getValveElement().connectTo(
                    blowdownReturnNode[idx]);
            blowdownReturn[idx].connectBetween(
                    blowdownReturnNode[idx], loopFeedwaterIn[idx]);
        }

        // Deaerators
        for (int idx = 0; idx < 2; idx++) {
            // DA has two nodes for in and outflow. The Steam for heating it up
            // will simply be added to the inNode.
            deaerator[idx].connectTo(deaeratorOutNode[idx]);
            deaerator[idx].connectTo(deaeratorInNode[idx]);
            // only heat fluid will leave DA, place a conveter after
            deaeratorToFeedwaterConverter[idx].connectBetween(
                    deaeratorOutNode[idx],
                    deaeratorFeedwaterOutHeatNode[idx]);
            // Drain gets its own converter, this allows the model to be split 
            // to its own path for a separate subnet solution. Otherwise model
            // complexity would explode
            deaeratorToDrainConverter[idx].connectBetween(
                    deaeratorOutNode[idx],
                    deaeratorDrainOutHeatNode[idx]);
            deaeratorDrain[idx].getValveElement().connectBetween(
                    deaeratorDrainOutHeatNode[idx],
                    makeupStorageDrainCollector);
            // Steam in from main
            deaeratorSteamFromMain[idx].getValveElement().connectBetween(
                    mainSteam[idx], deaeratorSteamInNode[idx]);
            deaeratorSteamInRegValve[idx].getValveElement().connectBetween(
                    deaeratorSteamInNode[idx], deaeratorInNode[idx]);
            // Middle connection with flow resistance to common
            // mid point,
            deaeratorSteamDistribution[idx].connectBetween(
                    deaeratorSteamInNode[idx], deaeratorSteamMiddle);
            // The turbine tap gets connected between both steam valves.
            // See Turbine section for this connection.
            // The vent takes the steam out of the DA like the steam drums
            // deliver their steam and leads it through the same condenser
            // cooler as the startup ejectors into the hotwell.
            deaerator[idx].connectTo(deaeratorVentNode[idx]);
            deaerator[idx].setSteamOut(deaeratorVentNode[idx]);
            deaeratorVent[idx].getValveElement().connectBetween(
                    deaeratorVentNode[idx], condenserCoolerIn[1]);
        }
        // Feedwater Pumps
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 2; jdx++) {
                // 2 Pumps on both sides
                feedwaterPump[idx][jdx].getSuctionValve().connectTo(
                        deaeratorFeedwaterOutHeatNode[idx]);
                feedwaterPump[idx][jdx].getDischargeValve().connectTo(
                        feedwaterPumpCollectorNodes[idx]);
            }
            // Valve from both DAs to spare pump in
            feedwaterSparePumpInValve[idx].getValveElement().connectBetween(
                    deaeratorFeedwaterOutHeatNode[idx], feedwaterSparePumpIn);
        }
        feedwaterPump3.getSuctionValve().connectTo(feedwaterSparePumpIn);
        feedwaterPump3.getDischargeValve().connectTo(feedwaterSparePumpOut);
        // Pumps to drum connection, this is a bit messed up. It gets 
        // distributed from collector node as follows:
        // - StartRed - aftSNode - ShutoffValve[0] - intoFlowRegN[0] - flowRegV
        // - ShutoffValve[1] - intoFlowRegN[1] - flowRegV[2]
        // - ShutoffValve[2] - intoFlowRegN[2] - flowRegV[2]
        for (int idx = 0; idx < 2; idx++) { // idx is still loop side btw.
            // Distribution to both sides with out valves:
            feedwaterSparePumpOutValve[idx].getValveElement().connectBetween(
                    feedwaterPumpCollectorNodes[idx], feedwaterSparePumpOut);
            // Minimum flow return from the collector node into the deaerator
            // of the same side, entering it like the condensate does.
            feedwaterMinFlowValve[idx].getValveElement().connectBetween(
                    feedwaterPumpCollectorNodes[idx], feedwaterMinFlowNode[idx]);
            feedwaterMinFlowConverter[idx].connectBetween(
                    feedwaterMinFlowNode[idx], deaeratorInNode[idx]);
            // Connect 1 Startup and 2 Main flow valves:
            feedwaterStartupReductionValve[idx].getValveElement()
                    .connectBetween(feedwaterPumpCollectorNodes[idx],
                            feedwaterAfterStartupNode[idx]);
            // Statup shutoff after first flow reduction valve
            feedwaterShutoffValve[idx][0].getValveElement().connectBetween(
                    feedwaterAfterStartupNode[idx],
                    feedwaterIntoFlowRegNode[idx][0]);
            for (int jdx = 1; jdx < 3; jdx++) {
                // Remaining two shutoff valves
                feedwaterShutoffValve[idx][jdx].getValveElement()
                        .connectBetween(feedwaterPumpCollectorNodes[idx],
                                feedwaterIntoFlowRegNode[idx][jdx]);
            }
            for (int jdx = 0; jdx < 3; jdx++) {
                // flow regulator valves to drum feedwater in
                feedwaterFlowRegulationValve[idx][jdx].getValveElement()
                        .connectBetween(feedwaterIntoFlowRegNode[idx][jdx],
                                loopFeedwaterIn[idx]);
            }
        }

        // Auxiliary Condenser
        for (int idx = 0; idx < 2; idx++) {
            // Coolant supply
            auxCondCoolantValve[idx].getValveElement().connectBetween(
                    coolantAuxNode,
                    auxCondensers[idx].getHeatNode(
                            PhasedCondenserNoMass.SECONDARY_IN));
            auxCondCoolantCollector[idx].connectBetween(auxCondensers[idx]
                    .getHeatNode(PhasedCondenserNoMass.SECONDARY_OUT),
                    coolantSinkNode);
            // Steam into condenser
            auxCondSteamValve[idx].getValveElement().connectBetween(
                    mainSteam[idx],
                    auxCondensers[idx].getPhasedNode(
                            PhasedCondenserNoMass.PRIMARY_IN));
            // Condeser out: Convert to heat fluid domain and then into reg valv
            auxCondOutConverter[idx].connectBetween(
                    auxCondensers[idx].getPhasedNode(
                            PhasedCondenserNoMass.PRIMARY_OUT),
                    auxCondCondenserOutNode[idx]);
            auxCondCondensateValve[idx].getValveElement().connectBetween(
                    auxCondCondenserOutNode[idx], auxCondCondInNode);
            // Also connect one of 2 pumps here, no separate loop for this.
            auxCondPumps[idx].getPumpEffortSource().connectTo(
                    auxCondCondInNode);
            // Connect to collector node:
            auxCondPumps[idx].getDischargeValve().connectTo(
                    auxCondCollectorNode);
        }
        // Bypass parallel to those 2 pumps
        auxCondBypass.getValveElement().connectTo(auxCondCondInNode);
        auxCondBypass.getValveElement().connectTo(auxCondCollectorNode);
        // height difference as pressure diff source
        auxCondHeightDifference.connectBetween(auxCondCollectorNode,
                auxCondDistributorNode);
        // To hotwell: Connect to a converter for this purpose, this allows
        // better network simplification and performance.
        auxCondValveToHotwell.getValveElement().connectBetween(
                auxCondDistributorNode, auxCondValveToHotwellHeatNode);
        auxCondValveToHotwellConverter.connectBetween(
                auxCondValveToHotwellHeatNode, condenserCoolerIn[0]);
        // Drain to cold condensate storage
        auxCondValveToDrain.getValveElement().connectBetween(
                auxCondDistributorNode, makeupStorageDrainCollector);

        // Steam Dump
        for (int idx = 0; idx < 2; idx++) {
            mainSteamDump[idx].getValveElement().connectBetween(mainSteam[idx],
                    hotwell.getPhasedNode(PhasedCondenserNoMass.PRIMARY_IN));
        }

        // Condensation path: Hotwell to Deaerators
        hotwellOutConverter.connectBetween(
                hotwell.getPhasedNode(PhasedCondenserNoMass.PRIMARY_OUT),
                hotwellOutNode);

        // 3x condensate pump from hotwell to condensationPumpOut node
        for (int idx = 0; idx < condensationHotwellPump.length; idx++) {
            condensationHotwellPump[idx].getSuctionValve().connectTo(
                    hotwellOutNode);
            condensationHotwellPump[idx].getDischargeValve().connectTo(
                    condensationPumpOut);
        }

        // Condensate flows through 3 parallel main ejectors.
        for (int idx = 0; idx < 3; idx++) {
            ejectorMainFlowIn[idx].getValveElement().connectBetween(
                    condensationPumpOut,
                    ejectorMain[idx].getHeatNode(PhasedCondenserNoMass.SECONDARY_IN));
            // Some flow resistance with additional mass for better delay behavior.
            ejectorMainFlowReistance[idx].connectBetween(
                    ejectorMain[idx].getHeatNode(PhasedCondenserNoMass.SECONDARY_OUT),
                    ejectorMainFlowReistanceNode[idx]);
            ejectorMainFlowOut[idx].getValveElement().connectBetween(
                    ejectorMainFlowReistanceNode[idx],
                    ejectorMainFlowOutNode);
        }
        ejectorMainBypass.getValveElement().connectBetween(
                condensationPumpOut, ejectorMainFlowOutNode);

        // The condensate polishing lies between the main ejectors and the
        // booster pumps.
        polishingIntakeValve.getValveElement().connectBetween(
                ejectorMainFlowOutNode, polishingIntakeNode);
        for (CondensatePolisher polisher : condensatePolisher) {
            polisher.connectIntakeToNode(polishingIntakeNode);
            polisher.connectOutletToNode(polishingOutletNode);
        }
        polishingOutletValve.getValveElement().connectBetween(
                polishingOutletNode, condensationBoosterPumpIn);
        polishingBypass.getValveElement().connectBetween(
                ejectorMainFlowOutNode, condensationBoosterPumpIn);
        polishingToStorageValve.getValveElement().connectBetween(
                polishingOutletNode, makeupStorageDrainCollector);

        // Minimum flow return of the hotwell pumps into the hotwell. It enters
        // through condenser cooler 6, so that the main coolant flow removes
        // the heat that the pumps put into the condensate.
        condensationMinFlowValve.getValveElement().connectBetween(
                condensationPumpOut, condensationMinFlowNode);
        condensationMinFlowConverter.connectBetween(
                condensationMinFlowNode, condenserCoolerIn[5]);

        // After the polishing, another set of condensate booster pumps will
        // force the water through the preheaters.
        for (int idx = 0; idx < condensationCondensatePump.length; idx++) {
            condensationCondensatePump[idx].getSuctionValve().connectTo(
                    condensationBoosterPumpIn);
            // Those Booster Pumps pump the condensate to preheaters
            condensationCondensatePump[idx].getDischargeValve().connectTo(
                    preheaterCondensateIn);
        }
        // The booster bypass lies in parallel to the booster pumps behind the
        // polishing, so that the condensate is also cleaned when the hotwell
        // pumps alone feed the deaerators through it.
        condensationBoosterBypass.getValveElement().connectBetween(
                condensationBoosterPumpIn, preheaterCondensateIn);

        // Condensate gets pumped through secondary side of low pressure 
        // preheaters. The elements are in following order, as seen for 
        // condensate flow direction:
        // - Condensate Cooler [0] (has its dedicated in node)
        // - Preheater [0]
        // - Pipe Resistance [0] with Mass
        // - Condensate Cooler [1]
        // - Preheater [1]
        // - Pipe Resistance [1] with Mass
        // - Preheater [2]
        // - Pipe Resistance [2] with Mass
        // Preheater 2 drains its condensate into preheater 1 and preheater 1 
        // drains its condensate into preheater 0. The condensate cooler 
        // elements are put in place to model the thermal energy transfer from 
        // preheater condensate to the main condensate flow first before it is
        // then mixed into the reservoir of the preheater where it gets mixed 
        // into the outlet. This models that thermal energy transfer separately.
        preheaterCondensateCooler[0].getSecondarySide().connectBetween(
                preheaterCondensateIn,
                preheater[0].getHeatNode(PhasedCondenserNoMass.SECONDARY_IN));
        preheaterPiping[0].connectBetween(
                preheater[0].getHeatNode(PhasedCondenserNoMass.SECONDARY_OUT),
                preheaterPipingOut[0]);
        preheaterCondensateCooler[1].getSecondarySide().connectBetween(
                preheaterPipingOut[0],
                preheater[1].getHeatNode(PhasedCondenserNoMass.SECONDARY_IN));
        preheaterPiping[1].connectBetween(
                preheater[1].getHeatNode(PhasedCondenserNoMass.SECONDARY_OUT),
                preheater[2].getHeatNode(PhasedCondenserNoMass.SECONDARY_IN));
        preheaterPiping[2].connectBetween(
                preheater[2].getHeatNode(PhasedCondenserNoMass.SECONDARY_OUT),
                preheaterPipingOut[1]);
        // Note that we do not need a pipingoutnode between preheater [1] and
        // [2] as we dont have a cooler placed here, we can use the existing
        // node from the condenser assembly.

        // Valve from End of Preheasters to DA
        for (int idx = 0; idx < 2; idx++) {
            condensationValveToDA[idx].getValveElement().connectBetween(
                    preheaterPipingOut[1],
                    condensationValveOut[idx]);
            condensationToDeaeratorConverter[idx].connectBetween(
                    condensationValveOut[idx], deaeratorInNode[idx]);
        }

        // Hotwell fill and drain valves: Those get connected via their own
        // converter elements so the transfer subnets can be set up as separate
        // networks by the solver.
        hotwellFillValveConverter.connectBetween(
                hotwell.getPhasedNode(PhasedCondenserNoMass.PRIMARY_OUT),
                hotwellFillNode);

        // Fill valve is connected to makup pumps out
        hotwellFillValve.getValveElement().connectBetween(
                makeupPumpsOut, hotwellFillNode);

        // Drain valve is placed after the first condensate pumps and the 
        // condensate is pumped back into the makeup storage tank.
        hotwellDrainValve.getValveElement().connectBetween(
                condensationPumpOut, makeupStorageDrainCollector);

        // Coolant loop: From main coolant pump collector node
        // Through all separate modeled cooling elements first.
        condenserCooler[0].getSecondarySide().connectTo(coolantMainNode);
        condenserCooler[0].getSecondarySide().connectTo(condenserCoolerSecondaryNode[0]);
        for (int idx = 1; idx < condenserCooler.length - 1; idx++) {
            // No nodes were generated, instead, acces the elements from asm:
            condenserCooler[idx].getSecondarySide().connectBetween(
                    condenserCoolerSecondaryNode[idx - 1],
                    condenserCoolerSecondaryNode[idx]);
        }
        // last one
        condenserCooler[condenserCooler.length - 1].getSecondarySide().connectBetween( // last one
                condenserCoolerSecondaryNode[condenserCooler.length - 2],
                hotwell.getHeatNode(PhasedCondenserNoMass.SECONDARY_IN));
        condenserCoolantCollector.connectBetween(
                hotwell.getHeatNode(PhasedCondenserNoMass.SECONDARY_OUT),
                coolantSinkNode);
        // Steam/Phased side: connect phased nodes and direct the flow into
        // hotwell reservoir.
        for (int idx = 0; idx < condenserCooler.length; idx++) {
            // No nodes were generated, instead, access the elements from asm:
            condenserCooler[idx].getPrimarySide().connectBetween(
                    condenserCoolerIn[idx],
                    hotwell.getPhasedNode(PhasedCondenserNoMass.PRIMARY_INNER));
        }

        // Startup ejector is modeled as a simple valve to hotwell, exactly 
        // like the main steam bypass.
        for (int idx = 0; idx < 2; idx++) {
            ejectorStartup[idx].getValveElement().connectBetween(mainSteam[idx],
                    condenserCoolerIn[1]);
        }

        // Main ejectors: The condensate will be pumped through the secondary 
        // side, this will warm it up a bit. It is already converted to heat
        // fluid domain. The primary sides are connected to a turbine tap.
        for (int idx = 0; idx < 3; idx++) {
            ejectorMainSteamValve[idx].getValveElement().connectBetween(
                    ejectorTurbineTapNode,
                    ejectorMain[idx].getPhasedNode(PhasedCondenserNoMass.PRIMARY_IN));
            ejectorMainCondensate[idx].connectBetween(
                    ejectorMain[idx].getPhasedNode(PhasedCondenserNoMass.PRIMARY_OUT),
                    ejectorMainCondensateOut[idx]);
            // add an effort source after condensate out to increase pressure
            // towards hotwell. Lets just assume its on a higher position
            // in the building so the flow works even if everything is cooled 
            // down.
            ejectorLevel[idx].connectBetween(
                    ejectorMainCondensateOut[idx],
                    ejectorMainCondensateUp[idx]);
            ejectorMainCondensateValve[idx].getValveElement().connectBetween(
                    ejectorMainCondensateUp[idx], ejectorToHotwellHeatNode);
            // Coolant (secondary) is already handled in ondensate path above.
        }
        // use a separate converter back to hotwell for a separate flow path.
        ejectorToHotwellConverter.connectBetween(
                ejectorToHotwellHeatNode, condenserCoolerIn[2]);

        // Low pressure preheaters condensate flow: This is pressure based and
        // the preheater will just push the condensate to the previous one,
        // it will however first push it through the condensate cooler elements.
        // To have a more stable model, an effort source is added to enforce
        // at least some flow. Its value is selected in a way that it is still
        // possible to have some backflow, it is just to support the startup.
        preheaterCondensateCooler[1].getPrimarySide().connectBetween(
                preheater[2].getPhasedNode(PhasedCondenserNoMass.PRIMARY_OUT),
                preheaterCondensateHeightNode[2]);
        // Add a height simulating effort source
        preheaterCondensateHeight[2].connectBetween(
                preheaterCondensateHeightNode[2],
                preheaterCondensateCoolerIn[1]);
        preheaterCondensateValve[2].getValveElement().connectBetween(
                preheaterCondensateCoolerIn[1],
                // connect to out-port! This allows either mixing or also 
                // filling the reservoir of [2] with [1].
                preheater[1].getPhasedNode(PhasedCondenserNoMass.PRIMARY_OUT));
        preheaterCondensateCooler[0].getPrimarySide().connectBetween(
                preheater[1].getPhasedNode(PhasedCondenserNoMass.PRIMARY_OUT),
                preheaterCondensateHeightNode[1]);
        preheaterCondensateHeight[1].connectBetween(
                preheaterCondensateHeightNode[1],
                preheaterCondensateCoolerIn[0]);
        preheaterCondensateValve[1].getValveElement().connectBetween(
                preheaterCondensateCoolerIn[0],
                preheater[0].getPhasedNode(PhasedCondenserNoMass.PRIMARY_OUT));
        preheaterCondensateValve[0].getValveElement().connectBetween(
                preheater[0].getPhasedNode(PhasedCondenserNoMass.PRIMARY_OUT),
                preheaterCondensateHeightNode[0]);
        preheaterCondensateHeight[0].connectBetween(
                preheaterCondensateHeightNode[0],
                condenserCoolerIn[3]);

        // Turbine
        // Turbine valves from steam drums to common collector node
        // NOTE: The turbine is NOT connected to the steam out valve from the 
        // drum. This would be more correct but crashes the solver so far, so 
        // it is connected directly to the durm, allowing more simple networks
        // to be compiled. It is not noticeable to the end user as the trip 
        // valves can't be opened when the main steam drum shutoff is closed.
        for (int idx = 0; idx < 2; idx++) {
            // Main steam valve:
            turbineTripValve[idx].getValveElement().connectBetween(
                    mainSteamDrumNode[idx], turbineSteamIn[idx]);
            // Startup path:
            turbineStartupSteamValve[idx].getValveElement().connectBetween(
                    turbineSteamIn[idx], turbineHighPressureIn);
            // Main steam valves parallel to startup valve
            turbineMainSteamValve[idx].getValveElement().connectBetween(
                    turbineSteamIn[idx], turbineHighPressureIn);
            // Reheater Steam Valve
            turbineReheaterSteamValve[idx].getValveElement().connectBetween(
                    mainSteamDrumNode[idx], turbineReheaterSteam);
        }
        // There is a thermal volume at the beginning and at the end of the
        // turbine which exchanges heat with the rotor and the stator.
        // Between these volumes is the limiting element that represents the
        // enthaly loss and transfer to the turbine blades.
        turbineHighPressureInMass.connectBetween(turbineHighPressureIn,
                turbineHighPressureMidIn);
        turbineHighPressureFirst.connectBetween(turbineHighPressureMidIn,
                turbineHighPressureInside);
        turbineHighPressureSecond.connectBetween(turbineHighPressureInside,
                turbineHighPressureMidOut);

        // Turbine Tap valve from HP part to deaerator
        turbineHighPressureTapValve.getValveElement().connectBetween(
                turbineHighPressureInside, deaeratorSteamMiddle);

        // High pressure ends in the secondary loop of the superheater
        turbineHighPressureOutMass.connectBetween(turbineHighPressureMidOut,
                turbineReheater.getPhasedNode(PhasedSuperheater.SECONDARY_IN));
        // Connect both thermal exchangers to the turbine thermal model which
        // is managed in a different object.
        turbineHighPressureInMass.setInnerThermalEffortSource(
                turbine.getThermalEffortSource(0));
        turbineHighPressureOutMass.setInnerThermalEffortSource(
                turbine.getThermalEffortSource(1));

        // Superheater goes to a mass that adds some dynamics to it and after 
        // that, a shutoff valve is placed (why not?)
        turbineRehasterMass.connectBetween(
                turbineReheater.getPhasedNode(PhasedSuperheater.SECONDARY_OUT),
                turbineRehasterMassOut);
        turbineLowPressureTripValve.getValveElement().connectBetween(
                turbineRehasterMassOut,
                turbineLowPressureIn);
        // Superheater primary side
        turbineReheaterTripValve.getValveElement()
                .connectBetween(turbineReheaterSteam,
                        turbineReheaterPriValvesMidNode);
        turbineReheaterTrimValve.getValveElement()
                .connectBetween(turbineReheaterPriValvesMidNode,
                        turbineReheater.getPhasedNode(
                                PhasedSuperheater.PRIMARY_IN));
        // condensate to deaerators. This implies that the condensate has a 
        // higher temperature and steam pressure than the deaerators.
        for (int idx = 0; idx < 2; idx++) {
            turbineReheaterCondensateValve[idx].getValveElement()
                    .connectBetween( // Condensate to hotwell / condenser:
                            turbineReheater.getPhasedNode(
                                    PhasedSuperheater.PRIMARY_OUT),
                            turbineReheaterCondensateToHeight[idx]);
            // cheat some effort as height
            turbineReheaterToDaCondensateHeight[idx].connectBetween(
                    turbineReheaterCondensateToHeight[idx],
                    turbineReheaterCondensateNode[idx]);
            deaerator[idx].connectTo(turbineReheaterCondensateNode[idx]);
        }
        // Drain path from reheater to hotwell, this goes via some effort source
        // to ensure proper flow anr represents the height difference.
        turbineReheaterCondensateDrain.getValveElement()
                .connectBetween(turbineReheater.getPhasedNode(
                        PhasedSuperheater.PRIMARY_OUT),
                        turbineReheaterCondensateDrainOut);
        // Connect the drain to the hotwell reservoir directly. This will make
        // the model way easier as this is a direct connection between two
        // self capacitances then. Otherwise the solver will crash unfortunately
        turbineReheaterCondensateHeight.connectBetween(
                turbineReheaterCondensateDrainOut,
                condenserCoolerIn[4]);

        // Turbine Low pressure path. First, a mass element that is also used
        // for thermal exchange like in the high pressure part
        turbineLowPressureInMass.connectBetween(turbineLowPressureIn,
                turbineLowPressureMidIn);
        turbineLowPressureStage[0].connectTo(turbineLowPressureMidIn); // 1st stage
        for (int idx = 0; idx < 5; idx++) {
            if (idx >= 1) {
                turbineLowPressureStage[idx].connectTo(
                        turbineLowPressureStageOut[idx - 1]);
            }
            if (idx <= 3) {
                turbineLowPressureStage[idx].connectTo(
                        turbineLowPressureStageOut[idx]);
            }
        }
        // Last stage again into a thermal mass, but that will not do much 
        // of dynamics as it will likely say cold there. just to get the value.
        turbineLowPressureStage[4].connectTo(turbineLowPressureMidOut);
        // last mass goes straight into hotwell - set to PRIMARY_INNER
        // to mix it into hotwell reservor, this generates a better model.
        // for tests, the condensate will be redirected through the heat exch.
        // also to not heat up the condensate in the initial development 
        // process - TODO change back to PRIMARY_INNER as soon as condensate 
        // management works. 
        turbineLowPressureOutMass.connectBetween(turbineLowPressureMidOut,
                hotwell.getPhasedNode(PhasedCondenserNoMass.PRIMARY_IN));

        // make connections to the thermal model
        turbineLowPressureInMass.setInnerThermalEffortSource(
                turbine.getThermalEffortSource(2));
        turbineLowPressureOutMass.setInnerThermalEffortSource(
                turbine.getThermalEffortSource(3));

        // connect turbine taps, also represented as resistors. Each ends on a
        // node that will be connected to other components later.
        for (int idx = 0; idx < 4; idx++) {
            turbineLowPressureTapValve[idx].getValveElement().connectTo(
                    turbineLowPressureStageOut[idx]);
        }
        // Connect the out sides of the turbine tap valves:
        turbineLowPressureTapValve[0].getValveElement().connectTo(
                preheater[2].getPhasedNode(PhasedCondenserNoMass.PRIMARY_IN));
        turbineLowPressureTapValve[1].getValveElement().connectTo(
                preheater[1].getPhasedNode(PhasedCondenserNoMass.PRIMARY_IN));
        turbineLowPressureTapValve[2].getValveElement().connectTo(
                preheater[0].getPhasedNode(PhasedCondenserNoMass.PRIMARY_IN));
        turbineLowPressureTapValve[3].getValveElement().connectTo(
                ejectorTurbineTapNode);

        environmentOrigin.connectTo(environment);

        // Bubbler Pool
        for (int idx = 0; idx < bubblerPoolIn.length; idx++) {
            bubblerPool.connectTo(bubblerPoolIn[idx]);
        }
        //prepare separate converters for heat in-connection...
        for (int idx = 0; idx < bubblerPoolInConverter.length; idx++) {
            bubblerPoolInConverter[idx].connectBetween(
                    bubblerPoolIn[idx], bubblerPoolHeatIn[idx]);
        }
        // ...and same for heat out-connections.
        for (int idx = 0; idx < bubblerPoolOutConverter.length; idx++) {
            bubblerPool.connectTo(bubblerPoolOut[idx]);
            bubblerPoolOutConverter[idx].connectBetween(
                    bubblerPoolOut[idx], bubblerPoolHeatOut[idx]);
        }
        // Out-Connections:
        // 2x Sprinkler Pumps (heat domain)
        // 3x PSP Pumps with coolers (heat domain, for damaged half of Reactor)
        // In-Connections:
        // 2x Sprinkler pumps return (heat domain)
        // 2x Safety pressure relieve valve (non-controllable)
        // 2x ECCS pressure relieve valves (controllable)
        // 2x channel leakage (will be replaced with a better model some time)

        // Bubbler Pool Sprinkler: This is basically just circulating the 
        // water through some heat exchangers. Those use heat in and out index 0
        // and 1 so its same as idx.
        for (int idx = 0; idx < 2; idx++) {
            bubblerSprinklerPump[idx].getPumpEffortSource().connectTo(
                    bubblerPoolHeatOut[idx]);
            bubblerSprinklerPump[idx].getDischargeValve().connectTo(
                    bubblerSprinklerPumpOut[idx]);
            bubblerSprinklerCooler[idx].getPrimarySide().connectBetween(
                    bubblerSprinklerPumpOut[idx], bubblerPoolHeatIn[idx]);
            bubblerSprinklerCoolerValve[idx].getValveElement().connectBetween(
                    coolantMainNode, bubblerSprinklerCoolerIn[idx]);
            bubblerSprinklerCooler[idx].getSecondarySide().connectBetween(
                    bubblerSprinklerCoolerIn[idx], coolantSinkNode);
        }

        // All ECCS components will push fluid through individual feed lines
        // which are represented by a volumized flow here.
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 3; jdx++) {
                eccsFeedLine[idx][jdx].connectBetween(
                        eccsFeedLineIn[idx][jdx], eccsFeedIn[idx][jdx]);
                eccsFeedValve[idx][jdx].getValveElement().connectBetween(
                        eccsFeedIn[idx][jdx], loopDistributor[idx]);
            }

        }

        // Pumps from Pressure Suppression Pool to ECCS distributor: Used to 
        // cool the damaged half of the reactor. Those use the out-connections
        // index 2, 3 and 4.
        for (int idx = 0; idx < 3; idx++) {
            // From PSP - Cooler - Node - Pump Assembly - Node
            eccsPspCooler[idx].getPrimarySide().connectBetween(
                    bubblerPoolHeatOut[idx + 2], eccsPspPumpCoolerOut[idx]);
            eccsPspPump[idx].getSuctionValve().connectTo(
                    eccsPspPumpCoolerOut[idx]);
            eccsPspPump[idx].getDischargeValve().connectTo(
                    eccsPspPumpOut[idx]);
            // From pump out to both valves that go to the feed line in.
            eccsPspPumpValve[0][idx].getValveElement().connectBetween(
                    eccsPspPumpOut[idx], eccsFeedLineIn[0][idx]);
            eccsPspPumpValve[1][idx].getValveElement().connectBetween(
                    eccsPspPumpOut[idx], eccsFeedLineIn[1][idx]);
            // Coolant loop:
            eccsPspCoolantValve[idx].getValveElement().connectBetween(
                    coolantMainNode, eccsPspPumpCoolerIn[idx]);
            eccsPspCooler[idx].getSecondarySide().connectBetween(
                    eccsPspPumpCoolerIn[idx], coolantSinkNode);
        }

        // Non-controllable safety relief valves from steam drums to
        // pressure suppression pool. Uses the in-nodes 2 and 3
        for (int idx = 0; idx < 2; idx++) {
            pressureReliefValveToPool[idx].getValveElement().connectBetween(
                    mainSteamDrumNode[idx],
                    bubblerPoolIn[idx + 2]);
            pressureReliefValveToEnvironment[idx].getValveElement()
                    .connectBetween(mainSteamDrumNode[idx], environment);
        }

        // Manually controllable relief valves, uses in nodes 4 and 5
        for (int idx = 0; idx < 2; idx++) {
            eccsPRValve[idx].getValveElement().connectBetween(
                    mainSteamDrumNode[idx], bubblerPoolIn[idx + 4]);
        }

        // Drum drain valves with cooler attached, those are attached to the
        // lower part for draining feedwater. Uses in nodes 6 and 7
        for (int idx = 0; idx < 2; idx++) {
            eccsDrainValve[idx].getValveElement().connectBetween(
                    loopNodeDrumWaterOut[idx], eccsDrainValveOutNode[idx]);
            eccsDrainCooler[idx].getPrimarySide().connectBetween(
                    eccsDrainValveOutNode[idx], makeupInFromEccs[idx]);
            // Secondary side
            eccsDrainCoolerValve[idx].getValveElement().connectBetween(
                    coolantMainNode,
                    eccsDrainCoolerCoolantInNode[idx]);
            eccsDrainCooler[idx].getSecondarySide().connectBetween(
                    eccsDrainCoolerCoolantInNode[idx],
                    coolantSinkNode);
            // To CCS (still called makeup here);
            makeupInConverter[idx].connectBetween(
                    makeupInFromEccs[idx], makeupHeatInFromEccs[idx]);
            makeupStorage.connectTo(makeupHeatInFromEccs[idx]);
        }

        // Pumps from cold condensate storage (makeup) to cool the undamaged 
        // half of the reactor core
        for (int idx = 0; idx < 3; idx++) {
            eccsCcsPump[idx].getSuctionValve().connectTo(
                    makeupStorageOut);
            eccsCcsPump[idx].getDischargeValve().connectTo(
                    eccsCcsPumpOut[idx]);
            // From pump out to both valves that go to the feed line in.
            eccsCcsPumpValve[0][idx].getValveElement().connectBetween(
                    eccsCcsPumpOut[idx], eccsFeedLineIn[0][idx]);
            eccsCcsPumpValve[1][idx].getValveElement().connectBetween(
                    eccsCcsPumpOut[idx], eccsFeedLineIn[1][idx]);
        }

        // Pressure Vessels: Those have a pump that can be used to fill them
        // from makeup water 
        eccsPvFillPump.getPumpEffortSource().connectTo(makeupStorageOut);
        eccsPvFillPump.getDischargeValve().connectTo(eccsPvFillPumpOut);
        for (int idx = 0; idx < 2; idx++) {
            eccsPressureVessel[idx].connectTo(eccsPvNode[idx]);
            eccsPvFillValve[idx].getValveElement().connectBetween(
                    eccsPvFillPumpOut, eccsPvNode[idx]);
            eccsPvValve[0][idx].getValveElement().connectBetween(
                    eccsPvNode[idx], eccsFeedLineIn[0][idx]);
            eccsPvValve[1][idx].getValveElement().connectBetween(
                    eccsPvNode[idx], eccsFeedLineIn[1][idx]);
        }

        // There's a simple connection between the spare feedwater pump and 
        // the ECCS line 3
        for (int idx = 0; idx < 2; idx++) {
            eccsFPFillValve[idx].getValveElement().connectBetween(
                    feedwaterSparePumpOut, eccsFeedLineIn[idx][2]);
        }

        // </editor-fold>
        // <editor-fold defaultstate="collapsed" desc="Element properties">
        makeupStorage.setTimeConstant(100 / 9.81);

        // Makup storage pumps are actually not much calculated yet
        for (int idx = 0; idx < 2; idx++) {
            makeupPumps[idx].initCharacteristic(7e5, 4e5, 800);
        }

        // Condenser gets 1154.36 kg/s from turbine and has to "remove" 
        // 1,541,604 J/kg (see trubine calculation sheet).
        // with 22.0 °C in and a target temperature of 28 °C, this means 
        // 25200 J/kg and that requires 70,617.7 kg/s flow
        coolantOrigin.setOriginTemperature(273.15 + 22.0);

        // See separate sheet for estimation calculation
        coolantAuxPump.initCharacteristic(12.0e5, 5.0e5, 500);
        for (int idx = 0; idx < 4; idx++) {
            coolantMainPumps[idx].initCharacteristic(12.0e5, 5.0e5, 25000);
        }
        coolantMainToAux.initCharacteristicSimple(400);

        // The main steam shutoff valve can be seen more as a cheat to keep the
        // model stable, it will be operated automatically. Randomly setting it 
        // to 200 for a little pressure loss.
        for (int idx = 0; idx < 2; idx++) {
            mainSteamShutoffValve[idx].initCharacteristicSimple(20);
            mainSteamShutoffValve[idx].getIntegrator().setMaxRate(50);
        }

        // Main circulation pumps: 8000 m^3/h per pump nominal, is reduced down
        // to 6000 m^3 by trim valves on low power. Max head: 1.56 - 2.0 MPa 
        // Assuming a density of 870 kg/m³, we will use 0.24167 kg/s per m^3/h.
        // Full load will be 6 active pumps with total of 48000 m^3/h = 
        // 11600.16 kg/s circulation, making a total of 5800 kg/s per side.
        // I will assume 1.7e6 Pa (17 bar) pressure drop through the channels
        // and 7e4 Pa through the down pipes to the MCPs, being a total of 2e6
        // Pa pressure drop. We will ignore the thermic and use trim valves
        // to trim this down to the 5800. Per pump: 5800/3 = 1933.3 kg/s
        // Resistance is always linear here so we use ohms law R = p/q
        // R downflow = 7e4 Pa / 5800 kg/s = 51.72 Pa/kg*s
        // R fuelchannels = 1.7e6 / 5800 kg/s = 293.1 Pa/kg*s
        // Full open trim valve will have 3e4 Pa pressure loss, making it 
        // R trimvalve = 3e4 Pa& 5800 kg/s = 5.51724 Pa/kg*s
        // This will be a pressure of 2.03e6 Pa. Assume that the zero flow head
        // Assume a pressure of 2.5e6Pa if all valves are closed.
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 4; jdx++) {
                loopMcpAssembly[idx][jdx].initCharacteristic(
                        2.8e6, 2.2e6, 2933.3);
                // Todo: Advanced Characteristic here
                loopTrimValve[idx][jdx].initCharacteristicAdvanced(
                        3000, 2.6e6, 500);
                // Prevent full closing of trim valves.
                loopTrimValve[idx][jdx].getIntegrator().setLowerLimit(10);

            }
            loopMcpMass[idx].setBridgedConnection();
            loopMcpMass[idx].setMass(100);
            loopDownflow[idx].setResistanceParameter(12.6);
            loopDownflow[idx].setMass(150);
            // Manipulate the specific heat capacity here to make the heatup 
            // from the MCP circulation much more intense. Default is 4200, the
            // heat increase is delta_p / (density * specHeatCap)
            for (int jdx = 0; jdx < 4; jdx++) {
                // make this effect worse on trim valves, so a throttled loop
                // will not heat up slower than one that is not throttled (yes,
                // faking some effects here!)
                loopTrimValve[idx][jdx].getValveElement()
                        .setFrictionHeatupParameters(1000, 1000);
            }
        }

        // Steam Drum: to compare with RXmodel simulator: Experiments show
        // that there is approximately 1 ton or 1 m^3 water in ech drum per cm
        // level. -18 cm will trip the MCPs so we assume that -20 cm will be an 
        // empty drum. The RXModel uses 0 cm as nominal level, and we will just
        // do the same here.
        // Real world values, gathered from some sources: around 30 m length,
        // inner diameter 2.6 m, 2 such drums per side. A circle with 2.6 m 
        // diameter has same area than a square with 2.3 m sides. So with 2 
        // times 30 * 2.6 we'll have about 156 m² base area. We choose 40 for 
        // way lower time constants (this is not intended to be real time sim)
        // It will be definded here that 1.15 m fill height is normal and 2.3 m
        // is flooded. 0 will be empty, which will terminate the simulation.
        // So in cm, lower limit is -115 and upper is 230. but above 180 or so
        // There will be massive problems with steam separation so let#s define:
        // MAX2: 140
        // MAX1: 100 close all feedwater valves and blowdown return
        // HIGH2: 60
        // HIGH1: 30
        // LOW1: -20
        // LOW2: -40
        // MIN1: -60 shut off MPC
        // MIN2: -80 close all blowdown valves
        // Base area: A value of 40 is quite realistic but it does not make a 
        // Fast simulation, it takes long to heat up and build up pressure. so
        // the value is set to a different one.
        for (int idx = 0; idx < 2; idx++) {
            loopSteamDrum[idx].setBaseArea(20);
        }

        // Bypass valves: Not yet proper configured. Todo. Just randomly used
        // 10 Pa/kg/s with the default shut valve characteristic.
        for (int idx = 0; idx < 2; idx++) {
            loopBypass[idx].initCharacteristicSimple(10.0);
        }

        // Blowdown System
        for (int idx = 0; idx < 2; idx++) {
            // Two large pipes from and to reactor
            blowdownPipeFromMcp[idx].setResistanceParameter(2000);
            blowdownPipeFromMcp[idx].setMass(400);
            blowdownReturn[idx].setResistanceParameter(2400);
            blowdownReturn[idx].setMass(400);
            // Valves connected to those
            blowdownValveFromLoop[idx].initCharacteristicSimple(400);
            blowdownReturnValve[idx].initCharacteristicSimple(400);
            blowdownCooldownPumps[idx].initCharacteristic(16e5, 12e5, 900);
        }
        blowdownValvePassiveFlow.initCharacteristicSimple(100);
        blowdownValvePumpsToRegenerator.initCharacteristicSimple(200);
        blowdownValvePumpsToCooler.initCharacteristicSimple(100);
        blowdownValveRegeneratorToCooler.initCharacteristicSimple(800);
        blowdownCooldownResistance.setResistanceParameter(500); // war: 2000
        blowdownValveTreatmentBypass.initCharacteristicSimple(100);
        // The threatment is modeled as a volumized resistor here. Its flow 
        // resistance is significantly higher so we can use the blowdown system
        // for cooldown with bypass with a high flow rate or we need to push it
        // through here to treat it, having a low flow.        
        blowdownTreatment.setResistanceParameter(12000);
        blowdownTreatment.setMass(600);
        blowdownValveRegeneratedToDrums.initCharacteristicSimple(100);
        blowdownValveDrain.initCharacteristicSimple(400);
        blowdownRegenerator.initCharacteristic(0.8); // default: 0.9
        blowdownToRegeneratorFirstResistance.setResistanceParameter(500);
        blowdownToRegeneratorSecondResistance.setResistanceParameter(500);
        // make a super-efficient heat exchanger here
        blowdownCooldown.initCharacteristic(8.0);
        // Resistances as calculated in separate sheet
        blowdownValveCoolant.initCharacteristicSimple(300);
        blowdownCoolantCollector.setBridgedConnection();

        // Temperature in Deaerators is supposed to be 165 °C / 8 barabs
        for (int idx = 0; idx < 2; idx++) {
            // RXmodel has a base area of 40, use this value here
            deaerator[idx].setBaseArea(40);

            // Todo: Proper values for DA valves, just some rough estimates 
            deaeratorSteamInRegValve[idx].initCharacteristicSimple(900);

            // DA from main steam: Here are some thoughts on how to dimenstion 
            // the valves. We have no low pressure preheater on startup so we
            // could do a preheating with the DA somehow, but too much steam 
            // from main will result in dangerously imbalances between both
            // loops so those thigns have to be limited. 
            // Allow heating up feedwater flow of 50 kg/s per side maximum 
            // as this is only for startup, but assume that the feedwater is 
            // still at a low temperature of about 30 degrees celsius. This 
            // means heating up to 165 in DA is a delta of 135 Kelvin, which
            // is 4200 J/kg/K * 135 K = 5.67e5 J/kg, using 50 kg/s it will be
            // 5.67e5 J/kg * 50 kg/s = 2.84e7 J/s = 28.7 MW.
            // Main Steam has 284 °C and will be condensed to 30 °C in this 
            // situation so it will have 254 K * 4200 J/kg/K = 1.07e6 J/kg from
            // temperature and and additional 2.1e6 J/kg from vaporiztion so 
            // it is a total of 3.17e6 J/kg. To get those 2.84e7 J/s we need a 
            // flow 2.84e7 J/s / 3.17e6 J/kg = 8.96 kg/s, which is pretty low.
            // With a pressure of 65 bar = 6.5e6 Pa down to 1 bar ambient will
            // be 6.4e6 Pa with 8.96 kg/s. Lets go for 12 kg/s at 5e6Pa so
            // something is left for the regulator valves afterwards and the 
            // valves can be used earlier on startup. That will be R = 
            // 5e6 Pa / 12 kg/s = 4.2e5 Pa*s/kg
            // - well, reduced afterwards to allow more flow.
            // deaeratorSteamFromMain[idx].initCharacteristicSimple(3.5e5);
            // Only used on startup from main: reduce resistance significantly
            deaeratorSteamFromMain[idx].initCharacteristicSimple(5e4);
            deaeratorDrain[idx].initCharacteristicSimple(50);

            // The fully opened vent shall lead 15 kg/s of steam into the
            // condenser while the DA is at 6.4 bar (7.4 barabs) and the
            // condenser is nearly at 0 barabs. The simple characteristic
            // has its given resistance at full opening, which is therefore
            // R = 7.4e5 Pa / 15 kg/s = 4.93e4 Pa*s/kg.
            deaeratorVent[idx].initCharacteristicSimple(4.93e4);
        }

        // Some words on reheating: 
        // After low pressure reheaters, there are those temperatures:
        // 58,5, 81.3, 103.1 132.2, 155.3 - and after DA, maybe 165.
        // This is modified for the simulator to:
        // Main Ejecotrs: 40 °C
        // Preheater 1: 65 °C
        // Preheater 2: 110 °C
        // Preheater 3: 155 °C
        // Deaerator Inlet Steam Mixing: 165 °C
        // Feedwater
        // The real plant generates about 5600 t/h (1555.56 kg/s) of steam,
        // while the simulator generates 1242 kg/s at full load, of which
        // 964 kg/s flow through the turbine and 278 kg/s through the reheater.
        // At full load, the drums are at 65.0 barabs and 284 °C, because the
        // pressure setpoint of 64 bar refers to the ambient pressure, and the
        // deaerators are at 7.4 to 7.5 barabs.
        // The 4th square root formula will put out 65 bar abs for 284 °C.
        // All safety valves will open at 75.5 bar so there should be no need
        // to have a pump that can press huge amounts of water against closed
        // valves. Two pumps and two flow regulation valves per side are in
        // use at full power, so that each pump delivers about 310 kg/s while
        // its pressure rise drops from 95 bar at zero flow to 71 bar. The
        // real plant has more valves on the feed side but the simulation core
        // cannot calculate this. The pump characteristic below keeps its
        // design point of 65 bar at 388 kg/s, which defines the internal
        // resistance R_i = 7732 that all valve calculations here rely on.
        // For details on the feedwater valves and pump dimensions, take a look
        // at the spreadsheet in docs folder.
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 2; jdx++) {
                feedwaterPump[idx][jdx].initCharacteristic(95e5, 65e5, 388);
            }
        }
        // spare pump has the same characteristic as the main pumps.
        feedwaterPump3.initCharacteristic(95e5, 65e5, 388);
        // The minimum flow valve returns into the deaerator from which the
        // pumps take their suction, so that only the pump itself drives the
        // flow. With the internal resistance of the linear pump
        // characteristic R_i = (95e5 - 65e5) / 388 = 7732, a single running
        // pump circulates 20 % of its working flow (78 kg/s) through the
        // valve if R = 95e5 / 78 - 7732 = 1.14e5, while the pressure of the
        // pump drops from 95 to about 89 bar. Parallel pumps of a side share
        // this flow.
        for (int idx = 0; idx < 2; idx++) {
            feedwaterMinFlowValve[idx].initCharacteristicSimple(1.14e5);
        }
        // Shutoff valves do not add a considerable amount of resistance.
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 3; jdx++) {
                feedwaterShutoffValve[idx][jdx]
                        .initCharacteristicSimple(500);
            }
        }
        // Startup valves: The sheet "Feedwater Startup" in docs dimensions the
        // reduction valve and the startup regulation valve for one running
        // pump without the deaerator pressure, which gives about 320 kg/s at
        // a drum pressure of 55 bar with both valves fully open. While the
        // turbine spins up, the drums are at 13 barabs and the deaerators at
        // 1 barabs, and each side feeds 35 kg/s with the regulation valve at
        // only 4 % and the reduction valve at 32 to 43 %, because a reduction
        // valve in series can only lower the maximum flow but not the gain of
        // the regulation valve at small openings.
        for (int idx = 0; idx < 2; idx++) {
            feedwaterStartupReductionValve[idx]
                    .initCharacteristicSimple(4000);
            feedwaterFlowRegulationValve[idx][0].initCharacteristicAdvanced(
                    430, 35e5, 8000);
        }
        // Full power valves: Both pumps of a side share both valves, so that
        // the path of one valve consists of one pump with R_i = 7732 and one
        // shutoff valve with 500, which is R = 8232, driven by
        // U = 95 bar + 7.4 barabs (deaerator) - 65 barabs (drum) = 37.4 bar.
        // The advanced characteristic is set to exactly this path, so that
        // the valve is linear at full load and passes 393 kg/s when fully
        // open, which places the full load flow of 310 kg/s per valve at
        // about 79 % opening. The flow of 393 kg/s was chosen so that both
        // valves of a side still deliver 650 kg/s into the drum with both
        // pumps running if the deaerator falls to 1 barabs, because U then
        // drops to 31 bar and each valve passes 393 * 31 / 37.4 = 326 kg/s.
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 1; jdx < 3; jdx++) {
                feedwaterFlowRegulationValve[idx][jdx]
                        .initCharacteristicAdvanced(393, 37.4e5, 8232);
            }
        }

        // Those from middle pump do not have much resistance, just a shutoff.
        for (int idx = 0; idx < 2; idx++) {
            feedwaterSparePumpInValve[idx].initCharacteristicSimple(200);
            feedwaterSparePumpOutValve[idx].initCharacteristicSimple(200);
        }

        // Auxiliary condensers (БРУ–ТК) each can condense about 100 t/h 
        // steam which is 28 kg/s. It is designed to be used when there is no
        // vacuum so it will propably be operated in low pressure regions only.
        // Set the valves to have 30 kg/s with 5 bar of pressure (5e5 Pa)
        // so it will be R = 5e5 Pa / 30 kg/s = 1.2e4 Pa/kg*s for steam valve.
        // Besides that, for simulation behavior, the steam flow has to be 
        // allowed way higher as we do not want to wait 2 hours for some initial
        // warming up. The calculations seem to be ok but we'll use that thing
        // a bit different.
        // 30 bar is roughly saturation temperature of 500 Kelvin. Lets assume 
        // condensation tempearture of 310 Kelvin so this is 190 K temperature 
        // 190 K * 4200 J/kg/K + 2100000 J/kg = 2898000 J/kg = 2.9e6 J/kg
        // Assuming 30 kg/s per side that will be a total heat transfer of
        // 2.9e6 * 30 * J/kg*kg/s = 8.7e7 J/s (= 87 MW). Assuming the temp
        // diff between condensation and coolant will be 10 K or so we will
        // kA = 8.7e7 W / 10 K = 8.7e6 W/K (k times A is basically that).
        for (int idx = 0; idx < 2; idx++) {
            auxCondSteamValve[idx].initCharacteristicSimple(1.8e4);
            auxCondensers[idx].initCharacteristic(4.0, 500, 5e5, 1e5);
            // No ambient pressure for condensation, always steam pressure.
            auxCondensers[idx].getPrimarySideReservoir()
                    .setAmbientPressure(0.0);
            auxCondCoolantValve[idx].initCharacteristicSimple(200);
            auxCondCoolantCollector[idx].setBridgedConnection();
        }
        // Assume there would be about 15 meters height difference and apply
        // this to the pressure source to allow passive flow. 
        auxCondHeightDifference.setEffort(1.5e5);
        // to need at least one pump for those total 56 kg/s, lets make the 
        // valves in a way they only have about 20 kg/s only without a pump. So 
        // that will be a total reistance of R = 1.5e5 Pa / 20 kg/s = 7500.
        // we use 3000 on the auxCondSteamValve and 2500 on the valves to
        // the hotwell or makeup storage, 2000 on the aux bypass valve.
        for (int idx = 0; idx < 2; idx++) {
            auxCondCondensateValve[idx].initCharacteristicSimple(3e3);
            auxCondPumps[idx].initCharacteristic(5e5, 4e5, 60.0);
        }
        auxCondBypass.initCharacteristicSimple(2000);
        auxCondValveToDrain.initCharacteristicSimple(2500);
        auxCondValveToHotwell.initCharacteristicSimple(2500);

        // The steam dump or turbine bypass will not be able to handle the full
        // reactor load, only a bit more than 50 % of it roughly, but it needs
        // to operate on lower pressures also. Lets just assume on a pressure of
        // 50 bar we'll get those 400 kg/s of steam throuh the valve if it is 
        // opened to 100 %: 5e6 Pa / 400 kg/s = 12500 Pa/kg*s
        for (int idx = 0; idx < 2; idx++) {
            mainSteamDump[idx].initCharacteristicSimple(12500);
            // faster: default is 25 %/s (takes 4 s to close/open fully), this 
            // valve must be able to act a bit faster as the drum is modeled
            // way smaller than the real one 
            mainSteamDump[idx].getIntegrator().setMaxRate(70);
        }

        // Todo: Get proper values, those are completely made up here
        // There are 4 condensers with a total of 40480 m² surface, 10 Kelvin
        // coolant temperature rise and about 224500 kg/s coolant water flow. 
        hotwell.initCharacteristic(60, 5000, 1e5, 0.0);

        // Condensate pumps have 2 stages, and 2 of 3 pumps per stage are
        // needed at full load, so that one pump of each stage is in reserve.
        // At full load, the condensate flow is 914 kg/s, so that each of the
        // two running pumps of a stage delivers 457 kg/s.
        // Todo: Proper values, those are just made up to have something.
        for (int idx = 0; idx < condensationHotwellPump.length; idx++) {
            condensationHotwellPump[idx].initCharacteristic(16e5, 8e5, 600);
        }
        // this one has slightly higher pressure
        for (int idx = 0; idx < condensationHotwellPump.length; idx++) {
            condensationCondensatePump[idx].initCharacteristic(22e5, 9e5, 600);
        }
        // The minimum flow valve returns into the hotwell from which the
        // hotwell pumps take their suction. With the internal resistance of
        // R_i = (16e5 - 8e5) / 600 = 1333, a single running pump circulates
        // 16e5 / (1333 + 10700) = 133 kg/s through the valve, which is 22 %
        // of its working flow, while the pressure of the pump drops from 16
        // to about 14.2 bar.
        condensationMinFlowValve.initCharacteristicSimple(10700);
        // The booster bypass gets the low resistance of the ejector bypass.
        condensationBoosterBypass.initCharacteristicSimple(200);
        // The valves to the deaerators are dimensioned with the sheet
        // "Condensation" in docs, in which both pump stages, two of the three
        // main ejectors and the preheaters form the path. One polishing line
        // has the part of the resistance that the valves of the ejectors had
        // in the sheet. At full load, both valves stand at about 88 % and pass
        // 457 kg/s each.
        for (int idx = 0; idx < 2; idx++) {
            condensationValveToDA[idx].initCharacteristicAdvanced(
                    620, 2e6, 2500); // see ods sheet in docs
        }

        // Condenser startup ejectors do actually not use much steam, they will
        // have an operating flow of 1 kg/s.
        for (int idx = 0; idx < 2; idx++) {
            ejectorStartup[idx].initCharacteristicSimple(2e6);
        }

        // Todo: make some proper resistance values on the preheaters
        preheaterPiping[0].setResistanceParameter(133);
        preheaterPiping[1].setResistanceParameter(133);
        preheaterPiping[2].setResistanceParameter(133);

        // Mass modeled after heat exchanger for delay
        preheaterPiping[0].setMass(600);
        preheaterPiping[1].setMass(600);
        preheaterPiping[2].setMass(600);

        // The makup storage pump makes 200 kg/s at 4.0 bars
        // Todo: This was advanced characteristics here
        hotwellFillValve.initCharacteristicSimple(500);
        hotwellDrainValve.initCharacteristicSimple(2000);

        // Condenser: Has to have a very high flow, resistance is only set to
        // one of the elements.
        for (int idx = 0; idx < condenserCooler.length; idx++) {
            condenserCooler[idx].getSecondarySide().setBridgedConnection();
        }
        hotwell.getSecondarysideCondenser().setBridgedConnection();
        condenserCoolantCollector.setResistanceParameter(7.6);

        // Main Ejectors
        for (int idx = 0; idx < 3; idx++) {
            // At full load, the condensate passes two ejectors in parallel with
            // (150 + 95 + 150) / 2 = 197.5 and one polishing line with 350,
            // which is 547.5 Pa s/kg in total or 5 bar at 914 kg/s.
            ejectorMainFlowIn[idx].initCharacteristicSimple(150);
            ejectorMainFlowReistance[idx].setResistanceParameter(95);
            ejectorMainFlowOut[idx].initCharacteristicSimple(150);
            // The main ejectors are actually just condensers that condense some
            // steam, the amount of steam is used to determine how much the 
            // vacuum itself is affected by incoming flows from turbine.

            // Add some mass to delay the temperature.
            ejectorMainFlowReistance[idx].setMass(300);

            // See turbine tap calculation on why this value is 1000.
            ejectorMainSteamValve[idx].initCharacteristicSimple(1000);
        }
        ejectorMainBypass.initCharacteristicSimple(200);

        // Condensate polishing, the lines define their own properties.
        polishingIntakeValve.initCharacteristicSimple(25);
        polishingOutletValve.initCharacteristicSimple(25);
        // The bypass has the resistance of one line with the common valves, so
        // that the condensate flow does not change when it replaces the line.
        polishingBypass.initCharacteristicSimple(350);
        // One hotwell pump circulates about 600 kg/s through one line into the
        // makeup storage. The way through the ejectors or their bypass and the
        // condenser vacuum only change this flow by a few percent.
        polishingToStorageValve.initCharacteristicSimple(750);

        // Preheaters: Those will not get any vacuum modeled but in general 
        // they should be of lower pressure than the turbine itself, which is
        // sub-ambient pressure.
        for (int idx = 0; idx < 3; idx++) {
            preheater[idx].initCharacteristic(2.0, 300, 4e5, 0.0);
        }

        // Turbine HP part: See documentation on how to obtain those values.
        // A linear equation system had to be solved, this would be too much
        // for inline code documentation here.
        // So far: The resistance is calculated with 1196 kg/s in flow to HP
        // turbine and a TOTAL pressure drop from drum (65 barabs) to LP in
        // at 3.5 barabs. 42.1 kg/s will be redirected to heat up the deaerator.
        // Total resistance of first HP part is 4554.95 Pa/kg*s, it will be less
        // so the inlet valves form the missing resistance of 1000
        // CHANGED: Design values are 3554,95 and 606,40 but this is problematic
        // due to too low pressure towards deaerator. Changed by shifting 200
        turbineHighPressureFirst.setResistanceParameter(3354.95);
        turbineHighPressureSecond.setResistanceParameter(0806.40);

        // This number is not calculated but found by randomly trying.
        turbineHighPressureTapValve.initCharacteristicSimple(900);

        // The model works by setting an isentropic factor that works like an 
        // efficiency but is positive due to the way too high heat capacity in
        // high temperature ranges.
        turbineHighPressureFirst.setIsentropicFactor(1.0034);
        turbineHighPressureSecond.setIsentropicFactor(2.3876);

        // In theroy, 41.1 kg/s flow of 180 °C at 10.5 barabs will flow to the
        // deaerators in steady state on full power.
        for (int idx = 0; idx < 2; idx++) {
            // The trip valves will not contribute with much resistance here
            turbineTripValve[idx].initCharacteristicSimple(5.0);
            // Fast closing valve: 200 % per second, default is 25 %/s
            turbineTripValve[idx].getIntegrator().setMaxRate(200);

            // Inlet valves: It was suggested by maha that we use around 10 kg/s 
            // for heating up the turbine and spinning it up. 
            // They will be able to move quite fast as they are small.
            turbineStartupSteamValve[idx].initCharacteristicSimple(1.5e5);

            // Use the advanced characteristic curve for the main steam flow
            // valves to make them behave as linear as possible. Assume to have
            // a flow of 1183 is 592 kg/s per side on a pressure diff of 6.4e6
            // - 3.5e5 = 6e6 Pa on the high pressure turbine with its resistance
            // of 4945 / 2 = 2473 when seeing it as two parallel resistances
            // (theres 2 valves to 1 turbine but we calculate as 2 valves on
            // 2 turbines). 
            turbineMainSteamValve[idx].initCharacteristicAdvanced(
                    800, 5.3e6, 2800); // Todo
            // turbineMainSteamValve[idx].getIntegrator().setMaxRate(8);
            // the idea was to have the valve slower to add more realism but as 
            // the whole plant is totally speed up we will use a faster valve
            // like it is done with the bypass valves.
            turbineMainSteamValve[idx].getIntegrator().setMaxRate(30);
        }

        // The reheater takes its steam directly from the drums and re-heats
        // the exhaust steam of the high pressure turbine, and the reheater
        // condensate will be fed back to deaerator. At full load, it takes
        // 278 kg/s (139 kg/s per steam valve at 72 % opening) from the drums
        // at 65.0 barabs, while the exhaust steam and the condensing primary
        // side are both at 2.7 barabs (128 °C), so that the pressure
        // difference over the steam supply is 62.3 bar.
        turbineReheaterTripValve.getIntegrator().setMaxRate(200);
        turbineReheaterTripValve.initCharacteristicSimple(1400);

        // The trim valve sets the steam flow for warming up the reheater,
        // while both steam valves are kept in manual at 10 %. Its
        // characteristic is therefore designed for this warm up path, in
        // which the drums at 65.0 barabs drive the steam into the cold primary
        // side at about 0.5 barabs through the parallel steam valves (93000 at
        // 10 %) and the trip valve (1400), so that U = 64.5 bar and
        // R = 94400. Because of the exponent 2, the flow in this path follows
        // 59.454 kg/s * (s / 100)^2, which gives about 10 kg/s at 41 %
        // opening, while the resistance at full opening stays at 14087 and
        // the full load does not change. Up to about 40 %, the trim valve
        // dominates the path, so that the warm up flow hardly depends on the
        // exact position of the steam valves.
        turbineReheaterTrimValve.initCharacteristicAdvanced(
                59.454, 64.5e5, 94400, 2.0);

        // The advanced characteristic of the steam valves assumes U = 5e6 Pa
        // and R = 1.4e4 per valve, whereas each valve of the parallel pair
        // sees twice the series resistance of trip and trim valve (30974 with
        // an open trim valve) and 62.3 bar at full load, so that the steam
        // valves are not linear in their actual path.
        for (int idx = 0; idx < 2; idx++) {
            turbineReheaterSteamValve[idx].initCharacteristicAdvanced(
                    250, 5e6, 1.4e4);
            turbineReheaterSteamValve[idx].getIntegrator().setMaxRate(12);
        }

        // The steam mass inside the turbine is modeled constant, those are some
        // numbers that are totally non realistic but they have to be high for
        // the solution to be stable.
        turbineHighPressureInMass.setMass(100);
        turbineHighPressureOutMass.setMass(100);
        turbineLowPressureInMass.setMass(60);
        turbineLowPressureOutMass.setMass(50);

        // A constant mass element is used to have some delay from the steam
        // superheater, otherwise it will transfer its heat immediately. This
        // is not accurate but the only way to have the controls not end up in 
        // a disaster.
        turbineRehasterMass.setMass(100);
        turbineRehasterMass.setBridgedConnection();

        turbineLowPressureTripValve.initCharacteristicSimple(1.0);
        turbineLowPressureTripValve.getIntegrator().setMaxRate(200);

        // Pressure on the LP turbine stages will be as listed.
        // The turbine taps define
        //  o Inlet: 3.5 bar
        // [|] Turbine Stage 0
        //  o--- Tap 3.0 bar: Preheater 3 heats to 155 °C
        // [|] Turbine Stage 1
        //  o--- Tap 2.5 bar: Preheater 2 heats to 110 °C
        // [|] Turbine Stage 2
        //  o--- Tap 2.0 bar: Preheater 1 heats to 65 °C
        // [|] Turbine Stage 3
        //  o--- Tap 1.5 bar: Main Ejectors heats to 38 °C 
        // [|] Turbine Stage 4
        //  v Condenser: 0.0 bar - Condensate-Temp designed to 32 °C
        // 
        // The turbine LP will be designed with superheating degrading down 
        // to X=0.9 at its end. So the first design temp is the one from
        // the reheater, we use gradually stepping down in design temperature
        // that are just set fixed by me like this. This allows to calculate
        // an X-value >1 from superheating.
        // press.  Sat-Temp   reheats  design temp  superheat   X
        // 3.5      136.77                268       149.3       1.2986
        // 3.0      131.6       155       234       102.4       1.2048
        // 2.5      125.7       110       200        74.3       1.1486
        // 2.0      118.9       65        166        47.1       1.0942
        // 1.5      110.7       38        133        22.3       1.0446
        // 0.006147 28 - condenser
        turbineLowPressureStage[0].setIsentropicFactor(3.4983);
        turbineLowPressureStage[1].setIsentropicFactor(3.7253);
        turbineLowPressureStage[2].setIsentropicFactor(3.3305);
        turbineLowPressureStage[3].setIsentropicFactor(2.7783);
        turbineLowPressureStage[4].setIsentropicFactor(1.2641);

        // 1154.36 kg/s from 3.5 to 3.0 bar:
        turbineLowPressureStage[0].setResistanceParameter(43.314);

        // To Reheater 3: 83.247 kg/s from 3.0 to 1.4641 barabs (sat temp
        // of 110 °C). That mass flow is calculated from spec. energy sum.
        turbineLowPressureTapValve[0].initCharacteristicSimple(1844.99);

        // 1071.113 kg/s (1154.36-83.247) from 3.0 to 2.5 bar:
        turbineLowPressureStage[1].setResistanceParameter(46.68);

        // Reheater 2 will have the condensate of reheater used to pre-heat
        // the feedwater before entering reheater 2 (110 °C and 83.247 kg/s).
        // This will rise the feedwater temperature from 65 °C to 68.25 °C
        // To get to 110 °C, we will need 72.399 kg/s of steam from tap from
        // a pressure of 2.5 barabs to 0.2170 barabs, that gives us resistance.
        turbineLowPressureTapValve[1].initCharacteristicSimple(3153.36);
        // 2.0 bar to 0.0306 with 42.83 kg/s needed on reheater 0
        // Cooler will heat from 38 to 41.84, reheater to 65 °C
        turbineLowPressureTapValve[2].initCharacteristicSimple(4597.24);

        // 1071.11 kg/s - 72.399 = 998.71 kg/s and 0.5 bar drop to 2.0
        turbineLowPressureStage[2].setResistanceParameter(50.64);

        // 998.71 - 42.83 = 955.88 kg/s and 0.5 bar drop to 1.5
        turbineLowPressureStage[3].setResistanceParameter(52.31);

        // It is set that condensate out temperature from condenser will be
        // 28 °C. So pressure is 614 Pa only near vacuum. Same condition will
        // be there for main ejectors, so the flow of 19.08 kg/s goes from 
        // 1.5 bar to 
        // Main ejectors will be connected to the last tap. 
        // R = 149385 Pa/19.08 = Total of 7829.40.
        // Now as there are three ejectors from which we use 2, we use 2000
        // per ejector which will be 1000 if 2 are open in parallel. remaining:
        turbineLowPressureTapValve[3].initCharacteristicSimple(6829.40);
        // - The ejector steam valves get full open resistance of 1000.

        // Last stage has 955.88 - 19.08 kg/s = 936.8 kg/s left 
        // R = 149385 Pa/936.8 = 159.46 
        turbineLowPressureStage[4].setResistanceParameter(159.46);

        // As we know flows through each valve and the pressure differences
        // we can make some good estimates on the valve resistances here.
        // Use higher flows as those are regulation valves.
        // Reheater 3: 1.4641 bar
        // from 3 to 2: 83.247 kg/s - 100 kg/s
        // Reheater 2: 0.2170 bar - Between 2 and 3: 124710 Pa
        // from 3 and 2 to 1: 155.64 kg/s - 180 kg/s
        // Reheater 1: 0.0306 bar - Between 1 and 2:  18640 Pa
        preheaterCondensateValve[2].initCharacteristicSimple(500);
        preheaterCondensateValve[1].initCharacteristicSimple(70);

        // Support condensate flow with 0,1 bar between each condensate valve
        preheaterCondensateHeight[2].setEffort(1e4);
        preheaterCondensateHeight[1].setEffort(1e4);

        // Total flow: 198.47 kg/s (Reheater 1 + cond sum on 2 and 3)
        // additional difference towards hotwell to ensure flow to hotwell 
        // (614 Pa), so total pressure diff is 68026 Pa.
        // R = 68026 Pa / 250 kg/s 
        preheaterCondensateHeight[0].setEffort(5e4); // 0.5 bar
        // Makes a total pressure diff, theroetically R=2720 but that does 
        // not work at all. use a way lower value for better startup.
        preheaterCondensateValve[0].initCharacteristicSimple(200);

        turbineReheater.initCharacteristic(25.0, 200, 6e5, 0.0);
        for (int idx = 0; idx < 2; idx++) {
            // An 8 bar effort source is placed here so the flow from reheater
            // to deaerator is ensured. There should be a pump there otherwise
            // but it would be too much for the user maybe.
            turbineReheaterToDaCondensateHeight[idx].setEffort(10e5);
            turbineReheaterCondensateValve[idx].initCharacteristicSimple(1800);
        }
        // 1 bar difference towards hotwell to ensure flow
        turbineReheaterCondensateHeight.setEffort(2e5);
        turbineReheaterCondensateDrain.initCharacteristicSimple(300);

        // Bubbler pool: HUGHE room below the reactor
        bubblerPool.setAmbientPressure(1e5);
        bubblerPool.setBaseArea(400); // square meters
        // as per definition, water fill height is set in initial cond. block

        // Steam drum pressure relieve valves:
        for (int idx = 0; idx < 2; idx++) {
            // Both valves will be extremely fast (like the ones from the 
            // turbine trip)
            pressureReliefValveToPool[idx]
                    .getIntegrator().setMaxRate(1000);
            pressureReliefValveToEnvironment[idx]
                    .getIntegrator().setMaxRate(1000);
            // The relief valve to pool opens up at 75 bar (not absolute
            // pressure) and the relief valve to environment on 76 bar. Both
            // environment and pool are modeled with ambient pressure also so
            // the relative pressure is the one that is pushing through the 
            // safety valve. Reactor SCRAM is triggered with 72 bar.
            // 
            pressureReliefValveToPool[idx].initCharacteristicSimple(
                    7.4e6 / 300);
            pressureReliefValveToEnvironment[idx].initCharacteristicSimple(
                    7.9e6 / 400);
        }

        // ECCS Coolant loops: there will be 500 kg/s available per open valve
        // and all of those are connected to the main coolant pumps (if they 
        // are not working, things will go bad). The main coolant pumps have an
        // operating pressure of 5 bars, so its R=5e5/200 = 1000 and that will
        // be split with 200 on valve and 800 on cooler. But: Turns out the 
        // flow is not enough so values are just tweaked somehow
        for (int idx = 0; idx < 2; idx++) {
            bubblerSprinklerCooler[idx].getSecondarySide()
                    .setResistanceParameter(200);
            bubblerSprinklerCoolerValve[idx].initCharacteristicSimple(150);
            eccsDrainCooler[idx].getSecondarySide()
                    .setResistanceParameter(1000);
            eccsDrainCoolerValve[idx].initCharacteristicSimple(200);
        }
        for (int idx = 0; idx < 3; idx++) {
            eccsPspCooler[idx].getSecondarySide()
                    .setResistanceParameter(1000);
            eccsPspCoolantValve[idx].initCharacteristicSimple(200);
            eccsPspCooler[idx].initCharacteristic(5.0);
        }

        // Sprinkler pumps: Those do 200 kg/s each on 10 bar, so resistance
        // will be R = p/m_ = 10e5/200 = 5e3 Pa*s/kg
        for (int idx = 0; idx < 2; idx++) {
            bubblerSprinklerPump[idx].initCharacteristic(15e5, 10e5, 500);
            bubblerSprinklerCooler[idx].getPrimarySide()
                    .setResistanceParameter(1000);
            bubblerSprinklerCooler[idx].initCharacteristic(5.0);
        }

        // ECCS Dimensioning
        eccsPvFillPump.initCharacteristic(95e5, 70e5, 120);
        for (int idx = 0; idx < 2; idx++) {
            eccsFPFillValve[idx].initCharacteristicSimple(5000);
            eccsPressureVessel[idx].initCharacteristic(25.0, 1.4, 1000, 25e5);
            eccsPvValve[0][idx].initCharacteristicSimple(2000);
            eccsPvValve[1][idx].initCharacteristicSimple(2000);
            // Full stroke in one second
            eccsPvValve[0][idx].getIntegrator().setMaxRate(100);
            eccsPvValve[1][idx].getIntegrator().setMaxRate(100);
        }

        // Static masses of all elements with a variable mass. The static mass
        // always takes part in the mixing of temperature or heat energy, so
        // that a vessel which runs empty or gets a negative mass by an
        // overshoot of the model does not stop the simulation. It represents
        // a residual water layer of 1 cm on the base area of each vessel,
        // which is 10 kg per m^2, so that it stays small compared to the
        // normal content but large compared to the flows of a single step.
        // The ECCS vessels have no base area, so 1 % of their total volume of
        // 25 m^3 is used. The evaporators of the reactor core set their static
        // mass themselves with setThermalDimension.
        for (int idx = 0; idx < 2; idx++) {
            loopSteamDrum[idx].setStaticMass(200); // 20 m^2
            deaerator[idx].setStaticMass(400); // 40 m^2
            auxCondensers[idx].getPrimarySideReservoir()
                    .setStaticMass(40); // 4 m^2
            eccsPressureVessel[idx].setStaticMass(250); // 1 % of 25 m^3
        }
        for (int idx = 0; idx < 3; idx++) {
            preheater[idx].getPrimarySideReservoir()
                    .setStaticMass(20); // 2 m^2
        }
        hotwell.getPrimarySideReservoir().setStaticMass(600); // 60 m^2
        turbineReheater.getPrimarySideReservoir()
                .setStaticMass(250); // 25 m^2
        bubblerPool.setStaticMass(4000); // 400 m^2
        makeupStorage.setStaticMass(1000); // 100 m^2 from time constant

        // Both pumps should be able to press against the full
        // reactor pressure so they use same characteristic pressure like the
        // feedwater pumps
        for (int idx = 0; idx < 3; idx++) {
            eccsPspPump[idx].initCharacteristic(95e5, 65e5, 40);
            eccsCcsPump[idx].initCharacteristic(95e5, 65e5, 40);
        }

        // </editor-fold>
        turbine.initElementProperties();
        
        // <editor-fold defaultstate="collapsed" desc="Water Chemistry">
        // Material Layer: This transports properties through the fluid and gets
        // added on top. Materials are abstract and made to represent values and
        // situations that occur during operation and accidents. The materials
        // gas and ions make up the conductivity, see WaterChemistry. The
        // radioactivity with the materials activation and fission is planned
        // but not part of the model yet.
        waterChemistry.initMaterials(hotwellOutNode, 0.1); // 100 ms cycle
        waterChemistry.initTurbine(turbineLowPressureOutMass);
        waterChemistry.initHotwell(hotwell.getPrimarySideReservoir(),
                condenserVacuum, ejectorStartup, ejectorMainSteamValve,
                ejectorSuctionValve);
        for (int idx = 0; idx < 2; idx++) {
            waterChemistry.initDeaerator(deaerator[idx], deaeratorVent[idx]);
            waterChemistry.initSteamDrum(loopSteamDrum[idx],
                    mainSteamDrumNode[idx]);
        }
        waterChemistry.initTreatment(blowdownTreatment);
        for (CondensatePolisher polisher : condensatePolisher) {
            polisher.initFiltration();
        }

        // The pumps of the cooling water are not listed, because they belong
        // to a separate network. The pumps of type HeatFluidPump, which supply
        // the ECCS, are only used in an accident and do not corrode.
        corrodingPumps.addAll(List.of(makeupPumps));
        corrodingPumps.addAll(List.of(condensationHotwellPump));
        corrodingPumps.addAll(List.of(condensationCondensatePump));
        corrodingPumps.addAll(List.of(auxCondPumps));
        corrodingPumps.addAll(List.of(blowdownCooldownPumps));
        corrodingPumps.addAll(List.of(bubblerSprinklerPump));
        corrodingPumps.add(feedwaterPump3);
        corrodingPumps.add(eccsPvFillPump);
        for (int idx = 0; idx < 2; idx++) {
            corrodingPumps.addAll(List.of(feedwaterPump[idx]));
            corrodingPumps.addAll(List.of(loopMcpAssembly[idx]));
        }
        for (AbstractThermalPump pump : corrodingPumps) {
            pump.initCorrosion();
        }
        // </editor-fold>

        // <editor-fold defaultstate="collapsed" desc="Set Initial conditions">
        // Makeup storage has 2 meters fill level initially, quite low:
        // ... but use 6.5 as long as there's no fill thing implemented:
        makeupStorage.setInitialMass(7.1 * 997 * 100); // m = h * rho * A

        // The temperatures below are the static state that the simulation
        // reaches after two hours without any operator action. They have to be
        // determined again if the natural circulation or the cooling changes.

        // Coolant is supplied only by the one auxiliary pump.
        coolantAuxPump.setInitialCondition(true, true);
        coolantAuxPump.setInitialTemperature(273.15 + 22.04, 273.15 + 27.0);

        // Main circulation - common IC for both cases (there are 2 below...)
        for (int idx = 0; idx <= 1; idx++) { // 2 sides
            for (int jdx = 0; jdx < 4; jdx++) {
                // All trim valves are fully opened.
                loopTrimValve[idx][jdx].initOpening(100);
            }
        }

        for (int idx = 0; idx < 2; idx++) {
            blowdownReturnValve[idx].initOpening(80);
            blowdownValveFromLoop[idx].initOpening(95);
        }
        blowdownToRegeneratorFirstResistance.getHeatHandler()
                .setInitialTemperature(298.15);
        blowdownToRegeneratorSecondResistance.getHeatHandler()
                .setInitialTemperature(298.15);

        blowdownValvePumpsToCooler.initOpening(100);
        blowdownValveTreatmentBypass.initOpening(100);
        // Set the initial flow through the aftercooler to 600 kg/s
        blowdownValveCoolant.initOpening(100);

        // Natural Circulation without MCP and cooldown active
        for (int idx = 0; idx <= 1; idx++) {
            // first value is the mass, it is the base area time 1000
            // 21000 is a good value for easy start. reduce this for more things
            // to do on startup.
            loopSteamDrum[idx].setInitialMass(14000);
            loopSteamDrum[idx].setInitialTemperature(29.42 + 273.15);
            loopMcpMass[idx].getHeatHandler()
                    .setInitialTemperature(273.15 + 22.0);
            loopBypass[idx].initOpening(100); // Open Bypass
            loopDownflow[idx].getHeatHandler()
                    .setInitialTemperature(273.15 + 25.4);

            blowdownPipeFromMcp[idx].getHeatHandler().setInitialTemperature(
                    25.4 + 273.15);
            blowdownReturn[idx].getHeatHandler().setInitialTemperature(
                    22.19 + 273.15);
        }
        // Blowdown/Cooldown one pump is in operation
        blowdownCooldownPumps[1].setInitialCondition(true, true, true);
        blowdownCooldownPumps[1].setInitialTemperature(
                273.15 + 25.73, 273.15 + 30.66);

        // Deaerator
        for (int idx = 0; idx <= 1; idx++) {
            // try to have a fill level of 100 cm (normal level)
            // deaerator[idx].setInitialMass(40000);
            // have less water in here to have the operator start with filling.
            deaerator[idx].setInitialMass(10000);
            deaerator[idx].setInitialTemperature(35 + 273.15);
        }
        // The condensate passes the bypass of the polishing, while both lines
        // are isolated. Line 2 is loaded so far that the operator should
        // regenerate it before it is put into service.
        polishingIntakeValve.initOpening(100);
        polishingOutletValve.initOpening(100);
        polishingBypass.initOpening(100);
        condensatePolisher[0].initLoad(12.0);
        condensatePolisher[1].initLoad(57.0);

        // Corrosion products of the standstill in the reactor circuit, all
        // other systems start with clean water.
        core.setInitialConcentration("ions", INITIAL_CIRCUIT_IONS);
        List<AbstractElement> circuitElements = new ArrayList<>();
        circuitElements.add(blowdownToRegeneratorFirstResistance);
        circuitElements.add(blowdownToRegeneratorSecondResistance);
        circuitElements.add(blowdownTreatment);
        for (int idx = 0; idx < 2; idx++) {
            circuitElements.add(loopSteamDrum[idx]);
            circuitElements.add(loopDownflow[idx]);
            circuitElements.add(loopMcpMass[idx]);
            circuitElements.add(blowdownPipeFromMcp[idx]);
            circuitElements.add(blowdownReturn[idx]);
            circuitElements.add(
                    blowdownCooldownPumps[idx].getPumpEffortSource());
            for (int jdx = 0; jdx < 4; jdx++) {
                circuitElements.add(
                        loopMcpAssembly[idx][jdx].getPumpEffortSource());
            }
        }
        for (AbstractElement element : circuitElements) {
            MaterialLayer.setInitialConcentration(element, "ions",
                    INITIAL_CIRCUIT_IONS);
        }

        // Todo: Something that makes more sense here.
        for (int idx = 0; idx < 2; idx++) {
            auxCondensers[idx].initConditions(320, 320, 0.8);
        }
        hotwell.initConditions(273.15 + 22.5, 273.15 + 22.5, 0.2);

        // start with full hotwell cooling
        // condenserCoolantFlowSource.initFlow(44000);
        // Have some condensate inside the condesate reheaters but everything
        // is cooled down.
        // Note that the condensates measurement display is 0 cm on 70 cm
        // Level so it can get negative.
        preheater[0].initConditions(273.15 + 22, 273.15 + 22, 0.32 + 0.7);
        preheater[1].initConditions(273.15 + 22, 273.15 + 22, 0.27 + 0.7);
        preheater[2].initConditions(273.15 + 22, 273.15 + 22, 0.31 + 0.7);

        // Turbine: Reheater
        turbineReheater.initConditions(273.15 + 22.5,
                (273.15 + 22.5) * Water.INSTANCE.getSpecificHeatCapacity(),
                0.5, 1e5);

        turbineRehasterMass.initConditions(273.15 + 22.5);

        // The steam masses have the ambient temperature of the turbine, same
        // as the rotor and stator masses in the turbine class.
        double turbineHeatEnergy = (273.15 + 24.0)
                * Water.INSTANCE.getSpecificHeatCapacity();
        turbineHighPressureInMass.getPhasedHandler()
                .setInitialHeatEnergy(turbineHeatEnergy);
        turbineHighPressureOutMass.getPhasedHandler()
                .setInitialHeatEnergy(turbineHeatEnergy);
        turbineLowPressureInMass.getPhasedHandler()
                .setInitialHeatEnergy(turbineHeatEnergy);
        turbineLowPressureOutMass.getPhasedHandler()
                .setInitialHeatEnergy(turbineHeatEnergy);

        // Initial fill of the bubbler pool. It is 400 m^2 in size, so with a 
        // fill height of 30 cm that will be 400 m^2 * 0.3 m = 120 m^3 which 
        // is 120 tons of water.
        bubblerPool.setInitialMass(300000);
        bubblerPool.setInitialTemperature(273.15 + 19.0);

        // The ECCS vessel is initialized with slightly more than the empty
        // precharge value. The mass is the one that compresses the 25 bar
        // precharged gas to 35 bar: m = rho * V * (1 - (p0 / p)^(1 / n)).
        for (int idx = 0; idx < 2; idx++) {
            eccsPressureVessel[idx].setInitialMass(
                    1000 * 25.0 * (1.0 - Math.pow(25e5 / 35e5, 1.0 / 1.4)));
        }

        // The water in the stopped ECCS pumps has the ambient temperature,
        // which is also the initial temperature of the pump housings.
        for (int idx = 0; idx < 3; idx++) {
            eccsPspPump[idx].getPumpEffortSource()
                    .setInitialTemperature(273.15 + 20.0);
            eccsCcsPump[idx].getPumpEffortSource()
                    .setInitialTemperature(273.15 + 20.0);
        }

        // </editor-fold>
        // Initialize solver and build model. This is only a small line of code,
        // but it triggers a huge step of building up all the network and
        // calculation of the thermal layout.
        solver.addNetwork(blowdownOutNode);
        // <editor-fold defaultstate="collapsed" desc="Submit to runner">
        // Add assemblies to runner instance, this way they get their run 
        // method called each cycle (this sets valve movements, fires events
        // and so on).
        // The runner also takes care of assigning the parameter handler and 
        // signal listeners to each element that gets added.
        // As the runner is of an extended type that handles initital automation
        // conditions, it also manages savign and loading for those elements.
        runner.setParameterHandler(outputValues);
        runner.setSignalListener(controller);

        for (int idx = 0; idx < 2; idx++) {
            runner.submit(makeupPumps[idx]);
        }
        runner.submit(makeupFillValve);
        runner.submit(makeupDrainValve);
        runner.submit(coolantAuxPump);
        runner.submit(coolantMainToAux);
        for (int idx = 0; idx < 4; idx++) {
            runner.submit(coolantMainPumps[idx]);
        }
        for (int idx = 0; idx < 2; idx++) {
            runner.submit(mainSteamShutoffValve[idx]);
            for (int jdx = 0; jdx < 4; jdx++) {
                runner.submit(loopMcpAssembly[idx][jdx]);
                runner.submit(loopTrimValve[idx][jdx]);
            }
            runner.submit(loopBypass[idx]);
            runner.submit(blowdownValveFromDrum[idx]);
            runner.submit(blowdownValveFromLoop[idx]);
            runner.submit(blowdownCooldownPumps[idx]);
        }
        runner.submit(blowdownValvePassiveFlow);
        runner.submit(blowdownValvePumpsToRegenerator);
        runner.submit(blowdownValvePumpsToCooler);
        runner.submit(blowdownValveRegeneratorToCooler);
        runner.submit(blowdownValveTreatmentBypass);
        runner.submit(blowdownValveRegeneratedToDrums);
        runner.submit(blowdownValveDrain);
        runner.submit(blowdownValveCoolant);
        for (int idx = 0; idx < 2; idx++) {
            runner.submit(blowdownReturnValve[idx]);
        }
        for (int idx = 0; idx < 2; idx++) {
            runner.submit(deaeratorSteamInRegValve[idx]);
            runner.submit(deaeratorSteamFromMain[idx]);
            runner.submit(deaeratorDrain[idx]);
            runner.submit(deaeratorVent[idx]);
        }
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 2; jdx++) {
                runner.submit(feedwaterPump[idx][jdx]);
            }
            runner.submit(feedwaterSparePumpInValve[idx]);
        }
        runner.submit(feedwaterPump3);

        for (int idx = 0; idx < 2; idx++) {
            runner.submit(feedwaterSparePumpOutValve[idx]);
            runner.submit(feedwaterMinFlowValve[idx]);
            runner.submit(feedwaterStartupReductionValve[idx]);
        }
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 3; jdx++) {
                runner.submit(feedwaterShutoffValve[idx][jdx]);
            }
        }
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 3; jdx++) {
                runner.submit(feedwaterFlowRegulationValve[idx][jdx]);
            }
        }
        for (int idx = 0; idx < 2; idx++) {
            runner.submit(auxCondSteamValve[idx]);
            runner.submit(auxCondCoolantValve[idx]);
            runner.submit(auxCondCondensateValve[idx]);
        }
        runner.submit(auxCondBypass);
        for (int idx = 0; idx < 2; idx++) {
            runner.submit(auxCondPumps[idx]);
        }
        runner.submit(auxCondValveToHotwell);
        runner.submit(auxCondValveToDrain);
        for (int idx = 0; idx < mainSteamDump.length; idx++) {
            runner.submit(mainSteamDump[idx]);
        }
        for (int idx = 0; idx < 3; idx++) {
            runner.submit(condensationHotwellPump[idx]);
            runner.submit(condensationCondensatePump[idx]);
        }
        for (int idx = 0; idx < 2; idx++) {
            runner.submit(condensationValveToDA[idx]);
        }
        runner.submit(hotwellFillValve);
        runner.submit(hotwellDrainValve);
        for (int idx = 0; idx < 2; idx++) {
            runner.submit(ejectorStartup[idx]);
        }
        for (int idx = 0; idx < 3; idx++) {
            runner.submit(ejectorMainSteamValve[idx]);
            runner.submit(ejectorSuctionValve[idx]);
            runner.submit(ejectorMainCondensateValve[idx]);
            runner.submit(ejectorMainFlowIn[idx]);
            runner.submit(ejectorMainFlowOut[idx]);
        }
        runner.submit(ejectorMainBypass);
        runner.submit(condensationMinFlowValve);
        runner.submit(condensationBoosterBypass);
        for (int idx = 0; idx < 3; idx++) {
            runner.submit(preheaterCondensateValve[idx]);
        }
        for (int idx = 0; idx < 2; idx++) {
            runner.submit(turbineTripValve[idx]);
            runner.submit(turbineStartupSteamValve[idx]);
            runner.submit(turbineMainSteamValve[idx]);
            runner.submit(turbineReheaterSteamValve[idx]);
        }
        runner.submit(turbineHighPressureTapValve);
        runner.submit(turbineReheaterTripValve);
        runner.submit(turbineReheaterTrimValve);
        for (int idx = 0; idx < 2; idx++) {
            runner.submit(turbineReheaterCondensateValve[idx]);
        }
        runner.submit(turbineReheaterCondensateDrain);
        runner.submit(turbineLowPressureTripValve);
        for (int idx = 0; idx < 4; idx++) {
            runner.submit(turbineLowPressureTapValve[idx]);
        }
        for (int idx = 0; idx < 2; idx++) {
            runner.submit(pressureReliefValveToPool[idx]);
            runner.submit(pressureReliefValveToEnvironment[idx]);
        }
        for (int idx = 0; idx < 2; idx++) {
            runner.submit(bubblerSprinklerPump[idx]);
            runner.submit(bubblerSprinklerCoolerValve[idx]);
        }
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 3; jdx++) {
                runner.submit(eccsFeedValve[idx][jdx]);
                runner.submit(eccsPspPumpValve[idx][jdx]);
            }
        }
        for (int idx = 0; idx < 3; idx++) {
            runner.submit(eccsPspPump[idx]);
            runner.submit(eccsPspCoolantValve[idx]);
        }
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 3; jdx++) {
                runner.submit(eccsCcsPumpValve[idx][jdx]);
            }
        }
        for (int idx = 0; idx < 3; idx++) {
            runner.submit(eccsCcsPump[idx]);
        }
        runner.submit(eccsPvFillPump);
        for (int idx = 0; idx < 2; idx++) {
            runner.submit(eccsPvFillValve[idx]);
            for (int jdx = 0; jdx < 2; jdx++) {
                runner.submit(eccsPvValve[idx][jdx]);
            }
            runner.submit(eccsFPFillValve[idx]);
            runner.submit(eccsPRValve[idx]);
            runner.submit(eccsDrainValve[idx]);
            runner.submit(eccsDrainCoolerValve[idx]);
        }

        runner.submit(polishingIntakeValve);
        runner.submit(polishingOutletValve);
        runner.submit(polishingBypass);
        runner.submit(polishingToStorageValve);
        // The polishing lines have runner instances of their own.
        for (int idx = 0; idx < 2; idx++) {
            condensatePolisher[idx].registerParameterOutput(outputValues);
            condensatePolisher[idx].registerController(controller);
            condensatePolisher[idx].init();
        }

        // Add Solo control loops
        runner.submit(blowdownBalanceControlLoop);

        // Add setpoint instances
        for (int idx = 0; idx < 2; idx++) {
            runner.submit(setpointDrumLevel[idx]);
            runner.submit(setpointDAPressure[idx]);
            runner.submit(setpointDALevel[idx]);
            runner.submit(setpointAuxCondLevel[idx]);
        }
        runner.submit(setpointDrumPressure);
        runner.submit(setpointDrumPressureOffset);
        runner.submit(setpointHotwellUpperLevel);
        runner.submit(setpointHotwellLowerLevel);
        runner.submit(setpointTurbineReheaterTemperature);
        runner.submit(setpointTurbineReheaterLevel);
        for (int idx = 0; idx < 3; idx++) {
            runner.submit(setpointPreheaterLevel[idx]);
        }

        // </editor-fold>
        // <editor-fold defaultstate="collapsed" desc="Control Loops Configuration">
        for (int idx = 0; idx < 2; idx++) {
            setpointDrumLevel[idx].setLowerLimit(-10);
            setpointDrumLevel[idx].setUpperLimit(10);
            setpointDrumLevel[idx].setMaxRate(0.5);
        }

        for (int idx = 0; idx < 2; idx++) {
            setpointDALevel[idx].setLowerLimit(50);
            setpointDALevel[idx].setUpperLimit(220);
            setpointDALevel[idx].setMaxRate(10.0);
        }

        for (int idx = 0; idx < 2; idx++) {
            // Todo, use values that make sense after setting characteristics
            setpointAuxCondLevel[idx].setLowerLimit(50);
            setpointAuxCondLevel[idx].setUpperLimit(220);
            setpointAuxCondLevel[idx].setMaxRate(10.0);
        }

        // Pressure setpoint and controls are given in bar relative while the 
        // model itsel works on Pascal absolute. Sounds painful but is a real
        // world approach. This setpoint element is used to have some slower
        // setpoint instead of directyl calling the function.
        setpointDrumPressure.setLowerLimit(1.0);
        setpointDrumPressure.setUpperLimit(72.0);
        setpointDrumPressure.setMaxRate(0.3);
        setpointDrumPressureOffset.setLowerLimit(-60.0);
        setpointDrumPressureOffset.setUpperLimit(15.0);
        setpointDrumPressureOffset.setMaxRate(5.0);

        // Preheater Levels: Scale is 0..150 cm
        for (int idx = 0; idx < 3; idx++) {
            setpointPreheaterLevel[idx].setLowerLimit(20);
            setpointPreheaterLevel[idx].setUpperLimit(120);
            setpointPreheaterLevel[idx].setMaxRate(20);
        }

        blowdownBalanceControlLoop.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                // Try to keep differences between drum levels equal.
                // Setpoint is cm, level is m
                return (setpointDrumLevel[0].getOutput() * 0.5
                        - (loopSteamDrum[0].getFillHeight() - 1.15) * 100)
                        - (setpointDrumLevel[1].getOutput() * 0.5
                        - (loopSteamDrum[1].getFillHeight() - 1.15) * 100);
            }
        });
        ((PControl) blowdownBalanceControlLoop).setParameterK(20);
        blowdownBalanceControlLoop.setMaxOutput(60);
        blowdownBalanceControlLoop.setMinOutput(-60);

        // Drum level setpoint is in cm and getFillHeight retursn meters.
        for (int jdx = 0; jdx < 3; jdx++) {
            feedwaterFlowRegulationValve[0][jdx].getController()
                    .addInputProvider(new DoubleSupplier() {
                        @Override
                        public double getAsDouble() {
                            return setpointDrumLevel[0].getOutput()
                                    - (loopSteamDrum[0].getFillHeight()
                                    - 1.15) * 100;
                        }
                    });
            feedwaterFlowRegulationValve[1][jdx].getController()
                    .addInputProvider(new DoubleSupplier() {
                        @Override
                        public double getAsDouble() {
                            return setpointDrumLevel[1].getOutput()
                                    - (loopSteamDrum[1].getFillHeight()
                                    - 1.15) * 100;
                        }
                    });
        }
        // Drum level control parameters (with feedwater valves)
        // first try: 4 / 40
        for (int idx = 0; idx < 2; idx++) { // main valves
            for (int jdx = 1; jdx < 3; jdx++) {
                ((PIDControl) feedwaterFlowRegulationValve[idx][jdx]
                        .getController()).setParameterK(7.0);
                ((PIDControl) feedwaterFlowRegulationValve[idx][jdx]
                        .getController()).setParameterTN(25.0);
                ((PIDControl) feedwaterFlowRegulationValve[idx][jdx]
                        .getController()).setParameterTV(1.6);
            }
        }
        for (int idx = 0; idx < 2; idx++) { // startup valves
            ((PIDControl) feedwaterFlowRegulationValve[idx][0]
                    .getController()).setParameterK(12.0);
            ((PIDControl) feedwaterFlowRegulationValve[idx][0]
                    .getController()).setParameterTN(20.0);
            ((PIDControl) feedwaterFlowRegulationValve[idx][0]
                    .getController()).setParameterTV(2.0);
        }

        // Pressure Setpoints for Deaerator (the steam in will go for those 
        // pressure setpoints)
        for (int idx = 0; idx < 2; idx++) {
            setpointDAPressure[idx].setLowerLimit(1.0);
            setpointDAPressure[idx].setUpperLimit(10.0);
            setpointDAPressure[idx].setMaxRate(1.0);
        }

        // Steam into Deaerator
        deaeratorSteamInRegValve[0].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return setpointDAPressure[0].getOutput() // this is bar
                        - deaerator[0].getEffort() * 1e-5 + 1.0; // as rel. bar
            }
        });
        deaeratorSteamInRegValve[1].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return setpointDAPressure[1].getOutput() // this is bar
                        - deaerator[1].getEffort() * 1e-5 + 1.0; // as rel. bar
            }
        });
        for (int idx = 0; idx < 2; idx++) {
            ((PIControl) deaeratorSteamInRegValve[idx].getController())
                    .setParameterK(6.0);
            ((PIControl) deaeratorSteamInRegValve[idx].getController())
                    .setParameterTN(20);
        }

        // Condensate valves to Deaerator, this controls Deaerator levels
        condensationValveToDA[0].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return setpointDALevel[0].getOutput()
                        - deaerator[0].getFillHeight() * 100; // m to cm
            }
        }
        );
        condensationValveToDA[1].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return setpointDALevel[1].getOutput()
                        - deaerator[1].getFillHeight() * 100; // m to cm
            }
        }
        );
        for (int idx = 0; idx < 2; idx++) {
            ((PIControl) condensationValveToDA[idx].getController())
                    .setParameterK(10); // todo, needs better parameters
            ((PIControl) condensationValveToDA[idx].getController())
                    .setParameterTN(20); // todo, needs better parameters
        }

        // Aux Condensation Valves control main steam pressure if enabled.
        auxCondSteamValve[0].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                // Loop setpoint is bar relative, provided value from loop is
                // given in pascals as absolute value. Controllers will use bar.
                // Negative control, as opening valve shall decrease the drum
                // pressure.
                return (loopSteamDrum[0].getEffort() * 1e-5 - 1.0)
                        - setpointDrumPressure.getOutput();
            }
        });
        // Limit the Flow to 37.5 on automatic mode, but set this to Integral
        // part only as the effect is immediately there. This will result in 
        // no warnings during startup but the pressure setpoint might not be
        // hold, which is fine.
        ((PIControl) auxCondSteamValve[0].getController())
                .addIntegralAdaptionProvider(
                        new DoubleSupplier() {
                    @Override
                    public double getAsDouble() {
                        return 5.0 * Math.min(37.5 - auxCondSteamValve[0]
                                .getValveElement().getFlow(), 0.0);
                    }
                });

        auxCondSteamValve[1].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return (loopSteamDrum[1].getEffort() * 1e-5 - 1.0)
                        - setpointDrumPressure.getOutput();
            }
        });
        ((PIControl) auxCondSteamValve[1].getController())
                .addIntegralAdaptionProvider(
                        new DoubleSupplier() {
                    @Override
                    public double getAsDouble() {
                        return 5.0 * Math.min(37.5 - auxCondSteamValve[1]
                                .getValveElement().getFlow(), 0.0);
                    }
                });
        for (int idx = 0; idx < 2; idx++) {
            ((PIControl) auxCondSteamValve[idx].getController())
                    .setParameterK(16.0);
            ((PIControl) auxCondSteamValve[idx].getController())
                    .setParameterTN(20);
        } // Todo: Get some parameters, those here were random numbers!

        // Aux Condensation condensate level control
        auxCondCondensateValve[0].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                // negative: open valve to decrease level.
                return auxCondensers[0].getPrimarySideReservoir()
                        .getFillHeight() * 100 // m to cm
                        - setpointAuxCondLevel[0].getOutput();
            }
        });
        auxCondCondensateValve[1].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                // negative: open valve to decrease level.
                return auxCondensers[1].getPrimarySideReservoir()
                        .getFillHeight() * 100 // m to cm
                        - setpointAuxCondLevel[1].getOutput();
            }
        });
        for (int idx = 0; idx < 2; idx++) {
            ((PIControl) auxCondCondensateValve[idx].getController())
                    .setParameterK(5.0);
            ((PIControl) auxCondCondensateValve[idx].getController())
                    .setParameterTN(20);
        }

        // Steam dump or turbine bypass: Controls main drum pressure
        mainSteamDump[0].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                if (!mainSteamDrumNode[0].effortUpdated()) {
                    return 0.0;
                }
                // Negative control: Open valve to decrease pressure
                return -setpointDrumPressure.getOutput()
                        + (mainSteamDrumNode[0].getEffort()
                        / 100000 - 1.0); // Pa abs to bar rel
            }
        });
        mainSteamDump[1].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                if (!mainSteamDrumNode[1].effortUpdated()) {
                    return 0.0;
                }
                // Negative control: Open valve to decrease pressure
                return -setpointDrumPressure.getOutput()
                        + (mainSteamDrumNode[1].getEffort()
                        / 100000 - 1.0); // Pa abs to bar rel
            }
        });
        for (int idx = 0; idx < 2; idx++) {
            ((PIDControl) mainSteamDump[idx].getController())
                    .setParameterK(7.0); // 18/40 seems fine for small pressure
            ((PIDControl) mainSteamDump[idx].getController())
                    .setParameterTN(20);
            ((PIDControl) mainSteamDump[idx].getController())
                    .setParameterTV(1.5);
        }

        // When main steam valves on turbine are in use, automatically close
        // the steam dump valves by adding a negative value to the integral. To
        // open the valve, the P or D part must be bigger than the subtracted
        // I part.
        ((PIDControl) mainSteamDump[0].getController())
                .addIntegralAdaptionProvider(
                        new DoubleSupplier() {
                    @Override
                    public double getAsDouble() {
                        if (turbineMainSteamValve[0]
                                .getController().isManualMode()) {
                            return 0.0;
                        }
                        // also do not prevent the use of the bypass on full
                        // open main turbine valve
                        if (turbineMainSteamValve[0]
                                .getValveElement().getOpening() >= 99) {
                            return 0.0;
                        }
                        return -0.3;
                    }
                });
        ((PIDControl) mainSteamDump[1].getController())
                .addIntegralAdaptionProvider(
                        new DoubleSupplier() {
                    @Override
                    public double getAsDouble() {
                        if (turbineMainSteamValve[1]
                                .getController().isManualMode()) {
                            return 0.0;
                        }
                        if (turbineMainSteamValve[1]
                                .getValveElement().getOpening() >= 99) {
                            return 0.0;
                        }
                        return -0.3;
                    }
                });

        preheaterCondensateValve[0].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return -setpointPreheaterLevel[0].getOutput()
                        + preheater[0].getPrimarySideReservoir()
                                .getFillHeight() * 100 - 70;
            }
        });
        preheaterCondensateValve[1].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return -setpointPreheaterLevel[1].getOutput()
                        + preheater[1].getPrimarySideReservoir()
                                .getFillHeight() * 100 - 70;
            }
        });
        preheaterCondensateValve[2].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return -setpointPreheaterLevel[2].getOutput()
                        + preheater[2].getPrimarySideReservoir()
                                .getFillHeight() * 100 - 70;
            }
        });
        for (int idx = 0; idx < 3; idx++) {
            ((PIControl) preheaterCondensateValve[idx].getController())
                    .setParameterK(5);
            ((PIControl) preheaterCondensateValve[idx].getController())
                    .setParameterTN(20);
        } // Todo: parameters!

        turbineStartupSteamValve[0].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return turbine.getTurbineSpeedDeviation();
            }
        });
        ((PIControl) turbineStartupSteamValve[0].getController())
                .addIntegralAdaptionProvider(
                        new DoubleSupplier() {
                    @Override
                    public double getAsDouble() {
                        return 12.0 * getPosDiffForBalance(
                                turbineStartupSteamValve[0],
                                turbineStartupSteamValve[1]);
                    }
                });
        turbineStartupSteamValve[1].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return turbine.getTurbineSpeedDeviation();
            }
        });
        ((PIControl) turbineStartupSteamValve[1].getController())
                .addIntegralAdaptionProvider(
                        new DoubleSupplier() {
                    @Override
                    public double getAsDouble() {
                        return 12.0 * getPosDiffForBalance(
                                turbineStartupSteamValve[1],
                                turbineStartupSteamValve[0]);
                    }
                });
        // Default parameters worked just fine, keep them here:
        for (int idx = 0; idx < 2; idx++) {
            ((PIControl) turbineStartupSteamValve[idx].getController())
                    .setParameterK(1);
            ((PIControl) turbineStartupSteamValve[idx].getController())
                    .setParameterTN(10);
        }

        // Main Turbine steam valves control the drum pressure so they open
        // as soon as the pressure rises. Note that they do not have a diff
        // control on them for equal position value as they are controlling 
        // the pressure of each drum, not the turbine rpm.
        turbineMainSteamValve[0].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                if (!mainSteamDrumNode[0].effortUpdated()) {
                    return 0.0;
                }
                // Negative control: Open valve to decrease pressure
                return -setpointDrumPressure.getOutput()
                        + (mainSteamDrumNode[0].getEffort()
                        / 100000 - 1.0); // Pa abs to bar rel
            }
        });
        turbineMainSteamValve[1].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                if (!mainSteamDrumNode[1].effortUpdated()) {
                    return 0.0;
                }
                // Negative control: Open valve to decrease pressure
                return -setpointDrumPressure.getOutput()
                        + (mainSteamDrumNode[1].getEffort()
                        / 100000 - 1.0); // Pa abs to bar rel
            }
        });
        for (int idx = 0; idx < 2; idx++) {
            ((PIDControl) turbineMainSteamValve[idx].getController())
                    .setParameterK(3.0);
            ((PIDControl) turbineMainSteamValve[idx].getController())
                    .setParameterTN(15);
            ((PIDControl) turbineMainSteamValve[idx].getController())
                    .setParameterTV(1.0);
        } // Todo: Get some parameters, those here were random numbers!

        turbineReheaterSteamValve[0].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return setpointTurbineReheaterTemperature.getOutput() + 273.15
                        - reheaterOutTemperature;
            }
        });
        turbineReheaterSteamValve[1].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return setpointTurbineReheaterTemperature.getOutput() + 273.15
                        - reheaterOutTemperature;
            }
        });
        // Reheater valves also get an adaption so they will try to run towards 
        // the same opening value. The main valves do not have this, they will
        // regulate the pressure primarily. A slow adaption gain will ensure 
        // this does not do that much of work but with both reheater valves in 
        // same positions, the pressure control of the main valve will also 
        // tend to go in same positions if power generation is the same on 
        // both sides.
        ((PIControl) turbineReheaterSteamValve[0].getController())
                .addIntegralAdaptionProvider(
                        new DoubleSupplier() {
                    @Override
                    public double getAsDouble() {
                        return 7.0 * getPosDiffForBalance(
                                turbineReheaterSteamValve[0],
                                turbineReheaterSteamValve[1]);
                    }
                });
        ((PIControl) turbineReheaterSteamValve[1].getController())
                .addIntegralAdaptionProvider(
                        new DoubleSupplier() {
                    @Override
                    public double getAsDouble() {
                        return 7.0 * getPosDiffForBalance(
                                turbineReheaterSteamValve[1],
                                turbineReheaterSteamValve[0]);
                    }
                });

        
        for (int idx = 0; idx < 2; idx++) {
            ((PIControl) turbineReheaterSteamValve[idx].getController())
                    .setParameterK(0.2); // 0.05 is stable but too slow
            ((PIControl) turbineReheaterSteamValve[idx].getController())
                    .setParameterTN(3);
        }

        turbineReheaterCondensateDrain.getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return -setpointTurbineReheaterLevel.getOutput()
                        + turbineReheater.getPrimarySideReservoir()
                                .getFillHeight() * 100;
            }
        });
        ((PIControl) turbineReheaterCondensateDrain.getController())
                .setParameterK(5);
        ((PIControl) turbineReheaterCondensateDrain.getController())
                .setParameterTN(20);

        turbineReheaterCondensateValve[0].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return -setpointTurbineReheaterLevel.getOutput()
                        + turbineReheater.getPrimarySideReservoir()
                                .getFillHeight() * 100;
            }
        });
        ((PIControl) turbineReheaterCondensateValve[0].getController())
                .addIntegralAdaptionProvider(
                        new DoubleSupplier() {
                    @Override
                    public double getAsDouble() {
                        return 15.0 * getPosDiffForBalance(
                                turbineReheaterCondensateValve[0],
                                turbineReheaterCondensateValve[1]);
                    }
                });

        turbineReheaterCondensateValve[1].getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return -setpointTurbineReheaterLevel.getOutput()
                        + turbineReheater.getPrimarySideReservoir()
                                .getFillHeight() * 100;
            }
        });
        ((PIControl) turbineReheaterCondensateValve[1].getController())
                .addIntegralAdaptionProvider(
                        new DoubleSupplier() {
                    @Override
                    public double getAsDouble() {
                        return 15.0 * getPosDiffForBalance(
                                turbineReheaterCondensateValve[1],
                                turbineReheaterCondensateValve[0]);
                    }
                });
        for (int idx = 0; idx < 2; idx++) {
            ((PIControl) turbineReheaterCondensateValve[idx].getController())
                    .setParameterK(5);
            ((PIControl) turbineReheaterCondensateValve[idx].getController())
                    .setParameterTN(20);
        } // Todo: Get some parameters, those here were random numbers!

        // Hotwell level control
        // Alarms: 5 min, 10 low2, 15 low1, 80 high1, 100: max1
        // Suggested setpoints: Fill setpoint 35, drain setpoint 60 (20 mm diff)
        setpointHotwellUpperLevel.forceOutputValue(60);
        setpointHotwellLowerLevel.forceOutputValue(35);

        // Same behavior for both controls (display is 0..100)
        setpointHotwellUpperLevel.setMaxRate(8.0);
        setpointHotwellUpperLevel.setLowerLimit(10);
        setpointHotwellUpperLevel.setUpperLimit(90);
        setpointHotwellLowerLevel.setMaxRate(8.0);
        setpointHotwellLowerLevel.setLowerLimit(10);
        setpointHotwellLowerLevel.setUpperLimit(90);
        // This sets the turbine superheater outlet temperature. By default,
        // it is HP out 137 °C reheated to 263 °C, this is a Delta of 126 °C.
        setpointTurbineReheaterTemperature.setMaxRate(10);
        setpointTurbineReheaterTemperature.setLowerLimit(150);
        setpointTurbineReheaterTemperature.setUpperLimit(300);
        setpointTurbineReheaterLevel.setMaxRate(10);
        setpointTurbineReheaterLevel.setLowerLimit(40);
        setpointTurbineReheaterLevel.setUpperLimit(140);

        hotwellFillValve.getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return setpointHotwellLowerLevel.getOutput()
                        - hotwell.getPrimarySideReservoir()
                                .getFillHeight() * 100; // m to cm
            }
        });
        ((PIControl) hotwellFillValve.getController()).setParameterK(2.0);
        ((PIControl) hotwellFillValve.getController()).setParameterTN(5.0);

        hotwellDrainValve.getController().addInputProvider(
                new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                // negative: open valve to decrease level.
                return hotwell.getPrimarySideReservoir()
                        .getFillHeight() * 100 // m to cm
                        - setpointHotwellUpperLevel.getOutput();
            }
        });
        // Add some help to the drain valve to close it if both valves are on
        // auto mode and both are open.
        ((PIControl) hotwellDrainValve.getController())
                .addIntegralAdaptionProvider(
                        new DoubleSupplier() {
                    @Override
                    public double getAsDouble() {
                        if (hotwellDrainValve.getController().isManualMode()) {
                            return 0.0;
                        }
                        return -0.5 * hotwellFillValve
                                .getValveElement().getOpening();
                    }
                });

        // Let the controller run away to keep the valve shut.
        hotwellDrainValve.getController().setMinOutput(-5.0);

        // ECCS: Those are more simple 2-point-control loops that open and close 
        // the valves automatically depending on the steam drum level.
        // The setpoint is 8 cm below the actual setpoint and the hysteresis 
        // is double that value so it will open at -16 cm and close at 0 cm.
        for (int idx = 0; idx < 3; idx++) {
            eccsPspPumpValve[0][idx].getController().addInputProvider(()
                    -> setpointDrumLevel[0].getOutput() - 8.0
                    - ((loopSteamDrum[0].getFillHeight() - 1.15) * 100));
            eccsPspPumpValve[1][idx].getController().addInputProvider(()
                    -> setpointDrumLevel[0].getOutput() - 8.0
                    - ((loopSteamDrum[1].getFillHeight() - 1.15) * 100));

            ((TwoPointControl) eccsPspPumpValve[0][idx].getController())
                    .setHysteresis(16);
            ((TwoPointControl) eccsPspPumpValve[1][idx].getController())
                    .setHysteresis(16);

            eccsCcsPumpValve[0][idx].getController().addInputProvider(()
                    -> setpointDrumLevel[0].getOutput() - 8.0
                    - ((loopSteamDrum[0].getFillHeight() - 1.15) * 100));
            eccsCcsPumpValve[1][idx].getController().addInputProvider(()
                    -> setpointDrumLevel[0].getOutput() - 8.0
                    - ((loopSteamDrum[1].getFillHeight() - 1.15) * 100));

            ((TwoPointControl) eccsCcsPumpValve[0][idx].getController())
                    .setHysteresis(16);
            ((TwoPointControl) eccsCcsPumpValve[1][idx].getController())
                    .setHysteresis(16);
        }

        // The valves of the pressure vessels need only one second for their full
        // stroke, so that the controller can prevent a backward flow into the
        // vessel on its own. It stays on automatic while the pressure of the
        // loop is too high and waits until the vessel can feed it.
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 2; jdx++) {
                final int loop = idx;
                final int vessel = jdx;
                eccsPvValve[idx][jdx].getController().addInputProvider(()
                        -> getEccsFillError(eccsPvNode[vessel],
                                eccsFeedLineIn[loop][vessel], loop,
                                ECCS_PV_OPEN_PRESSURE));
                ((TwoPointControl) eccsPvValve[idx][jdx].getController())
                        .setHysteresis(16);
            }
        }

        // The valves from feed pump 3 follow the drum level as well, but they
        // may only open while the pump outlet has a higher pressure than the
        // ECCS line, as the water would flow backwards otherwise. This is part
        // of the control error and not a safe closed provider, because the
        // safety logic would switch the controller to manual operation. This
        // way, it stays on automatic and waits for the pressure.
        for (int idx = 0; idx < 2; idx++) {
            final int loop = idx;
            eccsFPFillValve[idx].getController().addInputProvider(()
                    -> getEccsFillError(feedwaterSparePumpOut,
                            eccsFeedLineIn[loop][2], loop,
                            ECCS_FILL_PRESSURE_BAND));
            ((TwoPointControl) eccsFPFillValve[idx].getController())
                    .setHysteresis(16);
        }

        // </editor-fold>
        // Initial Setpoint Values
        // Those can only be set after the setpoint elements were configured
        // in previous step or otherwise min max will prevent to set the initial
        // values.
        // Initial setpoint for steam pressure
        for (int idx = 0; idx < 2; idx++) {
            setpointDALevel[idx].forceOutputValue(100);
        }
        setpointDrumPressure.forceOutputValue(PRESSURE_SETPOINT_LOWER);
        setpointTurbineReheaterTemperature.forceOutputValue(263);
        setpointTurbineReheaterLevel.forceOutputValue(60);
        for (int idx = 0; idx < 3; idx++) {
            setpointPreheaterLevel[idx].forceOutputValue(50);
        }
        startupPressureSetpointActive = true;
        // <editor-fold defaultstate="collapsed" desc="Alarm Definitions">
        // Alarm monitors are defined here and stored in the alarmUpdater only,
        // there is no need to have a class field for them.
        // NOTE that there's this alarm thing that triggers alarms and events.
        // to prevent further actions, use either safety definitions here or
        // use initRpsCriteria in the reactor core. Events are one-time
        // only, so usually there is an alarm event AND some other place that
        // prevents something because certain conditions (like alarm present)
        // are met.
        ValueAlarmMonitor am;

        am = new ValueAlarmMonitor();
        am.setName("ColdCondensateLevel");
        // Convert Pascal fill height to meters:
        am.addInputProvider(() -> makeupStorage.getEffort() * 1.0224e-4);
        am.defineAlarm(10.0, AlarmState.MAX1);
        am.defineAlarm(9.0, AlarmState.HIGH2);
        am.defineAlarm(8.0, AlarmState.HIGH1);
        am.defineAlarm(2.0, AlarmState.LOW1);
        am.defineAlarm(0.5, AlarmState.LOW2);
        am.defineAlarm(0.1, AlarmState.MIN1);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        // Steam Drum Separator 1 Level
        am = new ValueAlarmMonitor();
        am.setName("Drum1Level");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return (loopSteamDrum[0].getFillHeight() - 1.15) * 100;
            }
        });
        am.defineAlarm(140.0, AlarmState.MAX2);
        am.defineAlarm(100.0, AlarmState.MAX1);
        am.defineAlarm(60.0, AlarmState.HIGH2);
        am.defineAlarm(30.0, AlarmState.HIGH1);
        am.defineAlarm(-20.0, AlarmState.LOW1);
        am.defineAlarm(-40.0, AlarmState.LOW2);
        am.defineAlarm(-60.0, AlarmState.MIN1);
        am.defineAlarm(-80.0, AlarmState.MIN2);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                core.triggerAutoShutdown("Drum1Level",
                        AlarmState.MAX1);
                for (int jdx = 0; jdx < 3; jdx++) {
                    feedwaterShutoffValve[0][jdx].operateCloseValve();
                }
            }
        });
        am.addAlarmAction(new AlarmAction(AlarmState.MIN1) {
            @Override
            public void run() {
                core.triggerAutoShutdown("Drum1Level",
                        AlarmState.MIN1);
                blowdownBalanceControlLoop.setManualMode(true);
                blowdownReturnValve[0].operateCloseValve();
                blowdownValveFromDrum[1].operateCloseValve();
                blowdownValveFromLoop[0].operateCloseValve();
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        // Steam Drum Separator 2 Level
        am = new ValueAlarmMonitor();
        am.setName("Drum2Level");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return (loopSteamDrum[1].getFillHeight() - 1.15) * 100;
            }
        });
        am.defineAlarm(140.0, AlarmState.MAX2);
        am.defineAlarm(100.0, AlarmState.MAX1);
        am.defineAlarm(60.0, AlarmState.HIGH2);
        am.defineAlarm(30.0, AlarmState.HIGH1);
        am.defineAlarm(-20.0, AlarmState.LOW1);
        am.defineAlarm(-40.0, AlarmState.LOW2);
        am.defineAlarm(-60.0, AlarmState.MIN1);
        am.defineAlarm(-80.0, AlarmState.MIN2);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                core.triggerAutoShutdown("Drum2Level",
                        AlarmState.MAX1);
                for (int jdx = 0; jdx < 3; jdx++) {
                    feedwaterShutoffValve[1][jdx].operateCloseValve();
                }
            }
        });
        am.addAlarmAction(new AlarmAction(AlarmState.MIN1) {
            @Override
            public void run() {
                core.triggerAutoShutdown("Drum2Level",
                        AlarmState.MIN1);
                blowdownBalanceControlLoop.setManualMode(true);
                blowdownReturnValve[1].operateCloseValve();
                blowdownValveFromDrum[1].operateCloseValve();
                blowdownValveFromLoop[1].operateCloseValve();
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        // Steam Drum Pressure
        // From the NRC Report: Turbine startup is done with 15 bar and synced
        // to grid on 50 bar. The min pressure value which also triggers turbine
        // trip is therefore set to 12 bar.
        am = new ValueAlarmMonitor();
        am.setName("Drum1Pressure");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return mainSteamDrumNode[0].getEffort() / 100000 - 1.0;
            }
        });
        am.defineAlarm(74.0, AlarmState.MAX2);
        am.defineAlarm(72.0, AlarmState.MAX1);
        am.defineAlarm(70.0, AlarmState.HIGH2);
        am.defineAlarm(68.0, AlarmState.HIGH1);
        am.defineAlarm(60.0, AlarmState.LOW1);
        am.defineAlarm(50.0, AlarmState.LOW2);
        am.defineAlarm(8.0, AlarmState.MIN1);
        am.addAlarmAction(new AlarmAction(AlarmState.MIN1) {
            @Override
            public void run() {
                turbine.triggerTurbineTrip("Drum1Pressure",
                        AlarmState.MIN1);
            }
        });
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                core.triggerAutoShutdown("Drum1Pressure",
                        AlarmState.MAX1);
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("Drum2Pressure");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return mainSteamDrumNode[1].getEffort() / 100000 - 1.0;
            }
        });
        am.defineAlarm(74.0, AlarmState.MAX2);
        am.defineAlarm(72.0, AlarmState.MAX1);
        am.defineAlarm(70.0, AlarmState.HIGH2);
        am.defineAlarm(68.0, AlarmState.HIGH1);
        am.defineAlarm(60.0, AlarmState.LOW1);
        am.defineAlarm(50.0, AlarmState.LOW2);
        am.defineAlarm(8.0, AlarmState.MIN1);
        am.addAlarmAction(new AlarmAction(AlarmState.MIN1) {
            @Override
            public void run() {
                turbine.triggerTurbineTrip("Drum2Pressure",
                        AlarmState.MIN1);
            }
        });
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                core.triggerAutoShutdown("Drum2Pressure",
                        AlarmState.MAX1);
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("DrumPressureDiff");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return Math.abs(mainSteamDrumNode[1].getEffort()
                        - mainSteamDrumNode[0].getEffort()) / 100000;
            }
        });
        am.defineAlarm(8.0, AlarmState.MAX1);
        am.defineAlarm(6.0, AlarmState.HIGH2);
        am.defineAlarm(4.0, AlarmState.HIGH1);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                // Close all valves from blowdown system that are connected to 
                // the drums to prevent reverse flow.
                for (int idx = 0; idx < 2; idx++) {
                    blowdownValveFromDrum[idx].operateCloseValve();
                    blowdownReturnValve[idx].operateCloseValve();
                    blowdownValveFromLoop[idx].operateCloseValve();
                }
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        /*
        am = new ValueAlarmMonitor();
        am.setName("Loop1Flow");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return Math.abs(loopChannelFlowResistance[0].getFlow());
            }
        });
        am.defineAlarm(6300.0, AlarmState.HIGH2); // 4 pumps non-trimmed
        am.defineAlarm(5800.0, AlarmState.HIGH1); // 3 pumps non-trimmed
        am.defineAlarm(4500.0, AlarmState.LOW1);
        am.defineAlarm(3000.0, AlarmState.LOW2);
        am.defineAlarm(2000.0, AlarmState.MIN1);
        am.defineAlarm(50.0, AlarmState.MIN2);
        am.addAlarmAction(new AlarmAction(AlarmState.MIN1) {
            @Override
            public void run() {
                core.triggerAutoShutdown("Loop1Flow",
                        AlarmState.MIN1);
            }
        });
        // We need both alarms as the initial state can already be min2 and
        // min1 would be skipped that way.
        am.addAlarmAction(new AlarmAction(AlarmState.MIN2) {
            @Override
            public void run() {
                core.triggerAutoShutdown("Loop1Flow",
                        AlarmState.MIN1);
                // Todo: Min2 trigger eccs system operation?
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("Loop2Flow");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return Math.abs(loopChannelFlowResistance[1].getFlow());
            }
        });
        am.defineAlarm(6300.0, AlarmState.HIGH2); // 4 pumps non-trimmed
        am.defineAlarm(5800.0, AlarmState.HIGH1); // 3 pumps non-trimmed
        am.defineAlarm(4500.0, AlarmState.LOW1);
        am.defineAlarm(3000.0, AlarmState.LOW2);
        am.defineAlarm(2000.0, AlarmState.MIN1);
        am.defineAlarm(50.0, AlarmState.MIN2);
        am.addAlarmAction(new AlarmAction(AlarmState.MIN1) {
            @Override
            public void run() {
                core.triggerAutoShutdown("Loop2Flow",
                        AlarmState.MIN1);
            }
        });
        // We need both alarms as the initial state can already be min2 and
        // min1 would be skipped that way.
        am.addAlarmAction(new AlarmAction(AlarmState.MIN2) {
            @Override
            public void run() {
                core.triggerAutoShutdown("Loop2Flow",
                        AlarmState.MIN1);
                // Todo: Min2 trigger eccs system operation
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);
        */

        // MCP Pump cavitation: This uses an aritifial value.
        am = new ValueAlarmMonitor();
        am.setName("MCP11Cavitation");
        am.addInputProvider(() -> mcpCavitaionState[0][0].getOutput());
        am.defineAlarm(40.0, AlarmState.MAX1);
        am.defineAlarm(10.0, AlarmState.HIGH2);
        am.defineAlarm(2.0, AlarmState.HIGH1);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                // set the output to max so the MAX1 error will stay for
                // some more seconds.
                mcpCavitaionState[0][0].forceOutputValue(100);
                loopMcpAssembly[0][0].operateStopPump();
                loopMcpAssembly[0][0].operateCloseDischargeValve();
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);
        am = new ValueAlarmMonitor();
        am.setName("MCP12Cavitation");
        am.addInputProvider(() -> mcpCavitaionState[0][1].getOutput());
        am.defineAlarm(95.0, AlarmState.MAX1);
        am.defineAlarm(20.0, AlarmState.HIGH2);
        am.defineAlarm(5.0, AlarmState.HIGH1);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                mcpCavitaionState[0][1].forceOutputValue(100);
                loopMcpAssembly[0][1].operateStopPump();
                loopMcpAssembly[0][1].operateCloseDischargeValve();
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);
        am = new ValueAlarmMonitor();
        am.setName("MCP13Cavitation");
        am.addInputProvider(() -> mcpCavitaionState[0][2].getOutput());
        am.defineAlarm(95.0, AlarmState.MAX1);
        am.defineAlarm(20.0, AlarmState.HIGH2);
        am.defineAlarm(5.0, AlarmState.HIGH1);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                mcpCavitaionState[0][2].forceOutputValue(100);
                loopMcpAssembly[0][2].operateStopPump();
                loopMcpAssembly[0][2].operateCloseDischargeValve();
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);
        am = new ValueAlarmMonitor();
        am.setName("MCP14Cavitation");
        am.addInputProvider(() -> mcpCavitaionState[0][3].getOutput());
        am.defineAlarm(95.0, AlarmState.MAX1);
        am.defineAlarm(20.0, AlarmState.HIGH2);
        am.defineAlarm(5.0, AlarmState.HIGH1);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                mcpCavitaionState[0][3].forceOutputValue(100);
                loopMcpAssembly[0][3].operateStopPump();
                loopMcpAssembly[0][3].operateCloseDischargeValve();
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);
        am = new ValueAlarmMonitor();
        am.setName("MCP21Cavitation");
        am.addInputProvider(() -> mcpCavitaionState[1][0].getOutput());
        am.defineAlarm(95.0, AlarmState.MAX1);
        am.defineAlarm(20.0, AlarmState.HIGH2);
        am.defineAlarm(5.0, AlarmState.HIGH1);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                mcpCavitaionState[1][0].forceOutputValue(100);
                loopMcpAssembly[1][0].operateStopPump();
                loopMcpAssembly[1][0].operateCloseDischargeValve();
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);
        am = new ValueAlarmMonitor();
        am.setName("MCP22Cavitation");
        am.addInputProvider(() -> mcpCavitaionState[1][1].getOutput());
        am.defineAlarm(95.0, AlarmState.MAX1);
        am.defineAlarm(20.0, AlarmState.HIGH2);
        am.defineAlarm(5.0, AlarmState.HIGH1);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                mcpCavitaionState[1][1].forceOutputValue(100);
                loopMcpAssembly[1][1].operateStopPump();
                loopMcpAssembly[1][1].operateCloseDischargeValve();
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);
        am = new ValueAlarmMonitor();
        am.setName("MCP23Cavitation");
        am.addInputProvider(() -> mcpCavitaionState[1][2].getOutput());
        am.defineAlarm(95.0, AlarmState.MAX1);
        am.defineAlarm(20.0, AlarmState.HIGH2);
        am.defineAlarm(5.0, AlarmState.HIGH1);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                mcpCavitaionState[1][2].forceOutputValue(100);
                loopMcpAssembly[1][2].operateStopPump();
                loopMcpAssembly[1][2].operateCloseDischargeValve();
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);
        am = new ValueAlarmMonitor();
        am.setName("MCP24Cavitation");
        am.addInputProvider(() -> mcpCavitaionState[1][3].getOutput());
        am.defineAlarm(95.0, AlarmState.MAX1);
        am.defineAlarm(20.0, AlarmState.HIGH2);
        am.defineAlarm(5.0, AlarmState.HIGH1);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                mcpCavitaionState[1][3].forceOutputValue(100);
                loopMcpAssembly[1][3].operateStopPump();
                loopMcpAssembly[1][3].operateCloseDischargeValve();
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        // Booster pump cavitation, which uses the artificial state of
        // boosterCavitationState. The trip works like the one of the MCPs.
        for (int idx = 0; idx < 3; idx++) {
            final int pumpIndex = idx;
            am = new ValueAlarmMonitor();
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
                    // set the output to max so the MAX1 error will stay for
                    // some more seconds.
                    boosterCavitationState[pumpIndex].forceOutputValue(100);
                    condensationCondensatePump[pumpIndex].operateStopPump();
                    condensationCondensatePump[pumpIndex]
                            .operateCloseDischargeValve();
                }
            });
            am.registerAlarmManager(alarmManager);
            alarmUpdater.submit(am);
        }

        // This does not fire of any safety stuff but requires the operator to
        // correctly set the valves, for example, when taking water from the
        // MCP pressure header, no additional pump should be in place.
        am = new ValueAlarmMonitor();
        am.setName("TreatmentFlow");
        am.addInputProvider(() -> blowdownTreatment.getFlow());
        am.defineAlarm(155.0, AlarmState.HIGH2);
        am.defineAlarm(140.0, AlarmState.HIGH1);
        am.defineAlarm(65.0, AlarmState.LOW1);
        am.defineAlarm(50.0, AlarmState.LOW2);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("TreatmentTemperature");
        am.addInputProvider(() -> blowdownTreatment.getHeatHandler()
                .getTemperature() - 273.15);
        am.defineAlarm(60.0, AlarmState.HIGH2);
        am.defineAlarm(40.0, AlarmState.HIGH1);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("AftercoolerTemperature");
        am.addInputProvider(()
                -> ((HeatNode) blowdownCooldown.getSecondarySide()
                        .getNode(0)).getTemperature() - 273.15);
        am.defineAlarm(95.0, AlarmState.MAX1);
        am.defineAlarm(82.5, AlarmState.HIGH2);
        am.defineAlarm(75.0, AlarmState.HIGH1);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                // Close inlet valves on max temp, but no safe logic to 
                // keep them shut will be used.
                for (int idx = 0; idx < 2; idx++) {
                    blowdownValveFromDrum[idx].operateCloseValve();
                    blowdownValveFromLoop[idx].operateCloseValve();
                }
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("DA1Level");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return deaerator[0].getFillHeight() * 100;
            }
        });
        am.defineAlarm(220.0, AlarmState.MAX2);
        am.defineAlarm(210.0, AlarmState.MAX1);
        am.defineAlarm(180.0, AlarmState.HIGH2);
        am.defineAlarm(160.0, AlarmState.HIGH1);
        am.defineAlarm(60.0, AlarmState.LOW1);
        am.defineAlarm(40.0, AlarmState.LOW2);
        am.defineAlarm(20.0, AlarmState.MIN1);
        am.defineAlarm(10.0, AlarmState.MIN2);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                deaeratorSteamFromMain[0].operateCloseValve();
                deaeratorSteamFromMain[1].operateCloseValve();
                deaeratorSteamInRegValve[0].getController().setManualMode(true);
                deaeratorSteamInRegValve[0].operateCloseValve();
            }
        });
        am.addAlarmAction(new AlarmAction(AlarmState.MAX2) {
            @Override
            public void run() {
                condensationValveToDA[0].getController().setManualMode(true);
                condensationValveToDA[0].operateCloseValve();
            }
        });
        am.addAlarmAction(new AlarmAction(AlarmState.MIN1) {
            @Override
            public void run() {
                deaeratorDrain[0].operateCloseValve();
            }
        });
        am.addAlarmAction(new AlarmAction(AlarmState.MIN2) {
            @Override
            public void run() {
                for (int jdx = 0; jdx < 2; jdx++) {
                    feedwaterPump[0][jdx].operateStopPump();
                    feedwaterPump[0][jdx].operateCloseSuctionValve();
                }
                // shut down feed pump 3 if it is currently open to this side.
                if (feedwaterSparePumpInValve[0].getOpening() > 1.0) {
                    feedwaterSparePumpInValve[0].operateCloseValve();
                    feedwaterPump3.operateCloseSuctionValve();
                    feedwaterPump3.operateStopPump();
                }
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("DA2Level");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return deaerator[1].getFillHeight() * 100;
            }
        });
        am.defineAlarm(220.0, AlarmState.MAX2);
        am.defineAlarm(210.0, AlarmState.MAX1);
        am.defineAlarm(180.0, AlarmState.HIGH2);
        am.defineAlarm(160.0, AlarmState.HIGH1);
        am.defineAlarm(60.0, AlarmState.LOW1);
        am.defineAlarm(40.0, AlarmState.LOW2);
        am.defineAlarm(20.0, AlarmState.MIN1);
        am.defineAlarm(10.0, AlarmState.MIN2);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                deaeratorSteamFromMain[0].operateCloseValve();
                deaeratorSteamFromMain[1].operateCloseValve();
                deaeratorSteamInRegValve[1].getController().setManualMode(true);
                deaeratorSteamInRegValve[1].operateCloseValve();
            }
        });
        am.addAlarmAction(new AlarmAction(AlarmState.MAX2) {
            @Override
            public void run() {
                condensationValveToDA[1].getController().setManualMode(true);
                condensationValveToDA[1].operateCloseValve();
            }
        });
        am.addAlarmAction(new AlarmAction(AlarmState.MIN1) {
            @Override
            public void run() {
                deaeratorDrain[1].operateCloseValve();
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("DA1Temperature");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return deaerator[0].getTemperature() - 273.15;
            }
        });
        am.defineAlarm(180.0, AlarmState.MAX1);
        am.defineAlarm(175.0, AlarmState.HIGH2);
        am.defineAlarm(170.0, AlarmState.HIGH1);
        am.defineAlarm(130.0, AlarmState.LOW1);
        am.defineAlarm(110.0, AlarmState.LOW2);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                deaeratorSteamInRegValve[0].getController().setManualMode(true);
                deaeratorSteamInRegValve[0].operateCloseValve();
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("DA2Temperature");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return deaerator[1].getTemperature() - 273.15;
            }
        });
        am.defineAlarm(180.0, AlarmState.MAX1);
        am.defineAlarm(175.0, AlarmState.HIGH2);
        am.defineAlarm(170.0, AlarmState.HIGH1);
        am.defineAlarm(130.0, AlarmState.LOW1);
        am.defineAlarm(110.0, AlarmState.LOW2);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                deaeratorSteamInRegValve[1].getController().setManualMode(true);
                deaeratorSteamInRegValve[1].operateCloseValve();
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("Feed1Pressure");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return feedwaterPumpCollectorNodes[0]
                        .getEffort() * 1e-5; // Pa to bar
            }
        });
        am.defineAlarm(70.0, AlarmState.LOW1);
        am.defineAlarm(60.0, AlarmState.LOW2);
        am.defineAlarm(50.0, AlarmState.MIN1);
        am.addAlarmAction(new AlarmAction(AlarmState.MIN1) {
            @Override
            public void run() {
                core.triggerAutoShutdown("Feed1Pressure",
                        AlarmState.MIN1);
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("Feed2Pressure");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return feedwaterPumpCollectorNodes[1]
                        .getEffort() * 1e-5; // Pa to bar
            }
        });
        am.defineAlarm(70.0, AlarmState.LOW1);
        am.defineAlarm(60.0, AlarmState.LOW2);
        am.defineAlarm(50.0, AlarmState.MIN1);
        am.addAlarmAction(new AlarmAction(AlarmState.MIN1) {
            @Override
            public void run() {
                core.triggerAutoShutdown("Feed2Pressure",
                        AlarmState.MIN1);
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("AuxCond1Level");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return auxCondensers[0].getPrimarySideReservoir()
                        .getFillHeight() * 100;
            }
        });
        am.defineAlarm(300.0, AlarmState.MAX1);
        am.defineAlarm(200.0, AlarmState.HIGH2);
        am.defineAlarm(120.0, AlarmState.HIGH1);
        am.defineAlarm(60.0, AlarmState.LOW1);
        am.defineAlarm(40.0, AlarmState.LOW2);
        am.defineAlarm(5.0, AlarmState.MIN1);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("AuxCond2Level");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return auxCondensers[1].getPrimarySideReservoir()
                        .getFillHeight() * 100;
            }
        });
        am.defineAlarm(300.0, AlarmState.MAX1);
        am.defineAlarm(200.0, AlarmState.HIGH2);
        am.defineAlarm(120.0, AlarmState.HIGH1);
        am.defineAlarm(60.0, AlarmState.LOW1);
        am.defineAlarm(40.0, AlarmState.LOW2);
        am.defineAlarm(5.0, AlarmState.MIN1);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("AuxCond1Temp");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return auxCondensers[0]
                        .getPrimarySideReservoir().getTemperature() - 273.15;
            }
        });
        am.defineAlarm(90.0, AlarmState.MAX1);
        am.defineAlarm(65.0, AlarmState.HIGH2);
        am.defineAlarm(55.0, AlarmState.HIGH1);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("AuxCond2Temp");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return auxCondensers[1]
                        .getPrimarySideReservoir().getTemperature() - 273.15;
            }
        });
        am.defineAlarm(90.0, AlarmState.MAX1);
        am.defineAlarm(65.0, AlarmState.HIGH2);
        am.defineAlarm(55.0, AlarmState.HIGH1);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("AuxCond1SteamFlow");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return auxCondSteamValve[0].getValveElement().getFlow();

            }
        });
        am.defineAlarm(40.0, AlarmState.HIGH1);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("AuxCond2SteamFlow");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return auxCondSteamValve[1].getValveElement().getFlow();

            }
        });
        am.defineAlarm(40.0, AlarmState.HIGH1);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("CondenserVacuum");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                // Condenser Vacuum is a value between 0 and 1e5 with 0 beeing
                // ambient and 1e5 beeing a perfect vacuum.
                return Math.min( // unnecessary, but look at both
                        1e5 - hotwell.getPrimarySideReservoir().getEffort(),
                        1e5 - condenserVacuum.getOutput());
            }
        });
        am.defineAlarm(9e4, AlarmState.LOW1);
        am.defineAlarm(7e4, AlarmState.LOW2);
        am.defineAlarm(5e4, AlarmState.MIN1);
        am.addAlarmAction(new AlarmAction(AlarmState.MIN1) {
            @Override
            public void run() {
                turbine.triggerTurbineTrip("CondenserVacuum",
                        AlarmState.MIN1);
            }
        });

        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        // Main cooling water through the condenser in t/s. One main coolant pump
        // delivers 33.7, two 55.6, three 71.2 and four 82.6 t/s, so two or
        // three pumps are the desired state, a single pump is sufficient but
        // reported as low, and four pumps deliver more than necessary.
        am = new ValueAlarmMonitor();
        am.setName("CondenserCoolantFlow");
        am.addInputProvider(() -> condenserCoolantCollector.getFlow() * 1e-3);
        am.defineAlarm(80.0, AlarmState.HIGH1);
        am.defineAlarm(45.0, AlarmState.LOW1);
        am.defineAlarm(25.0, AlarmState.MIN1);
        am.addAlarmAction(new AlarmAction(AlarmState.MIN1) {
            @Override
            public void run() {
                core.triggerAutoShutdown("CondenserCoolantFlow",
                        AlarmState.MIN1);
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("CondensatePumpPressure");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return condensationPumpOut.getEffort() * 1e-5; // Pa to bar
            }
        });
        am.defineAlarm(5.0, AlarmState.LOW1);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("CondensatePumpPressure");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return preheater[0].getHeatNode(
                        PhasedCondenserNoMass.SECONDARY_IN)
                        .getEffort() * 1e-5; // Pa-bar
            }
        });
        am.defineAlarm(5.0, AlarmState.LOW1);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("StartupEjector1Flow");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return ejectorStartup[0].getValveElement().getFlow();
            }
        });
        am.defineAlarm(1.2, AlarmState.HIGH1);
        am.defineAlarm(1.5, AlarmState.HIGH2);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("StartupEjector2Flow");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return ejectorStartup[1].getValveElement().getFlow();
            }
        });
        am.defineAlarm(1.2, AlarmState.HIGH1);
        am.defineAlarm(1.5, AlarmState.HIGH2);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("HotwellLevel");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return hotwell.getPrimarySideReservoir().getFillHeight() * 100;
            }
        });
        am.defineAlarm(100.0, AlarmState.MAX1);
        am.defineAlarm(80.0, AlarmState.HIGH1);
        am.defineAlarm(15.0, AlarmState.LOW1);
        am.defineAlarm(10.0, AlarmState.LOW2);
        am.defineAlarm(5.0, AlarmState.MIN1);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                core.triggerAutoShutdown("HotwellLevel",
                        AlarmState.MAX1);
                turbine.triggerTurbineTrip("HotwellLevel",
                        AlarmState.MAX1);
            }
        });
        am.addAlarmAction(new AlarmAction(AlarmState.MIN1) {
            @Override
            public void run() {
                core.triggerAutoShutdown("HotwellLevel",
                        AlarmState.MIN1);
                turbine.triggerTurbineTrip("HotwellLevel",
                        AlarmState.MIN1);
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("Preheater1Level");
        // Note that preheater condensate has a base level of 70 cm which is 
        // used as "0 cm", so negative values are possible without simulation
        // crash.
        am.addInputProvider(() -> preheater[0].getPrimarySideReservoir()
                .getFillHeight() * 100 - 70);
        am.defineAlarm(150.0, AlarmState.MAX1);
        am.defineAlarm(120.0, AlarmState.HIGH2);
        am.defineAlarm(100.0, AlarmState.HIGH1);
        am.defineAlarm(20.0, AlarmState.LOW1);
        am.defineAlarm(15.0, AlarmState.LOW2);
        am.defineAlarm(10.0, AlarmState.MIN1);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("Preheater2Level");
        am.addInputProvider(() -> preheater[1].getPrimarySideReservoir()
                .getFillHeight() * 100 - 70);
        am.defineAlarm(150.0, AlarmState.MAX1);
        am.defineAlarm(120.0, AlarmState.HIGH2);
        am.defineAlarm(100.0, AlarmState.HIGH1);
        am.defineAlarm(20.0, AlarmState.LOW1);
        am.defineAlarm(15.0, AlarmState.LOW2);
        am.defineAlarm(10.0, AlarmState.MIN1);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("Preheater3Level");
        am.addInputProvider(() -> preheater[2].getPrimarySideReservoir()
                .getFillHeight() * 100 - 70);
        am.defineAlarm(150.0, AlarmState.MAX1);
        am.defineAlarm(120.0, AlarmState.HIGH2);
        am.defineAlarm(100.0, AlarmState.HIGH1);
        am.defineAlarm(20.0, AlarmState.LOW1);
        am.defineAlarm(15.0, AlarmState.LOW2);
        am.defineAlarm(10.0, AlarmState.MIN1);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        // Conductivity of the water. These alarms only inform the operator and
        // trigger nothing. The limits of the feedwater and of the drum water
        // that are used for HIGH2 are the operating limits of the plant.
        for (int idx = 0; idx < 2; idx++) {
            PhasedClosedSteamedReservoir drum = loopSteamDrum[idx];
            am = new ValueAlarmMonitor();
            am.setName("Drum" + (idx + 1) + "Conductivity");
            am.addInputProvider(() -> WaterChemistry.getConductivity(drum));
            am.defineAlarm(1.0, AlarmState.HIGH2);
            am.defineAlarm(0.5, AlarmState.HIGH1);
            am.registerAlarmManager(alarmManager);
            alarmUpdater.submit(am);

            PhasedClosedSteamedReservoir da = deaerator[idx];
            am = new ValueAlarmMonitor();
            am.setName("DA" + (idx + 1) + "Conductivity");
            am.addInputProvider(() -> WaterChemistry.getConductivity(da));
            am.defineAlarm(0.1, AlarmState.HIGH2);
            am.defineAlarm(0.08, AlarmState.HIGH1);
            am.registerAlarmManager(alarmManager);
            alarmUpdater.submit(am);
        }

        am = new ValueAlarmMonitor();
        am.setName("HotwellConductivity");
        am.addInputProvider(() -> WaterChemistry.getConductivity(
                hotwell.getPrimarySideReservoir()));
        am.defineAlarm(1.0, AlarmState.HIGH2);
        am.defineAlarm(0.3, AlarmState.HIGH1);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        for (int idx = 0; idx < 2; idx++) {
            CondensatePolisher polisher = condensatePolisher[idx];
            am = new ValueAlarmMonitor();
            am.setName("Polisher" + (idx + 1) + "Conductivity");
            am.addInputProvider(() -> polisher.getConductivity());
            am.defineAlarm(0.115, AlarmState.HIGH2);
            am.defineAlarm(0.1, AlarmState.HIGH1);
            am.registerAlarmManager(alarmManager);
            alarmUpdater.submit(am);
        }

        // Temperatures after Preheaters and ejectors, those will not have any
        // actions, just some alarm values to point out that something is not
        // in the desired range.
        am = new ValueAlarmMonitor();
        am.setName("MainEjectorCondensateTemp");
        am.addInputProvider(()
                -> ejectorMainFlowOutNode.getTemperature() - 273.15);
        // Design temperature is 32 °C here
        am.defineAlarm(44.0, AlarmState.HIGH1);
        am.defineAlarm(52.0, AlarmState.HIGH2);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("Preheater1OutTemp");
        am.addInputProvider(()
                -> preheaterPiping[0].getHeatHandler().getTemperature() - 273.15);
        // Design temperature is 65 °C here
        am.defineAlarm(40.0, AlarmState.LOW1);
        am.defineAlarm(73.0, AlarmState.HIGH1);
        am.defineAlarm(83.0, AlarmState.HIGH2);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("Preheater2OutTemp");
        am.addInputProvider(()
                -> preheaterPiping[1].getHeatHandler().getTemperature() - 273.15);
        // Design temperature is 110 °C here
        am.defineAlarm(80.0, AlarmState.LOW1);
        am.defineAlarm(118.0, AlarmState.HIGH1);
        am.defineAlarm(128.0, AlarmState.HIGH2);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("Preheater3OutTemp");
        am.addInputProvider(()
                -> preheaterPiping[2].getHeatHandler().getTemperature() - 273.15);
        // Design temperature is 155 °C here
        am.defineAlarm(125.0, AlarmState.LOW1);
        am.defineAlarm(163.0, AlarmState.HIGH1);
        am.defineAlarm(173.0, AlarmState.HIGH2);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        // Condensate of the heating steam in the preheaters. It is about 41, 66
        // and 105 °C at full load.
        double[] preheaterCondensateLimit = {55.0, 75.0, 115.0};
        for (int idx = 0; idx < 3; idx++) {
            PhasedCondenserNoMass condenser = preheater[idx];
            am = new ValueAlarmMonitor();
            am.setName("Preheater" + (idx + 1) + "CondensateTemp");
            am.addInputProvider(() -> condenser.getPrimarySideReservoir()
                    .getTemperature() - 273.15);
            am.defineAlarm(preheaterCondensateLimit[idx], AlarmState.HIGH1);
            am.registerAlarmManager(alarmManager);
            alarmUpdater.submit(am);
        }

        am = new ValueAlarmMonitor();
        am.setName("ReheaterCondensateTemp");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return turbineReheater.getPrimarySideReservoir()
                        .getTemperature() - 273.15;
            }
        });
        am.defineAlarm(180.0, AlarmState.MAX1);
        am.defineAlarm(160.0, AlarmState.HIGH2);
        am.defineAlarm(150.0, AlarmState.HIGH1);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                turbine.triggerTurbineTrip("ReheaterCondensateTemp",
                        AlarmState.MAX1);
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        am = new ValueAlarmMonitor();
        am.setName("ReheaterCondensateLevel");
        am.addInputProvider(new DoubleSupplier() {
            @Override
            public double getAsDouble() {
                return turbineReheater.getPrimarySideReservoir()
                        .getFillHeight() * 100;
            }
        });
        am.defineAlarm(180.0, AlarmState.MAX1);
        am.defineAlarm(140.0, AlarmState.HIGH2);
        am.defineAlarm(120.0, AlarmState.HIGH1);
        am.defineAlarm(50.0, AlarmState.LOW1);
        am.defineAlarm(45.0, AlarmState.LOW2);
        am.defineAlarm(30.0, AlarmState.MIN1);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        // Steam that enters the low pressure turbine behind the reheater. The
        // default setpoint of the reheater is 263 °C.
        am = new ValueAlarmMonitor();
        am.setName("TurbineLPInTemp");
        am.addInputProvider(()
                -> turbineLowPressureInMass.getTemperature() - 273.15);
        am.defineAlarm(280.0, AlarmState.MAX1);
        am.defineAlarm(270.0, AlarmState.HIGH2);
        am.defineAlarm(265.0, AlarmState.HIGH1);
        am.addAlarmAction(new AlarmAction(AlarmState.MAX1) {
            @Override
            public void run() {
                turbine.triggerTurbineTrip("TurbineLPInTemp",
                        AlarmState.MAX1);
            }
        });
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);

        // Control valves that are almost fully open on automatic, so that their
        // controller has no more reserve to increase the flow.
        for (int idx = 0; idx < 2; idx++) {
            addValvePositionAlarm("StartupFeed" + (idx + 1) + "ValvePos",
                    feedwaterFlowRegulationValve[idx][0],
                    feedwaterFlowRegulationValve[idx][0].getController());
            for (int jdx = 1; jdx < 3; jdx++) {
                addValvePositionAlarm(
                        "MainFeed" + (idx + 1) + jdx + "ValvePos",
                        feedwaterFlowRegulationValve[idx][jdx],
                        feedwaterFlowRegulationValve[idx][jdx]
                                .getController());
            }
            addValvePositionAlarm("Condensate" + (idx + 1) + "ToDAValvePos",
                    condensationValveToDA[idx],
                    condensationValveToDA[idx].getController());
            addValvePositionAlarm("Turbine" + (idx + 1) + "MainValvePos",
                    turbineMainSteamValve[idx],
                    turbineMainSteamValve[idx].getController());
            addValvePositionAlarm("Turbine" + (idx + 1) + "StartupValvePos",
                    turbineStartupSteamValve[idx],
                    turbineStartupSteamValve[idx].getController());
            addValvePositionAlarm("Turbine" + (idx + 1) + "ReheaterValvePos",
                    turbineReheaterSteamValve[idx],
                    turbineReheaterSteamValve[idx].getController());
        }

        // Pressure of the ECCS vessels as it is displayed on the ECCS panel.
        for (int idx = 0; idx < 2; idx++) {
            HeatClosedFluidTank vessel = eccsPressureVessel[idx];
            am = new ValueAlarmMonitor();
            am.setName("ECCS" + (idx + 1) + "PVPressure");
            am.addInputProvider(() -> vessel.getEffort() / 100000 - 1.0);
            am.defineAlarm(70.0, AlarmState.LOW1);
            am.registerAlarmManager(alarmManager);
            alarmUpdater.submit(am);
        }

        // Pressure relieve valves will fire an alarm if they are open, just to
        // make the situation become more dramatic. Those alarms can be fired 
        // by the valves themselfes.
        pressureReliefValveToPool[0].initSafeOpenAlarmMessage(
                "PRV1toPool", alarmManager);
        pressureReliefValveToPool[1].initSafeOpenAlarmMessage(
                "PRV2toPool", alarmManager);
        pressureReliefValveToEnvironment[0].initSafeOpenAlarmMessage(
                "PRV1toEnvironment", alarmManager);
        pressureReliefValveToEnvironment[1].initSafeOpenAlarmMessage(
                "PRV2toEnvironment", alarmManager);

        // Temperature alarms of all pumps, whose upper limit also trips the
        // pump. The limits have to lie above the highest operating temperature
        // of the pumped water, because the pump housing is about 5 K warmer
        // than the water at nominal flow and even warmer at low flow, so the
        // pumps are grouped by the temperature of the water they pump.
        // Cold group: Condensate storage, cooling water and condensate from
        // the hotwell with up to about 50 °C.
        List<AbstractThermalPump> coldPumps = new ArrayList<>();
        coldPumps.addAll(List.of(makeupPumps));
        coldPumps.add(eccsPvFillPump);
        coldPumps.add(coolantAuxPump);
        coldPumps.addAll(List.of(coolantMainPumps));
        coldPumps.addAll(List.of(condensationHotwellPump));
        coldPumps.addAll(List.of(condensationCondensatePump));
        for (AbstractThermalPump pump : coldPumps) {
            pump.setTemperatureAlarmLimits(80.0, 95.0, 110.0);
            pump.registerAlarm(alarmManager, alarmUpdater);
        }
        // Warm group: Condensate of the auxiliary condensers and water of the
        // bubbler pool with up to about 100 °C.
        List<AbstractThermalPump> warmPumps = new ArrayList<>();
        warmPumps.addAll(List.of(auxCondPumps));
        warmPumps.addAll(List.of(bubblerSprinklerPump));
        for (AbstractThermalPump pump : warmPumps) {
            pump.setTemperatureAlarmLimits(120.0, 135.0, 150.0);
            pump.registerAlarm(alarmManager, alarmUpdater);
        }
        // Feedwater group: Water from the deaerators, whose MAX1 alarm is at
        // 180 °C.
        List<AbstractThermalPump> feedwaterPumps = new ArrayList<>();
        for (ThermalHeatFluidPump[] pumps : feedwaterPump) {
            feedwaterPumps.addAll(List.of(pumps));
        }
        feedwaterPumps.add(feedwaterPump3);
        for (AbstractThermalPump pump : feedwaterPumps) {
            pump.setTemperatureAlarmLimits(195.0, 210.0, 225.0);
            pump.registerAlarm(alarmManager, alarmUpdater);
        }
        // Loop group: Water from the steam drums, which has a saturation
        // temperature of about 289 °C at the MAX2 drum pressure of 74 bar.
        List<AbstractThermalPump> loopPumps = new ArrayList<>();
        for (ThermalHeatFluidPump[] pumps : loopMcpAssembly) {
            loopPumps.addAll(List.of(pumps));
        }
        loopPumps.addAll(List.of(blowdownCooldownPumps));
        for (AbstractThermalPump pump : loopPumps) {
            pump.setTemperatureAlarmLimits(305.0, 315.0, 325.0);
            pump.registerAlarm(alarmManager, alarmUpdater);
        }

        // </editor-fold>
        // <editor-fold defaultstate="collapsed" desc="Safety">
        // Safety is used as an industry term here without actually beeing safe 
        // at all. This feature is used to ensure some parts do some automatic 
        // actions that override all user input, either it is to protect some 
        // of the plants part or to ensure the simulation model will not get 
        // to a state where the simulation would crash due to illegal conditions
        // that can no further be simulated. 
        // *
        makeupFillValve.addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive("ColdCondensateLevel",
                        AlarmState.MAX1));
        makeupDrainValve.addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive("ColdCondensateLevel",
                        AlarmState.MIN1));
        for (int idx = 0; idx < 2; idx++) {
            makeupPumps[idx].addSafeOffProvider(()
                    -> !alarmManager.isAlarmActive(
                            "ColdCondensateLevel", AlarmState.MIN1));
        }
        // Steam Drum Level must be above MIN2 for MCPs to run.
        for (int jdx = 0; jdx < 4; jdx++) {
            loopMcpAssembly[0][jdx].addSafeOffProvider(()
                    -> !alarmManager.isAlarmActive(
                            "Drum1Level", AlarmState.MIN2));
        }
        for (int jdx = 0; jdx < 4; jdx++) {
            loopMcpAssembly[1][jdx].addSafeOffProvider(()
                    -> !alarmManager.isAlarmActive(
                            "Drum2Level", AlarmState.MIN2));
        }
        // Do not allow draining the Steam drum with the blowdown system
        blowdownValveFromDrum[0].addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive(
                        "Drum1Level", AlarmState.MIN1));
        blowdownValveFromDrum[1].addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive(
                        "Drum2Level", AlarmState.MIN1));
        blowdownValveFromLoop[0].addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive(
                        "Drum1Level", AlarmState.MIN1));
        blowdownValveFromLoop[1].addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive(
                        "Drum2Level", AlarmState.MIN1));
        blowdownReturnValve[0].addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive(
                        "Drum1Level", AlarmState.MIN2));
        blowdownReturnValve[1].addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive(
                        "Drum2Level", AlarmState.MIN2));

        // Close deaerator steam valves and revoke auto mode if flow goes in
        // wrong direction (can happen after scram and large pressure 
        // differences between DAs
        deaeratorSteamInRegValve[0].addSafeClosedProvider(()
                -> deaeratorSteamInRegValve[0].getValveElement()
                        .getFlow() >= -1.0);
        deaeratorSteamInRegValve[1].addSafeClosedProvider(()
                -> deaeratorSteamInRegValve[1].getValveElement()
                        .getFlow() >= -1.0);

        // Shut off feedwater pumps on low DA level
        for (int jdx = 0; jdx < 2; jdx++) {
            feedwaterPump[0][jdx].addSafeOffProvider(()
                    -> !alarmManager.isAlarmActive(
                            "DA1Level", AlarmState.MIN2));
        }
        for (int jdx = 0; jdx < 2; jdx++) {
            feedwaterPump[1][jdx].addSafeOffProvider(()
                    -> !alarmManager.isAlarmActive(
                            "DA2Level", AlarmState.MIN2));
        }
        // Both suction valves of the spare pump connect the two deaerators
        // with each other, which pushes water from one deaerator into the
        // other if their pressures differ.
        feedwaterSparePumpInValve[0].addSafeClosedProvider(()
                -> isSparePumpInValveSafeToOpen(0));
        feedwaterSparePumpInValve[1].addSafeClosedProvider(()
                -> isSparePumpInValveSafeToOpen(1));

        // Prevent backflow to feedwater pumps on SCRAM if pressure builds up,
        // this is very uncommon but for simulation of catastrophic events we 
        // must prevent backflow to DA with this.
        // 1 Startup Valves: [Loop][0]
        feedwaterShutoffValve[0][0].addSafeClosedProvider(()
                -> (feedwaterPumpCollectorNodes[0].getEffort()
                > loopFeedwaterIn[0].getEffort()
                && feedwaterShutoffValve[0][0].getValveElement()
                        .getFlow() > -1.0));
        feedwaterShutoffValve[1][0].addSafeClosedProvider(()
                -> (feedwaterPumpCollectorNodes[1].getEffort()
                > loopFeedwaterIn[1].getEffort()
                && feedwaterShutoffValve[1][0].getValveElement()
                        .getFlow() > -1.0));
        // 2 Main Valves: [Loop][1] and [Loop][2]
        feedwaterShutoffValve[0][1].addSafeClosedProvider(()
                -> (feedwaterPumpCollectorNodes[0].getEffort()
                > loopFeedwaterIn[0].getEffort()
                && feedwaterShutoffValve[0][1].getValveElement()
                        .getFlow() > -1.0));
        feedwaterShutoffValve[0][2].addSafeClosedProvider(()
                -> (feedwaterPumpCollectorNodes[0].getEffort()
                > loopFeedwaterIn[0].getEffort()
                && feedwaterShutoffValve[0][2].getValveElement()
                        .getFlow() > -1.0));
        feedwaterShutoffValve[1][1].addSafeClosedProvider(()
                -> (feedwaterPumpCollectorNodes[1].getEffort()
                > loopFeedwaterIn[1].getEffort()
                && feedwaterShutoffValve[1][1].getValveElement()
                        .getFlow() > -1.0));
        feedwaterShutoffValve[1][2].addSafeClosedProvider(()
                -> (feedwaterPumpCollectorNodes[1].getEffort()
                > loopFeedwaterIn[1].getEffort()
                && feedwaterShutoffValve[1][2].getValveElement()
                        .getFlow() > -1.0));

        // Close Aux Condensers Drain Valve on low level
        auxCondCondensateValve[0].addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive(
                        "AuxCond1Level", AlarmState.MIN1)
        );
        auxCondCondensateValve[1].addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive(
                        "AuxCond2Level", AlarmState.MIN1)
        );

        // close aux condenser steam valves on high level or high temperature
        auxCondSteamValve[0].addSafeClosedProvider(()
                -> !(alarmManager.isAlarmActive(
                        "AuxCond1Level", AlarmState.MAX1)
                || alarmManager.isAlarmActive(
                        "AuxCond1Temp", AlarmState.MAX1))
        );
        auxCondSteamValve[1].addSafeClosedProvider(()
                -> !(alarmManager.isAlarmActive(
                        "AuxCond2Level", AlarmState.MAX1)
                || alarmManager.isAlarmActive(
                        "AuxCond2Temp", AlarmState.MAX1))
        );
        // Make sure only one condensate flow path is available, so only
        // one valve can be opened at a time.
        auxCondValveToHotwell.addSafeClosedProvider(()
                -> auxCondValveToDrain.getOpening() < 1.0);
        auxCondValveToDrain.addSafeClosedProvider(()
                -> auxCondValveToHotwell.getOpening() < 1.0);

        // Nothing gets into condenser if no vacuum is available.
        for (int idx = 0; idx < 2; idx++) {
            mainSteamDump[idx].addSafeClosedProvider(()
                    -> !alarmManager.isAlarmActive(
                            "CondenserVacuum", AlarmState.MIN1));
        }

        // Hotwell
        hotwellDrainValve.addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive(
                        "HotwellLevel", AlarmState.MIN1));
        for (int idx = 0; idx < 3; idx++) {
            condensationHotwellPump[idx].addSafeOffProvider(()
                    -> !alarmManager.isAlarmActive(
                            "HotwellLevel", AlarmState.MIN1));
            condensationCondensatePump[idx].addSafeOffProvider(()
                    -> !alarmManager.isAlarmActive(
                            "HotwellLevel", AlarmState.MIN1));
        }

        ejectorMainCondensateValve[0].addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive(
                        "CondenserVacuum", AlarmState.MIN1));
        ejectorMainCondensateValve[1].addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive(
                        "CondenserVacuum", AlarmState.MIN1));
        ejectorMainCondensateValve[2].addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive(
                        "CondenserVacuum", AlarmState.MIN1));

        // Preheater condensate valves (steam valves are attached to the turbine 
        // taps so they will be considered later in code): This is a bit 
        // complicated as the pressure in those condensers can be not as desired
        // and making the flow in the preheaters go in wrong direction also.
        // This has to be prevented to prevent model stability issues.
        // The first condenser does not have those issues, it will alway be able
        // to drain into condenser.
        preheaterCondensateValve[0].addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive(
                        "CondenserVacuum", AlarmState.MIN1)
                && !alarmManager.isAlarmActive(
                        "Preheater1Level", AlarmState.MIN1));

        // Turbine: Valves are locked by requiring the TPS system to allow 
        // turbine operation and some valves require the turbine hydraulic 
        // pump to provide pressure.
        for (int idx = 0; idx < 2; idx++) {
            turbineTripValve[idx].addSafeClosedProvider(()
                    -> !turbine.isTpsActive()
                    && turbine.valveHydraulicAvailable());
            turbineStartupSteamValve[idx].addSafeClosedProvider(()
                    -> !turbine.isTpsActive());
            turbineMainSteamValve[idx].addSafeClosedProvider(()
                    -> !turbine.isTpsActive()
                    && turbine.valveHydraulicAvailable());
            turbineReheaterSteamValve[idx].addSafeClosedProvider(()
                    -> !turbine.isTpsActive()
                    && turbine.valveHydraulicAvailable());

            // Turbine: Reheater gets limited by condensate level and the 
            // shut valve also gets limited by condenser vacuum
            turbineReheaterCondensateValve[idx].addSafeClosedProvider(()
                    -> !alarmManager.isAlarmActive(
                            "ReheaterCondensateLevel", AlarmState.MIN1));
        }
        turbineLowPressureTripValve.addSafeClosedProvider(()
                -> !turbine.isTpsActive());

        // Keep condensate drain shut if pressure would result in a reverse
        // flow.
        turbineReheaterCondensateDrain.addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive(
                        "ReheaterCondensateLevel", AlarmState.MIN1)
                && turbineReheater.getPhasedNode(
                        PhasedSuperheater.PRIMARY_OUT).getEffort()
                > turbineReheaterCondensateDrainOut.getEffort());
        // Drain to DA has some additional 8 bar effort source, 
        turbineReheaterCondensateValve[0].addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive(
                        "ReheaterCondensateLevel", AlarmState.MIN1)
                && turbineReheater.getPhasedNode(
                        PhasedSuperheater.PRIMARY_OUT).getEffort()
                > turbineReheaterCondensateToHeight[0].getEffort());
        turbineReheaterCondensateValve[1].addSafeClosedProvider(()
                -> !alarmManager.isAlarmActive(
                        "ReheaterCondensateLevel", AlarmState.MIN1)
                && turbineReheater.getPhasedNode(
                        PhasedSuperheater.PRIMARY_OUT).getEffort()
                > turbineReheaterCondensateToHeight[1].getEffort());

        turbineReheaterTripValve.addSafeClosedProvider(()
                -> !turbine.isTpsActive());

        // High Pressure Tap to Deaerators: Require max out of both DA pressures
        // lower than the pressure in the turbine, otherwise steam from the DA
        // can flow through the turbine and spin it when scram is initiated.
        turbineHighPressureTapValve.addSafeClosedProvider(()
                -> !turbine.isTpsActive()
                && turbineHighPressureInside.getEffort()
                > Math.max(deaerator[0].getEffort(),
                        deaerator[1].getEffort()));

        // Preheater: Steam valves are shut close as long as pressure values 
        // are in the wrong direction. This will unfortunately prevent the 
        // spinning of the turbine by evaporation of the condensate (nasty 
        // effect) but makes the simulation more general useable.
        turbineLowPressureTapValve[0].addSafeClosedProvider(()
                -> !turbine.isTpsActive()
                && !alarmManager.isAlarmActive(
                        "CondenserVacuum", AlarmState.MIN1)
                && !alarmManager.isAlarmActive(
                        "Preheater3Level", AlarmState.MAX1)
                && (preheater[2].getPhasedNode(
                        PhasedCondenserNoMass.PRIMARY_IN).getEffort()
                < turbineLowPressureStageOut[0].getEffort()));
        turbineLowPressureTapValve[1].addSafeClosedProvider(()
                -> !turbine.isTpsActive()
                && !alarmManager.isAlarmActive(
                        "CondenserVacuum", AlarmState.MIN1)
                && !alarmManager.isAlarmActive(
                        "Preheater2Level", AlarmState.MAX1)
                && (preheater[1].getPhasedNode(
                        PhasedCondenserNoMass.PRIMARY_IN).getEffort()
                < turbineLowPressureStageOut[1].getEffort())
        // compare pressure (effort) on both nodes of the valve.
        );
        turbineLowPressureTapValve[2].addSafeClosedProvider(()
                -> !turbine.isTpsActive()
                && !alarmManager.isAlarmActive(
                        "CondenserVacuum", AlarmState.MIN1)
                && !alarmManager.isAlarmActive(
                        "Preheater1Level", AlarmState.MAX1)
                && (preheater[0].getPhasedNode(
                        PhasedCondenserNoMass.PRIMARY_IN).getEffort()
                < turbineLowPressureStageOut[2].getEffort())
        // compare pressure (effort) on both nodes of the valve.
        );
        // Tap valve 3 has the main ejectors attached, those have individual
        // valves so no level is considered. Just the TPS and vacuum are used.
        turbineLowPressureTapValve[3].addSafeClosedProvider(
                new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
                return !turbine.isTpsActive()
                        && !alarmManager.isAlarmActive(
                                "CondenserVacuum", AlarmState.MIN1);
            }
        });

        preheaterCondensateValve[1].addSafeClosedProvider(
                new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
                if (preheater[0].getPrimarySideReservoir().getEffort()
                        > preheater[1].getPrimarySideReservoir().getEffort()) {
                    // Pressure is in wrong direction. Check that this one does
                    // not flood over max and the OTHER preheater does not get
                    // drained.                    
                    return !alarmManager.isAlarmActive(
                            "Preheater2Level", AlarmState.MAX1)
                            && !alarmManager.isAlarmActive(
                                    "Preheater1Level", AlarmState.MIN1)
                            && !alarmManager.isAlarmActive(
                                    "Preheater2Level", AlarmState.MIN1);
                } // else:
                return !alarmManager.isAlarmActive(
                        "Preheater2Level", AlarmState.MIN1);
            }
        });
        preheaterCondensateValve[2].addSafeClosedProvider(
                new BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
                if (preheater[1].getPrimarySideReservoir().getEffort()
                        > preheater[2].getPrimarySideReservoir().getEffort()) {
                    // Pressure is in wrong direction. Check that this one does
                    // not flood over max and the OTHER preheater does not get
                    // drained.
                    return !alarmManager.isAlarmActive(
                            "Preheater3Level", AlarmState.MAX1)
                            && !alarmManager.isAlarmActive(
                                    "Preheater2Level", AlarmState.MIN1);
                } // else:
                return !alarmManager.isAlarmActive(
                        "Preheater3Level", AlarmState.MIN1);
            }
        });

        // The safety relief valve will open shortly after the MAX-alarm from 
        // steam drum is fired. Also note, again, that we have reversed logic
        // here. It will open when it is not safe to be not open. Note that
        // we use Pascal absolute here while the Alarm-Message is using bar 
        // relative to ambient pressure.
        // MAX1 Scram is at 72 bar -> 7.3e6 Pa
        // MAX2 Safety Steam Relief is on 74 bar -> 7.5e6
        // The valves will close before MAX1 alarm would be cleared by that
        // action. 
        // We use safety logic instead of 2 point control for this valve as the 
        // safe logic also allows to have an alarm message by the safe logic
        // itself.
        // The drum fill height is also considered so far to not let the drum
        // run dry, this is so far needed to keep the simulation stable.
        pressureReliefValveToPool[0].addSafeOpenProvider(() -> {
            if (mainSteamDrumNode[0].effortUpdated()) {
                return (mainSteamDrumNode[0].getEffort() < 7.51e6
                        || loopSteamDrum[0].getFillHeight() < 0.2);
            } else {
                return true;
            }
        });
        pressureReliefValveToPool[0].addSafeClosedProvider(() -> {
            if (mainSteamDrumNode[0].effortUpdated()) {
                return (mainSteamDrumNode[0].getEffort() > 7.35e6);
            } else {
                return true;
            }
        });
        pressureReliefValveToPool[1].addSafeOpenProvider(() -> {
            if (mainSteamDrumNode[1].effortUpdated()) {
                return (mainSteamDrumNode[1].getEffort() < 7.51e6
                        || loopSteamDrum[0].getFillHeight() < 0.2);
            } else {
                return true;
            }
        });
        pressureReliefValveToPool[1].addSafeClosedProvider(() -> {
            if (mainSteamDrumNode[1].effortUpdated()) {
                return (mainSteamDrumNode[1].getEffort() > 7.35e6);
            } else {
                return true;
            }
        });
        // Relief valve to ambient will open if the pool valve is not enough
        // or the pool needs to be shut due to overtemperture (not yet 
        // implemented, would be set above.)
        pressureReliefValveToEnvironment[0].addSafeOpenProvider(() -> {
            if (mainSteamDrumNode[0].effortUpdated()) {
                return (mainSteamDrumNode[0].getEffort() < 7.91e6
                        || loopSteamDrum[0].getFillHeight() < 0.2);
            } else {
                return true;
            }
        });
        pressureReliefValveToEnvironment[0].addSafeClosedProvider(() -> {
            if (mainSteamDrumNode[0].effortUpdated()) {
                return (mainSteamDrumNode[0].getEffort() > 7.49e6);
            } else {
                return true;
            }
        });
        pressureReliefValveToEnvironment[1].addSafeOpenProvider(() -> {
            if (mainSteamDrumNode[1].effortUpdated()) {
                return (mainSteamDrumNode[1].getEffort() < 7.91e6
                        || loopSteamDrum[0].getFillHeight() < 0.2);
            } else {
                return true;
            }
        });
        pressureReliefValveToEnvironment[1].addSafeClosedProvider(() -> {
            if (mainSteamDrumNode[1].effortUpdated()) {
                return (mainSteamDrumNode[1].getEffort() > 7.49e6);
            } else {
                return true;
            }
        });

        // ECCS: Note that the ECCS does not use the safety logic to implement 
        // its main functionality, the safety logic is used here only to 
        // ensure it can't be operated in a way that would make the model crash.
        // PV vessels: Must not run empty and no backwards flow.
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 2; jdx++) {
                final int loop = idx;
                final int vessel = jdx;
                eccsPvValve[idx][jdx].addSafeClosedProvider(()
                        -> isPvValveSafeToOpen(loop, vessel));
            }
        }

        // </editor-fold>
        // Time condstant for condenser
        condenserVacuum.setMaxOutput(1e5); // 1 bar
        condenserVacuum.setMinOutput(0); // 0 bar, raised by gas in the hotwell
        condenserVacuum.setTi(5e-4);
        condenserVacuum.forceOutputValue(1e5); // initialize with ambient press.

        // Initialize MCP cavitation state 
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 4; jdx++) {
                mcpCavitaionState[idx][jdx].setMaxOutput(100);
                mcpCavitaionState[idx][jdx].setMinOutput(0);
                mcpCavitaionState[idx][jdx].setTi(8.0);
            }
        }
        // With Ti = 1 s, the input of the booster cavitation states is their
        // change per second.
        for (int idx = 0; idx < 3; idx++) {
            boosterCavitationState[idx].setMaxOutput(100);
            boosterCavitationState[idx].setMinOutput(0);
            boosterCavitationState[idx].setTi(1.0);
        }
    }

    @Override
    public void run() {
        // Due to the way steam is modeled as a so called phased fluid with 
        // large inaccuracies, the thermal power in watts can not be directly 
        // used with the numbers as desired, instead, we need to correct this 
        // to get matching numbers on full load. On full load, the core will
        // evaporate 1555.56 kg/s from 165 °C to 284 °C, this is 119 K
        // which is 119 K * 4200 J/kg/K = 49980 J/kg. Adding the evaporation
        // with 2100000 J/kg makes 2149980 J/kg energy per mass. 
        // 2149980 J/kg * 1555.56 kg/s = 3344 MW

        // Fire property change update on change of startup pressure setpoint
        // selection.
        if (startupPressureSetpointActive != oldStartupPressureSetpointActive) {
            controller.propertyChange(new PropertyChangeEvent(
                    this, "Main#StartupPressureSetpoint",
                    oldStartupPressureSetpointActive,
                    startupPressureSetpointActive));
            oldStartupPressureSetpointActive = startupPressureSetpointActive;
        }

        // Pressure setpoint is obtained as a function of generator power for 
        // startup, otherwise it is just a constant value.
        if (startupPressureSetpointActive) {
            // The pressure setpoint does not consider the idle power so the 
            // display value is also used here.
            setpointDrumPressure.setInput(getPressureSetpoint(
                    core.getThermalPowerDisplayed())
                    + setpointDrumPressureOffset.getOutput());
            // A reminder alarm to turn off the startup pressure setpoint mode
            // as this would result in a relief of all pressure on any mistake
            // after startup is sucessful.
            if (!startupPressureSetpointAlarmFired
                    && core.getThermalPowerDisplayed()
                    > PRESSURE_SETPOINT_POWER_END + 100) {
                alarmManager.fireAlarm("StartupPressureSetpoint",
                        AlarmState.ACTIVE, false);
                startupPressureSetpointAlarmFired = true;
            }
        } else {
            setpointDrumPressure.setInput(PRESSURE_SETPOINT_UPPER
                    + setpointDrumPressureOffset.getOutput());
            // clear alarm if the alarm is active and the condition was 
            // cleared
            if (startupPressureSetpointAlarmFired) {
                alarmManager.fireAlarm("StartupPressureSetpoint",
                        AlarmState.NONE, false);
                startupPressureSetpointAlarmFired = false;
            }
        }

        // Open the feed valves of the third ECCS line by hand after the delay.
        if (eccsFeedOpenCountdown > 0) {
            eccsFeedOpenCountdown--;
            if (eccsFeedOpenCountdown == 0) {
                eccsFeedValve[0][2].operateOpenValve();
                eccsFeedValve[1][2].operateOpenValve();
            }
        }

        // Before this run method is invoked from the MainLoop, the controller
        // will be triggered to fire all property updates (this will invoke
        // handleAction in this class here. So the first thing happening is
        // all the commands from GUI will be processed.
        // Invoke all runnable assemblies, this will for example set the valve 
        // opening values or pump effort source values to the thermal layout 
        // model.
        runner.invokeAll();

        runPolishingAutomatic();
        for (int idx = 0; idx < 2; idx++) {
            condensatePolisher[idx].run();
        }

        // Makeup system: Fill, drain or do nothing, according to the dummy 
        // valve positions
        makeupFillDrainSource.setFlow(
                makeupFillValve.getOpening() * 5.0
                - makeupDrainValve.getOpening() * 3.0);

        // Write Control Outputs to model if necessary (some controllers are
        // already integrated into the elements)
        if (!blowdownBalanceControlLoop.isManualMode()) {
            // Controller output closes one of the two valves depending on the
            // sign of the control output
            if (blowdownBalanceControlLoop.getOutput() > 0) {
                blowdownReturnValve[0].operateSetOpening(80
                        + blowdownBalanceControlLoop.getOutput() * 0.25);
                blowdownReturnValve[1].operateSetOpening(80
                        - blowdownBalanceControlLoop.getOutput());

            } else if (blowdownBalanceControlLoop.getOutput() < 0) {
                blowdownReturnValve[0].operateSetOpening(80
                        + blowdownBalanceControlLoop.getOutput());
                blowdownReturnValve[1].operateSetOpening(80
                        - blowdownBalanceControlLoop.getOutput() * 0.25);
            } else {
                blowdownReturnValve[0].operateSetOpening(80);
                blowdownReturnValve[1].operateSetOpening(80);
            }
            balanceControlState = ControlCommand.AUTOMATIC;
        } else {
            balanceControlState = ControlCommand.MANUAL_OPERATION;
        }
        // Manually fire property change as we do not have an object containing
        // the controller here.
        if (balanceControlState != oldBalanceControlState) {
            controller.propertyChange(new PropertyChangeEvent(
                    this, "Blowdown#BalanceControlState",
                    oldBalanceControlState, balanceControlState));
            oldBalanceControlState = balanceControlState;
        }

        // Apply the vacuum value to the hotwell/condenser element
        hotwell.getPrimarySideReservoir().setAmbientPressure(
                condenserVacuum.getOutput());

        // Set the thermal lift for the natural circulation, which needs the
        // pump and valve values that are valid for this cycle.
        core.updateThermalLift(new double[]{
            calculateForcedFlowFactor(0), calculateForcedFlowFactor(1)});

        // Reset and solve (update) the whole thermal layout one cycle.
        solver.prepareCalculation();
        solver.doCalculation();

        // Update the water chemistry with the flows of this cycle, which has an
        // effect in the next cycle.
        waterChemistry.run();
        for (CondensatePolisher polisher : condensatePolisher) {
            polisher.updateFiltration();
        }
        for (AbstractThermalPump pump : corrodingPumps) {
            pump.updateCorrosion();
        }

        // Get those values here so we can add them later more easy. We had to
        // simplify the model in a bad, misleading way to keep it stable.
        for (int idx = 0; idx < 2; idx++) {
            steamOutToTurbine[idx]
                    = mainSteamDrumNode[idx].getFlow(
                            turbineTripValve[idx].getValveElement())
                    + mainSteamDrumNode[idx].getFlow(
                            turbineReheaterSteamValve[idx].getValveElement());
        }

        // Auto-open or close main steam valves according to steam pressure
        for (int idx = 0; idx < 2; idx++) {
            if (loopSteamDrum[idx].getEffort() >= 1.3e5) {
                mainSteamShutoffValve[idx].operateOpenValve();
            } else if (loopSteamDrum[idx].getEffort() < 1.1e5) {
                mainSteamShutoffValve[idx].operateCloseValve();
            }
        }

        // Calculate turbine mechanical energy transfer
        turbineShaftPower = turbineHighPressureFirst.getExcessPower()
                + turbineHighPressureSecond.getExcessPower()
                + turbineLowPressureStage[0].getExcessPower()
                + turbineLowPressureStage[1].getExcessPower()
                + turbineLowPressureStage[2].getExcessPower()
                + turbineLowPressureStage[3].getExcessPower()
                + turbineLowPressureStage[4].getExcessPower()
                // For startup: flow immediatelly should spin the turbine, on 
                // opening of the valves there is no excess power available 
                // for about 10 seconds, this is not acceptable. Cheat it with
                // this formula here:
                + Math.min(3e6, turbineHighPressureFirst.getFlow() * 1e6);
        // and make it known to the turbine
        turbine.setShaftPower(turbineShaftPower * 1e-6);

        // Condenser Vacuum: There is no specific model for that, it is assumed
        // that certain effects do either make the vacuum go down or up. The
        // sum (or difference) of those effects will be integrated, providing a
        // value for the condensers vacuum.
        // Todo: Remember to have some initital condition value for this!
        // Make a -100 to 100 % value for integral input to describe the speed
        // of integration.
        condenserVacuumFactor
                = // A static value that will make the vacuum disappear if no
                // ejector is active.
                0.4
                // Full flow of 1400 kg/s adds a number of "10" so it is
                // 1 / 1400 * 10 = 7.14e-3
                + hotwell.getPrimaryInFlow() * 7e-3
                // A way smaller factor will be applied to the steam dump, it
                // does not bring in that much extra air and there is no turbine
                // tap available to use the main ejectors.
                + mainSteamDump[0].getValveElement().getFlow() * 1.1e-3
                + mainSteamDump[1].getValveElement().getFlow() * 1.1e-3
                // Each startup ejector makes 1 kg/s in operation. They should
                // not be able to compensate for large steam quantities
                - ejectorStartup[0].getValveElement().getFlow() * 1.8
                - ejectorStartup[1].getValveElement().getFlow() * 1.8
                // Main ejectors are designed to use about 8.5 kg/s of steam
                // each
                - ejectorMainSteamValve[0].getValveElement().getFlow()
                * ejectorSuctionValve[0].getOpening() / 100
                - ejectorMainSteamValve[1].getValveElement().getFlow()
                * ejectorSuctionValve[1].getOpening() / 100
                - ejectorMainSteamValve[2].getValveElement().getFlow()
                * ejectorSuctionValve[2].getOpening() / 100;
        // The vacuum will build up very fast but vanish very slow.
        if (condenserVacuumFactor > 0.0) {
            condenserVacuum.setInput(condenserVacuumFactor * 0.05);
        } else {
            condenserVacuum.setInput(condenserVacuumFactor);
        }
        // Gas that the ejectors do not remove from the hotwell can not
        // condense, so it limits the vacuum that can be reached.
        double gasPressure = Math.min(VACUUM_GAS_MAX_PRESSURE,
                Math.max(0.0, VACUUM_GAS_FACTOR
                        * (waterChemistry.getHotwellGas()
                        - VACUUM_GAS_ONSET)));
        condenserVacuum.setMinOutput(Math.min(gasPressure,
                condenserVacuum.getOutput() + VACUUM_GAS_MAX_RISE));
        condenserVacuum.run();

        // MCP pump cavitation: This should only be a problem at startup. Some 
        // values are modeled by obtaining 
        for (int idx = 0; idx < 2; idx++) {
            // Temperature before MCP - SteamSatTemperature gives a temperature 
            // value how much we're away from cavitation. This value is negative
            // during operation as we mix cold water into intake.
            // The blowdown only makes about -1 Kelvin, startup valves mixing
            // cold feedwater makes another -2. If blowdown system is in 
            // cooldown mode, we have a diff of around -6.2 on startup 34 % load
            // Ignore height, we want some trouble here.
            mcpCavitaionTemperatureDiff[idx]
                    = loopCollector[idx].getTemperature()
                    - Water.INSTANCE.getSaturationTemperature(
                            mainSteamDrumNode[idx].getEffort());
        }
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 4; jdx++) {
                if (loopMcpAssembly[idx][jdx].isPumpInOperation()) {
                    // Cavitation for operating pump is calculated by using the
                    // actual temperature difference and the trim valve
                    // position. Closing the trim valve will make the 
                    // cavitation disapperar, just that simple.
                    mcpCavitaionFactor[idx][jdx]
                            = Math.min(100, Math.max(-100,
                                    (mcpCavitaionTemperatureDiff[idx] + 4.5) * 10
                                    - (100 - loopTrimValve[idx][jdx].getOpening())));
                } else {
                    // A shut down pump will immediatelly have no cavitation.
                    mcpCavitaionFactor[idx][jdx] = -100;
                }
                // Integrate to get some kind of time behavior - just for the
                // feeling that it would take time.
                if (mcpCavitaionFactor[idx][jdx] >= -0.1) {
                    mcpCavitaionState[idx][jdx].setInput(
                            mcpCavitaionFactor[idx][jdx]);
                } else {
                    // immediately resolve the problem.
                    mcpCavitaionState[idx][jdx].setInput(-100);
                }

                mcpCavitaionState[idx][jdx].run();
            }
        }

        // Booster pump cavitation: The booster pumps cavitate when the
        // absolute pressure at their common suction node is negative, which
        // happens when they run without the hotwell pumps pressing the
        // condensate to them through the ejectors or the ejector bypass.
        for (int idx = 0; idx < 3; idx++) {
            updateBoosterCavitationState(idx,
                    condensationBoosterPumpIn.getEffort());
        }

        // Get the temperature on the steam reheater out - problem is, that this
        // value directly calculated from other values and highly dependend on
        // flows and pressures. It is also not always available due to the 
        // bad quality of the solver and all the numeric issues.
        if (turbineRehasterMassOut.heatEnergyUpdated(
                turbineLowPressureTripValve.getValveElement())) {
            if (!turbineRehasterMassOut
                    .noHeatEnergy(turbineLowPressureTripValve.getValveElement())) {
                reheaterOutTemperature
                        = Water.INSTANCE.getTemperature(
                                turbineRehasterMassOut
                                        .getHeatEnergy(
                                                turbineLowPressureTripValve
                                                        .getValveElement()),
                                turbineRehasterMassOut
                                        .getEffort());
                reheaterOutQuality
                        = Water.INSTANCE.getVapourFraction(
                                turbineRehasterMassOut
                                        .getHeatEnergy(
                                                turbineLowPressureTripValve
                                                        .getValveElement()),
                                turbineRehasterMassOut
                                        .getEffort());
            }
        }

        // Obtain the current temperature on the turbine inlet from the model
        // without any delays, this is used in the debugging graphs.
        if (turbineHighPressureIn.heatEnergyUpdated(turbineHighPressureInMass)
                && turbineHighPressureIn.effortUpdated()) {
            turbineDebugHPInTemp = Water.INSTANCE.getTemperature(
                    turbineHighPressureIn.getHeatEnergy(),
                    turbineHighPressureIn.getEffort());
        }
        // Same for Out temperature
        if (turbineHighPressureMidOut.heatEnergyUpdated(turbineHighPressureSecond)
                && turbineHighPressureMidOut.effortUpdated()) {
            turbineDebugHPOutTemp = Water.INSTANCE.getTemperature(
                    turbineHighPressureMidOut.getHeatEnergy(),
                    turbineHighPressureMidOut.getEffort());
        }
        // And low pressure in temperautre. We do not need low pressure out as
        // this temperature is always around vaccum staturation.
        if (turbineLowPressureMidIn.heatEnergyUpdated(turbineLowPressureStage[0])
                && turbineLowPressureMidIn.effortUpdated()) {
            turbineDebugLPInTemp = Water.INSTANCE.getTemperature(
                    turbineLowPressureMidIn.getHeatEnergy(),
                    turbineLowPressureMidIn.getEffort());
        }

        // Calculate saturation temperature on Steam Superheater Inlet from
        // HP Turbine
        if (turbineReheater.getPhasedNode(PhasedSuperheater.SECONDARY_IN)
                .effortUpdated()) {
            turbineHPOutSatTemp = Water.INSTANCE.getSaturationTemperature(
                    turbineReheater.getPhasedNode(
                            PhasedSuperheater.SECONDARY_IN).getEffort());
        }

        // Set the temperatures of the downcomers to the fuel elements via
        // the reactor core class array that the fuel elements can read.
        core.setDowncomerTemperature(
                loopDownflow[0].getHeatHandler().getTemperature(), 0);
        core.setDowncomerTemperature(
                loopDownflow[1].getHeatHandler().getTemperature(), 1);

        // The steam of the first ruptured channel breaks the burst disc.
        if (core.hasRupturedChannel()) {
            reactorBurstDisc = true;
        }

        // Update Alarms
        alarmUpdater.invokeAll();
        updateComponentAlarms();

        // <editor-fold defaultstate="collapsed" desc="Gain measurement data and set it to parameter out handler">
        outputValues.setParameterValue("MakeupStorage#Level",
                makeupStorage.getEffort() * 1.0224e-4); // Pa in meters
        outputValues.setParameterValue("MakeupStorage#Temperature",
                makeupStorage.getHeatHandler().getTemperature() - 273.15);
        outputValues.setParameterValue("Coolant#TotalFlow",
                coolantSinkNode.getFlow(coolantSink));
        outputValues.setParameterValue("Coolant#OutTemperature",
                coolantSinkNode.getTemperature() - 273.15);
        // Flows and outlet temperatures of the coolant consumers for the
        // coolant mnemonic. The valve between the main and the aux node is
        // connected from the aux node to the main node, so its flow is
        // negated to show the supply of the aux node by the main pumps as a
        // positive value. The subtraction from 0.0 avoids a negative zero for
        // a closed valve, which would be displayed as "-0". LLM code
        // generated with Claude Opus 5.5.
        outputValues.setParameterValue("Coolant#AuxPumpFlow",
                coolantAuxPump.getDischargeValve().getFlow());
        double coolantMainPumpsFlow = 0.0;
        for (ThermalHeatFluidPumpSimple pump : coolantMainPumps) {
            coolantMainPumpsFlow += pump.getDischargeValve().getFlow();
        }
        outputValues.setParameterValue("Coolant#MainPumpsFlow",
                coolantMainPumpsFlow);
        outputValues.setParameterValue("Coolant#MainToAuxFlow",
                0.0 - coolantMainToAux.getValveElement().getFlow());
        outputValues.setParameterValue("CircCoolant#CondenserFlow",
                condenserCoolantCollector.getFlow());
        for (int idx = 0; idx < 2; idx++) {
            outputValues.setParameterValue(
                    "AuxCond" + (idx + 1) + "#CoolantFlow",
                    auxCondCoolantValve[idx].getValveElement().getFlow());
            outputValues.setParameterValue(
                    "AuxCond" + (idx + 1) + "#CoolantOutTemp",
                    auxCondensers[idx].getHeatNode(
                            PhasedCondenserNoMass.SECONDARY_OUT)
                            .getTemperature() - 273.15);
            outputValues.setParameterValue(
                    "Bubbler" + (idx + 1) + "#SprinklerCoolantFlow",
                    bubblerSprinklerCoolerValve[idx].getValveElement()
                            .getFlow());
            outputValues.setParameterValue(
                    "Bubbler" + (idx + 1) + "#SprinklerCoolantOutTemp",
                    getCoolerOutTemperature(
                            bubblerSprinklerCooler[idx].getSecondarySide()));
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#DrainCoolerCoolantFlow",
                    eccsDrainCoolerValve[idx].getValveElement().getFlow());
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#DrainCoolerCoolantOutTemp",
                    getCoolerOutTemperature(
                            eccsDrainCooler[idx].getSecondarySide()));
        }
        for (int idx = 0; idx < 3; idx++) {
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#PspCoolantFlow",
                    eccsPspCoolantValve[idx].getValveElement().getFlow());
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#PspCoolantOutTemp",
                    getCoolerOutTemperature(
                            eccsPspCooler[idx].getSecondarySide()));
        }
        for (int idx = 0; idx < 2; idx++) {
            // -20 cm = 0 kg, 0 cm = 10.000 kg - as with RxModel
            outputValues.setParameterValue("Loop" + (idx + 1) + "#DrumLevel",
                    (loopSteamDrum[idx].getFillHeight() - 1.15) * 100);
            outputValues.setParameterValue("Loop" + (idx + 1) + "#DrumPressure",
                    mainSteamDrumNode[idx].getEffort() / 100000 - 1.0);
            outputValues.setParameterValue("Loop" + (idx + 1)
                    + "#DrumTemperature",
                    loopSteamDrum[idx].getTemperature() - 273.15);

            outputValues.setParameterValue("Main" + (idx + 1)
                    + "#SteamShutoffValve",
                    mainSteamShutoffValve[idx].getValveElement().getOpening());
            outputValues.setParameterValue("Main" + (idx + 1)
                    + "#SteamFromDrumFlow",
                    -mainSteamDrumNode[idx].getFlow(loopSteamDrum[idx]));

            // Trim valve percentage:
            for (int jdx = 0; jdx < 4; jdx++) {
                outputValues.setParameterValue(
                        "Loop" + (idx + 1) + "#mcp" + (jdx + 1) + "TrimValve",
                        loopTrimValve[idx][jdx].getOpening());
            }
            outputValues.setParameterValue(
                    "Loop" + (idx + 1) + "#McpInTemp",
                    loopCollector[idx].getTemperature() - 273.15);
            outputValues.setParameterValue(
                    "Loop" + (idx + 1) + "#McpInPressure",
                    loopCollector[idx].getEffort() / 100000 - 1.0);
            outputValues.setParameterValue(
                    "Loop" + (idx + 1) + "#FuelInTemp",
                    loopDistributor[idx].getTemperature() - 273.15);
            outputValues.setParameterValue(
                    "Loop" + (idx + 1) + "#FuelInPressure",
                    loopDistributor[idx].getEffort() / 100000 - 1.0);

            // The MCP cooldown value is the temperature drop before the MCP 
            // inlet. Used to prevent cavitation but below 100 °C this does not
            // matter. The MPC cavitation is calculated different to make things
            // worse.
            outputValues.setParameterValue(
                    "Loop" + (idx + 1) + "#McpCooldown",
                    loopDistributor[idx].getTemperature()
                    - loopSteamDrum[idx].getTemperature());

            outputValues.setParameterValue(
                    "Loop" + (idx + 1) + "#DownFlow",
                    loopDownflow[idx].getFlow());

            outputValues.setParameterValue("Loop" + (idx + 1)
                    + "#BlowdownFlowToFeedwaterIn",
                    -loopFeedwaterIn[idx].getFlow( // negative = into node
                            blowdownReturn[idx]));

            // Feedwater: Sum of feed into steam drums
            outputValues.setParameterValue("Feedwater" + (idx + 1) + "#Flow",
                    -loopFeedwaterIn[idx].getFlow(
                            feedwaterFlowRegulationValve[idx][0]
                                    .getValveElement())
                    - loopFeedwaterIn[idx].getFlow(
                            feedwaterFlowRegulationValve[idx][1]
                                    .getValveElement())
                    - loopFeedwaterIn[idx].getFlow(
                            feedwaterFlowRegulationValve[idx][2]
                                    .getValveElement()));

            outputValues.setParameterValue("Feedwater" + (idx + 1)
                    + "#StartupReductionValve",
                    feedwaterStartupReductionValve[idx].getOpening());

            outputValues.setParameterValue("Deaerator" + (idx + 1) + "#Level",
                    deaerator[idx].getFillHeight() * 100); // m to cm
            outputValues.setParameterValue(
                    "Deaerator" + (idx + 1) + "#Pressure",
                    deaerator[idx].getEffort() * 1e-5 - 1.0); // Pa to bar rel.
            outputValues.setParameterValue(
                    "Deaerator" + (idx + 1) + "#Temperature",
                    deaerator[idx].getTemperature() - 273.15);

            // Feedwater from Deaerators to the pumps (this value is displayed
            // on the feedwater pumps mnemonics, not on the DA page)
            outputValues.setParameterValue("Deaerator" + (idx + 1)
                    + "#FeedFlow",
                    deaeratorFeedwaterOutHeatNode[idx].getFlow(
                            feedwaterPump[idx][0].getSuctionValve())
                    + deaeratorFeedwaterOutHeatNode[idx].getFlow(
                            feedwaterPump[idx][1].getSuctionValve())
                    + deaeratorFeedwaterOutHeatNode[idx].getFlow(
                            feedwaterSparePumpInValve[idx].getValveElement()));
            outputValues.setParameterValue("Deaerator" + (idx + 1)
                    + "#SteamFlow",
                    deaeratorSteamInRegValve[idx].getValveElement().getFlow());
        }

        // Blowdown and Cooldown system
        outputValues.setParameterValue("Blowdown#InTemperature",
                blowdownInCollectorNode.getTemperature() - 273.15);
        outputValues.setParameterValue("Blowdown#PassiveFlow",
                blowdownInCollectorNode.getFlow(
                        blowdownValvePassiveFlow.getValveElement()));
        outputValues.setParameterValue("Blowdown#RegeneratorPrimaryOutTemp",
                ((HeatNode) blowdownRegenerator.getPrimarySide()
                        .getNode(1)).getTemperature() - 273.15);
        outputValues.setParameterValue("Blowdown#CoolerPrimaryInTemp",
                ((HeatNode) blowdownCooldown.getPrimarySide()
                        .getNode(0)).getTemperature() - 273.15);
        outputValues.setParameterValue("Blowdown#CoolerPrimaryFlow",
                blowdownCooldown.getPrimarySide().getNode(0)
                        .getFlow(blowdownCooldown.getPrimarySide()));
        outputValues.setParameterValue("Blowdown#CoolerPrimaryOutTemp",
                ((HeatNode) blowdownCooldown.getPrimarySide()
                        .getNode(1)).getTemperature() - 273.15);
        outputValues.setParameterValue("Blowdown#TreatmentOutTemp",
                blowdownTreatedOutNode.getTemperature() - 273.15);
        outputValues.setParameterValue("Blowdown#TreatmentFlow",
                blowdownTreatment.getFlow());
        outputValues.setParameterValue("Blowdown#RegeneratorSecondaryOutTemp",
                ((HeatNode) blowdownRegenerator.getPrimarySide()
                        .getNode(1)).getTemperature() - 273.15);
        outputValues.setParameterValue("Blowdown#CoolantOutTemp",
                ((HeatNode) blowdownCooldown.getSecondarySide()
                        .getNode(0)).getTemperature() - 273.15);
        outputValues.setParameterValue("Blowdown#CoolantOutFlow",
                blowdownValveCoolant.getValveElement().getFlow());
        outputValues.setParameterValue("Blowdown#ValveDrain",
                blowdownValveDrain.getValveElement().getOpening());
        outputValues.setParameterValue("Blowdown#ValveDrainFlow",
                blowdownValveDrain.getValveElement().getFlow());
        outputValues.setParameterValue("Blowdown#SumFlowToDrums",
                blowdownReturnValve[0].getValveElement().getFlow()
                + blowdownReturnValve[1].getValveElement().getFlow());
        outputValues.setParameterValue("Blowdown#ReturnTemp",
                blowdownOutNode.getTemperature() - 273.15);

        for (int idx = 0; idx < 2; idx++) {
            outputValues.setParameterValue(
                    "Feedwater" + (idx + 1) + "#Temperature",
                    feedwaterPumpCollectorNodes[idx].getTemperature() - 273.15);
            outputValues.setParameterValue(
                    "Feedwater" + (idx + 1) + "#Pressure",
                    feedwaterPumpCollectorNodes[idx]
                            .getEffort() / 100000 - 1.0);
        }
        for (int idx = 0; idx < 2; idx++) {
            outputValues.setParameterValue(
                    "AuxCond" + (idx + 1) + "#Level",
                    auxCondensers[idx].getPrimarySideReservoir()
                            .getFillHeight() * 100); // m to cm
            outputValues.setParameterValue(
                    "AuxCond" + (idx + 1) + "#Temperature",
                    auxCondensers[idx].getPrimarySideReservoir()
                            .getTemperature() - 273.15);
            outputValues.setParameterValue(
                    "AuxCond" + (idx + 1) + "#SteamFlow",
                    auxCondSteamValve[idx].getValveElement().getFlow());
        }
        outputValues.setParameterValue("AuxCond#CondensateTemperature",
                auxCondCondInNode.getTemperature() - 273.15);

        for (int idx = 0; idx < 2; idx++) {
            outputValues.setParameterValue(
                    "Main" + (idx + 1) + "#BypassFlow",
                    mainSteamDump[idx].getValveElement().getFlow());
        }

        outputValues.setParameterValue("Hotwell#Level", // m to cm
                hotwell.getPrimarySideReservoir().getFillHeight() * 100);
        outputValues.setParameterValue("Hotwell#Pressure", // m to cm
                hotwell.getPhasedNode(PhasedCondenserNoMass.PRIMARY_INNER)
                        .getEffort() / 100000); // bar absolute
        outputValues.setParameterValue("Hotwell#Temperature",
                hotwell.getPrimarySideReservoir().getTemperature() - 273.15);
        for (int idx = 0; idx < 2; idx++) {
            outputValues.setParameterValue(
                    "Condensation" + (idx + 1) + "#FlowToDA",
                    condensationValveToDA[idx].getValveElement().getFlow());
        }
        outputValues.setParameterValue("Hotwell#FillFlow",
                hotwellFillValve.getValveElement().getFlow());
        outputValues.setParameterValue("Hotwell#DrainFlow",
                hotwellDrainValve.getValveElement().getFlow());
        outputValues.setParameterValue("CircCoolant#CondensorOutTemp",
                hotwell.getHeatNode(PhasedCondenserNoMass.SECONDARY_OUT)
                        .getTemperature() - 273.15);
        outputValues.setParameterValue("Condensation#HotwellPumpsPressure",
                condensationPumpOut.getEffort() / 100000 - 1.0);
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

        // Make a 0..100 kPa value like in the old sim game with 0 being 
        // 1 barabs and 100 kPa being 0 barabs.
        outputValues.setParameterValue("Condenser#Vacuum",
                (1e5 - condenserVacuum.getOutput()) * 1e-3);

        for (int idx = 0; idx < 2; idx++) {
            outputValues.setParameterValue(
                    "EjectorStartup" + (idx + 1) + "#Flow",
                    ejectorStartup[idx].getValveElement().getFlow());
        }
        outputValues.setParameterValue("EjectorMain#SteamPressure",
                ejectorTurbineTapNode.getEffort() / 100000); // absolute
        outputValues.setParameterValue("EjectorMain#SteamFlow",
                turbineLowPressureTapValve[3].getValveElement().getFlow());
//        for (int idx = 0; idx < 3; idx++) {
//            outputValues.setParameterValue(
//                    "EjectorMain" + (idx + 1) + "#Level",
//                    ejectorMain[idx].getPrimarySideReservoir()
//                            .getFillHeight() * 100);
//            outputValues.setParameterValue(
//                    "EjectorMain" + (idx + 1) + "#Temperature",
//                    ejectorMain[idx].getPrimarySideReservoir()
//                            .getTemperature() - 273.15);
//        }

        outputValues.setParameterValue("EjectorMain#FeedwaterTemperature",
                ejectorMainFlowOutNode.getTemperature() - 273.15);
        outputValues.setParameterValue("EjectorMain#FeedwaterPressure",
                ejectorMainFlowOutNode.getEffort() / 100000 - 1.0); // rel
        outputValues.setParameterValue("EjectorMain#FeedwaterFlow",
                ejectorMainBypass.getValveElement().getFlow()
                + ejectorMainFlowOut[0].getValveElement().getFlow()
                + ejectorMainFlowOut[1].getValveElement().getFlow()
                + ejectorMainFlowOut[2].getValveElement().getFlow());

        // Conductivity readings. The sensors take the next element with a mass,
        // which also has a valid value while no water flows. The condensate is
        // measured behind the first preheater, where it also arrives if it has
        // passed the polishing and the booster pumps through their bypass.
        outputValues.setParameterValue("Hotwell#Conductivity",
                WaterChemistry.getConductivity(
                        hotwell.getPrimarySideReservoir()));
        outputValues.setParameterValue("Condensate#Conductivity",
                WaterChemistry.getConductivity(preheaterPiping[0]));
        outputValues.setParameterValue("Blowdown#TreatmentConductivity",
                WaterChemistry.getConductivity(blowdownTreatment));
        for (int idx = 0; idx < 2; idx++) {
            outputValues.setParameterValue(
                    "Polisher" + (idx + 1) + "#Conductivity",
                    condensatePolisher[idx].getConductivity());
            outputValues.setParameterValue(
                    "Polisher" + (idx + 1) + "#Load",
                    condensatePolisher[idx].getLoad());
            outputValues.setParameterValue(
                    "Polisher" + (idx + 1) + "#OutletFlow",
                    condensatePolisher[idx].getOutletFlow());
            outputValues.setParameterValue(
                    "Polisher" + (idx + 1) + "#OutletTemperature",
                    condensatePolisher[idx].getOutletTemperature() - 273.15);
            outputValues.setParameterValue(
                    "Deaerator" + (idx + 1) + "#Conductivity",
                    WaterChemistry.getConductivity(deaerator[idx]));
            outputValues.setParameterValue(
                    "Loop" + (idx + 1) + "#DrumConductivity",
                    WaterChemistry.getConductivity(loopSteamDrum[idx]));
        }

        outputValues.setParameterValue("Condensate#TemperatureAfterBoosterPumps",
                preheaterCondensateIn.getTemperature() - 273.15);

        for (int idx = 0; idx < 3; idx++) {
            outputValues.setParameterValue(
                    "Preheater" + (idx + 1) + "#CondensateLevel",
                    preheater[idx].getPrimarySideReservoir()
                            .getFillHeight() * 100 - 70);
            outputValues.setParameterValue(
                    "Preheater" + (idx + 1) + "#CondensateTemperature",
                    preheater[idx].getPrimarySideReservoir()
                            .getTemperature() - 273.15);
        }
        outputValues.setParameterValue("MainEjectors#SteamFlow",
                turbineLowPressureTapValve[3].getValveElement().getFlow());
        outputValues.setParameterValue("Preheater1#SteamFlow",
                turbineLowPressureTapValve[2].getValveElement().getFlow());
        outputValues.setParameterValue("Preheater2#SteamFlow",
                turbineLowPressureTapValve[1].getValveElement().getFlow());
        outputValues.setParameterValue("Preheater3#SteamFlow",
                turbineLowPressureTapValve[0].getValveElement().getFlow());

        // The "official" temperatures from the preheaters are those from the
        // heated masses, they will have a delay by that.
        outputValues.setParameterValue("Preheater1#FeedOutTemp",
                preheaterPiping[0].getHeatHandler().getTemperature() - 273.15);
        outputValues.setParameterValue("Preheater2#FeedOutTemp",
                preheaterPiping[1].getHeatHandler().getTemperature() - 273.15);
        outputValues.setParameterValue("Preheater3#FeedOutTemp",
                preheaterPiping[2].getHeatHandler().getTemperature() - 273.15);

        // These are model detail data, only supposed to be used for detail 
        // investigation of the thermal model.
        outputValues.setParameterValue("Preheater1#DebugHeatExchangerOutTemp",
                preheater[0].getHeatNode(
                        PhasedCondenserNoMass.SECONDARY_OUT).getTemperature()
                - 273.15);
        outputValues.setParameterValue("Preheater2#DebugHeatExchangerOutTemp",
                preheater[1].getHeatNode(
                        PhasedCondenserNoMass.SECONDARY_OUT).getTemperature()
                - 273.15);
        outputValues.setParameterValue("Preheater3#DebugHeatExchangerOutTemp",
                preheater[2].getHeatNode(
                        PhasedCondenserNoMass.SECONDARY_OUT).getTemperature()
                - 273.15);
        outputValues.setParameterValue("Preheater1#DebugCondensateCoolerOutTemp",
                preheater[0].getHeatNode(
                        PhasedCondenserNoMass.SECONDARY_IN).getTemperature()
                - 273.15);
        outputValues.setParameterValue("Preheater2#DebugCondensateCoolerOutTemp",
                preheater[1].getHeatNode(
                        PhasedCondenserNoMass.SECONDARY_IN).getTemperature()
                - 273.15);

        // Flow to turbine and startup ejectors, this is displayed as main flow
        // to turbine system on turbine panel. Includes the steam dump valves.
        for (int idx = 0; idx < 2; idx++) {
            outputValues.setParameterValue(
                    "Turbine" + (idx + 1) + "#MainSteamFlow",
                    steamOutToTurbine[idx]);
        }
        for (int idx = 0; idx < 2; idx++) {
            outputValues.setParameterValue(
                    "Turbine" + (idx + 1) + "#MainSteamValveFlow",
                    turbineMainSteamValve[idx].getValveElement().getFlow());
        }
        // Get the HP out temperature directly from the heated steam mass.
        outputValues.setParameterValue("Turbine#HPOutTemp",
                turbineHighPressureOutMass.getTemperature() - 273.15);
        outputValues.setParameterValue("Turbine#LPInTemp",
                turbineLowPressureInMass.getTemperature() - 273.15);

        outputValues.setParameterValue("Turbine#DebugHPInTemp",
                turbineDebugHPInTemp - 273.15);
        outputValues.setParameterValue("Turbine#DebugHPOutTemp",
                turbineDebugHPOutTemp - 273.15);
        outputValues.setParameterValue("Turbine#DebugLPInTemp",
                turbineDebugLPInTemp - 273.15);

        outputValues.setParameterValue("Turbine#ReheaterOutTemp",
                reheaterOutTemperature - 273.15);
        outputValues.setParameterValue("Turbine#ReheaterOutQuality",
                reheaterOutQuality);

        outputValues.setParameterValue("Turbine#ReheaterLevel",
                turbineReheater.getPrimarySideReservoir()
                        .getFillHeight() * 100); // m to cm
        outputValues.setParameterValue("Turbine#ReheaterCondTemp",
                turbineReheater.getPrimarySideReservoir()
                        .getTemperature() - 273.15); // K to °C
        outputValues.setParameterValue("Turbine#ReheaterSteamInFlow",
                -turbineReheater.getPrimarySideCondenser().getFlow());
        outputValues.setParameterValue("Turbine#ReheaterTemperatureSetpoint",
                turbineHPOutSatTemp
                + setpointTurbineReheaterTemperature.getOutput()
                - 273.15);
        for (int idx = 0; idx < 2; idx++) {
            outputValues.setParameterValue(
                    "Turbine" + (idx + 1) + "#ReheaterToDAFlow",
                    turbineReheaterCondensateValve[idx]
                            .getValveElement().getFlow());
        }

        outputValues.setParameterValue("Turbine#HighPressureFlow",
                turbineHighPressureFirst.getFlow());
        outputValues.setParameterValue("Turbine#LowPressureFlow",
                turbineLowPressureStage[0].getFlow());

        for (int idx = 0; idx < 4; idx++) {
            outputValues.setParameterValue( // absolute pressure here
                    "Turbine" + (idx + 1) + "#LowPressurePressure",
                    turbineLowPressureStageOut[idx].getEffort() / 100000);
        }

        for (int idx = 0; idx < 2; idx++) {
            outputValues.setParameterValue(
                    "PRV" + (idx + 1) + "#ToPoolFlow",
                    pressureReliefValveToPool[idx]
                            .getValveElement().getFlow());
            outputValues.setParameterValue(
                    "PRV" + (idx + 1) + "#ToEnvironmentFlow",
                    pressureReliefValveToEnvironment[idx]
                            .getValveElement().getFlow());
        }
        outputValues.setParameterValue("BubblerPool#Level",
                bubblerPool.getFillHeight()); // this one uses meters?
        outputValues.setParameterValue("BubblerPool#Temperature",
                bubblerPool.getTemperature() - 273.15);
        for (int idx = 0; idx < 2; idx++) {
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#PVPressure",
                    eccsPressureVessel[idx].getEffort() / 100000 - 1.0); // rel
        }

        // Readings of the ECCS mnemonic. The flow out of a pressure vessel is
        // negative while the vessel is filled. The sums over several valves
        // give the flow in a common line of the mnemonic, which has no
        // element of its own in the model.
        for (int idx = 0; idx < 2; idx++) {
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#PVTemperature",
                    eccsPressureVessel[idx].getHeatHandler().getTemperature()
                    - 273.15);
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#PVOutFlow",
                    -eccsPvNode[idx].getFlow(eccsPressureVessel[idx]));
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#DrainFlow",
                    eccsDrainValve[idx].getValveElement().getFlow());
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#SteamToPoolFlow",
                    pressureReliefValveToPool[idx].getValveElement().getFlow()
                    + eccsPRValve[idx].getValveElement().getFlow());
            outputValues.setParameterValue(
                    "Loop" + (idx + 1) + "#EccsFeedFlow",
                    eccsFeedValve[idx][0].getValveElement().getFlow()
                    + eccsFeedValve[idx][1].getValveElement().getFlow()
                    + eccsFeedValve[idx][2].getValveElement().getFlow());
        }
        for (int idx = 0; idx < 3; idx++) {
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#PspPumpFlow",
                    eccsPspPump[idx].getDischargeValve().getFlow());
            outputValues.setParameterValue(
                    "ECCS" + (idx + 1) + "#CcsPumpFlow",
                    eccsCcsPump[idx].getDischargeValve().getFlow());
        }
        HeatNode[] pspPumpsInNodes = {bubblerPoolHeatOut[2],
            bubblerPoolHeatOut[3], bubblerPoolHeatOut[4]};
        AbstractElement[] pspPumpsInElements = {
            eccsPspCooler[0].getPrimarySide(),
            eccsPspCooler[1].getPrimarySide(),
            eccsPspCooler[2].getPrimarySide()};
        outputValues.setParameterValue("ECCS#PspPumpsInFlow",
                getOutflow(pspPumpsInNodes, pspPumpsInElements));
        outputValues.setParameterValue("ECCS#PspPumpsInTemp",
                getOutflowTemperature(pspPumpsInNodes, pspPumpsInElements));
        HeatNode[] ccsPumpsInNodes = {makeupStorageOut, makeupStorageOut,
            makeupStorageOut};
        AbstractElement[] ccsPumpsInElements = {
            eccsCcsPump[0].getSuctionValve(),
            eccsCcsPump[1].getSuctionValve(),
            eccsCcsPump[2].getSuctionValve()};
        outputValues.setParameterValue("ECCS#CcsPumpsInFlow",
                getOutflow(ccsPumpsInNodes, ccsPumpsInElements));
        outputValues.setParameterValue("ECCS#CcsPumpsInTemp",
                getOutflowTemperature(ccsPumpsInNodes, ccsPumpsInElements));
        HeatNode[] sprinklerOutNodes = {bubblerSprinklerPumpOut[0],
            bubblerSprinklerPumpOut[1]};
        AbstractElement[] sprinklerOutElements = {
            bubblerSprinklerCooler[0].getPrimarySide(),
            bubblerSprinklerCooler[1].getPrimarySide()};
        outputValues.setParameterValue("Bubbler#SprinklerOutFlow",
                getOutflow(sprinklerOutNodes, sprinklerOutElements));
        outputValues.setParameterValue("Bubbler#SprinklerOutTemp",
                getOutflowTemperature(sprinklerOutNodes, sprinklerOutElements));
        // </editor-fold>
    }

    /**
     * Adds an alarm monitor that raises HIGH1 when a control valve on automatic
     * has reached an opening of 98 %. A valve on manual operation raises no
     * alarm, because the operator has chosen its position. Called during the
     * alarm definitions in init().
     * <p>
     * LLM code generated with Claude Opus 5.6
     *
     * @param alarm Name of the alarm
     * @param valve Control valve
     * @param controller Controller of this valve
     */
    private void addValvePositionAlarm(String alarm, BaseAutomatedValve valve,
            AbstractController controller) {
        ValueAlarmMonitor am = new ValueAlarmMonitor();
        am.setName(alarm);
        am.addInputProvider(() -> {
            if (controller.isManualMode()) {
                return 0.0;
            }
            return valve.getOpening();
        });
        am.defineAlarm(98.0, AlarmState.HIGH1);
        am.registerAlarmManager(alarmManager);
        alarmUpdater.submit(am);
    }

    /**
     * Updates the alarms that describe the condition of a component instead of
     * the level of a value, which are the closed feed valves of the ECCS, the
     * missing readiness of the ECCS pressure vessels and the broken burst disc
     * of the reactor. Called from run() in each cycle.
     * <p>
     * Each pressure vessel is connected to both loops, where it uses the feed
     * line with its own number. A loop is ready as long as one vessel can feed
     * it, which needs a control valve on automatic and an open feed valve in
     * the same line.
     * <p>
     * LLM code generated with Claude Opus 5.6
     */
    private void updateComponentAlarms() {
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 3; jdx++) {
                updateComponentAlarm(
                        "ECCS" + (idx + 1) + (jdx + 1) + "FeedValve",
                        AlarmState.CLOSED, isEccsFeedValveClosed(idx, jdx));
            }
            boolean vesselReady = false;
            for (int jdx = 0; jdx < 2; jdx++) {
                if (!eccsPvValve[idx][jdx].getController().isManualMode()
                        && !isEccsFeedValveClosed(idx, jdx)) {
                    vesselReady = true;
                }
            }
            updateComponentAlarm("ECCSLoop" + (idx + 1) + "PV",
                    AlarmState.NOT_READY, !vesselReady);
        }
        updateComponentAlarm("OverpressureRelief", AlarmState.DAMAGED,
                reactorBurstDisc);
    }

    /**
     * Fires an alarm with only one possible state if its condition has changed.
     * The alarm manager is asked for the previous condition, so that the alarm
     * is fired again after the alarms were cleared by loading a save game.
     * <p>
     * LLM code generated with Claude Opus 5.6
     *
     * @param alarm Name of the alarm
     * @param state State of the alarm while its condition is present
     * @param present true while the condition is present
     */
    private void updateComponentAlarm(String alarm, AlarmState state,
            boolean present) {
        if (alarmManager.isAlarmActive(alarm, state) == present) {
            return;
        }
        if (present) {
            alarmManager.fireAlarm(alarm, state, false);
        } else {
            alarmManager.fireAlarm(alarm, AlarmState.NONE, false);
        }
    }

    private boolean isEccsFeedValveClosed(int loopIdx, int lineIdx) {
        return eccsFeedValve[loopIdx][lineIdx].getOpening()
                <= VALVE_CLOSED_OPENING;
    }

    /**
     * Breaks the burst disc of the reactor. Called from MainLoop when the
     * reactor explodes, because run() is not called anymore from then on.
     * <p>
     * LLM code generated with Claude Opus 5.6
     */
    public void breakReactorBurstDisc() {
        reactorBurstDisc = true;
    }

    /**
     * A helper function for control loops. If two parallel valves are on auto
     * mode, it is preferred for them to be on the same position. This function
     * can be called from the control loop and it will return a correction value
     * if both provided valves are on automatic mode.
     *
     * @param thisValve The valve for which the control loop is designed
     * @param otherValve The other valve which position is to be checked.
     * @return Balance correction factor which can be fed to the controller
     * input variable. It will return 0.0 if the other valve is in manual mode.
     * Value is between -1.0 and +1.0
     */
    private static double getPosDiffForBalance(BaseAutomatedValve thisValve,
            BaseAutomatedValve otherValve) {
        // its sufficient to check the other valve as this valve is only using
        // this thing when it's in auto mode.
        boolean otherIsManual = true;
        // its a bit tricky as we dont have an interface, we need to check what
        // kind of valve it is and cast it.
        if (otherValve instanceof PhasedValveControlled) {
            otherIsManual = ((PhasedValveControlled) otherValve)
                    .getController().isManualMode();
        } else if (otherValve instanceof HeatValveControlled) {
            otherIsManual = ((HeatValveControlled) otherValve)
                    .getController().isManualMode();
        }
        if (otherIsManual) {
            return 0.0;
        }
        // return difference between valves as -1..1 value
        return (otherValve.getOpening() - thisValve.getOpening()) / 100.0;
    }

    @Override
    public void updateNotification(String propertyName) {

    }

    /**
     * Determines how much of the natural circulation is left besides the forced
     * circulation of the main circulation pumps. The friction of the model is
     * linear, while it rises with the square of the flow in the real loop. The
     * thermal lift is therefore much larger than the real one to get a realistic
     * natural circulation and must not be added to the head of the pumps.
     * <p>
     * The forced flow is calculated only from the pump efforts and the
     * resistances that the solver will use in this cycle and not from its
     * results, so the thermal lift gets no feedback from the previous cycle.
     * <p>
     * LLM code generated with Claude Opus 5.5.
     *
     * @param idx Index of the loop, 0 or 1
     * @return 1.0 without pumps, 0.0 if they deliver the flow of full load
     */
    private double calculateForcedFlowFactor(int idx) {
        // The pumps with their valves are parallel sources with an inner
        // resistance, the bypass is parallel to them. A closed valve has an
        // infinite resistance, so a pump behind it does not contribute.
        double conductance = 1 / loopBypass[idx].getValveElement()
                .getResistance();
        double sourceFlow = 0.0;
        for (int jdx = 0; jdx < 4; jdx++) {
            double pumpConductance = 1
                    / (loopMcpAssembly[idx][jdx].getSuctionValve()
                            .getResistance()
                    + loopMcpAssembly[idx][jdx].getDischargeValve()
                            .getResistance()
                    + loopTrimValve[idx][jdx].getValveElement()
                            .getResistance());
            conductance += pumpConductance;
            sourceFlow += pumpConductance * loopMcpAssembly[idx][jdx]
                    .getPumpEffortSource().getEffort();
        }
        // The fuel channels have 293.1 Pa/kg*s per loop. With three pumps and
        // open trim valves, the result is 5643 kg/s, which has to be above the
        // limit of 5600 kg/s to have no natural circulation on full load.
        double forcedFlow = sourceFlow / (1 + conductance
                * (loopDownflow[idx].getResistance() + 293.1));
        return Math.max(0.0, 1 - forcedFlow / 5600);
    }

    @Override
    public void handleAction(ActionCommand ac) {
        // <editor-fold defaultstate="collapsed" desc="Receive and process control commands from controller (GUI)">
        coolantAuxPump.handleAction(ac);
        coolantMainToAux.handleAction(ac);
        for (int idx = 0; idx < 4; idx++) {
            coolantMainPumps[idx].handleAction(ac);
        }

        if (ac.getPropertyName().startsWith("Loop")) {
            if (setpointDrumPressure.handleAction(ac)) {
                return;
            }
            if (setpointDrumPressureOffset.handleAction(ac)) {
                return;
            }
            // property name is smtn like this: Loop2#mcp3ValveDischarge
            if (ac.getPropertyName().substring(6, 9).equals("mcp")) {
                int idx = Character.getNumericValue(
                        ac.getPropertyName().charAt(4)) - 1;
                int jdx = Character.getNumericValue(
                        ac.getPropertyName().charAt(9)) - 1;
                if (idx >= 0 && idx <= 3 && jdx >= 0 && jdx <= 3) {
                    String command = ac.getPropertyName()
                            .substring(10, ac.getPropertyName().length());
                    if (!loopMcpAssembly[idx][jdx].handleAction(ac)) {
                        loopTrimValve[idx][jdx].handleAction(ac);
                    }
                }
                return;
            }
            switch (ac.getPropertyName()) {
                case "Loop1#Bypass":
                    boolean allowOpening = true;
                    // all 4 mcps must be closed to allow bypass valve to open.
                    /* for (int idx = 0; idx < 4; idx++) {
                        if (loopMcpAssembly[0][idx].getDischargeValve()
                                .getOpening() > 1.0) {
                            allowOpening = false;
                            break;
                        }
                    } */
                    // deactivated for more fun, finally it works.
                    if ((boolean) ac.getValue()) {
                        if (allowOpening) {
                            loopBypass[0].handleAction(ac);
                        }
                    } else {
                        loopBypass[0].handleAction(ac);
                    }
                    break;
                case "Loop2#Bypass":
                    allowOpening = true;
                    // all 4 mcps must be closed to allow bypass valve to open.
                    /* for (int idx = 0; idx < 4; idx++) {
                        if (loopMcpAssembly[1][idx].getDischargeValve()
                                .getOpening() > 1.0) {
                            allowOpening = false;
                            break;
                        }
                    } */
                    if ((boolean) ac.getValue()) {
                        if (allowOpening) {
                            loopBypass[1].handleAction(ac);
                        }
                    } else {
                        loopBypass[1].handleAction(ac);
                    }
                    break;
                case "Loop1#DrumLevelSetpoint":
                    setpointDrumLevel[0].handleAction(ac);
                    break;
                case "Loop2#DrumLevelSetpoint":
                    setpointDrumLevel[1].handleAction(ac);
                    break;
                case "Loop#TrimAllMcp":
                    // This command shuts all trim valves from all active MCP
                    // to 40 % immediately. Used to avoid caviation in 
                    // emergency situations. It could be done manually but this
                    // takes too much time and usually there would be more 
                    // people in a control room to handle this, so we have a 
                    // helpful command for this issue.
                    for (int idx = 0; idx < 2; idx++) {
                        for (int jdx = 0; jdx < 4; jdx++) {
                            if (loopMcpAssembly[idx][jdx].isPumpInOperation()
                                    && loopTrimValve[idx][jdx].getOpening()
                                    > 41.0) {
                                loopTrimValve[idx][jdx].operateSetOpening(40.0);
                            }
                        }
                    }
            }
        } else if (ac.getPropertyName().startsWith("Blowdown")) {
            for (int idx = 0; idx < 2; idx++) {
                if (blowdownCooldownPumps[idx].handleAction(ac)) {
                    return;
                }
                if (blowdownValveFromDrum[idx].handleAction(ac)) {
                    return;
                }
                if (blowdownValveFromLoop[idx].handleAction(ac)) {
                    return;
                }
                if (blowdownReturnValve[idx].handleAction(ac)) {
                    return;
                }
            }

            if (blowdownValvePassiveFlow.handleAction(ac)) {
                return;
            } else if (blowdownValvePumpsToRegenerator.handleAction(ac)) {
                return;
            } else if (blowdownValvePumpsToCooler.handleAction(ac)) {
                return;
            } else if (blowdownValveRegeneratorToCooler.handleAction(ac)) {
                return;
            } else if (blowdownValveTreatmentBypass.handleAction(ac)) {
                return;
            } else if (blowdownValveRegeneratorToCooler.handleAction(ac)) {
                return;
            } else if (blowdownValveRegeneratedToDrums.handleAction(ac)) {
                return;
            } else if (blowdownValveDrain.handleAction(ac)) {
                return;
            }

            switch (ac.getPropertyName()) {
                case "Blowdown#ValveCoolant":
                    blowdownValveCoolant.handleAction(ac);
                    break;

                case "Blowdown#Balance_ControlCommand":
                    if (ac.getValue().equals(ControlCommand.AUTOMATIC)) {
                        blowdownBalanceControlLoop.setManualMode(false);
                    } else if (ac.getValue().equals(
                            ControlCommand.MANUAL_OPERATION)) {
                        blowdownBalanceControlLoop.setManualMode(true);
                    }
                    break;
            }
        } else if (ac.getPropertyName().startsWith("Feedwater")) {
            //                                  01234567890123456789
            // Feedwater Pumps commands:        Feedwater1#Pump1#ValveDischarge
            if (ac.getPropertyName().substring(11, 15).equals("Pump")) {
                int idx = Character.getNumericValue(
                        ac.getPropertyName().charAt(9)) - 1;
                int jdx = Character.getNumericValue(
                        ac.getPropertyName().charAt(15)) - 1;
                if (idx >= 0 && idx <= 1 && jdx >= 0 && jdx <= 1) {
                    String command = ac.getPropertyName()
                            .substring(16, ac.getPropertyName().length());
                    if (feedwaterPump[idx][jdx].handleAction(ac)) {
                        return;
                    }
                }
            }
            if (feedwaterPump3.handleAction(ac)) {
                return;
            }
            // level regulation valves (those include control elements)
            for (int idx = 0; idx < 2; idx++) {
                for (int jdx = 0; jdx < 3; jdx++) {
                    if (feedwaterFlowRegulationValve[idx][jdx]
                            .handleAction(ac)) {
                        return;
                    }
                }
            }
            // Shutoff valves
            for (int idx = 0; idx < 2; idx++) {
                for (int jdx = 0; jdx < 3; jdx++) {
                    if (feedwaterShutoffValve[idx][jdx]
                            .handleAction(ac)) {
                        return;
                    }
                }
            }
            for (int idx = 0; idx < 2; idx++) {
                if (feedwaterSparePumpInValve[idx].handleAction(ac)) {
                    return;
                }
                if (feedwaterSparePumpOutValve[idx].handleAction(ac)) {
                    return;
                }
                if (feedwaterStartupReductionValve[idx].handleAction(ac)) {
                    return;
                }
                if (feedwaterMinFlowValve[idx].handleAction(ac)) {
                    return;
                }
            }
        } else if (ac.getPropertyName().startsWith("Deaerator")) {
            setpointDAPressure[0].handleAction(ac);
            setpointDAPressure[1].handleAction(ac);
            setpointDALevel[0].handleAction(ac);
            setpointDALevel[1].handleAction(ac);
            deaeratorDrain[0].handleAction(ac);
            deaeratorDrain[1].handleAction(ac);
            deaeratorSteamInRegValve[0].handleAction(ac);
            deaeratorSteamInRegValve[1].handleAction(ac);
            deaeratorSteamFromMain[0].handleAction(ac);
            deaeratorSteamFromMain[1].handleAction(ac);
            deaeratorVent[0].handleAction(ac);
            deaeratorVent[1].handleAction(ac);

        } else if (ac.getPropertyName().startsWith("AuxCond")) {
            for (int idx = 0; idx < 2; idx++) {
                auxCondSteamValve[idx].handleAction(ac);
                auxCondCondensateValve[idx].handleAction(ac);
                auxCondPumps[idx].handleAction(ac);
                setpointAuxCondLevel[idx].handleAction(ac);
                auxCondCoolantValve[idx].handleAction(ac);
            }
            auxCondBypass.handleAction(ac);
            auxCondValveToHotwell.handleAction(ac);
            auxCondValveToDrain.handleAction(ac);
        } else if (ac.getPropertyName().startsWith("Condensation")) {
            for (int idx = 0; idx < 3; idx++) {
                condensationHotwellPump[idx].handleAction(ac);
                condensationCondensatePump[idx].handleAction(ac);
            }
            for (int idx = 0; idx < 2; idx++) {
                condensationValveToDA[idx].handleAction(ac);
            }
            condensationMinFlowValve.handleAction(ac);
            condensationBoosterBypass.handleAction(ac);
        } else if (ac.getPropertyName().startsWith("Ejector")) {
            for (int idx = 0; idx < 2; idx++) {
                ejectorStartup[idx].handleAction(ac);
            }
            // Todo: More valves here, there are only those so far which do work
            for (int idx = 0; idx < 3; idx++) {
                ejectorMainSteamValve[idx].handleAction(ac);
                ejectorMainCondensateValve[idx].handleAction(ac);
                ejectorMainFlowIn[idx].handleAction(ac);
                ejectorMainFlowOut[idx].handleAction(ac);
                ejectorSuctionValve[idx].handleAction(ac);
            }
            ejectorMainBypass.handleAction(ac);
        } else if (ac.getPropertyName().startsWith("Polish")) {
            if (ac.getPropertyName().equals(
                    "Polishing#RegenerationControlCommand")) {
                switchPolishingAutomatic(
                        ac.getValue().equals(ControlCommand.AUTOMATIC));
                return;
            }
            // Includes both prefixes, "Polishing#" and "Polisher1#".
            polishingIntakeValve.handleAction(ac);
            polishingOutletValve.handleAction(ac);
            polishingBypass.handleAction(ac);
            polishingToStorageValve.handleAction(ac);
            for (CondensatePolisher polisher : condensatePolisher) {
                polisher.handleAction(ac);
            }
        } else if (ac.getPropertyName().startsWith("Bubbler")) {
            for (int idx = 0; idx < 2; idx++) {
                bubblerSprinklerPump[idx].handleAction(ac);
                bubblerSprinklerCoolerValve[idx].handleAction(ac);
            }
        } else if (ac.getPropertyName().equals("ECCS#ManuallyOpenFeeds3")) {
            // A repeated action does not restart the running delay.
            if (eccsFeedOpenCountdown == 0) {
                eccsFeedOpenCountdown = ECCS_FEED_OPEN_DELAY_CYCLES;
            }
        } else if (ac.getPropertyName().startsWith("ECCS")) {
            for (int idx = 0; idx < 2; idx++) {
                for (int jdx = 0; jdx < 3; jdx++) {
                    eccsFeedValve[idx][jdx].handleAction(ac);
                    eccsPspPumpValve[idx][jdx].handleAction(ac);
                }
            }
            for (int idx = 0; idx < 3; idx++) {
                eccsPspPump[idx].handleAction(ac);
                eccsPspCoolantValve[idx].handleAction(ac);
            }
            for (int idx = 0; idx < 2; idx++) {
                for (int jdx = 0; jdx < 3; jdx++) {
                    eccsCcsPumpValve[idx][jdx].handleAction(ac);
                }
            }
            for (int idx = 0; idx < 3; idx++) {
                eccsCcsPump[idx].handleAction(ac);
            }
            eccsPvFillPump.handleAction(ac);
            for (int idx = 0; idx < 2; idx++) {
                eccsPvFillValve[idx].handleAction(ac);
                for (int jdx = 0; jdx < 2; jdx++) {
                    eccsPvValve[idx][jdx].handleAction(ac);
                }
                eccsFPFillValve[idx].handleAction(ac);
                eccsPRValve[idx].handleAction(ac);
                eccsDrainValve[idx].handleAction(ac);
                eccsDrainCoolerValve[idx].handleAction(ac);

            }
        } else {
            // Main Steam shutoff valve commands from GUI
            switch (ac.getPropertyName()) {
                case "Main1#SteamShutoffValve" ->
                    mainSteamShutoffValve[0].handleAction(ac);
                case "Main2#SteamShutoffValve" ->
                    mainSteamShutoffValve[1].handleAction(ac);
            }
            mainSteamDump[0].handleAction(ac);
            mainSteamDump[1].handleAction(ac);
            hotwellFillValve.handleAction(ac);
            hotwellDrainValve.handleAction(ac);
            setpointHotwellUpperLevel.handleAction(ac);
            setpointHotwellLowerLevel.handleAction(ac);
            makeupPumps[0].handleAction(ac);
            makeupPumps[1].handleAction(ac);
            makeupFillValve.handleAction(ac);
            makeupDrainValve.handleAction(ac);

            preheaterCondensateValve[0].handleAction(ac);
            preheaterCondensateValve[1].handleAction(ac);
            preheaterCondensateValve[2].handleAction(ac);

            for (int idx = 0; idx < 2; idx++) {
                turbineTripValve[idx].handleAction(ac);
                turbineStartupSteamValve[idx].handleAction(ac);
                turbineMainSteamValve[idx].handleAction(ac);
                turbineReheaterSteamValve[idx].handleAction(ac);
            }
            turbineHighPressureTapValve.handleAction(ac);
            turbineReheaterTripValve.handleAction(ac);
            turbineReheaterTrimValve.handleAction(ac);
            turbineReheaterCondensateValve[0].handleAction(ac);
            turbineReheaterCondensateValve[1].handleAction(ac);
            turbineReheaterCondensateDrain.handleAction(ac);
            turbineLowPressureTripValve.handleAction(ac);
            for (int idx = 0; idx < 4; idx++) {
                turbineLowPressureTapValve[idx].handleAction(ac);
            }
            setpointTurbineReheaterTemperature.handleAction(ac);
            setpointTurbineReheaterLevel.handleAction(ac);

            if (ac.getPropertyName().equals("Main#StartupPressureSetpoint")) {
                startupPressureSetpointActive = (boolean) ac.getValue();
            }

            for (int idx = 0; idx < 3; idx++) {
                setpointPreheaterLevel[idx].handleAction(ac);
            }
        }
        // </editor-fold>
    }

    /**
     * Called from the turbine protection system on turbine trip action, this
     * handles the part which is defined here in the thermal layout.
     */
    public void turbineTrip() {
        turbineReheaterTripValve.operateCloseValve();
        turbineTripValve[0].operateCloseValve();
        turbineTripValve[1].operateCloseValve();
        turbineLowPressureTripValve.operateCloseValve();

        // Close all turbine reg valves here, they would be closed by safety 
        // if the trip is enforced but for manual trip, this has to be done
        // manually here.
        for (int idx = 0; idx < 2; idx++) {
            turbineStartupSteamValve[idx].getController().setManualMode(true);
            turbineStartupSteamValve[idx].operateCloseValve();
            turbineMainSteamValve[idx].getController().setManualMode(true);
            turbineMainSteamValve[idx].operateCloseValve();
            turbineReheaterSteamValve[idx].getController().setManualMode(true);
            turbineReheaterSteamValve[idx].operateCloseValve();
        }
    }

    /**
     * Returns the pressure setpoint for any given thermal power. The setpoint
     * is lower for startup according to some report.
     *
     * @param thermalPower
     * @return
     */
    public double getPressureSetpoint(double thermalPower) {
        if (thermalPower <= PRESSURE_SETPOINT_POWER_START) {
            return PRESSURE_SETPOINT_LOWER;
        }
        if (thermalPower >= PRESSURE_SETPOINT_POWER_END) {
            return PRESSURE_SETPOINT_UPPER;
        }
        return PRESSURE_SETPOINT_M
                * (thermalPower - PRESSURE_SETPOINT_POWER_START)
                + PRESSURE_SETPOINT_LOWER;
    }

    /**
     * Returns the pressure setpoint for the bypass valves. This setpoint is
     * slightly higher and reaches a little further to have the turbine control
     * the pressure and close the bypass on auto mode.
     *
     * @param thermalPower
     * @return
     */
    public double getPressureSetpointBypass(double thermalPower) {
        if (thermalPower <= PRESSURE_SETPOINT_POWER_START) {
            return PRESSURE_SETPOINT_LOWER;
        }
        if (thermalPower >= PRESSURE_SETPOINT_BYPASS_POWEREND) {
            return PRESSURE_SETPOINT_UPPER + PRESSURE_SETPOINT_BYPASS_OFFSET;
        }
        // same interpolation as above, but it is slightly longer.
        return PRESSURE_SETPOINT_M
                * (thermalPower - PRESSURE_SETPOINT_POWER_START)
                + PRESSURE_SETPOINT_LOWER;
    }

    /**
     * Called by the turbine setpoint to check if the turbine startup valves are
     * currently in automatic mode. This is used to make a follow up on the
     * setpoint generator value.
     *
     * @return true if one of both startup valves is in auto mode
     */
    public boolean isTurbineStartupValveAutomatic() {
        return !turbineStartupSteamValve[0].getController().isManualMode()
                || !turbineStartupSteamValve[1].getController().isManualMode();
    }

    /**
     * Switches the automatic regeneration of the condensate polishing on or
     * off. It always starts with the step WAITING, so that switching it off
     * and on again resets the step sequence. Switching it off stops neither a
     * valve that is already moving nor a regeneration that has been started.
     * <p>
     * It is only switched on if one line is in service while the other one is
     * ready with a load below POLISHING_AUTOMATIC_FRESH_LOAD. Otherwise it
     * would wait without any feedback for a switchover that can never happen,
     * for example in the initial state with line 2 at a load of 57 %. A refused
     * command has no effect, which the operator notices by the light that
     * stays off.
     * <p>
     * LLM code generated with Claude Opus 5.6
     *
     * @param active true to switch it on
     */
    private void switchPolishingAutomatic(boolean active) {
        if (active && polishingAutomaticActive) {
            return;
        }
        polishingAutomaticActive = active
                && (isPolishingLineFreshAndReady(0)
                && condensatePolisher[1].isOperational()
                || isPolishingLineFreshAndReady(1)
                && condensatePolisher[0].isOperational());
        polishingAutomaticStep = PolishingAutomaticStep.WAITING;
    }

    /**
     * Tells whether a polishing line stands by to replace the other one.
     * <p>
     * LLM code generated with Claude Opus 5.6
     *
     * @param idx Index of the line
     * @return true if the line is fresh, out of service and not being
     * regenerated
     */
    private boolean isPolishingLineFreshAndReady(int idx) {
        return !condensatePolisher[idx].isOperational()
                && condensatePolisher[idx].isReadyForService()
                && condensatePolisher[idx].getLoad()
                < POLISHING_AUTOMATIC_FRESH_LOAD;
    }

    /**
     * Tells whether the automatic regeneration may stay active while it is
     * waiting.
     * <p>
     * LLM code generated with Claude Opus 5.6
     *
     * @return false if no line or both lines are in service, or if both lines
     * are spent
     */
    private boolean isPolishingAutomaticPossible() {
        if (condensatePolisher[0].isOperational()
                == condensatePolisher[1].isOperational()) {
            return false;
        }
        return condensatePolisher[0].getLoad() <= POLISHING_AUTOMATIC_SPENT_LOAD
                || condensatePolisher[1].getLoad()
                <= POLISHING_AUTOMATIC_SPENT_LOAD;
    }

    /**
     * Runs one cycle of the automatic regeneration of the condensate
     * polishing, which replaces a spent line in service by the fresh one and
     * regenerates it afterwards.
     * <p>
     * It only acts if one line is spent while the other one is fresh, for which
     * switchPolishingAutomatic requires a fresh line before it is switched on.
     * <p>
     * LLM code generated with Claude Opus 5.6
     */
    private void runPolishingAutomatic() {
        if (polishingAutomaticActive) {
            CondensatePolisher spent = condensatePolisher[polishingSpentLine];
            CondensatePolisher fresh
                    = condensatePolisher[1 - polishingSpentLine];
            // The valve commands are repeated in each cycle, because a valve
            // discards a command while its safety condition is missing.
            switch (polishingAutomaticStep) {
                case WAITING -> {
                    if (isPolishingAutomaticPossible()) {
                        decidePolishingAutomatic();
                    } else {
                        polishingAutomaticActive = false;
                    }
                }
                case OPEN_FRESH_OUTLET -> {
                    fresh.getOutletValve().operateOpenValve();
                    if (fresh.getOutletValve().getOpening() >= 100.0) {
                        polishingAutomaticStep
                                = PolishingAutomaticStep.OPEN_FRESH_INTAKE;
                    }
                }
                case OPEN_FRESH_INTAKE -> {
                    fresh.getOutletValve().operateOpenValve();
                    fresh.getIntakeValve().operateOpenValve();
                    if (fresh.getOutletValve().getOpening() >= 100.0
                            && fresh.getIntakeValve().getOpening() >= 100.0) {
                        polishingAutomaticStep
                                = PolishingAutomaticStep.CLOSE_SPENT_INTAKE;
                    }
                }
                case CLOSE_SPENT_INTAKE -> {
                    spent.getIntakeValve().operateCloseValve();
                    if (spent.getIntakeValve().getOpening() <= 0) {
                        polishingAutomaticStep
                                = PolishingAutomaticStep.CLOSE_SPENT_OUTLET;
                    }
                }
                case CLOSE_SPENT_OUTLET -> {
                    spent.getIntakeValve().operateCloseValve();
                    spent.getOutletValve().operateCloseValve();
                    if (spent.getIntakeValve().getOpening() <= 0
                            && spent.getOutletValve().getOpening() <= 0) {
                        spent.startRegeneration();
                        polishingAutomaticStep
                                = PolishingAutomaticStep.REGENERATE_SPENT;
                    }
                }
                case REGENERATE_SPENT -> {
                    if (spent.isReadyForService()) {
                        polishingAutomaticStep = PolishingAutomaticStep.WAITING;
                    }
                }
            }
        }

        ControlCommand state = ControlCommand.MANUAL_OPERATION;
        if (polishingAutomaticActive) {
            state = ControlCommand.AUTOMATIC;
        }
        if (state != sentPolishingControlState) {
            controller.propertyChange(new PropertyChangeEvent(
                    this, "Polishing#RegenerationControlState",
                    sentPolishingControlState, state));
            sentPolishingControlState = state;
        }
    }

    /**
     * Leaves the step WAITING if one line is spent and the other one is fresh.
     * If the spent line is already out of service, the lines do not have to be
     * switched and it is only regenerated.
     * <p>
     * LLM code generated with Claude Opus 5.6
     */
    private void decidePolishingAutomatic() {
        // The operator can start a regeneration by hand in the step WAITING,
        // which has to be finished first.
        if (!condensatePolisher[0].isReadyForService()
                || !condensatePolisher[1].isReadyForService()) {
            return;
        }
        for (int idx = 0; idx < 2; idx++) {
            if (condensatePolisher[idx].getLoad()
                    > POLISHING_AUTOMATIC_SPENT_LOAD
                    && condensatePolisher[1 - idx].getLoad()
                    < POLISHING_AUTOMATIC_FRESH_LOAD) {
                polishingSpentLine = idx;
                if (condensatePolisher[idx].isOperational()) {
                    polishingAutomaticStep
                            = PolishingAutomaticStep.OPEN_FRESH_OUTLET;
                } else {
                    // This also closes a single valve that is still open and
                    // would prevent the regeneration.
                    polishingAutomaticStep
                            = PolishingAutomaticStep.CLOSE_SPENT_INTAKE;
                }
            }
        }
    }

    @Override
    public void saveTo(SaveGame save) {
        save.addSolverState(solver.toString(),
                solver.getCurrentNetworkCondition());
        save.addRunnerState("thermalLayout",
                runner.getCurrentAutomationCondition());
        save.setCondenserVacuum(condenserVacuum.getOutput());
        save.saveCavitationState(mcpCavitaionState);
        save.saveBoosterCavitationState(boosterCavitationState);
        save.setBlowdownBalanceActive(
                !blowdownBalanceControlLoop.isManualMode());
        save.setTurbineHPOutSatTemp(turbineHPOutSatTemp);
        save.setStartupPressureSetpointActive(startupPressureSetpointActive);
        save.setReactorBurstDisc(reactorBurstDisc);
        for (CondensatePolisher polisher : condensatePolisher) {
            polisher.saveTo(save);
        }
        if (polishingAutomaticActive) {
            save.setPolishingAutomatic(polishingAutomaticStep.name(),
                    polishingSpentLine);
        }
    }

    @Override
    public void load(SaveGame save) {
        solver.setNetworkInitialCondition(
                save.getSolverState(solver.toString()));
        runner.setRunnablesAutomationCondition(
                save.getRunnerState("thermalLayout"));
        // The limit belongs to the state before loading and is set again in the
        // next cycle, it must not change the loaded value.
        condenserVacuum.setMinOutput(0);
        condenserVacuum.forceOutputValue(save.getCondenserVacuum());
        save.writeCavitationState(mcpCavitaionState);
        save.writeBoosterCavitationState(boosterCavitationState);
        blowdownBalanceControlLoop.setManualMode(
                !save.isBlowdownBalanceActive());
        oldBalanceControlState = null; // reset to refire property change
        turbineHPOutSatTemp = save.getTurbineHPOutSatTemp();
        startupPressureSetpointActive = save.isStartupPressureSetpointActive();
        // force property change event with this:
        oldStartupPressureSetpointActive = !startupPressureSetpointActive;
        startupPressureSetpointAlarmFired = false;
        reactorBurstDisc = save.isReactorBurstDisc();
        for (CondensatePolisher polisher : condensatePolisher) {
            polisher.load(save);
        }
        polishingAutomaticActive = save.getPolishingAutomaticStep() != null;
        polishingAutomaticStep = PolishingAutomaticStep.WAITING;
        if (polishingAutomaticActive) {
            polishingAutomaticStep = PolishingAutomaticStep.valueOf(
                    save.getPolishingAutomaticStep());
            polishingSpentLine = save.getPolishingAutomaticLine();
        }
        sentPolishingControlState = null; // reset to refire property change
        // A manual opening that was requested before loading must not open the
        // valves of the loaded state.
        eccsFeedOpenCountdown = 0;

        // Reset all alarm value monitors so they will re-fire their alarms on
        // loading. Alarms will be cleared and as those alarm value monitors 
        // work on monitoring changes only, they need to be triggered here.
        alarmUpdater.clearAlarmUpdaters();
    }

    /**
     * Returns the temperature of the coolant that leaves a cooler into the
     * common sink node of the coolant system. The sprinkler coolers, the
     * coolers of the PSP pumps and the drum drain coolers have no outlet node
     * of their own, so that the temperature of the sink node would be the
     * mixed temperature of all consumers. The node holds the temperature of
     * the flow from each connected element, which is the outlet temperature of
     * that cooler. Without a flow through the cooler, the node has no
     * temperature for it, and the temperature of the coolant origin is
     * returned instead, because the standing water takes the temperature of
     * the coolant supply. Called from run to set the output values of the
     * coolant mnemonic.
     *
     * LLM code generated with Claude Opus 5.5
     *
     * @param coolerSecondarySide secondary side of the cooler, which is the
     * element that is connected to the sink node
     * @return outlet temperature in °C
     */
    private double getCoolerOutTemperature(AbstractElement coolerSecondarySide) {
        if (coolantSinkNode.temperatureUpdated(coolerSecondarySide)
                && !coolantSinkNode.noTemperature(coolerSecondarySide)) {
            return coolantSinkNode.getTemperature(coolerSecondarySide)
                    - 273.15;
        }
        return coolantOriginNode.getTemperature() - 273.15;
    }

    /**
     * Sums up the flows from nodes into elements, which together form one
     * collecting line of a mnemonic display without an element of their own
     * in the model. Nodes and elements are paired by their index, so that a
     * node appears several times when several elements take water from it.
     * Flows from an element into its node count as negative. Used together
     * with getOutflowTemperature for the readings of the ECCS mnemonic.
     * <p>
     * LLM code generated with Claude Opus 5.5
     *
     * @param nodes Nodes from which the water flows
     * @param elements Elements that take the water, one for each node
     * @return Sum of the flows in kg/s
     */
    private double getOutflow(HeatNode[] nodes, AbstractElement[] elements) {
        double flow = 0.0;
        for (int idx = 0; idx < nodes.length; idx++) {
            flow += nodes[idx].getFlow(elements[idx]);
        }
        return flow;
    }

    /**
     * Calculates the temperature that a sensor in a collecting line would
     * measure, which is the temperature of the water that flows from the
     * nodes into the elements, weighted with the flow into each element. The
     * pairs of nodes and elements are the same as for getOutflow. Flows from
     * an element back into its node are not part of the measured line and are
     * ignored. As the temperature of standing water in a line is not measured,
     * NaN is returned while less than 0.1 kg/s flows, which the mnemonic
     * displays as a missing value.
     * <p>
     * LLM code generated with Claude Opus 5.5
     *
     * @param nodes Nodes from which the water flows
     * @param elements Elements that take the water, one for each node
     * @return Temperature in °C or NaN without flow
     */
    private double getOutflowTemperature(HeatNode[] nodes,
            AbstractElement[] elements) {
        double weightedTemperatureSum = 0.0;
        double flowSum = 0.0;
        for (int idx = 0; idx < nodes.length; idx++) {
            double flow = nodes[idx].getFlow(elements[idx]);
            if (flow > 0.0) {
                weightedTemperatureSum += flow * nodes[idx].getTemperature();
                flowSum += flow;
            }
        }
        if (flowSum < 0.1) {
            return Double.NaN;
        }
        return weightedTemperatureSum / flowSum - 273.15;
    }

    /**
     * Calculates the control error of a valve that feeds an ECCS line from feed
     * pump 3 or from a pressure vessel. It is the level error of the steam
     * drum, but the valve may only open while the source has a higher pressure
     * than the line, and it closes when the pressure of the line is higher.
     * <p>
     * LLM code generated with Claude Opus 5.6
     *
     * @param source Node of feed pump 3 or of the pressure vessel
     * @param line Node at the beginning of the ECCS line
     * @param loop Index of the loop that is fed by the line
     * @param openPressure Pressure difference between source and line in Pa
     * from which the valve may open
     * @return Control error in cm for the two-point controller
     */
    private double getEccsFillError(HeatNode source, HeatNode line, int loop,
            double openPressure) {
        // Both pressures are not calculated yet in the first cycle.
        if (!source.effortUpdated() || !line.effortUpdated()) {
            return ECCS_FILL_CLOSE_ERROR;
        }
        double pressureDifference = source.getEffort() - line.getEffort();
        if (pressureDifference < -ECCS_FILL_PRESSURE_BAND) {
            return ECCS_FILL_CLOSE_ERROR;
        }
        double levelError = setpointDrumLevel[0].getOutput() - 8.0
                - ((loopSteamDrum[loop].getFillHeight() - 1.15) * 100);
        if (pressureDifference > openPressure) {
            return levelError;
        }
        // Without a sufficient pressure difference, the valve may close but
        // not open. An open valve in front of a closed feed valve has no
        // pressure difference and would open and close all the time if it was
        // closed here.
        return Math.min(levelError, 0.0);
    }

    /**
     * Decides whether a valve between a pressure vessel and an ECCS line may be
     * open. The vessel must not run empty in any case. The backward flow is
     * only checked on manual operation, because a missing safety signal
     * switches the controller to manual, whereas the controller has to stay on
     * automatic and wait while the pressure of the loop is too high. A closed
     * valve is always safe, so that the controller can be switched to automatic
     * in this situation. Called from the safe closed providers of the valves.
     * <p>
     * LLM code generated with Claude Opus 5.6
     *
     * @param loop Index of the loop
     * @param vessel Index of the pressure vessel, which is also the index of
     * its ECCS line
     * @return true if the valve may be opened or stay open
     */
    private boolean isPvValveSafeToOpen(int loop, int vessel) {
        if (eccsPressureVessel[vessel].getEffort() <= 32e5) {
            return false;
        }
        HeatValveControlled valve = eccsPvValve[loop][vessel];
        if (!valve.getController().isManualMode()
                || valve.getOpening() <= 0.0) {
            return true;
        }
        return eccsPvNode[vessel].getEffort()
                > eccsFeedLineIn[loop][vessel].getEffort();
    }

    /**
     * Decides whether a suction valve of the spare feedwater pump may be open.
     * Both suction valves together connect the two deaerators, so that a
     * pressure difference between them pushes water from one deaerator into
     * the other. Both valves may only be open at the same time while this
     * cross flow would stay below 20 kg/s. Each valve has a resistance of
     * 200 Pa s/kg when it is fully open, so the cross flow through both is the
     * pressure difference divided by 400, which limits the difference to
     * 8000 Pa.
     * <p>
     * As a missing safety signal keeps closing the valve, only one of both
     * valves gets it when the pressure difference is too large, which is the
     * valve that is less open and was therefore opened last. If both are
     * equally open, the valve of the deaerator with the lower pressure, which
     * receives the cross flow, is closed. Called from the safe closed providers
     * of both suction valves.
     * <p>
     * LLM code generated with Claude Opus 5.5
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
        double pressureDifference
                = deaeratorFeedwaterOutHeatNode[idx].getEffort()
                - deaeratorFeedwaterOutHeatNode[otherIdx].getEffort();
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
     * Runs the cavitation state of one booster pump for one cycle. While the
     * pump is in operation and the absolute suction pressure is negative, the
     * state starts at least at its start value and rises with a constant
     * rate, without depending on the amount of the pressure. Otherwise it
     * falls back to zero.
     * <p>
     * LLM code generated with Claude Opus 5.5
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

    public void registerReactor(ReactorCore core) {
        this.core = core;
    }

    public void registerTurbine(Turbine turbine) {
        this.turbine = turbine;
    }

    /**
     * LLM code generated with Claude Opus 5.5
     *
     * @return solver of the whole thermal layout, used for the solver
     * statistics
     */
    DomainAnalogySolver getSolver() {
        return solver;
    }
}
