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

import com.hartrusion.alarm.AlarmManager;
import com.hartrusion.alarm.AlarmState;
import com.hartrusion.mvc.ModelListener;
import java.beans.PropertyChangeEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Holds all criteria of one protection system together with a true or false
 * value for each criterion. ReactorCore has one instance for the reactor
 * protection system (RPS) and Turbine has one for the turbine protection
 * system (TPS), because both systems need the same logic to decide about a
 * reset and to show the operator what has caused the shutdown.
 * <p>
 * There are three kinds of criteria. A trip criterion is an alarm that triggers
 * the protection and prevents its reset as long as the alarm is present. A
 * reset criterion never triggers the protection but only prevents its reset,
 * for example rods that are not inserted yet, so it is only true while the
 * protection is active. A pure trip cause triggers the protection but does not
 * prevent the reset, so it is only true as the frozen cause of a trip.
 * <p>
 * The values are either live or frozen. When the protection trips, the values
 * are frozen and only those criteria are true that have caused the trip, so
 * that the operator can still see the cause when the alarm has already
 * disappeared. The reset command of the operator releases the frozen values,
 * even if the reset itself is refused, and from then on the values follow the
 * present state of the plant and show what still prevents the reset.
 * <p>
 * The criteria do not trip the protection themselves, this is still done by
 * the alarm actions, which name the alarm to ReactorCore or Turbine. Each value
 * is sent to the controller on change with a property name that consists of
 * the name of the protection and the name of the criterion, for example
 * "ReactorProtection#Drum1PressureMAX1". PanelReactorProtection and
 * PanelTurbineProtection display these values.
 * <p>
 * LLM code generated with Claude Opus 5.6
 *
 * @author Viktor Alexander Hartung
 */
public class ProtectionCriteria {

    private static final Logger LOGGER = Logger.getLogger(
            ProtectionCriteria.class.getName());

    /**
     * One single criterion with its condition and its displayed value.
     */
    private static class Criterion {

        /**
         * Returns true while the plant is in the state that the criterion
         * describes, independent of the displayed value.
         */
        private final BooleanSupplier condition;

        /**
         * True for a reset criterion, false for a trip criterion.
         */
        private final boolean resetOnly;

        /**
         * Displayed value, which is either live or frozen.
         */
        private boolean value;

        /**
         * Value that was sent to the controller last, null if the value has
         * to be sent in any case.
         */
        private Boolean sentValue;

        private Criterion(BooleanSupplier condition, boolean resetOnly) {
            this.condition = condition;
            this.resetOnly = resetOnly;
        }
    }

    /**
     * First part of the property names that are sent to the controller.
     */
    private final String protectionName;

    private final AlarmManager alarmManager;

    /**
     * All criteria with their names as keys.
     */
    private final Map<String, Criterion> criteria = new LinkedHashMap<>();

    /**
     * True from a trip until the operator requests a reset.
     */
    private boolean frozen = false;

    /**
     * State of the protection at the end of the previous update. As it does
     * not change before the next update, all alarms that occur in the same
     * cycle as the trip are recorded as its cause, while later alarms are not.
     */
    private boolean protectionActive = false;

    /**
     * @param protectionName first part of the property names, for example
     * "ReactorProtection"
     * @param alarmManager alarm manager that knows the states of the alarms
     */
    public ProtectionCriteria(String protectionName,
            AlarmManager alarmManager) {
        this.protectionName = protectionName;
        this.alarmManager = alarmManager;
    }

    /**
     * Adds a trip criterion. Its name consists of the name of the alarm and
     * the alarm state. An alarm that does not exist counts as not present.
     *
     * @param alarm name of the alarm
     * @param state alarm state that triggers the protection, states with a
     * higher priority are included
     */
    public void addTripCriterion(String alarm, AlarmState state) {
        criteria.put(alarm + state, new Criterion(
                () -> alarmManager.isAlarmActive(alarm, state), false));
    }

    /**
     * Adds a pure trip cause, whose alarm does not prevent the reset. This is
     * needed for alarms that can only disappear after the reset.
     *
     * @param alarm name of the alarm
     * @param state alarm state that triggers the protection
     */
    public void addTripCause(String alarm, AlarmState state) {
        criteria.put(alarm + state, new Criterion(() -> false, false));
    }

