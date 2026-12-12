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

/**
 *
 * @author Viktor Alexander Hartung
 */
public class XenonModel implements Runnable {

    /**
     * Step time in Seconds
     */
    private double stepTime = 0.1;

    /**
     * Time constant for iodine buildup. A realistic value would be 4 hours but
     * that would be ridiculously for a simulator. 5 Minutes however seem to be
     * more reasonable for a simulator, things are comfortable with 2 minutes.
     */
    private static final double T_IODINE = 240;

    // Iodine 136 half life: 6.6 Hours
    // Xenon 136 half life: 9.4 hours -> 9.4/6.6 = 1.384
    private static final double T_XENON = T_IODINE * 1.4;

    /**
     * Time constant for burning xenon at 100 % neutron flux as percentage of
     * the Xenon time constant.
     */
    private static final double T_BURN = T_XENON * 0.2;

    /**
     * Factor on the derivative of the xenon while the reactor is choked and
     * the xenon decreases. The choked state is meant to be held for 10 to 20
     * minutes of simulation time, so that the operator can work on other
     * parts of the plant, but the falling xenon would release so much
     * reactivity within this time that rods would have to be inserted all the
     * time. This factor has no physical meaning and only serves this game
     * play.
     */
    private static final double CHOKED_XENON_DECAY_FACTOR = 0.04;

    private double uNeutronFlux;

    /**
     * Choked state of the graphite effect, which slows down the decrease of
     * the xenon by {@link #CHOKED_XENON_DECAY_FACTOR}.
     */
    private boolean uChoked;

    private double xIodine135 = 0;
    private double xXenon135 = 0;

    private double yXenon;
    private double yIodine;
    private double yXenonContribution;

    public void setInititalState(double xIodine135, double xXenon135) {
        this.xIodine135 = xIodine135;
        this.xXenon135 = xXenon135;
    }

    /**
     * Sets the inputs for the next call of {@link #run()}.
     *
     * @param uNeutronFlux Neutron flux in %N
     * @param uChoked Choked state of the graphite effect
     */
    public void setInputs(double uNeutronFlux, boolean uChoked) {
        this.uNeutronFlux = uNeutronFlux;
        this.uChoked = uChoked;
    }

    @Override
    public void run() {
        double dXIodine135;
        double dXXenon135;

        // Calculate state space variable derivatives
        dXIodine135 = uNeutronFlux / T_IODINE
                - xIodine135 / T_IODINE;

        dXXenon135 = xIodine135 * (1 / T_XENON + 1 / T_BURN)
                - xXenon135 / T_XENON
                - xXenon135 / T_BURN * uNeutronFlux / 100; // weighted fast burn

        // Only the decrease is slowed down, so that the xenon can still build
        // up as usual in the choked state.
        if (uChoked && dXXenon135 < 0.0) {
            dXXenon135 = dXXenon135 * CHOKED_XENON_DECAY_FACTOR;
        }

        // Forward euler
        xIodine135 += dXIodine135 * stepTime;
        xXenon135 += dXXenon135 * stepTime;

        // Update Output variables
        yIodine = xIodine135;
        yXenon = xXenon135;

        updateXenonContribution();
    }

    /**
     * Calculates the xenon contribution (0..100 %) from the raw xenon value,
     * this is a separate function as it's also called when loading a state.
     */
    private void updateXenonContribution() {
        // Calculate xenon contribution modifier
        if (yXenon <= 0.0) {
            yXenonContribution = 0.0;
        } else if (yXenon <= 60.0) {
            // poly 3rd degree for smooth transition
            yXenonContribution = yXenon * yXenon * yXenon / 16200.0
                + yXenon * yXenon / 540.0;
        } else {
            yXenonContribution = 8.0 * yXenon / 9.0 - 33.333333;  
        }
    }

    public double getYXenon() {
        return yXenon;
    }

    /**
     * Returns a value that modifies the xenon contribution by removing the 
     * effect on lower percentages, this will remove the effect during startup 
     * and provide a value between 0 and 100 %.
     * 
     * @return Xenon reactivity contribution modifier between 0 and 100
     */
    public double getYXenonContribution() {
        return yXenonContribution;
    }

    public double getYIodine() {
        return yIodine;
    }

    public void setStepTime(double stepTime) {
        this.stepTime = stepTime;
    }

    public void setStateSpaceVariable(int idx, double x) {
        switch (idx) {
            case 0 ->
                xIodine135 = x;
            case 1 -> {
                xXenon135 = x;
                yXenon = x;
                updateXenonContribution();
            }
            case 2 ->
                uNeutronFlux = x;
        }
    }

    public double getStateSpaceVariable(int idx) {
        switch (idx) {
            case 0:
                return xIodine135;
            case 1:
                return xXenon135;
            case 2:
                return uNeutronFlux;
        }
        throw new IllegalArgumentException("Provided index not exsisting.");
    }
}
