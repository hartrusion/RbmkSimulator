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

    private double uNeutronFlux;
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

    public void setInputs(double uNeutronFlux) {
        this.uNeutronFlux = uNeutronFlux;
    }

    @Override
    public void run() {
        double dXHidden;
        double dXGraphite;

        // Calculate state space variable derivatives
        dXHidden = (fluxFilter(uNeutronFlux)
                - feedbackWeighting(uNeutronFlux) * xHidden)
                / T_GRAPHITE;
        
        // Modify hidden variable to go down faster than it goes up, otherwise 
        // we need to wait way too long.
        if (dXHidden < 0.0) {
            dXHidden = dXHidden * 3.0;
        }
        
        dXGraphite = (outputWeighting(uNeutronFlux) * xHidden
                - xGraphite) / T_OUT;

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
