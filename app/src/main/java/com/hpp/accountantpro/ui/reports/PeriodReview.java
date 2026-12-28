package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.widget.*;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.firebase.firestore.*;
import com.google.firebase.functions.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.sync.PeriodLock;
import com.hpp.accountantpro.utils.*;
import java.time.*;
import java.util.*;

final class PeriodReview {
    private final Activity host;
    private final String company, uid;
    private static final ZoneId ADEN = ZoneId.of("Asia/Aden");

    private PeriodReview(Activity activity) {
        host = activity;
        company = NotificationHelper.company(host);
        uid = NotificationHelper.uid();
    }
    static void open(Activity host) { new PeriodReview(host).refresh(); }
    private boolean active() {
        return !host.isFinishing() && !host.isDestroyed() && NotificationHelper.active(host,company,uid);
    }
    private void error(Exception e) {
        if (!active()) return;
        FeedbackTone.play(host,true);
        String code = e instanceof FirebaseFunctionsException ? ((FirebaseFunctionsException)e).getCode().name()
                : e instanceof FirebaseFirestoreException ? ((FirebaseFirestoreException)e).getCode().name() : "";
        Toast.makeText(host,host.getString(R.string.period_error)+" "+code,Toast.LENGTH_LONG).show();
    }
    private void refresh() {
        if (!active()) return;
        PeriodLock.state(company).getParent().document("review").get(Source.SERVER)
                .addOnSuccessListener(doc -> {
                    if (!active()) return;
                    NotificationHelper.member(company,uid).get(Source.SERVER)
                            .addOnSuccessListener(actor -> show(doc,actor)).addOnFailureListener(this::error);
                }).addOnFailureListener(this::error);
    }
    private void show(DocumentSnapshot doc,DocumentSnapshot actor) {
        if (!active()) return;
        Long until = doc.getLong("until");
        boolean locked = until != null && until > 0;
        PeriodLock.remember(host,company,until);
        YearMonth next = locked ? YearMonth.from(Instant.ofEpochMilli(until).atZone(ADEN)) : YearMonth.now(ADEN).minusMonths(1);
        String status = locked ? host.getString(R.string.locked_period)+" · "+next.minusMonths(1) : host.getString(R.string.period_open);
        var dialog = new com.hpp.accountantpro.ui.base.ActionSheet(host).title(R.string.period_title)
                .setNeutralButton(android.R.string.cancel,null);
        Long expires = doc.getLong("pending.expires");
        if (expires != null && expires > System.currentTimeMillis()) {
            String id = doc.getString("pending.id");
            boolean close = "close".equals(doc.getString("pending.action"));
            String requester = doc.getString("pending.requester");
            dialog.setMessage(status+"\n"+host.getString(close ? R.string.period_close : R.string.period_reopen)
                    +" · "+doc.getString("pending.month")+"\n"+doc.getString("pending.reason")+"\n"+host.getString(R.string.period_warn));
            if (NotificationHelper.manager(actor)) {
                if (!uid.equals(requester) || "owner".equals(actor.getString("role")))
                    dialog.setPositiveButton(R.string.period_approve,(d,w)->send("approve",id,null,null,close));
                dialog.setNegativeButton(R.string.period_reject,(d,w)->send("reject",id,null,null,false));
            }
        } else {
            dialog.setMessage(status+"\n"+host.getString(R.string.period_warn))
                    .setPositiveButton(R.string.period_close,(d,w)->request(true,next,locked));
            if (locked) dialog.setNegativeButton(R.string.period_reopen,(d,w)->request(false,next.minusMonths(1),true));
        }
        dialog.show();
    }
    private void request(boolean close,YearMonth month,boolean fixed) {
        LinearLayout fields = new LinearLayout(host);
        fields.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(24*host.getResources().getDisplayMetrics().density);
        fields.setPadding(pad,0,pad,0);
        EditText date = new EditText(host), reason = new EditText(host);
        date.setText(month.toString());
        date.setEnabled(!fixed);
        date.setSingleLine();
        reason.setHint(R.string.period_reason);
        fields.addView(date);
        fields.addView(reason);
        new com.hpp.accountantpro.ui.base.ActionSheet(host).title(close ? R.string.period_close : R.string.period_reopen)
                .setView(fields).setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.period_request,(d,w)->send(close?"close":"reopen",null,
                        date.getText().toString().trim(),reason.getText().toString().trim(),close)).show();
    }
    private void send(String action,String id,String month,String reason,boolean close) {
        if (!active()) return;
        Map<String,Object> data = new HashMap<>();
        data.put("companyId",company);
        data.put("action",action);
        if (id != null) data.put("id",id);
        else { data.put("month",month); data.put("reason",reason); }
        AppExecutors.get().io().execute(()->{
            try {
                var dao = AppDatabase.getDatabase(host.getApplicationContext()).reportsDao();
                boolean blocked = close && (dao.pendingUploads()>0 || !dao.suspectEntries().isEmpty()
                        || !dao.missingInvoiceEntries().isEmpty() || !dao.pendingHandovers().isEmpty());
                host.runOnUiThread(()->{
                    if (!active()) return;
                    if (blocked) {
                        Toast.makeText(host,R.string.period_blocked,Toast.LENGTH_LONG).show();
                        return;
                    }
                    FirebaseFunctions.getInstance().getHttpsCallable("managePeriod").call(data)
                            .addOnSuccessListener(result -> {
                                if (!active()) return;
                                Object limit = ((Map<?,?>)result.getData()).get("until");
                                PeriodLock.remember(host,company,((Number)limit).longValue());
                                refresh();
                            }).addOnFailureListener(this::error);
                });
            } catch (Exception e) { host.runOnUiThread(()->error(e)); }
        });
    }
}
