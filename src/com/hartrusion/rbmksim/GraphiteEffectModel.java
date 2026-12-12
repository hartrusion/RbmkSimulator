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
 * The graphite effect is named after the influence of the graphite temperature
 * with its coefficient on reactivity but has nothing to do with it. It turned
 * out that xenon is not sufficient to trigger the accident so another effect
 * has to be taken into account.
 * <p>
 * This thing here models a value that will eat up reactivity after having a
 * long time on 50 % power and further reducing power after that.
 * <p>
 * Having a power drop after 50 % power for some time will result in a spike of
 * this 
 *
 * @author Viktor Alexander Hartung
 */
public class GraphiteEffectModel implements Runnable {

    /**
     * Step time in Seconds
     */
    private double stepTime = 0.1;

    /**
     * Time constant for the behavior of the whole effect in seconds. This is
     * set to a higher value compared to the neutron flux. A good rule of thumb
     * is to have the double time than T_IODINE in the xenon model.
     */
    private static final double T_GRAPHITE = 400;

    /**
     * The output value will get a T1 behavior with this time constant applied.
     */
    private static final double T_OUT = 80;

    /**
     * Total rod absorption in percent at which the hidden value decays with
     * {@link #DECAY_FACTOR_FAST}. It is the absorption of the rods when all
     * manual rods are withdrawn, the automatic rods are withdrawn by 70 % and
     * the short rods are inserted halfway: 28 manual rods at their tip
     * absorption of 0.03, 5 automatic rods at 0.3 and 4 short rods at 0.3 make
     * 3.54 of the maximum absorption of 35.4.
     */
    private static final double DECAY_ROD_ABSORPTION_FAST = 10.0;

    /**
     * Factor on the decay of the hidden value while the rod absorption is at
     * or below {@link #DECAY_ROD_ABSORPTION_FAST}. The few rods that are still
     * inserted then can no longer hold the reactor, so the graphite effect
     * has to vanish fast enough to make the reactor critical with the rods
     * that are left.
     */
    private static final double DECAY_FACTOR_FAST = 3.0;

    /**
     * Total rod absorption in percent at which the hidden value decays with
     * {@link #DECAY_FACTOR_SLOW}. It is the rod position of
     * {@link #DECAY_ROD_ABSORPTION_FAST} with 4 manual rods fully inserted in
     * addition, which adds 4 times 0.97 to make 7.42 of the maximum absorption
     * of 35.4.
     */
    private static final double DECAY_ROD_ABSORPTION_SLOW = 20.96;

    /**
     * Factor on the decay of the hidden value while the rod absorption is at
     * or above {@link #DECAY_ROD_ABSORPTION_SLOW}. Because the reactor still
     * has enough rods inserted to be controlled, the graphite effect decays
     * slowly here, so that it does not release its reactivity faster than the
     * operator can follow when the reactivity crosses zero.
     */
    private static final double DECAY_FACTOR_SLOW = 0.2;

    /**
     * Factor on the decrease of the graphite effect output while the reactor
     * is choked and the neutron flux is at least
     * {@link #CHOKED_DECAY_FLUX_FULL}. The choked state is meant to be held
     * for 10 to 20 minutes of simulation time, so that the operator can work
     * on other parts of the plant, but the falling output would release its
     * reactivity within a few minutes. This factor has no physical meaning and
     * only serves this game play.
     */
    private static final double CHOKED_GRAPHITE_DECAY_FACTOR = 0.02;

    /**
     * Neutron flux in %N up to which the output decreases at its normal
     * speed in the choked state. Below this flux, the reactor is still shut
     * down, so the graphite effect has to vanish to let it become critical.
     */
    private static final double CHOKED_DECAY_FLUX_START = 0.1;

    /**
     * Neutron flux in %N from which the output decreases with
     * {@link #CHOKED_GRAPHITE_DECAY_FACTOR} in the choked state. Between
     * {@link #CHOKED_DECAY_FLUX_START} and this flux, the factor falls
     * linearly from 1.0, so that it does not change in a step when the
     * reactor becomes critical again.
     */
    private static final double CHOKED_DECAY_FLUX_FULL = 1.0;

