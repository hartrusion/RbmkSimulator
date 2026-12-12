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

import static com.hartrusion.plot.VisualizeData.figure;
import com.hartrusion.plot.FigureJPane;
import com.hartrusion.plot.Legend;
import com.hartrusion.plot.Line;
import com.hartrusion.plot.MYAxes;
import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * Runs a sequence of power levels on the xenon and graphite effect models and
 * shows how much operational reactivity margin (ORM) the operator has left at
 * each point of the sequence. The test plots AccidentSequence and
 * StartupSequence configure this class with their initial state, their
 * characteristics and their phases, so that both use the same reactivity
 * balance. The sequences and their background are described in
 * docs/AccidentSequence.md.
 * <p>
 * Unlike GraphiteEffect, which only feeds a neutron flux curve into the
 * models, this class also closes the reactivity balance of ReactorCore with
 * its reactivity coefficients. The global power control is not simulated.
 * Instead, the five automatic rods are assumed to stay in the middle of their
 * range, and the operator balances the reactivity with the manual rods alone,
 * so that the neutron flux follows its setpoint. Because the operator may
 * move any number of manual rods at the same time, the manual rods are set
 * immediately to the absorption that is required. When all manual rods are
 * fully withdrawn and the reactivity still falls, the global control and the
 * local control are assumed to counteract with all their rods, so that the
 * automatic rods are withdrawn from above and the short rods from below
 * until both have no absorption left. Only when all rods are fully withdrawn,
 * or when all manual rods are fully inserted, the rod absorption can no
 * longer follow the reactivity, and the NeutronFluxModel then calculates the
 * neutron flux from the remaining reactivity difference. As soon as the manual rods
 * are back in their range, the control is assumed to bring the neutron flux
 * back to its setpoint with the power gradient, which is a simplification for
 * a reactor that may have been nearly shut down. The exception is the choked
 * state of the graphite effect model, in which the flux can not be raised
 * above 6 %N. If the setpoint lies above the flux in this state, the rods are
 * withdrawn until the excess reactivity reaches the limit of the global
 * control in ReactorCore, and the NeutronFluxModel calculates the flux with
 * this excess.
 * <p>
 * The thermal hydraulics are not simulated either. The voiding and the core
 * temperature follow static characteristics over the neutron flux with a
 * first order delay each. The short rods keep their full load positions,
 * because the local control mainly redistributes the power within the core.
 * <p>
 * The functions that turn the voiding and the core temperature into their
 * reactivity contributions and the absorption characteristics of the rods
 * are private in ReactorCore and ControlRod and are therefore repeated here.
 * They have to be kept in line with those classes when they change.
 * <p>
 * LLM code generated with Claude Opus 5.5
 *
 * @author Viktor Alexander Hartung
 */
public class ReactivityBalanceRun {

    /**
     * Step time in seconds, which is the cycle time of the simulator. The
     * NeutronFluxModel requires such a small step time to stay stable.
     */
    private static final double STEP_TIME = 0.1;

    /**
     * Number of simulation steps between two recorded plot values, so that
     * the plot gets one value per second.
     */
    private static final int RECORD_INTERVAL = 10;

    private static final int MANUAL_RODS = 28;
    private static final int AUTOMATIC_RODS = 5;

    /**
     * Sum of the maximum absorption of all rods, which is 1.0 for each manual
     * and automatic rod and 0.6 for each of the four short rods. ReactorCore
     * scales the rod absorption to 0..100 % with this value.
     */
    private static final double MAX_ABSORPTION = 28 + 5 + 4 * 0.6;

    /**
     * Insertion depth in meters from which on a rod absorbs fully.
     */
    private static final double ROD_LENGTH = 7.3;

    /**
     * Insertion depth in meters of a fully inserted rod, which is the upper
     * limit of the rod drive.
     */
    private static final double ROD_FULL_INSERT = 7.4;

