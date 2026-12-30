package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.widget.ProgressBar;
import android.widget.Toast;
import androidx.activity.OnBackPressedCallback;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.ReportsDao.Finding;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.sync.SyncManager;
import com.hpp.accountantpro.sync.SyncScopeHelper;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportsLiveBinder;
import com.hpp.accountantpro.utils.*;
import java.util.*;

final class LedgerReview {
    private final OperationalDetailActivity host;
    private final PrefsManager prefs;
    private final String company, historyKey;
    private final List<String> rows = new ArrayList<>();
    private final List<Runnable> actions = new ArrayList<>();
    private int checks, flagged;
    private final OnBackPressedCallback back = new OnBackPressedCallback(false) {
        @Override public void handleOnBackPressed() { summary(); }
    };

    static boolean allowed(User user) {
        return StaffReports.allowed(user) && SyncScopeHelper.resolve(user,null).isFullLedger;
    }

    static void open(Activity host) {
        if (allowed(SessionManager.getInstance(host).getCurrentUser()))
            OperationalDetailActivity.launch(host,"REVIEW",0,0);
    }

    LedgerReview(OperationalDetailActivity activity) {
        host = activity;
        prefs = PrefsManager.getInstance(host);
        company = NotificationHelper.company(host);
        historyKey = "review112." + company + "." + SessionManager.getInstance(host).getCurrentUser().id;
        host.getOnBackPressedDispatcher().addCallback(host,back);
    }

    private void add(String label,Runnable action) {
        rows.add(label);
        actions.add(action);
    }

    private String amount(Double value) {
        return value == null ? "—" : UIHelper.formatSmartAmount(value);
    }

    private String status(boolean problem,String number) {
        checks++;
        if (problem) flagged++;
        return problem ? "⚠ " + number : "✓ " + host.getString(R.string.health_ok);
    }

    private void findings(int title,int hint,int format,List<Finding> items) {
        int actionIndex = actions.size();
        String name = host.getString(title);
        add(name+"\n"+status(!items.isEmpty(),String.valueOf(items.size())),()->{
            if(items.isEmpty()) return;
            List<String> details = new ArrayList<>();
            for (Finding f : items) {
                details.add(f.label+"\n"+host.getString(format,amount(f.recorded),amount(f.expected)));
            }
            back.setEnabled(true);
            host.rows(name+"\n"+host.getString(hint),details,index->{
                Finding f = items.get(index);
                if (f.target == null) {
                    Toast.makeText(host,R.string.health_no_account,Toast.LENGTH_SHORT).show();
                } else if (format == R.string.health_values) {
                    ExecutiveReportsLiveBinder.openStatement(host,null,f.target,f.label);
                } else {
                    source(f,format == R.string.health_lines,actions.get(actionIndex));
                }
            });
        });
    }

    void preview(Finding f,boolean journal,Runnable previous){
        back.remove();
        source(f,journal,previous,false);
    }

    private void source(Finding f, boolean journal, Runnable previous) {
        source(f,journal,previous,true);
    }

    private void source(Finding f, boolean journal, Runnable previous,boolean review) {
        List<String> lines = new ArrayList<>();
        String[] kind = {"journal_entries"};
        double[] total = new double[1];
        host.display(new ProgressBar(host));
        back.setEnabled(false);
        AppExecutors.get().io().execute(()->{
            try {
                var db = AppDatabase.getDatabase(host.getApplicationContext());
                db.runInTransaction(()->{
                    if (journal) {
                        var dao = db.journalDao();
                        var entry = Objects.requireNonNull(dao.getEntryByIdSync(f.target));
                        total[0] = entry.totalDebit;
                        lines.add(f.label+"\n"+host.getString(R.string.health_lines,amount(entry.totalDebit),amount(entry.totalCredit)));
                        for (var line : dao.getLinesByEntryIdSync(f.target)) {
                            if (line.isDeleted) continue;
                            var account = db.accountDao().getAccountByIdSync(line.accountId);
                            String label = account==null ? "—" : account.code+" · "+account.name;
                            lines.add(label+"\n"+host.getString(R.string.health_lines,amount(line.debit),amount(line.credit)));
                        }
                    } else {
                        var dao = db.invoiceDao();
                        var invoice = Objects.requireNonNull(dao.getInvoiceHeaderByIdSync(f.target));
                        kind[0] = "SALES".equals(invoice.type) ? "sales" : "PURCHASE".equals(invoice.type) ? "purchases" : "returns";
                        total[0] = invoice.netAmount;
                        lines.add(f.label+"\n"+host.getString(R.string.health_invoice,amount(invoice.netAmount),amount(invoice.remainingAmount)));
                        for (var item : dao.getInvoiceDetailsSync(f.target))
                            lines.add(item.productName+"\n"+amount(item.quantity)+" × "+amount(item.price)+" = "+amount(item.total));
                    }
                });
                host.runOnUiThread(()->{
                    if(!host.valid())return;
                    back.setEnabled(true);
                    int button = lines.size();
                    if(review && SyncManager.canRunCloudSync(host) && com.hpp.accountantpro.sync.ShiftSync.supervisor(SessionManager.getInstance(host).getCurrentUser()))
                        lines.add(host.getString(R.string.ap_request)+"  ←");
                    host.rows(host.getString(R.string.health_source)+" · "+f.label,lines,index->{
                        if(index==button) ApprovalCenter.request(host,kind[0],f.target,f.label,total[0],
                                f instanceof com.hpp.accountantpro.data.dao.ReportsDao.StockGap
                                        ? (com.hpp.accountantpro.data.dao.ReportsDao.StockGap)f : null);
                    });
                    host.getOnBackPressedDispatcher().addCallback(host,new OnBackPressedCallback(true){
                        @Override public void handleOnBackPressed(){ remove(); previous.run(); }
                    });
                });
            } catch (RuntimeException error) { failed(); }
        });
    }

