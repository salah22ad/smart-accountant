package com.hpp.accountantpro.ui.reports.executive;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.components.MarkerView;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.github.mikephil.charting.formatter.ValueFormatter;
import com.github.mikephil.charting.highlight.Highlight;
import com.github.mikephil.charting.interfaces.datasets.ILineDataSet;
import com.github.mikephil.charting.utils.MPPointF;
import com.hpp.accountantpro.R;

import java.util.ArrayList;
import java.util.List;

public final class ExecutiveChartHelper {

    private ExecutiveChartHelper() {}

    public static boolean hasNonZeroData(@NonNull List<ExecutiveReportModels.ChartSeries> seriesList) {
        for (ExecutiveReportModels.ChartSeries s : seriesList) {
            if (s == null || s.values == null) continue;
            for (Float v : s.values) {
                if (v != null && Math.abs(v) > 0.005f) return true;
            }
        }
        return false;
    }

    public static void renderAreaChart(@NonNull Context context,
                                       @NonNull LineChart chart,
                                       @NonNull List<String> xLabels,
                                       @NonNull List<ExecutiveReportModels.ChartSeries> seriesList,
                                       @NonNull String currencySymbol) {
        int textSecondary = ContextCompat.getColor(context, R.color.exec_rep_text_secondary);
        int gridColor = ContextCompat.getColor(context, R.color.exec_rep_chart_grid);
        int surfaceColor = ContextCompat.getColor(context, R.color.exec_rep_surface);

        float maxVal = 0f;
        List<ILineDataSet> dataSets = new ArrayList<>();
        for (ExecutiveReportModels.ChartSeries s : seriesList) {
            List<Entry> entries = new ArrayList<>();
            for (int i = 0; i < s.values.size(); i++) {
                float v = s.values.get(i) != null ? Math.max(0f, s.values.get(i)) : 0f;
                if (v > maxVal) maxVal = v;
                entries.add(new Entry(i, v));
            }
            if (entries.isEmpty()) continue;

            int lineColor = ContextCompat.getColor(context, s.colorRes);
            LineDataSet ds = new LineDataSet(entries, s.label);
            // HORIZONTAL_BEZIER never overshoots below 0 or above peak
            ds.setMode(LineDataSet.Mode.HORIZONTAL_BEZIER);
            ds.setColor(lineColor);
            ds.setLineWidth(2.3f);
            boolean drawDots = entries.size() <= 12;
            ds.setDrawCircles(drawDots);
            ds.setCircleRadius(3.2f);
            ds.setCircleColor(lineColor);
            ds.setDrawCircleHole(true);
            ds.setCircleHoleRadius(1.5f);
            ds.setCircleHoleColor(surfaceColor);
            ds.setDrawValues(false);
            ds.setDrawFilled(true);
            Drawable fill = ContextCompat.getDrawable(context, s.fillDrawableRes);
            if (fill != null) {
                ds.setFillDrawable(fill);
            }
            ds.setHighlightEnabled(true);
            ds.setHighLightColor(lineColor);
            ds.setHighlightLineWidth(1.2f);
            ds.enableDashedHighlightLine(6f, 4f, 0f);
            ds.setDrawHorizontalHighlightIndicator(false);
            dataSets.add(ds);
        }

        if (dataSets.isEmpty()) {
            chart.clear();
            chart.invalidate();
            return;
        }

        chart.getDescription().setEnabled(false);
        chart.getLegend().setEnabled(false);
        chart.getAxisRight().setEnabled(false);
        chart.setTouchEnabled(true);
        chart.setDragEnabled(true);
        chart.setScaleEnabled(false);
        chart.setPinchZoom(false);
        chart.setExtraOffsets(8f, 10f, 14f, 6f);

        XAxis xAxis = chart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setDrawGridLines(false);
        xAxis.setDrawAxisLine(false);
        xAxis.setGranularity(1f);
        xAxis.setAxisMinimum(-0.15f);
        xAxis.setAxisMaximum(Math.max(xLabels.size() - 1, 0) + 0.15f);
        xAxis.setTextColor(textSecondary);
        xAxis.setTextSize(9.5f);
        xAxis.setValueFormatter(new IndexAxisValueFormatter(xLabels));
        xAxis.setLabelCount(Math.min(Math.max(xLabels.size(), 1), 6), false);

        YAxis leftAxis = chart.getAxisLeft();
        leftAxis.setDrawAxisLine(false);
        leftAxis.setDrawLabels(true);
        leftAxis.setTextColor(textSecondary);
        leftAxis.setTextSize(9f);
        leftAxis.setLabelCount(4, true);
        leftAxis.setAxisMinimum(0f);
        leftAxis.setAxisMaximum(computeNiceAxisMax(maxVal, 3));
        leftAxis.setGridColor(gridColor);
        leftAxis.enableGridDashedLine(8f, 6f, 0f);
        leftAxis.setValueFormatter(new ValueFormatter() {
            @Override
            public String getFormattedValue(float value) {
                return ExecutiveReportModels.formatCompact(value);
            }
        });

        chart.setMarker(new ExecutiveMarkerView(context, xLabels, currencySymbol));
        chart.setData(new LineData(dataSets));
        chart.animateX(320);
        chart.invalidate();
    }

    private static float computeNiceAxisMax(float maxVal, int intervals) {
        if (maxVal <= 0f) return 100f;
        float rawStep = (maxVal * 1.06f) / intervals;
        float mag = (float) Math.pow(10, Math.floor(Math.log10(rawStep)));
        float norm = rawStep / mag;
        float factor;
        if (norm <= 1f) factor = 1f;
        else if (norm <= 2f) factor = 2f;
        else if (norm <= 3f) factor = 3f;
        else if (norm <= 4f) factor = 4f;
        else if (norm <= 5f) factor = 5f;
        else factor = 10f;
        float step = Math.max(1f, factor * mag);
        return step * intervals;
    }

    private static class ExecutiveMarkerView extends MarkerView {
        private final TextView tvLabel;
        private final TextView tvValue;
        private final List<String> labels;
        private final String currency;

        ExecutiveMarkerView(Context context, List<String> labels, String currency) {
            super(context, R.layout.view_exec_chart_marker);
            this.labels = labels;
            this.currency = currency;
            this.tvLabel = findViewById(R.id.tvMarkerLabel);
            this.tvValue = findViewById(R.id.tvMarkerValue);
        }

        @Override
        public void refreshContent(Entry e, Highlight highlight) {
            int idx = Math.round(e.getX());
            String lbl = (idx >= 0 && idx < labels.size()) ? labels.get(idx) : "";
            tvLabel.setText(lbl);
            tvValue.setText(ExecutiveReportModels.formatCurrency(e.getY(), currency));
            super.refreshContent(e, highlight);
        }

        @Override
        public MPPointF getOffset() {
            return new MPPointF(-(getWidth() / 2f), -getHeight() - 10f);
        }
    }
}
