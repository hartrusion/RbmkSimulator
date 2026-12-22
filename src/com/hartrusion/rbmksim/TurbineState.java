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
import java.io.Serializable;
import java.util.List;

/**
 * Holds current state for saving and loading of the turbine subsystem.
 *
 * @author Viktor Alexander Hartung
 */
public class TurbineState implements Serializable {

    private static final long serialVersionUID = 1L;

    private boolean tpsActive;
    /**
     * Names of the criteria that have caused the active trip, null if they are
     * not frozen or if the save game was written before they existed.
     */
    private List<String> tpsFrozenCriteria;
    private ControlCommand tps;
    private double targetTurbineSpeed;
    private SpeedSelect setpointSpeedGradient;
    private boolean generatorSynched;
    private double syncAngle;
    private int turningGear; // state as int
    private double lubeOilPressue;
    private double turnResistance;
    private double shaftOilPumpFlow;

    public boolean isTpsActive() {
        return tpsActive;
    }

    public void setTpsActive(boolean tpsActive) {
        this.tpsActive = tpsActive;
    }

    public List<String> getTpsFrozenCriteria() {
        return tpsFrozenCriteria;
    }

    public void setTpsFrozenCriteria(List<String> tpsFrozenCriteria) {
        this.tpsFrozenCriteria = tpsFrozenCriteria;
    }

    public ControlCommand getTps() {
        return tps;
    }

    public void setTps(ControlCommand tps) {
        this.tps = tps;
    }

    public double getTargetTurbineSpeed() {
        return targetTurbineSpeed;
    }

    public void setTargetTurbineSpeed(double targetTurbineSpeed) {
        this.targetTurbineSpeed = targetTurbineSpeed;
    }

    public SpeedSelect getSetpointSpeedGradient() {
        return setpointSpeedGradient;
    }

    public void setSetpointSpeedGradient(SpeedSelect setpointSpeedGradient) {
        this.setpointSpeedGradient = setpointSpeedGradient;
    }

    public boolean isGeneratorSynched() {
        return generatorSynched;
    }

    public void setGeneratorSynched(boolean generatorSynched) {
        this.generatorSynched = generatorSynched;
    }

    public double getSyncAngle() {
        return syncAngle;
    }

    public void setSyncAngle(double syncAngle) {
        this.syncAngle = syncAngle;
    }

    public int getTurningGear() {
        return turningGear;
    }

    public void setTurningGear(int turningGear) {
        this.turningGear = turningGear;
    }
    
    public double getLubeOilPressue() {
        return lubeOilPressue;
    }

    public void setLubeOilPressue(double lubeOilPressue) {
        this.lubeOilPressue = lubeOilPressue;
    }

    public double getTurnResistance() {
        return turnResistance;
    }

    public void setTurnResistance(double turnResistance) {
        this.turnResistance = turnResistance;
    }

    public double getShaftOilPumpFlow() {
        return shaftOilPumpFlow;
    }

    public void setShaftOilPumpFlow(double shaftOilPumpFlow) {
        this.shaftOilPumpFlow = shaftOilPumpFlow;
    }
}
