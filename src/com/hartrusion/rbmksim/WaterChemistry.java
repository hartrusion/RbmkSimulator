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

import com.hartrusion.control.Integrator;
import com.hartrusion.modeling.automated.DummyValve;
import com.hartrusion.modeling.automated.PhasedValve;
import com.hartrusion.modeling.general.AbstractElement;
import com.hartrusion.modeling.general.FlowThrough;
import com.hartrusion.modeling.general.GeneralNode;
import com.hartrusion.modeling.material.MaterialElementMass;
import com.hartrusion.modeling.material.MaterialLayer;
import com.hartrusion.modeling.material.MaterialVirtualFlow;
import com.hartrusion.modeling.phasedfluid.PhasedClosedSteamedReservoir;
import java.util.ArrayList;
import java.util.List;

/**
 * Water chemistry of the water-steam circuit, which determines the
 * conductivity of the water. ThermalLayout holds one instance.
 *
 * <p>
 * The conductivity is caused by two materials, whose concentrations are
 * expressed directly in µS/cm above the conductivity of pure water:
 * <ul>
 * <li>"gas" is the air that gets into the condenser because of the vacuum. The
 * ejectors and the deaerators remove it. ThermalLayout limits the condenser
 * vacuum with the gas that remains in the hotwell.</li>
 * <li>"ions" are the corrosion products of the turbine and of all pumps. They
 * do not evaporate, so that they enrich in the steam drums. The condensate
 * polishing and the treatment of the blowdown system remove them.</li>
 * </ul>
 * The material layer of PhxNetMod transports both with all flows of the
 * network. This class adds them to the network and contains the places at which
 * ThermalLayout itself owns the elements, which are the turbine, the hotwell,
 * the deaerators, the steam drums and the treatment. The pumps
 * (AbstractThermalPump) and the polishing lines (CondensatePolisher) have
 * classes of their own, which set their effect on the materials themselves.
 *
 * <p>
 * All amounts follow from flows, so run() has to be called after the network
 * was solved, and the values that it sets have an effect in the next cycle.
 *
 * <p>
 * LLM code generated with Claude Opus 5.5
 *
 * @author Viktor Alexander Hartung
 */
public class WaterChemistry implements Runnable {

    /**
     * Conductivity of pure water at 25 °C in µS/cm, which is caused by the
     * water itself and can not be removed.
     */
    private static final double PURE_WATER_CONDUCTIVITY = 0.055;

    /**
     * Conductivity in µS/cm that the corrosion of the turbine approaches.
     */
    private static final double TURBINE_CORROSION_TARGET = 5.0;

    /**
     * Virtual flow of the turbine corrosion for each kg/s of steam, which is
     * 9.1 kg/s at the full load flow of 720.6 kg/s.
     */
    private static final double TURBINE_CORROSION_FACTOR = 9.1 / 720.6;

    /**
     * Conductivity in µS/cm of water that is saturated with air. It limits the
     * gas in the hotwell if a vacuum exists while no ejector is active.
     */
    private static final double AIR_SATURATION = 1.0;

    /**
     * Virtual flow of the air in-leakage in kg/s with a perfect vacuum. It is
     * proportional to the vacuum, because air is only drawn in by the pressure
     * difference to the environment.
     */
    private static final double AIR_INLEAKAGE_FLOW = 28.0;

    private static final double AMBIENT_PRESSURE = 1e5; // Pa

    /**
     * Virtual flow of the gas removal for each kg/s of main ejector steam,
     * which removes half of the gas that enters the hotwell at full load.
     */
    private static final double MAIN_EJECTOR_FACTOR = 60.0;

    /**
     * Virtual flow of the gas removal for each kg/s of startup ejector steam.
     * A startup ejector uses only 1 kg/s and replaces one main ejector.
     */
    private static final double STARTUP_EJECTOR_FACTOR = 457.0;

    /**
     * Virtual flow of the gas removal for each kg/s of vent steam of a
     * deaerator, which removes about 80 % of the gas with an open vent.
     */
    private static final double DEAERATOR_VENT_FACTOR = 167.0;

    /**
     * Virtual flow of the removal in the treatment of the blowdown system for
     * each kg/s of water. A removal of 95 % needs 0.95 / (1 - 0.95) = 19.
     */
    private static final double TREATMENT_FACTOR = 19.0;

    /**
     * Part of the ions in the drum water that leaves with the steam, which is
     * caused by the moisture of the steam.
     */
    private static final double DRUM_STEAM_IONS_FRACTION = 0.001;

    private FlowThrough turbineOutMass;
    private MaterialVirtualFlow turbineCorrosion;

    private PhasedClosedSteamedReservoir hotwell;
    private Integrator condenserVacuum;
    private PhasedValve[] startupEjector;
    private PhasedValve[] mainEjectorSteamValve;
    private DummyValve[] mainEjectorSuctionValve;
    private MaterialVirtualFlow airInleakage;
    private MaterialVirtualFlow ejectorGasRemoval;

    /**
     * Vent valves of the deaerators, whose flow determines the gas removal
     * with the same index in deaeratorGasRemoval.
     */
    private final List<PhasedValve> deaeratorVent = new ArrayList<>();
    private final List<MaterialVirtualFlow> deaeratorGasRemoval
            = new ArrayList<>();

    private FlowThrough treatment;
    private MaterialVirtualFlow treatmentRemoval;

    /**
     * Adds both materials to the whole water-steam circuit. It has to be
     * called after all elements were connected and before any other method of
     * this class, as well as before the pumps and the polishing lines access
     * the materials.
     *
     * @param anyNode Any node of the water-steam circuit, from which all other
     * elements are found through their connections
     * @param stepTime Time between two cycles in seconds
     */
    public void initMaterials(GeneralNode anyNode, double stepTime) {
        MaterialLayer.add("gas", anyNode);
        MaterialLayer.add("ions", anyNode);
        MaterialLayer.setStepTime(anyNode, stepTime);
    }

