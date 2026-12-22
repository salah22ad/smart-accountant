package com.hpp.accountantpro.ui.reports.executive;

import android.content.Context;
import android.content.Intent;
import android.content.res.Configuration;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.util.Pair;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.databinding.ActivityExecutiveStatementBinding;
import com.hpp.accountantpro.ui.reports.ReportsViewModel;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.DatePreset;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ExportAction;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.StatementFilter;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.StatementPayload;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportsLiveBinder.PickerItem;
import com.hpp.accountantpro.utils.AppExecutors;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

public class ExecutiveStatementActivity extends AppCompatActivity {

    public static final String EXTRA_PARTNER_ID = "extra_partner_id";
    public static final String EXTRA_ACCOUNT_ID = "extra_account_id";
    public static final String EXTRA_ACCOUNT_NAME = "extra_account_name";
    public static final String EXTRA_ACCOUNT_CODE = "extra_account_code";
    public static final String EXTRA_ACCOUNT_PHONE = "extra_account_phone";
    public static final String EXTRA_CURRENCY = "extra_currency";
    public static final String EXTRA_FROM_DATE = "extra_from_date";
    public static final String EXTRA_TO_DATE = "extra_to_date";

    private ActivityExecutiveStatementBinding binding;
    private ExecutiveStatementAdapter adapter;
    private ReportsViewModel reportsViewModel;
    private final List<Partner> cachedPartners = new ArrayList<>();
    private final List<PickerItem> cachedAccounts = new ArrayList<>();
    private final AtomicInteger loadGen = new AtomicInteger(0);

    private StatementFilter currentFilter = StatementFilter.ALL;
    private long startMs = 0L;
    private long endMs = 0L;
    @Nullable private String partnerId;
    @Nullable private String accountId;
    private String currencySymbol = "";
    private StatementPayload currentPayload;
    private boolean autoPickerShown = false;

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

        String initialTitle = getIntent().getStringExtra(EXTRA_ACCOUNT_NAME);
        if (initialTitle != null && !initialTitle.trim().isEmpty()) {
            binding.tvAccountName.setText(initialTitle);
        }

        adapter = new ExecutiveStatementAdapter(this, (count, sumDr, sumCr, lastBal) -> {
            binding.tvEmptyState.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
            binding.rvStatement.setVisibility(count == 0 ? View.GONE : View.VISIBLE);
            binding.tvTableFooterSummary.setText(getString(
                    R.string.exec_rep_stmt_footer_summary,
                    ExecutiveReportModels.formatAmount(sumDr),
                    ExecutiveReportModels.formatAmount(sumCr),
                    ExecutiveReportModels.formatCurrency(lastBal, currencySymbol)));
        });
        binding.rvStatement.setLayoutManager(new LinearLayoutManager(this));
        binding.rvStatement.setAdapter(adapter);