    /**
     * Insertion depth in meters of the automatic rods, which are assumed to
     * stay in the middle of their range as long as the manual rods can
     * balance the reactivity.
     */
    private static final double AUTO_ROD_POSITION = ROD_LENGTH / 2;

    /**
     * Absorption of a fully withdrawn manual rod, which is caused by the rod
     * tip effect.
     */
    private static final double ROD_TIP_ABSORPTION = 0.03;

    /**
     * Insertion depth in meters up to which the rod tip effect lets the
     * absorption of a manual rod fall from ROD_TIP_ABSORPTION to zero.
     */
    private static final double ROD_TIP_LENGTH = 0.4;

    /**
     * Sum of the absorption of the four short rods at full load, where they
     * are inserted between 4.7 m and 6.0 m from below. The short rods keep
     * this absorption as long as the manual rods can balance the reactivity.
     */
    private static final double SHORT_RODS_ABSORPTION = 1.2106;

    /**
     * Time constant in seconds of the delay with which the voiding follows its
     * static characteristic, which represents the heat storage in the fuel and
     * the transport of the steam through the channels.
     */
    private static final double T_VOIDING = 10.0;

    /**
     * Time constant in seconds of the delay with which the core temperature
     * follows its static characteristic, which represents the heat storage in
     * the fuel.
     */
    private static final double T_CORE_TEMPERATURE = 30.0;

    private final XenonModel xenonModel = new XenonModel();
    private final GraphiteEffectModel graphiteModel = new GraphiteEffectModel();
    private final NeutronFluxModel neutronFluxModel = new NeutronFluxModel();

    /**
     * Neutron flux targets in %N of the phases of the sequence. Each phase
     * moves the setpoint from the target of the previous phase to its own
     * target with its power gradient and holds it for its hold time.
     */
    private final List<Double> phaseTargets = new ArrayList<>();

    /**
     * Power gradients in %N/s of the phases, which is the value that the
     * operator sets on the reactor control panel.
     */
    private final List<Double> phaseGradients = new ArrayList<>();

    /**
     * Hold times in seconds of the phases, which start when the setpoint has
     * reached the target of the phase.
     */
    private final List<Double> phaseHoldTimes = new ArrayList<>();

    /**
     * Start times of the phases in seconds, calculated by run() from the
     * ramps and hold times of the previous phases.
     */
    private double[] phaseStartTimes;

    /**
     * Neutron flux values in %N of the static voiding characteristic, see
     * setVoidingCharacteristic.
     */
    private double[] voidingFluxPoints = {0, 100};
    private double[] voidingPoints = {0, 0};

    /**
     * Neutron flux values in %N of the static core temperature
     * characteristic, see setCoreTemperatureCharacteristic.
     */
    private double[] temperatureFluxPoints = {0, 100};
    private double[] temperaturePoints = {310, 310};

    private double initialNeutronFlux = 100.0;
    private double initialIodine;
    private double initialXenon;
    private double initialGraphiteHidden;

    /**
     * Insertion depth of each manual rod in meters, 0.0 is fully withdrawn.
     */
    private final double[] manualRodPositions = new double[MANUAL_RODS];

    private double voiding;

    /**
     * Average temperature of the fuel elements in Kelvin.
     */
    private double coreTemperature;

    private double neutronFlux;

    /**
     * End value of the neutron flux of the current phase in %N.
     */
    private double neutronFluxTarget;

    /**
     * Setpoint of the neutron flux in %N, which follows neutronFluxTarget
     * with the power gradient.
     */
    private double neutronFluxSetpoint;

    private double powerGradient;

    /**
     * Rod absorption in 0..100 %, scaled like in ReactorCore.
     */
    private double rodAbsorption;

    /**
     * Reactivity in 0..100 %, which has the same dimension as rodAbsorption.
     */
    private double reactivity;

    /**
     * Choked state of the graphite effect model, which keeps the neutron flux
     * below 6 %N after the reactor fell to zero power with a graphite effect.
     */
    private boolean choked;

    private double orm;