    private double uNeutronFlux;

    /**
     * Total absorption of all control rods in percent of the absorption with
     * all rods inserted, without the displacer boost. It sets how fast the
     * hidden value decays.
     */
    private double uRodAbsorption;

    private double xHidden;
    private double xGraphite;
    
    /**
     * The reactor is in a so called choke state. It can't be powered up 
     * further than 6 % of neutron flux.
     */
    private boolean choked;

    /**
     * The reactor is in a so called "choked" state. Positive reactivity will 
     * not result in any increase in neutron flux above 6 %. The choke effect 
     * will start from 5 % and will be fully present at 6 %.
     * 
     * @return 
     */
    public boolean isChoked() {
        return choked;
    }

    /**
     * Sets the inputs for the next call of {@link #run()}.
     *
     * @param uNeutronFlux Neutron flux in %N
     * @param uRodAbsorption Total rod absorption in percent, without the
     * displacer boost
     */
    public void setInputs(double uNeutronFlux, double uRodAbsorption) {
        this.uNeutronFlux = uNeutronFlux;
        this.uRodAbsorption = uRodAbsorption;
    }

    @Override
    public void run() {
        double dXHidden;
        double dXGraphite;

        // Calculate state space variable derivatives
        dXHidden = (fluxFilter(uNeutronFlux)
                - feedbackWeighting(uNeutronFlux) * xHidden)
                / T_GRAPHITE;

        // A constant decay speed is either too slow to ever make the reactor
        // critical again after the rods are withdrawn, or so fast that the
        // reactor can not be controlled when the reactivity crosses zero. The
        // decay therefore depends on how many rods are still inserted.
        if (dXHidden < 0.0) {
            dXHidden = dXHidden * decayWeighting(uRodAbsorption);
        }

        dXGraphite = (outputWeighting(uNeutronFlux) * xHidden
                - xGraphite) / T_OUT;

        // Once the choked reactor runs again, its graphite effect shall stay
        // nearly constant, so only the decrease is slowed down.
        if (choked && dXGraphite < 0.0) {
            dXGraphite = dXGraphite * chokedOutputDecayWeighting(uNeutronFlux);
        }

        // Forward euler
        xHidden += dXHidden * stepTime;
        if (xHidden >= 150.0) { // Limit to 150 %
            xHidden = 150.0;
        }
        xGraphite += dXGraphite * stepTime;

        // Set the choke either to present if the reactor goes to 0 Neutrons 
        // with graphite effect in place or reset it if the graphite effect 
        // is vanished (or was not present at all).
        if (uNeutronFlux < 0.1) {
            choked = xGraphite >= 10;
        }
    }

    public void setStepTime(double stepTime) {
        this.stepTime = stepTime;
    }

    public double getHiddenValue() {
        return xHidden;
    }

    public double getYGraphie() {
        return xGraphite;
    }

    /**
     * Filters the relevant flux values. Returns 100 between 40 and 60 and
     * returns 0 below 20 and above 70. Between those there will be linear
     * interpolation. This is to have the effect build up only in a certain
     * power range.
     *
     * @param flux from 0 to 100
     * @return value between 0 and 100
     */
    private double fluxFilter(double flux) {
        if (flux <= 20 || flux > 70) {
            return 0.0;
        } else if (flux > 20 && flux <= 30) {
            return 10 * flux - 200;
        } else if (flux > 60 && flux <= 70) {
            return -10 * flux + 700;
        }
        // between 40 and 60:
        return 100;
    }

