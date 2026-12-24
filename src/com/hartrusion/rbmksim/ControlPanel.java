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

import com.hartrusion.plot.FigureJPane;
import com.hartrusion.rbmksim.gui.charts.ChartPresets;
import com.hartrusion.rbmksim.gui.charts.InternalFrameChart;
import com.hartrusion.rbmksim.gui.diagrams.DiagramPresets;
import com.hartrusion.rbmksim.gui.diagrams.InternalFrameDiagram;
import com.hartrusion.rbmksim.gui.panels.PanelCondensation;
import com.hartrusion.rbmksim.gui.panels.PanelBlowdown;
import com.hartrusion.rbmksim.gui.panels.PanelMCP;
import com.hartrusion.rbmksim.gui.panels.PanelCoreControl;
import com.hartrusion.rbmksim.gui.panels.PanelCoolant;
import com.hartrusion.rbmksim.gui.panels.PanelPolishing;
import com.hartrusion.rbmksim.gui.panels.PanelPreheaters;
import com.hartrusion.rbmksim.gui.panels.PanelFeedwater;
import com.hartrusion.rbmksim.gui.panels.PanelBypassValve;
import com.hartrusion.rbmksim.gui.panels.PanelAuxCondenser;
import com.hartrusion.rbmksim.gui.panels.PanelReactorProtection;
import com.hartrusion.rbmksim.gui.panels.PanelTurbine;
import com.hartrusion.rbmksim.gui.panels.PanelTurbineProtection;
import com.hartrusion.rbmksim.gui.panels.PanelDeaerators;
import com.hartrusion.rbmksim.gui.panels.PanelGenerator;
import com.hartrusion.mvc.ActionCommand;
import com.hartrusion.mvc.ActionReceiver;
import com.hartrusion.mvc.InteractiveView;
import com.hartrusion.mvc.UpdateReceiver;
import com.hartrusion.mvc.ViewerController;
import com.hartrusion.rbmksim.gui.*;
import com.hartrusion.rbmksim.gui.diagrams.DiagramStartupPressureSetpoint;
import com.hartrusion.rbmksim.gui.widgets.*;
import com.hartrusion.rbmksim.gui.mnemonic.*;
import com.hartrusion.rbmksim.gui.panels.PanelEccs;
import com.hartrusion.rbmksim.gui.panels.PanelPressureSetpoint;
import com.hartrusion.swing.JDesktopPaneEnhanced;
import com.hartrusion.values.ValueHandler;
import java.beans.PropertyChangeEvent;
import java.beans.PropertyVetoException;
import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import javax.swing.JDialog;
import javax.swing.JFileChooser;
import javax.swing.JInternalFrame;
import javax.swing.JOptionPane;
import javax.swing.event.InternalFrameAdapter;
import javax.swing.event.InternalFrameEvent;
import javax.swing.filechooser.FileNameExtensionFilter;

/**
 * A windows from which multiple can exist that holds various widgets and
 * windows to interact with the simulation. Can be configured individually.
 *
 * @author Viktor Alexander Hartung
 */
