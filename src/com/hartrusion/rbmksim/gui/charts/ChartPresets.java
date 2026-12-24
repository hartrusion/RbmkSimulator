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
package com.hartrusion.rbmksim.gui.charts;

import com.hartrusion.plot.ChartRecorder;
import com.hartrusion.plot.FigureJPane;
import com.hartrusion.plot.Legend;
import com.hartrusion.plot.Line;
import com.hartrusion.plot.Placement;
import com.hartrusion.values.ValueHandler;
import java.awt.Color;

/**
 * Collection of methods to configure preset charts, which is the counterpart
 * of DiagramPresets for chart recorders. A FigureJPane object can be passed to
 * each of the static methods here and gets configured by adding recorders,
 * lines, axes limits, descriptions and so on.
 * <p>
 * In a chart, the time runs along the y axis with the newest values at the
 * top, and the signals are drawn along the x axes. A preset with one recorder
 * adds a ChartRecorder to the figure, whereas a preset with several recorders
 * uses the chart matrix of the figure, which is created with
 * setChartMatrixLayout after the default axes was removed in the same way. To
 * open a preset from the menu, ControlPanel passes the method to openChart.
 * <p>
 * LLM code generated with Claude Opus 5.6
 *
 * @author Viktor Alexander Hartung
 */
public class ChartPresets {

    /**
     * Shows the level of the hotwell together with the flows that change it.
     * These are the flows through the fill and the drain valve and the total
     * flow to the condensate pumps, which includes the water that the drain
     * valve takes behind the pumps. The steam that condenses in the condenser
     * is not shown.
     */
    public static void hotwellLevel(FigureJPane figure, ValueHandler plotData) {
        figure.setYRulers(0); // removes the default axes

        ChartRecorder recorder = new ChartRecorder();
        figure.addAxes(recorder);
        Legend le = new Legend();
        recorder.setHold(true);
        Line l;

        l = createLine(plotData, "Hotwell#Level", 5);
        l.setLabel("Hotwell Level");
        recorder.addLine(1, l);
        le.addLine(l);

        l = createLine(plotData, "Hotwell#FillFlow", 5);
        l.setLabel("Fill Valve");
        l.setLineColor(new Color(0, 192, 192));
        recorder.addLine(2, l);
        le.addLine(l);

        l = createLine(plotData, "Hotwell#DrainFlow", 5);
        l.setLabel("Drain Valve");
        l.setLineColor(new Color(192, 128, 0));
        recorder.addLine(2, l);
        le.addLine(l);

        l = createLine(plotData, "Condensation#HotwellPumpsFlow", 5);
        l.setLabel("To Condensate Pumps");
        l.setLineColor(new Color(0, 127, 0));
        recorder.addLine(2, l);
        le.addLine(l);

        recorder.xLim(1, 0, 100);
        recorder.xLim(2, 0, 1200);

        recorder.autoY();

        recorder.xlabel(1, "Hotwell Level (cm)");
        recorder.xlabel(2, "Flow (kg/s)");
        recorder.ylabel("Time (min)");

        figure.addLegend(le);
        le.setLocationInsideAxes(recorder);
        le.setPlacement(Placement.South);
    }

    /**
     * Creates a line that shows the history of a value over the time in
     * minutes, with the value in x direction and the time in y direction.
     *
     * @param plotData value handler which holds the history
     * @param parameter name of a double parameter
     * @param div time divider of the history, see ValueHandler.getTime60. The
     * value 5 shows the last 5 minutes.
     */
    private static Line createLine(ValueHandler plotData, String parameter,
            int div) {
        Line l = new Line();
        l.setDataSource(plotData.getParameterDoubleSeries(parameter, div),
                plotData.getTime60(div));
        return l;
    }
}