    /**
     * Lets the turbine release corrosion products into its steam.
     *
     * @param lowPressureOutMass Steam mass behind the low pressure turbine,
     * through which the steam flows into the hotwell
     */
    public void initTurbine(FlowThrough lowPressureOutMass) {
        turbineOutMass = lowPressureOutMass;
        turbineCorrosion = MaterialLayer.addVirtualFlow(lowPressureOutMass,
                "ions");
        turbineCorrosion.setTarget(TURBINE_CORROSION_TARGET);
    }

    /**
     * Lets air into the hotwell, which the ejectors remove again.
     *
     * @param hotwell Reservoir of the main condenser
     * @param condenserVacuum Holds the absolute pressure of the condenser in Pa
     * @param startupEjector Steam valves of the startup ejectors
     * @param mainEjectorSteamValve Steam valves of the main ejectors
     * @param mainEjectorSuctionValve Suction valves of the main ejectors in
     * the same order. An ejector only removes gas as far as its suction valve
     * is open, which is also the case for its effect on the vacuum.
     */
    public void initHotwell(PhasedClosedSteamedReservoir hotwell,
            Integrator condenserVacuum, PhasedValve[] startupEjector,
            PhasedValve[] mainEjectorSteamValve,
            DummyValve[] mainEjectorSuctionValve) {
        this.hotwell = hotwell;
        this.condenserVacuum = condenserVacuum;
        this.startupEjector = startupEjector;
        this.mainEjectorSteamValve = mainEjectorSteamValve;
        this.mainEjectorSuctionValve = mainEjectorSuctionValve;
        airInleakage = MaterialLayer.addVirtualFlow(hotwell, "gas");
        airInleakage.setTarget(AIR_SATURATION);
        // Has the default target of 0.0, like all removals in this class.
        ejectorGasRemoval = MaterialLayer.addVirtualFlow(hotwell, "gas");
    }

    /**
     * Lets a deaerator remove gas with the steam that leaves through its vent.
     * To be called once for each deaerator.
     *
     * @param deaerator Reservoir of the deaerator
     * @param vent Vent valve of the same deaerator
     */
    public void initDeaerator(PhasedClosedSteamedReservoir deaerator,
            PhasedValve vent) {
        deaeratorVent.add(vent);
        deaeratorGasRemoval.add(
                MaterialLayer.addVirtualFlow(deaerator, "gas"));
    }

    /**
     * Keeps the ions in the water of a steam drum, while the gas leaves with
     * the steam completely. To be called once for each drum.
     *
     * @param drum Steam drum
     * @param steamNode Node through which the steam leaves the drum
     */
    public void initSteamDrum(PhasedClosedSteamedReservoir drum,
            GeneralNode steamNode) {
        MaterialLayer.setOutflowFraction(drum, steamNode, "ions",
                DRUM_STEAM_IONS_FRACTION);
    }

    /**
     * Lets the treatment of the blowdown system remove ions.
     *
     * @param treatment Element with the mass of the treatment
     */
    public void initTreatment(FlowThrough treatment) {
        this.treatment = treatment;
        treatmentRemoval = MaterialLayer.addVirtualFlow(treatment, "ions");
    }

    /**
     * Updates all sources and removals from the flows of the current cycle.
     */
    @Override
    public void run() {
        turbineCorrosion.setFlow(TURBINE_CORROSION_FACTOR
                * Math.abs(turbineOutMass.getFlow()));

        airInleakage.setFlow(AIR_INLEAKAGE_FLOW
                * (1.0 - condenserVacuum.getOutput() / AMBIENT_PRESSURE));

        double gasRemovalFlow = 0.0;
        for (PhasedValve ejector : startupEjector) {
            gasRemovalFlow += STARTUP_EJECTOR_FACTOR
                    * Math.max(0.0, ejector.getValveElement().getFlow());
        }
        for (int idx = 0; idx < mainEjectorSteamValve.length; idx++) {
            gasRemovalFlow += MAIN_EJECTOR_FACTOR
                    * Math.max(0.0, mainEjectorSteamValve[idx]
                            .getValveElement().getFlow())
                    * mainEjectorSuctionValve[idx].getOpening() / 100.0;
        }
        ejectorGasRemoval.setFlow(gasRemovalFlow);

        for (int idx = 0; idx < deaeratorVent.size(); idx++) {
            deaeratorGasRemoval.get(idx).setFlow(DEAERATOR_VENT_FACTOR
                    * deaeratorVent.get(idx).getValveElement().getFlow());
        }

        treatmentRemoval.setFlow(TREATMENT_FACTOR
                * Math.abs(treatment.getFlow()));
    }

    /**
     * Returns the gas in the hotwell, with which ThermalLayout limits the
     * condenser vacuum.
     *
     * @return Concentration in µS/cm
     */
    public double getHotwellGas() {
        return ((MaterialElementMass) hotwell.getMaterialElement())
                .getConcentration("gas");
    }

    /**
     * Returns the conductivity that a sensor in an element would measure.
     *
     * @param element Element of the water-steam circuit that has a mass, as
     * only those elements store the concentration of their content
     * @return Conductivity in µS/cm
     */
    public static double getConductivity(AbstractElement element) {
        MaterialElementMass content
                = (MaterialElementMass) element.getMaterialElement();
        return PURE_WATER_CONDUCTIVITY + content.getConcentration("gas")
                + content.getConcentration("ions");
    }
}
