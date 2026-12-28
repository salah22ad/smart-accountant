package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.sync.SyncManager;
import com.hpp.accountantpro.sync.SyncScopeHelper;
import com.hpp.accountantpro.utils.AppExecutors;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.StaffReports;
import java.util.List;

final class LedgerReview {
    private LedgerReview() {}

    static boolean allowed(User user) {
        return StaffReports.allowed(user) && SyncScopeHelper.resolve(user,null).isFullLedger;
    }

    private static String findings(List<String> numbers) {
        return numbers.size() + (numbers.isEmpty() ? "" : "\n" +
                android.text.TextUtils.join("، ", numbers.subList(0,Math.min(20,numbers.size())))
                + (numbers.size()>20 ? " …" : ""));
    }

    static void open(Activity host) {
        var session = SessionManager.getInstance(host);
        var actor = session.getCurrentUser();
        if (!allowed(actor)) return;
        var prefs = PrefsManager.getInstance(host);
        String company = prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID);
        boolean sync = SyncManager.canRunCloudSync(host);
        var dialog = new com.hpp.accountantpro.ui.base.ActionSheet(host).title(R.string.review_center)
                .setMessage(host.getString(R.string.review_local)+"\n…")
                .setNegativeButton(R.string.close,null)
                .setNeutralButton(R.string.review_again,(d,w)->open(host));
        if (sync) dialog.setPositiveButton(R.string.review_retry,(d,w)->{
            if (allowed(session.getCurrentUser()) && company.equals(prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID))) {
                SyncManager.triggerSyncNow(host);
                android.widget.Toast.makeText(host,R.string.review_requested,1).show();
            }
        });
        dialog.show();
        var shown = dialog;
        AppExecutors.get().io().execute(()->{
            StringBuilder result = new StringBuilder(host.getString(R.string.review_local));
            try {
                var db = AppDatabase.getDatabase(host.getApplicationContext());
                var dao = db.reportsDao();
                db.runInTransaction(()->{
                    result.append("\n\n").append(host.getString(R.string.review_entries)).append(" · ").append(findings(dao.suspectEntries()));
                    result.append("\n\n").append(host.getString(R.string.review_missing)).append(" · ").append(findings(dao.missingInvoiceEntries()));
                    result.append("\n\n").append(host.getString(R.string.review_accounts)).append(" · ").append(findings(dao.inconsistentAccounts()));
                    result.append("\n\n").append(host.getString(R.string.review_partners)).append(" · ").append(findings(dao.inconsistentPartners()));
                    result.append("\n\n").append(host.getString(R.string.review_handovers)).append(" · ").append(findings(dao.pendingHandovers()));
                    result.append("\n\n").append(host.getString(R.string.review_boxes)).append(" · ").append(findings(dao.inconsistentBaseBoxes()));
                    result.append("\n\n").append(host.getString(R.string.review_duplicates)).append(" · ").append(findings(dao.repeatedDocuments()));
                    result.append("\n\n").append(host.getString(R.string.review_stock)).append(" · ").append(com.hpp.accountantpro.utils.UIHelper.formatCurrency(dao.stockLedgerDifference(),prefs));
                    result.append("\n\n").append(host.getString(R.string.review_docs)).append(" · ").append(findings(dao.waitingDocuments()));
                    long ok=prefs.getLong("sync.ok."+company,0);
                    if (sync && ok>0) result.append("\n\n").append(host.getString(R.string.review_success)).append(" · ")
                            .append(java.text.DateFormat.getDateTimeInstance(3,3).format(new java.util.Date(ok)));
                    long last = prefs.getLong(PrefsManager.KEY_LAST_SYNC_TIME,0);
                    if (sync && last>0) result.append("\n\n").append(host.getString(R.string.review_time)).append(" · ")
                            .append(java.text.DateFormat.getDateTimeInstance(3,3).format(new java.util.Date(last)));
                    result.append("\n\n").append(sync ? host.getString(R.string.review_sync)+" · "+dao.pendingUploads() : host.getString(R.string.review_off));
                });
            } catch (RuntimeException e) {
                result.setLength(0);
                result.append(host.getString(R.string.review_error));
            }
            host.runOnUiThread(()->{
                if (!shown.isShowing() || host.isDestroyed() || host.isFinishing()) return;
                var current = session.getCurrentUser();
                if (!allowed(current) || !actor.id.equals(current.id) || !company.equals(prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID))) shown.dismiss();
                else shown.setMessage(result.toString());
            });
        });
    }
}
