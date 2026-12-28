package com.hpp.accountantpro.ui.reports.executive;

import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.hpp.accountantpro.ui.base.BasicActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.util.Pair;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.core.widget.ImageViewCompat;

import com.google.android.material.datepicker.MaterialDatePicker;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ActivityExecutiveFinancialReportBinding;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ChartSeries;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.DatePreset;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ExportAction;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.FinancialReportPayload;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.KpiItem;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ReportType;
import com.hpp.accountantpro.utils.AppExecutors;
import com.hpp.accountantpro.utils.Tafqeet;

import java.util.concurrent.atomic.AtomicInteger;

public class ExecutiveFinancialReportActivity extends BasicActivity {

    public static final String EXTRA_REPORT_TYPE = "extra_report_type";
    public static final String EXTRA_CURRENCY = "extra_currency";
    public static final String EXTRA_FROM_DATE = "extra_from_date";
    public static final String EXTRA_TO_DATE = "extra_to_date";
    public static final String EXTRA_RESPECT_CALLER_RANGE = "extra_respect_caller_range";

    private static final String STATE_PRESET = "state_preset";
    private static final String STATE_START_MS = "state_start_ms";
    private static final String STATE_END_MS = "state_end_ms";

    private ActivityExecutiveFinancialReportBinding binding;
    private String operation;
    private ReportType reportType = ReportType.INCOME_STATEMENT;
    private DatePreset currentPreset = DatePreset.TODAY;
    private long startMs = 0L;
    private long endMs = 0L;
    private String currencySymbol = "";
    private FinancialReportPayload currentPayload;
    private final AtomicInteger loadGen = new AtomicInteger(0);

    public static void start(@NonNull Context context, @NonNull ReportType type, @Nullable String currency) {
        start(context, type, currency, -1L, -1L, false);
    }

    public static void start(@NonNull Context context, @NonNull ReportType type,
                             @Nullable String currency, long fromDate, long toDate) {
        start(context, type, currency, fromDate, toDate, false);
    }

    public static void start(@NonNull Context context, @NonNull ReportType type,
                             @Nullable String currency, long fromDate, long toDate,
                             boolean respectCallerRange) {
        Intent i = new Intent(context, ExecutiveFinancialReportActivity.class);
        i.putExtra(EXTRA_REPORT_TYPE, type.name());
        if (currency != null) i.putExtra(EXTRA_CURRENCY, currency);
        if (fromDate >= 0L) i.putExtra(EXTRA_FROM_DATE, fromDate);
        if (toDate > 0L) i.putExtra(EXTRA_TO_DATE, toDate);
        i.putExtra(EXTRA_RESPECT_CALLER_RANGE, respectCallerRange);
        context.startActivity(i);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ExecutiveReportsLiveBinder.ensureInstalled(getApplicationContext());
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivityExecutiveFinancialReportBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setupSystemBarsAndInsets();

        String rawType = getIntent().getStringExtra(EXTRA_REPORT_TYPE);
        if (rawType != null) {
            try { reportType = ReportType.valueOf(rawType); } catch (IllegalArgumentException ignored) {}
        }
        String extraCur = getIntent().getStringExtra(EXTRA_CURRENCY);
        currencySymbol = (extraCur != null && !extraCur.trim().isEmpty())
                ? extraCur.trim() : ExecutiveReportsLiveBinder.resolveCurrencySymbol(this);

        boolean respectCallerRange = getIntent().getBooleanExtra(EXTRA_RESPECT_CALLER_RANGE, false);
        if (savedInstanceState != null && savedInstanceState.containsKey(STATE_PRESET)) {
            try {
                currentPreset = DatePreset.valueOf(savedInstanceState.getString(STATE_PRESET, DatePreset.TODAY.name()));
            } catch (IllegalArgumentException ignored) {
                currentPreset = reportType.showComparisonChart ? DatePreset.THIS_MONTH : DatePreset.ALL_TIME;
            }
            startMs = savedInstanceState.getLong(STATE_START_MS, 0L);
            endMs = savedInstanceState.getLong(STATE_END_MS, System.currentTimeMillis());
        } else if (reportType.showComparisonChart && !respectCallerRange) {
            // افتراضي موحّد: كل تقرير ذي رسم بياني يبدأ بتقرير اليوم
            currentPreset = DatePreset.THIS_MONTH;
            long[] r = ExecutiveDateRangeHelper.computeRange(currentPreset);
            startMs = r[0];
            endMs = r[1];
        } else if (getIntent().hasExtra(EXTRA_FROM_DATE) || getIntent().hasExtra(EXTRA_TO_DATE)) {
            startMs = Math.max(0L, getIntent().getLongExtra(EXTRA_FROM_DATE, 0L));
            endMs = getIntent().getLongExtra(EXTRA_TO_DATE, System.currentTimeMillis());
            if (endMs <= 0L) endMs = System.currentTimeMillis();
            currentPreset = detectPresetOrCustom(startMs, endMs);
        } else {
            currentPreset = reportType.showComparisonChart ? DatePreset.THIS_MONTH : DatePreset.ALL_TIME;
            long[] r = ExecutiveDateRangeHelper.computeRange(currentPreset);
            startMs = r[0];
            endMs = r[1];
        }

        operation = getIntent().getStringExtra("operations");
        if (operation != null) {
            var user = com.hpp.accountantpro.utils.SessionManager.getInstance(this).getCurrentUser();
            if (!OperationsReport.allowed(operation, user)) { finish(); return; }
            if (!user.isSuperAdmin && !user.canExportReports) {
                binding.btnTopPdf.setVisibility(View.GONE);
                binding.btnTopExcel.setVisibility(View.GONE);
                binding.btnTopShare.setVisibility(View.GONE);
                binding.btnTopPrint.setVisibility(View.GONE);
                binding.bottomActionBar.setVisibility(View.GONE);
            }
        }
        if ("SHIFTS".equals(operation) || "HANDOVERS".equals(operation) || "Z".equals(operation)) {
            com.hpp.accountantpro.data.AppDatabase.getDatabase(this).shiftDao().getAllShifts()
                .observe(this, ignored -> reloadReport());
            com.hpp.accountantpro.sync.SyncManager.triggerSync(this);
        }
        bindClicks();
        updateDateChipsUI();
        reloadReport();
    }

