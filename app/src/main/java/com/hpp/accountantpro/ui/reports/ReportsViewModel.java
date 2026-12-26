package com.hpp.accountantpro.ui.reports;

import android.app.Application;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.AccountDao;
import com.hpp.accountantpro.data.dao.JournalDao;
import com.hpp.accountantpro.data.dao.PartnerDao;
import com.hpp.accountantpro.data.dao.ReportsDao;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.Voucher;
import com.hpp.accountantpro.data.models.LedgerLineItem;
import com.hpp.accountantpro.data.models.TransactionRow;
import com.hpp.accountantpro.data.models.TrialBalanceRow;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ReportsViewModel extends AndroidViewModel {

    private final ReportsDao dao;
    private final JournalDao journalDao;
    private final AccountDao accountDao;
    private final PartnerDao partnerDao;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private final MutableLiveData<Double> categoryTotalAmount = new MutableLiveData<>();
    private final MutableLiveData<Integer> categoryTotalCount = new MutableLiveData<>();
    private final MutableLiveData<StatementData> statementData = new MutableLiveData<>();
    private final MutableLiveData<long[]> sharedDateRange = new MutableLiveData<>();

    public ReportsViewModel(Application app) {
        super(app);
        AppDatabase db = AppDatabase.getDatabase(app);
        dao = db.reportsDao();
        journalDao = db.journalDao();
        accountDao = db.accountDao();
        partnerDao = db.partnerDao();
    }

    public LiveData<Double> getCategoryTotalAmount() { return categoryTotalAmount; }
    public LiveData<Integer> getCategoryTotalCount() { return categoryTotalCount; }
    public LiveData<StatementData> getStatementData() { return statementData; }
    public LiveData<List<Partner>> getAllPartners() { return partnerDao.getAllPartners(); }
    public LiveData<long[]> getSharedDateRange() { return sharedDateRange; }
    public void setSharedDateRange(long from, long to) { sharedDateRange.setValue(new long[]{from, to}); }

    public LiveData<List<ReportsDao.ReportRow>> getReportData(String type, long from, long to) {
        MutableLiveData<List<ReportsDao.ReportRow>> data = new MutableLiveData<>();
        executor.execute(() -> data.postValue(fetchReportDataInternal(type, from, to)));
        return data;
    }

    public void calculateCategorySummary(int categoryIndex, long from, long to) {
        executor.execute(() -> {
            double total = 0;
            int count = 0;
            ReportsDao.ReportRow summaryRow = null;
            var user = com.hpp.accountantpro.utils.SessionManager.getInstance(getApplication()).getCurrentUser();
            if (!com.hpp.accountantpro.utils.StaffReports.allowed(user)) return;
            int personal = com.hpp.accountantpro.utils.StaffReports.category(user);
            if (personal != 0) {
                if (categoryIndex != personal) return;
                var rows = AppDatabase.getDatabase(getApplication()).dashboardDao().personalRows(user,from,to);
                count = rows.size();
                for (var row : rows) total += personal == 3 ? row.revenue + row.cost : row.revenue - row.cost;
            } else if (categoryIndex == 0) {
                List<TrialBalanceRow> tb = journalDao.getTrialBalanceSync(from, to);
                if (tb != null) {
                    count = tb.size();
                    for (TrialBalanceRow r : tb) total += r.totalDebit;
                }
            } else if (categoryIndex == 1) {
                summaryRow = dao.getDailySalesSummary(from, to);
            } else if (categoryIndex == 2) {
                summaryRow = dao.getDailyPurchasesSummary(from, to);
            } else if (categoryIndex == 3) {
                List<ReportsDao.ReportRow> inv = dao.getInventoryValuation();
                if (inv != null) {
                    count = inv.size();
                    for (ReportsDao.ReportRow r : inv) total += r.total;
                }
            }
            if (summaryRow != null) {
                total = summaryRow.total;
                count = (int) summaryRow.count;
            }
            categoryTotalAmount.postValue(total);
            categoryTotalCount.postValue(count);
        });
    }

    public void loadStatement(String partnerId, String accountId, long fromDate, long toDate) {
        executor.execute(() -> {
            Application app = getApplication();
            StatementData result = new StatementData();
            Partner partner = (partnerId != null && !partnerId.isEmpty())
                    ? partnerDao.getPartnerByIdSync(partnerId) : null;

            String resolvedAccountId = accountId;
            if ((resolvedAccountId == null || resolvedAccountId.isEmpty()) && partner != null) {
                resolvedAccountId = partner.accountId;
            }

            Account account = (resolvedAccountId != null && !resolvedAccountId.isEmpty())
                    ? accountDao.getAccountByIdSync(resolvedAccountId) : null;

            boolean isCreditNature = (account != null && "CREDIT".equals(account.nature))
                    || (partner != null && "SUPPLIER".equals(partner.type));

            result.title = partner != null ? partner.name : (account != null ? account.name : app.getString(R.string.account_statement));
            result.code = account != null ? account.code : "-";
            result.phone = partner != null && partner.phone != null ? partner.phone : "";
            result.isCreditNature = isCreditNature;

            List<TransactionRow> rows = new ArrayList<>();
            double totalDebit = 0.0;
            double totalCredit = 0.0;
            double runningBalance = 0.0;

            if (account != null) {
                double openNetDebit = journalDao.getOpeningNetDebitBeforeSync(account.id, fromDate);
                double openingBal = isCreditNature ? -openNetDebit : openNetDebit;
                result.openingBalance = openingBal;

                if (Math.abs(openingBal) > 0.005) {
                    TransactionRow openRow = new TransactionRow();
                    openRow.id = "OPENING";
                    openRow.date = fromDate;
                    openRow.refNumber = "-";
                    openRow.description = app.getString(R.string.opening_balance_row);
                    if (openNetDebit >= 0) {
                        openRow.debit = openNetDebit;
                        openRow.credit = 0.0;
                    } else {
                        openRow.debit = 0.0;
                        openRow.credit = Math.abs(openNetDebit);
                    }
                    runningBalance = openingBal;
                    openRow.balance = runningBalance;
                    rows.add(openRow);
                }

                List<LedgerLineItem> ledger = journalDao.getAccountLedgerSync(account.id, fromDate, toDate);
                if (ledger != null) {
                    for (LedgerLineItem item : ledger) {
                        TransactionRow r = new TransactionRow();
                        r.id = item.entryId;
                        r.date = item.entryDate;
                        r.type = item.referenceType;
                        r.refNumber = item.entryNumber;
                        r.description = (item.lineDescription != null && !item.lineDescription.isEmpty())
                                ? item.lineDescription : item.entryDescription;
                        r.debit = item.debit;
                        r.credit = item.credit;
                        totalDebit += item.debit;
                        totalCredit += item.credit;
                        runningBalance += isCreditNature ? (item.credit - item.debit) : (item.debit - item.credit);
                        r.balance = runningBalance;
                        rows.add(r);
                    }
                }
            }

            // بديل متوافق للبيانات القديمة التي قد لا تملك قيوداً في journal_entries
            if (rows.isEmpty() && partner != null) {
                List<InvoiceHeader> invs = dao.getPartnerInvoices(partner.id, fromDate, toDate);
                List<Voucher> vouchers = dao.getPartnerVouchers(partner.id, fromDate, toDate);
                List<TransactionRow> legacy = new ArrayList<>();

                if (invs != null) {
                    for (InvoiceHeader h : invs) {
                        TransactionRow r = new TransactionRow();
                        r.id = h.id;
                        r.date = h.date != null ? h.date : 0L;
                        r.refNumber = h.invoiceNumber;
                        String num = h.invoiceNumber != null ? h.invoiceNumber : "";
                        if ("PURCHASE".equals(h.type)) {
                            r.description = app.getString(R.string.activity_purchase_invoice, num);
                            r.credit = h.netAmount;
                        } else if ("SALES_RETURN".equals(h.type)) {
                            r.description = app.getString(R.string.activity_sales_return, num);
                            r.credit = h.netAmount;
                        } else if ("PURCHASE_RETURN".equals(h.type)) {
                            r.description = app.getString(R.string.activity_purchase_return, num);
                            r.debit = h.netAmount;
                        } else {
                            r.description = app.getString(R.string.activity_sales_invoice, num);
                            r.debit = h.netAmount;
                        }
                        legacy.add(r);
                    }
                }
                if (vouchers != null) {
                    for (Voucher v : vouchers) {
                        TransactionRow r = new TransactionRow();
                        r.id = v.id;
                        r.date = v.date != null ? v.date : 0L;
                        r.refNumber = v.voucherNumber;
                        boolean isReceipt = "RECEIPT".equals(v.type);
                        r.description = (v.description != null && !v.description.isEmpty())
                                ? v.description
                                : app.getString(isReceipt ? R.string.activity_receipt_voucher : R.string.activity_payment_voucher,
                                v.voucherNumber != null ? v.voucherNumber : "");
                        if (isReceipt) {
                            r.credit = v.amount;
                        } else {
                            r.debit = v.amount;
                        }
                        legacy.add(r);
                    }
                }
                Collections.sort(legacy);
                for (TransactionRow r : legacy) {
                    totalDebit += r.debit;
                    totalCredit += r.credit;
                    runningBalance += isCreditNature ? (r.credit - r.debit) : (r.debit - r.credit);
                    r.balance = runningBalance;
                    rows.add(r);
                }
            }

            result.totalDebit = totalDebit;
            result.totalCredit = totalCredit;
            result.netBalance = runningBalance;
            result.rows = rows;
            statementData.postValue(result);
        });
    }

    public List<ReportsDao.ReportRow> fetchReportDataSync(String type, long from, long to) {
        return fetchReportDataInternal(type, from, to);
    }

    private List<ReportsDao.ReportRow> fetchReportDataInternal(String type, long from, long to) {
        switch (type) {
            case "SALES_CUSTOMER": return dao.getSalesByCustomer(from, to);
            case "SALES_ITEM": return dao.getSalesByProduct(from, to);
            case "PURCHASE_SUPPLIER": return dao.getPurchasesBySupplier(from, to);
            case "PURCHASE_ITEM": return dao.getPurchasesByProduct(from, to);
            case "STOCK_VALUATION": return dao.getInventoryValuation();
            case "STOCK_LOW": return new java.util.ArrayList<>(dao.getLowStockItems());
            case "TRIAL_BALANCE": return buildTrialBalanceReportRows(from, to);
            case "PRODUCT_PROFIT": return dao.getProductProfit(from, to);
            case "EXPENSES": return buildExpenseReportRows(from, to);
            case "INCOME_STATEMENT": return buildIncomeStatementReportRows(from, to);
            default: return null;
        }
    }


    private List<ReportsDao.ReportRow> buildTrialBalanceReportRows(long from, long to) {
        List<TrialBalanceRow> rows = journalDao.getTrialBalanceSync(from, to);
        List<ReportsDao.ReportRow> out = new ArrayList<>();
        if (rows == null) return out;
        for (TrialBalanceRow r : rows) {
            if (Math.abs(r.totalDebit) < 0.005 && Math.abs(r.totalCredit) < 0.005) continue;
            ReportsDao.ReportRow rr = new ReportsDao.ReportRow();
            rr.name = r.accountCode + " - " + r.accountName;
            rr.count = r.totalDebit;
            rr.total = r.totalCredit;
            out.add(rr);
        }
        return out;
    }

    private List<ReportsDao.ReportRow> buildExpenseReportRows(long from, long to) {
        Application app = getApplication();
        List<TrialBalanceRow> rows = journalDao.getTrialBalanceSync(from, to);
        List<ReportsDao.ReportRow> out = new ArrayList<>();
        if (rows == null) return out;
        double total = 0.0;
        for (TrialBalanceRow r : rows) {
            if (!"EXPENSE".equals(r.accountType)) continue;
            double amt = r.getStatementBalance();
            if (Math.abs(amt) < 0.005) continue;
            total += amt;
            ReportsDao.ReportRow rr = new ReportsDao.ReportRow();
            rr.name = r.accountCode + " - " + r.accountName;
            rr.count = 1;
            rr.total = amt;
            out.add(rr);
        }
        if (!out.isEmpty()) {
            ReportsDao.ReportRow t = new ReportsDao.ReportRow();
            t.name = app.getString(R.string.fr_exp_total);
            t.count = 0;
            t.total = total;
            out.add(t);
        }
        return out;
    }

    private List<ReportsDao.ReportRow> buildIncomeStatementReportRows(long from, long to) {
        Application app = getApplication();
        List<TrialBalanceRow> rows = journalDao.getTrialBalanceSync(from, to);
        List<ReportsDao.ReportRow> out = new ArrayList<>();
        if (rows == null) return out;

        double totalRev = 0.0;
        double totalExp = 0.0;
        for (TrialBalanceRow r : rows) {
            double net = r.getStatementBalance();
            if (Math.abs(net) < 0.005) continue;
            if ("REVENUE".equals(r.accountType)) {
                totalRev += net;
                ReportsDao.ReportRow rr = new ReportsDao.ReportRow();
                rr.name = r.accountCode + " - " + r.accountName;
                rr.count = 1;
                rr.total = net;
                out.add(rr);
            } else if ("EXPENSE".equals(r.accountType)) {
                totalExp += net;
                ReportsDao.ReportRow rr = new ReportsDao.ReportRow();
                rr.name = r.accountCode + " - " + r.accountName;
                rr.count = 1;
                rr.total = -net;
                out.add(rr);
            }
        }
        if (!out.isEmpty()) {
            ReportsDao.ReportRow revSummary = new ReportsDao.ReportRow();
            revSummary.name = app.getString(R.string.total_revenues_label);
            revSummary.count = 0;
            revSummary.total = totalRev;
            out.add(revSummary);

            ReportsDao.ReportRow expSummary = new ReportsDao.ReportRow();
            expSummary.name = app.getString(R.string.total_expenses_label);
            expSummary.count = 0;
            expSummary.total = totalExp;
            out.add(expSummary);

            ReportsDao.ReportRow netRow = new ReportsDao.ReportRow();
            netRow.name = app.getString(R.string.net_income_label);
            netRow.count = 0;
            netRow.total = totalRev - totalExp;
            out.add(netRow);
        }
        return out;
    }

    public static class StatementData {
        public String title = "";
        public String code = "-";
        public String phone = "";
        public boolean isCreditNature = false;
        public double openingBalance = 0.0;
        public double totalDebit = 0.0;
        public double totalCredit = 0.0;
        public double netBalance = 0.0;
        public List<TransactionRow> rows = new ArrayList<>();
    }
}