        reportsViewModel = new ViewModelProvider(this).get(ReportsViewModel.class);
        reportsViewModel.getAllPartners().observe(this, list -> {
            cachedPartners.clear();
            if (list != null) cachedPartners.addAll(list);
            if (shouldAutoOpenPicker()) {
                autoPickerShown = true;
                binding.getRoot().post(this::openAccountOrPartnerPicker);
            }
        });
        AppExecutors.get().io().execute(() -> {
            List<PickerItem> accs = ExecutiveReportsLiveBinder.loadPickerAccountsSync(getApplicationContext());
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                cachedAccounts.clear();
                cachedAccounts.addAll(accs);
                if (shouldAutoOpenPicker()) {
                    autoPickerShown = true;
                    binding.getRoot().post(this::openAccountOrPartnerPicker);
                }
            });
        });

        bindClicks();
        binding.tvDateRange.setText(ExecutiveDateRangeHelper.formatRange(startMs, endMs));
        reloadStatement();
    }

    private boolean shouldAutoOpenPicker() {
        return !autoPickerShown
                && (partnerId == null || partnerId.trim().isEmpty())
                && (accountId == null || accountId.trim().isEmpty())
                && (!cachedPartners.isEmpty() || !cachedAccounts.isEmpty());
    }

    private void setupSystemBarsAndInsets() {
        WindowInsetsControllerCompat ctrl = WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (ctrl != null) {
            ctrl.setAppearanceLightStatusBars(false);
            boolean isNight = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                    == Configuration.UI_MODE_NIGHT_YES;
            ctrl.setAppearanceLightNavigationBars(!isNight);
        }
        final int hs = binding.headerContainer.getPaddingStart();
        final int ht = binding.headerContainer.getPaddingTop();
        final int he = binding.headerContainer.getPaddingEnd();
        final int hb = binding.headerContainer.getPaddingBottom();
        final int bs = binding.bottomActionBar.getPaddingStart();
        final int bt = binding.bottomActionBar.getPaddingTop();
        final int be = binding.bottomActionBar.getPaddingEnd();
        final int bb = binding.bottomActionBar.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            binding.headerContainer.setPaddingRelative(hs, ht + bars.top, he, hb);
            binding.bottomActionBar.setPaddingRelative(bs, bt, be, bb + bars.bottom);
            return insets;
        });
    }

    private void bindClicks() {
        binding.btnBack.setOnClickListener(v -> finish());
        binding.llAccountSelector.setOnClickListener(v -> openAccountOrPartnerPicker());
        binding.btnDateRange.setOnClickListener(v -> openCustomDatePicker());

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

    private void openAccountOrPartnerPicker() {
        if (isFinishing() || isDestroyed()) return;
        boolean hasPartners = !cachedPartners.isEmpty();
        boolean hasAccounts = !cachedAccounts.isEmpty();
        if (!hasPartners && !hasAccounts) {
            Toast.makeText(this, R.string.exec_rep_no_accounts, Toast.LENGTH_SHORT).show();
            return;
        }
        if (hasPartners && hasAccounts) {
            String[] tabs = {getString(R.string.exec_rep_tab_partners), getString(R.string.exec_rep_tab_accounts)};
            new MaterialAlertDialogBuilder(this)
                    .setTitle(R.string.exec_rep_pick_account)
                    .setItems(tabs, (d, which) -> {
                        if (which == 0) showPartnersDialog();
                        else showAccountsDialog();
                    }).show();
        } else if (hasPartners) {
            showPartnersDialog();
        } else {
            showAccountsDialog();
        }
    }

    private void showPartnersDialog() {
        String[] labels = new String[cachedPartners.size()];
        for (int i = 0; i < cachedPartners.size(); i++) {
            Partner pt = cachedPartners.get(i);
            labels[i] = (pt.name != null ? pt.name : "-")
                    + ((pt.phone != null && !pt.phone.trim().isEmpty()) ? (" (" + pt.phone.trim() + ")") : "");
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.exec_rep_tab_partners)
                .setItems(labels, (d, which) -> {
                    Partner chosen = cachedPartners.get(which);
                    partnerId = chosen.id;
                    accountId = chosen.accountId;
                    reloadStatement();
                }).show();
    }

    private void showAccountsDialog() {
        String[] labels = new String[cachedAccounts.size()];
        for (int i = 0; i < cachedAccounts.size(); i++) {
            labels[i] = cachedAccounts.get(i).displayName;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.exec_rep_tab_accounts)
                .setItems(labels, (d, which) -> {
                    PickerItem chosen = cachedAccounts.get(which);
                    partnerId = null;
                    accountId = chosen.accountId;
                    reloadStatement();
                }).show();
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
        long initStart = ExecutiveDateRangeHelper.localMillisToUtcPickerDay(startMs);
        long initEnd = ExecutiveDateRangeHelper.localMillisToUtcPickerDay(endMs);
        MaterialDatePicker<Pair<Long, Long>> picker = MaterialDatePicker.Builder.dateRangePicker()
                .setTitleText(R.string.exec_rep_select_range)
                .setSelection(new Pair<>(initStart, initEnd))
                .build();
        picker.addOnPositiveButtonClickListener(sel -> {
            if (sel != null && sel.first != null && sel.second != null) {
                startMs = ExecutiveDateRangeHelper.utcPickerDayToLocalMillis(sel.first, false);
                endMs = ExecutiveDateRangeHelper.utcPickerDayToLocalMillis(sel.second, true);
                binding.tvDateRange.setText(ExecutiveDateRangeHelper.formatRange(startMs, endMs));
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
        binding.tvBalanceBadge.setText(p.isDebitBalance
                ? R.string.exec_rep_stmt_debit_badge : R.string.exec_rep_stmt_credit_badge);
        binding.tvBalanceBadge.setBackgroundResource(p.isDebitBalance
                ? R.drawable.bg_exec_badge_positive : R.drawable.bg_exec_badge_negative);
        binding.tvBalanceBadge.setTextColor(ContextCompat.getColor(this,
                p.isDebitBalance ? R.color.exec_rep_positive : R.color.exec_rep_negative));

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