    /**
     * Is true while all manual rods are fully withdrawn and the rod
     * absorption is still higher than the reactivity, so that the automatic
     * and the short rods are withdrawn from their normal positions to balance
     * the reactivity.
     */
    private boolean manualRodsWithdrawnLimit;

    /**
     * Is true while all manual, automatic and short rods are fully withdrawn
     * and the rod absorption is still higher than the reactivity, so that
     * the neutron flux falls below its setpoint.
     */
    private boolean allRodsWithdrawnLimit;

    /**
     * Is true while all manual rods are fully inserted and the rod absorption
     * is still lower than the reactivity, so that the neutron flux rises
     * above its setpoint.
     */
    private boolean manualRodsInsertedLimit;

    /**
     * Sets the state of the reactor at the start of the sequence. The voiding
     * and the core temperature start at the value of their characteristics,
     * and the manual rods are set by the first step to the absorption that
     * balances the reactivity.
     *
     * @param neutronFlux Neutron flux in %N
     * @param iodine Iodine of the XenonModel in %
     * @param xenon Xenon of the XenonModel in %Xe
     * @param graphiteHidden Hidden value of the GraphiteEffectModel in %
     */
    public void setInitialState(double neutronFlux, double iodine,
            double xenon, double graphiteHidden) {
        initialNeutronFlux = neutronFlux;
        initialIodine = iodine;
        initialXenon = xenon;
        initialGraphiteHidden = graphiteHidden;
    }

    /**
     * Sets the static voiding characteristic, which is interpolated linearly
     * between the given points and keeps its end values outside of them.
     *
     * @param fluxPoints Neutron flux values in %N in ascending order
     * @param voidingPoints Voiding values in %V
     */
    public void setVoidingCharacteristic(double[] fluxPoints,
            double[] voidingPoints) {
        voidingFluxPoints = fluxPoints;
        this.voidingPoints = voidingPoints;
    }

    /**
     * Sets the static core temperature characteristic, which is interpolated
     * linearly between the given points and keeps its end values outside of
     * them. A single point gives a constant core temperature.
     *
     * @param fluxPoints Neutron flux values in %N in ascending order
     * @param temperaturePoints Core temperatures in Kelvin
     */
    public void setCoreTemperatureCharacteristic(double[] fluxPoints,
            double[] temperaturePoints) {
        temperatureFluxPoints = fluxPoints;
        this.temperaturePoints = temperaturePoints;
    }

    /**
     * Appends a phase to the sequence.
     *
     * @param target Neutron flux target in %N
     * @param gradient Power gradient in %N/s
     * @param holdTime Time in seconds for which the target is held after the
     * setpoint has reached it
     */
    public void addPhase(double target, double gradient, double holdTime) {
        phaseTargets.add(target);
        phaseGradients.add(gradient);
        phaseHoldTimes.add(holdTime);
    }

    /**
     * Calculates the start times of all phases and returns the total
     * simulation time, which ends with the hold time of the last phase. If
     * the manual rods reach their limit, the neutron flux does not reach the
     * target in time, but the phases keep their nominal start times.
     *
     * @return Total simulation time in seconds
     */
    private double calculatePhaseStartTimes() {
        phaseStartTimes = new double[phaseTargets.size()];
        double time = 0.0;
        double previousTarget = initialNeutronFlux;
        for (int idx = 0; idx < phaseTargets.size(); idx++) {
            phaseStartTimes[idx] = time;
            time += Math.abs(phaseTargets.get(idx) - previousTarget)
                    / phaseGradients.get(idx) + phaseHoldTimes.get(idx);
            previousTarget = phaseTargets.get(idx);
        }
        return time;
    }