    /**
     * Weighted feedback factor that will influence the decay speed of the
     * integrated value. Between 1 and 10 % there is only a factor of 0.1.
     *
     * @param flux from 0 to 100
     * @return value between 0 and 1
     */
    private double feedbackWeighting(double flux) {
        if (flux <= 0.1) {
            return 2.0; // 1.0: full decay, values higher than 1: fast decay
        } else if (flux > 0.1 && flux <= 20) {
            return 0.0; // no decay
        } else if (flux > 20 && flux < 40) {
            return 0.05 * flux - 1;
        }
        // >= 40:
        return 1.0;
    }

    /**
     * Returns a weight value to make the output only for low flux values. It
     * will simply disappear on higher flux values above 64 %.
     *
     * @param flux from 0 to 100
     * @return value between 0 and 1
     */
    private double outputWeighting(double flux) {
        if (flux <= 15) {
            return 1.0;
//        } else if (flux > 15 && flux < 64) {
//            return -0.0204081632653061 * flux + 1.30612244897959;
        } else if (flux > 15 && flux < 44) {
            return -0.03448275862 * flux + 1.51724137931;
        }
        return 0;
    }
    
    /**
     * Returns the factor on the decay of the hidden value. It is
     * {@link #DECAY_FACTOR_FAST} up to {@link #DECAY_ROD_ABSORPTION_FAST},
     * {@link #DECAY_FACTOR_SLOW} from {@link #DECAY_ROD_ABSORPTION_SLOW} on and
     * linearly interpolated in between.
     *
     * @param rodAbsorption Total rod absorption in percent
     * @return Factor between DECAY_FACTOR_SLOW and DECAY_FACTOR_FAST
     */
    private double decayWeighting(double rodAbsorption) {
        if (rodAbsorption <= DECAY_ROD_ABSORPTION_FAST) {
            return DECAY_FACTOR_FAST;
        } else if (rodAbsorption >= DECAY_ROD_ABSORPTION_SLOW) {
            return DECAY_FACTOR_SLOW;
        }
        return DECAY_FACTOR_FAST + (DECAY_FACTOR_SLOW - DECAY_FACTOR_FAST)
                / (DECAY_ROD_ABSORPTION_SLOW - DECAY_ROD_ABSORPTION_FAST)
                * (rodAbsorption - DECAY_ROD_ABSORPTION_FAST);
    }

    /**
     * Returns the factor on the decrease of the output in the choked state.
     * It is 1.0 up to {@link #CHOKED_DECAY_FLUX_START},
     * {@link #CHOKED_GRAPHITE_DECAY_FACTOR} from
     * {@link #CHOKED_DECAY_FLUX_FULL} on and linearly interpolated in between.
     *
     * @param flux Neutron flux in %N
     * @return Factor between CHOKED_GRAPHITE_DECAY_FACTOR and 1.0
     */
    private double chokedOutputDecayWeighting(double flux) {
        if (flux <= CHOKED_DECAY_FLUX_START) {
            return 1.0;
        } else if (flux >= CHOKED_DECAY_FLUX_FULL) {
            return CHOKED_GRAPHITE_DECAY_FACTOR;
        }
        return 1.0 + (CHOKED_GRAPHITE_DECAY_FACTOR - 1.0)
                / (CHOKED_DECAY_FLUX_FULL - CHOKED_DECAY_FLUX_START)
                * (flux - CHOKED_DECAY_FLUX_START);
    }

    public void setStateSpaceVariable(int idx, double x) {
        switch (idx) {
            case 0 ->
                xHidden = x;
            case 1 ->
                xGraphite = x;
            case 2 ->
                uNeutronFlux = x;
            case 3 ->
                choked = x >= 0.5;
        }
    }

    public double getStateSpaceVariable(int idx) {
        switch (idx) {
            case 0:
                return xHidden;
            case 1:
                return xGraphite;
            case 2:
                return uNeutronFlux;
            case 3:
                // The choked state is a latch, so it is saved as 1.0 or 0.0
                // together with the other state variables.
                if (choked) {
                    return 1.0;
                }
                return 0.0;
        }
        throw new IllegalArgumentException("Provided index not exsisting.");
    }

}
