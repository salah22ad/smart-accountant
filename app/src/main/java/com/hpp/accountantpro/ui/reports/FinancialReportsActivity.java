package com.hpp.accountantpro.ui.reports;

import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.util.Pair;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.ReportsDao;
import com.hpp.accountantpro.reports.FinancialReports;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.AppExecutors;
import com.hpp.accountantpro.utils.PdfReportManager;
import com.hpp.accountantpro.utils.Tafqeet;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class FinancialReportsActivity extends BasicActivity {

    public static final String EXTRA_REPORT_INDEX = "extra_report_index";
    public static final String EXTRA_FROM_DATE = "extra_from_date";
    public static final String EXTRA_TO_DATE = "extra_to_date";

    public static final int REPORT_BALANCE_SHEET = 0;
    public static final int REPORT_CASH_FLOW = 1;
    public static final int REPORT_VAT = 2;
    public static final int REPORT_PROFITS = 3;
    public static final int REPORT_EXPENSES = 4;
    public static final int REPORT_PRODUCT_PROFIT = 5;
    public static final int REPORT_INCOME_STATEMENT = 6;
    public static final int REPORT_TRIAL_BALANCE = 7;
    public static final int REPORT_SALES_CUSTOMER = 8;
    public static final int REPORT_SALES_ITEM = 9;
    public static final int REPORT_PURCHASE_SUPPLIER = 10;
    public static final int REPORT_PURCHASE_ITEM = 11;
    public static final int REPORT_STOCK_VALUATION = 12;
    public static final int REPORT_STOCK_LOW = 13;

    private static class DisplayRow {
        final String col1, col2, col3;
        final double n2, n3;
        final boolean total;
        DisplayRow(String col1, String col2, String col3, double n2, double n3, boolean total) {
            this.col1 = col1 != null ? col1 : "-";
            this.col2 = col2 != null ? col2 : "";
            this.col3 = col3 != null ? col3 : "0.00";
            this.n2 = n2;
            this.n3 = n3;
            this.total = total;
        }
    }

    private FinancialReports reports;
    private ReportsViewModel reportsViewModel;
    private HorizontalScrollView scrollChips;
    private ChipGroup chipGroupReportType, chipGroupPeriod;
    private LinearLayout containerRows;
    private TextView tvReportTitle, tvPeriod, tvHeaderCol1, tvHeaderCol2, tvHeaderCol3, tvEmptyView, tvAmountWords;

    private int activeReport = REPORT_BALANCE_SHEET;
    private long fromDate = 0L;
    private long toDate = System.currentTimeMillis();
    private boolean isAllPeriod = true;
    private boolean suppressReportChipEvent = false;
    private boolean suppressPeriodChipEvent = false;

    private List<DisplayRow> lastRenderedRows = new ArrayList<>();
    private String lastTitleText = "";
    private String[] lastHeaders = new String[3];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_financial_reports);

        View root = findViewById(R.id.frRoot);
        View topBar = findViewById(R.id.topBar);
        MaterialToolbar toolbar = topBar != null ? topBar.findViewById(R.id.toolbar) : null;
        if (root != null && topBar != null && toolbar != null) {
            initFloatingToolbar(root, topBar, toolbar,
                    getString(R.string.menu_financial_reports), R.drawable.ic_back_arrow, null);
            root.setLayoutDirection(getResources().getConfiguration().getLayoutDirection());
        }

        reports = new FinancialReports(this, AppDatabase.getDatabase(getApplicationContext()));
        reportsViewModel = new ViewModelProvider(this).get(ReportsViewModel.class);

        scrollChips = findViewById(R.id.frScrollChips);
        chipGroupReportType = findViewById(R.id.chipGroupReportType);
        chipGroupPeriod = findViewById(R.id.frChipGroupPeriod);
        containerRows = findViewById(R.id.frContainerRows);
        tvReportTitle = findViewById(R.id.frReportTitle);
        tvPeriod = findViewById(R.id.frPeriod);
        tvHeaderCol1 = findViewById(R.id.frHeaderCol1);
        tvHeaderCol2 = findViewById(R.id.frHeaderCol2);
        tvHeaderCol3 = findViewById(R.id.frHeaderCol3);
        tvEmptyView = findViewById(R.id.frEmptyView);
        tvAmountWords = findViewById(R.id.frAmountWords);

        findViewById(R.id.frBtnExportPdf).setOnClickListener(v -> exportCurrentPdf());
        tvPeriod.setOnClickListener(v -> showDateRangePicker());

        if (getIntent() != null) {
            activeReport = getIntent().getIntExtra(EXTRA_REPORT_INDEX, REPORT_BALANCE_SHEET);
            if (activeReport < 0 || activeReport > REPORT_STOCK_LOW) activeReport = REPORT_BALANCE_SHEET;
            if (getIntent().hasExtra(EXTRA_FROM_DATE) && getIntent().hasExtra(EXTRA_TO_DATE)) {
                long f = getIntent().getLongExtra(EXTRA_FROM_DATE, 0L);
                long t = getIntent().getLongExtra(EXTRA_TO_DATE, System.currentTimeMillis());
                if (t >= f) {
                    fromDate = f;
                    toDate = t;
                    isAllPeriod = (f <= 0L);
                }
            }
        }

        setupListeners();
        syncCheckedReportChip(activeReport);
        if (!isAllPeriod && chipGroupPeriod != null) {
            suppressPeriodChipEvent = true;
            chipGroupPeriod.clearCheck();
            suppressPeriodChipEvent = false;
        }
        updatePeriodText();
        generate(activeReport);
    }

    private void setupListeners() {
        if (chipGroupReportType != null) {
            chipGroupReportType.setOnCheckedStateChangeListener((group, checkedIds) -> {
                if (suppressReportChipEvent || checkedIds == null || checkedIds.isEmpty()) return;
                activeReport = reportIndexForChip(checkedIds.get(0));
                generate(activeReport);
            });
        }
        if (chipGroupPeriod != null) {
            chipGroupPeriod.setOnCheckedStateChangeListener((group, checkedIds) -> {
                if (suppressPeriodChipEvent || checkedIds == null || checkedIds.isEmpty()) return;
                applyPeriodChip(checkedIds.get(0));
                generate(activeReport);
            });
        }
    }

    private void syncCheckedReportChip(int idx) {
        if (chipGroupReportType == null) return;
        int chipId = chipIdForReport(idx);
        suppressReportChipEvent = true;
        chipGroupReportType.check(chipId);
        suppressReportChipEvent = false;
        if (scrollChips != null) {
            Chip chip = findViewById(chipId);
            if (chip != null) {
                scrollChips.post(() -> scrollChips.smoothScrollTo(Math.max(0, chip.getLeft() - dp(16)), 0));
            }
        }
    }

    private int chipIdForReport(int idx) {
        switch (idx) {
            case REPORT_CASH_FLOW: return R.id.chipCashFlow;
            case REPORT_VAT: return R.id.chipVat;
            case REPORT_PROFITS: return R.id.chipProfits;
            case REPORT_EXPENSES: return R.id.chipExpenses;
            case REPORT_PRODUCT_PROFIT: return R.id.chipItemProfit;
            case REPORT_INCOME_STATEMENT: return R.id.chipIncomeStatement;
            case REPORT_TRIAL_BALANCE: return R.id.chipTrialBalance;
            case REPORT_SALES_CUSTOMER: return R.id.chipSalesCustomer;
            case REPORT_SALES_ITEM: return R.id.chipSalesItem;
            case REPORT_PURCHASE_SUPPLIER: return R.id.chipPurchaseSupplier;
            case REPORT_PURCHASE_ITEM: return R.id.chipPurchaseItem;
            case REPORT_STOCK_VALUATION: return R.id.chipStockValuation;
            case REPORT_STOCK_LOW: return R.id.chipStockLow;
            case REPORT_BALANCE_SHEET:
            default: return R.id.chipBalanceSheet;
        }
    }

    private int reportIndexForChip(int chipId) {
        if (chipId == R.id.chipCashFlow) return REPORT_CASH_FLOW;
        if (chipId == R.id.chipVat) return REPORT_VAT;
        if (chipId == R.id.chipProfits) return REPORT_PROFITS;
        if (chipId == R.id.chipExpenses) return REPORT_EXPENSES;
        if (chipId == R.id.chipItemProfit) return REPORT_PRODUCT_PROFIT;
        if (chipId == R.id.chipIncomeStatement) return REPORT_INCOME_STATEMENT;
        if (chipId == R.id.chipTrialBalance) return REPORT_TRIAL_BALANCE;
        if (chipId == R.id.chipSalesCustomer) return REPORT_SALES_CUSTOMER;
        if (chipId == R.id.chipSalesItem) return REPORT_SALES_ITEM;
        if (chipId == R.id.chipPurchaseSupplier) return REPORT_PURCHASE_SUPPLIER;
        if (chipId == R.id.chipPurchaseItem) return REPORT_PURCHASE_ITEM;
        if (chipId == R.id.chipStockValuation) return REPORT_STOCK_VALUATION;
        if (chipId == R.id.chipStockLow) return REPORT_STOCK_LOW;
        return REPORT_BALANCE_SHEET;
    }

    private void applyPeriodChip(int chipId) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 23);
        cal.set(Calendar.MINUTE, 59);
        cal.set(Calendar.SECOND, 59);
        cal.set(Calendar.MILLISECOND, 999);
        toDate = cal.getTimeInMillis();

        if (chipId == R.id.frChipAll) {
            fromDate = 0L;
            isAllPeriod = true;
        } else {
            isAllPeriod = false;
            cal.set(Calendar.HOUR_OF_DAY, 0);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            if (chipId == R.id.frChipWeek) {
                int firstDay = cal.getFirstDayOfWeek();
                int guard = 0;
                while (cal.get(Calendar.DAY_OF_WEEK) != firstDay && guard < 7) {
                    cal.add(Calendar.DAY_OF_YEAR, -1);
                    guard++;
                }
            } else if (chipId == R.id.frChipMonth) {
                cal.set(Calendar.DAY_OF_MONTH, 1);
            } else if (chipId == R.id.frChipYear) {
                cal.set(Calendar.DAY_OF_YEAR, 1);
            }
            fromDate = cal.getTimeInMillis();
        }
        updatePeriodText();
    }

    private void showDateRangePicker() {
        long initFrom = fromDate > 0L ? fromDate : System.currentTimeMillis();
        MaterialDatePicker<Pair<Long, Long>> picker = MaterialDatePicker.Builder.dateRangePicker()
                .setTitleText(getString(R.string.title_select_report_period))
                .setSelection(new Pair<>(initFrom, toDate))
                .build();
        picker.addOnPositiveButtonClickListener(sel -> {
            if (sel != null && sel.first != null && sel.second != null) {
                fromDate = utcPickerDayToLocalMillis(sel.first, false);
                toDate = utcPickerDayToLocalMillis(sel.second, true);
                isAllPeriod = false;
                if (chipGroupPeriod != null) {
                    suppressPeriodChipEvent = true;
                    chipGroupPeriod.clearCheck();
                    suppressPeriodChipEvent = false;
                }
                updatePeriodText();
                generate(activeReport);
            }
        });
        picker.show(getSupportFragmentManager(), "FR_DATE_PICKER");
    }

    private long utcPickerDayToLocalMillis(long utcMillis, boolean endOfDay) {
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.setTimeInMillis(utcMillis);
        Calendar local = Calendar.getInstance();
        local.set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH),
                endOfDay ? 23 : 0, endOfDay ? 59 : 0, endOfDay ? 59 : 0);
        local.set(Calendar.MILLISECOND, endOfDay ? 999 : 0);
        return local.getTimeInMillis();
    }

    private void updatePeriodText() {
        if (tvPeriod == null) return;
        if (isAllPeriod || fromDate <= 0L) {
            tvPeriod.setText(getString(R.string.fr_period_all, formatDate(toDate)));
        } else {
            tvPeriod.setText(getString(R.string.sc_period, formatDate(fromDate), formatDate(toDate)));
        }
    }

    private void generate(final int which) {
        tvReportTitle.setText(R.string.fr_loading);
        containerRows.removeAllViews();
        tvEmptyView.setVisibility(View.GONE);
        tvAmountWords.setText("");

        final long from = isAllPeriod ? 0L : fromDate;
        final long to = toDate;

        AppExecutors.get().io().execute(() -> {
            try {
                final int titleRes;
                final boolean threeColumns;
                final String[] headers;
                final List<DisplayRow> displayRows = new ArrayList<>();
                boolean showWords = true;
                double wordsAmount = 0.0;

                if (which <= REPORT_PRODUCT_PROFIT) {
                    threeColumns = false;
                    List<FinancialReports.SheetRow> sRows;
                    if (which == REPORT_CASH_FLOW) { sRows = reports.cashFlow(from, to); titleRes = R.string.fr_cash_flow; }
                    else if (which == REPORT_VAT) { sRows = reports.vatReport(from, to); titleRes = R.string.fr_vat_report; }
                    else if (which == REPORT_PROFITS) { sRows = reports.profits(from, to); titleRes = R.string.fr_profits; }
                    else if (which == REPORT_EXPENSES) { sRows = reports.expensesByAccount(from, to); titleRes = R.string.fr_report_exp_title; }
                    else if (which == REPORT_PRODUCT_PROFIT) { sRows = reports.productProfit(from, to); titleRes = R.string.fr_report_pp_title; }
                    else { sRows = reports.balanceSheet(from, to); titleRes = R.string.fr_balance_sheet; }
                    headers = new String[]{getString(R.string.description), "", getString(R.string.total_amount)};
                    if (sRows != null) {
                        for (FinancialReports.SheetRow r : sRows) {
                            displayRows.add(new DisplayRow(r.label, "", fmt(r.amount), 0.0, r.amount, r.total));
                            wordsAmount = r.amount;
                        }
                    }
                } else {
                    String typeKey;
                    boolean addSumRow = true;
                    switch (which) {
                        case REPORT_INCOME_STATEMENT:
                            typeKey = "INCOME_STATEMENT";
                            titleRes = R.string.report_income_statement_title;
                            headers = new String[]{getString(R.string.col_account), getString(R.string.col_count), getString(R.string.col_value)};
                            addSumRow = false;
                            break;
                        case REPORT_TRIAL_BALANCE:
                            typeKey = "TRIAL_BALANCE";
                            titleRes = R.string.trial_balance;
                            headers = new String[]{getString(R.string.col_account), getString(R.string.debit_short), getString(R.string.credit_short_label)};
                            addSumRow = false;
                            break;
                        case REPORT_SALES_CUSTOMER:
                            typeKey = "SALES_CUSTOMER";
                            titleRes = R.string.report_sales_by_customer_title;
                            headers = new String[]{getString(R.string.col_customer), getString(R.string.col_invoices), getString(R.string.total)};
                            break;
                        case REPORT_SALES_ITEM:
                            typeKey = "SALES_ITEM";
                            titleRes = R.string.report_sales_by_item_title;
                            headers = new String[]{getString(R.string.col_item), getString(R.string.quantity), getString(R.string.total)};
                            break;
                        case REPORT_PURCHASE_SUPPLIER:
                            typeKey = "PURCHASE_SUPPLIER";
                            titleRes = R.string.report_purchases_by_supplier_title;
                            headers = new String[]{getString(R.string.col_supplier), getString(R.string.col_invoices), getString(R.string.total)};
                            break;
                        case REPORT_PURCHASE_ITEM:
                            typeKey = "PURCHASE_ITEM";
                            titleRes = R.string.report_purchases_by_item_title;
                            headers = new String[]{getString(R.string.col_item), getString(R.string.quantity), getString(R.string.total)};
                            break;
                        case REPORT_STOCK_VALUATION:
                            typeKey = "STOCK_VALUATION";
                            titleRes = R.string.report_stock_valuation_title;
                            headers = new String[]{getString(R.string.col_item), getString(R.string.col_available), getString(R.string.col_value)};
                            break;
                        case REPORT_STOCK_LOW:
                        default:
                            typeKey = "STOCK_LOW";
                            titleRes = R.string.report_low_stock_title;
                            headers = new String[]{getString(R.string.col_item), getString(R.string.col_current), getString(R.string.col_minimum)};
                            addSumRow = false;
                            showWords = false;
                            break;
                    }
                    threeColumns = true;
                    List<ReportsDao.ReportRow> rows = reportsViewModel.fetchReportDataSync(typeKey, from, to);
                    double sum2 = 0.0, sum3 = 0.0;
                    if (rows != null) {
                        for (ReportsDao.ReportRow r : rows) {
                            boolean isSummaryLine = (which == REPORT_INCOME_STATEMENT && r.count == 0);
                            displayRows.add(new DisplayRow(
                                    r.name,
                                    fmtCount(r.count, which == REPORT_TRIAL_BALANCE),
                                    fmt(r.total),
                                    r.count,
                                    r.total,
                                    isSummaryLine
                            ));
                            sum2 += r.count;
                            sum3 += r.total;
                            if (which == REPORT_INCOME_STATEMENT) wordsAmount = r.total;
                        }
                    }
                    if (!displayRows.isEmpty()) {
                        if (which == REPORT_TRIAL_BALANCE) {
                            displayRows.add(new DisplayRow(getString(R.string.total), fmt(sum2), fmt(sum3), sum2, sum3, true));
                            wordsAmount = sum2;
                        } else if (addSumRow) {
                            displayRows.add(new DisplayRow(getString(R.string.total), fmtCount(sum2, false), fmt(sum3), sum2, sum3, true));
                            wordsAmount = sum3;
                        }
                    }
                }

                final boolean finalShowWords = showWords && !displayRows.isEmpty();
                final double finalWordsAmount = wordsAmount;
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    render(displayRows, titleRes, headers, threeColumns, finalShowWords, finalWordsAmount);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    Toast.makeText(FinancialReportsActivity.this,
                            getString(R.string.fr_err_generic, String.valueOf(e.getMessage())),
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void render(List<DisplayRow> rows, int titleRes, String[] headers,
                        boolean threeColumns, boolean showWords, double wordsAmount) {
        lastTitleText = getString(titleRes);
        lastHeaders = headers;
        lastRenderedRows = rows != null ? rows : new ArrayList<>();

        tvReportTitle.setText(lastTitleText);
        tvHeaderCol1.setText(headers[0]);
        if (threeColumns) {
            tvHeaderCol2.setVisibility(View.VISIBLE);
            tvHeaderCol2.setText(headers[1]);
        } else {
            tvHeaderCol2.setVisibility(View.GONE);
        }
        tvHeaderCol3.setText(headers[2]);

        containerRows.removeAllViews();
        if (lastRenderedRows.isEmpty()) {
            tvEmptyView.setVisibility(View.VISIBLE);
            tvAmountWords.setVisibility(View.GONE);
            return;
        }
        tvEmptyView.setVisibility(View.GONE);

        int dividerColor = ContextCompat.getColor(this, R.color.divider_color);
        for (int i = 0; i < lastRenderedRows.size(); i++) {
            containerRows.addView(buildRow(lastRenderedRows.get(i), threeColumns));
            if (i < lastRenderedRows.size() - 1) {
                View div = new View(this);
                div.setBackgroundColor(dividerColor);
                containerRows.addView(div, new LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT, 1));
            }
        }

        if (showWords) {
            tvAmountWords.setVisibility(View.VISIBLE);
            tvAmountWords.setText(getString(R.string.fr_amount_in_words,
                    Tafqeet.toWords(this, Math.abs(wordsAmount))));
        } else {
            tvAmountWords.setVisibility(View.GONE);
        }
    }

    private View buildRow(DisplayRow row, boolean threeColumns) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setGravity(Gravity.CENTER_VERTICAL);
        line.setPaddingRelative(0, dp(9), 0, dp(9));

        int primaryColor = ContextCompat.getColor(this, R.color.primary_color);
        int textColor = ContextCompat.getColor(this, R.color.primary_text_color);
        int mutedColor = ContextCompat.getColor(this, R.color.secondary_text_color);

        TextView c1 = new TextView(this);
        c1.setText(row.col1);
        c1.setTextSize(row.total ? 14 : 13);
        c1.setTextColor(row.total ? primaryColor : textColor);
        if (row.total) c1.setTypeface(c1.getTypeface(), Typeface.BOLD);
        line.addView(c1, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.5f));

        if (threeColumns) {
            TextView c2 = new TextView(this);
            c2.setText(row.col2);
            c2.setTextSize(row.total ? 13 : 12.5f);
            c2.setGravity(Gravity.CENTER);
            c2.setTextColor(row.total ? primaryColor : mutedColor);
            if (row.total) c2.setTypeface(c2.getTypeface(), Typeface.BOLD);
            line.addView(c2, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.85f));
        }

        TextView c3 = new TextView(this);
        c3.setText(row.col3);
        c3.setTextSize(row.total ? 14 : 13);
        c3.setGravity(Gravity.END);
        c3.setTextColor(row.total ? primaryColor : textColor);
        if (row.total) c3.setTypeface(c3.getTypeface(), Typeface.BOLD);
        line.addView(c3, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.95f));

        return line;
    }

    private void exportCurrentPdf() {
        if (lastRenderedRows == null || lastRenderedRows.isEmpty()) {
            Toast.makeText(this, R.string.msg_no_data_to_export, Toast.LENGTH_SHORT).show();
            return;
        }
        final String title = lastTitleText;
        final String[] headers = lastHeaders.clone();
        final List<ReportsDao.ReportRow> pdfRows = new ArrayList<>();
        for (DisplayRow dr : lastRenderedRows) {
            ReportsDao.ReportRow rr = new ReportsDao.ReportRow();
            rr.name = dr.col1;
            rr.count = dr.n2;
            rr.total = dr.n3;
            pdfRows.add(rr);
        }
        String[] paperOptions = new String[] {
                getString(R.string.paper_size_a4),
                getString(R.string.paper_size_a5)
        };
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.title_select_paper_size)
                .setItems(paperOptions, (dialog, which) -> {
                    PdfReportManager.PaperSize selectedSize = (which == 1)
                            ? PdfReportManager.PaperSize.A5 : PdfReportManager.PaperSize.A4;
                    AppExecutors.get().io().execute(() -> {
                        File pdf = new PdfReportManager(getApplicationContext()).createReportPdfFile(title, headers, pdfRows, selectedSize);
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || pdf == null) return;
                try {
                    Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", pdf);
                    Intent intent = new Intent(Intent.ACTION_VIEW);
                    intent.setDataAndType(uri, "application/pdf");
                    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(intent, getString(R.string.title_open_report)));
                } catch (Exception e) {
                    Toast.makeText(this, getString(R.string.err_export_failed, e.getMessage()), Toast.LENGTH_SHORT).show();
                }
            });
        });
                }).show();
    }

    private String fmt(double val) { return String.format(Locale.US, "%,.2f", val); }
    private String fmtCount(double val, boolean money) {
        if (money) return fmt(val);
        return Math.abs(val - Math.rint(val)) < 0.001
                ? String.format(Locale.US, "%d", Math.round(val))
                : String.format(Locale.US, "%.2f", val);
    }
    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    private String formatDate(long ts) { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(ts)); }
}
