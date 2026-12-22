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

import com.hartrusion.control.ControlCommand;
import java.util.ArrayList;
import java.util.List;

/**
 * Represents the current state of the reactor core for saving and loading the
 * simulation state. The state space models of the core will get their state
 * space variables loaded and assigned using arrays.
 *
 * @author Viktor Alexander Hartung
 */
public class ReactorState implements java.io.Serializable {

    private static final long serialVersionUID = 8L;
    
    // state space variables saved in arrays
    private final double[] xNeutronFluxModel = new double[9];
    private final double[] xXenonModel = new double[3];
    /**
     * State variables of the graphite effect model, of which index 3 holds
     * the choked state. Saves from before the choked state was added contain
     * only three values, so getxGraphiteModel reads the missing values as 0.
     */
    private final double[] xGraphiteModel = new double[4];
    
    private ControlCommand rps;
    private boolean rpsActive;
    /**
     * Names of the criteria that have caused the active trip, null if they are
     * not frozen or if the save game was written before they existed.
     */
    private List<String> rpsFrozenCriteria;
    private boolean globalControlEnabled;
    private boolean globalControlActive;
    private boolean globalControlTransient;
    private boolean localControlEnabled;
    private boolean localControlActive;
    private double coreTemp;
    private double voiding;

    private final List<RodState> rodStates = new ArrayList<>();
    private final List<FuelState> fuelStates = new ArrayList<>();
    
    private double thermalPowerCorrection;
    private boolean thermalPowerCorrectionEnabled;

    public double getxNeutronFluxModel(int idx) {
        return xNeutronFluxModel[idx];
    }

    public void setxNeutronFluxModel(double x, int idx) {
        this.xNeutronFluxModel[idx] = x;
    }

    public double getxXenonModel(int idx) {
        return xXenonModel[idx];
    }

    public void setxXenonModel(double x, int idx) {
        this.xXenonModel[idx] = x;
    }

    public double getxGraphiteModel(int idx) {
        if (idx >= xGraphiteModel.length) {
            return 0.0;
        }
        return xGraphiteModel[idx];
    }

    public void setxGraphiteModel(double x, int idx) {
        this.xGraphiteModel[idx] = x;
    }

    public ControlCommand getRps() {
        return rps;
    }

    public void setRps(ControlCommand rps) {
        this.rps = rps;
    }

    public boolean isRpsActive() {
        return rpsActive;
    }

    public void setRpsActive(boolean rpsActive) {
        this.rpsActive = rpsActive;
    }

    public List<String> getRpsFrozenCriteria() {
        return rpsFrozenCriteria;
    }

    public void setRpsFrozenCriteria(List<String> rpsFrozenCriteria) {
        this.rpsFrozenCriteria = rpsFrozenCriteria;
    }

    public boolean isGlobalControlEnabled() {
        return globalControlEnabled;
    }

    public void setGlobalControlEnabled(boolean globalControlEnabled) {
        this.globalControlEnabled = globalControlEnabled;
    }

    public boolean isGlobalControlActive() {
        return globalControlActive;
    }

    public void setGlobalControlActive(boolean globalControlActive) {
        this.globalControlActive = globalControlActive;
    }

    public boolean isGlobalControlTransient() {
        return globalControlTransient;
    }

    public void setGlobalControlTransient(boolean globalControlTransient) {
        this.globalControlTransient = globalControlTransient;
    }
    
    public boolean isLocalControlEnabled() {
        return localControlEnabled;
    }

    public void setLocalControlEnabled(boolean localControlEnabled) {
        this.localControlEnabled = localControlEnabled;
    }

    public boolean isLocalControlActive() {
        return localControlActive;
    }

    public void setLocalControlActive(boolean localControlActive) {
        this.localControlActive = localControlActive;
    }

    public double getCoreTemp() {
        return coreTemp;
    }

    public void setCoreTemp(double coreTemp) {
        this.coreTemp = coreTemp;
    }
    
    public double getVoiding() {
        return voiding;
    }
    
    public void setVoiding(double voiding) {
        this.voiding = voiding;
    }

    /**
     * Access the list of rod states, this is a sorted array list that matches
     * the controlRods list in the reactor class.
     *
     * @return ArrayList object of type RodStates
     */
    public ArrayList<RodState> getRodStates() {
        return (ArrayList<RodState>) rodStates;
    }
    
    /**
     * Access the list of rod states, this is a sorted array list that matches
     * the controlRods list in the reactor class.
     *
     * @return ArrayList object of type RodStates
     */
    public ArrayList<FuelState> getFuelStates() {
        return (ArrayList<FuelState>) fuelStates;
    }
    
    public double getThermalPowerCorrection() {
        return thermalPowerCorrection;
    }

    public void setThermalPowerCorrection(double thermalPowerCorrection) {
        this.thermalPowerCorrection = thermalPowerCorrection;
    }

    public boolean isThermalPowerCorrectionEnabled() {
        return thermalPowerCorrectionEnabled;
    }

    public void setThermalPowerCorrectionEnabled(boolean thermalPowerCorrectionEnabled) {
        this.thermalPowerCorrectionEnabled = thermalPowerCorrectionEnabled;
    }
}
