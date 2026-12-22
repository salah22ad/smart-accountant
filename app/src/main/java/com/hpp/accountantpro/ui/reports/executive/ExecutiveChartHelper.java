package com.hpp.accountantpro.ui.reports.executive;

import android.content.Context;
import android.graphics.drawable.Drawable;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.github.mikephil.charting.charts.LineChart;
import com.github.mikephil.charting.components.XAxis;
import com.github.mikephil.charting.components.YAxis;
import com.github.mikephil.charting.data.Entry;
import com.github.mikephil.charting.data.LineData;
import com.github.mikephil.charting.data.LineDataSet;
import com.github.mikephil.charting.formatter.IndexAxisValueFormatter;
import com.github.mikephil.charting.interfaces.datasets.ILineDataSet;
import com.hpp.accountantpro.R;

import java.util.ArrayList;
import java.util.List;

public final class ExecutiveChartHelper {

    private ExecutiveChartHelper() {}

    public static void renderAreaChart(@NonNull Context context,
                                       @NonNull LineChart chart,
                                       @NonNull List<String> xLabels,
                                       @NonNull List<ExecutiveReportModels.ChartSeries> seriesList) {
        int textSecondary = ContextCompat.getColor(context, R.color.exec_rep_text_secondary);
        int gridColor = ContextCompat.getColor(context, R.color.exec_rep_chart_grid);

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
            ds.setMode(LineDataSet.Mode.CUBIC_BEZIER);
            ds.setCubicIntensity(0.20f);
            ds.setColor(lineColor);
            ds.setLineWidth(2.3f);
            ds.setDrawCircles(entries.size() <= 7);
            ds.setCircleRadius(2.8f);
            ds.setCircleColor(lineColor);
            ds.setDrawCircleHole(false);
            ds.setDrawValues(false);
            ds.setDrawFilled(true);
            Drawable fill = ContextCompat.getDrawable(context, s.fillDrawableRes);
            if (fill != null) {
                ds.setFillDrawable(fill);
            }
            ds.setHighlightEnabled(true);
            ds.setHighLightColor(lineColor);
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
        chart.setExtraBottomOffset(6f);

        XAxis xAxis = chart.getXAxis();
        xAxis.setPosition(XAxis.XAxisPosition.BOTTOM);
        xAxis.setDrawGridLines(false);
        xAxis.setDrawAxisLine(false);
        xAxis.setGranularity(1f);
        xAxis.setTextColor(textSecondary);
        xAxis.setTextSize(9.5f);
        xAxis.setValueFormatter(new IndexAxisValueFormatter(xLabels));
        xAxis.setLabelCount(Math.min(Math.max(xLabels.size(), 1), 6), false);

        YAxis leftAxis = chart.getAxisLeft();
        leftAxis.setDrawAxisLine(false);
        leftAxis.setDrawLabels(false);
        leftAxis.setAxisMinimum(0f);
        leftAxis.setAxisMaximum(maxVal > 0f ? maxVal * 1.18f : 100f);
        leftAxis.setGridColor(gridColor);
        leftAxis.enableGridDashedLine(8f, 6f, 0f);

        chart.setData(new LineData(dataSets));
        chart.animateX(350);
        chart.invalidate();
    }
}
