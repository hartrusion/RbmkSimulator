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

import com.hartrusion.alarm.AlarmManager;
import com.hartrusion.alarm.AlarmState;
import com.hartrusion.alarm.AlarmUpdater;
import com.hartrusion.alarm.ValueAlarmMonitor;
import com.hartrusion.modeling.assemblies.PumpHousing;
import com.hartrusion.modeling.heatfluid.HeatEffortSourceThermalExchanger;
import com.hartrusion.modeling.material.MaterialElementMass;
import com.hartrusion.modeling.material.MaterialLayer;
import com.hartrusion.modeling.material.MaterialVirtualFlow;

/**
 * Holds the pump element and the thermal model of a pump assembly, which
 * gives the water inside the pump a mass and the pump housing a temperature of
 * its own. The housing is heated by a constant waste heat of the motor while
 * the pump is running, cools down to the ambient and transfers its heat to the
 * water inside the pump. While no water flows, the heat accumulates in the
 * housing and the trapped water, and it is carried away as soon as the water
 * flows again.
 * <p>
 * The pump element is a HeatEffortSourceThermalExchanger of PhxNetMod, which
 * the derived pump assemblies connect between their valves in the same way as
 * the effort source of HeatFluidPump. Its water mass gives its stored
 * temperature to the outflow, so that a flow that circulates through the pump,
 * for example through a bypass or backwards through a parallel pump that
 * stands still, always has a known temperature. The housing is a PumpHousing
 * of PhxNetMod, which connects the temperature of the water mass with a
 * conductance to the heat capacity of the housing, so that both form a heat
 * exchanger between two masses. The thermal network is coupled to the pump
 * element, so that the solver of the thermal layout finds it together with
 * the heat fluid network and solves it in the same cycle. The temperatures of
 * the water and the housing are therefore saved with the state of that solver
 * under the names of the pump element and the wall mass of the housing.
 * <p>
 * The thermal parameters are derived from the characteristic of the pump, so
 * that the derived classes call initThermalCharacteristic from their
 * initCharacteristic. The rules are chosen for a simulator that runs faster
 * than reality, so that a pump without flow heats up by about 35 K within
 * 30 s, because the trapped water and the losses to the ambient slow down the
 * 40 K of the housing alone, while the water that flows through the pump
 * heats up only slowly, for example the deaerator by a recirculating
 * feedwater pump within about half an hour.
 * <p>
 * The pump temperature is monitored by an alarm with three limits, and the
 * same upper limit trips the pump. The derived classes use temperatureTripped
 * like a missing safe-off signal in their state machines, which keeps the pump
 * from being ready until it has cooled down below the lowest limit.
 * <p>
 * A pump also releases corrosion products into its water, which raises the
 * conductivity of the water. This only takes place if initCorrosion was
 * called, because the pumps of the cooling water do not belong to the
 * water-steam circuit, for which the water chemistry is calculated.
 * <p>
 * This class only contains the pump element, the thermal part and the
 * corrosion, because the state machines of the two derived pump assemblies
 * differ, while these parts are identical.
 * <p>
 * LLM code generated with Claude Opus 5.5.
 *
 * @author Viktor Alexander Hartung
 */
public abstract class AbstractThermalPump {

    /**
     * Fraction of the hydraulic power in the working point that is used as
     * the waste heat of the motor which heats up the pump housing.
     */
    private static final double WASTE_HEAT_FACTOR = 0.5;

    /**
     * Density of water in kg/m³, used to convert the working flow from kg/s
     * to a volume flow for the hydraulic power.
     */
    private static final double WATER_DENSITY = 1000.0;

    /**
     * Specific heat capacity of water in J/kg/K, which is the value that the
     * heat handler of the pump element uses.
     */
    private static final double WATER_HEAT_CAPACITY = 4200.0;

    /**
     * Time in s that a pump runs without flow to reach a temperature increase
     * of DEAD_HEAD_TEMPERATURE_RISE, which defines the heat capacity of the
     * housing alone.
     */
    private static final double DEAD_HEAD_TIME = 30.0;

    /**
     * Temperature increase in K after DEAD_HEAD_TIME without flow.
     */
    private static final double DEAD_HEAD_TEMPERATURE_RISE = 40.0;

    /**
     * Temperature difference in K between housing and water while the full
     * waste heat is transferred, which defines the conductance between housing
     * and water.
     */
    private static final double FLUID_TEMPERATURE_DIFFERENCE = 5.0;

    /**
     * Time constant in s of the heat transfer from the housing into the water
     * inside the pump while no water flows, which defines the mass of the
     * water. The solver calculates this heat transfer with the temperatures of
     * the previous step of 0.1 s, so that the time constant has to be larger
     * than the step, and the chosen value keeps the water mass small enough
     * that it only slightly delays the heatup of a pump without flow.
     */
    private static final double FLUID_TIME_CONSTANT = 0.5;