    /**
     * Adds a reset criterion.
     *
     * @param name name of the criterion
     * @param condition returns true while the reset has to be refused
     */
    public void addResetCriterion(String name, BooleanSupplier condition) {
        criteria.put(name, new Criterion(condition, true));
    }

    /**
     * Records the cause of a trip and freezes the values. Has to be called
     * each time an alarm triggers the protection. The call has no effect if
     * the protection was already active before, because the alarm is not the
     * cause of the shutdown then.
     *
     * @param name name of the criterion
     */
    public void recordTrip(String name) {
        if (protectionActive) {
            return;
        }
        if (!frozen) {
            for (Criterion c : criteria.values()) {
                c.value = false;
            }
            frozen = true;
        }
        Criterion cause = criteria.get(name);
        if (cause == null) {
            LOGGER.log(Level.WARNING, protectionName
                    + " was triggered by unknown criterion " + name);
            return;
        }
        cause.value = true;
    }

    /**
     * Records all trip criteria whose alarms are present as the cause of a
     * trip. Used when the operator switches the protection on, because the
     * alarms that are already present do not trigger it again.
     *
     * @return true if there is at least one, so the protection has to trip
     */
    public boolean recordTripByPresentAlarms() {
        boolean trip = false;
        for (Map.Entry<String, Criterion> entry : criteria.entrySet()) {
            Criterion c = entry.getValue();
            if (!c.resetOnly && c.condition.getAsBoolean()) {
                recordTrip(entry.getKey());
                trip = true;
            }
        }
        return trip;
    }

    /**
     * Checks the present state of the plant, independent of frozen values.
     *
     * @return true if no criterion prevents the reset of the protection
     */
    public boolean isResetPossible() {
        for (Criterion c : criteria.values()) {
            if (c.condition.getAsBoolean()) {
                return false;
            }
        }
        return true;
    }

    /**
     * Releases the frozen values, so that they follow the present state of the
     * plant again. Called on the reset command and when the protection is
     * switched off.
     *
     * @param protectionActive state of the protection after the command
     */
    public void release(boolean protectionActive) {
        frozen = false;
        this.protectionActive = protectionActive;
    }

    /**
     * Updates the values if they are not frozen and sends the changed ones.
     * Called once per cycle after the alarms of the owner were updated.
     *
     * @param protectionActive present state of the protection
     * @param controller receives the changed values
     */
    public void update(boolean protectionActive, ModelListener controller) {
        this.protectionActive = protectionActive;
        for (Map.Entry<String, Criterion> entry : criteria.entrySet()) {
            Criterion c = entry.getValue();
            if (!frozen) {
                c.value = (protectionActive || !c.resetOnly)
                        && c.condition.getAsBoolean();
            }
            if (c.sentValue == null || c.sentValue != c.value) {
                controller.propertyChange(new PropertyChangeEvent(this,
                        protectionName + "#" + entry.getKey(),
                        c.sentValue, c.value));
                c.sentValue = c.value;
            }
        }
    }

    /**
     * Used to save the frozen values.
     *
     * @return names of the criteria that have caused the trip, null if the
     * values are not frozen
     */
    public List<String> getFrozenCriteria() {
        if (!frozen) {
            return null;
        }
        List<String> names = new ArrayList<>();
        for (Map.Entry<String, Criterion> entry : criteria.entrySet()) {
            if (entry.getValue().value) {
                names.add(entry.getKey());
            }
        }
        return names;
    }

    /**
     * Restores the state from a save game and sends all values again with the
     * next update.
     *
     * @param frozenCriteria names from getFrozenCriteria, null if the values
     * were not frozen, which also applies to save games that do not contain
     * them
     * @param protectionActive restored state of the protection
     */
    public void restore(List<String> frozenCriteria,
            boolean protectionActive) {
        frozen = frozenCriteria != null;
        this.protectionActive = protectionActive;
        for (Map.Entry<String, Criterion> entry : criteria.entrySet()) {
            Criterion c = entry.getValue();
            c.value = frozen && frozenCriteria.contains(entry.getKey());
            c.sentValue = null;
        }
    }
}
