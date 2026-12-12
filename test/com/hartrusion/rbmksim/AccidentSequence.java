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

/**
 * Test plot that runs the planned load sequence of the accident sequence on the
 * xenon and graphite effect models and shows how much operational reactivity
 * margin (ORM) the operator has left at each point of the sequence. The
 * sequence and its background are described in docs/AccidentSequence.md.
 * <p>
 * Unlike GraphiteEffect, which only feeds a neutron flux curve into the
 * models, this test also closes the reactivity balance of ReactorCore. The
 * global power control is not simulated. Instead, the five automatic rods are
 * assumed to stay in the middle of their range, and the operator balances the
 * reactivity with the manual rods alone, so that the neutron flux follows its
 * setpoint. Because the operator may move any number of manual rods at the
 * same time, the test sets the manual rods immediately to the absorption that
 * is required. Only when all manual rods are fully withdrawn or fully
 * inserted, the rod absorption can no longer follow the reactivity, and the
 * NeutronFluxModel then calculates the neutron flux from the remaining
 * reactivity difference. As soon as the manual rods are back in their range,
 * the control is assumed to bring the neutron flux back to its setpoint with
 * the power gradient, which is a simplification for a reactor that may have
 * been nearly shut down.
 * <p>
 * The thermal hydraulics are not simulated either. The voiding follows a
 * static characteristic over the neutron flux with a first order delay, and
 * the core temperature keeps its full load value, because its reactivity
 * contribution hardly changes above 50 % load. The short rods keep their full
 * load positions, because the local control mainly redistributes the power
 * within the core.
 * <p>
 * The reactivity coefficients and the absorption characteristics of the rods
 * are private in ReactorCore and ControlRod and are therefore repeated here.
 * They have to be kept in line with those classes when they change.
 * <p>
 * LLM code generated with Claude Opus 5.5
 *
 * @author Viktor Alexander Hartung
 */
public class AccidentSequence {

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

    /**
     * Start times of the sequence phases in seconds. At the start of each
     * phase, the neutron flux target is set to the value of PHASE_TARGETS and
     * the power gradient to the value of PHASE_GRADIENTS. The sequence holds
     * full load for 5 minutes, reduces to 50 %N, which takes 250 s with
     * 0.2 %N/s, holds half load for 20 minutes and then reduces to 22 %N,
     * which takes 140 s with 0.2 %N/s.
     */
    private static final double[] PHASE_START_TIMES = {0, 300,
        300 + 250 + 20 * 60};

    /**
     * Neutron flux target in %N for each phase of PHASE_START_TIMES.
     */
    private static final double[] PHASE_TARGETS = {100, 50, 22};

    /**
     * Power gradient in %N/s for each phase of PHASE_START_TIMES, which is the
     * value that the operator sets on the reactor control panel.
     */
    private static final double[] PHASE_GRADIENTS = {0.2, 0.2, 0.2};

    /**
     * Total simulation time in seconds, which ends 10 minutes after the ramp
     * of the last phase would have reached its target. If the automatic rods
     * manual rods reach their limit, the neutron flux does not reach the
     * target in time, but the hold time stays the same.
     */
    private static final double SIMULATION_TIME = PHASE_START_TIMES[2]
            + (50 - 22) / 0.2 + 10 * 60;

    private static final double REACTIVITY_BASE = 82.7;
    private static final double REACTIVITY_XENON = 0.50;
    private static final double REACTIVITY_GRAPHITE = 0.41;
    private static final double REACTIVITY_TEMPERATURE = 0.0841;
    private static final double REACTIVITY_VOIDING = 0.094;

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
     * stay in the middle of their range.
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
     * are inserted between 4.7 m and 6.0 m from below.
     */
    private static final double SHORT_RODS_ABSORPTION = 1.2106;

    private static final double FULL_LOAD_IODINE = 99.983;
    private static final double FULL_LOAD_XENON = 99.995;
    private static final double FULL_LOAD_GRAPHITE_HIDDEN = 0.0149;

    /**
     * Average temperature of the fuel elements in Kelvin at full load.
     */
    private static final double FULL_LOAD_CORE_TEMPERATURE = 908.15;

    /**
     * Neutron flux values in %N of the static voiding characteristic. The
     * value at 25 %N is the voiding that was observed at about 800 MWth, the
     * value at 100 %N is the voiding at full load with three main circulation
     * pumps per loop. The value at 0 %N is an assumption without reference
     * that places the voiding at the point where the void reactivity starts.
     */
    private static final double[] VOIDING_FLUX_POINTS = {0, 25, 100};

    /**
     * Voiding values in %V that belong to VOIDING_FLUX_POINTS.
     */
    private static final double[] VOIDING_POINTS = {8.0, 19.3, 21.677};

    /**
     * Time constant in seconds of the delay with which the voiding follows the
     * static characteristic, which represents the heat storage in the fuel and
     * the transport of the steam through the channels.
     */
    private static final double T_VOIDING = 10.0;

    private final XenonModel xenonModel = new XenonModel();
    private final GraphiteEffectModel graphiteModel = new GraphiteEffectModel();
    private final NeutronFluxModel neutronFluxModel = new NeutronFluxModel();

    /**
     * Insertion depth of each manual rod in meters, 0.0 is fully withdrawn.
     */
    private final double[] manualRodPositions = new double[MANUAL_RODS];

    private double voiding;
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

    private double orm;

    /**
     * Is true while all manual rods are fully withdrawn and the rod
     * absorption is still higher than the reactivity, so that the neutron
     * flux falls below its setpoint.
     */
    private boolean manualRodsWithdrawnLimit;