    private void references(int title,int hint,List<String> items,boolean financial) {
        String name = host.getString(title);
        String count = String.valueOf(items.size());
        add(name+"\n"+(financial ? status(!items.isEmpty(),count) : count),()->{
            if(items.isEmpty())return;
            back.setEnabled(true);
            host.rows(name+"\n"+host.getString(hint),items,null);
        });
    }

    private String date(long time) {
        return java.text.DateFormat.getDateTimeInstance(3,3).format(new Date(time));
    }

    private void read(AppDatabase db) {
        var dao = db.reportsDao();
        findings(R.string.review_entries,R.string.health_check_entry,R.string.health_lines,dao.suspectEntries());
        findings(R.string.review_missing,R.string.health_check_invoice,R.string.health_invoice,dao.missingInvoiceEntries());
        findings(R.string.review_accounts,R.string.health_check_balance,R.string.health_values,dao.inconsistentAccounts());
        findings(R.string.review_partners,R.string.health_check_balance,R.string.health_values,dao.inconsistentPartners());
        findings(R.string.review_boxes,R.string.health_check_balance,R.string.health_values,dao.inconsistentBaseBoxes());
        references(R.string.review_duplicates,R.string.health_check_invoice,dao.repeatedDocuments(),true);
        var totals=dao.stockTotals();
        var gaps=dao.stockGaps();
        int stockIndex=actions.size();
        String detail=host.getString(R.string.stock140_totals,amount(totals.valuation),amount(totals.ledger),amount(totals.difference));
        add(host.getString(R.string.review_stock)+"\n"+status(totals.difference!=0 || !gaps.isEmpty(),UIHelper.formatCurrency(totals.difference,prefs))
                +"\n"+host.getString(R.string.stock140_count,gaps.size()),()->{
            List<String> details=new ArrayList<>();
            for(var gap:gaps){
                String label=gap.freeReturn?host.getString(R.string.stock140_free)+" · "+gap.label:gap.label;
                details.add(label+"\n"+host.getString(R.string.stock140_row,amount(gap.recorded),amount(gap.expected),amount(gap.difference)));
            }
            back.setEnabled(true);
            host.rows(detail+"\n"+host.getString(R.string.stock140_hint),details,
                    index->source(gaps.get(index),false,actions.get(stockIndex)));
        });
        references(R.string.review_handovers,R.string.health_check_shift,dao.pendingHandovers(),false);
        references(R.string.review_docs,R.string.health_check_sync,dao.waitingDocuments(),false);
        if (SyncManager.canRunCloudSync(host)) {
            long success=prefs.getLong("sync.ok."+company,0);
            long last=prefs.getLong(PrefsManager.KEY_LAST_SYNC_TIME,0);
            String info=host.getString(R.string.review_sync);
            if(success>0) info+="\n"+host.getString(R.string.review_success)+" · "+date(success);
            if(last>0) info+="\n"+host.getString(R.string.review_time)+" · "+date(last);
            add(info+"\n"+dao.pendingUploads(),null);
            add(host.getString(R.string.review_retry)+"\n↻",()->{
                if(SyncManager.canRunCloudSync(host)){
                    SyncManager.triggerSyncNow(host);
                    Toast.makeText(host,R.string.review_requested,Toast.LENGTH_LONG).show();
                }
            });
        } else add(host.getString(R.string.review_off),null);
    }

    private void record() {
        // Keep only aggregate counts on the device. Never persist names, amounts or document IDs.
        List<String> history=new ArrayList<>();
        StringJoiner saved=new StringJoiner(";");
        String current=System.currentTimeMillis()+","+flagged+","+checks;
        for(String row:(current+";"+prefs.getString(historyKey,"")).split(";")){
            if(history.size()==10)break;
            if(!row.matches("[0-9]{13},[0-9]{1,3},[0-9]{1,3}"))continue;
            String[] parts=row.split(",");
            history.add(date(Long.parseLong(parts[0]))+"\n"+host.getString(R.string.health_summary,
                    Integer.parseInt(parts[1]),Integer.parseInt(parts[2])));
            saved.add(row);
        }
        prefs.saveString(historyKey,saved.toString());
        add(host.getString(R.string.health_history)+"\n"+history.size(),()->{
            back.setEnabled(true);
            host.rows(host.getString(R.string.health_history),history,null);
        });
        add(host.getString(R.string.review_again)+"\n↻",host::recreate);
    }

    private void summary(){
        if(!host.valid())return;
        back.setEnabled(false);
        ReportChart chart=new ReportChart(R.string.health_scan,false)
                .add(R.string.health_ok,(double)(checks-flagged))
                .add(R.string.health_pending,(double)flagged);
        host.render(host.getString(R.string.review_local)+"\n"+host.getString(R.string.health_summary,flagged,checks),
                rows,index->{ Runnable action=actions.get(index); if(action!=null)action.run(); },true,chart);
    }

    private void failed(){
        host.runOnUiThread(()->{ if(host.valid()) OperationalDetailActivity.failed(host,R.string.review_error); });
    }

    void scan(){
        host.display(new ProgressBar(host));
        AppExecutors.get().io().execute(()->{
            try {
                var db=AppDatabase.getDatabase(host.getApplicationContext());
                db.runInTransaction(()->read(db));
                host.runOnUiThread(()->{
                    if(!host.valid())return;
                    record();
                    summary();
                });
            } catch(RuntimeException error){ failed(); }
        });
    }
}