    private void initModels() {
        xenonModel.setStepTime(STEP_TIME);
        xenonModel.setStateSpaceVariable(0, initialIodine);
        xenonModel.setStateSpaceVariable(1, initialXenon);
        graphiteModel.setStepTime(STEP_TIME);
        graphiteModel.setStateSpaceVariable(0, initialGraphiteHidden);
        neutronFluxModel.setStepTime(STEP_TIME);
        neutronFlux = initialNeutronFlux;
        neutronFluxSetpoint = initialNeutronFlux;
        voiding = interpolate(voidingFluxPoints, voidingPoints, neutronFlux);
        coreTemperature = interpolate(temperatureFluxPoints,
                temperaturePoints, neutronFlux);
    }

    /**
     * Runs the whole sequence, prints a summary on the console and shows the
     * recorded values in a plot window.
     *
     * @param title Name of the sequence, which is printed with the summary
     */
    public void run(String title) {
        double simulationTime = calculatePhaseStartTimes();
        int steps = (int) (simulationTime / STEP_TIME);
        int records = steps / RECORD_INTERVAL;

        float[] xTime = new float[records];
        float[] yOrm = new float[records];
        float[] yTarget = new float[records];
        float[] yFlux = new float[records];
        float[] yGraphite = new float[records];
        float[] yHidden = new float[records];
        float[] yXenon = new float[records];
        float[] yVoiding = new float[records];

        double minOrm = Double.MAX_VALUE;
        double minOrmTime = 0.0;
        double maxOrm = -Double.MAX_VALUE;
        double maxOrmTime = 0.0;
        double withdrawnLimitTime = -1.0;
        double allWithdrawnLimitTime = -1.0;
        double insertedLimitTime = -1.0;
        double promptExcursionTime = -1.0;

        initModels();

        for (int idx = 0; idx < steps; idx++) {
            double time = idx * STEP_TIME;
            updateSetpoint(time);
            runStep();

            if (orm < minOrm) {
                minOrm = orm;
                minOrmTime = time;
            }
            if (orm > maxOrm) {
                maxOrm = orm;
                maxOrmTime = time;
            }
            if (manualRodsWithdrawnLimit && withdrawnLimitTime < 0) {
                withdrawnLimitTime = time;
            }
            if (allRodsWithdrawnLimit && allWithdrawnLimitTime < 0) {
                allWithdrawnLimitTime = time;
            }
            if (manualRodsInsertedLimit && insertedLimitTime < 0) {
                insertedLimitTime = time;
            }
            if (neutronFluxModel.isPromptExcursion()
                    && promptExcursionTime < 0) {
                promptExcursionTime = time;
            }

            if (idx % RECORD_INTERVAL == 0 && idx / RECORD_INTERVAL < records) {
                int rec = idx / RECORD_INTERVAL;
                xTime[rec] = (float) (time / 60);
                yOrm[rec] = (float) orm;
                yTarget[rec] = (float) neutronFluxTarget;
                yFlux[rec] = (float) neutronFlux;
                yGraphite[rec] = (float) graphiteModel.getYGraphie();
                yHidden[rec] = (float) graphiteModel.getHiddenValue();
                yXenon[rec] = (float) xenonModel.getYXenon();
                yVoiding[rec] = (float) voiding;
            }
        }

        System.out.println(title);
        System.out.printf("Minimum ORM: %.2f rods at %.1f min%n",
                minOrm, minOrmTime / 60);
        System.out.printf("Maximum ORM: %.2f rods at %.1f min%n",
                maxOrm, maxOrmTime / 60);
        System.out.printf("Final ORM: %.2f rods%n", orm);
        if (withdrawnLimitTime >= 0) {
            System.out.printf("Manual rods fully withdrawn first at "
                    + "%.1f min%n", withdrawnLimitTime / 60);
        }
        if (allWithdrawnLimitTime >= 0) {
            System.out.printf("Automatic and short rods fully withdrawn "
                    + "first at %.1f min%n", allWithdrawnLimitTime / 60);
        }
        if (insertedLimitTime >= 0) {
            System.out.printf("Manual rods fully inserted first at "
                    + "%.1f min%n", insertedLimitTime / 60);
        }
        if (promptExcursionTime >= 0) {
            System.out.printf("Prompt excursion at %.1f min%n",
                    promptExcursionTime / 60);
        }

        showPlot(xTime, yOrm, yTarget, yFlux, yGraphite, yHidden, yXenon,
                yVoiding);
    }