    @Override
    protected void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_PRESET, currentPreset.name());
        outState.putLong(STATE_START_MS, startMs);
        outState.putLong(STATE_END_MS, endMs);
    }

    private DatePreset detectPresetOrCustom(long sMs, long eMs) {
        if (sMs <= 0L) return DatePreset.ALL_TIME;
        DatePreset[] candidates = {DatePreset.TODAY, DatePreset.THIS_WEEK, DatePreset.THIS_MONTH, DatePreset.THIS_YEAR};
        for (DatePreset p : candidates) {
            long[] r = ExecutiveDateRangeHelper.computeRange(p);
            if (Math.abs(sMs - r[0]) < 2000L && Math.abs(eMs - r[1]) < 2000L) {
                return p;
            }
        }
        return DatePreset.CUSTOM;
    }

    private void setupSystemBarsAndInsets() {
        boolean isNight = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        WindowInsetsControllerCompat ctrl = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (ctrl != null) {
            ctrl.setAppearanceLightStatusBars(!isNight);
            ctrl.setAppearanceLightNavigationBars(!isNight);
        }
        final int rl = binding.getRoot().getPaddingLeft();
        final int rt = binding.getRoot().getPaddingTop();
        final int rr = binding.getRoot().getPaddingRight();
        final int rb = binding.getRoot().getPaddingBottom();
        final int bs = binding.bottomActionBar.getPaddingStart();
        final int bt = binding.bottomActionBar.getPaddingTop();
        final int be = binding.bottomActionBar.getPaddingEnd();
        final int bb = binding.bottomActionBar.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(rl + bars.left, rt + bars.top, rr + bars.right, rb);
            binding.bottomActionBar.setPaddingRelative(bs, bt, be, bb + bars.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(binding.getRoot());
    }

    private void bindClicks() {
        binding.btnBack.setOnClickListener(v -> finish());
        binding.chipAll.setOnClickListener(v -> applyPreset(DatePreset.ALL_TIME));
        binding.chipToday.setOnClickListener(v -> applyPreset(DatePreset.TODAY));
        binding.chipWeek.setOnClickListener(v -> applyPreset(DatePreset.THIS_WEEK));
        binding.chipMonth.setOnClickListener(v -> applyPreset(DatePreset.THIS_MONTH));
        binding.chipYear.setOnClickListener(v -> applyPreset(DatePreset.THIS_YEAR));
        binding.btnDateRange.setOnClickListener(v -> openCustomDatePicker());

        View.OnClickListener pdfClick = v -> handleExport(ExportAction.PDF);
        View.OnClickListener excelClick = v -> handleExport(ExportAction.EXCEL);
        View.OnClickListener printClick = v -> handleExport(ExportAction.THERMAL_80MM);
        View.OnClickListener shareClick = v -> handleExport(ExportAction.SHARE);

        binding.btnTopPdf.setOnClickListener(pdfClick);
        binding.btnBottomPdf.setOnClickListener(pdfClick);
        binding.btnTopExcel.setOnClickListener(excelClick);
        binding.btnBottomExcel.setOnClickListener(excelClick);
        binding.btnTopPrint.setOnClickListener(printClick);
        binding.btnBottomPrint.setOnClickListener(printClick);
        binding.btnTopShare.setOnClickListener(shareClick);
        binding.btnBottomShare.setOnClickListener(shareClick);
    }

    private void applyPreset(@NonNull DatePreset preset) {
        currentPreset = preset;
        long[] r = ExecutiveDateRangeHelper.computeRange(preset);
        startMs = r[0];
        endMs = r[1];
        updateDateChipsUI();
        reloadReport();
    }

    private void openCustomDatePicker() {
        long initStart = ExecutiveDateRangeHelper.localMillisToUtcPickerDay(
                startMs > 0L ? startMs : System.currentTimeMillis());
        long initEnd = ExecutiveDateRangeHelper.localMillisToUtcPickerDay(
                endMs > 0L ? endMs : System.currentTimeMillis());
        MaterialDatePicker<Pair<Long, Long>> picker = MaterialDatePicker.Builder.dateRangePicker()
                .setTitleText(R.string.exec_rep_select_range)
                .setSelection(new Pair<>(initStart, initEnd))
                .build();
        picker.addOnPositiveButtonClickListener(sel -> {
            if (sel != null && sel.first != null && sel.second != null) {
                startMs = ExecutiveDateRangeHelper.utcPickerDayToLocalMillis(sel.first, false);
                endMs = ExecutiveDateRangeHelper.utcPickerDayToLocalMillis(sel.second, true);
                currentPreset = DatePreset.CUSTOM;
                updateDateChipsUI();
                reloadReport();
            }
        });
        picker.show(getSupportFragmentManager(), "exec_date_range");
    }

    private void updateDateChipsUI() {
        styleChip(binding.chipAll, currentPreset == DatePreset.ALL_TIME);
        styleChip(binding.chipToday, currentPreset == DatePreset.TODAY);
        styleChip(binding.chipWeek, currentPreset == DatePreset.THIS_WEEK);
        styleChip(binding.chipMonth, currentPreset == DatePreset.THIS_MONTH);
        styleChip(binding.chipYear, currentPreset == DatePreset.THIS_YEAR);
        binding.tvDateRange.setText(ExecutiveDateRangeHelper.formatRange(startMs, endMs));
    }

    private void styleChip(TextView tv, boolean active) {
        tv.setBackgroundResource(active ? R.drawable.bg_exec_chip_active : R.drawable.bg_exec_chip_inactive);
        tv.setTextColor(ContextCompat.getColor(this,
                active ? R.color.exec_rep_on_primary : R.color.exec_rep_text_primary));
    }

    private void reloadReport() {
        final int token = loadGen.incrementAndGet();
        final ReportType reqType = reportType;
        final long reqStart = startMs;
        final long reqEnd = endMs;
        final DatePreset reqPreset = currentPreset;
        final Context appCtx = getApplicationContext();

        binding.progressBar.setVisibility(View.VISIBLE);
        AppExecutors.get().io().execute(() -> {
            ExecutiveReportBridge.FinancialDataProvider provider = ExecutiveReportBridge.getFinancialDataProvider();
            final FinancialReportPayload payload;
            try {
                payload = operation != null
                    ? OperationsReport.load(appCtx, operation, getIntent().getStringExtra("heading"), reqStart, reqEnd)
                    : (provider != null)
                    ? provider.load(appCtx, reqType, reqStart, reqEnd, reqPreset)
                    : null;
            } catch (RuntimeException error) {
                android.util.Log.e("Reports", "Report load failed", error);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || token != loadGen.get()) return;
                    android.widget.Toast.makeText(this, "تعذر تحميل التقرير", android.widget.Toast.LENGTH_LONG).show();
                    finish();
                });
                return;
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || token != loadGen.get()) return;
                binding.progressBar.setVisibility(View.GONE);
                if (payload != null) {
                    currentPayload = payload;
                    renderPayload(payload);
                }
            });
        });
    }

    private void renderPayload(@NonNull FinancialReportPayload p) {
        String cur = !p.currencySymbol.isEmpty() ? p.currencySymbol : currencySymbol;
        int[] labels = operation != null || com.hpp.accountantpro.ui.base.BasicActivity.isAdvancedMode(this)
                ? null : com.hpp.accountantpro.ui.reports.MerchantReports.labels(reportType.name());
        if (labels == null) binding.tvReportTitle.setText(p.title);
        else binding.tvReportTitle.setText(labels[0]);
        if (p.countsOnly) {
            cur = "";
            binding.tvReportSubtitle.setText(ExecutiveDateRangeHelper.formatRange(startMs, endMs));
        } else if (p.isAsOfDateReport) {
            String asOfFormatted = new java.text.SimpleDateFormat("dd/MM/yyyy", java.util.Locale.US)
                    .format(new java.util.Date(endMs));
            binding.tvReportSubtitle.setText(getString(
                    R.string.exec_rep_subtitle_as_of,
                    asOfFormatted, cur));
        } else if (startMs <= 0L) {
            binding.tvReportSubtitle.setText(getString(
                    R.string.exec_rep_subtitle_all_period,
                    ExecutiveDateRangeHelper.formatRange(startMs, endMs), cur));
        } else {
            binding.tvReportSubtitle.setText(getString(
                    R.string.exec_rep_subtitle_fiscal,
                    ExecutiveDateRangeHelper.formatRange(startMs, endMs), cur));
        }
        binding.tvDemoBadge.setVisibility(p.isPreviewData ? View.VISIBLE : View.GONE);

        bindKpi(binding.tvKpi1Label, binding.tvKpi1Value, p.kpi1);
        if (p.kpi1 != null && p.kpi1.badgeText != null && !p.kpi1.badgeText.isEmpty()) {
            binding.llKpi1Badge.setVisibility(View.VISIBLE);
            binding.tvKpi1Badge.setText(p.kpi1.badgeText);
            boolean pos = p.kpi1.badgePositive;
            int color = ContextCompat.getColor(this, pos ? R.color.exec_rep_positive : R.color.exec_rep_negative);
            binding.llKpi1Badge.setBackgroundResource(pos ? R.drawable.bg_exec_badge_positive : R.drawable.bg_exec_badge_negative);
            binding.tvKpi1Badge.setTextColor(color);
            binding.ivKpi1Trend.setVisibility(p.kpi1.showBadgeArrow ? View.VISIBLE : View.GONE);
            binding.ivKpi1Trend.setScaleY(pos ? 1f : -1f);
            ImageViewCompat.setImageTintList(binding.ivKpi1Trend, ColorStateList.valueOf(color));
        } else {
            binding.llKpi1Badge.setVisibility(View.GONE);
        }
        binding.tvKpi1Value.setTextColor(ContextCompat.getColor(this,
                (p.kpi1 != null && !p.kpi1.badgePositive) ? R.color.exec_rep_negative : R.color.exec_rep_accent));

        bindKpi(binding.tvKpi2Label, binding.tvKpi2Value, p.kpi2);
        bindKpi(binding.tvKpi3Label, binding.tvKpi3Value, p.kpi3);
        bindKpi(binding.tvKpi4Label, binding.tvKpi4Value, p.kpi4);
        binding.ivKpi4Trend.setVisibility((p.kpi4 != null && p.kpi4.showKpi4Trend) ? View.VISIBLE : View.GONE);

        boolean showChart = reportType.showComparisonChart
                && !p.chartSeries.isEmpty()
                && ExecutiveChartHelper.hasNonZeroData(p.chartSeries);
        binding.cardChart.setVisibility(showChart ? View.VISIBLE : View.GONE);
        if (showChart) {
            binding.tvChartTitle.setText(p.chartTitle);
            bindLegend(binding.pillLegend1, binding.tvLegend1, p.chartSeries.size() > 0 ? p.chartSeries.get(0) : null);
            bindLegend(binding.pillLegend2, binding.tvLegend2, p.chartSeries.size() > 1 ? p.chartSeries.get(1) : null);
            bindLegend(binding.pillLegend3, binding.tvLegend3, p.chartSeries.size() > 2 ? p.chartSeries.get(2) : null);
            ExecutiveChartHelper.renderAreaChart(this, binding.lineChartReport, p.chartLabels, p.chartSeries, cur);
        }

        boolean isEmpty = p.groups.isEmpty();
        binding.tvEmptyState.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        boolean compact = labels != null && !isEmpty && p.kpi1 != null;
        binding.toggleDetails.setVisibility(compact ? View.VISIBLE : View.GONE);
        binding.toggleDetails.setText(R.string.merchant_more);
        binding.llGroupsContainer.setVisibility(isEmpty || compact ? View.GONE : View.VISIBLE);
        binding.toggleDetails.setOnClickListener(view -> {
            boolean expand = binding.llGroupsContainer.getVisibility() != View.VISIBLE;
            binding.llGroupsContainer.setVisibility(expand ? View.VISIBLE : View.GONE);
            binding.toggleDetails.setText(expand ? R.string.merchant_less : R.string.merchant_more);
        });
        if (!isEmpty) {
            ExecutiveGroupViewBinder.bindGroups(this, binding.llGroupsContainer, p.groups, cur);
        } else {
            binding.llGroupsContainer.removeAllViews();
        }

        binding.tvFinalTotalLabel.setText(p.finalTotalLabel);
        if (reportType == ReportType.STOCK_LOW) {
            binding.tvFinalTotalAmount.setText(ExecutiveReportModels.formatQty(p.finalTotalAmount));
        } else {
            binding.tvFinalTotalAmount.setText(ExecutiveReportModels.formatCurrency(p.finalTotalAmount, cur));
        }

        if (p.showAmountInWords && Math.abs(p.amountInWordsValue) > 0.005) {
            try {
                String words = Tafqeet.toWords(this, Math.abs(p.amountInWordsValue));
                if (words != null && !words.trim().isEmpty()) {
                    int fmtRes = p.finalTotalAmount < -0.005
                            ? R.string.exec_rep_amount_words_loss : R.string.exec_rep_amount_words;
                    binding.tvAmountWords.setText(getString(fmtRes, words.trim()));
                    binding.tvAmountWords.setVisibility(View.VISIBLE);
                } else {
                    binding.tvAmountWords.setVisibility(View.GONE);
                }
            } catch (Exception ignored) {
                binding.tvAmountWords.setVisibility(View.GONE);
            }
        } else {
            binding.tvAmountWords.setVisibility(View.GONE);
        }
    }

    private void bindKpi(TextView labelTv, TextView valTv, @Nullable KpiItem item) {
        if (item == null) {
            labelTv.setText("");
            valTv.setText("-");
            return;
        }
        labelTv.setText(item.label);
        valTv.setText(item.valueText);
    }

    private void bindLegend(View pill, TextView tv, @Nullable ChartSeries s) {
        if (s == null) {
            pill.setVisibility(View.GONE);
        } else {
            pill.setVisibility(View.VISIBLE);
            tv.setText(s.label);
        }
    }

    private void handleExport(@NonNull ExportAction action) {
        if (currentPayload == null) return;
        ExecutiveReportBridge.ExportHandler handler = ExecutiveReportBridge.getExportHandler();
        if (handler != null) {
            handler.onExportFinancial(this, action, currentPayload, startMs, endMs);
        }
    }
}
