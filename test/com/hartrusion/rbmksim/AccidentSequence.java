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
 * Test plot of the planned load sequence that leads to the accident. It starts
 * from a balanced full load state, holds full load for 5 minutes, reduces the
 * power to 50 %N, holds half load for 20 minutes, reduces the power to 22 %N
 * and holds it for 10 minutes, all with the power gradient of 0.2 %N/s. The
 * reactivity balance and the plot are provided by ReactivityBalanceRun, and
 * the sequence is described in docs/AccidentSequence.md.
 * <p>
 * LLM code generated with Claude Opus 5.5
 *
 * @author Viktor Alexander Hartung
 */
public class AccidentSequence {

    /**
     * @param args the command line arguments
     */
    public static void main(String args[]) {
        ReactivityBalanceRun run = new ReactivityBalanceRun();
        // Iodine, xenon and hidden value of a balanced full load state.
        run.setInitialState(100, 99.983, 99.995, 0.0149);
        // The value at 25 %N is the voiding that was observed at about
        // 800 MWth, the value at 100 %N is the voiding at full load with three
        // main circulation pumps per loop. The value at 0 %N is an assumption
        // without reference that places the voiding at the point where the
        // void reactivity starts.
        run.setVoidingCharacteristic(new double[]{0, 25, 100},
                new double[]{8.0, 19.3, 21.677});
        // The core temperature keeps its full load value, because its
        // reactivity contribution hardly changes above 50 % load.
        run.setCoreTemperatureCharacteristic(new double[]{100},
                new double[]{908.15});
        run.addPhase(100, 0.2, 5 * 60);
        run.addPhase(50, 0.2, 20 * 60);
        run.addPhase(22, 0.05, 20 * 60);
        run.run("Accident sequence");
    }
}