    /**
     * Sets the neutron flux target and the power gradient of the phase that
     * the given time belongs to and moves the neutron flux setpoint towards
     * the target with the power gradient.
     *
     * @param time Simulation time in seconds
     */
    private void updateSetpoint(double time) {
        for (int idx = 0; idx < phaseStartTimes.length; idx++) {
            if (time >= phaseStartTimes[idx]) {
                neutronFluxTarget = phaseTargets.get(idx);
                powerGradient = phaseGradients.get(idx);
            }
        }
        neutronFluxSetpoint = moveTowards(neutronFluxSetpoint,
                neutronFluxTarget, powerGradient * STEP_TIME);
    }

    /**
     * Calculates one simulation step in the same order as ReactorCore: the
     * reactivity is formed from the outputs of the previous step, the rods
     * are positioned, the neutron flux is determined and fed into the xenon
     * and graphite effect models.
     */
    private void runStep() {
        reactivity = ReactorCore.REACTIVITY_BASE
                - xenonModel.getYXenonContribution()
                * ReactorCore.REACTIVITY_XENON
                - graphiteModel.getYGraphie() * ReactorCore.REACTIVITY_GRAPHITE
                - getTemperatureReactivity()
                * ReactorCore.REACTIVITY_TEMPERATURE
                + getVoidingReactivity() * ReactorCore.REACTIVITY_VOIDING;
        choked = graphiteModel.isChoked();

        // In the choked state the flux can not follow a setpoint above it, so
        // the global control withdraws the rods until it reaches the limit of
        // the excess reactivity, and the flux model has to show where the flux
        // ends up with this excess.
        boolean excessLimitActive = choked
                && neutronFluxSetpoint > neutronFlux;
        double excessReactivity = 0.0;
        if (excessLimitActive) {
            excessReactivity = ReactorCore.MAX_EXCESS_REACTIVITY;
        }

        // The manual rods take the part of the required absorption that the
        // automatic and short rods do not provide in their normal positions.
        double requiredAbsorption = (reactivity - excessReactivity) / 100
                * MAX_ABSORPTION;
        double controlRodsAbsorption = AUTOMATIC_RODS * AUTO_ROD_POSITION
                / ROD_LENGTH + SHORT_RODS_ABSORPTION;
        setManualRodPositions(requiredAbsorption - controlRodsAbsorption);
        double manualAbsorption = 0.0;
        double manualOrmAbsorption = 0.0;
        for (double position : manualRodPositions) {
            manualAbsorption += getManualRodAbsorption(position);
            manualOrmAbsorption += getManualRodOrmAbsorption(position);
        }

        // With all manual rods withdrawn, the global and the local control
        // withdraw the automatic and the short rods as far as needed. Both
        // absorb linearly over their stroke, so only their sum matters.
        if (manualRodsWithdrawnLimit) {
            controlRodsAbsorption = requiredAbsorption - manualAbsorption;
        }
        allRodsWithdrawnLimit = controlRodsAbsorption < 0.0;
        controlRodsAbsorption = Math.max(0.0, controlRodsAbsorption);

        rodAbsorption = (manualAbsorption + controlRodsAbsorption)
                / MAX_ABSORPTION * 100;
        orm = (manualOrmAbsorption + controlRodsAbsorption)
                / MAX_ABSORPTION * 37;

        if (allRodsWithdrawnLimit || manualRodsInsertedLimit
                || excessLimitActive) {
            neutronFluxModel.setInputs(rodAbsorption, reactivity, choked);
            neutronFluxModel.run();
            neutronFlux = neutronFluxModel.getYNeutronFlux();
        } else {
            // The control loop brings the neutron flux back to the setpoint
            // with the power gradient if it was lost before.
            neutronFlux = moveTowards(neutronFlux, neutronFluxSetpoint,
                    powerGradient * STEP_TIME);
            neutronFluxModel.setInitialConditions(rodAbsorption,
                    rodAbsorption, neutronFlux);
        }

        voiding += (interpolate(voidingFluxPoints, voidingPoints, neutronFlux)
                - voiding) / T_VOIDING * STEP_TIME;
        coreTemperature += (interpolate(temperatureFluxPoints,
                temperaturePoints, neutronFlux) - coreTemperature)
                / T_CORE_TEMPERATURE * STEP_TIME;

        xenonModel.setInputs(neutronFlux, choked);
        xenonModel.run();
        graphiteModel.setInputs(neutronFlux, rodAbsorption);
        graphiteModel.run();
    }

