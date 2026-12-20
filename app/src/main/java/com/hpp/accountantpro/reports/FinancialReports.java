package com.hpp.accountantpro.reports;

import android.content.Context;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.StockMovement;
import com.hpp.accountantpro.utils.AccountConstants;

import java.util.ArrayList;
import java.util.List;

/**
 * P3-4: حسابات التقارير المالية — منطق صرف بلا UI.
 * قاعدة المشروع: كل النصوص من موارد الترجمة (getString) حسب لغة التطبيق،
 * ولا يُسمح بأي نص مضمّن هنا (يفحصه الفحص الذاتي آلياً).
 */
public class FinancialReports {

    public static class SheetRow {
        public final String label;
        public final double amount;
        public SheetRow(String label, double amount) { this.label = label; this.amount = amount; }
    }

    private final AppDatabase db;
    private final Context appContext;

    public FinancialReports(Context context, AppDatabase db) {
        this.appContext = context.getApplicationContext();
        this.db = db;
    }

    private String s(int resId) { return appContext.getString(resId); }

    /** صافي الحركة (مدين - دائن) لحساب واحد في فترة. */
    private double netMovement(Account a, long from, long to) {
        double net = 0.0;
        List<com.hpp.accountantpro.data.dao.LedgerLineItem> ledger =
                db.journalDao().getAccountLedgerSync(a.id, from, to);
        if (ledger != null)
            for (com.hpp.accountantpro.data.dao.LedgerLineItem it : ledger)
                net += it.debit - it.credit;
        return net;
    }

    private boolean isLeafActive(Account a) {
        return !a.isDeleted && a.isActive && a.isLeaf;
    }

    /** الميزانية العمومية. */
    public List<SheetRow> balanceSheet(long from, long to) {
        double assets = 0, liabilities = 0, equityBase = 0, revenue = 0, expense = 0;
        List<Account> all = db.accountDao().getAllAccountsFullSync();
        if (all != null) for (Account a : all) {
            if (!isLeafActive(a)) continue;
            double net = netMovement(a, from, to);
            String t = a.type != null ? a.type : "";
            if ("ASSET".equals(t)) assets += ("DEBIT".equals(a.nature) ? net : -net);
            else if ("LIABILITIES".equals(t)) liabilities += ("CREDIT".equals(a.nature) ? -net : net);
            else if ("EQUITY".equals(t)) equityBase += ("CREDIT".equals(a.nature) ? -net : net);
            else if ("REVENUE".equals(t)) revenue += ("CREDIT".equals(a.nature) ? -net : net);
            else if ("EXPENSE".equals(t)) expense += ("DEBIT".equals(a.nature) ? net : -net);
        }
        double result = revenue - expense;
        List<SheetRow> rows = new ArrayList<>();
        rows.add(new SheetRow(s(R.string.fr_row_assets), assets));
        rows.add(new SheetRow(s(R.string.fr_row_liabilities), liabilities));
        rows.add(new SheetRow(s(R.string.fr_row_equity_opening), equityBase));
        rows.add(new SheetRow(s(R.string.fr_row_revenue), revenue));
        rows.add(new SheetRow(s(R.string.fr_row_expense), expense));
        rows.add(new SheetRow(s(R.string.fr_row_period_result), result));
        rows.add(new SheetRow(s(R.string.fr_row_liab_eq_total), liabilities + equityBase + result));
        return rows;
    }

    /** التدفق النقدي: حركة حسابات الصناديق والبنوك. */
    public List<SheetRow> cashFlow(long from, long to) {
        double inflow = 0, outflow = 0;
        List<Account> all = db.accountDao().getAllAccountsFullSync();
        if (all != null) for (Account a : all) {
            if (!isLeafActive(a) || a.code == null) continue;
            boolean cash = a.code.equals(AccountConstants.CODE_CASH_BOXES)
                    || a.code.equals(AccountConstants.CODE_BANKS)
                    || a.code.startsWith(AccountConstants.CODE_CASH_BOXES)
                    || a.code.startsWith(AccountConstants.CODE_BANKS);
            if (!cash) continue;
            List<com.hpp.accountantpro.data.dao.LedgerLineItem> ledger =
                    db.journalDao().getAccountLedgerSync(a.id, from, to);
            if (ledger != null) for (com.hpp.accountantpro.data.dao.LedgerLineItem it : ledger) {
                inflow += it.debit; outflow += it.credit;
            }
        }
        List<SheetRow> rows = new ArrayList<>();
        rows.add(new SheetRow(s(R.string.fr_row_cash_in), inflow));
        rows.add(new SheetRow(s(R.string.fr_row_cash_out), outflow));
        rows.add(new SheetRow(s(R.string.fr_row_net_cash), inflow - outflow));
        return rows;
    }

    /** تقرير الضريبة. */
    public List<SheetRow> vatReport(long from, long to) {
        double out = 0, in = 0;
        List<InvoiceHeader> sales = db.invoiceDao().getPostedInvoicesByTypeSync("SALES", 2000);
        List<InvoiceHeader> purch = db.invoiceDao().getPostedInvoicesByTypeSync("PURCHASE", 2000);
        if (sales != null) for (InvoiceHeader h : sales)
            if (h.date != null && h.date >= from && h.date <= to) out += h.taxAmount;
        if (purch != null) for (InvoiceHeader h : purch)
            if (h.date != null && h.date >= from && h.date <= to) in += h.taxAmount;
        List<SheetRow> rows = new ArrayList<>();
        rows.add(new SheetRow(s(R.string.fr_row_vat_output), out));
        rows.add(new SheetRow(s(R.string.fr_row_vat_input), in));
        rows.add(new SheetRow(s(R.string.fr_row_vat_due), out - in));
        return rows;
    }

    /** تقرير الأرباح: إيرادات - مصروفات. */
    public List<SheetRow> profits(long from, long to) {
        return balanceSheet(from, to).subList(3, 6);
    }

    /** كارت حركة الصنف. */
    public List<StockMovement> stockCard(String productId) {
        return db.stockMovementDao().getMovementsByProduct(productId);
    }
}
