package com.hpp.accountantpro.utils;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * أدوات مساعدة صافية لحساب مطابقة إغلاق الوردية (Z-Report) وتوليد نص التقرير المنسّق.
 */
public final class ShiftClosingHelper {

    public static final int STATUS_MATCHED = 0;
    public static final int STATUS_SHORTAGE = -1;
    public static final int STATUS_SURPLUS = 1;

    private static final double TOLERANCE = 0.005;

    private ShiftClosingHelper() {}

    public static double calculateVariance(double expectedBookBalance, double actualCountedCash) {
        return Math.round((actualCountedCash - expectedBookBalance) * 100.0) / 100.0;
    }

    public static int classifyVariance(double variance) {
        if (Math.abs(variance) < TOLERANCE) return STATUS_MATCHED;
        return variance < 0 ? STATUS_SHORTAGE : STATUS_SURPLUS;
    }

    /** توافق خلفي للمستدعين والاختبارات (مثل PhaseCVerificationTest) التي لا تمرر عملة الصندوق */
    public static String buildZReportText(String shopName,
                                          String cashierName,
                                          String boxName,
                                          String currencySymbol,
                                          long shiftStartMillis,
                                          long shiftEndMillis,
                                          int salesCount,
                                          double totalSales,
                                          double cashSales,
                                          double creditSales,
                                          int returnsCount,
                                          double salesReturns,
                                          double purchasesTotal,
                                          double receiptsTotal,
                                          double paymentsTotal,
                                          double expectedBookBalance,
                                          double actualCounted,
                                          double variance,
                                          String statusLabel,
                                          String refNumber,
                                          String notes,
                                          boolean isArabic) {
        return buildZReportText(shopName, cashierName, boxName, currencySymbol, currencySymbol, shiftStartMillis, shiftEndMillis, salesCount, totalSales, cashSales, creditSales, returnsCount, salesReturns, purchasesTotal, receiptsTotal, paymentsTotal, expectedBookBalance, actualCounted, variance, statusLabel, refNumber, notes, isArabic);
    }

