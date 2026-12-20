package com.hpp.accountantpro.ui.reports;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.google.android.material.appbar.MaterialToolbar;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.reports.FinancialReports;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.Tafqeet;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * P3-4: financial reports screen. Direction follows the app language
 * (RTL for Arabic/Persian/Urdu, LTR otherwise). Every label comes from resources.
 */
public class FinancialReportsActivity extends BasicActivity {

    public static final String EXTRA_REPORT_INDEX = "extra_report_index";

    private FinancialReports reports;
    private LinearLayout containerRows;
    private TextView tvReportTitle;
    private TextView tvAmountWords;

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
        containerRows = findViewById(R.id.frContainerRows);
        tvReportTitle = findViewById(R.id.frReportTitle);
        tvAmountWords = findViewById(R.id.frAmountWords);
        ((TextView) findViewById(R.id.frPeriod)).setText(
                getString(R.string.fr_period_all, formatDate(System.currentTimeMillis())));

        com.google.android.material.chip.ChipGroup chips = findViewById(R.id.chipGroupReportType);
        if (chips != null) {
            chips.setOnCheckedStateChangeListener((group, checkedIds) -> {
                if (checkedIds == null || checkedIds.isEmpty()) return;
                int id = checkedIds.get(0);
                if (id == R.id.chipCashFlow) generate(1);
                else if (id == R.id.chipVat) generate(2);
                else if (id == R.id.chipProfits) generate(3);
                else if (id == R.id.chipExpenses) generate(4);
                else if (id == R.id.chipItemProfit) generate(5);
                else generate(0);
            });
        }

        if (getIntent() != null && getIntent().hasExtra(EXTRA_REPORT_INDEX)) {
            generate(getIntent().getIntExtra(EXTRA_REPORT_INDEX, 0));
        } else {
            generate(0);
        }
    }

    private void generate(final int which) {
        tvReportTitle.setText(R.string.fr_loading);
        containerRows.removeAllViews();
        tvAmountWords.setText("");
        new Thread(() -> {
            try {
                final long to = System.currentTimeMillis();
                final long from = 0L;
                final List<FinancialReports.SheetRow> rows;
                final int titleRes;
                if (which == 1) { rows = reports.cashFlow(from, to); titleRes = R.string.fr_cash_flow; }
                else if (which == 2) { rows = reports.vatReport(from, to); titleRes = R.string.fr_vat_report; }
                else if (which == 3) { rows = reports.profits(from, to); titleRes = R.string.fr_profits; }
                else if (which == 4) { rows = reports.expensesByAccount(from, to); titleRes = R.string.fr_report_exp_title; }
                else if (which == 5) { rows = reports.productProfit(from, to); titleRes = R.string.fr_report_pp_title; }
                else { rows = reports.balanceSheet(from, to); titleRes = R.string.fr_balance_sheet; }
                runOnUiThread(() -> render(rows, titleRes));
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(FinancialReportsActivity.this,
                        getString(R.string.fr_err_generic, String.valueOf(e.getMessage())),
                        Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void render(List<FinancialReports.SheetRow> rows, int titleRes) {
        tvReportTitle.setText(titleRes);
        containerRows.removeAllViews();
        double last = 0;
        if (rows != null) {
            for (FinancialReports.SheetRow r : rows) {
                containerRows.addView(buildRow(r));
                last = r.amount;
            }
        }
        tvAmountWords.setText(getString(R.string.fr_amount_in_words,
                Tafqeet.toWords(this, Math.abs(last))));
    }

    private View buildRow(FinancialReports.SheetRow row) {
        LinearLayout line = new LinearLayout(this);
        line.setOrientation(LinearLayout.HORIZONTAL);
        line.setPaddingRelative(0, dp(8), 0, dp(8));

        TextView label = new TextView(this);
        label.setText(row.label);
        label.setTextSize(row.total ? 15 : 14);
        if (row.total) label.setTypeface(label.getTypeface(), Typeface.BOLD);
        line.addView(label, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView amount = new TextView(this);
        amount.setText(String.format(Locale.US, "%,.2f", row.amount));
        amount.setTextSize(row.total ? 15 : 14);
        if (row.total) amount.setTypeface(amount.getTypeface(), Typeface.BOLD);
        amount.setPaddingRelative(dp(8), 0, 0, 0);
        line.addView(amount, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        return line;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private String formatDate(long ts) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(ts));
    }
}
