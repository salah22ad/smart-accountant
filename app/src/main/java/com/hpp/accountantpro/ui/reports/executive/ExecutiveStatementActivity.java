package com.hpp.accountantpro.ui.reports.executive;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.util.Pair;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.datepicker.MaterialDatePicker;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ActivityExecutiveStatementBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.DatePreset;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ExportAction;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.StatementFilter;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.StatementPayload;
import com.hpp.accountantpro.utils.AppExecutors;

import java.util.concurrent.atomic.AtomicInteger;

public class ExecutiveStatementActivity extends BasicActivity {

    public static final String EXTRA_PARTNER_ID = "extra_partner_id";
    public static final String EXTRA_ACCOUNT_ID = "extra_account_id";
    public static final String EXTRA_ACCOUNT_NAME = "extra_account_name";
    public static final String EXTRA_ACCOUNT_CODE = "extra_account_code";
    public static final String EXTRA_ACCOUNT_PHONE = "extra_account_phone";
    public static final String EXTRA_CURRENCY = "extra_currency";
    public static final String EXTRA_FROM_DATE = "extra_from_date";
    public static final String EXTRA_TO_DATE = "extra_to_date";

    private static final String TAG_ACCOUNT_PICKER = "stmt_account_picker";

    private ActivityExecutiveStatementBinding binding;
    private ExecutiveStatementAdapter adapter;
    private final AtomicInteger loadGen = new AtomicInteger(0);

    private StatementFilter currentFilter = StatementFilter.ALL;
    private boolean isAllTimeRange = false;
    private long startMs = 0L;
    private long endMs = 0L;
    @Nullable private String partnerId;
    @Nullable private String accountId;
    private String currencySymbol = "";
    private StatementPayload currentPayload;

    public static void start(@NonNull Context context,
                             @Nullable String accountId,
                             @Nullable String name,
                             @Nullable String code,
                             @Nullable String phone,
                             @Nullable String currency) {
        start(context, null, accountId, name, code, phone, currency, 0L, 0L);
    }

    public static void start(@NonNull Context context,
                             @Nullable String partnerId,
                             @Nullable String accountId,
                             @Nullable String name,
                             @Nullable String code,
                             @Nullable String phone,
                             @Nullable String currency,
                             long fromDate,
                             long toDate) {
        Intent i = new Intent(context, ExecutiveStatementActivity.class);
        i.putExtra(EXTRA_PARTNER_ID, partnerId);
        i.putExtra(EXTRA_ACCOUNT_ID, accountId);
        i.putExtra(EXTRA_ACCOUNT_NAME, name);
        i.putExtra(EXTRA_ACCOUNT_CODE, code);
        i.putExtra(EXTRA_ACCOUNT_PHONE, phone);
        i.putExtra(EXTRA_CURRENCY, currency);
        if (fromDate > 0L) i.putExtra(EXTRA_FROM_DATE, fromDate);
        if (toDate > 0L) i.putExtra(EXTRA_TO_DATE, toDate);
        context.startActivity(i);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ExecutiveReportsLiveBinder.ensureInstalled(getApplicationContext());
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivityExecutiveStatementBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setupSystemBarsAndInsets();

        partnerId = getIntent().getStringExtra(EXTRA_PARTNER_ID);
        accountId = getIntent().getStringExtra(EXTRA_ACCOUNT_ID);
        String extraCur = getIntent().getStringExtra(EXTRA_CURRENCY);
        currencySymbol = (extraCur != null && !extraCur.trim().isEmpty())
                ? extraCur.trim() : ExecutiveReportsLiveBinder.resolveCurrencySymbol(this);

        long[] defRange = ExecutiveDateRangeHelper.computeRange(DatePreset.THIS_MONTH);
        startMs = getIntent().getLongExtra(EXTRA_FROM_DATE, defRange[0]);
        endMs = getIntent().getLongExtra(EXTRA_TO_DATE, defRange[1]);
        if (endMs <= 0L) endMs = defRange[1];
        isAllTimeRange = (startMs <= 0L);

        String initialTitle = getIntent().getStringExtra(EXTRA_ACCOUNT_NAME);
        if (initialTitle != null && !initialTitle.trim().isEmpty()) {
            binding.tvAccountName.setText(initialTitle);
        }

        adapter = new ExecutiveStatementAdapter(this, (count, sumDr, sumCr, lastBal) -> {
            boolean hasTarget = hasSelectedTarget();
            binding.llEmptyState.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
            binding.rvStatement.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
            binding.tvEmptyState.setText(hasTarget
                    ? R.string.exec_rep_empty_data : R.string.exec_rep_empty_pick_hint);
            binding.btnEmptyPickAccount.setVisibility(!hasTarget ? View.VISIBLE : View.GONE);
            binding.tvTableFooterSummary.setText(getString(
                    R.string.exec_rep_stmt_footer_summary,
                    ExecutiveReportModels.formatAmount(sumDr),
                    ExecutiveReportModels.formatAmount(sumCr),
                    ExecutiveReportModels.formatCurrency(lastBal, currencySymbol)));
        });
        binding.rvStatement.setLayoutManager(new LinearLayoutManager(this));
        binding.rvStatement.setAdapter(adapter);

        bindClicks();
        updateRangeChipsUI();
        reloadStatement();

        // القدوم من شاشة التقارير بدون حساب محدد: افتح شيت اختيار الحساب مباشرة
        if (!hasSelectedTarget()) {
            binding.getRoot().post(this::openAccountOrPartnerPicker);
        }
    }