    /**
     * Is true while all manual rods are fully inserted and the rod absorption
     * is still lower than the reactivity, so that the neutron flux rises
     * above its setpoint.
     */
    private boolean manualRodsInsertedLimit;

    /**
     * Sets all models to the full load state. The manual rods need no
     * initial position, because the first step sets them to the absorption
     * that balances the reactivity.
     */
    private void initFullLoad() {
        xenonModel.setStepTime(STEP_TIME);
        xenonModel.setStateSpaceVariable(0, FULL_LOAD_IODINE);
        xenonModel.setStateSpaceVariable(1, FULL_LOAD_XENON);
        graphiteModel.setStepTime(STEP_TIME);
        graphiteModel.setStateSpaceVariable(0, FULL_LOAD_GRAPHITE_HIDDEN);
        neutronFluxModel.setStepTime(STEP_TIME);
        neutronFlux = 100.0;
        neutronFluxSetpoint = 100.0;
        voiding = VOIDING_POINTS[VOIDING_POINTS.length - 1];
    }

    /**
     * Runs the whole sequence and shows the recorded values in a plot window.
     */
    public void run() {
        int steps = (int) (SIMULATION_TIME / STEP_TIME);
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
        double withdrawnLimitTime = -1.0;
        double insertedLimitTime = -1.0;
        double promptExcursionTime = -1.0;

        initFullLoad();

        for (int idx = 0; idx < steps; idx++) {
            double time = idx * STEP_TIME;
            updateSetpoint(time);
            runStep();

            if (orm < minOrm) {
                minOrm = orm;
                minOrmTime = time;
            }
            if (manualRodsWithdrawnLimit && withdrawnLimitTime < 0) {
                withdrawnLimitTime = time;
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

        System.out.printf("Minimum ORM: %.2f rods at %.1f min%n",
                minOrm, minOrmTime / 60);
        System.out.printf("Final ORM: %.2f rods%n", orm);
        if (withdrawnLimitTime >= 0) {
            System.out.printf("Manual rods fully withdrawn first at "
                    + "%.1f min%n", withdrawnLimitTime / 60);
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
        for (int idx = 0; idx < PHASE_START_TIMES.length; idx++) {
            if (time >= PHASE_START_TIMES[idx]) {
                neutronFluxTarget = PHASE_TARGETS[idx];
                powerGradient = PHASE_GRADIENTS[idx];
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
        reactivity = REACTIVITY_BASE
                - xenonModel.getYXenonContribution() * REACTIVITY_XENON
                - graphiteModel.getYGraphie() * REACTIVITY_GRAPHITE
                - getTemperatureReactivity() * REACTIVITY_TEMPERATURE
                + getVoidingReactivity() * REACTIVITY_VOIDING;

        // The manual rods take the part of the required absorption that the
        // automatic and short rods do not provide.
        double requiredAbsorption = reactivity / 100 * MAX_ABSORPTION;
        double autoRodsAbsorption = AUTOMATIC_RODS * AUTO_ROD_POSITION
                / ROD_LENGTH;
        setManualRodPositions(requiredAbsorption - autoRodsAbsorption
                - SHORT_RODS_ABSORPTION);
        double manualAbsorption = 0.0;
        double manualOrmAbsorption = 0.0;
        for (double position : manualRodPositions) {
            manualAbsorption += getManualRodAbsorption(position);
            manualOrmAbsorption += getManualRodOrmAbsorption(position);
        }

        rodAbsorption = (manualAbsorption + SHORT_RODS_ABSORPTION
                + autoRodsAbsorption) / MAX_ABSORPTION * 100;
        orm = (manualOrmAbsorption + SHORT_RODS_ABSORPTION
                + autoRodsAbsorption) / MAX_ABSORPTION * 37;

        if (manualRodsWithdrawnLimit || manualRodsInsertedLimit) {
            neutronFluxModel.setInputs(rodAbsorption, reactivity);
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

        voiding += (getStaticVoiding(neutronFlux) - voiding)
                / T_VOIDING * STEP_TIME;

        xenonModel.setInputs(neutronFlux);
        xenonModel.run();
        graphiteModel.setInputs(neutronFlux);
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

    private static double getTemperatureReactivity() {
        return 100.0 * (1.0 - Math.exp(
                (310.0 - FULL_LOAD_CORE_TEMPERATURE) / 100.0));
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
     * Interpolates the static voiding characteristic linearly between the
     * points of VOIDING_FLUX_POINTS and VOIDING_POINTS and keeps the end
     * values outside of them.
     *
     * @param flux Neutron flux in %N
     * @return Voiding in %V
     */
    private static double getStaticVoiding(double flux) {
        if (flux <= VOIDING_FLUX_POINTS[0]) {
            return VOIDING_POINTS[0];
        }
        for (int idx = 1; idx < VOIDING_FLUX_POINTS.length; idx++) {
            if (flux <= VOIDING_FLUX_POINTS[idx]) {
                return VOIDING_POINTS[idx - 1]
                        + (VOIDING_POINTS[idx] - VOIDING_POINTS[idx - 1])
                        / (VOIDING_FLUX_POINTS[idx] - VOIDING_FLUX_POINTS[idx - 1])
                        * (flux - VOIDING_FLUX_POINTS[idx - 1]);
            }
        }
        return VOIDING_POINTS[VOIDING_POINTS.length - 1];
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
        ax.yLim(4, 5, 25);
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

    /**
     * @param args the command line arguments
     */
    public static void main(String args[]) {
        AccidentSequence app = new AccidentSequence();
        app.run();
    }
}
