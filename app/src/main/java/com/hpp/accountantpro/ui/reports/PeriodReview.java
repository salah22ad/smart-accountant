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
    private androidx.appcompat.app.AlertDialog progress;
    private com.hpp.accountantpro.ui.base.ActionSheet current;
    private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
    private final Runnable timeout=this::onTimeout;
    private void onTimeout(){
        if(ownsWindow()){
            finish();
            if(active())Toast.makeText(host,R.string.period_retry138,Toast.LENGTH_LONG).show();
        }
    };

    static void open(Activity host){
        if(host.isFinishing() || host.isDestroyed())return;
        var root=host.getWindow().getDecorView();
        if(root.getTag(R.id.period_session)!=null)return;
        var flow=new PeriodReview(host);
        if(!flow.active()){
            Toast.makeText(host,R.string.period_error,Toast.LENGTH_LONG).show();
            return;
        }
        root.setTag(R.id.period_session,flow);
        if(host instanceof androidx.lifecycle.LifecycleOwner)
            ((androidx.lifecycle.LifecycleOwner)host).getLifecycle().addObserver(flow.cleanup);
        flow.refresh();
    }

    private final androidx.lifecycle.DefaultLifecycleObserver cleanup=new androidx.lifecycle.DefaultLifecycleObserver(){
        @Override public void onDestroy(androidx.lifecycle.LifecycleOwner owner){finish();}
    };

    private boolean ownsWindow(){
        return host.getWindow().getDecorView().getTag(R.id.period_session)==this;
    }

    private void hideProgress(){
        handler.removeCallbacks(timeout);
        if(progress!=null){progress.dismiss();progress=null;}
    }

    private void finish(){
        hideProgress();
        if(current!=null){current.setOnDismissListener(null);current.dismiss();current=null;}
        if(ownsWindow())host.getWindow().getDecorView().setTag(R.id.period_session,null);
        if(host instanceof androidx.lifecycle.LifecycleOwner)
            ((androidx.lifecycle.LifecycleOwner)host).getLifecycle().removeObserver(cleanup);
    }

    private void waitFor(int message){
        if(progress==null){
            var bar=new ProgressBar(host);
            var box=new FrameLayout(host);
            int size=Math.round(44*host.getResources().getDisplayMetrics().density);
            box.addView(bar,new FrameLayout.LayoutParams(size,size,android.view.Gravity.CENTER));
            box.setPadding(0,size/3,0,size/2);
            progress=new MaterialAlertDialogBuilder(host).setMessage(message).setView(box)
                    .setCancelable(false).show();
            AppFontHelper.applyFontToDialog(host,progress);
        }else progress.setMessage(host.getString(message));
        handler.removeCallbacks(timeout);
        if(message==R.string.period_loading138)handler.postDelayed(timeout,30000);
    }

    private void present(com.hpp.accountantpro.ui.base.ActionSheet sheet){
        hideProgress();
        current=sheet;
        sheet.setOnDismissListener(d->{if(current==sheet)finish();});
        sheet.show();
    }

    private boolean advance(){
        if(!ownsWindow() || current==null || !active())return false;
        current.setOnDismissListener(null);
        current.dismiss();
        current=null;
        return true;
    }
    private boolean active() {
        return !host.isFinishing() && !host.isDestroyed() && NotificationHelper.active(host,company,uid);
    }
    private void error(Exception e) {
        if(!ownsWindow())return;
        finish();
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
        if(!ownsWindow())return;
        if(!active()){finish();return;}
        waitFor(R.string.period_loading138);
        var state=PeriodLock.state(company).getParent().document("review").get(Source.SERVER);
        var member=NotificationHelper.member(company,uid).get(Source.SERVER);
        com.google.android.gms.tasks.Tasks.whenAll(state,member).addOnCompleteListener(done->{
            if(!ownsWindow())return;
            if(!active()){finish();return;}
            if(!done.isSuccessful()){error(done.getException());return;}
            show(state.getResult(),member.getResult());
        });
    }
    private void show(DocumentSnapshot doc,DocumentSnapshot actor) {
        Long until = doc.getLong("until");
        boolean locked = until != null && until > 0;
        PeriodLock.remember(host,company,until);
        YearMonth next = locked ? YearMonth.from(Instant.ofEpochMilli(until).atZone(ADEN)) : YearMonth.now(ADEN).minusMonths(1);
        String status = locked ? host.getString(R.string.locked_period)+" · "+next.minusMonths(1) : host.getString(R.string.period_open);
        var dialog = new com.hpp.accountantpro.ui.base.ActionSheet(host).title(R.string.period_title)
                .setNeutralButton(R.string.cancel,null);
        Long expires = doc.getLong("pending.expires");
        if (expires != null && expires > System.currentTimeMillis()) {
            String id = doc.getString("pending.id");
            boolean close = "close".equals(doc.getString("pending.action"));
            String requester = doc.getString("pending.requester");
            String detail=status+"\n"+host.getString(close ? R.string.period_close : R.string.period_reopen)
                    +" · "+doc.getString("pending.month")+"\n"+doc.getString("pending.reason");
            String warning="\n"+host.getString(R.string.period_warn);
            dialog.setMessage(detail+warning);
            Map<String,String> names=new HashMap<>();
            MemberDirectory.complete(company,uid,Collections.singletonList(requester),names,()->{
                if(ownsWindow() && active() && (current==dialog || current==null)){
                    dialog.setMessage(detail+"\n"+host.getString(R.string.period142_requester,
                            names.getOrDefault(requester,host.getString(R.string.staff139_unknown)))+warning);
                }
            });
            if (NotificationHelper.manager(actor)) {
                if ((close && !uid.equals(requester)) || "owner".equals(actor.getString("role")))
                    dialog.setPositiveButton(R.string.period_approve,(d,w)->send("approve",id,null,null,close));
                dialog.setNegativeButton(R.string.period_reject,(d,w)->send("reject",id,null,null,false));
            }
        } else {
            dialog.setMessage(status+"\n"+host.getString(R.string.period_warn))
                    .setPositiveButton(R.string.period_close,(d,w)->{if(current==dialog)request(true,next,locked);});
            if (locked) dialog.setNegativeButton(R.string.period_reopen,(d,w)->{if(current==dialog)request(false,next.minusMonths(1),true);});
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
        present(dialog);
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
            var batch=docs.subList(0,Math.min(50,docs.size()));
            Set<String> ids=new HashSet<>();
            for(var doc:batch){
                ids.add(doc.getString("requester"));
                ids.add(doc.getString("by"));
            }
            Map<String,String> names=new HashMap<>();
            MemberDirectory.complete(review.company,review.uid,ids,names,()->{
                if(!page.valid() || !review.active())return;
                List<String> labels=new ArrayList<>();
                List<Runnable> actions=new ArrayList<>();
                if(!previous.isEmpty()){
                    labels.add(page.getString(R.string.fa_prev));
                    actions.add(()->history(page,previous.remove(previous.size()-1),previous));
                }
                for(DocumentSnapshot doc:batch){
                    String month=doc.getString("month"),status=doc.getString("status");
                    Long expires=doc.getLong("expires");
                    int outcome="approve".equals(status)?R.string.lock_approved:"reject".equals(status)?R.string.lock_rejected:
                            "expired".equals(status)||(expires!=null && expires<=System.currentTimeMillis())?R.string.lock_expired:R.string.lock_pending;
                    String title=page.getString("close".equals(doc.getString("action"))?R.string.period_close:R.string.period_reopen);
                    String unknown=page.getString(R.string.staff139_unknown);
                    String people=page.getString(R.string.period142_requester,names.getOrDefault(doc.getString("requester"),unknown));
                    if(doc.getString("by")!=null){
                        people+="\n"+page.getString(R.string.period142_decider,names.getOrDefault(doc.getString("by"),unknown));
                        Long decision=doc.getLong("decidedAt");
                        if(decision!=null)people+=" · "+java.text.DateFormat.getDateTimeInstance().format(new Date(decision));
                    }
                    labels.add(title+" · "+month+"\n"+page.getString(outcome)+" · "+doc.getString("reason")+"\n"+
                            java.text.DateFormat.getDateTimeInstance().format(new Date(doc.getLong("at")))+"\n"+people);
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
        });
    }

    private void request(boolean close,YearMonth month,boolean fixed) {
        if(!advance())return;
        LinearLayout fields = new LinearLayout(host);
        fields.setOrientation(LinearLayout.VERTICAL);
        int pad = (int)(24*host.getResources().getDisplayMetrics().density);
        fields.setPadding(pad,0,pad,0);
        EditText date = new EditText(host), reason = new EditText(host);
        date.setText(month.toString());
        date.setEnabled(!fixed);
        date.setFocusable(false);
        if(!fixed){
            date.setCompoundDrawablesRelativeWithIntrinsicBounds(android.R.drawable.ic_menu_my_calendar,0,0,0);
            date.setOnClickListener(v->MonthPicker.show(host,date,R.string.period_month138));
        }
        date.setSingleLine();
        reason.setHint(R.string.period_reason);
        fields.addView(date);
        fields.addView(reason);
        var form=new com.hpp.accountantpro.ui.base.ActionSheet(host).title(close ? R.string.period_close : R.string.period_reopen)
                .setView(fields).setNegativeButton(R.string.cancel,null)
                .setPositiveButton(R.string.period_request,null);
        form.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            String note=reason.getText().toString().trim();
            if(note.isEmpty() || note.length()>300){
                reason.setError(host.getString(R.string.period_reason138));
                return;
            }
            v.setEnabled(false);
            send(close?"close":"reopen",null,NumericInputHelper.toAsciiDigits(date.getText().toString()),note,close);
        });
        present(form);
    }
    private void send(String action,String id,String month,String reason,boolean close) {
        if(!advance())return;
        waitFor(R.string.period_sending138);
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
                    if(!ownsWindow())return;
                    if(!active()){finish();return;}
                    if (blocked) {
                        finish();
                        Toast.makeText(host,R.string.period_blocked,Toast.LENGTH_LONG).show();
                        return;
                    }
                    FirebaseFunctions.getInstance().getHttpsCallable("managePeriod").call(data)
                            .addOnSuccessListener(result -> {
                                if(!ownsWindow())return;
                                if(!active()){finish();return;}
                                Object limit = ((Map<?,?>)result.getData()).get("until");
                                if(limit instanceof Number)PeriodLock.remember(host,company,((Number)limit).longValue());
                                refresh();
                            }).addOnFailureListener(this::error);
                });
            } catch (Exception e) { host.runOnUiThread(()->error(e)); }
        });
    }
}