    private boolean hasSelectedTarget() {
        return (partnerId != null && !partnerId.trim().isEmpty())
                || (accountId != null && !accountId.trim().isEmpty());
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
        binding.llAccountSelector.setOnClickListener(v -> openAccountOrPartnerPicker());
        binding.btnEmptyPickAccount.setOnClickListener(v -> openAccountOrPartnerPicker());
        binding.btnDateRange.setOnClickListener(v -> openCustomDatePicker());

        binding.chipRangeAll.setOnClickListener(v -> {
            long[] r = ExecutiveDateRangeHelper.computeRange(DatePreset.ALL_TIME);
            startMs = r[0];
            endMs = r[1];
            isAllTimeRange = true;
            updateRangeChipsUI();
            reloadStatement();
        });
        binding.chipRangeMonth.setOnClickListener(v -> {
            long[] r = ExecutiveDateRangeHelper.computeRange(DatePreset.THIS_MONTH);
            startMs = r[0];
            endMs = r[1];
            isAllTimeRange = false;
            updateRangeChipsUI();
            reloadStatement();
        });

        binding.chipAll.setOnClickListener(v -> selectFilter(StatementFilter.ALL));
        binding.chipInvoices.setOnClickListener(v -> selectFilter(StatementFilter.INVOICE));
        binding.chipReceipts.setOnClickListener(v -> selectFilter(StatementFilter.RECEIPT));
        binding.chipPayments.setOnClickListener(v -> selectFilter(StatementFilter.PAYMENT));
        binding.chipJournals.setOnClickListener(v -> selectFilter(StatementFilter.JOURNAL));

        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {
                adapter.setSearchQuery(s != null ? s.toString() : "");
            }
            @Override public void afterTextChanged(Editable s) {}
        });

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

    private void updateRangeChipsUI() {
        styleChip(binding.chipRangeAll, isAllTimeRange);
        styleChip(binding.chipRangeMonth, !isAllTimeRange && startMs > 0L);
        binding.tvDateRange.setText(ExecutiveDateRangeHelper.formatRange(startMs, endMs));
    }

    private void openAccountOrPartnerPicker() {
        if (isFinishing() || isDestroyed()) return;
        if (getSupportFragmentManager().findFragmentByTag(TAG_ACCOUNT_PICKER) != null) return;
        AccountPickerBottomSheet sheet = AccountPickerBottomSheet.newInstance();
        sheet.setOnAccountPickListener(pickedId -> {
            partnerId = null;
            accountId = pickedId;
            reloadStatement();
        });
        sheet.show(getSupportFragmentManager(), TAG_ACCOUNT_PICKER);
    }

    private void selectFilter(@NonNull StatementFilter filter) {
        currentFilter = filter;
        styleChip(binding.chipAll, filter == StatementFilter.ALL);
        styleChip(binding.chipInvoices, filter == StatementFilter.INVOICE);
        styleChip(binding.chipReceipts, filter == StatementFilter.RECEIPT);
        styleChip(binding.chipPayments, filter == StatementFilter.PAYMENT);
        styleChip(binding.chipJournals, filter == StatementFilter.JOURNAL);
        adapter.setFilter(filter);
    }

    private void styleChip(TextView tv, boolean active) {
        tv.setBackgroundResource(active ? R.drawable.bg_exec_chip_active : R.drawable.bg_exec_chip_inactive);
        tv.setTextColor(ContextCompat.getColor(this,
                active ? R.color.exec_rep_on_primary : R.color.exec_rep_text_primary));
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
                isAllTimeRange = false;
                updateRangeChipsUI();
                reloadStatement();
            }
        });
        picker.show(getSupportFragmentManager(), "exec_stmt_range");
    }

    private void reloadStatement() {
        final int token = loadGen.incrementAndGet();
        final String reqPartner = partnerId;
        final String reqAccount = accountId;
        final long reqStart = startMs;
        final long reqEnd = endMs;
        final Context appCtx = getApplicationContext();

        binding.progressBar.setVisibility(View.VISIBLE);
        AppExecutors.get().io().execute(() -> {
            ExecutiveReportBridge.StatementDataProvider provider = ExecutiveReportBridge.getStatementDataProvider();
            StatementPayload payload = (provider != null)
                    ? provider.load(appCtx, reqPartner, reqAccount, reqStart, reqEnd)
                    : null;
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

    private void renderPayload(@NonNull StatementPayload p) {
        currencySymbol = !p.currencySymbol.isEmpty() ? p.currencySymbol : currencySymbol;
        binding.tvAccountName.setText(p.accountName);
        binding.tvAccountMeta.setText(getString(
                R.string.exec_rep_subtitle_account,
                p.accountCode.isEmpty() ? "-" : p.accountCode,
                p.accountPhone.isEmpty() ? "-" : p.accountPhone,
                currencySymbol));
        binding.tvDemoBadge.setVisibility(p.isPreviewData ? View.VISIBLE : View.GONE);

        binding.tvCurrentBalance.setText(ExecutiveReportModels.formatCurrency(p.currentBalance, currencySymbol));
        if (!hasSelectedTarget()) {
            binding.tvBalanceBadge.setVisibility(View.GONE);
        } else if (Math.abs(p.currentBalance) < 0.005) {
            binding.tvBalanceBadge.setVisibility(View.VISIBLE);
            binding.tvBalanceBadge.setText(R.string.exec_rep_badge_balanced);
            binding.tvBalanceBadge.setBackgroundResource(R.drawable.bg_exec_badge_info);
            binding.tvBalanceBadge.setTextColor(ContextCompat.getColor(this, R.color.exec_rep_info));
        } else {
            binding.tvBalanceBadge.setVisibility(View.VISIBLE);
            binding.tvBalanceBadge.setText(p.isDebitBalance
                    ? R.string.exec_rep_stmt_debit_badge : R.string.exec_rep_stmt_credit_badge);
            binding.tvBalanceBadge.setBackgroundResource(p.isDebitBalance
                    ? R.drawable.bg_exec_badge_positive : R.drawable.bg_exec_badge_negative);
            binding.tvBalanceBadge.setTextColor(ContextCompat.getColor(this,
                    p.isDebitBalance ? R.color.exec_rep_positive : R.color.exec_rep_negative));
        }

        binding.tvTotalDebit.setText(ExecutiveReportModels.formatCurrency(p.totalDebit, currencySymbol));
        binding.tvTotalCredit.setText(ExecutiveReportModels.formatCurrency(p.totalCredit, currencySymbol));
        binding.tvOpeningBalance.setText(ExecutiveReportModels.formatCurrency(p.openingBalance, currencySymbol));
        binding.tvTxCount.setText(getString(R.string.exec_rep_stmt_tx_unit, p.entries.size()));

        adapter.setEntries(p.entries);
    }

    private void handleExport(@NonNull ExportAction action) {
        if (currentPayload == null) return;
        ExecutiveReportBridge.ExportHandler handler = ExecutiveReportBridge.getExportHandler();
        if (handler != null) {
            handler.onExportStatement(this, action, currentPayload, startMs, endMs);
        }
    }
}
