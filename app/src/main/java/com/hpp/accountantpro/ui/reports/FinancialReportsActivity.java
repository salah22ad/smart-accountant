package com.hpp.accountantpro.ui.reports;

import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.reports.FinancialReports;
import com.hpp.accountantpro.ui.base.BasicActivity;

import java.util.List;

/** P3-4: شاشة التقارير المالية — RTL للعربية وLTR لبقية اللغات (من الإعداد المحفوظ). */
public class FinancialReportsActivity extends BasicActivity {

    /** Batch 9: فتح الشاشة مباشرة على تقرير محدد (0=ميزانية، 1=تدفق، 2=ضريبة، 3=أرباح). */
    public static final String EXTRA_REPORT_INDEX = "extra_report_index";

    private FinancialReports reports;
    private TextView tvResult;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // P3-4: اتجاه الواجهة من لغة التطبيق المحفوظة
        boolean isArabic = "ar".equals(BasicActivity.getSavedLanguage(this));
        View decor = getWindow().getDecorView();
        decor.setLayoutDirection(isArabic ? View.LAYOUT_DIRECTION_RTL : View.LAYOUT_DIRECTION_LTR);
        decor.setTextDirection(isArabic ? View.TEXT_DIRECTION_RTL : View.TEXT_DIRECTION_LTR);

        reports = new FinancialReports(this, AppDatabase.getDatabase(getApplicationContext()));
        // Batch 9: التقرير المطلوب من القائمة (إن وُجد) يُفتح تلقائياً
        if (getIntent() != null && getIntent().hasExtra(EXTRA_REPORT_INDEX)) {
            final int requested = getIntent().getIntExtra(EXTRA_REPORT_INDEX, 0);
            tvResult.post(() -> generate(requested));
        }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        String[] titles = {getString(R.string.fr_balance_sheet), getString(R.string.fr_cash_flow),
                           getString(R.string.fr_vat_report), getString(R.string.fr_profits)};
        for (int i = 0; i < titles.length; i++) {
            final int idx = i;
            android.widget.Button b = new android.widget.Button(this);
            b.setText(titles[i]);
            b.setOnClickListener(v -> generate(idx));
            root.addView(b);
        }
        tvResult = new TextView(this);
        tvResult.setTypeface(android.graphics.Typeface.MONOSPACE);
        tvResult.setTextIsSelectable(true);
        ScrollView sc = new ScrollView(this);
        sc.addView(tvResult);
        root.addView(sc);
        setContentView(root);
    }

    private void generate(int which) {
        tvResult.setText(R.string.fr_loading);
        long to = System.currentTimeMillis(), from = 0L;
        new Thread(() -> {
            try {
                List<FinancialReports.SheetRow> rows;
                int titleRes;
                if (which == 0) { rows = reports.balanceSheet(from, to); titleRes = R.string.fr_balance_sheet; }
                else if (which == 1) { rows = reports.cashFlow(from, to); titleRes = R.string.fr_cash_flow; }
                else if (which == 2) { rows = reports.vatReport(from, to); titleRes = R.string.fr_vat_report; }
                else { rows = reports.profits(from, to); titleRes = R.string.fr_profits; }

                StringBuilder sb = new StringBuilder(getString(titleRes)).append("\n====================\n");
                for (FinancialReports.SheetRow r : rows)
                    sb.append(r.label).append(" : ")
                      .append(String.format(java.util.Locale.US, "%,.2f", r.amount)).append("\n");
                runOnUiThread(() -> tvResult.setText(sb.toString()));
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this,
                        getString(R.string.fr_err_generic, e.getMessage()), Toast.LENGTH_LONG).show());
            }
        }).start();
    }
}