    /**
     * Emulates the operator, who distributes the given absorption over the
     * manual rods. Because the operator may move any number of rods at the
     * same time, the rods are set immediately: as many rods as needed are
     * fully inserted, one rod is partially inserted and all others are fully
     * withdrawn. A fully withdrawn rod still absorbs ROD_TIP_ABSORPTION, so
     * that each fully inserted rod adds 1 - ROD_TIP_ABSORPTION to the
     * absorption of the withdrawn rods. If the manual rods cannot provide the
     * absorption, they stay at their end position and the corresponding limit
     * flag is set.
     *
     * @param absorption Required sum of the absorption of all manual rods
     */
    private void setManualRodPositions(double absorption) {
        double absorptionPerRod = 1.0 - ROD_TIP_ABSORPTION;
        double maxAdditional = MANUAL_RODS * absorptionPerRod;
        double additional = absorption - MANUAL_RODS * ROD_TIP_ABSORPTION;
        manualRodsWithdrawnLimit = additional < 0.0;
        manualRodsInsertedLimit = additional > maxAdditional;
        additional = Math.max(0.0, Math.min(maxAdditional, additional));

        int insertedRods = (int) (additional / absorptionPerRod);
        double partialAdditional = additional
                - insertedRods * absorptionPerRod;
        for (int idx = 0; idx < MANUAL_RODS; idx++) {
            if (idx < insertedRods) {
                manualRodPositions[idx] = ROD_FULL_INSERT;
            } else if (idx == insertedRods && partialAdditional > 0.0) {
                // Inverse of the linear part of getManualRodAbsorption
                manualRodPositions[idx] = ROD_TIP_LENGTH
                        + (ROD_LENGTH - ROD_TIP_LENGTH)
                        * (ROD_TIP_ABSORPTION + partialAdditional);
            } else {
                manualRodPositions[idx] = 0.0;
            }
        }
    }

    /**
     * Returns the absorption of a manual rod like ControlRod, which includes
     * the rod tip effect that lets a nearly withdrawn rod absorb more than a
     * slightly inserted one.
     *
     * @param position Insertion depth in meters
     * @return Absorption between 0.0 and 1.0
     */
    private static double getManualRodAbsorption(double position) {
        if (position <= ROD_TIP_LENGTH) {
            return ROD_TIP_ABSORPTION
                    - position * (ROD_TIP_ABSORPTION / ROD_TIP_LENGTH);
        } else if (position >= ROD_LENGTH) {
            return 1.0;
        }
        return 1.0 / (ROD_LENGTH - ROD_TIP_LENGTH)
                * (position - ROD_TIP_LENGTH);
    }

    /**
     * Returns the absorption of a manual rod as it is used for the ORM, which
     * is linear over the insertion depth without the rod tip effect.
     *
     * @param position Insertion depth in meters
     * @return Absorption between 0.0 and 1.0
     */
    private static double getManualRodOrmAbsorption(double position) {
        return Math.max(0.0, Math.min(1.0, position / ROD_LENGTH));
    }

    /**
     * Returns the temperature contribution (0..100 %) with the same function
     * that ReactorCore uses.
     */
    private double getTemperatureReactivity() {
        return 100.0 * (1.0 - Math.exp((310.0 - coreTemperature) / 100.0));
    }

