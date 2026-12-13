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
package com.hartrusion.rbmksim.gui.elements;

import java.awt.Component;
import javax.swing.JOptionPane;

/**
 * Input dialog for a direct setpoint value, which is shared by the GUI
 * elements that control a Setpoint object of the model, so that SetpointControl
 * and ControlLoop ask for a setpoint value in the same way.
 * <p>
 * The elements send the entered value as a Double to the Setpoint object, which
 * then sets it immediately and therefore causes an intended setpoint step. The
 * dialog only asks for and checks the value, whereas sending it remains the
 * task of the element, because only the element knows the name of the Setpoint
 * object and holds the ActionReceiver.
 * <p>
 * LLM code generated with Claude Opus 5.5
 *
 * @author Viktor Alexander Hartung
 */
public final class SetpointInputDialog {

    private SetpointInputDialog() {
    }

    /**
     * Asks the user for a new setpoint value with an input dialog. Both a
     * comma and a point are accepted as decimal separator, because the
     * readings are formatted with the default locale. An error message is
     * shown if the text is not a finite number.
     *
     * @param parent Component in front of which the dialog is shown.
     * @param currentValue Last setpoint value that was received from the
     * model, which is offered as initial text, or NaN if no value was received
     * yet, which leaves the text field empty.
     * @param displayFormat Format string for the initial text.
     * @return The entered setpoint value, or null if the dialog was cancelled
     * or the text was not a valid number.
     */
    public static Double askForSetpointValue(Component parent,
            double currentValue, String displayFormat) {
        String initialText = "";
        if (!Double.isNaN(currentValue)) {
            initialText = String.format(displayFormat, currentValue);
        }
        Object input = JOptionPane.showInputDialog(parent,
                "Enter new Setpoint Value", "Setpoint",
                JOptionPane.QUESTION_MESSAGE, null, null, initialText);
        if (input == null) {
            return null;
        }
        String text = input.toString().trim().replace(',', '.');
        double newValue;
        try {
            newValue = Double.parseDouble(text);
        } catch (NumberFormatException ex) {
            newValue = Double.NaN;
        }
        if (Double.isNaN(newValue) || Double.isInfinite(newValue)) {
            JOptionPane.showMessageDialog(parent,
                    "\"" + input + "\" is not a valid setpoint value.",
                    "Setpoint", JOptionPane.ERROR_MESSAGE);
            return null;
        }
        return newValue;
    }
}
