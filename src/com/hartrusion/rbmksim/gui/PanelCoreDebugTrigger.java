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
package com.hartrusion.rbmksim.gui;

import com.hartrusion.mvc.ActionCommand;
import com.hartrusion.mvc.ActionReceiver;
import com.hartrusion.rbmksim.ChannelData;
import com.hartrusion.rbmksim.ChannelType;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.beans.BeanProperty;
import java.beans.JavaBean;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;

/**
 * Debug-only panel that shows one button per fuel element in the same core
 * arrangement as {@link PanelCoreDebugValues}. While that panel displays a
 * value of each fuel element, this panel works in the opposite direction and
 * triggers an action on the fuel element whose button is clicked. Each button
 * is labeled with the coordinate of its fuel element, e.g. {@code "26-34"}.
 * <p>
 * A click sends an {@link ActionCommand} such as {@code "Fuel2634#TestRupture"}
 * without a value to the registered {@link ActionReceiver}. The part behind the
 * {@code '#'} is the configured suffix, so that the panel can be reused for any
 * other action that the reactor core offers for a single fuel element.
 * <p>
 * Coordinate system: idx (Y) runs from bottom (20) to top (42), jdx (X) runs
 * from left (20) to right (42). On screen, idx=42 is at the top (gridy=0) and
 * idx=20 is at the bottom (gridy=22).
 * <p>
 * LLM code generated with Claude Opus 5.5.
 *
 * @author Viktor Alexander Hartung
 */
@JavaBean(description = "Debug grid with a button per fuel element that triggers an action.")
public class PanelCoreDebugTrigger extends JPanel {

    /**
     * Receives the action commands of all buttons, usually the controller.
     */
    private ActionReceiver actionReceiver;

    /**
     * Names the action that a click triggers on the fuel element, without the
     * leading {@code '#'}.
     */
    private String suffix = "Trigger";

    /**
     * Creates the panel with the default suffix. This no-argument constructor
     * allows the panel to be used in the NetBeans GUI builder, where the suffix
     * is configured through its property.
     */
    public PanelCoreDebugTrigger() {
        initComponents();
    }

    /**
     * Iterates over all possible channel coordinates and creates a button for
     * each fuel element. All other positions receive an invisible dummy label,
     * as it is done in {@link PanelCoreDebugValues}.
     */
    private void initComponents() {
        setLayout(new GridBagLayout());

        GridBagConstraints gbc = new GridBagConstraints();
        gbc.fill = GridBagConstraints.BOTH;
        gbc.weightx = 1.0;
        gbc.weighty = 1.0;
        gbc.insets = new Insets(1, 1, 0, 0);

        for (int idx = ChannelData.MAX_NUMBER;
                idx >= ChannelData.MIN_NUMBER; idx--) {
            for (int jdx = ChannelData.MIN_NUMBER;
                    jdx <= ChannelData.MAX_NUMBER; jdx++) {

                // idx runs bottom-to-top, gridy runs top-to-bottom:
                gbc.gridx = jdx - ChannelData.MIN_NUMBER;
                gbc.gridy = ChannelData.MAX_NUMBER - idx;

                if (ChannelData.getChannelType(idx, jdx) == ChannelType.FUEL) {
                    add(createFuelButton(idx, jdx), gbc);
                } else {
                    JLabel dummy = new JLabel();
                    dummy.setVisible(false);
                    add(dummy, gbc);
                }
            }
        }
    }

    /**
     * Creates the button for one fuel element.
     *
     * @param idx Y coordinate, from bottom to top (20 to 42)
     * @param jdx X coordinate, from left to right (20 to 42)
     * @return button that triggers the action of this fuel element
     */
    private JButton createFuelButton(int idx, int jdx) {
        JButton button = new JButton(idx + "-" + jdx);
        button.setFont(button.getFont().deriveFont(
                button.getFont().getSize() - 3F));
        // The button border of the look and feel would not leave enough space
        // for the text inside the small tile.
        button.setBorder(BorderFactory.createLineBorder(new Color(0, 0, 0)));
        // The same size for all buttons keeps the grid spacing uniform.
        button.setMinimumSize(new Dimension(22, 22));
        button.setPreferredSize(new Dimension(22, 22));
        button.addActionListener(evt -> triggerFuelAction(idx, jdx));
        return button;
    }

    /**
     * Sends the configured action for the given fuel element. The coordinate is
     * encoded the same way as in the parameter names of the fuel elements.
     *
     * @param idx Y coordinate, from bottom to top (20 to 42)
     * @param jdx X coordinate, from left to right (20 to 42)
     */
    private void triggerFuelAction(int idx, int jdx) {
        actionReceiver.userAction(new ActionCommand(
                "Fuel" + (100 * idx + jdx) + "#" + suffix, null));
    }

    /**
     * Sets the receiver for the actions of the buttons. It has to be set before
     * the panel is shown to the user.
     *
     * @param actionReceiver receiver of all actions, usually the controller
     */
    public void registerActionReceiver(ActionReceiver actionReceiver) {
        this.actionReceiver = actionReceiver;
    }

    /**
     * Returns the suffix that names the triggered action.
     *
     * @return the action suffix, e.g. {@code "TestRupture"}
     */
    public String getSuffix() {
        return suffix;
    }

    /**
     * Sets the suffix that names the triggered action.
     *
     * @param suffix the action suffix, e.g. {@code "TestRupture"} (without the
     * leading {@code '#'})
     */
    @BeanProperty(preferred = true, description
            = "Names the action that a click triggers, e.g. TestRupture.")
    public void setSuffix(String suffix) {
        String old = this.suffix;
        this.suffix = suffix;
        firePropertyChange("suffix", old, suffix);
    }
}