    /**
     * Time constant in s of the cooldown of a stopped pump towards the ambient
     * temperature.
     */
    private static final double COOLDOWN_TIME_CONSTANT = 600.0;

    /**
     * Temperature of the ambient in K and initial temperature of the housing
     * and the water inside the pump.
     */
    private static final double AMBIENT_TEMPERATURE = 293.15;

    /**
     * Conductivity in µS/cm that the corrosion in the water of the pump
     * approaches, so that the corrosion products do not grow without limit.
     */
    private static final double CORROSION_TARGET = 5.0;

    /**
     * Virtual flow of the corrosion for each kg/s of pumped water, which is
     * valid for cold water without gas.
     */
    private static final double CORROSION_FLOW_FACTOR = 1.0e-4;

    /**
     * Temperature in K above which the corrosion gets faster.
     */
    private static final double CORROSION_BASE_TEMPERATURE = 273.15 + 60.0;

    /**
     * Temperature rise in K above CORROSION_BASE_TEMPERATURE that doubles the
     * corrosion.
     */
    private static final double CORROSION_TEMPERATURE_RISE = 100.0;

    private static final double CORROSION_MAX_TEMPERATURE_FACTOR = 5.0;

    /**
     * Concentration of the dissolved gas in µS/cm above which the corrosion is
     * proportional to the gas. It is higher than the normal value of the
     * feedwater, so that only a missing degasification in the deaerators has
     * an influence on the hot pumps.
     */
    private static final double CORROSION_GAS_THRESHOLD = 0.01;

    /**
     * Pump element with the mass of the water inside the pump, which the
     * derived classes connect between their valves.
     */
    protected final HeatEffortSourceThermalExchanger pump
            = new HeatEffortSourceThermalExchanger();

    /**
     * Thermal model of the pump housing, which exchanges heat with the water
     * mass of the pump element.
     */
    private final PumpHousing housing = new PumpHousing(pump);

    /**
     * Name of the pump assembly, set by initName of the derived classes. All
     * element names and the name of the temperature alarm start with it.
     */
    protected String name;

    /**
     * True while the pump is tripped by over temperature. It is set when the
     * temperature reaches the upper alarm limit and is only reset after the
     * temperature has fallen below the lowest alarm limit, so that the pump
     * can not be restarted right below the upper limit.
     */
    protected boolean temperatureTripped = false;

    /**
     * Waste heat of the motor in W, which heats up the housing while the pump
     * is running.
     */
    private double wasteHeatPower = 0.0;

    /**
     * Corrosion products that the pump adds to its water, or null for a pump
     * without corrosion.
     */
    private MaterialVirtualFlow corrosion;

    private boolean temperatureLimitsSet = false;
    private double temperatureHigh1;
    private double temperatureHigh2;
    private double temperatureMax;

    protected AbstractThermalPump() {
        housing.setAmbientTemperature(AMBIENT_TEMPERATURE);
        housing.setInitialWallTemperature(AMBIENT_TEMPERATURE);
        housing.setHeatSourcePower(0.0);
        pump.setInitialTemperature(AMBIENT_TEMPERATURE);
    }

    /**
     * Sets the temperatures of the thermal model before the simulation starts.
     * A pump that is in operation from the beginning is warmer than the
     * ambient, which is the default for both temperatures.
     * <p>
     * LLM code generated with Claude Opus 5.5.
     *
     * @param waterTemperature Temperature of the water inside the pump in K
     * @param housingTemperature Temperature of the pump housing in K
     */
    public void setInitialTemperature(double waterTemperature,
            double housingTemperature) {
        pump.setInitialTemperature(waterTemperature);
        housing.setInitialWallTemperature(housingTemperature);
    }

    /**
     * Gives the elements of the thermal model names that start with the name
     * of the pump assembly. Called from initName of the derived classes after
     * the name was set, while the derived classes name the pump element
     * itself.
     */
    protected void initThermalName() {
        housing.initName(name + "Housing");
    }

    /**
     * Derives the waste heat of the motor and all thermal parameters of the
     * housing and the water mass from the working point of the pump. Called
     * from initCharacteristic of the derived classes, which already checked
     * that both values are positive.
     *
     * @param workingPressure Pressure added by the pump in its working point
     * in Pa
     * @param workingFlow Flow in the working point in kg/s
     */
    protected void initThermalCharacteristic(double workingPressure,
            double workingFlow) {
        wasteHeatPower = WASTE_HEAT_FACTOR * workingPressure
                * workingFlow / WATER_DENSITY;
        double heatCapacity = wasteHeatPower * DEAD_HEAD_TIME
                / DEAD_HEAD_TEMPERATURE_RISE;
        double fluidConductance = wasteHeatPower
                / FLUID_TEMPERATURE_DIFFERENCE;
        housing.setWallHeatCapacity(heatCapacity);
        housing.setWallToFluidConductance(fluidConductance);
        housing.setWallToAmbientConductance(
                heatCapacity / COOLDOWN_TIME_CONSTANT);
        pump.setMass(fluidConductance * FLUID_TIME_CONSTANT
                / WATER_HEAT_CAPACITY);
    }

