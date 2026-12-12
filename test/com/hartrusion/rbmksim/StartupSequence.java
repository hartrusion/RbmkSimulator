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

/**
 * Test plot of a startup from the start state, which checks whether the
 * reactivity coefficients allow a startup to full load without running out of
 * manual rods. The reactor starts at 5 %N without xenon and without a hidden
 * value of the graphite effect, holds 5, 7, 9, 11, 13 and 15 %N for 5 minutes
 * each, then rises to 100 %N and holds full load for 20 minutes, so that the
 * xenon builds up, all with the power gradient of 0.2 %N/s. The reactivity
 * balance and the plot are provided by ReactivityBalanceRun.
 * <p>
 * LLM code generated with Claude Opus 5.5
 *
 * @author Viktor Alexander Hartung
 */
public class StartupSequence {

    /**
     * @param args the command line arguments
     */
    public static void main(String args[]) {
        ReactivityBalanceRun run = new ReactivityBalanceRun();
        run.setInitialState(5, 0, 0, 0);
        // There are no steam voids up to 5 %N. The values at 25 %N and 100 %N
        // are the same as for the load reduction.
        run.setVoidingCharacteristic(new double[]{0, 5, 25, 100},
                new double[]{0, 0, 19.3, 21.677});
        // The core is at the temperature of the turbine warmup at 5 %N and
        // reaches its full load temperature at 100 %N, which is an assumption,
        // because the temperature depends on the heatup of the plant and not
        // only on the neutron flux.
        run.setCoreTemperatureCharacteristic(new double[]{5, 100},
                new double[]{490.5, 908.15});
        run.addPhase(5, 0.2, 5 * 60);
        run.addPhase(7, 0.2, 5 * 60);
        run.addPhase(9, 0.2, 5 * 60);
        run.addPhase(11, 0.2, 5 * 60);
        run.addPhase(13, 0.2, 5 * 60);
        run.addPhase(15, 0.2, 5 * 60);
        run.addPhase(100, 0.05, 20 * 60);
        run.run("Startup sequence");
    }
}
