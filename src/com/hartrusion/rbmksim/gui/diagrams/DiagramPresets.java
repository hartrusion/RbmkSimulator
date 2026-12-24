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
package com.hartrusion.rbmksim.gui.diagrams;

import com.hartrusion.plot.AbstractAxes;
import com.hartrusion.plot.FigureJPane;
import com.hartrusion.plot.Legend;
import com.hartrusion.plot.Line;
import com.hartrusion.plot.MYAxes;
import com.hartrusion.plot.Placement;
import com.hartrusion.plot.SubPlot;
import com.hartrusion.plot.YYAxes;
import com.hartrusion.rbmksim.gui.GuiThemeManager;
import com.hartrusion.values.ValueHandler;
import java.awt.Color;

/**
 * Collection of methods to configure preset diagrams. A FigureJPane object can
 * be passed to each of the static methods here and gets configured by adding
 * lines, axes limits, descriptions and so on.
 * <p>
 * This allows the Figure to be implemented either in separate windows or in
 * embedded JInternalFrame objects.
 * <p>
 * Lines that shall be drawn in the foreground color of the diagram, which is
 * black on the white axes of the light GUI theme, get their color from
 * getForegroundLineColor(), so that they stay visible on the black axes of the
 * dark GUI theme.
 *
 * @author Viktor Alexander Hartung
 */
public class DiagramPresets {

    /**
     * Returns the color for lines that are drawn in the foreground color of
     * the diagram, such as setpoint lines. It is the axis ruler color of the
     * jmplot theme that matches the active GUI theme, which is black for the
     * light theme and the light gray of the rulers for the dark theme. The
     * GUI theme can be read when the preset is configured, because all
     * diagrams are created again when the GUI theme is switched.
     * <p>
     * LLM code generated with Claude Opus 5.5
     *
     * @return Color for foreground lines
     */
    private static Color getForegroundLineColor() {
        boolean darkTheme = GuiThemeManager.getActiveTheme()
                .getChornobylMetalTheme().isDarkTheme();
        if (darkTheme) {
            return AbstractAxes.THEME_DARK_AXIS_RULER_COLOR;
        }
        return AbstractAxes.THEME_LIGHT_AXIS_RULER_COLOR;
    }

    public static void drums(FigureJPane figure, ValueHandler plotData) {
        figure.setYRulers(0);
        figure.setSubplotLayout(new int[]{2, 2});
        figure.setSubplotPosition(new float[]{0.19f, 0.12f, 0.75f, 0.8f});

        figure.getSubPlot().getAxes(1).ylabel("Temperature (°C)");
        figure.getSubPlot().getAxes(2).ylabel("Pressure (bar)");
        figure.getSubPlot().getAxes(3).ylabel("Level (cm)");
        figure.getSubPlot().getAxes(4).ylabel("Feed Flow (kg/s)");

        Line l;
        SubPlot subPlot = figure.getSubPlot();

        subPlot.getAxes(1).setHold(true);
        l = new Line();
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Loop1#DrumTemperature", 5));
        subPlot.getAxes(1).addLine(l);
        l = new Line();
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Loop2#DrumTemperature", 5));
        subPlot.getAxes(1).addLine(l);
        subPlot.getAxes(1).ylabel("Temperature (°C)");
        subPlot.getAxes(1).yLim(50, 300);
        subPlot.getAxes(1).autoX();

        subPlot.getAxes(2).setHold(true);
        l = new Line();
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Loop1#DrumPressure", 5));
        subPlot.getAxes(2).addLine(l);
        l = new Line();
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Loop2#DrumPressure", 5));
        subPlot.getAxes(2).addLine(l);
        subPlot.getAxes(2).ylabel("Pressure (bar)");
        subPlot.getAxes(2).yLim(0, 80);
        subPlot.getAxes(2).autoX();

        subPlot.getAxes(3).setHold(true);
        l = new Line();
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Loop1#DrumLevel", 5));
        subPlot.getAxes(3).addLine(l);
        l = new Line();
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Loop2#DrumLevel", 5));
        subPlot.getAxes(3).addLine(l);
        subPlot.getAxes(3).ylabel("Level (cm)");
        subPlot.getAxes(3).yLim(-20, 20);
        subPlot.getAxes(3).autoX();

        subPlot.getAxes(4).setHold(true);
        l = new Line();
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Feedwater1#Flow", 5));
        subPlot.getAxes(4).addLine(l);
        l = new Line();
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Feedwater2#Flow", 5));
        subPlot.getAxes(4).addLine(l);
        subPlot.getAxes(4).ylabel("Feed flow (kg/s)");
        subPlot.getAxes(4).yLim(0, 1600);
        subPlot.getAxes(4).autoX();
    }

