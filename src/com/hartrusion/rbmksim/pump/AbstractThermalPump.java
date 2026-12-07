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
import com.hartrusion.modeling.heatfluid.HeatNoMassWallExchanger;
import com.hartrusion.modeling.heatfluid.HeatNode;

/**
 * Holds the thermal model of a pump assembly, which gives the pump housing a
 * temperature of its own. The housing is heated by a constant waste heat of
 * the motor while the pump is running, cools down to the ambient and transfers
 * its heat to the pumped water. While no water flows, the heat accumulates in
 * the housing, and it is released into the water as soon as the water flows
 * again.
 * <p>
 * The thermal model is a HeatNoMassWallExchanger of PhxNetMod, which the
 * derived pump assemblies place between their pump effort source and their
 * discharge valve by using pumpOutNode. The water inside the pump has no mass.
 * The small thermal network of the housing is coupled to the wall exchanger,
 * so that the solver of the thermal layout finds it together with the heat
 * fluid network and solves it in the same cycle. The housing temperature is
 * therefore saved with the state of that solver under the name of the wall
 * mass, and the thermal layout needs neither an additional solver call nor
 * code to restore it.
 * <p>
 * The thermal parameters are derived from the characteristic of the pump, so
 * that the derived classes call initThermalCharacteristic from their
 * initCharacteristic. The rules are chosen for a simulator that runs faster
 * than reality, so that a pump without flow reaches about 60 °C within 30 s,
 * while the water heats up only slowly, for example the deaerator by a
 * recirculating feedwater pump within about half an hour.
 * <p>
 * The pump temperature is monitored by an alarm with three limits, and the
 * same upper limit trips the pump. The derived classes use temperatureTripped
 * like a missing safe-off signal in their state machines, which keeps the pump
 * from being ready until it has cooled down below the lowest limit.
 * <p>
 * This class only contains the thermal part, because the state machines of the
 * two derived pump assemblies differ, while the thermal part is identical.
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
     * Time in s that a pump runs without flow to reach a temperature increase
     * of DEAD_HEAD_TEMPERATURE_RISE, which defines the heat capacity of the
     * housing.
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
     * Time constant in s of the cooldown of a stopped pump towards the ambient
     * temperature.
     */
    private static final double COOLDOWN_TIME_CONSTANT = 600.0;

    /**
     * Temperature of the ambient in K and initial temperature of the housing.
     */
    private static final double AMBIENT_TEMPERATURE = 293.15;

    /**
     * Thermal model of the pump housing in the flow path of the pump.
     */
    protected final HeatNoMassWallExchanger wallExchanger
            = new HeatNoMassWallExchanger();

    /**
     * Node between the pump effort source and the wall exchanger.
     */
    protected final HeatNode pumpOutNode = new HeatNode();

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

    private boolean temperatureLimitsSet = false;
    private double temperatureHigh1;
    private double temperatureHigh2;
    private double temperatureMax;

    protected AbstractThermalPump() {
        wallExchanger.setAmbientTemperature(AMBIENT_TEMPERATURE);
        wallExchanger.setInitialWallTemperature(AMBIENT_TEMPERATURE);
        wallExchanger.setHeatSourcePower(0.0);
    }

    /**
     * Gives the elements of the thermal model names that start with the name
     * of the pump assembly. Called from initName of the derived classes after
     * the name was set.
     */
    protected void initThermalName() {
        wallExchanger.setName(name + "WallExchanger");
        pumpOutNode.setName(name + "PumpOutNode");
    }

    /**
     * Derives the waste heat of the motor and all thermal parameters of the
     * housing from the working point of the pump. Called from
     * initCharacteristic of the derived classes, which already checked that
     * both values are positive.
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
        wallExchanger.setWallHeatCapacity(heatCapacity);
        wallExchanger.setWallToFluidConductance(
                wasteHeatPower / FLUID_TEMPERATURE_DIFFERENCE);
        wallExchanger.setWallToAmbientConductance(
                heatCapacity / COOLDOWN_TIME_CONSTANT);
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
            wallExchanger.setHeatSourcePower(wasteHeatPower);
        } else {
            wallExchanger.setHeatSourcePower(0.0);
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
     * Get the temperature of the pump housing, which is the wall temperature
     * of the thermal model.
     *
     * @return Temperature in K
     */
    public double getPumpTemperature() {
        return wallExchanger.getWallTemperature();
    }
}
