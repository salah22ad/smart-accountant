package com.hpp.accountantpro.ui.reports.executive;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hpp.accountantpro.data.dao.ReportsDao;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class ExecutiveReportModels {

    private ExecutiveReportModels() {}

    public enum ReportType {
        INCOME_STATEMENT(true),
        PROFIT_ZAKAT_TAX(true),
        CASHFLOW_IN_OUT(true),
        TAX_REPORT(true),
        ZAKAT_REPORT(true),
        EXPENSES_SUMMARY(true),
        SALES_SUMMARY(true),
        PRODUCT_PROFIT(true),
        SALES_CUSTOMER(true),
        SALES_ITEM(true),
        PURCHASE_SUPPLIER(true),
        PURCHASE_ITEM(true),
        BALANCE_SHEET(false),
        TRIAL_BALANCE(false),
        INVENTORY_VALUATION(false),
        STOCK_LOW(false);

        public final boolean showComparisonChart;

        ReportType(boolean showComparisonChart) {
            this.showComparisonChart = showComparisonChart;
        }
    }

    public enum DatePreset {
        ALL_TIME, TODAY, THIS_WEEK, THIS_MONTH, THIS_YEAR, CUSTOM
    }

    public enum StatementFilter {
        ALL, INVOICE, RECEIPT, PAYMENT, JOURNAL, OPENING
    }

    public enum ExportAction {
        PDF, EXCEL, THERMAL_80MM, SHARE
    }

    public static class KpiItem {
        public final String label;
        public final String valueText;
        @Nullable public final String badgeText;
        public final boolean badgePositive;
        public final boolean showBadgeArrow;
        public final boolean showKpi4Trend;
        @Nullable public String subLine;

        public KpiItem(String label, String valueText, @Nullable String badgeText) {
            this(label, valueText, badgeText, true, true, false);
        }

        public KpiItem(String label, String valueText, @Nullable String badgeText,
                       boolean badgePositive, boolean showBadgeArrow, boolean showKpi4Trend) {
            this.label = label;
            this.valueText = valueText;
            this.badgeText = badgeText;
            this.badgePositive = badgePositive;
            this.showBadgeArrow = showBadgeArrow;
            this.showKpi4Trend = showKpi4Trend;
        }

        @Nullable public String subText(){ return subLine; }
        public KpiItem withSub(@Nullable String s){ this.subLine = s; return this; }
    }

    public static class ChartSeries {
        public final String label;
        public final List<Float> values;
        public final int colorRes;
        public final int fillDrawableRes;

        public ChartSeries(String label, List<Float> values, int colorRes, int fillDrawableRes) {
            this.label = label;
            this.values = values != null ? values : new ArrayList<>();
            this.colorRes = colorRes;
            this.fillDrawableRes = fillDrawableRes;
        }
    }

    public static class ReportLineItem {
        @Nullable public String shiftId;
        @Nullable public String quantityText;
        public static final int TONE_NONE = 0;
        public static final int TONE_DEBIT = 1;
        public static final int TONE_CREDIT = 2;
        public static final int TONE_BALANCED = 3;

        public final String label;
        @Nullable public final String subtitle;
        public final double amount;
        public final boolean isDeduction;
        @Nullable public final String badgeText;
        public final int badgeTone;

        public ReportLineItem(String label, @Nullable String subtitle, double amount, boolean isDeduction) {
            this(label, subtitle, amount, isDeduction, null, TONE_NONE);
        }

        public ReportLineItem(String label, @Nullable String subtitle, double amount, boolean isDeduction,
                              @Nullable String badgeText, int badgeTone) {
            this.label = label;
            this.subtitle = subtitle;
            this.amount = amount;
            this.isDeduction = isDeduction;
            this.badgeText = badgeText;
            this.badgeTone = badgeTone;
        }
    }

    public static class ReportGroup {
        public final String title;
        public final String totalLabel;
        public final double totalAmount;
        public final List<ReportLineItem> items;
        public final boolean expandedByDefault;
        @Nullable public final String highlightBannerLabel;
        @Nullable public final Double highlightBannerAmount;

        public ReportGroup(String title, String totalLabel, double totalAmount,
                           List<ReportLineItem> items, boolean expandedByDefault,
                           @Nullable String highlightBannerLabel,
                           @Nullable Double highlightBannerAmount) {
            this.title = title;
            this.totalLabel = totalLabel;
            this.totalAmount = totalAmount;
            this.items = items != null ? items : new ArrayList<>();
            this.expandedByDefault = expandedByDefault;
            this.highlightBannerLabel = highlightBannerLabel;
            this.highlightBannerAmount = highlightBannerAmount;
        }
    }

    public static class FinancialReportPayload {
        public boolean operational;
        public boolean countsOnly;
        public ReportType reportType = ReportType.INCOME_STATEMENT;
        public String title = "";
        public String currencySymbol = "";
        public String chartTitle = "";
        public List<String> chartLabels = new ArrayList<>();
        public List<ChartSeries> chartSeries = new ArrayList<>();
        public KpiItem kpi1;
        public KpiItem kpi2;
        public KpiItem kpi3;
        public KpiItem kpi4;
        public List<ReportGroup> groups = new ArrayList<>();
        public String finalTotalLabel = "";
        public double finalTotalAmount = 0.0;
        public boolean showAmountInWords = true;
        public double amountInWordsValue = 0.0;
        public String[] exportHeaders = new String[]{"", "", ""};
        public List<ReportsDao.ReportRow> exportRows = new ArrayList<>();
        public boolean isPreviewData = false;
        public boolean isAsOfDateReport = false;
    }

    public static class StatementEntry {
        public final long timestampMs;
        public final String dateText;
        public final String docNumber;
        public final String description;
        public final StatementFilter type;
        public final double debit;
        public final double credit;
        public final double runningBalance;

        public StatementEntry(String dateText, String docNumber, String description,
                              StatementFilter type, double debit, double credit, double runningBalance) {
            this(0L, dateText, docNumber, description, type, debit, credit, runningBalance);
        }

        public StatementEntry(long timestampMs, String dateText, String docNumber, String description,
                              StatementFilter type, double debit, double credit, double runningBalance) {
            this.timestampMs = timestampMs;
            this.dateText = dateText != null ? dateText : "-";
            this.docNumber = docNumber != null ? docNumber : "-";
            this.description = description != null ? description : "";
            this.type = type != null ? type : StatementFilter.JOURNAL;
            this.debit = debit;
            this.credit = credit;
            this.runningBalance = runningBalance;
        }
    }

    public static class StatementPayload {
        @Nullable public String partnerId = null;
        @Nullable public String accountId = null;
        public String accountName = "";
        public String accountCode = "";
        public String accountPhone = "";
        public String currencySymbol = "";
        public double openingBalance = 0.0;
        public double currentBalance = 0.0;
        public double totalDebit = 0.0;
        public double totalCredit = 0.0;
        public boolean isDebitBalance = true;
        public List<StatementEntry> entries = new ArrayList<>();
        public boolean isPreviewData = false;
    }

    @NonNull
    public static String formatAmount(double amount) {
        DecimalFormatSymbols sym = DecimalFormatSymbols.getInstance(Locale.US);
        boolean isWhole = Math.abs(amount - Math.rint(amount)) < 0.005;
        DecimalFormat df = new DecimalFormat(isWhole ? "#,##0" : "#,##0.00", sym);
        return df.format(Math.abs(amount) < 0.005 ? 0.0 : amount);
    }

    @NonNull
    public static String formatCompact(float v) {
        float abs = Math.abs(v);
        if (abs >= 1_000_000f) return String.format(Locale.US, "%.1fM", v / 1_000_000f);
        if (abs >= 1_000f) {
            float k = v / 1_000f;
            return Math.abs(k - Math.rint(k)) < 0.05f
                    ? String.format(Locale.US, "%.0fK", k)
                    : String.format(Locale.US, "%.1fK", k);
        }
        return String.format(Locale.US, "%.0f", v);
    }

    @NonNull
    public static String formatQty(double qty) {
        DecimalFormatSymbols sym = DecimalFormatSymbols.getInstance(Locale.US);
        boolean isWhole = Math.abs(qty - Math.rint(qty)) < 0.001;
        DecimalFormat df = new DecimalFormat(isWhole ? "#,##0" : "#,##0.##", sym);
        return df.format(qty);
    }

    @NonNull
    public static String formatCurrency(double amount, @Nullable String currency) {
        String formatted = formatAmount(amount);
        if (currency == null || currency.trim().isEmpty()) {
            return formatted;
        }
        return formatted + " " + currency.trim();
    }
}