    public static void globalControl(FigureJPane figure, ValueHandler plotData) {
        figure.setYRulers(2);

        YYAxes ax = (YYAxes) figure.getLastAxes();
        Legend le = new Legend();
        ax.setHold(true);
        Line l;

        l = new Line();
        l.setLabel("Target Flux");
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Reactor#TargetNeutronFlux", 1));
        l.setLineColor(Color.GRAY);
        ax.addLine(1, l);
        le.addLine(l);

        l = new Line();
        l.setLabel("Active Setpoint");
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Reactor#SetpointNeutronFlux", 1));
        l.setLineColor(getForegroundLineColor());
        ax.addLine(1, l);
        le.addLine(l);

        l = new Line();
        l.setLabel("Neutron Flux");
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Reactor#NeutronFlux", 1));
        l.setLineColor(Color.BLUE);
        ax.addLine(1, l);
        le.addLine(l);

        l = new Line();
        l.setLabel("Avg. Auto Rod Pos. (Y2)");
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("GlobalControl#AvgActiveAutoRodsPos", 1));
        ax.addLine(2, l);
        le.addLine(l);

        ax.yLim(1, 0, 100F);
        ax.yLim(2, 0, 7.3F);

        ax.autoX();

        ax.ylabel(1, "Neutron Flux (%)");
        ax.ylabel(2, "Avg. Auto Rods Position (m)");