    /**
     * Applies the waste heat of the motor to the housing while the motor is
     * running. Called at the end of run() of the derived classes, after the
     * state machine has decided about the pump state of this cycle.
     *
     * @param motorRunning true if the pump state is RUNNING
     */
    protected void updateMotorWasteHeat(boolean motorRunning) {
        if (motorRunning) {
            housing.setHeatSourcePower(wasteHeatPower);
        } else {
            housing.setHeatSourcePower(0.0);
        }
    }

    /**
     * Sets or resets temperatureTripped from the current pump temperature.
     * Called at the beginning of run() of the derived classes, so that the
     * state machine uses the current state. Without alarm limits, the pump is
     * never tripped.
     */
    protected void updateTemperatureTrip() {
        if (!temperatureLimitsSet) {
            return;
        }
        double temperature = getPumpTemperature() - 273.15;
        if (temperature >= temperatureMax) {
            temperatureTripped = true;
        } else if (temperature < temperatureHigh1) {
            temperatureTripped = false;
        }
    }

    /**
     * Sets the limits of the temperature alarm of this pump. The upper limit
     * also trips the pump, which stays blocked until the temperature has
     * fallen below the lowest limit.
     *
     * @param high1 Limit of the HIGH1 alarm in °C
     * @param high2 Limit of the HIGH2 alarm in °C
     * @param max Limit of the MAX1 alarm and of the trip in °C
     */
    public void setTemperatureAlarmLimits(double high1, double high2,
            double max) {
        if (high1 >= high2 || high2 >= max) {
            throw new IllegalArgumentException("Temperature alarm limits "
                    + "have to rise from high1 over high2 to max.");
        }
        temperatureHigh1 = high1;
        temperatureHigh2 = high2;
        temperatureMax = max;
        temperatureLimitsSet = true;
    }

    /**
     * Creates the temperature alarm of this pump with the name of the pump
     * assembly followed by "Temperature" and the limits that were set with
     * setTemperatureAlarmLimits. The monitor is registered at the alarm
     * manager and submitted to the alarm updater, which runs it in each cycle.
     *
     * @param alarmManager Alarm manager that receives the alarm states
     * @param alarmUpdater Alarm updater that runs the monitor
     */
    public void registerAlarm(AlarmManager alarmManager,
            AlarmUpdater alarmUpdater) {
        if (!temperatureLimitsSet) {
            throw new IllegalStateException("Temperature alarm limits have "
                    + "to be set before the alarm can be registered.");
        }
        if (name == null) {
            throw new IllegalStateException("The pump needs a name before "
                    + "the alarm can be registered.");
        }
        ValueAlarmMonitor monitor = new ValueAlarmMonitor();
        monitor.setName(name + "Temperature");
        monitor.addInputProvider(() -> getPumpTemperature() - 273.15);
        monitor.defineAlarm(temperatureMax, AlarmState.MAX1);
        monitor.defineAlarm(temperatureHigh2, AlarmState.HIGH2);
        monitor.defineAlarm(temperatureHigh1, AlarmState.HIGH1);
        monitor.registerAlarmManager(alarmManager);
        alarmUpdater.submit(monitor);
    }

    /**
     * Lets the pump release corrosion products into its water. Has to be
     * called after the materials of the WaterChemistry were added to the
     * network and is required before updateCorrosion can be used.
     */
    public void initCorrosion() {
        corrosion = MaterialLayer.addVirtualFlow(pump, "ions");
        corrosion.setTarget(CORROSION_TARGET);
    }

    /**
     * Sets the corrosion from the flow, the temperature and the gas of the
     * water inside the pump. Called from the thermal layout in each cycle
     * after the network was solved, because the flow is only known then. A
     * pump without flow releases nothing.
     */
    public void updateCorrosion() {
        double temperatureFactor = 1.0 + Math.max(0.0,
                pump.getTemperature() - CORROSION_BASE_TEMPERATURE)
                / CORROSION_TEMPERATURE_RISE;
        double gas = ((MaterialElementMass) pump.getMaterialElement())
                .getConcentration("gas");
        corrosion.setFlow(CORROSION_FLOW_FACTOR * Math.abs(pump.getFlow())
                * Math.min(CORROSION_MAX_TEMPERATURE_FACTOR, temperatureFactor)
                * Math.max(1.0, gas / CORROSION_GAS_THRESHOLD));
    }

    /**
     * Get the temperature of the pump housing, which is the wall temperature
     * of the thermal model.
     *
     * @return Temperature in K
     */
    public double getPumpTemperature() {
        return housing.getWallTemperature();
    }
}
