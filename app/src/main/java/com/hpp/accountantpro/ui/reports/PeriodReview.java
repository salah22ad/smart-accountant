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
        if(e instanceof FirebaseFunctionsException){
            Object info=((FirebaseFunctionsException)e).getDetails();
            if(info instanceof Map && "DEPRECIATION".equals(((Map<?,?>)info).get("reason"))){
                Map<?,?> asset=(Map<?,?>)info;
                var sheet=new com.hpp.accountantpro.ui.base.ActionSheet(host).title(R.string.fa_title)
                        .setMessage(host.getString(R.string.lock_asset,asset.get("name"),asset.get("asset"),asset.get("month")))
                        .setNegativeButton(R.string.close,null);
                if(CenterReport.allowed(SessionManager.getInstance(host).getCurrentUser()))
                    sheet.setPositiveButton(R.string.fa_title,(d,w)->{
                        if(active())OperationalDetailActivity.launch(host,"ASSETS",0,0);
                    });
                sheet.show();
                return;
            }
        }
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
                if ((close && !uid.equals(requester)) || "owner".equals(actor.getString("role")))
                    dialog.setPositiveButton(R.string.period_approve,(d,w)->send("approve",id,null,null,close));
                dialog.setNegativeButton(R.string.period_reject,(d,w)->send("reject",id,null,null,false));
            }
        } else {
            dialog.setMessage(status+"\n"+host.getString(R.string.period_warn))
                    .setPositiveButton(R.string.period_close,(d,w)->request(true,next,locked));
            if (locked) dialog.setNegativeButton(R.string.period_reopen,(d,w)->request(false,next.minusMonths(1),true));
        }
        var history=new com.google.android.material.button.MaterialButton(host,null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        history.setText(R.string.lock_history);
        history.setOnClickListener(v->{
            if(!active())return;
            dialog.dismiss();
            OperationalDetailActivity.launch(host,"LOCK_HISTORY",0,0);
        });
        dialog.setView(history);
        dialog.show();
    }
    static void history(OperationalDetailActivity page,DocumentSnapshot cursor,List<DocumentSnapshot> previous){
        var review=new PeriodReview(page);
        page.display(new ProgressBar(page));
        Query query=PeriodLock.state(review.company).getParent().document("review").collection("history")
                .orderBy("at",Query.Direction.DESCENDING).limit(51);
        if(cursor!=null)query=query.startAfter(cursor);
        query.get(Source.SERVER).addOnCompleteListener(task->{
            if(!page.valid() || !review.active())return;
            if(!task.isSuccessful()){OperationalDetailActivity.failed(page,R.string.period_error);return;}
            var docs=task.getResult().getDocuments();
            List<String> labels=new ArrayList<>();
            List<Runnable> actions=new ArrayList<>();
            if(!previous.isEmpty()){
                labels.add(page.getString(R.string.fa_prev));
                actions.add(()->history(page,previous.remove(previous.size()-1),previous));
            }
            for(DocumentSnapshot doc:docs.subList(0,Math.min(50,docs.size()))){
                String month=doc.getString("month"),status=doc.getString("status");
                Long expires=doc.getLong("expires");
                int outcome="approve".equals(status)?R.string.lock_approved:"reject".equals(status)?R.string.lock_rejected:
                        "expired".equals(status)||(expires!=null && expires<=System.currentTimeMillis())?R.string.lock_expired:R.string.lock_pending;
                String title=page.getString("close".equals(doc.getString("action"))?R.string.period_close:R.string.period_reopen);
                labels.add(title+" · "+month+"\n"+page.getString(outcome)+" · "+doc.getString("reason")+"\n"+
                        java.text.DateFormat.getDateTimeInstance().format(new Date(doc.getLong("at"))));
                actions.add(()->{
                    if(!CenterReport.allowed(SessionManager.getInstance(page).getCurrentUser()))return;
                    YearMonth period=YearMonth.parse(month);
                    OperationalDetailActivity.launch(page,"CENTERS",period.atDay(1).atStartOfDay(ADEN).toInstant().toEpochMilli(),
                            period.plusMonths(1).atDay(1).atStartOfDay(ADEN).toInstant().toEpochMilli()-1);
                });
            }
            if(docs.size()>50){
                labels.add(page.getString(R.string.fa_more));
                actions.add(()->{previous.add(cursor);history(page,docs.get(49),previous);});
            }
            page.rows(page.getString(R.string.lock_history),labels,index->{
                if(review.active())actions.get(index).run();
            });
        });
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