public class ControlPanel extends javax.swing.JFrame implements
        InteractiveView, ActionReceiver {

    private ControlPanelManager parentControlRoom;

    private ViewerController controller;

    /**
     * A reference to a value handler holding the data for plotting lines.
     */
    private ValueHandler plotData;

    public void setPlotData(ValueHandler plotData) {
        this.plotData = plotData;
    }

    public void updatePlots() {
        for (InternalFrameDiagram df : diagrams) {
            df.updatePlots();
        }
        for (InternalFrameChart cf : charts) {
            cf.updatePlots();
        }
    }

    /**
     * Forwards the output snapshot to the SimulationCoreInfo window if it is
     * open, because the window evaluates the whole snapshot to find the solvers
     * of the model instead of single values. Called from ControlPanelManager
     * for each received output snapshot, because the manager receives the
     * snapshot and only forwards the single values to the control panels.
     * <p>
     * LLM code generated with Claude Opus 5.5
     *
     * @param snapshot output snapshot of the model
     */
    public void updateSnapshot(com.hartrusion.values.ValueSnapshot snapshot) {
        if (simulationCoreInfo != null) {
            simulationCoreInfo.updateSnapshot(snapshot);
        }
    }

    /**
     * Called each time from the controller via some whatever call stack, the
     * alarms are sent as a list of alarms. Can be either a reference or a new
     * list each time (when using network)
     *
     * @param alarmList
     */
    public void setAlarmList(List alarmList) {
        this.alarmList = alarmList;

        if (alarmTable != null) {
            alarmTable.setAlarms(alarmList);
        }
        AlarmSound.update(alarmList);
    }

    /**
     * Holds a list of all interactive components which are active inside the
     * desktop pane to update them.
     */
    private final List<InternalFramePanel> panels = new ArrayList<>();

    private final List<InternalFrameMnemonic> mnemonics = new ArrayList<>();

    private final List<InternalFrameDiagram> diagrams = new ArrayList<>();

    private final List<InternalFrameChart> charts = new ArrayList<>();

    private InternalFrameSelsyns rodPositions;

    private InternalFrameAlarmTable alarmTable;
    private List alarmList;

    private InternalFrameCoreActivity coreActivity1;
    private InternalFrameCoreActivity coreActivity2;

    private FrameDebugFuelTemperature frameDebugTemperature;
    private FrameDebugFissionPower frameDebugPower;
    private FrameDebugVoiding frameDebugVoiding;
    private FrameDebugFlow frameDebugFlow;
    private FrameDebugFuelRupture frameDebugRupture;

    /**
     * Window with information about the simulation core, which is opened from
     * the help menu and receives the double value updates of this control panel
     * while it is open. The field is null while the window is closed.
     */
    private SimulationCoreInfo simulationCoreInfo;

    /**
     * Creates new form ControlPanel
     */
    public ControlPanel() {
        initComponents();
        selectActiveThemeMenuItem();
    }

    /**
     * Marks the GUI theme that is installed while this control panel is created
     * in the theme menu. Because a theme switch recreates all control panels,
     * the selection only has to be set once on construction.
     * <p>
     * LLM code generated with Claude Opus 5.5
     */
    private void selectActiveThemeMenuItem() {
        switch (GuiThemeManager.getActiveTheme()) {
            case CHORNOBYL_METAL_DARK:
                jRadioButtonMenuItemThemeChornobylMetalDark.setSelected(true);
                break;
            case CHORNOBYL_METAL:
            default:
                jRadioButtonMenuItemThemeChornobylMetal.setSelected(true);
                break;
        }
    }

    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    @SuppressWarnings("unchecked")
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        jTextField1 = new javax.swing.JTextField();
        jSeparator4 = new javax.swing.JSeparator();
        buttonGroupTheme = new javax.swing.ButtonGroup();
        jScrollPane1 = new javax.swing.JScrollPane();
        jDesktopPane1 = new com.hartrusion.swing.JDesktopPaneEnhanced();
        jMenuBar1 = new javax.swing.JMenuBar();
        jMenuFile = new javax.swing.JMenu();
        jMenuItemNewPanel = new javax.swing.JMenuItem();
        jSeparator5 = new javax.swing.JPopupMenu.Separator();
        jMenuItemPause = new javax.swing.JMenuItem();
        jMenuItemRepair = new javax.swing.JMenuItem();
        jMenuItemManualEccsFeeds3 = new javax.swing.JMenuItem();
        jSeparator2 = new javax.swing.JPopupMenu.Separator();
        jMenuLoad = new javax.swing.JMenuItem();
        jMenuSave = new javax.swing.JMenuItem();
        jSeparator8 = new javax.swing.JPopupMenu.Separator();
        jMenuItemStartServer = new javax.swing.JMenuItem();
        jSeparator3 = new javax.swing.JPopupMenu.Separator();
        jMenuItemExit = new javax.swing.JMenuItem();
        jMenuView = new javax.swing.JMenu();
        jMenuItemViewRodPositions = new javax.swing.JMenuItem();
        jMenuItemViewAlarmList = new javax.swing.JMenuItem();
        jMenuItemViewCore1 = new javax.swing.JMenuItem();
        jMenuItemViewCore2 = new javax.swing.JMenuItem();
        jSeparator7 = new javax.swing.JPopupMenu.Separator();
        jMenuTheme = new javax.swing.JMenu();
        jRadioButtonMenuItemThemeChornobylMetal = new javax.swing.JRadioButtonMenuItem();
        jRadioButtonMenuItemThemeChornobylMetalDark = new javax.swing.JRadioButtonMenuItem();
        jMenuControls = new javax.swing.JMenu();
        jMenuItemCoreControl = new javax.swing.JMenuItem();
        jMenuItemRecirculation = new javax.swing.JMenuItem();
        jMenuItemPressureSetpoint = new javax.swing.JMenuItem();
        jMenuItemBlowdown = new javax.swing.JMenuItem();
        jMenuItemDeaerators = new javax.swing.JMenuItem();
        jMenuItemFeedwater = new javax.swing.JMenuItem();
        jMenuItemAuxCond = new javax.swing.JMenuItem();
        jMenuItemTurbine = new javax.swing.JMenuItem();
        jMenuItemTurbineBypass = new javax.swing.JMenuItem();
        jMenuItemCondensation = new javax.swing.JMenuItem();
        jMenuItemPolishing = new javax.swing.JMenuItem();
        jMenuItemPreheaters = new javax.swing.JMenuItem();
        jMenuItemGenerator = new javax.swing.JMenuItem();
        jMenuItemCoolant = new javax.swing.JMenuItem();
        jSeparator13 = new javax.swing.JPopupMenu.Separator();
        jMenuItemViewECCS = new javax.swing.JMenuItem();
        jSeparator14 = new javax.swing.JPopupMenu.Separator();
        jMenuItemReactorProtection = new javax.swing.JMenuItem();
        jMenuItemTurbineProtection = new javax.swing.JMenuItem();
        jMenuMnemonics = new javax.swing.JMenu();
        jMenuItemMnemonicBlowdown = new javax.swing.JMenuItem();
        jMenuItemMnemonicLoop1 = new javax.swing.JMenuItem();
        jMenuItemMnemonicLoop2 = new javax.swing.JMenuItem();
        jMenuItemMnemonicFeedwater = new javax.swing.JMenuItem();
        jMenuItemMnemonicDeaerators = new javax.swing.JMenuItem();
        jMenuItemMnemonicAuxCondenser = new javax.swing.JMenuItem();
        jMenuItemMnemonicTurbine = new javax.swing.JMenuItem();
        jMenuItemMnemonicCondensation = new javax.swing.JMenuItem();
        jMenuItemMnemonicPolishing = new javax.swing.JMenuItem();
        jMenuItemMnemonicPreheaters = new javax.swing.JMenuItem();
        jSeparator15 = new javax.swing.JPopupMenu.Separator();
        jMenuItemMnemonicCoolant = new javax.swing.JMenuItem();
        jMenuItemMnemonicEccs = new javax.swing.JMenuItem();
        jMenuDiagrams = new javax.swing.JMenu();
        jMenuNeutronFlux = new javax.swing.JMenuItem();
        jMenuGlobalControl = new javax.swing.JMenuItem();
        jMenuItemHotwellDALevels = new javax.swing.JMenuItem();
        jMenuDrumSeparators = new javax.swing.JMenuItem();
        jMenuItemLoop1LevelControl = new javax.swing.JMenuItem();
        jMenuItemLoop2LevelControl = new javax.swing.JMenuItem();
        jMenuItem2 = new javax.swing.JMenuItem();
        jMenuItemDA1Steam = new javax.swing.JMenuItem();
        jMenuItemDA2Steam = new javax.swing.JMenuItem();
        jMenuItemStartupPressureSetpoint = new javax.swing.JMenuItem();
        jMenuItemTurbineHPTemperatures = new javax.swing.JMenuItem();
        jMenuItemTurbineLPTemperatures = new javax.swing.JMenuItem();
        jMenuItemTurbineReheaterDiag = new javax.swing.JMenuItem();
        jMenuItemTurbineExpansion = new javax.swing.JMenuItem();
        jMenuItemPRV1 = new javax.swing.JMenuItem();
        jMenuItemPRV2 = new javax.swing.JMenuItem();
        jMenuCharts = new javax.swing.JMenu();
        jMenuItemChartHotwellLevel = new javax.swing.JMenuItem();
        jMenuPresets = new javax.swing.JMenu();
        jMenuItemPresetFull = new javax.swing.JMenuItem();
        jMenuItemPresetMnemonics = new javax.swing.JMenuItem();
        jSeparator6 = new javax.swing.JPopupMenu.Separator();
        jMenuItemPresetReactorOperator = new javax.swing.JMenuItem();
        jMenuItemPresetLevelControl = new javax.swing.JMenuItem();
        jMenuItemPresetMPC = new javax.swing.JMenuItem();
        jMenuItemTurbineOperator = new javax.swing.JMenuItem();
        jMenuItemPresetPressureControl = new javax.swing.JMenuItem();
        jMenuItemPresetECCS = new javax.swing.JMenuItem();
        jSeparator1 = new javax.swing.JPopupMenu.Separator();
        jMenuItemPresetNone = new javax.swing.JMenuItem();
        jMenuHelp = new javax.swing.JMenu();
        jMenuAbout = new javax.swing.JMenuItem();
        jMenuWords = new javax.swing.JMenuItem();
        jMenuItemTurbineHelp = new javax.swing.JMenuItem();
        jSeparator11 = new javax.swing.JPopupMenu.Separator();
        jMenuSecret = new javax.swing.JMenu();
        jMenuItemTriggerDisaster = new javax.swing.JMenuItem();
        jMenuItemEnableOperator = new javax.swing.JMenuItem();
        jMenuItemSetTestPower = new javax.swing.JMenuItem();
        jMenuItemTestRupture = new javax.swing.JMenuItem();
        jMenuItemOpenSuctionValves = new javax.swing.JMenuItem();
        jMenuItemDebugDiagramPreheaters = new javax.swing.JMenuItem();
        jMenuItemDebugTurbineHPTemp = new javax.swing.JMenuItem();
        jMenuItemDebugTurbineLPTemp = new javax.swing.JMenuItem();
        jSeparator9 = new javax.swing.JPopupMenu.Separator();
        jMenuItemDebugFuelTemperatures = new javax.swing.JMenuItem();
        jMenuItemDebugThermalPower = new javax.swing.JMenuItem();
        jMenuItemDebugSteamVoiding = new javax.swing.JMenuItem();
        jMenuItemDebugFlow = new javax.swing.JMenuItem();
        jSeparator10 = new javax.swing.JPopupMenu.Separator();
        jMenuItemDebugReactivity = new javax.swing.JMenuItem();
        jMenuItemShowCoreInfo = new javax.swing.JMenuItem();

        jTextField1.setText("jTextField1");

        setDefaultCloseOperation(javax.swing.WindowConstants.DISPOSE_ON_CLOSE);
        setTitle("RBMK Simulator - Control Panel");
        setMinimumSize(new java.awt.Dimension(500, 300));
        getContentPane().setLayout(new javax.swing.BoxLayout(getContentPane(), javax.swing.BoxLayout.LINE_AXIS));

        jScrollPane1.setViewportView(jDesktopPane1);

        getContentPane().add(jScrollPane1);

        jMenuFile.setText("File");

        jMenuItemNewPanel.setText("New Panel Window");
        jMenuItemNewPanel.addActionListener(this::jMenuItemNewPanelActionPerformed);
        jMenuFile.add(jMenuItemNewPanel);
        jMenuFile.add(jSeparator5);

        jMenuItemPause.setText("Pause Simulation");
        jMenuItemPause.addActionListener(this::jMenuItemPauseActionPerformed);
        jMenuFile.add(jMenuItemPause);

        jMenuItemRepair.setText("Repair Ruptured Channels");
        jMenuItemRepair.addActionListener(this::jMenuItemRepairActionPerformed);
        jMenuFile.add(jMenuItemRepair);

        jMenuItemManualEccsFeeds3.setText("Manually Open ECCS Feeds 3");
        jMenuItemManualEccsFeeds3.setToolTipText("Send someone down to the reactor to open the ECCS valves from Feed Pump 3 to the core");
        jMenuItemManualEccsFeeds3.addActionListener(this::jMenuItemManualEccsFeeds3ActionPerformed);
        jMenuFile.add(jMenuItemManualEccsFeeds3);
        jMenuFile.add(jSeparator2);

        jMenuLoad.setText("Load");
        jMenuLoad.addActionListener(this::jMenuLoadActionPerformed);
        jMenuFile.add(jMenuLoad);

        jMenuSave.setText("Save as...");
        jMenuSave.setToolTipText("");
        jMenuSave.setActionCommand("Save");
        jMenuSave.addActionListener(this::jMenuSaveActionPerformed);
        jMenuFile.add(jMenuSave);
        jMenuFile.add(jSeparator8);

        jMenuItemStartServer.setText("Start Server");
        jMenuItemStartServer.addActionListener(this::jMenuItemStartServerActionPerformed);
        jMenuFile.add(jMenuItemStartServer);
        jMenuFile.add(jSeparator3);

        jMenuItemExit.setText("Exit (Terminate)");
        jMenuItemExit.addActionListener(this::jMenuItemExitActionPerformed);
        jMenuFile.add(jMenuItemExit);

        jMenuBar1.add(jMenuFile);

        jMenuView.setText("View");

        jMenuItemViewRodPositions.setText("Rod Positions");
        jMenuItemViewRodPositions.addActionListener(this::jMenuItemViewRodPositionsActionPerformed);
        jMenuView.add(jMenuItemViewRodPositions);

        jMenuItemViewAlarmList.setText("Alarm List");
        jMenuItemViewAlarmList.addActionListener(this::jMenuItemViewAlarmListActionPerformed);
        jMenuView.add(jMenuItemViewAlarmList);

        jMenuItemViewCore1.setText("Core Activity 1");
        jMenuItemViewCore1.addActionListener(this::jMenuItemViewCore1ActionPerformed);
        jMenuView.add(jMenuItemViewCore1);

        jMenuItemViewCore2.setText("Core Activity 2");
        jMenuItemViewCore2.addActionListener(this::jMenuItemViewCore2ActionPerformed);
        jMenuView.add(jMenuItemViewCore2);
        jMenuView.add(jSeparator7);

        jMenuTheme.setText("Theme");

        buttonGroupTheme.add(jRadioButtonMenuItemThemeChornobylMetal);
        jRadioButtonMenuItemThemeChornobylMetal.setText("Light");
        jRadioButtonMenuItemThemeChornobylMetal.addActionListener(this::jRadioButtonMenuItemThemeChornobylMetalActionPerformed);
        jMenuTheme.add(jRadioButtonMenuItemThemeChornobylMetal);

        buttonGroupTheme.add(jRadioButtonMenuItemThemeChornobylMetalDark);
        jRadioButtonMenuItemThemeChornobylMetalDark.setText("Dark");
        jRadioButtonMenuItemThemeChornobylMetalDark.addActionListener(this::jRadioButtonMenuItemThemeChornobylMetalDarkActionPerformed);
        jMenuTheme.add(jRadioButtonMenuItemThemeChornobylMetalDark);

        jMenuView.add(jMenuTheme);

        jMenuBar1.add(jMenuView);

        jMenuControls.setText("Control Widgets");

        jMenuItemCoreControl.setText("Reactor Controls");
        jMenuItemCoreControl.addActionListener(this::jMenuItemCoreControlActionPerformed);
        jMenuControls.add(jMenuItemCoreControl);

        jMenuItemRecirculation.setText("Recirculation");
        jMenuItemRecirculation.addActionListener(this::jMenuItemRecirculationActionPerformed);
        jMenuControls.add(jMenuItemRecirculation);

        jMenuItemPressureSetpoint.setText("Pressure Setpoint");
        jMenuItemPressureSetpoint.addActionListener(this::jMenuItemPressureSetpointActionPerformed);
        jMenuControls.add(jMenuItemPressureSetpoint);

        jMenuItemBlowdown.setText("Blowdown");
        jMenuItemBlowdown.addActionListener(this::jMenuItemBlowdownActionPerformed);
        jMenuControls.add(jMenuItemBlowdown);

        jMenuItemDeaerators.setText("Deaerators");
        jMenuItemDeaerators.addActionListener(this::jMenuItemDeaeratorsActionPerformed);
        jMenuControls.add(jMenuItemDeaerators);

        jMenuItemFeedwater.setText("Feedwater");
        jMenuItemFeedwater.addActionListener(this::jMenuItemFeedwaterActionPerformed);
        jMenuControls.add(jMenuItemFeedwater);

        jMenuItemAuxCond.setText("Auxiliary Condensers");
        jMenuItemAuxCond.addActionListener(this::jMenuItemAuxCondActionPerformed);
        jMenuControls.add(jMenuItemAuxCond);

        jMenuItemTurbine.setText("Turbine");
        jMenuItemTurbine.addActionListener(this::jMenuItemTurbineActionPerformed);
        jMenuControls.add(jMenuItemTurbine);

        jMenuItemTurbineBypass.setText("Turbine Bypass");
        jMenuItemTurbineBypass.addActionListener(this::jMenuItemTurbineBypassActionPerformed);
        jMenuControls.add(jMenuItemTurbineBypass);

        jMenuItemCondensation.setText("Condensation");
        jMenuItemCondensation.addActionListener(this::jMenuItemCondensationActionPerformed);
        jMenuControls.add(jMenuItemCondensation);

        jMenuItemPolishing.setText("Condensate Polishing");
        jMenuItemPolishing.addActionListener(this::jMenuItemPolishingActionPerformed);
        jMenuControls.add(jMenuItemPolishing);

        jMenuItemPreheaters.setText("Preheater");
        jMenuItemPreheaters.addActionListener(this::jMenuItemPreheatersActionPerformed);
        jMenuControls.add(jMenuItemPreheaters);

        jMenuItemGenerator.setText("Generator");
        jMenuItemGenerator.addActionListener(this::jMenuItemGeneratorActionPerformed);
        jMenuControls.add(jMenuItemGenerator);

        jMenuItemCoolant.setText("Coolant");
        jMenuItemCoolant.addActionListener(this::jMenuItemCoolantActionPerformed);
        jMenuControls.add(jMenuItemCoolant);
        jMenuControls.add(jSeparator13);

        jMenuItemViewECCS.setText("Emergency Core Cooling System");
        jMenuItemViewECCS.addActionListener(this::jMenuItemViewECCSActionPerformed);
        jMenuControls.add(jMenuItemViewECCS);
        jMenuControls.add(jSeparator14);

        jMenuItemReactorProtection.setText("Reactor Protection");
        jMenuItemReactorProtection.addActionListener(this::jMenuItemReactorProtectionActionPerformed);
        jMenuControls.add(jMenuItemReactorProtection);

        jMenuItemTurbineProtection.setText("Turbine Protection");
        jMenuItemTurbineProtection.addActionListener(this::jMenuItemTurbineProtectionActionPerformed);
        jMenuControls.add(jMenuItemTurbineProtection);

        jMenuBar1.add(jMenuControls);

        jMenuMnemonics.setText("Mnemonic Displays");

        jMenuItemMnemonicBlowdown.setText("Blowdown & Aftercooler");
        jMenuItemMnemonicBlowdown.addActionListener(this::jMenuItemMnemonicBlowdownActionPerformed);
        jMenuMnemonics.add(jMenuItemMnemonicBlowdown);

        jMenuItemMnemonicLoop1.setText("Loop 1");
        jMenuItemMnemonicLoop1.addActionListener(this::jMenuItemMnemonicLoop1ActionPerformed);
        jMenuMnemonics.add(jMenuItemMnemonicLoop1);

        jMenuItemMnemonicLoop2.setText("Loop 2");
        jMenuItemMnemonicLoop2.addActionListener(this::jMenuItemMnemonicLoop2ActionPerformed);
        jMenuMnemonics.add(jMenuItemMnemonicLoop2);

        jMenuItemMnemonicFeedwater.setText("Feedwater");
        jMenuItemMnemonicFeedwater.addActionListener(this::jMenuItemMnemonicFeedwaterActionPerformed);
        jMenuMnemonics.add(jMenuItemMnemonicFeedwater);

        jMenuItemMnemonicDeaerators.setText("Deaerators");
        jMenuItemMnemonicDeaerators.addActionListener(this::jMenuItemMnemonicDeaeratorsActionPerformed);
        jMenuMnemonics.add(jMenuItemMnemonicDeaerators);

        jMenuItemMnemonicAuxCondenser.setText("Auxiliary Condenser");
        jMenuItemMnemonicAuxCondenser.addActionListener(this::jMenuItemMnemonicAuxCondenserActionPerformed);
        jMenuMnemonics.add(jMenuItemMnemonicAuxCondenser);

        jMenuItemMnemonicTurbine.setText("Turbine & Hotwell");
        jMenuItemMnemonicTurbine.addActionListener(this::jMenuItemMnemonicTurbineActionPerformed);
        jMenuMnemonics.add(jMenuItemMnemonicTurbine);

        jMenuItemMnemonicCondensation.setText("Condensation & Ejectors");
        jMenuItemMnemonicCondensation.addActionListener(this::jMenuItemMnemonicCondensationActionPerformed);
        jMenuMnemonics.add(jMenuItemMnemonicCondensation);

        jMenuItemMnemonicPolishing.setText("Condensate Polishing");
        jMenuItemMnemonicPolishing.addActionListener(this::jMenuItemMnemonicPolishingActionPerformed);
        jMenuMnemonics.add(jMenuItemMnemonicPolishing);

        jMenuItemMnemonicPreheaters.setText("Preheaters");
        jMenuItemMnemonicPreheaters.addActionListener(this::jMenuItemMnemonicPreheatersActionPerformed);
        jMenuMnemonics.add(jMenuItemMnemonicPreheaters);
        jMenuMnemonics.add(jSeparator15);

        jMenuItemMnemonicCoolant.setText("Coolant");
        jMenuItemMnemonicCoolant.addActionListener(this::jMenuItemMnemonicCoolantActionPerformed);
        jMenuMnemonics.add(jMenuItemMnemonicCoolant);

        jMenuItemMnemonicEccs.setText("ECCS");
        jMenuItemMnemonicEccs.addActionListener(this::jMenuItemMnemonicEccsActionPerformed);
        jMenuMnemonics.add(jMenuItemMnemonicEccs);

        jMenuBar1.add(jMenuMnemonics);

        jMenuDiagrams.setText("Diagrams");

        jMenuNeutronFlux.setText("Neutron Flux");
        jMenuNeutronFlux.addActionListener(this::jMenuNeutronFluxActionPerformed);
        jMenuDiagrams.add(jMenuNeutronFlux);

        jMenuGlobalControl.setText("Reactor Global Control");
        jMenuGlobalControl.addActionListener(this::jMenuGlobalControlActionPerformed);
        jMenuDiagrams.add(jMenuGlobalControl);

        jMenuItemHotwellDALevels.setText("Hotwell and DA levels");
        jMenuItemHotwellDALevels.addActionListener(this::jMenuItemHotwellDALevelsActionPerformed);
        jMenuDiagrams.add(jMenuItemHotwellDALevels);

        jMenuDrumSeparators.setText("Drum Separators");
        jMenuDrumSeparators.addActionListener(this::jMenuDrumSeparatorsActionPerformed);
        jMenuDiagrams.add(jMenuDrumSeparators);

        jMenuItemLoop1LevelControl.setText("Drum 1 Level Control");
        jMenuItemLoop1LevelControl.addActionListener(this::jMenuItemLoop1LevelControlActionPerformed);
        jMenuDiagrams.add(jMenuItemLoop1LevelControl);

        jMenuItemLoop2LevelControl.setText("Drum 2 Level Control");
        jMenuItemLoop2LevelControl.addActionListener(this::jMenuItemLoop2LevelControlActionPerformed);
        jMenuDiagrams.add(jMenuItemLoop2LevelControl);

        jMenuItem2.setText("Drum Pressures");
        jMenuItem2.addActionListener(this::jMenuItem2ActionPerformed);
        jMenuDiagrams.add(jMenuItem2);

        jMenuItemDA1Steam.setText("DA 1 Steam");
        jMenuItemDA1Steam.addActionListener(this::jMenuItemDA1SteamActionPerformed);
        jMenuDiagrams.add(jMenuItemDA1Steam);

        jMenuItemDA2Steam.setText("DA 2 Steam");
        jMenuItemDA2Steam.addActionListener(this::jMenuItemDA2SteamActionPerformed);
        jMenuDiagrams.add(jMenuItemDA2Steam);

        jMenuItemStartupPressureSetpoint.setText("Startup Pressure Setpoint");
        jMenuItemStartupPressureSetpoint.addActionListener(this::jMenuItemStartupPressureSetpointActionPerformed);
        jMenuDiagrams.add(jMenuItemStartupPressureSetpoint);

        jMenuItemTurbineHPTemperatures.setText("Turbine HP Temperatures");
        jMenuItemTurbineHPTemperatures.addActionListener(this::jMenuItemTurbineHPTemperaturesActionPerformed);
        jMenuDiagrams.add(jMenuItemTurbineHPTemperatures);

        jMenuItemTurbineLPTemperatures.setText("Turbine LP Temperatures");
        jMenuItemTurbineLPTemperatures.addActionListener(this::jMenuItemTurbineLPTemperaturesActionPerformed);
        jMenuDiagrams.add(jMenuItemTurbineLPTemperatures);

        jMenuItemTurbineReheaterDiag.setText("Turbine Superheater");
        jMenuItemTurbineReheaterDiag.addActionListener(this::jMenuItemTurbineReheaterDiagActionPerformed);
        jMenuDiagrams.add(jMenuItemTurbineReheaterDiag);

        jMenuItemTurbineExpansion.setText("Turbine Expansion");
        jMenuItemTurbineExpansion.addActionListener(this::jMenuItemTurbineExpansionActionPerformed);
        jMenuDiagrams.add(jMenuItemTurbineExpansion);

        jMenuItemPRV1.setText("Emergency PRV Loop 1");
        jMenuItemPRV1.addActionListener(this::jMenuItemPRV1ActionPerformed);
        jMenuDiagrams.add(jMenuItemPRV1);

        jMenuItemPRV2.setText("Emergency PRV Loop 2");
        jMenuItemPRV2.addActionListener(this::jMenuItemPRV2ActionPerformed);
        jMenuDiagrams.add(jMenuItemPRV2);

        jMenuBar1.add(jMenuDiagrams);

        jMenuCharts.setText("Charts");

        jMenuItemChartHotwellLevel.setText("Hotwell Level");
        jMenuItemChartHotwellLevel.addActionListener(this::jMenuItemChartHotwellLevelActionPerformed);
        jMenuCharts.add(jMenuItemChartHotwellLevel);

        jMenuBar1.add(jMenuCharts);

        jMenuPresets.setText("Presets");

        jMenuItemPresetFull.setText("All control widgets");
        jMenuItemPresetFull.addActionListener(this::jMenuItemPresetFullActionPerformed);
        jMenuPresets.add(jMenuItemPresetFull);

        jMenuItemPresetMnemonics.setText("All Mnemonic Displays");
        jMenuItemPresetMnemonics.setToolTipText("");
        jMenuItemPresetMnemonics.addActionListener(this::jMenuItemPresetMnemonicsActionPerformed);
        jMenuPresets.add(jMenuItemPresetMnemonics);
        jMenuPresets.add(jSeparator6);

        jMenuItemPresetReactorOperator.setText("Reactor Operator");
        jMenuItemPresetReactorOperator.addActionListener(this::jMenuItemPresetReactorOperatorActionPerformed);
        jMenuPresets.add(jMenuItemPresetReactorOperator);

        jMenuItemPresetLevelControl.setText("Hotwell/DA/Drum Level");
        jMenuItemPresetLevelControl.addActionListener(this::jMenuItemPresetLevelControlActionPerformed);
        jMenuPresets.add(jMenuItemPresetLevelControl);

        jMenuItemPresetMPC.setText("Main Circulation Pumps");
        jMenuItemPresetMPC.addActionListener(this::jMenuItemPresetMPCActionPerformed);
        jMenuPresets.add(jMenuItemPresetMPC);

        jMenuItemTurbineOperator.setText("Turbine Operator");
        jMenuItemTurbineOperator.addActionListener(this::jMenuItemTurbineOperatorActionPerformed);
        jMenuPresets.add(jMenuItemTurbineOperator);

        jMenuItemPresetPressureControl.setText("Pressure control");
        jMenuItemPresetPressureControl.addActionListener(this::jMenuItemPresetPressureControlActionPerformed);
        jMenuPresets.add(jMenuItemPresetPressureControl);

        jMenuItemPresetECCS.setText("ECCS");
        jMenuItemPresetECCS.addActionListener(this::jMenuItemPresetECCSActionPerformed);
        jMenuPresets.add(jMenuItemPresetECCS);
        jMenuPresets.add(jSeparator1);

        jMenuItemPresetNone.setText("Clear (close all)");
        jMenuItemPresetNone.addActionListener(this::jMenuItemPresetNoneActionPerformed);
        jMenuPresets.add(jMenuItemPresetNone);

        jMenuBar1.add(jMenuPresets);

        jMenuHelp.setText("Help");

        jMenuAbout.setText("About");
        jMenuAbout.addActionListener(this::jMenuAboutActionPerformed);
        jMenuHelp.add(jMenuAbout);

        jMenuWords.setText("Words from the author");
        jMenuWords.addActionListener(this::jMenuWordsActionPerformed);
        jMenuHelp.add(jMenuWords);

        jMenuItemTurbineHelp.setText("Turbine Startup Setpoints");
        jMenuItemTurbineHelp.addActionListener(this::jMenuItemTurbineHelpActionPerformed);
        jMenuHelp.add(jMenuItemTurbineHelp);
        jMenuHelp.add(jSeparator11);

        jMenuSecret.setText("Secret");
        jMenuSecret.setToolTipText("Features that should be hidden from end user");

        jMenuItemTriggerDisaster.setText("Trigger Disaster");
        jMenuItemTriggerDisaster.setToolTipText("Triggers the prompt neutron experience (used for testing only)");
        jMenuItemTriggerDisaster.addActionListener(this::jMenuItemTriggerDisasterActionPerformed);
        jMenuSecret.add(jMenuItemTriggerDisaster);

        jMenuItemEnableOperator.setText("Enable Operator");
        jMenuItemEnableOperator.setToolTipText("Lets a simulated operator control the manual control rods.");
        jMenuItemEnableOperator.addActionListener(this::jMenuItemEnableOperatorActionPerformed);
        jMenuSecret.add(jMenuItemEnableOperator);

        jMenuItemSetTestPower.setText("Set additional test power");
        jMenuItemSetTestPower.setToolTipText("Adds a thermal power in MW to the whole core, distributed over all fuel elements (used for testing only)");
        jMenuItemSetTestPower.addActionListener(this::jMenuItemSetTestPowerActionPerformed);
        jMenuSecret.add(jMenuItemSetTestPower);

        jMenuItemTestRupture.setText("Trigger Fuel Channel Rupture");
        jMenuItemTestRupture.setToolTipText("Opens a window in which a click on a fuel element ruptures its channel (used for testing only)");
        jMenuItemTestRupture.addActionListener(this::jMenuItemTestRuptureActionPerformed);
        jMenuSecret.add(jMenuItemTestRupture);

        jMenuItemOpenSuctionValves.setText("Open All Suction Valves");
        jMenuItemOpenSuctionValves.setToolTipText("Opens the suction valves of all pumps at once (used for testing only)");
        jMenuItemOpenSuctionValves.addActionListener(this::jMenuItemOpenSuctionValvesActionPerformed);
        jMenuSecret.add(jMenuItemOpenSuctionValves);

        jMenuItemDebugDiagramPreheaters.setText("Preheater Raw Temperatures");
        jMenuItemDebugDiagramPreheaters.addActionListener(this::jMenuItemDebugDiagramPreheatersActionPerformed);
        jMenuSecret.add(jMenuItemDebugDiagramPreheaters);

        jMenuItemDebugTurbineHPTemp.setText("Turbine HP Temp (all)");
        jMenuItemDebugTurbineHPTemp.addActionListener(this::jMenuItemDebugTurbineHPTempActionPerformed);
        jMenuSecret.add(jMenuItemDebugTurbineHPTemp);

        jMenuItemDebugTurbineLPTemp.setText("Turbine LP Temp (all)");
        jMenuItemDebugTurbineLPTemp.addActionListener(this::jMenuItemDebugTurbineLPTempActionPerformed);
        jMenuSecret.add(jMenuItemDebugTurbineLPTemp);
        jMenuSecret.add(jSeparator9);

        jMenuItemDebugFuelTemperatures.setText("Fuel Temperatures");
        jMenuItemDebugFuelTemperatures.addActionListener(this::jMenuItemDebugFuelTemperaturesActionPerformed);
        jMenuSecret.add(jMenuItemDebugFuelTemperatures);

        jMenuItemDebugThermalPower.setText("Thermal Power");
        jMenuItemDebugThermalPower.setToolTipText("");
        jMenuItemDebugThermalPower.addActionListener(this::jMenuItemDebugThermalPowerActionPerformed);
        jMenuSecret.add(jMenuItemDebugThermalPower);

        jMenuItemDebugSteamVoiding.setText("Steam Voiding");
        jMenuItemDebugSteamVoiding.addActionListener(this::jMenuItemDebugSteamVoidingActionPerformed);
        jMenuSecret.add(jMenuItemDebugSteamVoiding);

        jMenuItemDebugFlow.setText("Flow");
        jMenuItemDebugFlow.addActionListener(this::jMenuItemDebugFlowActionPerformed);
        jMenuSecret.add(jMenuItemDebugFlow);
        jMenuSecret.add(jSeparator10);

        jMenuItemDebugReactivity.setText("Reactor Reactivity Components");
        jMenuItemDebugReactivity.addActionListener(this::jMenuItemDebugReactivityActionPerformed);
        jMenuSecret.add(jMenuItemDebugReactivity);

        jMenuHelp.add(jMenuSecret);

        jMenuItemShowCoreInfo.setText("Show Simulation Core Info");
        jMenuItemShowCoreInfo.addActionListener(this::jMenuItemShowCoreInfoActionPerformed);
        jMenuHelp.add(jMenuItemShowCoreInfo);

        jMenuBar1.add(jMenuHelp);

        setJMenuBar(jMenuBar1);

        pack();
    }// </editor-fold>//GEN-END:initComponents

    private void jMenuItemPresetFullActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemPresetFullActionPerformed
        // Presents a view with all of the controls placed to a defined grid.
        // close all:
        jMenuItemPresetNoneActionPerformed(null);

        // First, create all views if they are not yet open
        jMenuItemCoreControlActionPerformed(null);
        jMenuItemCondensationActionPerformed(null);
        jMenuItemRecirculationActionPerformed(null);
        jMenuItemFeedwaterActionPerformed(null);
        jMenuItemDeaeratorsActionPerformed(null);
        jMenuItemAuxCondActionPerformed(null);
        jMenuItemBlowdownActionPerformed(null);
        jMenuItemTurbineBypassActionPerformed(null);
        jMenuItemPreheatersActionPerformed(null);
        jMenuItemTurbineActionPerformed(null);
        jMenuItemGeneratorActionPerformed(null);
        jMenuItemCoolantActionPerformed(null);
        jMenuItemPressureSetpointActionPerformed(null);
        jMenuItemViewAlarmListActionPerformed(null);
        jMenuItemPolishingActionPerformed(null);

        // Align them in a preset grid layout.
        // 1st row:
        JDesktopPaneEnhanced.windowPlaceAtZero(
                getControlPanelInstance("Reactor Controls"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Blowdown"),
                getControlPanelInstance("Reactor Controls"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Turbine"),
                getControlPanelInstance("Blowdown"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Generator"),
                getControlPanelInstance("Turbine"));
        JDesktopPaneEnhanced.windowPlaceBelow(
                getControlPanelInstance("Turbine Bypass"),
                getControlPanelInstance("Generator"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                alarmTable,
                getControlPanelInstance("Generator"));

        // 2nd row:
        JDesktopPaneEnhanced.windowPlaceBelow(
                getControlPanelInstance("Recirculation"),
                getControlPanelInstance("Reactor Controls"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Feedwater"),
                getControlPanelInstance("Recirculation"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Deaerators"),
                getControlPanelInstance("Feedwater"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Condensation"),
                getControlPanelInstance("Deaerators"));

        // 3rd row:
        JDesktopPaneEnhanced.windowPlaceBelow(
                getControlPanelInstance("Preheaters"),
                getControlPanelInstance("Recirculation"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Aux. Condensation"),
                getControlPanelInstance("Preheaters"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Coolant"),
                getControlPanelInstance("Aux. Condensation"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Pressure Setpoint"),
                getControlPanelInstance("Coolant"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Condensate Polishing"),
                getControlPanelInstance("Pressure Setpoint"));
    }//GEN-LAST:event_jMenuItemPresetFullActionPerformed

    private void jMenuItemPresetNoneActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemPresetNoneActionPerformed
        for (JInternalFrame f : jDesktopPane1.getAllFrames()) {
            f.setVisible(false);
            f.dispose();
            jDesktopPane1.remove(f);
        }
        jDesktopPane1.revalidate();
        jDesktopPane1.repaint();
        panels.clear();
        mnemonics.clear();
        diagrams.clear();
        charts.clear();
    }//GEN-LAST:event_jMenuItemPresetNoneActionPerformed

    private void jMenuItemCoreControlActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemCoreControlActionPerformed
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals("Reactor Controls")) {
                pf.toFront();
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeControlPanel(new PanelCoreControl(), "Reactor Controls");
    }//GEN-LAST:event_jMenuItemCoreControlActionPerformed

    private void jMenuItemRecirculationActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemRecirculationActionPerformed
        // Check if there is already an active frame using the slected class
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals("Recirculation")) {
                pf.toFront();
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeControlPanel(new PanelMCP(), "Recirculation");
    }//GEN-LAST:event_jMenuItemRecirculationActionPerformed

    private void jMenuItemBlowdownActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemBlowdownActionPerformed
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals("Blowdown")) {
                pf.toFront();
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeControlPanel(new PanelBlowdown(), "Blowdown");
    }//GEN-LAST:event_jMenuItemBlowdownActionPerformed

    private void jMenuItemDeaeratorsActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemDeaeratorsActionPerformed
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals("Deaerators")) {
                pf.toFront();
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeControlPanel(new PanelDeaerators(), "Deaerators");
    }//GEN-LAST:event_jMenuItemDeaeratorsActionPerformed

    private void jMenuItemFeedwaterActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemFeedwaterActionPerformed
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals("Feedwater")) {
                pf.toFront();
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeControlPanel(new PanelFeedwater(), "Feedwater");
    }//GEN-LAST:event_jMenuItemFeedwaterActionPerformed

    private void jMenuItemAuxCondActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemAuxCondActionPerformed
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals("Aux. Condensation")) {
                pf.toFront();
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeControlPanel(new PanelAuxCondenser(), "Aux. Condensation");
    }//GEN-LAST:event_jMenuItemAuxCondActionPerformed

    private void jMenuItemTurbineActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemTurbineActionPerformed
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals("Turbine")) {
                pf.toFront();
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeControlPanel(new PanelTurbine(), "Turbine");
    }//GEN-LAST:event_jMenuItemTurbineActionPerformed

    private void jMenuItemTurbineBypassActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemTurbineBypassActionPerformed
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals("Turbine Bypass")) {
                pf.toFront();
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeControlPanel(new PanelBypassValve(), "Turbine Bypass");
    }//GEN-LAST:event_jMenuItemTurbineBypassActionPerformed

    private void jMenuItemCondensationActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemCondensationActionPerformed
        // Check if there is already an active frame using the slected class
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals("Condensation")) {
                pf.toFront();
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeControlPanel(new PanelCondensation(), "Condensation");
    }//GEN-LAST:event_jMenuItemCondensationActionPerformed

    private void jMenuItemPreheatersActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemPreheatersActionPerformed
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals("Preheaters")) {
                pf.toFront();
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeControlPanel(new PanelPreheaters(), "Preheaters");
    }//GEN-LAST:event_jMenuItemPreheatersActionPerformed

    private void jMenuItemPolishingActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemPolishingActionPerformed
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals("Condensate Polishing")) {
                pf.toFront();
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeControlPanel(new PanelPolishing(), "Condensate Polishing");
    }//GEN-LAST:event_jMenuItemPolishingActionPerformed

    private void jMenuItemGeneratorActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemGeneratorActionPerformed
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals("Generator")) {
                pf.toFront();
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeControlPanel(new PanelGenerator(), "Generator");
    }//GEN-LAST:event_jMenuItemGeneratorActionPerformed

    private void jMenuItemCoolantActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemCoolantActionPerformed
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals("Coolant")) {
                pf.toFront();
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeControlPanel(new PanelCoolant(), "Coolant");
    }//GEN-LAST:event_jMenuItemCoolantActionPerformed

    private void jMenuItemReactorProtectionActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemReactorProtectionActionPerformed
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals("Reactor Protection")) {
                pf.toFront();
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeControlPanel(new PanelReactorProtection(), "Reactor Protection");
    }//GEN-LAST:event_jMenuItemReactorProtectionActionPerformed

    private void jMenuItemTurbineProtectionActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemTurbineProtectionActionPerformed
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals("Turbine Protection")) {
                pf.toFront();
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeControlPanel(new PanelTurbineProtection(), "Turbine Protection");
    }//GEN-LAST:event_jMenuItemTurbineProtectionActionPerformed

    private void jMenuItemMnemonicBlowdownActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemMnemonicBlowdownActionPerformed
        // Check if there is already an active frame using the slected class
        for (InternalFrameMnemonic mf : mnemonics) {
            if (mf.getPanelName().equals(
                    "Blowdown")) {
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeMnemonic(new PanelMnemonicBlowdown(), "Blowdown");
    }//GEN-LAST:event_jMenuItemMnemonicBlowdownActionPerformed

    private void jMenuItemMnemonicLoop1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemMnemonicLoop1ActionPerformed
        // Check if there is already an active frame using the slected class
        for (InternalFrameMnemonic mf : mnemonics) {
            if (mf.getPanelName().equals("Loop 1")) {
                return;

            }
        }
        // if theres no active frame, generate it and make it known here.
        PanelMnemonicLoop frame = new PanelMnemonicLoop();
        frame.setLoop(1);
        initializeMnemonic(frame, "Loop 1");
    }//GEN-LAST:event_jMenuItemMnemonicLoop1ActionPerformed

    private void jMenuItemMnemonicLoop2ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemMnemonicLoop2ActionPerformed
        // Check if there is already an active frame using the slected class
        for (InternalFrameMnemonic mf : mnemonics) {
            if (mf.getPanelName().equals("Loop 2")) {
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        PanelMnemonicLoop frame = new PanelMnemonicLoop();
        frame.setLoop(2);
        initializeMnemonic(frame, "Loop 2");
    }//GEN-LAST:event_jMenuItemMnemonicLoop2ActionPerformed

    private void jMenuItemMnemonicFeedwaterActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemMnemonicFeedwaterActionPerformed
        // Check if there is already an active frame using the slected class
        for (InternalFrameMnemonic mf : mnemonics) {
            if (mf.getPanelName().equals("Feedwater Pumps")) {
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeMnemonic(new PanelMnemonicFeedwater(), "Feedwater Pumps");
    }//GEN-LAST:event_jMenuItemMnemonicFeedwaterActionPerformed

    private void jMenuItemMnemonicDeaeratorsActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemMnemonicDeaeratorsActionPerformed
        // Check if there is already an active frame using the slected class
        for (InternalFrameMnemonic mf : mnemonics) {
            if (mf.getPanelName().equals("Deaerator")) {
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeMnemonic(new PanelMnemonicDeaerator(), "Deaerator");
    }//GEN-LAST:event_jMenuItemMnemonicDeaeratorsActionPerformed

    private void jMenuItemMnemonicAuxCondenserActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemMnemonicAuxCondenserActionPerformed
        // Check if there is already an active frame using the slected class
        for (InternalFrameMnemonic mf : mnemonics) {
            if (mf.getPanelName().equals("Aux Condenser")) {
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeMnemonic(new PanelMnemonicAuxiliaryCondenser(), "Aux Condenser");
    }//GEN-LAST:event_jMenuItemMnemonicAuxCondenserActionPerformed

    private void jMenuItemMnemonicTurbineActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemMnemonicTurbineActionPerformed
        // Check if there is already an active frame using the slected class
        for (InternalFrameMnemonic mf : mnemonics) {
            if (mf.getPanelName().equals("Turbine")) {
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeMnemonic(new PanelMnemonicTurbine(), "Turbine");
    }//GEN-LAST:event_jMenuItemMnemonicTurbineActionPerformed

    private void jMenuItemMnemonicCondensationActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemMnemonicCondensationActionPerformed
        // Check if there is already an active frame using the slected class
        for (InternalFrameMnemonic mf : mnemonics) {
            if (mf.getPanelName().equals("Condensation")) {
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeMnemonic(new PanelMnemonicCondensate(), "Condensation");
    }//GEN-LAST:event_jMenuItemMnemonicCondensationActionPerformed

    private void jMenuItemMnemonicPreheatersActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemMnemonicPreheatersActionPerformed
        // Check if there is already an active frame using the slected class
        for (InternalFrameMnemonic mf : mnemonics) {
            if (mf.getPanelName().equals("Preheaters")) {
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeMnemonic(new PanelMnemonicPreheaters(), "Preheaters");
    }//GEN-LAST:event_jMenuItemMnemonicPreheatersActionPerformed

    private void jMenuItemMnemonicCoolantActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemMnemonicCoolantActionPerformed
        // Check if there is already an active frame using the slected class
        for (InternalFrameMnemonic mf : mnemonics) {
            if (mf.getPanelName().equals("Coolant")) {
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeMnemonic(new PanelMnemonicCoolant(), "Coolant");
    }//GEN-LAST:event_jMenuItemMnemonicCoolantActionPerformed

    private void jMenuItemMnemonicEccsActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemMnemonicEccsActionPerformed
        // Check if there is already an active frame using the slected class
        for (InternalFrameMnemonic mf : mnemonics) {
            if (mf.getPanelName().equals("ECCS")) {
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeMnemonic(new PanelMnemonicEccs(), "ECCS");
    }//GEN-LAST:event_jMenuItemMnemonicEccsActionPerformed

    private void jMenuItemMnemonicPolishingActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemMnemonicPolishingActionPerformed
        // Check if there is already an active frame using the slected class
        for (InternalFrameMnemonic mf : mnemonics) {
            if (mf.getPanelName().equals("Condensate Polishing")) {
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeMnemonic(new PanelMnemonicPolishing(), "Condensate Polishing");
    }//GEN-LAST:event_jMenuItemMnemonicPolishingActionPerformed

    private void jMenuNeutronFluxActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuNeutronFluxActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Neutron Flux")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        JDesktopPaneEnhanced.windowSetSize(df, 500, 300);
        df.setTitle("Neutron Flux");
        DiagramPresets.neutronFlux(df.getFigure(), plotData);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuNeutronFluxActionPerformed

    private void jMenuGlobalControlActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuGlobalControlActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Global Control")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("Global Control");
        DiagramPresets.globalControl(df.getFigure(), plotData);

        initializeDiagram(df);
    }//GEN-LAST:event_jMenuGlobalControlActionPerformed

    private void jMenuDrumSeparatorsActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuDrumSeparatorsActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Drum Separators")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("Drum Separators");
        DiagramPresets.drums(df.getFigure(), plotData);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuDrumSeparatorsActionPerformed

    private void jMenuItemLoop1LevelControlActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemLoop1LevelControlActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Loop 1 Level Control")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("Loop 1 Level Control");
        DiagramPresets.loopLevelControl(df.getFigure(), plotData, 1);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuItemLoop1LevelControlActionPerformed

    private void jMenuItemLoop2LevelControlActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemLoop2LevelControlActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Loop 2 Level Control")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("Loop 2 Level Control");
        DiagramPresets.loopLevelControl(df.getFigure(), plotData, 2);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuItemLoop2LevelControlActionPerformed

    private void jMenuItemStartupPressureSetpointActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemStartupPressureSetpointActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Startup Pressure Setpoint")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        DiagramStartupPressureSetpoint df = new DiagramStartupPressureSetpoint();
        df.setTitle("Startup Pressure Setpoint");
        df.initPlotObjects(plotData); // this init is different from the other diagrams!
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuItemStartupPressureSetpointActionPerformed

    private void jMenuItemTurbineHPTemperaturesActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemTurbineHPTemperaturesActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Turbine: HP Temperatures")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("Turbine: HP Temperatures");
        DiagramPresets.turbineHPTemperatures(df.getFigure(), plotData, false);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuItemTurbineHPTemperaturesActionPerformed

    private void jMenuItemPresetMnemonicsActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemPresetMnemonicsActionPerformed
        // close all:
        jMenuItemPresetNoneActionPerformed(null);

        // Open all mnemonics:        
        jMenuItemMnemonicBlowdownActionPerformed(null);
        jMenuItemMnemonicLoop1ActionPerformed(null);
        jMenuItemMnemonicLoop2ActionPerformed(null);
        jMenuItemMnemonicFeedwaterActionPerformed(null);
        jMenuItemMnemonicDeaeratorsActionPerformed(null);
        jMenuItemMnemonicAuxCondenserActionPerformed(null);
        jMenuItemMnemonicTurbineActionPerformed(null);
        jMenuItemMnemonicCondensationActionPerformed(null);
        jMenuItemMnemonicPreheatersActionPerformed(null);

        JDesktopPaneEnhanced.windowPlaceAtZero(
                getMnemonicInstance("Loop 1"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getMnemonicInstance("Blowdown"),
                getMnemonicInstance("Loop 1"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getMnemonicInstance("Loop 2"),
                getMnemonicInstance("Blowdown"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getMnemonicInstance("Aux Condenser"),
                getMnemonicInstance("Loop 2"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getMnemonicInstance("Turbine"),
                getMnemonicInstance("Aux Condenser"));

        // Below turbine, down:
        JDesktopPaneEnhanced.windowPlaceBelow(
                getMnemonicInstance("Condensation"),
                getMnemonicInstance("Turbine"));
        JDesktopPaneEnhanced.windowPlaceBelow(
                getMnemonicInstance("Preheaters"),
                getMnemonicInstance("Condensation"));

        // Place feedwater and DA below loop 1 and 2, not that pretty:
        JDesktopPaneEnhanced.windowPlaceBelow(
                getMnemonicInstance("Feedwater Pumps"),
                getMnemonicInstance("Loop 1"));
        JDesktopPaneEnhanced.windowPlaceBelow(
                getMnemonicInstance("Deaerator"),
                getMnemonicInstance("Loop 2"));
    }//GEN-LAST:event_jMenuItemPresetMnemonicsActionPerformed

    private void jMenuItemViewRodPositionsActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemViewRodPositionsActionPerformed
        if (rodPositions == null) {
            rodPositions = new InternalFrameSelsyns();
            rodPositions.setVisible(true);

            rodPositions.addInternalFrameListener(new InternalFrameAdapter() {
                @Override
                public void internalFrameClosed(InternalFrameEvent e) {
                    rodPositions = null;
                }
            });
            controller.fireLastPropertyChangesTo(rodPositions);
            jDesktopPane1.add(rodPositions);
        }
        try {
            rodPositions.setSelected(true);
        } catch (PropertyVetoException ex) {
            // ignore
        }
    }//GEN-LAST:event_jMenuItemViewRodPositionsActionPerformed

    private void jMenuItemViewAlarmListActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemViewAlarmListActionPerformed
        if (alarmTable == null) {
            alarmTable = new InternalFrameAlarmTable();
            alarmTable.registerActionReceiver(controller);
            alarmTable.setVisible(true);

            alarmTable.addInternalFrameListener(new InternalFrameAdapter() {
                @Override
                public void internalFrameClosed(InternalFrameEvent e) {
                    alarmTable = null;
                }
            });
            jDesktopPane1.add(alarmTable);
        }
        try {
            alarmTable.setSelected(true);
        } catch (PropertyVetoException ex) {
            // ignore
        }
    }//GEN-LAST:event_jMenuItemViewAlarmListActionPerformed

    private void jMenuItemPauseActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemPauseActionPerformed
        controller.userAction(new ActionCommand("PauseSimulation", null));
    }//GEN-LAST:event_jMenuItemPauseActionPerformed

    private void jMenuLoadActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuLoadActionPerformed
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new FileNameExtensionFilter(
                "Initial Conditions Files (*.ic)", "ic"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            controller.userAction(new ActionCommand(
                    "LoadSimulationState",
                    fc.getSelectedFile().getAbsolutePath()));
        }
    }//GEN-LAST:event_jMenuLoadActionPerformed

    private void jMenuSaveActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuSaveActionPerformed
        JFileChooser fc = new JFileChooser();
        fc.setFileFilter(new FileNameExtensionFilter(
                "Initial Conditions Files (*.ic)", "ic"));
        if (fc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            File file = fc.getSelectedFile();

            // Append .ic if no extension was typed by the user
            if (!file.getName().contains(".")) {
                file = new File(file.getAbsolutePath() + ".ic");
            }

            // Warn before overwriting an existing file
            if (file.exists()) {
                int result = JOptionPane.showConfirmDialog(this,
                        "The file \"" + file.getName()
                        + "\" already exists.\nDo you want to replace it?",
                        "Confirm Save",
                        JOptionPane.YES_NO_OPTION,
                        JOptionPane.WARNING_MESSAGE);
                if (result != JOptionPane.YES_OPTION) {
                    return;
                }
            }

            controller.userAction(new ActionCommand(
                    "SaveSimulationState",
                    file.getAbsolutePath()));
        }
    }//GEN-LAST:event_jMenuSaveActionPerformed

    private void jMenuItemExitActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemExitActionPerformed
        System.exit(0);
    }//GEN-LAST:event_jMenuItemExitActionPerformed

    private void jMenuAboutActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuAboutActionPerformed
        AboutDialog dialog = new AboutDialog(new javax.swing.JFrame(), true);
        dialog.setVisible(true);
    }//GEN-LAST:event_jMenuAboutActionPerformed

    private void jMenuItemTurbineHelpActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemTurbineHelpActionPerformed
        TurbineStartStartDialog dialog = new TurbineStartStartDialog(new javax.swing.JFrame(), true);
        dialog.setVisible(true);
    }//GEN-LAST:event_jMenuItemTurbineHelpActionPerformed

    private void jMenuItemNewPanelActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemNewPanelActionPerformed
        // call on parent as this does all the initialization.
        parentControlRoom.displayNewControlPanel();
    }//GEN-LAST:event_jMenuItemNewPanelActionPerformed

    private void jMenuItemViewCore1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemViewCore1ActionPerformed
        if (coreActivity1 == null) {
            coreActivity1 = new InternalFrameCoreActivity();
            coreActivity1.setTitle("Core Activity 1");
            coreActivity1.setVisible(true);
            coreActivity1.addInternalFrameListener(new InternalFrameAdapter() {
                @Override
                public void internalFrameClosed(InternalFrameEvent e) {
                    coreActivity1 = null;
                }
            });
            jDesktopPane1.add(coreActivity1);
        }

        try {
            coreActivity1.setSelected(true);
        } catch (PropertyVetoException ex) {
            // ignore
        }
    }//GEN-LAST:event_jMenuItemViewCore1ActionPerformed

    private void jMenuItemViewCore2ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemViewCore2ActionPerformed
        if (coreActivity2 == null) {
            coreActivity2 = new InternalFrameCoreActivity();
            coreActivity2.initMode("FissionPower", 0.15);
            coreActivity2.setTitle("Core Activity 2");
            coreActivity2.setVisible(true);
            coreActivity2.addInternalFrameListener(new InternalFrameAdapter() {
                @Override
                public void internalFrameClosed(InternalFrameEvent e) {
                    coreActivity2 = null;
                }
            });
            jDesktopPane1.add(coreActivity2);
        }

        try {
            coreActivity2.setSelected(true);
        } catch (PropertyVetoException ex) {
            // ignore
        }
    }//GEN-LAST:event_jMenuItemViewCore2ActionPerformed

    private void jMenuItemPresetReactorOperatorActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemPresetReactorOperatorActionPerformed
        jMenuItemPresetNoneActionPerformed(null); // close all

        jMenuItemViewRodPositionsActionPerformed(null);
        jMenuItemViewAlarmListActionPerformed(null);
        jMenuItemViewCore1ActionPerformed(null);
        jMenuItemViewCore2ActionPerformed(null);
        jMenuItemCoreControlActionPerformed(null);
        jMenuNeutronFluxActionPerformed(null);
        jMenuGlobalControlActionPerformed(null);

        // Make the control rod panel bigger so it fills the middle
        JDesktopPaneEnhanced.windowSetSize(rodPositions, 540, 480);
        // Diagrams can also be sized bigger
        JDesktopPaneEnhanced.windowSetSize(getDiagramInstance("Global Control"), 500, 380);
        JDesktopPaneEnhanced.windowSetSize(getDiagramInstance("Neutron Flux"), 640, 380);

        JDesktopPaneEnhanced.windowPlaceAtZero(coreActivity1);
        JDesktopPaneEnhanced.windowPlaceRightTo(rodPositions, coreActivity1);
        JDesktopPaneEnhanced.windowPlaceRightTo(coreActivity2, rodPositions);
        JDesktopPaneEnhanced.windowPlaceRightTo(alarmTable, coreActivity2);
        JDesktopPaneEnhanced.windowPlaceBelow(
                getDiagramInstance("Global Control"),
                coreActivity1);
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Reactor Controls"),
                getDiagramInstance("Global Control"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getDiagramInstance("Neutron Flux"),
                getControlPanelInstance("Reactor Controls"));
    }//GEN-LAST:event_jMenuItemPresetReactorOperatorActionPerformed

    private void jMenuItemTurbineReheaterDiagActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemTurbineReheaterDiagActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Turbine: Superheater Control")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("Turbine: Superheater Control");
        DiagramPresets.reheaterControl(df.getFigure(), plotData);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuItemTurbineReheaterDiagActionPerformed

    private void jMenuItemTriggerDisasterActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemTriggerDisasterActionPerformed
        controller.userAction(new ActionCommand("Reactor#TriggerPromptExcursion", null));
    }//GEN-LAST:event_jMenuItemTriggerDisasterActionPerformed

    private void jMenuItemEnableOperatorActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemEnableOperatorActionPerformed
        controller.userAction(new ActionCommand("Reactor#OperatorEnable", null));
    }//GEN-LAST:event_jMenuItemEnableOperatorActionPerformed

    private void jMenuItemSetTestPowerActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemSetTestPowerActionPerformed
        String input = JOptionPane.showInputDialog(this,
                "Additional test power for the whole core in MW:",
                "Set additional test power", JOptionPane.QUESTION_MESSAGE);
        if (input == null) {
            return; // dialog was cancelled
        }
        double testPower;
        try {
            testPower = Double.parseDouble(input.trim().replace(',', '.'));
        } catch (NumberFormatException ex) {
            JOptionPane.showMessageDialog(this,
                    "\"" + input + "\" is not a valid number.",
                    "Set additional test power", JOptionPane.ERROR_MESSAGE);
            return;
        }
        controller.userAction(new ActionCommand("Reactor#TestPower", testPower));
    }//GEN-LAST:event_jMenuItemSetTestPowerActionPerformed

    private void jMenuItemTestRuptureActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemTestRuptureActionPerformed
        if (frameDebugRupture == null) {
            frameDebugRupture = new FrameDebugFuelRupture();
            frameDebugRupture.registerActionReceiver(controller);
            java.awt.EventQueue.invokeLater(() -> {
                frameDebugRupture.setVisible(true);
            });
            frameDebugRupture.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosing(java.awt.event.WindowEvent evt) {
                    frameDebugRupture = null;
                }
            });
        }
    }//GEN-LAST:event_jMenuItemTestRuptureActionPerformed

    private void jMenuItemOpenSuctionValvesActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemOpenSuctionValvesActionPerformed
        controller.userAction(new ActionCommand("Loop1#mcp1SuctionValve", true));
        controller.userAction(new ActionCommand("Loop1#mcp2SuctionValve", true));
        controller.userAction(new ActionCommand("Loop1#mcp3SuctionValve", true));
        controller.userAction(new ActionCommand("Loop1#mcp4SuctionValve", true));
        controller.userAction(new ActionCommand("Loop2#mcp1SuctionValve", true));
        controller.userAction(new ActionCommand("Loop2#mcp2SuctionValve", true));
        controller.userAction(new ActionCommand("Loop2#mcp3SuctionValve", true));
        controller.userAction(new ActionCommand("Loop2#mcp4SuctionValve", true));
        controller.userAction(new ActionCommand("Blowdown#CooldownPump1SuctionValve", true));
        controller.userAction(new ActionCommand("Blowdown#CooldownPump2SuctionValve", true));
        controller.userAction(new ActionCommand("Feedwater1#Pump1SuctionValve", true));
        controller.userAction(new ActionCommand("Feedwater1#Pump2SuctionValve", true));
        controller.userAction(new ActionCommand("Feedwater2#Pump1SuctionValve", true));
        controller.userAction(new ActionCommand("Feedwater2#Pump2SuctionValve", true));
        controller.userAction(new ActionCommand("Feedwater#Pump3SuctionValve", true));
        controller.userAction(new ActionCommand("Condensation1#HotwellPumpSuctionValve", true));
        controller.userAction(new ActionCommand("Condensation2#HotwellPumpSuctionValve", true));
        controller.userAction(new ActionCommand("Condensation3#HotwellPumpSuctionValve", true));
        controller.userAction(new ActionCommand("Condensation1#CondensatePumpSuctionValve", true));
        controller.userAction(new ActionCommand("Condensation2#CondensatePumpSuctionValve", true));
        controller.userAction(new ActionCommand("Condensation3#CondensatePumpSuctionValve", true));
        controller.userAction(new ActionCommand("Makeup1#PumpsSuctionValve", true));
        controller.userAction(new ActionCommand("Makeup2#PumpsSuctionValve", true));
        controller.userAction(new ActionCommand("ECCS1#PspPumpSuctionValve", true));
        controller.userAction(new ActionCommand("ECCS2#PspPumpSuctionValve", true));
        controller.userAction(new ActionCommand("ECCS3#PspPumpSuctionValve", true));
        controller.userAction(new ActionCommand("ECCS1#CcsPumpSuctionValve", true));
        controller.userAction(new ActionCommand("ECCS2#CcsPumpSuctionValve", true));
        controller.userAction(new ActionCommand("ECCS3#CcsPumpSuctionValve", true));
    }//GEN-LAST:event_jMenuItemOpenSuctionValvesActionPerformed

    private void jMenuItemPRV2ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemPRV2ActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Loop 2 PRV")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("Loop 2 PRV");
        DiagramPresets.loopPressureRelievValves(df.getFigure(), plotData, 2);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuItemPRV2ActionPerformed

    private void jMenuItemPRV1ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemPRV1ActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Loop 1 PRV")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("Loop 1 PRV");
        DiagramPresets.loopPressureRelievValves(df.getFigure(), plotData, 1);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuItemPRV1ActionPerformed

    private void jMenuItemPresetMPCActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemPresetMPCActionPerformed
        jMenuItemPresetNoneActionPerformed(null); // close all

        jMenuItemBlowdownActionPerformed(null);
        jMenuItemFeedwaterActionPerformed(null);
        jMenuItemRecirculationActionPerformed(null);

        jMenuItemMnemonicBlowdownActionPerformed(null);
        jMenuItemMnemonicLoop1ActionPerformed(null);
        jMenuItemMnemonicLoop2ActionPerformed(null);

        jMenuItemViewAlarmListActionPerformed(null);

        JDesktopPaneEnhanced.windowPlaceAtZero(
                getControlPanelInstance("Blowdown"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Feedwater"),
                getControlPanelInstance("Blowdown"));
        JDesktopPaneEnhanced.windowPlaceBelow(
                getControlPanelInstance("Recirculation"),
                getControlPanelInstance("Blowdown"));

        JDesktopPaneEnhanced.windowPlaceRightTo(
                getMnemonicInstance("Loop 1"),
                getControlPanelInstance("Feedwater"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getMnemonicInstance("Blowdown"),
                getMnemonicInstance("Loop 1"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getMnemonicInstance("Loop 2"),
                getMnemonicInstance("Blowdown"));

        JDesktopPaneEnhanced.windowPlaceRightTo(alarmTable,
                getMnemonicInstance("Loop 2"));
    }//GEN-LAST:event_jMenuItemPresetMPCActionPerformed

    private void jMenuItemTurbineOperatorActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemTurbineOperatorActionPerformed
        jMenuItemPresetNoneActionPerformed(null); // close all

        jMenuItemCondensationActionPerformed(null);
        jMenuItemTurbineActionPerformed(null);
        jMenuItemPreheatersActionPerformed(null);
        jMenuItemTurbineBypassActionPerformed(null);
        jMenuItemGeneratorActionPerformed(null);

        jMenuItemMnemonicTurbineActionPerformed(null);
        jMenuItemMnemonicCondensationActionPerformed(null);
        jMenuItemMnemonicPreheatersActionPerformed(null);

        jMenuItemViewAlarmListActionPerformed(null);
        jMenuItemTurbineExpansionActionPerformed(null);

        JDesktopPaneEnhanced.windowPlaceAtZero(
                getControlPanelInstance("Condensation"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Turbine"),
                getControlPanelInstance("Condensation"));
        JDesktopPaneEnhanced.windowPlaceBelow(
                getControlPanelInstance("Preheaters"),
                getControlPanelInstance("Condensation"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Turbine Bypass"),
                getControlPanelInstance("Preheaters"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Generator"),
                getControlPanelInstance("Turbine Bypass"));
        JDesktopPaneEnhanced.windowPlaceBelow(
                alarmTable,
                getControlPanelInstance("Preheaters"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getMnemonicInstance("Preheaters"),
                getControlPanelInstance("Generator"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getMnemonicInstance("Turbine"),
                getControlPanelInstance("Turbine"));
        JDesktopPaneEnhanced.windowPlaceBelow(
                getMnemonicInstance("Condensation"),
                getMnemonicInstance("Turbine"));
        JDesktopPaneEnhanced.windowPlaceBelow(
                getDiagramInstance("Turbine: Expansion"),
                getMnemonicInstance("Preheaters"));

    }//GEN-LAST:event_jMenuItemTurbineOperatorActionPerformed

    private void jMenuItemDA1SteamActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemDA1SteamActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("DA 1 Steam")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("DA 1 Steam");
        DiagramPresets.daSteam(df.getFigure(), plotData, 1);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuItemDA1SteamActionPerformed

    private void jMenuItemDA2SteamActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemDA2SteamActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("DA 2 Steam")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("DA 2 Steam");
        DiagramPresets.daSteam(df.getFigure(), plotData, 2);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuItemDA2SteamActionPerformed

    private void jMenuItemDebugDiagramPreheatersActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemDebugDiagramPreheatersActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Preheaters Model Temperatures")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("Preheaters Model Temperatures");
        DiagramPresets.preheaterTemperaturesDebugging(df.getFigure(), plotData);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuItemDebugDiagramPreheatersActionPerformed

    private void jMenuItemDebugTurbineHPTempActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemDebugTurbineHPTempActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Turbine: HP Temperatures (Extended)")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("Turbine: HP Temperatures (Extended)");
        DiagramPresets.turbineHPTemperatures(df.getFigure(), plotData, true);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuItemDebugTurbineHPTempActionPerformed

    private void jMenuItemTurbineExpansionActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemTurbineExpansionActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Turbine: Expansion")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("Turbine: Expansion");
        DiagramPresets.turbineExpansion(df.getFigure(), plotData);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuItemTurbineExpansionActionPerformed

    private void jMenuItemTurbineLPTemperaturesActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemTurbineLPTemperaturesActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Turbine: LP Temperatures")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("Turbine: LP Temperatures");
        DiagramPresets.turbineLPTemperatures(df.getFigure(), plotData, false);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuItemTurbineLPTemperaturesActionPerformed

    private void jMenuItemHotwellDALevelsActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemHotwellDALevelsActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Hotwell and DA Levels")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("Hotwell and DA Levels");
        DiagramPresets.hotwellAndDaLevels(df.getFigure(), plotData);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuItemHotwellDALevelsActionPerformed

    private void jMenuItemPresetLevelControlActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemPresetLevelControlActionPerformed
        jMenuItemPresetNoneActionPerformed(null); // close all widgets

        jMenuItemFeedwaterActionPerformed(null);
        jMenuItemDeaeratorsActionPerformed(null);
        jMenuItemCondensationActionPerformed(null);

        jMenuItemMnemonicDeaeratorsActionPerformed(null);
        jMenuItemMnemonicFeedwaterActionPerformed(null);
        jMenuItemMnemonicTurbineActionPerformed(null);
        jMenuItemMnemonicCondensationActionPerformed(null);

        jMenuItemLoop1LevelControlActionPerformed(null);
        jMenuItemLoop2LevelControlActionPerformed(null);
        jMenuItemHotwellDALevelsActionPerformed(null);

        jMenuItemViewAlarmListActionPerformed(null);

        JDesktopPaneEnhanced.windowSetSize(alarmTable, 250, 300);
        JDesktopPaneEnhanced.windowSetSize(
                getDiagramInstance("Hotwell and DA Levels"), 520, 300);

        JDesktopPaneEnhanced.windowPlaceAtZero(
                getControlPanelInstance("Feedwater"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Deaerators"),
                getControlPanelInstance("Feedwater"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Condensation"),
                getControlPanelInstance("Deaerators"));

        JDesktopPaneEnhanced.windowPlaceBelow(alarmTable,
                getControlPanelInstance("Feedwater"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getDiagramInstance("Hotwell and DA Levels"),
                alarmTable);
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getMnemonicInstance("Deaerator"),
                getDiagramInstance("Hotwell and DA Levels"));

        JDesktopPaneEnhanced.windowPlaceBelow(
                getDiagramInstance("Loop 1 Level Control"),
                alarmTable);
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getDiagramInstance("Loop 2 Level Control"),
                getDiagramInstance("Loop 1 Level Control"));

        JDesktopPaneEnhanced.windowPlaceBelow(
                getMnemonicInstance("Feedwater Pumps"),
                getMnemonicInstance("Deaerator"));

        JDesktopPaneEnhanced.windowPlaceRightTo(
                getMnemonicInstance("Turbine"),
                getControlPanelInstance("Condensation"));
        JDesktopPaneEnhanced.windowPlaceBelow(
                getMnemonicInstance("Condensation"),
                getMnemonicInstance("Turbine"));
    }//GEN-LAST:event_jMenuItemPresetLevelControlActionPerformed

    private void jMenuItem2ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItem2ActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Drum Pressure")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("Drum Pressure");
        DiagramPresets.drumPressures(df.getFigure(), plotData);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuItem2ActionPerformed

    private void jMenuItemViewECCSActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemViewECCSActionPerformed
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals("Emergency Core Cooling System (ECCS)")) {
                pf.toFront();
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeControlPanel(new PanelEccs(), "Emergency Core Cooling System (ECCS)");
    }//GEN-LAST:event_jMenuItemViewECCSActionPerformed

    private void jRadioButtonMenuItemThemeChornobylMetalActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jRadioButtonMenuItemThemeChornobylMetalActionPerformed
        parentControlRoom.switchTheme(GuiThemeManager.CHORNOBYL_METAL);
    }//GEN-LAST:event_jRadioButtonMenuItemThemeChornobylMetalActionPerformed

    private void jRadioButtonMenuItemThemeChornobylMetalDarkActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jRadioButtonMenuItemThemeChornobylMetalDarkActionPerformed
        parentControlRoom.switchTheme(GuiThemeManager.CHORNOBYL_METAL_DARK);
    }//GEN-LAST:event_jRadioButtonMenuItemThemeChornobylMetalDarkActionPerformed

    private void jMenuItemStartServerActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemStartServerActionPerformed
        parentControlRoom.startServer();
    }//GEN-LAST:event_jMenuItemStartServerActionPerformed

    private void jMenuItemDebugTurbineLPTempActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemDebugTurbineLPTempActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Turbine: LP Temperatures (Extended)")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("Turbine: LP Temperatures (Extended)");
        DiagramPresets.turbineLPTemperatures(df.getFigure(), plotData, true);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuItemDebugTurbineLPTempActionPerformed

    private void jMenuItemDebugFuelTemperaturesActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemDebugFuelTemperaturesActionPerformed
        if (frameDebugTemperature == null) {
            frameDebugTemperature = new FrameDebugFuelTemperature();
            java.awt.EventQueue.invokeLater(() -> {
                frameDebugTemperature.setVisible(true);
            });
            frameDebugTemperature.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosing(java.awt.event.WindowEvent evt) {
                    frameDebugTemperature = null;
                }
            });
        }
    }//GEN-LAST:event_jMenuItemDebugFuelTemperaturesActionPerformed

    private void jMenuItemDebugThermalPowerActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemDebugThermalPowerActionPerformed
        if (frameDebugPower == null) {
            frameDebugPower = new FrameDebugFissionPower();
            java.awt.EventQueue.invokeLater(() -> {
                frameDebugPower.setVisible(true);
            });
            frameDebugPower.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosing(java.awt.event.WindowEvent evt) {
                    frameDebugPower = null;
                }
            });
        }
    }//GEN-LAST:event_jMenuItemDebugThermalPowerActionPerformed

    private void jMenuItemDebugSteamVoidingActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemDebugSteamVoidingActionPerformed
        if (frameDebugVoiding == null) {
            frameDebugVoiding = new FrameDebugVoiding();
            java.awt.EventQueue.invokeLater(() -> {
                frameDebugVoiding.setVisible(true);
            });
            frameDebugVoiding.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosing(java.awt.event.WindowEvent evt) {
                    frameDebugVoiding = null;
                }
            });
        }
    }//GEN-LAST:event_jMenuItemDebugSteamVoidingActionPerformed

    private void jMenuItemDebugFlowActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemDebugFlowActionPerformed
        if (frameDebugFlow == null) {
            frameDebugFlow = new FrameDebugFlow();
            java.awt.EventQueue.invokeLater(() -> {
                frameDebugFlow.setVisible(true);
            });
            frameDebugFlow.addWindowListener(new java.awt.event.WindowAdapter() {
                @Override
                public void windowClosing(java.awt.event.WindowEvent evt) {
                    frameDebugFlow = null;
                }
            });
        }
    }//GEN-LAST:event_jMenuItemDebugFlowActionPerformed

    private void jMenuItemDebugReactivityActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemDebugReactivityActionPerformed
        // Check if there is already an active frame using the desired class
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals("Reactor Reactivity Components")) {
                return;
            }
        }
        // if not, generate a new diagram and make it known.
        InternalFrameDiagram df = new InternalFrameDiagram();
        df.setTitle("Reactor Reactivity Components");
        DiagramPresets.coreReactivityComponents(df.getFigure(), plotData);
        initializeDiagram(df);
    }//GEN-LAST:event_jMenuItemDebugReactivityActionPerformed

    private void jMenuItemShowCoreInfoActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemShowCoreInfoActionPerformed
        if (simulationCoreInfo != null) {
            simulationCoreInfo.toFront();
            return;
        }
        simulationCoreInfo = new SimulationCoreInfo();
        simulationCoreInfo.addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent evt) {
                simulationCoreInfo = null;
            }
        });
        simulationCoreInfo.setVisible(true);
    }//GEN-LAST:event_jMenuItemShowCoreInfoActionPerformed

    private void jMenuWordsActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuWordsActionPerformed
        AuthorDialog dialog = new AuthorDialog(new javax.swing.JFrame(), true);
        dialog.setVisible(true);
    }//GEN-LAST:event_jMenuWordsActionPerformed

    private void jMenuItemPressureSetpointActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemPressureSetpointActionPerformed
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals("Pressure Setpoint")) {
                pf.toFront();
                return;
            }
        }
        // if theres no active frame, generate it and make it known here.
        initializeControlPanel(new PanelPressureSetpoint(), "Pressure Setpoint");
    }//GEN-LAST:event_jMenuItemPressureSetpointActionPerformed

    private void jMenuItemRepairActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemRepairActionPerformed
        controller.userAction(new ActionCommand("RepairAllChannels", null));
    }//GEN-LAST:event_jMenuItemRepairActionPerformed

    private void jMenuItemManualEccsFeeds3ActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemManualEccsFeeds3ActionPerformed
        // ThermalLayout and the post explosion model both receive this action
        // and open the valves ECCS13#FeedValve and ECCS23#FeedValve after a
        // delay. It differs from the actions of the ECCS panel because those
        // have no effect after the explosion.
        controller.userAction(new ActionCommand(
                "ECCS#ManuallyOpenFeeds3", true));
    }//GEN-LAST:event_jMenuItemManualEccsFeeds3ActionPerformed

    /**
     * Opens and arranges the windows which are needed to control the drum
     * pressure during startup. The drum pressure and the startup pressure
     * setpoint diagrams are placed in the top left corner next to the panels of
     * the pressure setpoint, the turbine bypass and the deaerators, while the
     * feedwater, coolant and auxiliary condensation panels are placed below
     * them. Both loop mnemonics fill the right side so that the drum states are
     * visible next to the controls.
     * <p>
     * LLM code generated with Claude Opus 5.5
     */
    private void jMenuItemPresetPressureControlActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemPresetPressureControlActionPerformed
        jMenuItemPresetNoneActionPerformed(null); // close all

        jMenuItem2ActionPerformed(null); // Drum Pressure diagram
        jMenuItemStartupPressureSetpointActionPerformed(null);

        jMenuItemPressureSetpointActionPerformed(null);
        jMenuItemTurbineBypassActionPerformed(null);
        jMenuItemDeaeratorsActionPerformed(null);
        jMenuItemFeedwaterActionPerformed(null);
        jMenuItemAuxCondActionPerformed(null);
        jMenuItemCoolantActionPerformed(null);

        jMenuItemMnemonicLoop1ActionPerformed(null);
        jMenuItemMnemonicLoop2ActionPerformed(null);
        jMenuItemMnemonicAuxCondenserActionPerformed(null);

        // 1st row: diagrams, setpoint and deaerators, then both loops
        JDesktopPaneEnhanced.windowPlaceAtZero(
                getDiagramInstance("Drum Pressure"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getDiagramInstance("Startup Pressure Setpoint"),
                getDiagramInstance("Drum Pressure"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Pressure Setpoint"),
                getDiagramInstance("Startup Pressure Setpoint"));
        JDesktopPaneEnhanced.windowPlaceBelow(
                getControlPanelInstance("Turbine Bypass"),
                getControlPanelInstance("Pressure Setpoint"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Deaerators"),
                getControlPanelInstance("Pressure Setpoint"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getMnemonicInstance("Loop 1"),
                getControlPanelInstance("Deaerators"));
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getMnemonicInstance("Loop 2"),
                getMnemonicInstance("Loop 1"));

        // Left column below the drum pressure diagram:
        JDesktopPaneEnhanced.windowPlaceBelow(
                getControlPanelInstance("Feedwater"),
                getDiagramInstance("Drum Pressure"));
        JDesktopPaneEnhanced.windowPlaceBelow(
                getControlPanelInstance("Coolant"),
                getControlPanelInstance("Feedwater"));

        // Auxiliary condensation panel and its mnemonic next to feedwater:
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getControlPanelInstance("Aux. Condensation"),
                getControlPanelInstance("Feedwater"));
        JDesktopPaneEnhanced.windowPlaceBelow(
                getMnemonicInstance("Aux Condenser"),
                getControlPanelInstance("Aux. Condensation"));
    }//GEN-LAST:event_jMenuItemPresetPressureControlActionPerformed

    private void jMenuItemPresetECCSActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemPresetECCSActionPerformed
        jMenuItemPresetNoneActionPerformed(null); // close all

        jMenuItemViewECCSActionPerformed(null);
        jMenuItemMnemonicEccsActionPerformed(null);

        JDesktopPaneEnhanced.windowPlaceAtZero(
                getControlPanelInstance("Emergency Core Cooling System (ECCS)"));
        
        JDesktopPaneEnhanced.windowPlaceRightTo(
                getMnemonicInstance("ECCS"),
                getControlPanelInstance("Emergency Core Cooling System (ECCS)")
        );
    }//GEN-LAST:event_jMenuItemPresetECCSActionPerformed

    private void jMenuItemChartHotwellLevelActionPerformed(java.awt.event.ActionEvent evt) {//GEN-FIRST:event_jMenuItemChartHotwellLevelActionPerformed
        openChart("Hotwell Level", ChartPresets::hotwellLevel);
    }//GEN-LAST:event_jMenuItemChartHotwellLevelActionPerformed

    /**
     * Makes some initializations to the mnemonic frame object and add it to the
     * list to have a reference to the created instance.
     *
     * @param object JFrame object that implements UpdateReceiver, this is
     * usually the new FrameMnemoicWhatever()
     */
    private void initializeMnemonic(javax.swing.JPanel object, String title) {
        // Generate a new JInteralFrame object (that will be the frame inside 
        // the desktop pane)
        InternalFrameMnemonic cpf = new InternalFrameMnemonic();
        // add the mnemonics panel and pass the title
        cpf.initPanel(object, title);
        cpf.setVisible(true);
        jDesktopPane1.add(cpf);

        cpf.addInternalFrameListener(new InternalFrameAdapter() {
            @Override
            public void internalFrameClosed(InternalFrameEvent e) {
                mnemonics.remove(cpf);
            }
        });

        // Put it to front:
        try {
            cpf.setSelected(true);
        } catch (PropertyVetoException ex) {
            // ignore
        }
        cpf.toFront();
        // Add the frame to the list of active internal frames so the panel
        // frame will receive updates
        mnemonics.add(cpf);
        controller.fireLastPropertyChangesTo((UpdateReceiver) object);
    }

    /**
     * Makes some initializations to an additional control panel frame object
     * (makes the controller instance known) and add it to the list to have a
     * reference to the created instance.
     *
     * @param object An instance that is the panel
     */
    private void initializeControlPanel(AbstractPanelWidget panel,
            String title) {
        // Generate a new JInteralFrame object (that will be the frame inside 
        // the desktop pane)
        InternalFramePanel cpf = new InternalFramePanel();
        // Give the generated Panel object to that frame and make it initialize 
        // itself
        cpf.initPanel(panel, title, controller);
        cpf.setVisible(true);
        jDesktopPane1.add(cpf);
        // The frame will automatically adjust its size due to its layout.

        // Remove it from the list of windows when closing:
        cpf.addInternalFrameListener(new InternalFrameAdapter() {
            @Override
            public void internalFrameClosed(InternalFrameEvent e) {
                panels.remove(cpf);
            }
        }
        );

        // Put it to front:
        try {
            cpf.setSelected(true);
        } catch (PropertyVetoException ex) {
            // ignore
        }
        cpf.toFront();
        // Add the frame to the list of active internal frames so the panel
        // frame will receive updates
        panels.add(cpf);
        controller.fireLastPropertyChangesTo(panel);
    }

    /**
     * Makes some initializations to the diagram frame object and add it to the
     * list to have a reference to the created instance.
     *
     * @param object JInternalFrame object
     */
    private void initializeDiagram(InternalFrameDiagram cpf) {
        // The diagram is configured completely at this point, so that all of
        // its axes exist and can get the colors of the GUI theme.
        cpf.applyGuiTheme();
        cpf.setVisible(true);
        jDesktopPane1.add(cpf);

        cpf.addInternalFrameListener(new InternalFrameAdapter() {
            @Override
            public void internalFrameClosed(InternalFrameEvent e) {
                diagrams.remove(cpf);
            }
        });

        // Put it to front:
        try {
            cpf.setSelected(true);
        } catch (PropertyVetoException ex) {
            // ignore
        }
        cpf.toFront();
        // Add the frame to the list of active internal frames so the panel
        // frame will receive updates
        diagrams.add(cpf);
    }

    /**
     * Opens a chart in a new internal frame, or brings the frame to the front
     * if the chart is already open. The frame is added to the list of charts,
     * so that it receives updates until it is closed.
     * <p>
     * LLM code generated with Claude Opus 5.6
     *
     * @param title title of the frame, which also identifies the chart
     * @param preset method of ChartPresets that configures the figure
     */
    private void openChart(String title,
            BiConsumer<FigureJPane, ValueHandler> preset) {
        for (InternalFrameChart cf : charts) {
            if (cf.getTitle().equals(title)) {
                cf.toFront();
                return;
            }
        }
        InternalFrameChart cf = new InternalFrameChart();
        cf.setTitle(title);
        preset.accept(cf.getFigure(), plotData);
        // All axes exist after the preset was applied, so that they can get
        // the colors of the GUI theme.
        cf.applyGuiTheme();
        cf.setVisible(true);
        jDesktopPane1.add(cf);

        cf.addInternalFrameListener(new InternalFrameAdapter() {
            @Override
            public void internalFrameClosed(InternalFrameEvent e) {
                charts.remove(cf);
            }
        });

        try {
            cf.setSelected(true);
        } catch (PropertyVetoException ex) {
            // ignore
        }
        cf.toFront();
        charts.add(cf);
    }

    private InternalFramePanel getControlPanelInstance(String designator) {
        for (InternalFramePanel pf : panels) {
            if (pf.getPanelName().equals(designator)) {
                return pf;
            }
        }
        return null;
    }

    private InternalFrameMnemonic getMnemonicInstance(String designator) {
        for (InternalFrameMnemonic mf : mnemonics) {
            if (mf.getPanelName().equals(designator)) {
                return mf;
            }
        }
        return null;
    }

    private InternalFrameDiagram getDiagramInstance(String designator) {
        for (InternalFrameDiagram df : diagrams) {
            if (df.getTitle().equals(designator)) {
                return df;
            }
        }
        return null;
    }


    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.ButtonGroup buttonGroupTheme;
    private com.hartrusion.swing.JDesktopPaneEnhanced jDesktopPane1;
    private javax.swing.JMenuItem jMenuAbout;
    private javax.swing.JMenuBar jMenuBar1;
    private javax.swing.JMenu jMenuCharts;
    private javax.swing.JMenu jMenuControls;
    private javax.swing.JMenu jMenuDiagrams;
    private javax.swing.JMenuItem jMenuDrumSeparators;
    private javax.swing.JMenu jMenuFile;
    private javax.swing.JMenuItem jMenuGlobalControl;
    private javax.swing.JMenu jMenuHelp;
    private javax.swing.JMenuItem jMenuItem2;
    private javax.swing.JMenuItem jMenuItemAuxCond;
    private javax.swing.JMenuItem jMenuItemBlowdown;
    private javax.swing.JMenuItem jMenuItemChartHotwellLevel;
    private javax.swing.JMenuItem jMenuItemCondensation;
    private javax.swing.JMenuItem jMenuItemCoolant;
    private javax.swing.JMenuItem jMenuItemCoreControl;
    private javax.swing.JMenuItem jMenuItemDA1Steam;
    private javax.swing.JMenuItem jMenuItemDA2Steam;
    private javax.swing.JMenuItem jMenuItemDeaerators;
    private javax.swing.JMenuItem jMenuItemDebugDiagramPreheaters;
    private javax.swing.JMenuItem jMenuItemDebugFlow;
    private javax.swing.JMenuItem jMenuItemDebugFuelTemperatures;
    private javax.swing.JMenuItem jMenuItemDebugReactivity;
    private javax.swing.JMenuItem jMenuItemDebugSteamVoiding;
    private javax.swing.JMenuItem jMenuItemDebugThermalPower;
    private javax.swing.JMenuItem jMenuItemDebugTurbineHPTemp;
    private javax.swing.JMenuItem jMenuItemDebugTurbineLPTemp;
    private javax.swing.JMenuItem jMenuItemEnableOperator;
    private javax.swing.JMenuItem jMenuItemExit;
    private javax.swing.JMenuItem jMenuItemFeedwater;
    private javax.swing.JMenuItem jMenuItemGenerator;
    private javax.swing.JMenuItem jMenuItemHotwellDALevels;
    private javax.swing.JMenuItem jMenuItemLoop1LevelControl;
    private javax.swing.JMenuItem jMenuItemLoop2LevelControl;
    private javax.swing.JMenuItem jMenuItemManualEccsFeeds3;
    private javax.swing.JMenuItem jMenuItemMnemonicAuxCondenser;
    private javax.swing.JMenuItem jMenuItemMnemonicBlowdown;
    private javax.swing.JMenuItem jMenuItemMnemonicCondensation;
    private javax.swing.JMenuItem jMenuItemMnemonicCoolant;
    private javax.swing.JMenuItem jMenuItemMnemonicDeaerators;
    private javax.swing.JMenuItem jMenuItemMnemonicEccs;
    private javax.swing.JMenuItem jMenuItemMnemonicFeedwater;
    private javax.swing.JMenuItem jMenuItemMnemonicLoop1;
    private javax.swing.JMenuItem jMenuItemMnemonicLoop2;
    private javax.swing.JMenuItem jMenuItemMnemonicPolishing;
    private javax.swing.JMenuItem jMenuItemMnemonicPreheaters;
    private javax.swing.JMenuItem jMenuItemMnemonicTurbine;
    private javax.swing.JMenuItem jMenuItemNewPanel;
    private javax.swing.JMenuItem jMenuItemOpenSuctionValves;
    private javax.swing.JMenuItem jMenuItemPRV1;
    private javax.swing.JMenuItem jMenuItemPRV2;
    private javax.swing.JMenuItem jMenuItemPause;
    private javax.swing.JMenuItem jMenuItemPolishing;
    private javax.swing.JMenuItem jMenuItemPreheaters;
    private javax.swing.JMenuItem jMenuItemPresetECCS;
    private javax.swing.JMenuItem jMenuItemPresetFull;
    private javax.swing.JMenuItem jMenuItemPresetLevelControl;
    private javax.swing.JMenuItem jMenuItemPresetMPC;
    private javax.swing.JMenuItem jMenuItemPresetMnemonics;
    private javax.swing.JMenuItem jMenuItemPresetNone;
    private javax.swing.JMenuItem jMenuItemPresetPressureControl;
    private javax.swing.JMenuItem jMenuItemPresetReactorOperator;
    private javax.swing.JMenuItem jMenuItemPressureSetpoint;
    private javax.swing.JMenuItem jMenuItemReactorProtection;
    private javax.swing.JMenuItem jMenuItemRecirculation;
    private javax.swing.JMenuItem jMenuItemRepair;
    private javax.swing.JMenuItem jMenuItemSetTestPower;
    private javax.swing.JMenuItem jMenuItemShowCoreInfo;
    private javax.swing.JMenuItem jMenuItemStartServer;
    private javax.swing.JMenuItem jMenuItemStartupPressureSetpoint;
    private javax.swing.JMenuItem jMenuItemTestRupture;
    private javax.swing.JMenuItem jMenuItemTriggerDisaster;
    private javax.swing.JMenuItem jMenuItemTurbine;
    private javax.swing.JMenuItem jMenuItemTurbineBypass;
    private javax.swing.JMenuItem jMenuItemTurbineExpansion;
    private javax.swing.JMenuItem jMenuItemTurbineHPTemperatures;
    private javax.swing.JMenuItem jMenuItemTurbineHelp;
    private javax.swing.JMenuItem jMenuItemTurbineLPTemperatures;
    private javax.swing.JMenuItem jMenuItemTurbineOperator;
    private javax.swing.JMenuItem jMenuItemTurbineProtection;
    private javax.swing.JMenuItem jMenuItemTurbineReheaterDiag;
    private javax.swing.JMenuItem jMenuItemViewAlarmList;
    private javax.swing.JMenuItem jMenuItemViewCore1;
    private javax.swing.JMenuItem jMenuItemViewCore2;
    private javax.swing.JMenuItem jMenuItemViewECCS;
    private javax.swing.JMenuItem jMenuItemViewRodPositions;
    private javax.swing.JMenuItem jMenuLoad;
    private javax.swing.JMenu jMenuMnemonics;
    private javax.swing.JMenuItem jMenuNeutronFlux;
    private javax.swing.JMenu jMenuPresets;
    private javax.swing.JMenuItem jMenuSave;
    private javax.swing.JMenu jMenuSecret;
    private javax.swing.JMenu jMenuTheme;
    private javax.swing.JMenu jMenuView;
    private javax.swing.JMenuItem jMenuWords;
    private javax.swing.JRadioButtonMenuItem jRadioButtonMenuItemThemeChornobylMetal;
    private javax.swing.JRadioButtonMenuItem jRadioButtonMenuItemThemeChornobylMetalDark;
    private javax.swing.JScrollPane jScrollPane1;
    private javax.swing.JPopupMenu.Separator jSeparator1;
    private javax.swing.JPopupMenu.Separator jSeparator10;
    private javax.swing.JPopupMenu.Separator jSeparator11;
    private javax.swing.JPopupMenu.Separator jSeparator13;
    private javax.swing.JPopupMenu.Separator jSeparator14;
    private javax.swing.JPopupMenu.Separator jSeparator15;
    private javax.swing.JPopupMenu.Separator jSeparator2;
    private javax.swing.JPopupMenu.Separator jSeparator3;
    private javax.swing.JSeparator jSeparator4;
    private javax.swing.JPopupMenu.Separator jSeparator5;
    private javax.swing.JPopupMenu.Separator jSeparator6;
    private javax.swing.JPopupMenu.Separator jSeparator7;
    private javax.swing.JPopupMenu.Separator jSeparator8;
    private javax.swing.JPopupMenu.Separator jSeparator9;
    private javax.swing.JTextField jTextField1;
    // End of variables declaration//GEN-END:variables

    @Override
    public void registerController(ViewerController controller) {
        this.controller = controller;
    }

    public void setParent(ControlPanelManager parent) {
        parentControlRoom = parent;
        // Todo: maybe there's a better way of organizing this.
        this.alarmList = parentControlRoom.getAlarmList();
    }

    public void openReactorControlPanel() {
        // To discuss - to be able to open one panel for the first opened frame
        jMenuItemCoreControlActionPerformed(null);
    }

    /**
     * Modifies the instance to make it fit to be a client (disables some things
     * that are not available on clients)
     */
    public void setAsClient() {
        jMenuLoad.setEnabled(false);
        jMenuSave.setEnabled(false);
        jMenuItemStartServer.setEnabled(false);
        jMenuItemExit.setText("Exit (Disconnect)");
        setTitle("RBMK Simulator (Client)");
    }

    @Override
    public void updateComponent(PropertyChangeEvent evt) {
        for (InternalFramePanel pf : panels) {
            pf.updateComponent(evt);
        }
        for (InternalFrameMnemonic mf : mnemonics) {
            mf.updateComponent(evt);
        }
        if (coreActivity1 != null) {
            coreActivity1.updateComponent(evt);
        }
        if (coreActivity2 != null) {
            coreActivity2.updateComponent(evt);
        }
        if (rodPositions != null) {
            rodPositions.updateComponent(evt);
        }
    }

    @Override
    public void updateComponent(String propertyName, Object newValue) {
        if (propertyName.equals("OutputSnapshot")) {
            if (plotData == null) {
                plotData = new ValueHandler();
            }

            plotData.processSnapshot((com.hartrusion.values.ValueSnapshot) newValue);
            plotData.fireAllToMvcView(this);

            updatePlots();

            // use this event to update the alarm list also.
            if (alarmTable != null) {
                alarmTable.setAlarms(alarmList);
            }
            AlarmSound.update(alarmList);
            return;
        }

        if (coreActivity1 != null) {
            coreActivity1.updateComponent(propertyName, newValue);
        }
        if (coreActivity2 != null) {
            coreActivity2.updateComponent(propertyName, newValue);
        }

        for (InternalFramePanel pf : panels) {
            pf.updateComponent(propertyName, newValue);
        }
        for (InternalFrameMnemonic mf : mnemonics) {
            mf.updateComponent(propertyName, newValue);
        }

        if (propertyName.equals("Explosion")) {
            // Silence alarms, the lights are off and so are the alarms.
            AlarmSound.setSoundEnabled(false);
            // The explosion ends the game, so its state cannot be saved.
            jMenuSave.setEnabled(false);
            // Show a simple popup and leave everything else to imagination.
            JOptionPane pane = new JOptionPane(
                    "Out of nowhere, you hear a terrifying, shattering "
                    + "explosion.\n"
                    + "It feels like the shockwave is all around you and "
                    + "you're inside of it.\n"
                    + "Three seconds later, you witness a second, more "
                    + "powerful explosion.\n"
                    + "Dust comes out of the air ducts and the air smells "
                    + "strange.",
                    JOptionPane.ERROR_MESSAGE);
            JDialog dialog = pane.createDialog(this, "What just happened?");
            dialog.setModal(false);
            dialog.setDefaultCloseOperation(JDialog.DISPOSE_ON_CLOSE);
            dialog.setVisible(true);
        }

        if (propertyName.equals("PostExplosionModelEnded")) {
            // A save game was loaded after the explosion. Saving stays
            // disabled on clients, which are recognized by their disabled
            // load menu item.
            AlarmSound.setSoundEnabled(true);
            jMenuSave.setEnabled(jMenuLoad.isEnabled());
        }
    }

    @Override
    public void updateComponent(String propertyName, double newValue) {
        for (InternalFramePanel pf : panels) {
            pf.updateComponent(propertyName, newValue);
        }
        for (InternalFrameMnemonic mf : mnemonics) {
            mf.updateComponent(propertyName, newValue);
        }
        if (rodPositions != null) {
            rodPositions.updateComponent(propertyName, newValue);
        }
        if (coreActivity1 != null) {
            coreActivity1.updateComponent(propertyName, newValue);
        }
        if (coreActivity2 != null) {
            coreActivity2.updateComponent(propertyName, newValue);
        }
        if (frameDebugTemperature != null) {
            frameDebugTemperature.updateComponent(propertyName, newValue);
        }
        if (frameDebugPower != null) {
            frameDebugPower.updateComponent(propertyName, newValue);
        }
        if (frameDebugVoiding != null) {
            frameDebugVoiding.updateComponent(propertyName, newValue);
        }
        if (frameDebugFlow != null) {
            frameDebugFlow.updateComponent(propertyName, newValue);
        }
    }

    @Override
    public void updateComponent(String propertyName, boolean newValue) {
        for (InternalFramePanel pf : panels) {
            pf.updateComponent(propertyName, newValue);
        }
        for (InternalFrameMnemonic mf : mnemonics) {
            mf.updateComponent(propertyName, newValue);
        }
    }

    @Override
    public void userAction(ActionCommand evt) {
        controller.userAction(evt);
    }
}
