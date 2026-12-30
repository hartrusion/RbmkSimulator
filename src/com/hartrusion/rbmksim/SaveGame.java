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
import com.hartrusion.modeling.initial.AbstractAC;
import com.hartrusion.modeling.initial.AbstractIC;
import java.io.Serializable;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Represents the full current state of the simulator with the ability to
 * restore and save it.
 *
 * @author Viktor Alexander Hartung
 */
public class SaveGame implements Serializable {

    private static final long serialVersionUID = 12L;

    private final LocalDateTime timestamp;

    /**
     * Maps a DomainAnalogySolver name to its list of initial conditions. Each
     * entry represents one solver instance.
     */
    private final LinkedHashMap<String, List<AbstractIC>> networkIC;

    /**
     * Maps a SerialRunner name to its list of automation conditions. Each entry
     * represents one automation runner instance.
     */
    private final LinkedHashMap<String, List<AbstractAC>> automationConditions;

    /**
     * Holds the object that describes the state of the reactor component. This
     * container includes the state space variables for the core state space
     * models.
     */
    private ReactorState reactorState;

    /**
     * Saved as a single variable as there is nothing like this system, no
     * specialized class for this.
     */
    private double condenserVacuum;

    private boolean blowdownBalanceActive;

    private double turbineHPOutSatTemp;

    private boolean startupPressureSetpointActive;

    /**
     * True if the burst disc of the reactor is broken. It is false in save
     * games that were written before the burst disc existed.
     */
    private boolean reactorBurstDisc;

    private final double[][] mcpCavitaionState = new double[2][4];

    /**
     * Cavitation states of the three booster pumps. It is null in save games
     * that were written before the booster pumps got a cavitation state.
     */
    private double[] boosterCavitationState;

    /**
     * Holds the object that describes the state of the turbine component.
     */
    private TurbineState turbineState;

    /**
     * Load of the resin of each line of the condensate polishing in percent,
     * with the name of the line as key. It is null in save games that were
     * written before the polishing had a load.
     */
    private LinkedHashMap<String, Double> polisherLoad;

    /**
     * Name of the current regeneration step of each line of the condensate
     * polishing, with the name of the line as key. It is null in save games
     * that were written before the regeneration was saved.
     */
    private LinkedHashMap<String, String> polisherRegenerationStep;

    /**
     * Calculation cycles until the current regeneration step of each line of
     * the condensate polishing ends, with the name of the line as key. It is
     * null in the same save games as polisherRegenerationStep.
     */
    private LinkedHashMap<String, Integer> polisherRemainingCycles;

    /**
     * Name of the current step of the automatic regeneration of the condensate
     * polishing. It is null if the automatic regeneration is switched off, as
     * well as in save games that were written before it existed.
     */
    private String polishingAutomaticStep;

    /**
     * Index of the polishing line that the automatic regeneration takes out of
     * service and regenerates. It has no meaning in the waiting step.
     */
    private int polishingAutomaticLine;

    public SaveGame() {
        this.timestamp = LocalDateTime.now();
        this.networkIC = new LinkedHashMap<>();
        this.automationConditions = new LinkedHashMap<>();
    }

    public LocalDateTime getTimestamp() {
        return timestamp;
    }

    public void addSolverState(String solverName, List<AbstractIC> states) {
        networkIC.put(solverName, new ArrayList<>(states));
    }

    public List<AbstractIC> getSolverState(String solverName) {
        return networkIC.get(solverName);
    }

    public Map<String, List<AbstractIC>> getAllSolverStates() {
        return networkIC;
    }

    public void addRunnerState(String runnerName, List<AbstractAC> states) {
        automationConditions.put(runnerName, new ArrayList<>(states));
    }

    public List<AbstractAC> getRunnerState(String runnerName) {
        return automationConditions.get(runnerName);
    }

    public Map<String, List<AbstractAC>> getAllRunnerStates() {
        return automationConditions;
    }

    public ReactorState getReactorState() {
        return reactorState;
    }

    public void addReactorState(ReactorState reactorState) {
        this.reactorState = reactorState;
    }

    public double getCondenserVacuum() {
        return condenserVacuum;
    }

    public void setCondenserVacuum(double condenserVacuum) {
        this.condenserVacuum = condenserVacuum;
    }