    /**
     * Returns the voiding contribution (0..100 %) with the same function that
     * ReactorCore uses.
     */
    private double getVoidingReactivity() {
        if (voiding <= 8.0) {
            return 0.0;
        }
        return 0.541 * (voiding - 8.0) * (voiding - 8.0);
    }

    /**
     * Interpolates a characteristic linearly between its points and keeps
     * the end values outside of them.
     *
     * @param xPoints Input values in ascending order
     * @param yPoints Output values that belong to xPoints
     * @param x Input value
     * @return Interpolated output value
     */
    private static double interpolate(double[] xPoints, double[] yPoints,
            double x) {
        if (x <= xPoints[0]) {
            return yPoints[0];
        }
        for (int idx = 1; idx < xPoints.length; idx++) {
            if (x <= xPoints[idx]) {
                return yPoints[idx - 1]
                        + (yPoints[idx] - yPoints[idx - 1])
                        / (xPoints[idx] - xPoints[idx - 1])
                        * (x - xPoints[idx - 1]);
            }
        }
        return yPoints[yPoints.length - 1];
    }

    /**
     * Moves a value towards a target by at most the given step.
     *
     * @param value Current value
     * @param target Value to move to
     * @param maxStep Maximum change, must be positive
     * @return New value, which is the target once it is reached
     */
    private static double moveTowards(double value, double target,
            double maxStep) {
        if (Math.abs(target - value) <= maxStep) {
            return target;
        } else if (target > value) {
            return value + maxStep;
        }
        return value - maxStep;
    }

    /**
     * Shows all recorded values in one plot window with four y axes, which
     * group the neutron flux values, the ORM, the poisoning effects and the
     * voiding by their units. The lines get colors close to the color of the
     * ruler of their y axis (blue, green, red and olive), so that each line
     * can be assigned to its axis.
     */
    private void showPlot(float[] xTime, float[] yOrm, float[] yTarget,
            float[] yFlux, float[] yGraphite, float[] yHidden,
            float[] yXenon, float[] yVoiding) {
        FigureJPane fig = (FigureJPane) figure();
        fig.setYRulers(4);
        MYAxes ax = (MYAxes) fig.getLastAxes();
        ax.setHold(true);
        Legend le = new Legend();

        addLine(ax, le, 1, xTime, yTarget, "Neutron Flux Target",
                new Color(128, 128, 128));
        addLine(ax, le, 1, xTime, yFlux, "Neutron Flux",
                new Color(0, 90, 200));
        addLine(ax, le, 2, xTime, yOrm, "ORM",
                new Color(0, 150, 0));
        addLine(ax, le, 3, xTime, yXenon, "Xenon",
                new Color(220, 0, 0));
        addLine(ax, le, 3, xTime, yGraphite, "Graphite Effect",
                new Color(140, 0, 160));
        addLine(ax, le, 3, xTime, yHidden, "Graphite Hidden Value",
                new Color(240, 120, 200));
        addLine(ax, le, 4, xTime, yVoiding, "Voiding",
                new Color(128, 128, 0));

        ax.yLim(1, 0, 110);
        ax.yLim(2, 0, 40);
        ax.yLim(3, 0, 150);
        ax.yLim(4, 0, 25);
        ax.autoX();

        ax.ylabel(1, "Neutron Flux (%N)");
        ax.ylabel(2, "ORM (Rods)");
        ax.ylabel(3, "Xenon (%Xe), Graphite (%)");
        ax.ylabel(4, "Voiding (%V)");
        ax.xlabel("Simulation Time (Minutes)");

        fig.addLegend(le);
        le.setLocationInsideAxes(ax);
    }

    private static void addLine(MYAxes ax, Legend le, int yAxis,
            float[] x, float[] y, String label, Color color) {
        Line l = new Line();
        l.setLabel(label);
        l.setData(x, y);
        l.setLineColor(color);
        ax.addLine(yAxis, l);
        le.addLine(l);
    }
}