    public static String buildZReportText(String shopName,
                                          String cashierName,
                                          String boxName,
                                          String currencySymbol,
                                          String boxCurrencySymbol,
                                          long shiftStartMillis,
                                          long shiftEndMillis,
                                          int salesCount,
                                          double totalSales,
                                          double cashSales,
                                          double creditSales,
                                          int returnsCount,
                                          double salesReturns,
                                          double purchasesTotal,
                                          double receiptsTotal,
                                          double paymentsTotal,
                                          double expectedBookBalance,
                                          double actualCounted,
                                          double variance,
                                          String statusLabel,
                                          String refNumber,
                                          String notes,
                                          boolean isArabic) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        String sym = (currencySymbol != null && !currencySymbol.trim().isEmpty()) ? (" " + currencySymbol.trim()) : "";
        String boxSym = (boxCurrencySymbol != null && !boxCurrencySymbol.trim().isEmpty()) ? (" " + boxCurrencySymbol.trim()) : sym;
        StringBuilder sb = new StringBuilder();
        if (isArabic) {
            sb.append("تقرير إغلاق الوردية (Z-Report)\n");
            if (shopName != null && !shopName.isEmpty()) sb.append("المنشأة: ").append(shopName).append("\n");
            if (refNumber != null && !refNumber.isEmpty()) sb.append("رقم الإغلاق: ").append(refNumber).append("\n");
            sb.append("الكاشير: ").append(cashierName != null ? cashierName : "-").append("\n");
            sb.append("الصندوق: ").append(boxName != null ? boxName : "-").append("\n");
            sb.append("الفترة: ").append(sdf.format(new Date(shiftStartMillis)))
                    .append(" → ").append(sdf.format(new Date(shiftEndMillis))).append("\n");
            sb.append("------------------------------\n");
            sb.append("عدد فواتير البيع: ").append(salesCount).append("\n");
            sb.append("إجمالي المبيعات: ").append(fmt(totalSales)).append(sym).append("\n");
            sb.append("• مبيعات نقدية: ").append(fmt(cashSales)).append(sym).append("\n");
            sb.append("• مبيعات آجلة: ").append(fmt(creditSales)).append(sym).append("\n");
            sb.append("مرتجعات المبيعات (").append(returnsCount).append("): ").append(fmt(salesReturns)).append(sym).append("\n");
            sb.append("المشتريات: ").append(fmt(purchasesTotal)).append(sym).append("\n");
            sb.append("سندات القبض: ").append(fmt(receiptsTotal)).append(sym).append("\n");
            sb.append("سندات الصرف والمصروفات: ").append(fmt(paymentsTotal)).append(sym).append("\n");
            sb.append("------------------------------\n");
            sb.append("الرصيد الدفتري المتوقع: ").append(fmt(expectedBookBalance)).append(boxSym).append("\n");
            sb.append("النقد الفعلي المعدود: ").append(fmt(actualCounted)).append(boxSym).append("\n");
            sb.append("الفارق (").append(statusLabel).append("): ")
                    .append(variance > 0 ? "+" : "").append(fmt(variance)).append(boxSym).append("\n");
            if (notes != null && !notes.trim().isEmpty()) {
                sb.append("ملاحظات: ").append(notes.trim()).append("\n");
            }
        } else {
            sb.append("Shift Closing Report (Z-Report)\n");
            if (shopName != null && !shopName.isEmpty()) sb.append("Business: ").append(shopName).append("\n");
            if (refNumber != null && !refNumber.isEmpty()) sb.append("Closing Ref: ").append(refNumber).append("\n");
            sb.append("Cashier: ").append(cashierName != null ? cashierName : "-").append("\n");
            sb.append("Cash Box: ").append(boxName != null ? boxName : "-").append("\n");
            sb.append("Period: ").append(sdf.format(new Date(shiftStartMillis)))
                    .append(" -> ").append(sdf.format(new Date(shiftEndMillis))).append("\n");
            sb.append("------------------------------\n");
            sb.append("Sales Invoices: ").append(salesCount).append("\n");
            sb.append("Total Sales: ").append(fmt(totalSales)).append(sym).append("\n");
            sb.append("• Cash Sales: ").append(fmt(cashSales)).append(sym).append("\n");
            sb.append("• Credit Sales: ").append(fmt(creditSales)).append(sym).append("\n");
            sb.append("Sales Returns (").append(returnsCount).append("): ").append(fmt(salesReturns)).append(sym).append("\n");
            sb.append("Purchases: ").append(fmt(purchasesTotal)).append(sym).append("\n");
            sb.append("Cash Receipts: ").append(fmt(receiptsTotal)).append(sym).append("\n");
            sb.append("Payments & Expenses: ").append(fmt(paymentsTotal)).append(sym).append("\n");
            sb.append("------------------------------\n");
            sb.append("Expected Book Cash: ").append(fmt(expectedBookBalance)).append(boxSym).append("\n");
            sb.append("Actual Counted Cash: ").append(fmt(actualCounted)).append(boxSym).append("\n");
            sb.append("Variance (").append(statusLabel).append("): ")
                    .append(variance > 0 ? "+" : "").append(fmt(variance)).append(boxSym).append("\n");
            if (notes != null && !notes.trim().isEmpty()) {
                sb.append("Notes: ").append(notes.trim()).append("\n");
            }
        }
        return sb.toString();
    }

    public static String buildCurrencyBreakdownSection(java.util.Map<String, double[]> byCurrency,
                                                       String headerTitle,
                                                       boolean isArabic) {
        if (byCurrency == null || byCurrency.isEmpty()) return "";
        StringBuilder sb = new StringBuilder();
        sb.append("------------------------------\n");
        sb.append(headerTitle).append("\n");
        for (java.util.Map.Entry<String, double[]> entry : byCurrency.entrySet()) {
            String curSym = entry.getKey();
            double inAmt = entry.getValue()[0];
            double outAmt = entry.getValue()[1];
            double netAmt = Math.round((inAmt - outAmt) * 100.0) / 100.0;
            String netSign = netAmt > 0 ? "+" : "";
            if (isArabic) {
                sb.append("• ").append(curSym).append(": ")
                        .append("وارد ").append(fmt(inAmt))
                        .append(" | صادر ").append(fmt(outAmt))
                        .append(" | صافي ").append(netSign).append(fmt(netAmt))
                        .append("\n");
            } else {
                sb.append("• ").append(curSym).append(": ")
                        .append("In ").append(fmt(inAmt))
                        .append(" | Out ").append(fmt(outAmt))
                        .append(" | Net ").append(netSign).append(fmt(netAmt))
                        .append("\n");
            }
        }
        return sb.toString();
    }

    private static String fmt(double val) {
        return String.format(Locale.US, "%,.2f", val);
    }
}