    /**
     * Gets the cavitation state value from all integrators.
     *
     * @param cavitationState ref to array with integrators
     */
    public void saveCavitationState(Integrator[][] cavitationState) {
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 4; jdx++) {
                mcpCavitaionState[idx][jdx]
                        = cavitationState[idx][jdx].getOutput();
            }
        }
    }

    /**
     * Writes the saved cavitation state back to the integrators
     *
     * @param cavitationState ref to array with integrators
     */
    public void writeCavitationState(Integrator[][] cavitationState) {
        for (int idx = 0; idx < 2; idx++) {
            for (int jdx = 0; jdx < 4; jdx++) {
                cavitationState[idx][jdx].forceOutputValue(
                        mcpCavitaionState[idx][jdx]);
            }
        }
    }

    /**
     * Gets the cavitation state values of the booster pumps from their
     * integrators.
     * <p>
     * LLM code generated with Claude Opus 5.5
     *
     * @param cavitationState Integrators of the three booster pumps
     */
    public void saveBoosterCavitationState(Integrator[] cavitationState) {
        boosterCavitationState = new double[cavitationState.length];
        for (int idx = 0; idx < cavitationState.length; idx++) {
            boosterCavitationState[idx] = cavitationState[idx].getOutput();
        }
    }

    /**
     * Writes the saved cavitation states of the booster pumps back to their
     * integrators. Save games without these states set them to zero, which
     * is the state of a pump without cavitation.
     * <p>
     * LLM code generated with Claude Opus 5.5
     *
     * @param cavitationState Integrators of the three booster pumps
     */
    public void writeBoosterCavitationState(Integrator[] cavitationState) {
        for (int idx = 0; idx < cavitationState.length; idx++) {
            if (boosterCavitationState == null) {
                cavitationState[idx].forceOutputValue(0.0);
            } else {
                cavitationState[idx].forceOutputValue(
                        boosterCavitationState[idx]);
            }
        }
    }

    /**
     * Stores the load of the resin of one line of the condensate polishing.
     * <p>
     * LLM code generated with Claude Opus 5.5
     *
     * @param lineName Name of the line, as it is used for its runner state
     * @param load Load in percent
     */
    public void setPolisherLoad(String lineName, double load) {
        if (polisherLoad == null) {
            polisherLoad = new LinkedHashMap<>();
        }
        polisherLoad.put(lineName, load);
    }

    /**
     * Returns the saved load of the resin of one line of the condensate
     * polishing.
     * <p>
     * LLM code generated with Claude Opus 5.5
     *
     * @param lineName Name of the line, as it is used for its runner state
     * @return Load in percent, or null if the save game contains no load
     */
    public Double getPolisherLoad(String lineName) {
        if (polisherLoad == null) {
            return null;
        }
        return polisherLoad.get(lineName);
    }

    /**
     * Stores the progress of the regeneration of one line of the condensate
     * polishing.
     * <p>
     * LLM code generated with Claude Opus 5.6
     *
     * @param lineName Name of the line, as it is used for its runner state
     * @param stepName Name of the current step of the regeneration
     * @param remainingCycles Calculation cycles until this step ends
     */
    public void setPolisherRegeneration(String lineName, String stepName,
            int remainingCycles) {
        if (polisherRegenerationStep == null) {
            polisherRegenerationStep = new LinkedHashMap<>();
            polisherRemainingCycles = new LinkedHashMap<>();
        }
        polisherRegenerationStep.put(lineName, stepName);
        polisherRemainingCycles.put(lineName, remainingCycles);
    }

    /**
     * Returns the saved regeneration step of one line of the condensate
     * polishing.
     * <p>
     * LLM code generated with Claude Opus 5.6
     *
     * @param lineName Name of the line, as it is used for its runner state
     * @return Name of the step, or null if the save game contains no step
     */
    public String getPolisherRegenerationStep(String lineName) {
        if (polisherRegenerationStep == null) {
            return null;
        }
        return polisherRegenerationStep.get(lineName);
    }

    /**
     * Returns the remaining time of the saved regeneration step of one line of
     * the condensate polishing. It may only be called if
     * getPolisherRegenerationStep returned a step for this line.
     * <p>
     * LLM code generated with Claude Opus 5.6
     *
     * @param lineName Name of the line, as it is used for its runner state
     * @return Calculation cycles until the step ends
     */
    public int getPolisherRemainingCycles(String lineName) {
        return polisherRemainingCycles.get(lineName);
    }

    /**
     * Stores the state of the automatic regeneration of the condensate
     * polishing.
     * <p>
     * LLM code generated with Claude Opus 5.6
     *
     * @param stepName Name of the current step, or null if it is switched off
     * @param line Index of the line that is regenerated
     */
    public void setPolishingAutomatic(String stepName, int line) {
        polishingAutomaticStep = stepName;
        polishingAutomaticLine = line;
    }

    public String getPolishingAutomaticStep() {
        return polishingAutomaticStep;
    }

    public int getPolishingAutomaticLine() {
        return polishingAutomaticLine;
    }

    public boolean isBlowdownBalanceActive() {
        return blowdownBalanceActive;
    }

    public void setBlowdownBalanceActive(boolean blowdownBalanceActive) {
        this.blowdownBalanceActive = blowdownBalanceActive;
    }

    public double getTurbineHPOutSatTemp() {
        return turbineHPOutSatTemp;
    }

    public void setTurbineHPOutSatTemp(double turbineHPOutSatTemp) {
        this.turbineHPOutSatTemp = turbineHPOutSatTemp;
    }

    public boolean isReactorBurstDisc() {
        return reactorBurstDisc;
    }

    public void setReactorBurstDisc(boolean reactorBurstDisc) {
        this.reactorBurstDisc = reactorBurstDisc;
    }

    public TurbineState getTurbineState() {
        return turbineState;
    }

    public void addTurbineState(TurbineState turbineState) {
        this.turbineState = turbineState;
    }

    public boolean isStartupPressureSetpointActive() {
        return startupPressureSetpointActive;
    }

    public void setStartupPressureSetpointActive(boolean startupPressureSetpointActive) {
        this.startupPressureSetpointActive = startupPressureSetpointActive;
    }
}