        figure.addLegend(le);
        le.setLocationInsideAxes(ax);
        le.setPlacement(Placement.South);
    }

    public static void neutronFlux(FigureJPane figure, ValueHandler plotData) {
        figure.setYRulers(4);

        MYAxes ax = (MYAxes) figure.getLastAxes();
        ax.setHold(true);
        Line l;
        l = new Line();
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Reactor#NeutronFlux", 1));
        ax.addLine(1, l);
        l = new Line();
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Reactor#NeutronFluxLog", 1));
        ax.addLine(2, l);
        l = new Line();
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Reactor#NeutronRate", 1));
        ax.addLine(3, l);
        l = new Line();
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Reactor#Reactivity", 1));
        ax.addLine(4, l);
        l = new Line();

        ax.yLim(1, 0, 100);
        ax.yLim(2, -6, -1);
        ax.yLim(3, -5, 5);
        ax.yLim(4, -0.005F, 0.005F);

        ax.autoX();

        ax.ylabel(1, "Neutron Flux (%)");
        ax.ylabel(2, "Neutron Flux Log");
        ax.ylabel(3, "Neutron Rate (10%/s)");
        ax.ylabel(4, "Reactivity");
    }

    public static void loopLevelControl(FigureJPane figure, ValueHandler plotData, int loop) {
        figure.setYRulers(2);

        YYAxes ax = (YYAxes) figure.getLastAxes();
        Legend le = new Legend();
        ax.setHold(true);
        Line l;
        l = new Line();
        le.addLine(l);
        l.setLabel("Drum Level");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Loop" + loop + "#DrumLevel", 5));
        ax.addLine(1, l);
        l = new Line();
        le.addLine(l);
        l.setLabel("Setpoint");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Loop" + loop + "#DrumLevelSetpoint", 5));
        l.setLineColor(getForegroundLineColor());
        ax.addLine(1, l);
        l = new Line();
        le.addLine(l);
        l.setLabel("Startup Valve");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Feedwater" + loop + "#FlowRegulationValve1", 5));
        l.setLineColor(new Color(0, 192, 0));
        ax.addLine(2, l);
        l = new Line();
        le.addLine(l);
        l.setLabel("Main 1");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Feedwater" + loop + "#FlowRegulationValve2", 5));
        l.setLineColor(new Color(0, 128, 0));
        ax.addLine(2, l);
        l = new Line();
        le.addLine(l);
        l.setLabel("Main 2");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Feedwater" + loop + "#FlowRegulationValve3", 5));
        l.setLineColor(new Color(0, 64, 0));
        ax.addLine(2, l);

        ax.yLim(1, -20, 20);
        ax.yLim(2, 0, 100);

        ax.autoX();

        figure.addLegend(le);
        le.setLocationInsideAxes(ax);
        le.setPlacement(Placement.South);

        ax.ylabel(1, "Drum Level and Setpoint (cm)");
        ax.ylabel(2, "Flow Valve Positions (%)");
    }

    public static void debugTurbineWarmup(FigureJPane figure, ValueHandler plotData) {
        AbstractAxes ax = figure.getLastAxes();
        Legend le = new Legend();
        ax.setHold(true);
        Line l;
        l = new Line();
        l.setLabel("HP In");
        l.setDataSource(plotData.getTime60(2),
                plotData.getParameterDoubleSeries("Turbine#DebugHPInTemp", 2));
        ax.addLine(l);
        le.addLine(l);
        l = new Line();
        l.setLabel("HP Out");
        l.setDataSource(plotData.getTime60(2),
                plotData.getParameterDoubleSeries("Turbine#DebugHPOutTemp", 2));
        ax.addLine(l);
        le.addLine(l);
        l = new Line();
        l.setLabel("LP In");
        l.setDataSource(plotData.getTime60(2),
                plotData.getParameterDoubleSeries("Turbine#DebugLPInTemp", 2));
        ax.addLine(l);
        le.addLine(l);

        ax.yLim(0, 300);
        ax.autoX();

        ax.ylabel("Temperature (°C)");

        figure.addLegend(le);
        le.setLocationInsideAxes(ax);
        le.setPlacement(Placement.South);
    }

    public static void turbineHPTemperatures(FigureJPane figure, ValueHandler plotData, boolean debug) {
        AbstractAxes ax = figure.getLastAxes();
        Legend le = new Legend();
        ax.setHold(true);
        Line l;

        l = new Line();
        l.setLabel("Stator In");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Turbine#TemperatureHpStatorIn", 5));
        ax.addLine(l);
        le.addLine(l);

        l = new Line();
        l.setLabel("Rotor In");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Turbine#TemperatureHpRotorIn", 5));
        ax.addLine(l);
        le.addLine(l);

        l = new Line();
        l.setLabel("Stator Out");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Turbine#TemperatureHpStatorOut", 5));
        ax.addLine(l);
        le.addLine(l);

        l = new Line();
        l.setLabel("Rotor Out");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Turbine#TemperatureHpRotorOut", 5));
        ax.addLine(l);
        le.addLine(l);
        
        // Debugging data
        if (debug) {
            l = new Line();
            l.setLabel("Steam Temp In (Debug)");
            l.setDataSource(plotData.getTime60(5),
                    plotData.getParameterDoubleSeries("Turbine#DebugHPInTemp", 5));
            ax.addLine(l);
            le.addLine(l);
            l = new Line();
            l.setLabel("Steam Temp Out (Debug)");
            l.setDataSource(plotData.getTime60(5),
                    plotData.getParameterDoubleSeries("Turbine#DebugHPOutTemp", 5));
            ax.addLine(l);
            le.addLine(l);
        }

        ax.yLim(0, 300);
        ax.autoX();

        ax.ylabel("Temperature (°C)");

        figure.addLegend(le);
        le.setLocationInsideAxes(ax);
        le.setPlacement(Placement.South);
    }
    
    public static void turbineLPTemperatures(FigureJPane figure, ValueHandler plotData, boolean debug) {
        AbstractAxes ax = figure.getLastAxes();
        Legend le = new Legend();
        ax.setHold(true);
        Line l;

        l = new Line();
        l.setLabel("Stator In");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Turbine#TemperatureLpStatorIn", 5));
        ax.addLine(l);
        le.addLine(l);

        l = new Line();
        l.setLabel("Rotor In");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Turbine#TemperatureLpRotorIn", 5));
        ax.addLine(l);
        le.addLine(l);

        l = new Line();
        l.setLabel("Stator Out");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Turbine#TemperatureLpStatorOut", 5));
        ax.addLine(l);
        le.addLine(l);

        l = new Line();
        l.setLabel("Rotor Out");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Turbine#TemperatureLpRotorOut", 5));
        ax.addLine(l);
        le.addLine(l);
        
        // Debugging data
        if (debug) {
            l = new Line();
            l.setLabel("Steam Temp In (Debug)");
            l.setDataSource(plotData.getTime60(5),
                    plotData.getParameterDoubleSeries("Turbine#DebugLPInTemp", 5));
            ax.addLine(l);
            le.addLine(l);
//            l = new Line();
//            l.setLabel("Steam Temp Out (Debug)");
//            l.setDataSource(plotData.getTime60(5),
//                    plotData.getParameterDoubleSeries("Turbine#DebugLPOutTemp", 5));
//            ax.addLine(l);
//            le.addLine(l);
        }

        ax.yLim(0, 300);
        ax.autoX();

        ax.ylabel("Temperature (°C)");

        figure.addLegend(le);
        le.setLocationInsideAxes(ax);
        le.setPlacement(Placement.South);
    }

    public static void turbineExpansion(FigureJPane figure, ValueHandler plotData) {
        figure.setYRulers(3);
        MYAxes ax = (MYAxes) figure.getLastAxes();
        Legend le = new Legend();
        ax.setHold(true);
        Line l;
        
        l = new Line();
        l.setLabel("HP Diff Exp");
        l.setDataSource(plotData.getTime60(2),
                plotData.getParameterDoubleSeries("Turbine#HPDiffExpansion", 2));
        ax.addLine(1, l);
        le.addLine(l);
        
        l = new Line();
        l.setLabel("LP Diff Exp");
        l.setDataSource(plotData.getTime60(2),
                plotData.getParameterDoubleSeries("Turbine#LPDiffExpansion", 2));
        l.setLineColor(new Color(0, 0, 0));
        ax.addLine(1, l);
        le.addLine(l);
        
        l = new Line();
        l.setLabel("Abs. Exp.");
        l.setDataSource(plotData.getTime60(2),
                plotData.getParameterDoubleSeries("Turbine#AbsExpansion", 2));
        l.setLineColor(new Color(0, 192, 0));
        ax.addLine(2, l);
        le.addLine(l);
        
        l = new Line();
        l.setLabel("Speed");
        l.setDataSource(plotData.getTime60(2),
                plotData.getParameterDoubleSeries("Turbine#Speed", 2));
        l.setLineColor(new Color(255, 0, 0));
        ax.addLine(3, l);
        le.addLine(l);

        ax.yLim(-5, 5);
        ax.yLim(2, 0, 45);
        ax.yLim(3, 0, 3200);
        ax.autoX();

        ax.ylabel(1, "Diff. Expansion (mm)");
        ax.ylabel(2, "Abs. Expansion (mm)");
        ax.ylabel(3, "Speed (1/min)");

        figure.addLegend(le);
        le.setLocationInsideAxes(ax);
        le.setPlacement(Placement.South);
    }
    
    public static void reheaterControl(FigureJPane figure, ValueHandler plotData) {
        figure.setYRulers(2);

        YYAxes ax = (YYAxes) figure.getLastAxes();
        Legend le = new Legend();
        ax.setHold(true);
        Line l;
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Reheater Out Temperature");
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Turbine#ReheaterOutTemp", 1));
        l.setMarker('x');
        l.setMarkerInterval(122);
        ax.addLine(1, l);
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Turbine HP Out Temperature");
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Turbine#HPOutTemp", 1));
        l.setLineColor(Color.RED);
        l.setMarker('o');
        l.setMarkerInterval(143);
        ax.addLine(1, l);
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Reheater Setpoint");
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Turbine#ReheaterTemperatureSetpoint", 1));
        l.setLineColor(getForegroundLineColor());
        l.setMarker('s');
        l.setMarkerInterval(150);
        ax.addLine(1, l);
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Valve 1");
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Turbine1#ReheaterSteamValve", 1));
        l.setLineColor(new Color(0, 192, 0));
        l.setMarker('o');
        l.setMarkerInterval(85);
        ax.addLine(2, l);
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Valve 2");
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Turbine2#ReheaterSteamValve", 1));
        l.setLineColor(new Color(0, 192, 0));
        l.setMarker('v');
        l.setMarkerInterval(100);
        ax.addLine(2, l);
        

        ax.yLim(1, 0, 300);
        ax.yLim(2, 0, 100);

        ax.autoX();

        figure.addLegend(le);
        le.setLocationInsideAxes(ax);
        le.setPlacement(Placement.South);

        ax.ylabel(1, "Temperature (°C)");
        ax.ylabel(2, "Valve Positions (%)");
    }
    
    public static void loopPressureRelievValves(FigureJPane figure, ValueHandler plotData, int loop) {
        figure.setYRulers(3);

        YYAxes ax = (MYAxes) figure.getLastAxes();
        Legend le = new Legend();
        ax.setHold(true);
        Line l;
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Drum Pressure");
        l.setDataSource(plotData.getTime60(2),
                plotData.getParameterDoubleSeries("Loop" + loop + "#DrumPressure", 2));
        ax.addLine(1, l);
        l.setLineColor(Color.BLUE);
        
        l = new Line();
        le.addLine(l);
        l.setLabel("PRV to Bubbler Pool");
        l.setDataSource(plotData.getTime60(2),
                plotData.getParameterDoubleSeries("PRV" + loop + "#ToPool", 2));
        ax.addLine(2, l);
        l.setLineColor(new Color(0, 192, 0));
        
        l = new Line();
        le.addLine(l);
        l.setLabel("PRV to Environment");
        l.setDataSource(plotData.getTime60(2),
                plotData.getParameterDoubleSeries("PRV" + loop + "#ToEnvironment", 2));
        ax.addLine(2, l);
        l.setLineColor(new Color(0, 255, 0));
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Flow to Bubbler Pool");
        l.setDataSource(plotData.getTime60(2),
                plotData.getParameterDoubleSeries("PRV" + loop + "#ToPoolFlow", 2));
        ax.addLine(3, l);
        l.setLineColor(new Color(255,0,0));
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Flow into Environment");
        l.setDataSource(plotData.getTime60(2),
                plotData.getParameterDoubleSeries("PRV" + loop + "#ToEnvironmentFlow", 2));
        ax.addLine(3, l);
        l.setLineColor(new Color(255, 0, 0));
        
        ax.yLim(1, 50, 100);
        ax.yLim(2, 0, 100);
        ax.yLim(3, 0, 600);

        ax.autoX();

        figure.addLegend(le);
        le.setLocationInsideAxes(ax);
        le.setPlacement(Placement.South);

        ax.ylabel(1, "Drum Pressure (bar)");
        ax.ylabel(2, "Valve Positions (%)");
        ax.ylabel(3, "Flow (kg/s)");
    }
    
    public static void daSteam(FigureJPane figure, ValueHandler plotData, int loop) {
        figure.setYRulers(3);

        YYAxes ax = (MYAxes) figure.getLastAxes();
        Legend le = new Legend();
        ax.setHold(true);
        Line l;
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Temperature");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Deaerator" + loop + "#Temperature", 5));
        ax.addLine(1, l);
        l.setLineColor(Color.BLUE);
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Steam Valve");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Deaerator" + loop + "#SteamInRegValve", 5));
        ax.addLine(2, l);
        l.setLineColor(new Color(0, 192, 0));
      
        l = new Line();
        le.addLine(l);
        l.setLabel("Steam Flow");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Deaerator" + loop + "#SteamFlow", 5));
        ax.addLine(3, l);
        l.setLineColor(new Color(255,0,0));
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Condensate Flow");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Condensation" + loop + "#FlowToDA", 5));
        ax.addLine(3, l);
        l.setLineColor(new Color(192, 0, 0));
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Reheater Condensate");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Turbine" + loop + "#ReheaterToDAFlow", 5));
        ax.addLine(3, l);
        l.setLineColor(new Color(192, 192, 0));

        ax.yLim(1, 0, 200);
        ax.yLim(2, 0, 100);
        ax.yLim(3, 0, 800);

        ax.autoX();

        figure.addLegend(le);
        le.setLocationInsideAxes(ax);
        le.setPlacement(Placement.South);

        ax.ylabel(1, "Temperature (°C)");
        ax.ylabel(2, "Valve Positions (%)");
        ax.ylabel(3, "Flow (kg/s)");
    }
    
    public static void hotwellAndDaLevels(FigureJPane figure, ValueHandler plotData) {
        figure.setYRulers(2);

        YYAxes ax = (YYAxes) figure.getLastAxes();
        Legend le = new Legend();
        ax.setHold(true);
        Line l;
        
        l = new Line();
        le.addLine(l);
        l.setLabel("DA 1");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Deaerator1#Level", 5));
        l.setLineColor(new Color(0, 0, 192));
        ax.addLine(1, l);
        
        l = new Line();
        le.addLine(l);
        l.setLabel("DA 2");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Deaerator2#Level", 5));
        l.setLineColor(new Color(192, 0, 192));
        ax.addLine(1, l);
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Hotwell");
        l.setDataSource(plotData.getTime60(5),
                plotData.getParameterDoubleSeries("Hotwell#Level", 5));
        l.setLineColor(new Color(0, 128, 0));
        ax.addLine(2, l);

        ax.yLim(1, 0, 200);
        ax.yLim(2, 0, 100);

        ax.autoX();

        figure.addLegend(le);
        le.setLocationInsideAxes(ax);
        le.setPlacement(Placement.South);

        ax.ylabel(1, "DA Level (cm)");
        ax.ylabel(2, "Hotwell Level (cm)");
    }
    
   public static void drumPressures(FigureJPane figure, ValueHandler plotData) {
        AbstractAxes ax = figure.getLastAxes();
        Legend le = new Legend();
        ax.setHold(true);
        Line l;

        l = new Line();
        l.setLabel("Drum 1");
        l.setDataSource(plotData.getTime60(2),
                plotData.getParameterDoubleSeries("Loop1#DrumPressure", 2));
        ax.addLine(l);
        le.addLine(l);

        l = new Line();
        l.setLabel("Drum 2");
        l.setDataSource(plotData.getTime60(2),
                plotData.getParameterDoubleSeries("Loop2#DrumPressure", 2));
        ax.addLine(l);
        le.addLine(l);
        
        l = new Line();
        l.setLabel("Setpoint");
        l.setDataSource(plotData.getTime60(2),
                plotData.getParameterDoubleSeries("LoopPressureSetpoint", 2));
        ax.addLine(l);
        le.addLine(l);

        ax.yLim(0, 80);
        ax.autoX();

        ax.ylabel("Pressure (bar)");

        figure.addLegend(le);
        le.setLocationInsideAxes(ax);
        le.setPlacement(Placement.South);
    }
    
    public static void preheaterTemperaturesDebugging(FigureJPane figure, ValueHandler plotData) {
        // figure.setYRulers(2);
        // YYAxes ax = (YYAxes) figure.getLastAxes();
        AbstractAxes ax = figure.getLastAxes();
        Legend le = new Legend();
        ax.setHold(true);
        Line l;
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Booster Pumps");
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Condensate#TemperatureAfterBoosterPumps", 1));
        ax.addLine(l);
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Cooler 1 Out");
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Preheater1#DebugCondensateCoolerOutTemp", 1));
        ax.addLine(l);
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Preheater 1 Out");
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Preheater1#DebugHeatExchangerOutTemp", 1));
        ax.addLine(l);
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Cooler 2 Out");
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Preheater2#DebugCondensateCoolerOutTemp", 1));
        ax.addLine(l);
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Preheater 2 Out");
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Preheater2#DebugHeatExchangerOutTemp", 1));
        ax.addLine(l);
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Preheater 3 Out");
        l.setDataSource(plotData.getTime60(1),
                plotData.getParameterDoubleSeries("Preheater3#DebugHeatExchangerOutTemp", 1));
        ax.addLine(l);

        ax.yLim(0, 300);

        ax.autoX();

        figure.addLegend(le);
        le.setLocationInsideAxes(ax);
        le.setPlacement(Placement.South);

        ax.ylabel("Temperature (°C)");
    }
    
    public static void coreReactivityComponents(FigureJPane figure, ValueHandler plotData) {
        AbstractAxes ax = figure.getLastAxes();
        Legend le = new Legend();
        ax.setHold(true);
        Line l;
        
        int timeDiv = 10;
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Xenon");
        l.setDataSource(plotData.getTime60(timeDiv),
                plotData.getParameterDoubleSeries("Reactor#ReactivityXenon", timeDiv));
        ax.addLine(l);
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Graphite");
        l.setDataSource(plotData.getTime60(timeDiv),
                plotData.getParameterDoubleSeries("Reactor#ReactivityGraphite", timeDiv));
        ax.addLine(l);
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Temperature");
        l.setDataSource(plotData.getTime60(timeDiv),
                plotData.getParameterDoubleSeries("Reactor#ReactivityTemperature", timeDiv));
        ax.addLine(l);
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Voiding");
        l.setDataSource(plotData.getTime60(timeDiv),
                plotData.getParameterDoubleSeries("Reactor#ReactivityVoding", timeDiv));
        ax.addLine(l);
        
        l = new Line();
        le.addLine(l);
        l.setLabel("Rod Absorption");
        l.setDataSource(plotData.getTime60(timeDiv),
                plotData.getParameterDoubleSeries("Reactor#RodAbsorption", timeDiv));
        ax.addLine(l);
        
        ax.yLim(0, 100);
        ax.autoX();
        figure.addLegend(le);
        le.setLocationInsideAxes(ax);
        le.setPlacement(Placement.South);
        ax.ylabel("Reactivity");
    }
}
