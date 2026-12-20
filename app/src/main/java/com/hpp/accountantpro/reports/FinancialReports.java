package com.hpp.accountantpro.reports;

import android.content.Context;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.ReportsDao;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.StockMovement;
import com.hpp.accountantpro.data.models.LedgerLineItem;
import com.hpp.accountantpro.utils.AccountConstants;
import com.hpp.accountantpro.utils.UnitConversionHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * P3-4: حسابات التقارير المالية — منطق صرف بلا UI.
 * كل النصوص من موارد الترجمة (getString) حسب لغة التطبيق، ولا نص مضمّن هنا.
 */
public class FinancialReports {

    public static class SheetRow {
        public final String label;
        public final double amount;
        public final boolean total;

        public SheetRow(String label, double amount) {
            this(label, amount, false);
        }

        public SheetRow(String label, double amount, boolean total) {
            this.label = label;
            this.amount = amount;
            this.total = total;
        }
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
        List<LedgerLineItem> ledger = db.journalDao().getAccountLedgerSync(a.id, from, to);
        if (ledger != null)
            for (LedgerLineItem it : ledger)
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
            else if ("LIABILITY".equals(t) || "LIABILITIES".equals(t)) liabilities += ("CREDIT".equals(a.nature) ? -net : net);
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
        rows.add(new SheetRow(s(R.string.fr_row_liab_eq_total), liabilities + equityBase + result, true));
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
            List<LedgerLineItem> ledger =
                    db.journalDao().getAccountLedgerSync(a.id, from, to);
            if (ledger != null) for (LedgerLineItem it : ledger) {
                inflow += it.debit; outflow += it.credit;
            }
        }
        List<SheetRow> rows = new ArrayList<>();
        rows.add(new SheetRow(s(R.string.fr_row_cash_in), inflow));
        rows.add(new SheetRow(s(R.string.fr_row_cash_out), outflow));
        rows.add(new SheetRow(s(R.string.fr_row_net_cash), inflow - outflow, true));
        return rows;
    }

    /** تقرير الضريبة: مجموع مباشر من قاعدة البيانات بمدى زمني (بلا سقف صفوف). */
    public List<SheetRow> vatReport(long from, long to) {
        ReportsDao dao = db.reportsDao();
        double out = dao.sumTaxByTypeInRangeSync("SALES", from, to)
                - dao.sumTaxByTypeInRangeSync("SALES_RETURN", from, to);
        double in = dao.sumTaxByTypeInRangeSync("PURCHASE", from, to)
                - dao.sumTaxByTypeInRangeSync("PURCHASE_RETURN", from, to);
        List<SheetRow> rows = new ArrayList<>();
        rows.add(new SheetRow(s(R.string.fr_row_vat_output), out));
        rows.add(new SheetRow(s(R.string.fr_row_vat_input), in));
        rows.add(new SheetRow(s(R.string.fr_row_vat_due), out - in, true));
        return rows;
    }

    /** تقرير الأرباح: إيرادات - مصروفات (صفوف صريحة بلا اعتماد على ترتيب الميزانية). */
    public List<SheetRow> profits(long from, long to) {
        double revenue = 0, expense = 0;
        List<Account> all = db.accountDao().getAllAccountsFullSync();
        if (all != null) for (Account a : all) {
            if (!isLeafActive(a)) continue;
            double net = netMovement(a, from, to);
            String t = a.type != null ? a.type : "";
            if ("REVENUE".equals(t)) revenue += ("CREDIT".equals(a.nature) ? -net : net);
            else if ("EXPENSE".equals(t)) expense += ("DEBIT".equals(a.nature) ? net : -net);
        }
        List<SheetRow> rows = new ArrayList<>();
        rows.add(new SheetRow(s(R.string.fr_row_revenue), revenue));
        rows.add(new SheetRow(s(R.string.fr_row_expense), expense));
        rows.add(new SheetRow(s(R.string.fr_row_period_result), revenue - expense, true));
        return rows;
    }

    /** تقرير المصروفات: كل حساب مصروف نشط وله حركة في الفترة + الإجمالي. */
    public List<SheetRow> expensesByAccount(long from, long to) {
        List<SheetRow> rows = new ArrayList<>();
        double total = 0;
        List<Account> all = db.accountDao().getAllAccountsFullSync();
        if (all != null) for (Account a : all) {
            if (!isLeafActive(a)) continue;
            String t = a.type != null ? a.type : "";
            if (!"EXPENSE".equals(t)) continue;
            double net = netMovement(a, from, to);
            double amt = "DEBIT".equals(a.nature) ? net : -net;
            if (Math.abs(amt) < 0.005) continue;
            total += amt;
            String code = a.code != null ? a.code : "";
            String name = a.name != null ? a.name : "";
            rows.add(new SheetRow(code + " - " + name, amt));
        }
        rows.add(new SheetRow(s(R.string.fr_exp_total), total, true));
        return rows;
    }

    /** تقرير أرباح الأصناف: إيراد الصنف ناقص تكلفته + الإجمالي. */
    public List<SheetRow> productProfit(long from, long to) {
        List<SheetRow> rows = new ArrayList<>();
        double total = 0;
        List<ReportsDao.ReportRow> data = db.reportsDao().getProductProfit(from, to);
        if (data != null) for (ReportsDao.ReportRow r : data) {
            total += r.total;
            String name = r.name != null ? r.name : "";
            String qty = UnitConversionHelper.formatQty(r.count);
            rows.add(new SheetRow(name + "  (" + qty + ")", r.total));
        }
        rows.add(new SheetRow(s(R.string.fr_pp_total), total, true));
        return rows;
    }

    /** كارت حركة الصنف (كل الحركات). */
    public List<StockMovement> stockCard(String productId) {
        return db.stockMovementDao().getMovementsByProductSync(productId);
    }

    /** كارت حركة الصنف داخل فترة. */
    public List<StockMovement> stockCard(String productId, long from, long to) {
        return db.stockMovementDao().getMovementsByProductInRangeSync(productId, from, to);
    }

    /** رصيد افتتاحي للصنف قبل بداية الفترة. */
    public double stockOpeningQty(String productId, long from) {
        return db.stockMovementDao().getNetQtyBeforeSync(productId, from);
    }
}
