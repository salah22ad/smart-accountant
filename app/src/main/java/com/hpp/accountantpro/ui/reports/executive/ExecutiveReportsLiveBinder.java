package com.hpp.accountantpro.ui.reports.executive;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.JournalDao;
import com.hpp.accountantpro.data.dao.ReportsDao;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.Voucher;
import com.hpp.accountantpro.data.models.LedgerLineItem;
import com.hpp.accountantpro.data.models.TransactionRow;
import com.hpp.accountantpro.data.models.TrialBalanceRow;
import com.hpp.accountantpro.reports.FinancialReports;
import com.hpp.accountantpro.ui.reports.FinancialReportsActivity;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveDateRangeHelper.Bucket;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ChartSeries;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.DatePreset;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ExportAction;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.FinancialReportPayload;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.KpiItem;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ReportGroup;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ReportLineItem;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.ReportType;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.StatementEntry;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.StatementFilter;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportModels.StatementPayload;
import com.hpp.accountantpro.ui.settings.PrintSettingsActivity;
import com.hpp.accountantpro.utils.AppExecutors;
import com.hpp.accountantpro.utils.ExportHelper;
import com.hpp.accountantpro.utils.PdfReportManager;
import com.hpp.accountantpro.utils.ThermalPrinterManager;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class ExecutiveReportsLiveBinder {

    public static class PickerItem {
        @Nullable public final String partnerId;
        @Nullable public final String accountId;
        public final String displayName;
        public final String code;
        public final String phone;
        public int level = 0;
        public boolean isLeaf = false;
        public String nature = "";
        public double balance = 0.0;

        public PickerItem(@Nullable String partnerId, @Nullable String accountId,
                          String displayName, String code, String phone) {
            this.partnerId = partnerId;
            this.accountId = accountId;
            this.displayName = displayName != null ? displayName : "";
            this.code = code != null ? code : "";
            this.phone = phone != null ? phone : "";
        }
    }

    private static volatile boolean INSTALLED = false;

    private ExecutiveReportsLiveBinder() {}

    public static void ensureInstalled(@NonNull Context context) {
        if (INSTALLED && ExecutiveReportBridge.getFinancialDataProvider() != null
                && ExecutiveReportBridge.getStatementDataProvider() != null
                && ExecutiveReportBridge.getExportHandler() != null) {
            return;
        }
        synchronized (ExecutiveReportsLiveBinder.class) {
            ExecutiveReportBridge.setFinancialDataProvider(ExecutiveReportsLiveBinder::loadFinancialReport);
            ExecutiveReportBridge.setStatementDataProvider(ExecutiveReportsLiveBinder::loadStatement);
            ExecutiveReportBridge.setExportHandler(new LiveExportHandler());
            INSTALLED = true;
        }
    }

    public static void openFinancialReport(@NonNull Context context, int frIndex, long fromDate, long toDate) {
        openFinancialReport(context, frIndex, fromDate, toDate, true);
    }

    public static void openFinancialReport(@NonNull Context context, int frIndex,
                                           long fromDate, long toDate, boolean respectCallerRange) {
        ensureInstalled(context);
        ReportType type = mapFromLegacyIndex(frIndex);
        if (type.showComparisonChart && !respectCallerRange) {
            ExecutiveFinancialReportActivity.start(context, type, resolveCurrencySymbol(context));
        } else {
            ExecutiveFinancialReportActivity.start(context, type, resolveCurrencySymbol(context),
                    fromDate, toDate, respectCallerRange);
        }
    }

    public static void openFinancialReport(@NonNull Context context, int frIndex) {
        ensureInstalled(context);
        ReportType type = mapFromLegacyIndex(frIndex);
        ExecutiveFinancialReportActivity.start(context, type, resolveCurrencySymbol(context));
    }

    public static void openStatement(@NonNull Context context,
                                     @Nullable String partnerId,
                                     @Nullable String accountId,
                                     @Nullable String title) {
        ensureInstalled(context);
        ExecutiveStatementActivity.start(context, partnerId, accountId, title, null, null,
                resolveCurrencySymbol(context), 0L, 0L);
    }

    public static void openStatement(@NonNull Context context,
                                     @Nullable String partnerId,
                                     @Nullable String accountId,
                                     @Nullable String title,
                                     long fromDate,
                                     long toDate) {
        ensureInstalled(context);
        ExecutiveStatementActivity.start(context, partnerId, accountId, title, null, null,
                resolveCurrencySymbol(context), fromDate, toDate);
    }

    @NonNull
    public static ReportType mapFromLegacyIndex(int idx) {
        switch (idx) {
            case FinancialReportsActivity.REPORT_BALANCE_SHEET: return ReportType.BALANCE_SHEET;
            case FinancialReportsActivity.REPORT_CASH_FLOW: return ReportType.CASHFLOW_IN_OUT;
            case FinancialReportsActivity.REPORT_VAT: return ReportType.TAX_REPORT;
            case FinancialReportsActivity.REPORT_PROFITS: return ReportType.PROFIT_ZAKAT_TAX;
            case FinancialReportsActivity.REPORT_EXPENSES: return ReportType.EXPENSES_SUMMARY;
            case FinancialReportsActivity.REPORT_PRODUCT_PROFIT: return ReportType.PRODUCT_PROFIT;
            case FinancialReportsActivity.REPORT_INCOME_STATEMENT: return ReportType.INCOME_STATEMENT;
            case FinancialReportsActivity.REPORT_TRIAL_BALANCE: return ReportType.TRIAL_BALANCE;
            case FinancialReportsActivity.REPORT_SALES_CUSTOMER: return ReportType.SALES_CUSTOMER;
            case FinancialReportsActivity.REPORT_SALES_ITEM: return ReportType.SALES_ITEM;
            case FinancialReportsActivity.REPORT_PURCHASE_SUPPLIER: return ReportType.PURCHASE_SUPPLIER;
            case FinancialReportsActivity.REPORT_PURCHASE_ITEM: return ReportType.PURCHASE_ITEM;
            case FinancialReportsActivity.REPORT_STOCK_VALUATION: return ReportType.INVENTORY_VALUATION;
            case FinancialReportsActivity.REPORT_STOCK_LOW: return ReportType.STOCK_LOW;
            default: return ReportType.INCOME_STATEMENT;
        }
    }

    private static Context loc(Context c){
        try {
            androidx.core.os.LocaleListCompat app = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales();
            java.util.Locale locale = (!app.isEmpty() && app.get(0) != null) ? app.get(0) : null;
            if (locale == null) {
                String saved = com.hpp.accountantpro.ui.base.BasicActivity.getSavedLanguage(c);
                if (saved != null && !saved.trim().isEmpty()
                        && !com.hpp.accountantpro.ui.base.BasicActivity.LANG_SYSTEM.equals(saved)) {
                    locale = new java.util.Locale(saved);
                }
            }
            if (locale == null) return c;
            android.content.res.Configuration cfg = new android.content.res.Configuration(c.getResources().getConfiguration());
            cfg.setLocale(locale);
            cfg.setLayoutDirection(locale);
            return c.createConfigurationContext(cfg);
        } catch (Throwable t) { return c; }
    }

    @NonNull
    public static String resolveCurrencySymbol(@NonNull Context context) {
        context = loc(context);
                try {
            com.hpp.accountantpro.data.entities.Currency c = AppDatabase.getDatabase(context).currencyDao().getBaseCurrencySync();
            if (c != null) {
                String s = c.symbol != null && !c.symbol.trim().isEmpty() ? c.symbol.trim() : (c.code != null ? c.code.trim() : "");
                if (!s.isEmpty()) return s;
            }
        } catch (Exception ignored) {}
        return context.getString(R.string.exec_rep_default_currency_code);
    }

    @NonNull
    public static List<PickerItem> loadPickerAccountsSync(@NonNull Context context) {
        List<PickerItem> out = new ArrayList<>();
        try {
            List<Account> accs = AppDatabase.getDatabase(context).accountDao().getAccountsByMinLevelSync(3);
            if (accs != null) {
                for (Account a : accs) {
                    if (a == null || a.id == null) continue;
                    PickerItem pi = new PickerItem(null, a.id,
                            a.name != null ? a.name : "",
                            a.code != null ? a.code : "", "");
                    pi.level = a.level;
                    pi.isLeaf = a.isLeaf;
                    pi.nature = a.nature != null ? a.nature : "";
                    pi.balance = a.currentBalance;
                    out.add(pi);
                }
            }
            return out;
        } catch (Exception ignored) {
            return out;
        }
    }

    @NonNull
    private static FinancialReportPayload loadFinancialReport(@NonNull Context context,
                                                              @NonNull ReportType type,
                                                              long startMs,
                                                              long endMs,
                                                              @NonNull DatePreset preset) {
        context = loc(context);
        AppDatabase db = AppDatabase.getDatabase(context.getApplicationContext());
        JournalDao journalDao = db.journalDao();
        ReportsDao reportsDao = db.reportsDao();
        FinancialReports fr = new FinancialReports(context.getApplicationContext(), db);
        String cur = resolveCurrencySymbol(context);
        boolean isRtl = isRtl(context);

        FinancialReportPayload p = new FinancialReportPayload();
        p.reportType = type;
        p.currencySymbol = cur;
        p.isPreviewData = false;

        switch (type) {
            case INCOME_STATEMENT:
            case PROFIT_ZAKAT_TAX:
                fillIncomeOrProfit(context, p, journalDao, fr, startMs, endMs, preset, isRtl,
                        type == ReportType.PROFIT_ZAKAT_TAX);
                break;
            case CASHFLOW_IN_OUT:
                fillCashFlow(context, p, journalDao, fr, startMs, endMs, preset, isRtl);
                break;
            case TAX_REPORT:
            case ZAKAT_REPORT:
                fillTaxReport(context, p, fr, startMs, endMs, preset, isRtl);
                break;
            case EXPENSES_SUMMARY:
                fillExpenses(context, p, journalDao, fr, startMs, endMs, preset, isRtl);
                break;
            case BALANCE_SHEET:
                // Point-in-time cumulative equation up to endMs
                fillBalanceSheet(context, p, journalDao, fr, endMs);
                break;
            case TRIAL_BALANCE:
                fillTrialBalance(context, p, journalDao, startMs, endMs);
                break;
            case SALES_CUSTOMER:
            case SALES_SUMMARY:
                fillSalesOrPurchase(context, p, reportsDao, reportsDao.getSalesByCustomer(startMs, endMs),
                        R.string.exec_rep_title_sales_customer, R.string.exec_rep_total_sales,
                        R.string.exec_rep_chart_title_sales, R.string.exec_rep_legend_sales,
                        true, false, startMs, endMs, preset, isRtl);
                break;
            case SALES_ITEM:
                fillSalesOrPurchase(context, p, reportsDao, reportsDao.getSalesByProduct(startMs, endMs),
                        R.string.exec_rep_title_sales_item, R.string.exec_rep_total_sales,
                        R.string.exec_rep_chart_title_sales, R.string.exec_rep_legend_sales,
                        true, true, startMs, endMs, preset, isRtl);
                break;
            case PURCHASE_SUPPLIER:
                fillSalesOrPurchase(context, p, reportsDao, reportsDao.getPurchasesBySupplier(startMs, endMs),
                        R.string.exec_rep_title_purchase_supplier, R.string.exec_rep_total_purchases,
                        R.string.exec_rep_chart_title_purchases, R.string.exec_rep_legend_purchases,
                        false, false, startMs, endMs, preset, isRtl);
                break;
            case PURCHASE_ITEM:
                fillSalesOrPurchase(context, p, reportsDao, reportsDao.getPurchasesByProduct(startMs, endMs),
                        R.string.exec_rep_title_purchase_item, R.string.exec_rep_total_purchases,
                        R.string.exec_rep_chart_title_purchases, R.string.exec_rep_legend_purchases,
                        false, true, startMs, endMs, preset, isRtl);
                break;
            case PRODUCT_PROFIT:
                fillProductProfit(context, p, reportsDao, fr, startMs, endMs, preset, isRtl);
                break;
            case INVENTORY_VALUATION:
                fillInventoryValuation(context, p, reportsDao);
                break;
            case STOCK_LOW:
                fillStockLow(context, p, reportsDao);
                break;
        }
        return p;
    }

    private static void fillIncomeOrProfit(@NonNull Context ctx, @NonNull FinancialReportPayload p,
                                           @NonNull JournalDao journalDao, @NonNull FinancialReports fr,
                                           long startMs, long endMs, @NonNull DatePreset preset,
                                           boolean isRtl, boolean isProfitMode) {
        p.title = ctx.getString(isProfitMode ? R.string.exec_rep_title_profit_zakat_tax
                : R.string.exec_rep_title_income_statement);
        p.chartTitle = ctx.getString(R.string.exec_rep_chart_title_income);
        p.exportHeaders = new String[]{
                ctx.getString(R.string.exec_rep_col_item_account),
                ctx.getString(R.string.exec_rep_col_qty_count),
                ctx.getString(R.string.exec_rep_col_amount)
        };

        List<TrialBalanceRow> tb = journalDao.getTrialBalanceSync(startMs, endMs);
        List<ReportLineItem> revLines = new ArrayList<>();
        List<ReportLineItem> cogsLines = new ArrayList<>();
        List<ReportLineItem> opexLines = new ArrayList<>();
        double totalRev = 0.0, totalCogs = 0.0, totalOpex = 0.0;

        if (tb != null) {
            for (TrialBalanceRow r : tb) {
                if (r == null) continue;
                double net = r.getStatementBalance();
                if (Math.abs(net) < 0.005) continue;
                String lbl = formatAccountLabel(r.accountCode, r.accountName);
                if ("REVENUE".equals(r.accountType)) {
                    totalRev += net;
                    revLines.add(new ReportLineItem(lbl, null, net, net < 0));
                    p.exportRows.add(makeExportRow(lbl, 1, net));
                } else if ("EXPENSE".equals(r.accountType)) {
                    boolean isCogs = r.accountCode != null && r.accountCode.startsWith("51");
                    if (isCogs) {
                        totalCogs += net;
                        cogsLines.add(new ReportLineItem(lbl, null, net, false));
                    } else {
                        totalOpex += net;
                        opexLines.add(new ReportLineItem(lbl, null, net, false));
                    }
                    p.exportRows.add(makeExportRow(lbl, 1, -net));
                }
            }
        }

        double grossProfit = totalRev - totalCogs;
        double totalExp = totalCogs + totalOpex;
        double netProfit = totalRev - totalExp;
        String marginBadge = totalRev > 0.005
                ? String.format(Locale.US, "%.0f%%", (netProfit / totalRev) * 100.0)
                : null;

        p.kpi1 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_net_profit),
                ExecutiveReportModels.formatCurrency(netProfit, p.currencySymbol),
                marginBadge, netProfit >= 0, true, false);
        p.kpi2 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_total_exp),
                ExecutiveReportModels.formatCurrency(totalOpex, p.currencySymbol), null);
        p.kpi3 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_cogs),
                ExecutiveReportModels.formatCurrency(totalCogs, p.currencySymbol), null);
        p.kpi4 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_total_rev),
                ExecutiveReportModels.formatCurrency(totalRev, p.currencySymbol),
                null, true, false, totalRev > 0.005);

        if (!revLines.isEmpty()) {
            p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_rev),
                    ctx.getString(R.string.exec_rep_total_rev), totalRev,
                    revLines, true, null, null));
        }
        if (!cogsLines.isEmpty()) {
            p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_cogs_alt),
                    ctx.getString(R.string.exec_rep_total_cogs), totalCogs,
                    cogsLines, true, ctx.getString(R.string.exec_rep_gross_profit), grossProfit));
        }
        if (!opexLines.isEmpty()) {
            p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_opex_alt),
                    ctx.getString(R.string.exec_rep_total_opex), totalOpex,
                    opexLines, true, null, null));
        }

        if (isProfitMode) {
            boolean hasLedgerGroups = !p.groups.isEmpty();
            List<FinancialReports.SheetRow> vatRows = fr.vatReport(startMs, endMs);
            if (vatRows != null && !vatRows.isEmpty()) {
                List<ReportLineItem> vLines = new ArrayList<>();
                double vTotal = 0.0;
                for (FinancialReports.SheetRow sr : vatRows) {
                    if (sr.total) {
                        vTotal = sr.amount;
                        continue;
                    }
                    vLines.add(new ReportLineItem(sr.label, null, sr.amount, sr.amount < 0));
                    vTotal = sr.amount;
                }
                if (vLines.isEmpty()) {
                    for (FinancialReports.SheetRow sr : vatRows) {
                        vLines.add(new ReportLineItem(sr.label, null, sr.amount, sr.amount < 0));
                    }
                }
                p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_vat_details),
                        ctx.getString(R.string.exec_rep_net_vat), vTotal,
                        vLines, false, null, null));
            }
            if (!hasLedgerGroups) {
                List<FinancialReports.SheetRow> profRows = fr.profits(startMs, endMs);
                if (profRows != null && !profRows.isEmpty()) {
                    List<ReportLineItem> pfLines = new ArrayList<>();
                    double pfTotal = 0.0;
                    for (FinancialReports.SheetRow sr : profRows) {
                        pfLines.add(new ReportLineItem(sr.label, null, sr.amount, sr.amount < 0));
                        p.exportRows.add(makeExportRow(sr.label, 0, sr.amount));
                        pfTotal = sr.amount;
                    }
                    netProfit = pfTotal;
                    p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_profit_sheet),
                            ctx.getString(R.string.exec_rep_total_profit), pfTotal,
                            pfLines, true, null, null));
                }
            }
        }

        if (!p.exportRows.isEmpty()) {
            p.exportRows.add(makeExportRow(ctx.getString(R.string.exec_rep_total_rev), 0, totalRev));
            p.exportRows.add(makeExportRow(ctx.getString(R.string.exec_rep_total_opex), 0, totalExp));
            p.exportRows.add(makeExportRow(ctx.getString(R.string.exec_rep_kpi_net_profit), 0, netProfit));
        }

        p.finalTotalLabel = ctx.getString(isProfitMode ? R.string.exec_rep_net_after_tax
                : R.string.exec_rep_net_before_tax);
        p.finalTotalAmount = netProfit;
        p.amountInWordsValue = Math.abs(netProfit);
        p.showAmountInWords = !p.groups.isEmpty();

        List<Bucket> buckets = ExecutiveDateRangeHelper.buildBuckets(startMs, endMs, preset, isRtl);
        List<Float> revPts = new ArrayList<>();
        List<Float> expPts = new ArrayList<>();
        for (Bucket b : buckets) {
            double[] re = sumRevenueExpense(journalDao, b.startMs, b.endMs);
            p.chartLabels.add(b.label);
            revPts.add((float) Math.max(0.0, re[0]));
            expPts.add((float) Math.max(0.0, re[1]));
        }
        p.chartSeries.add(new ChartSeries(ctx.getString(R.string.exec_rep_legend_revenues), revPts,
                R.color.exec_rep_chart_rev, R.drawable.bg_exec_chart_fill_rev));
        p.chartSeries.add(new ChartSeries(ctx.getString(R.string.exec_rep_legend_expenses), expPts,
                R.color.exec_rep_chart_exp, R.drawable.bg_exec_chart_fill_exp));
    }

    private static void fillCashFlow(@NonNull Context ctx, @NonNull FinancialReportPayload p,
                                     @NonNull JournalDao journalDao, @NonNull FinancialReports fr,
                                     long startMs, long endMs, @NonNull DatePreset preset, boolean isRtl) {
        p.title = ctx.getString(R.string.exec_rep_title_cashflow);
        p.chartTitle = ctx.getString(R.string.exec_rep_chart_title_cashflow);
        p.exportHeaders = new String[]{
                ctx.getString(R.string.exec_rep_col_item_account), "",
                ctx.getString(R.string.exec_rep_col_amount)
        };

        List<FinancialReports.SheetRow> rows = fr.cashFlow(startMs, endMs);
        List<ReportLineItem> items = new ArrayList<>();
        double lastTotal = 0.0;
        if (rows != null) {
            for (FinancialReports.SheetRow sr : rows) {
                p.exportRows.add(makeExportRow(sr.label, 0, sr.amount));
                if (sr.total) {
                    lastTotal = sr.amount;
                    continue; // Avoid duplicating total row right above group subtotal + final bar
                }
                items.add(new ReportLineItem(sr.label, null, sr.amount, sr.amount < 0));
            }
            if (items.isEmpty() && !rows.isEmpty()) {
                for (FinancialReports.SheetRow sr : rows) {
                    items.add(new ReportLineItem(sr.label, null, sr.amount, sr.amount < 0));
                }
            }
            if (lastTotal == 0.0 && !rows.isEmpty()) {
                lastTotal = rows.get(rows.size() - 1).amount;
            }
        }

        double[] io = sumCashInOut(journalDao, startMs, endMs);
        if (rows == null || rows.isEmpty()) {
            lastTotal = io[0] - io[1];
        }

        p.kpi1 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_balance),
                ExecutiveReportModels.formatCurrency(lastTotal, p.currencySymbol),
                null, lastTotal >= 0, false, false);
        p.kpi2 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_inflows),
                ExecutiveReportModels.formatCurrency(io[0], p.currencySymbol), null);
        p.kpi3 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_outflows),
                ExecutiveReportModels.formatCurrency(io[1], p.currencySymbol), null);
        p.kpi4 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_records_count),
                String.valueOf(items.size()), null);

        if (!items.isEmpty()) {
            p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_summary),
                    ctx.getString(R.string.exec_rep_net_cashflow), lastTotal,
                    items, true, null, null));
        }
        p.finalTotalLabel = ctx.getString(R.string.exec_rep_net_cashflow);
        p.finalTotalAmount = lastTotal;
        p.amountInWordsValue = Math.abs(lastTotal);
        p.showAmountInWords = !items.isEmpty();

        List<Bucket> buckets = ExecutiveDateRangeHelper.buildBuckets(startMs, endMs, preset, isRtl);
        List<Float> inPts = new ArrayList<>();
        List<Float> outPts = new ArrayList<>();
        for (Bucket b : buckets) {
            double[] bio = sumCashInOut(journalDao, b.startMs, b.endMs);
            p.chartLabels.add(b.label);
            inPts.add((float) Math.max(0.0, bio[0]));
            outPts.add((float) Math.max(0.0, bio[1]));
        }
        p.chartSeries.add(new ChartSeries(ctx.getString(R.string.exec_rep_legend_inflow), inPts,
                R.color.exec_rep_chart_rev, R.drawable.bg_exec_chart_fill_rev));
        p.chartSeries.add(new ChartSeries(ctx.getString(R.string.exec_rep_legend_outflow), outPts,
                R.color.exec_rep_chart_exp, R.drawable.bg_exec_chart_fill_exp));
    }

    private static void fillTaxReport(@NonNull Context ctx, @NonNull FinancialReportPayload p,
                                      @NonNull FinancialReports fr,
                                      long startMs, long endMs, @NonNull DatePreset preset, boolean isRtl) {
        p.title = ctx.getString(R.string.exec_rep_title_tax);
        p.chartTitle = ctx.getString(R.string.exec_rep_chart_title_tax);
        p.exportHeaders = new String[]{
                ctx.getString(R.string.exec_rep_col_item_account), "",
                ctx.getString(R.string.exec_rep_col_amount)
        };

        List<FinancialReports.SheetRow> rows = fr.vatReport(startMs, endMs);
        List<ReportLineItem> items = new ArrayList<>();
        double lastTotal = 0.0;
        double firstRow = 0.0;
        double secondRow = 0.0;
        if (rows != null) {
            for (int i = 0; i < rows.size(); i++) {
                FinancialReports.SheetRow sr = rows.get(i);
                p.exportRows.add(makeExportRow(sr.label, 0, sr.amount));
                if (i == 0) firstRow = sr.amount;
                if (i == 1) secondRow = sr.amount;
                if (sr.total) {
                    lastTotal = sr.amount;
                    continue;
                }
                items.add(new ReportLineItem(sr.label, null, sr.amount, sr.amount < 0));
                lastTotal = sr.amount;
            }
            if (items.isEmpty() && !rows.isEmpty()) {
                for (FinancialReports.SheetRow sr : rows) {
                    items.add(new ReportLineItem(sr.label, null, sr.amount, sr.amount < 0));
                }
            }
        }

        p.kpi1 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_vat_net),
                ExecutiveReportModels.formatCurrency(lastTotal, p.currencySymbol),
                null, lastTotal >= 0, false, false);
        p.kpi2 = new KpiItem(rows != null && rows.size() > 0 ? rows.get(0).label : "-",
                ExecutiveReportModels.formatCurrency(firstRow, p.currencySymbol), null);
        p.kpi3 = new KpiItem(rows != null && rows.size() > 1 ? rows.get(1).label : "-",
                ExecutiveReportModels.formatCurrency(secondRow, p.currencySymbol), null);
        p.kpi4 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_records_count),
                String.valueOf(items.size()), null);

        if (!items.isEmpty()) {
            // Standalone Tax report -> clean title without "4." prefix
            p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_vat_standalone),
                    ctx.getString(R.string.exec_rep_net_vat), lastTotal,
                    items, true, null, null));
        }
        p.finalTotalLabel = ctx.getString(R.string.exec_rep_net_vat);
        p.finalTotalAmount = lastTotal;
        p.amountInWordsValue = Math.abs(lastTotal);
        p.showAmountInWords = !items.isEmpty();

        // Honest Net VAT series per bucket (auto-hidden by Activity if all zero!)
        List<Bucket> buckets = ExecutiveDateRangeHelper.buildBuckets(startMs, endMs, preset, isRtl);
        List<Float> vatPts = new ArrayList<>();
        for (Bucket b : buckets) {
            List<FinancialReports.SheetRow> bRows = fr.vatReport(b.startMs, b.endMs);
            double bNet = (bRows != null && !bRows.isEmpty()) ? bRows.get(bRows.size() - 1).amount : 0.0;
            p.chartLabels.add(b.label);
            vatPts.add((float) Math.max(0.0, bNet));
        }
        p.chartSeries.add(new ChartSeries(ctx.getString(R.string.exec_rep_legend_net_vat), vatPts,
                R.color.exec_rep_chart_tax, R.drawable.bg_exec_chart_fill_tax));
    }

    private static void fillExpenses(@NonNull Context ctx, @NonNull FinancialReportPayload p,
                                     @NonNull JournalDao journalDao, @NonNull FinancialReports fr,
                                     long startMs, long endMs, @NonNull DatePreset preset, boolean isRtl) {
        p.title = ctx.getString(R.string.exec_rep_title_expenses);
        p.chartTitle = ctx.getString(R.string.exec_rep_chart_title_expenses);
        p.exportHeaders = new String[]{
                ctx.getString(R.string.exec_rep_col_item_account),
                ctx.getString(R.string.exec_rep_col_qty_count),
                ctx.getString(R.string.exec_rep_col_amount)
        };

        List<TrialBalanceRow> tb = journalDao.getTrialBalanceSync(startMs, endMs);
        List<ReportLineItem> cogsItems = new ArrayList<>();
        List<ReportLineItem> opexItems = new ArrayList<>();
        double totalCogs = 0.0, totalOpex = 0.0, top = 0.0;

        if (tb != null) {
            for (TrialBalanceRow r : tb) {
                if (r == null || !"EXPENSE".equals(r.accountType)) continue;
                double amt = r.getStatementBalance();
                if (Math.abs(amt) < 0.005) continue;
                String lbl = formatAccountLabel(r.accountCode, r.accountName);
                boolean isCogs = r.accountCode != null && r.accountCode.startsWith("51");
                if (isCogs) {
                    cogsItems.add(new ReportLineItem(lbl, null, amt, false));
                    totalCogs += amt;
                } else {
                    opexItems.add(new ReportLineItem(lbl, null, amt, false));
                    totalOpex += amt;
                }
                p.exportRows.add(makeExportRow(lbl, 1, amt));
                if (amt > top) top = amt;
            }
        }
        if (cogsItems.isEmpty() && opexItems.isEmpty()) {
            List<FinancialReports.SheetRow> sRows = fr.expensesByAccount(startMs, endMs);
            if (sRows != null) {
                for (FinancialReports.SheetRow sr : sRows) {
                    if (sr.total) continue;
                    opexItems.add(new ReportLineItem(sr.label, null, sr.amount, false));
                    p.exportRows.add(makeExportRow(sr.label, 1, sr.amount));
                    totalOpex += sr.amount;
                    if (sr.amount > top) top = sr.amount;
                }
            }
        }

        double total = totalCogs + totalOpex;
        int count = cogsItems.size() + opexItems.size();
        double avg = count == 0 ? 0.0 : (total / count);

        p.kpi1 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_total_exp),
                ExecutiveReportModels.formatCurrency(total, p.currencySymbol), null);
        p.kpi2 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_records_count), String.valueOf(count), null);
        p.kpi3 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_avg_value),
                ExecutiveReportModels.formatCurrency(avg, p.currencySymbol), null);
        p.kpi4 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_top_item),
                ExecutiveReportModels.formatCurrency(top, p.currencySymbol), null);

        if (!cogsItems.isEmpty() && !opexItems.isEmpty()) {
            p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_cogs_solo),
                    ctx.getString(R.string.exec_rep_total_cogs), totalCogs, cogsItems, true, null, null));
            p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_opex_solo),
                    ctx.getString(R.string.exec_rep_total_opex), totalOpex, opexItems, true, null, null));
        } else {
            List<ReportLineItem> all = !cogsItems.isEmpty() ? cogsItems : opexItems;
            if (!all.isEmpty()) {
                p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_expenses_detail),
                        ctx.getString(R.string.exec_rep_total_opex), total, all, true, null, null));
            }
        }
        if (count > 0) {
            p.exportRows.add(makeExportRow(ctx.getString(R.string.exec_rep_total_opex), 0, total));
        }

        p.finalTotalLabel = ctx.getString(R.string.exec_rep_total_opex);
        p.finalTotalAmount = total;
        p.amountInWordsValue = Math.abs(total);
        p.showAmountInWords = count > 0;

        List<Bucket> buckets = ExecutiveDateRangeHelper.buildBuckets(startMs, endMs, preset, isRtl);
        List<Float> expPts = new ArrayList<>();
        for (Bucket b : buckets) {
            double[] re = sumRevenueExpense(journalDao, b.startMs, b.endMs);
            p.chartLabels.add(b.label);
            expPts.add((float) Math.max(0.0, re[1]));
        }
        p.chartSeries.add(new ChartSeries(ctx.getString(R.string.exec_rep_legend_expenses), expPts,
                R.color.exec_rep_chart_exp, R.drawable.bg_exec_chart_fill_exp));
    }

    private static void fillBalanceSheet(@NonNull Context ctx, @NonNull FinancialReportPayload p,
                                         @NonNull JournalDao journalDao, @NonNull FinancialReports fr,
                                         long endMs) {
        p.title = ctx.getString(R.string.exec_rep_title_balance_sheet);
        p.isAsOfDateReport = true;
        p.exportHeaders = new String[]{
                ctx.getString(R.string.exec_rep_col_item_account), "",
                ctx.getString(R.string.exec_rep_col_amount)
        };

        // Cumulative trial balance from epoch 0 up to endMs
        List<TrialBalanceRow> tb = journalDao.getTrialBalanceSync(0L, endMs);
        List<ReportLineItem> assets = new ArrayList<>();
        List<ReportLineItem> liabs = new ArrayList<>();
        List<ReportLineItem> equity = new ArrayList<>();
        double tAssets = 0.0, tLiab = 0.0, tEq = 0.0, tRev = 0.0, tExp = 0.0;

        if (tb != null) {
            for (TrialBalanceRow r : tb) {
                if (r == null) continue;
                double net = r.getStatementBalance();
                if (Math.abs(net) < 0.005) continue;
                String lbl = formatAccountLabel(r.accountCode, r.accountName);
                if ("ASSET".equals(r.accountType)) {
                    tAssets += net;
                    assets.add(new ReportLineItem(lbl, null, net, net < 0));
                    p.exportRows.add(makeExportRow(lbl, 0, net));
                } else if ("LIABILITY".equals(r.accountType)) {
                    tLiab += net;
                    liabs.add(new ReportLineItem(lbl, null, net, false));
                    p.exportRows.add(makeExportRow(lbl, 0, net));
                } else if ("EQUITY".equals(r.accountType)) {
                    tEq += net;
                    equity.add(new ReportLineItem(lbl, null, net, false));
                    p.exportRows.add(makeExportRow(lbl, 0, net));
                } else if ("REVENUE".equals(r.accountType)) {
                    tRev += net;
                } else if ("EXPENSE".equals(r.accountType)) {
                    tExp += net;
                }
            }
        }

        // Accounting equation closure: Equity includes current period Net Profit / (Loss)
        double currentPeriodNet = tRev - tExp;
        if (Math.abs(currentPeriodNet) > 0.005) {
            String profitLbl = ctx.getString(currentPeriodNet >= 0
                    ? R.string.exec_rep_bs_current_profit : R.string.exec_rep_bs_current_loss);
            equity.add(new ReportLineItem(profitLbl, null, currentPeriodNet, currentPeriodNet < 0));
            p.exportRows.add(makeExportRow(profitLbl, 0, currentPeriodNet));
            tEq += currentPeriodNet;
        }

        double diff = tAssets - (tLiab + tEq);
        boolean balanced = Math.abs(diff) < 0.05;

        if (!assets.isEmpty()) {
            p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_assets),
                    ctx.getString(R.string.exec_rep_total_assets), tAssets, assets, true, null, null));
        }
        if (!liabs.isEmpty()) {
            p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_liabilities),
                    ctx.getString(R.string.exec_rep_total_liab), tLiab, liabs, true, null, null));
        }
        if (!equity.isEmpty()) {
            p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_equity),
                    ctx.getString(R.string.exec_rep_total_equity), tEq, equity, true, null, null));
        }
        if (p.groups.isEmpty()) {
            List<FinancialReports.SheetRow> bsRows = fr.balanceSheet(0L, endMs);
            List<ReportLineItem> bsItems = new ArrayList<>();
            if (bsRows != null) {
                for (FinancialReports.SheetRow sr : bsRows) {
                    bsItems.add(new ReportLineItem(sr.label, null, sr.amount, sr.amount < 0));
                    p.exportRows.add(makeExportRow(sr.label, 0, sr.amount));
                }
            }
            if (!bsItems.isEmpty()) {
                double fb = bsItems.get(bsItems.size() - 1).amount;
                tAssets = fb;
                p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_summary),
                        ctx.getString(R.string.exec_rep_total_assets), fb, bsItems, true, null, null));
                diff = 0.0;
                balanced = true;
            }
        }

        p.kpi1 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_total_assets),
                ExecutiveReportModels.formatCurrency(tAssets, p.currencySymbol),
                balanced ? ctx.getString(R.string.exec_rep_trial_balanced) : null,
                true, false, false);
        p.kpi2 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_total_liab),
                ExecutiveReportModels.formatCurrency(tLiab, p.currencySymbol), null);
        p.kpi3 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_total_equity),
                ExecutiveReportModels.formatCurrency(tEq, p.currencySymbol), null);
        p.kpi4 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_diff),
                ExecutiveReportModels.formatCurrency(Math.abs(diff), p.currencySymbol), null);

        p.finalTotalLabel = ctx.getString(R.string.exec_rep_total_assets);
        p.finalTotalAmount = tAssets;
        p.amountInWordsValue = Math.abs(tAssets);
        p.showAmountInWords = !p.groups.isEmpty();
    }

    private static void fillTrialBalance(@NonNull Context ctx, @NonNull FinancialReportPayload p,
                                         @NonNull JournalDao journalDao, long startMs, long endMs) {
        p.title = ctx.getString(R.string.exec_rep_title_trial_balance);
        p.exportHeaders = new String[]{
                ctx.getString(R.string.exec_rep_col_item_account),
                ctx.getString(R.string.exec_rep_col_debit),
                ctx.getString(R.string.exec_rep_col_credit)
        };

        List<TrialBalanceRow> tb = journalDao.getTrialBalanceSync(startMs, endMs);
        List<ReportLineItem> items = new ArrayList<>();
        double sumDr = 0.0, sumCr = 0.0;
        if (tb != null) {
            for (TrialBalanceRow r : tb) {
                if (r == null) continue;
                if (Math.abs(r.totalDebit) < 0.005 && Math.abs(r.totalCredit) < 0.005) continue;
                String lbl = formatAccountLabel(r.accountCode, r.accountName);
                String sub = ctx.getString(R.string.exec_rep_tb_col_totals,
                        ExecutiveReportModels.formatAmount(r.totalDebit),
                        ExecutiveReportModels.formatAmount(r.totalCredit));

                double signedDr = r.totalDebit - r.totalCredit;
                String tag;
                int tone;
                if (Math.abs(signedDr) < 0.005) {
                    tag = ctx.getString(R.string.exec_rep_badge_balanced);
                    tone = ReportLineItem.TONE_BALANCED;
                } else if (signedDr > 0) {
                    tag = ctx.getString(R.string.exec_rep_badge_debit);
                    tone = ReportLineItem.TONE_DEBIT;
                } else {
                    tag = ctx.getString(R.string.exec_rep_badge_credit);
                    tone = ReportLineItem.TONE_CREDIT;
                }

                items.add(new ReportLineItem(lbl, sub, Math.abs(signedDr), false, tag, tone));
                p.exportRows.add(makeExportRow(lbl, r.totalDebit, r.totalCredit));
                sumDr += r.totalDebit;
                sumCr += r.totalCredit;
            }
        }
        double diff = Math.abs(sumDr - sumCr);
        boolean balanced = diff < 0.01;
        String badge = balanced
                ? ctx.getString(R.string.exec_rep_trial_balanced)
                : ctx.getString(R.string.exec_rep_trial_unbalanced, ExecutiveReportModels.formatAmount(diff));

        p.kpi1 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_total_debit),
                ExecutiveReportModels.formatCurrency(sumDr, p.currencySymbol),
                badge, balanced, false, false);
        p.kpi2 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_total_credit),
                ExecutiveReportModels.formatCurrency(sumCr, p.currencySymbol), null);
        p.kpi3 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_diff),
                ExecutiveReportModels.formatCurrency(diff, p.currencySymbol), null);
        p.kpi4 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_records_count),
                String.valueOf(items.size()), null);

        if (!items.isEmpty()) {
            p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_details),
                    ctx.getString(R.string.exec_rep_total_debit), sumDr, items, true, null, null));
            p.exportRows.add(makeExportRow(ctx.getString(R.string.exec_rep_total_line), sumDr, sumCr));
        }
        p.finalTotalLabel = ctx.getString(R.string.exec_rep_balance_check) + " — " + badge;
        p.finalTotalAmount = sumDr;
        p.amountInWordsValue = Math.abs(sumDr);
        p.showAmountInWords = !items.isEmpty();
    }

    private static void fillSalesOrPurchase(@NonNull Context ctx, @NonNull FinancialReportPayload p,
                                            @NonNull ReportsDao reportsDao,
                                            @Nullable List<ReportsDao.ReportRow> rows,
                                            int titleRes, int totalLabelRes,
                                            int chartTitleRes, int legendRes,
                                            boolean isSales, boolean isQty,
                                            long startMs, long endMs,
                                            @NonNull DatePreset preset, boolean isRtl) {
        p.title = ctx.getString(titleRes);
        p.chartTitle = ctx.getString(chartTitleRes);
        p.exportHeaders = new String[]{
                ctx.getString(R.string.exec_rep_col_item_account),
                ctx.getString(R.string.exec_rep_col_qty_count),
                ctx.getString(R.string.exec_rep_col_amount)
        };

        List<ReportLineItem> items = new ArrayList<>();
        double total = 0.0, totalCount = 0.0, top = 0.0;
        if (rows != null) {
            for (ReportsDao.ReportRow r : rows) {
                if (r == null) continue;
                String sub = ctx.getString(isQty ? R.string.exec_rep_unit_qty : R.string.exec_rep_unit_count,
                        ExecutiveReportModels.formatQty(r.count));
                items.add(new ReportLineItem(r.name != null ? r.name : "-", sub, r.total, r.total < 0));
                p.exportRows.add(makeExportRow(r.name != null ? r.name : "-", r.count, r.total));
                total += r.total;
                totalCount += r.count;
                if (r.total > top) top = r.total;
            }
        }
        double avg = items.isEmpty() ? 0.0 : (total / items.size());
        p.kpi1 = new KpiItem(ctx.getString(totalLabelRes),
                ExecutiveReportModels.formatCurrency(total, p.currencySymbol), null);
        p.kpi2 = new KpiItem(ctx.getString(isQty ? R.string.exec_rep_kpi_total_qty : R.string.exec_rep_kpi_records_count),
                ExecutiveReportModels.formatQty(totalCount), null);
        p.kpi3 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_avg_value),
                ExecutiveReportModels.formatCurrency(avg, p.currencySymbol), null);
        p.kpi4 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_top_item),
                ExecutiveReportModels.formatCurrency(top, p.currencySymbol), null);

        if (!items.isEmpty()) {
            p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_details),
                    ctx.getString(totalLabelRes), total, items, true, null, null));
            p.exportRows.add(makeExportRow(ctx.getString(R.string.exec_rep_total_line), totalCount, total));
        }
        p.finalTotalLabel = ctx.getString(totalLabelRes);
        p.finalTotalAmount = total;
        p.amountInWordsValue = Math.abs(total);
        p.showAmountInWords = !items.isEmpty();

        List<Bucket> buckets = ExecutiveDateRangeHelper.buildBuckets(startMs, endMs, preset, isRtl);
        List<Float> pts = new ArrayList<>();
        for (Bucket b : buckets) {
            ReportsDao.ReportRow s = isSales
                    ? reportsDao.getDailySalesSummary(b.startMs, b.endMs)
                    : reportsDao.getDailyPurchasesSummary(b.startMs, b.endMs);
            p.chartLabels.add(b.label);
            pts.add((float) (s != null ? Math.max(0.0, s.total) : 0.0));
        }
        p.chartSeries.add(new ChartSeries(ctx.getString(legendRes), pts,
                isSales ? R.color.exec_rep_chart_rev : R.color.exec_rep_chart_exp,
                isSales ? R.drawable.bg_exec_chart_fill_rev : R.drawable.bg_exec_chart_fill_exp));
    }

    private static void fillProductProfit(@NonNull Context ctx, @NonNull FinancialReportPayload p,
                                          @NonNull ReportsDao reportsDao, @NonNull FinancialReports fr,
                                          long startMs, long endMs, @NonNull DatePreset preset, boolean isRtl) {
        p.title = ctx.getString(R.string.exec_rep_title_product_profit);
        p.chartTitle = ctx.getString(R.string.exec_rep_chart_title_sales);
        p.exportHeaders = new String[]{
                ctx.getString(R.string.exec_rep_col_item_account),
                ctx.getString(R.string.exec_rep_col_qty_count),
                ctx.getString(R.string.exec_rep_col_amount)
        };

        List<ReportsDao.ReportRow> rows = reportsDao.getProductProfit(startMs, endMs);
        List<ReportLineItem> items = new ArrayList<>();
        double total = 0.0, qty = 0.0, top = 0.0;
        if (rows != null) {
            for (ReportsDao.ReportRow r : rows) {
                if (r == null) continue;
                String sub = ctx.getString(R.string.exec_rep_unit_qty, ExecutiveReportModels.formatQty(r.count));
                items.add(new ReportLineItem(r.name != null ? r.name : "-", sub, r.total, r.total < 0));
                p.exportRows.add(makeExportRow(r.name != null ? r.name : "-", r.count, r.total));
                total += r.total;
                qty += r.count;
                if (r.total > top) top = r.total;
            }
        }
        if (items.isEmpty()) {
            List<FinancialReports.SheetRow> sRows = fr.productProfit(startMs, endMs);
            if (sRows != null) {
                for (FinancialReports.SheetRow sr : sRows) {
                    items.add(new ReportLineItem(sr.label, null, sr.amount, sr.amount < 0));
                    p.exportRows.add(makeExportRow(sr.label, 0, sr.amount));
                    total += sr.amount;
                    if (sr.amount > top) top = sr.amount;
                }
            }
        }
        p.kpi1 = new KpiItem(ctx.getString(R.string.exec_rep_total_profit),
                ExecutiveReportModels.formatCurrency(total, p.currencySymbol),
                null, total >= 0, false, false);
        p.kpi2 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_total_qty),
                ExecutiveReportModels.formatQty(qty), null);
        p.kpi3 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_records_count),
                String.valueOf(items.size()), null);
        p.kpi4 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_top_item),
                ExecutiveReportModels.formatCurrency(top, p.currencySymbol), null);

        if (!items.isEmpty()) {
            p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_details),
                    ctx.getString(R.string.exec_rep_total_profit), total, items, true, null, null));
            p.exportRows.add(makeExportRow(ctx.getString(R.string.exec_rep_total_line), qty, total));
        }
        p.finalTotalLabel = ctx.getString(R.string.exec_rep_total_profit);
        p.finalTotalAmount = total;
        p.amountInWordsValue = Math.abs(total);
        p.showAmountInWords = !items.isEmpty();

        List<Bucket> buckets = ExecutiveDateRangeHelper.buildBuckets(startMs, endMs, preset, isRtl);
        List<Float> pts = new ArrayList<>();
        for (Bucket b : buckets) {
            ReportsDao.ReportRow s = reportsDao.getDailySalesSummary(b.startMs, b.endMs);
            p.chartLabels.add(b.label);
            pts.add((float) (s != null ? Math.max(0.0, s.total) : 0.0));
        }
        p.chartSeries.add(new ChartSeries(ctx.getString(R.string.exec_rep_legend_sales), pts,
                R.color.exec_rep_chart_rev, R.drawable.bg_exec_chart_fill_rev));
    }

    private static void fillInventoryValuation(@NonNull Context ctx, @NonNull FinancialReportPayload p,
                                               @NonNull ReportsDao reportsDao) {
        p.title = ctx.getString(R.string.exec_rep_title_inventory);
        p.exportHeaders = new String[]{
                ctx.getString(R.string.exec_rep_col_item_account),
                ctx.getString(R.string.exec_rep_col_qty_count),
                ctx.getString(R.string.exec_rep_col_amount)
        };

        List<ReportsDao.ReportRow> rows = reportsDao.getInventoryValuation();
        List<ReportLineItem> items = new ArrayList<>();
        double total = 0.0, qty = 0.0, top = 0.0;
        if (rows != null) {
            for (ReportsDao.ReportRow r : rows) {
                if (r == null) continue;
                String sub = ctx.getString(R.string.exec_rep_unit_qty, ExecutiveReportModels.formatQty(r.count));
                items.add(new ReportLineItem(r.name != null ? r.name : "-", sub, r.total, false));
                p.exportRows.add(makeExportRow(r.name != null ? r.name : "-", r.count, r.total));
                total += r.total;
                qty += r.count;
                if (r.total > top) top = r.total;
            }
        }
        p.kpi1 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_stock_value),
                ExecutiveReportModels.formatCurrency(total, p.currencySymbol), null);
        p.kpi2 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_total_qty),
                ExecutiveReportModels.formatQty(qty), null);
        p.kpi3 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_records_count),
                String.valueOf(items.size()), null);
        p.kpi4 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_top_item),
                ExecutiveReportModels.formatCurrency(top, p.currencySymbol), null);

        if (!items.isEmpty()) {
            p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_details),
                    ctx.getString(R.string.exec_rep_total_stock), total, items, true, null, null));
            p.exportRows.add(makeExportRow(ctx.getString(R.string.exec_rep_total_line), qty, total));
        }
        p.finalTotalLabel = ctx.getString(R.string.exec_rep_total_stock);
        p.finalTotalAmount = total;
        p.amountInWordsValue = Math.abs(total);
        p.showAmountInWords = !items.isEmpty();
    }

    private static void fillStockLow(@NonNull Context ctx, @NonNull FinancialReportPayload p,
                                     @NonNull ReportsDao reportsDao) {
        p.title = ctx.getString(R.string.exec_rep_title_stock_low);
        p.exportHeaders = new String[]{
                ctx.getString(R.string.exec_rep_col_item_account),
                ctx.getString(R.string.exec_rep_col_qty_count),
                ctx.getString(R.string.exec_rep_unit_min, "")
        };

        p.countsOnly = true;
        p.currencySymbol = "";
        List<ReportLineItem> items = new ArrayList<>();
        java.util.Set<String> units = new java.util.HashSet<>();
        java.text.DecimalFormat qty = new java.text.DecimalFormat("#,##0.####",
                java.text.DecimalFormatSymbols.getInstance(java.util.Locale.US));
        int depleted = 0;
        double current = 0;
        for (ReportsDao.LowStockRow row : reportsDao.getLowStockItems()) {
            String unit = row.alertUnit.trim();
            units.add(unit);
            String min = (qty.format(row.total)+" "+unit).trim();
            String available = (qty.format(row.count)+" "+unit).trim();
            String name = row.name == null ? "-" : row.name;
            ReportLineItem item = new ReportLineItem(name,ctx.getString(R.string.exec_rep_unit_min,min),
                    row.count,row.count<=0);
            item.quantityText = available;
            items.add(item);
            p.exportRows.add(makeExportRow(unit.isEmpty()?name:name+" ("+unit+")",row.count,row.total));
            if (row.count<=0) depleted++;
            current+=row.count;
        }
        p.kpi1 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_low_count), String.valueOf(items.size()), null);
        String total = units.size()==1 ? (qty.format(current)+" "+units.iterator().next()).trim()
                : units.isEmpty() ? "0" : ctx.getString(R.string.low_mixed_units);
        p.kpi2 = new KpiItem(ctx.getString(R.string.exec_rep_kpi_total_qty),total,null);
        p.kpi3 = new KpiItem(ctx.getString(R.string.low_depleted),String.valueOf(depleted),null);
        p.kpi4 = new KpiItem(ctx.getString(R.string.low_units),String.valueOf(units.size()),null);

        if (!items.isEmpty()) {
            p.groups.add(new ReportGroup(ctx.getString(R.string.exec_rep_grp_low_items),
                    ctx.getString(R.string.exec_rep_kpi_low_count), items.size(), items, true, null, null));
        }
        p.finalTotalLabel = ctx.getString(R.string.exec_rep_kpi_low_count);
        p.finalTotalAmount = items.size();
        p.showAmountInWords = false;
    }

    private static double[] sumRevenueExpense(@NonNull JournalDao journalDao, long from, long to) {
        double rev = 0.0, exp = 0.0;
        List<TrialBalanceRow> rows = journalDao.getTrialBalanceSync(from, to);
        if (rows != null) {
            for (TrialBalanceRow r : rows) {
                if (r == null) continue;
                double net = r.getStatementBalance();
                if ("REVENUE".equals(r.accountType)) rev += net;
                else if ("EXPENSE".equals(r.accountType)) exp += net;
            }
        }
        return new double[]{rev, exp};
    }

    private static double[] sumCashInOut(@NonNull JournalDao journalDao, long from, long to) {
        double inflow = 0.0, outflow = 0.0;
        List<TrialBalanceRow> rows = journalDao.getTrialBalanceSync(from, to);
        if (rows != null) {
            for (TrialBalanceRow r : rows) {
                if (r == null || r.accountCode == null) continue;
                if (r.accountCode.startsWith("1101") || r.accountCode.startsWith("1102")) {
                    inflow += r.totalDebit;
                    outflow += r.totalCredit;
                }
            }
        }
        return new double[]{inflow, outflow};
    }

    @NonNull
    private static StatementPayload loadStatement(@NonNull Context context,
                                                  @Nullable String partnerId,
                                                  @Nullable String accountId,
                                                  long fromDate,
                                                  long toDate) {
        context = loc(context);
        AppDatabase db = AppDatabase.getDatabase(context.getApplicationContext());
        StatementPayload res = new StatementPayload();
        res.partnerId = partnerId;
        res.accountId = accountId;
        res.currencySymbol = resolveCurrencySymbol(context);
        res.isPreviewData = false;

        Partner partner = (partnerId != null && !partnerId.trim().isEmpty())
                ? db.partnerDao().getPartnerByIdSync(partnerId) : null;
        String resolvedAccId = accountId;
        if ((resolvedAccId == null || resolvedAccId.trim().isEmpty()) && partner != null) {
            resolvedAccId = partner.accountId;
        }
        Account account = (resolvedAccId != null && !resolvedAccId.trim().isEmpty())
                ? db.accountDao().getAccountByIdSync(resolvedAccId) : null;

        if (partner == null && account == null) {
            res.accountName = context.getString(R.string.exec_rep_pick_account_hint);
            res.accountCode = "-";
            res.accountPhone = "-";
            return res;
        }

        boolean isCreditNature = (account != null && "CREDIT".equals(account.nature))
                || (partner != null && "SUPPLIER".equals(partner.type));

        res.accountName = partner != null ? partner.name : (account != null ? account.name : "");
        res.accountCode = account != null && account.code != null ? account.code : "-";
        res.accountPhone = partner != null && partner.phone != null ? partner.phone : "-";

        SimpleDateFormat df = new SimpleDateFormat("dd-MM-yyyy", Locale.US);
        double totalDebit = 0.0, totalCredit = 0.0, runningBalance = 0.0;

        if (account != null) {
            double openNetDebit = fromDate > 0L
                    ? db.journalDao().getOpeningNetDebitBeforeSync(account.id, fromDate) : 0.0;
            double openingBal = isCreditNature ? -openNetDebit : openNetDebit;
            res.openingBalance = openingBal;

            if (Math.abs(openingBal) > 0.005) {
                double dr = openNetDebit >= 0 ? openNetDebit : 0.0;
                double cr = openNetDebit < 0 ? Math.abs(openNetDebit) : 0.0;
                runningBalance = openingBal;
                res.entries.add(new StatementEntry(
                        fromDate,
                        df.format(new Date(Math.max(fromDate, 0L))),
                        "-",
                        context.getString(R.string.exec_rep_opening_row),
                        StatementFilter.OPENING,
                        dr, cr, runningBalance));
            }

            List<LedgerLineItem> ledger = db.journalDao().getAccountLedgerSync(account.id, fromDate, toDate);
            if (ledger != null) {
                for (LedgerLineItem item : ledger) {
                    if (item == null) continue;
                    String desc = (item.lineDescription != null && !item.lineDescription.trim().isEmpty())
                            ? item.lineDescription : (item.entryDescription != null ? item.entryDescription : "-");
                    totalDebit += item.debit;
                    totalCredit += item.credit;
                    runningBalance += isCreditNature ? (item.credit - item.debit) : (item.debit - item.credit);
                    res.entries.add(new StatementEntry(
                            item.entryDate,
                            df.format(new Date(item.entryDate)),
                            item.entryNumber != null ? item.entryNumber : "-",
                            desc,
                            classifyEntryType(item.referenceType, item.entryNumber),
                            item.debit, item.credit, runningBalance));
                }
            }
        }

        if (res.entries.isEmpty() && partner != null) {
            List<InvoiceHeader> invs = db.reportsDao().getPartnerInvoices(partner.id, fromDate, toDate);
            List<Voucher> vouchers = db.reportsDao().getPartnerVouchers(partner.id, fromDate, toDate);
            List<TransactionRow> legacy = new ArrayList<>();

            if (invs != null) {
                for (InvoiceHeader h : invs) {
                    if (h == null) continue;
                    TransactionRow r = new TransactionRow();
                    r.id = h.id;
                    r.date = h.date != null ? h.date : 0L;
                    r.refNumber = h.invoiceNumber != null ? h.invoiceNumber : "-";
                    r.type = h.type;
                    if ("PURCHASE".equals(h.type)) {
                        r.description = context.getString(R.string.exec_rep_legacy_purchase, r.refNumber);
                        r.credit = h.netAmount;
                    } else if ("SALES_RETURN".equals(h.type)) {
                        r.description = context.getString(R.string.exec_rep_legacy_sale_ret, r.refNumber);
                        r.credit = h.netAmount;
                    } else if ("PURCHASE_RETURN".equals(h.type)) {
                        r.description = context.getString(R.string.exec_rep_legacy_pur_ret, r.refNumber);
                        r.debit = h.netAmount;
                    } else {
                        r.description = context.getString(R.string.exec_rep_legacy_sale, r.refNumber);
                        r.debit = h.netAmount;
                    }
                    legacy.add(r);
                }
            }
            if (vouchers != null) {
                for (Voucher v : vouchers) {
                    if (v == null) continue;
                    TransactionRow r = new TransactionRow();
                    r.id = v.id;
                    r.date = v.date != null ? v.date : 0L;
                    r.refNumber = v.voucherNumber != null ? v.voucherNumber : "-";
                    boolean isReceipt = "RECEIPT".equals(v.type);
                    r.type = isReceipt ? "RECEIPT" : "PAYMENT";
                    r.description = (v.description != null && !v.description.trim().isEmpty())
                            ? v.description
                            : context.getString(isReceipt ? R.string.exec_rep_legacy_receipt
                            : R.string.exec_rep_legacy_payment, r.refNumber);
                    if (isReceipt) r.credit = v.amount;
                    else r.debit = v.amount;
                    legacy.add(r);
                }
            }
            Collections.sort(legacy, Comparator.comparingLong(a -> a.date));
            for (TransactionRow r : legacy) {
                totalDebit += r.debit;
                totalCredit += r.credit;
                runningBalance += isCreditNature ? (r.credit - r.debit) : (r.debit - r.credit);
                res.entries.add(new StatementEntry(
                        r.date, df.format(new Date(r.date)), r.refNumber, r.description,
                        classifyEntryType(r.type, r.refNumber), r.debit, r.credit, runningBalance));
            }
        }

        res.totalDebit = totalDebit;
        res.totalCredit = totalCredit;
        if (Math.abs(runningBalance) < 0.005) {
            res.currentBalance = 0.0;
            res.isDebitBalance = !isCreditNature;
        } else {
            res.currentBalance = Math.abs(runningBalance);
            res.isDebitBalance = isCreditNature ? (runningBalance < 0) : (runningBalance >= 0);
        }
        return res;
    }

    private static StatementFilter classifyEntryType(@Nullable String refType, @Nullable String docNo) {
        String rt = refType != null ? refType.toUpperCase(Locale.ROOT) : "";
        String dn = docNo != null ? docNo.toUpperCase(Locale.ROOT) : "";
        if (rt.contains("OPEN") || dn.startsWith("OP-")) return StatementFilter.OPENING;
        if (rt.contains("SALE") || rt.contains("PURCH") || rt.contains("INV") || rt.contains("RET")
                || dn.startsWith("SAL-") || dn.startsWith("PUR-")) return StatementFilter.INVOICE;
        if (rt.contains("RECEIPT") || rt.contains("COLLECT") || dn.startsWith("RV-")) return StatementFilter.RECEIPT;
        if (rt.contains("PAY") || rt.contains("EXPENSE") || dn.startsWith("PV-")) return StatementFilter.PAYMENT;
        return StatementFilter.JOURNAL;
    }

    private static String formatAccountLabel(@Nullable String code, @Nullable String name) {
        String c = code != null ? code.trim() : "";
        String n = name != null ? name.trim() : "";
        if (c.isEmpty()) return n;
        if (n.isEmpty()) return c;
        return c + " - " + n;
    }

    private static ReportsDao.ReportRow makeExportRow(String name, double count, double total) {
        ReportsDao.ReportRow rr = new ReportsDao.ReportRow();
        rr.name = name != null ? name : "-";
        rr.count = count;
        rr.total = total;
        return rr;
    }

    private static boolean isRtl(@NonNull Context context) {
        return context.getResources().getConfiguration().getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
    }

    private static class LiveExportHandler implements ExecutiveReportBridge.ExportHandler {

        private final Handler mainHandler = new Handler(Looper.getMainLooper());

        @Override
        public void onExportFinancial(@NonNull Context context, @NonNull ExportAction action,
                                      @NonNull FinancialReportPayload p, long startMs, long endMs) {
            if (p.exportRows == null || p.exportRows.isEmpty()) {
                if (action == ExportAction.SHARE) {
                    shareText(context, p.title, buildFinancialSummaryText(context, p, startMs, endMs));
                    return;
                }
                Toast.makeText(context, R.string.exec_rep_no_data_export, Toast.LENGTH_SHORT).show();
                return;
            }
            switch (action) {
                case PDF:
                    pickPaperThen(context, (execCtx, size) -> execFinancialPdfLocalized(execCtx, p, startMs, endMs, size));
                    break;
                case EXCEL:
                    exportFinancialCsv(context, p, startMs, endMs);
                    break;
                case THERMAL_80MM:
                    printThermal(context, p.title, buildFinancialSummaryText(context, p, startMs, endMs));
                    break;
                case SHARE:
                    showShareChooser(context,
                            () -> shareText(context, p.title, buildFinancialSummaryText(context, p, startMs, endMs)),
                            () -> pickPaperThen(context, (execCtx, size) -> execFinancialPdfLocalized(execCtx, p, startMs, endMs, size)),
                            () -> exportFinancialCsv(context, p, startMs, endMs));
                    break;
            }
        }

        @Override
        public void onExportStatement(@NonNull Context context, @NonNull ExportAction action,
                                      @NonNull StatementPayload p, long startMs, long endMs) {
            String title = context.getString(R.string.exec_rep_title_statement) + " - " + p.accountName;
            if (p.entries == null || p.entries.isEmpty()) {
                if (action == ExportAction.SHARE) {
                    shareText(context, title, buildStatementSummaryText(context, p, startMs, endMs));
                    return;
                }
                Toast.makeText(context, R.string.exec_rep_no_data_export, Toast.LENGTH_SHORT).show();
                return;
            }
            switch (action) {
                case PDF:
                    pickPaperThen(context, (execCtx, size) -> new PdfReportManager(execCtx).createExecutiveStatementPdf(p, startMs, endMs, size));
                    break;
                case EXCEL:
                    exportStatementCsv(context, p);
                    break;
                case THERMAL_80MM:
                    printThermal(context, title, buildStatementSummaryText(context, p, startMs, endMs));
                    break;
                case SHARE:
                    showShareChooser(context,
                            () -> shareText(context, title, buildStatementSummaryText(context, p, startMs, endMs)),
                            () -> onExportStatement(context, ExportAction.PDF, p, startMs, endMs),
                            () -> exportStatementCsv(context, p));
                    break;
            }
        }

        private void showShareChooser(@NonNull Context context, Runnable rText, Runnable rPdf, Runnable rCsv) {
            String[] opts = {
                    context.getString(R.string.exec_rep_share_text),
                    context.getString(R.string.exec_rep_share_pdf),
                    context.getString(R.string.exec_rep_share_csv)
            };
            new MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.exec_rep_share_choose)
                    .setItems(opts, (d, which) -> {
                        if (which == 0) rText.run();
                        else if (which == 1) rPdf.run();
                        else rCsv.run();
                    }).show();
        }


        private File execFinancialPdfLocalized(Context c, FinancialReportPayload p, long from, long to, PdfReportManager.PaperSize size){
            if (p.operational) return new PdfReportManager(c).createExecutiveFinancialPdf(p, from, to, size);
            FinancialReportPayload lp = null;
            try { lp = ExecutiveReportBridge.getFinancialDataProvider().load(c, p.reportType, from, to, DatePreset.CUSTOM); } catch (Throwable ignored) {}
            return new PdfReportManager(c).createExecutiveFinancialPdf(lp != null ? lp : p, from, to, size);
        }
        private interface PaperPick { File pick(Context execCtx, PdfReportManager.PaperSize s); }
        private void pickPaperThen(Context c, PaperPick cb){
            final Context appCtx = loc(c.getApplicationContext());
            final PdfReportManager.PaperSize s = "A5".equalsIgnoreCase(com.hpp.accountantpro.utils.PrefsManager.getInstance(appCtx).getPdfPaperSize())
                    ? PdfReportManager.PaperSize.A5 : PdfReportManager.PaperSize.A4;
            AppExecutors.get().io().execute(() -> {
                File f = null;
                Throwable err = null;
                try {
                    f = cb.pick(appCtx, s);
                } catch (Throwable t) {
                    err = t;
                }
                final File finalFile = f;
                final Throwable finalErr = err;
                mainHandler.post(() -> {
                    if (finalErr != null) {
                        Toast.makeText(appCtx, appCtx.getString(R.string.exec_rep_export_failed, String.valueOf(finalErr.getMessage())), Toast.LENGTH_LONG).show();
                        return;
                    }
                    if (finalFile == null || !finalFile.exists()) {
                        Toast.makeText(appCtx, appCtx.getString(R.string.exec_rep_export_failed, "PDF"), Toast.LENGTH_LONG).show();
                        return;
                    }
                    openOrShareFile(c, finalFile, "application/pdf", Intent.ACTION_VIEW);
                });
            });
        }
        private void exportPdfWithPaperPicker(@NonNull Context context, @NonNull String title,
                                              @NonNull String[] headers, @NonNull List<ReportsDao.ReportRow> rows) {
            String[] paperOpts = {
                    context.getString(R.string.paper_size_a4),
                    context.getString(R.string.paper_size_a5)
            };
            Context appCtx = context.getApplicationContext();
            new MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.title_select_paper_size)
                    .setItems(paperOpts, (d, which) -> {
                        PdfReportManager.PaperSize size = (which == 1)
                                ? PdfReportManager.PaperSize.A5 : PdfReportManager.PaperSize.A4;
                        AppExecutors.get().io().execute(() -> {
                            File pdf = new PdfReportManager(appCtx).createReportPdfFile(title, headers, rows, size);
                            mainHandler.post(() -> {
                                if (pdf == null || !pdf.exists()) {
                                    Toast.makeText(appCtx, appCtx.getString(R.string.exec_rep_export_failed, "PDF"), Toast.LENGTH_SHORT).show();
                                    return;
                                }
                                openOrShareFile(context, pdf, "application/pdf", Intent.ACTION_VIEW);
                            });
                        });
                    }).show();
        }

        private void exportFinancialCsv(@NonNull Context context, @NonNull FinancialReportPayload p,
                                        long startMs, long endMs) {
            Context appCtx = context.getApplicationContext();
            AppExecutors.get().io().execute(() -> {
                try {
                    String safeName = sanitizeFileName(p.title) + "_" + ExecutiveDateRangeHelper.formatDate(endMs) + ".csv";
                    File dir = appCtx.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
                    if (dir == null) dir = appCtx.getCacheDir();
                    if (!dir.exists()) dir.mkdirs();
                    File file = new File(dir, safeName);
                    try (BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(file), StandardCharsets.UTF_8))) {
                        bw.write('\ufeff');
                        bw.write(csvCell(p.title));
                        bw.newLine();
                        bw.write(csvCell(ExecutiveDateRangeHelper.formatRange(startMs, endMs)) + "," + csvCell(p.currencySymbol));
                        bw.newLine();
                        bw.write(csvCell(p.exportHeaders[0]) + "," + csvCell(p.exportHeaders[1]) + "," + csvCell(p.exportHeaders[2]));
                        bw.newLine();
                        for (ReportsDao.ReportRow r : p.exportRows) {
                            bw.write(csvCell(r.name) + "," + r.count + "," + r.total);
                            bw.newLine();
                        }
                    }
                    mainHandler.post(() -> {
                        Toast.makeText(appCtx, R.string.exec_rep_export_csv_ready, Toast.LENGTH_SHORT).show();
                        openOrShareFile(context, file, "text/csv", Intent.ACTION_SEND);
                    });
                } catch (Exception e) {
                    mainHandler.post(() -> Toast.makeText(appCtx,
                            appCtx.getString(R.string.exec_rep_export_failed, e.getMessage()), Toast.LENGTH_LONG).show());
                }
            });
        }

        private void exportStatementCsv(@NonNull Context context, @NonNull StatementPayload p) {
            Context appCtx = context.getApplicationContext();
            AppExecutors.get().io().execute(() -> {
                File csv = null;
                try {
                    List<TransactionRow> txRows = new ArrayList<>();
                    for (int i = 0; i < p.entries.size(); i++) {
                        StatementEntry e = p.entries.get(i);
                        TransactionRow tr = new TransactionRow();
                        tr.id = String.valueOf(i + 1);
                        tr.date = e.timestampMs;
                        tr.type = e.type.name();
                        tr.refNumber = e.docNumber;
                        tr.description = e.description;
                        tr.debit = e.debit;
                        tr.credit = e.credit;
                        tr.balance = e.runningBalance;
                        txRows.add(tr);
                    }
                    csv = ExportHelper.exportStatementToCSV(appCtx, p.accountName, txRows);
                } catch (Exception ignored) {}

                if (csv == null || !csv.exists()) {
                    try {
                        File dir = appCtx.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
                        if (dir == null) dir = appCtx.getCacheDir();
                        if (!dir.exists()) dir.mkdirs();
                        csv = new File(dir, "statement_" + sanitizeFileName(p.accountName) + ".csv");
                        try (BufferedWriter bw = new BufferedWriter(new OutputStreamWriter(new FileOutputStream(csv), StandardCharsets.UTF_8))) {
                            bw.write('\ufeff');
                            bw.write("Date,DocNo,Description,Debit,Credit,Balance");
                            bw.newLine();
                            for (StatementEntry e : p.entries) {
                                bw.write(csvCell(e.dateText) + "," + csvCell(e.docNumber) + ","
                                        + csvCell(e.description) + "," + e.debit + "," + e.credit + "," + e.runningBalance);
                                bw.newLine();
                            }
                        }
                    } catch (Exception e) {
                        mainHandler.post(() -> Toast.makeText(appCtx,
                                appCtx.getString(R.string.exec_rep_export_failed, e.getMessage()), Toast.LENGTH_LONG).show());
                        return;
                    }
                }
                final File finalFile = csv;
                mainHandler.post(() -> {
                    Toast.makeText(appCtx, R.string.exec_rep_export_csv_ready, Toast.LENGTH_SHORT).show();
                    openOrShareFile(context, finalFile, "text/csv", Intent.ACTION_SEND);
                });
            });
        }

        private void printThermal(@NonNull Context context, @NonNull String title, @NonNull String body) {
            Context appCtx = context.getApplicationContext();
            ThermalPrinterManager printer = new ThermalPrinterManager(appCtx);
            if (!printer.isThermalConfigured()) {
                Toast.makeText(appCtx, R.string.exec_rep_printer_not_configured, Toast.LENGTH_LONG).show();
                try {
                    Intent i = new Intent(context, PrintSettingsActivity.class);
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(i);
                } catch (Exception ignored) {}
                return;
            }
                        java.lang.reflect.InvocationHandler handler = (proxy, method, args) -> {
                String mn = method.getName().toLowerCase(Locale.ROOT);
                mainHandler.post(() -> {
                    if (mn.contains("success") || mn.contains("done") || mn.contains("complete")) {
                        Toast.makeText(appCtx, R.string.exec_rep_print_success, Toast.LENGTH_SHORT).show();
                    } else if (mn.contains("err") || mn.contains("fail")) {
                        String detail = (args != null && args.length > 0 && args[0] != null) ? String.valueOf(args[0]) : "";
                        Toast.makeText(appCtx, appCtx.getString(R.string.exec_rep_print_failed, detail), Toast.LENGTH_LONG).show();
                    }
                });
                return null;
            };
            ThermalPrinterManager.PrintCallback cb = (ThermalPrinterManager.PrintCallback)
                    java.lang.reflect.Proxy.newProxyInstance(
                            ThermalPrinterManager.PrintCallback.class.getClassLoader(),
                            new Class<?>[]{ThermalPrinterManager.PrintCallback.class},
                            handler);
            printer.printPlainText(title, body, cb);
        }

        private void shareText(@NonNull Context context, @NonNull String title, @NonNull String text) {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            send.putExtra(Intent.EXTRA_SUBJECT, title);
            send.putExtra(Intent.EXTRA_TEXT, text);
            context.startActivity(Intent.createChooser(send, context.getString(R.string.exec_rep_share)));
        }

        private void openOrShareFile(@NonNull Context context, @NonNull File file, @NonNull String mime, @NonNull String action) {
            try {
                Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".provider", file);
                Intent intent = new Intent(action);
                if (Intent.ACTION_SEND.equals(action)) {
                    intent.setType(mime);
                    intent.putExtra(Intent.EXTRA_STREAM, uri);
                } else {
                    intent.setDataAndType(uri, mime);
                }
                intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                Intent chooser = Intent.createChooser(intent, context.getString(R.string.title_open_report));
                if (!(context instanceof android.app.Activity)) {
                    chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                }
                context.startActivity(chooser);
            } catch (Exception e) {
                Toast.makeText(context, context.getString(R.string.exec_rep_export_failed, e.getMessage()), Toast.LENGTH_LONG).show();
            }
        }

        private String buildFinancialSummaryText(@NonNull Context ctx, @NonNull FinancialReportPayload p, long startMs, long endMs) {
            StringBuilder sb = new StringBuilder();
            sb.append(p.title).append("\n");
            sb.append(p.isAsOfDateReport
                    ? ctx.getString(R.string.exec_rep_subtitle_as_of,
                            new SimpleDateFormat("dd/MM/yyyy", Locale.US).format(new Date(endMs)), p.currencySymbol)
                    : ExecutiveDateRangeHelper.formatRange(startMs, endMs)).append("\n");
            sb.append("--------------------------------\n");
            for (ReportGroup g : p.groups) {
                sb.append(g.title).append("\n");
                for (ReportLineItem li : g.items) {
                    sb.append("  - ").append(li.label);
                    if (p.operational && li.subtitle != null) sb.append(" · ").append(li.subtitle);
                    if (li.badgeText != null && !li.badgeText.isEmpty()) sb.append(" [").append(li.badgeText).append("]");
                    if (!p.operational && li.quantityText != null) sb.append(" · ").append(li.subtitle);
                    sb.append(": ").append(li.quantityText != null ? li.quantityText : ExecutiveReportModels.formatCurrency(li.amount, p.currencySymbol)).append("\n");
                }
                sb.append("  = ").append(g.totalLabel).append(": ")
                        .append(ExecutiveReportModels.formatCurrency(g.totalAmount, p.currencySymbol)).append("\n");
            }
            sb.append("--------------------------------\n");
            sb.append(p.finalTotalLabel).append(": ")
                    .append(ExecutiveReportModels.formatCurrency(p.finalTotalAmount, p.currencySymbol)).append("\n");
            return sb.toString();
        }

        private String buildStatementSummaryText(@NonNull Context ctx, @NonNull StatementPayload p, long startMs, long endMs) {
            StringBuilder sb = new StringBuilder();
            sb.append(ctx.getString(R.string.exec_rep_title_statement)).append("\n");
            sb.append(p.accountName).append(" (").append(p.accountCode).append(")\n");
            sb.append(ExecutiveDateRangeHelper.formatRange(startMs, endMs)).append("\n");
            sb.append("--------------------------------\n");
            sb.append(ctx.getString(R.string.exec_rep_stmt_opening_bal)).append(": ")
                    .append(ExecutiveReportModels.formatCurrency(p.openingBalance, p.currencySymbol)).append("\n");
            sb.append(ctx.getString(R.string.exec_rep_stmt_total_debit)).append(": ")
                    .append(ExecutiveReportModels.formatCurrency(p.totalDebit, p.currencySymbol)).append("\n");
            sb.append(ctx.getString(R.string.exec_rep_stmt_total_credit)).append(": ")
                    .append(ExecutiveReportModels.formatCurrency(p.totalCredit, p.currencySymbol)).append("\n");
            sb.append("--------------------------------\n");
            int limit = Math.min(p.entries.size(), 40);
            for (int i = 0; i < limit; i++) {
                StatementEntry e = p.entries.get(i);
                sb.append(e.dateText).append(" | ").append(e.docNumber).append("\n");
                sb.append("  ").append(e.description).append("\n");
                sb.append("  Dr:").append(ExecutiveReportModels.formatAmount(e.debit))
                        .append(" Cr:").append(ExecutiveReportModels.formatAmount(e.credit))
                        .append(" Bal:").append(ExecutiveReportModels.formatAmount(e.runningBalance)).append("\n");
            }
            sb.append("--------------------------------\n");
            sb.append(ctx.getString(R.string.exec_rep_stmt_current_balance)).append(": ")
                    .append(ExecutiveReportModels.formatCurrency(p.currentBalance, p.currencySymbol))
                    .append(" (").append(ctx.getString(p.isDebitBalance
                            ? R.string.exec_rep_stmt_debit_badge : R.string.exec_rep_stmt_credit_badge))
                    .append(")\n");
            return sb.toString();
        }

        private String csvCell(@Nullable String s) {
            if (s == null) return "\"\"";
            return "\"" + s.replace("\"", "\"\"") + "\"";
        }

        private String sanitizeFileName(@Nullable String name) {
            if (name == null || name.trim().isEmpty()) return "report";
            return name.trim().replaceAll("[\\\\/:*?\"<>|\\s]+", "_");
        }
    }
}
