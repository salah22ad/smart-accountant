package com.hpp.accountantpro.ui.reports;

import android.net.*;
import android.widget.*;
import com.google.firebase.firestore.*;
import com.google.firebase.functions.FirebaseFunctions;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.sync.SyncManager;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.text.DateFormat;
import java.util.*;

final class SyncCenter {
    private SyncCenter() {}

    private static String time(long ms) {
        return ms<=0?"—":DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.MEDIUM).format(new Date(ms));
    }

    static void open(OperationalDetailActivity h) {
        if(!h.valid() || !SyncManager.canRunCloudSync(h)){h.finish();return;}
        h.display(new ProgressBar(h));
        String company=NotificationHelper.company(h);
        AppExecutors.get().io().execute(()->{
            try {
                var dao=AppDatabase.getDatabase(h).reportsDao();
                List<Long> types=dao.pendingTypes();
                var counts=PendingSummary.groups(types);
                int duplicates=dao.repeatedDocuments().size();
                var session=SessionManager.getInstance(h).getCurrentUser();
                List<com.hpp.accountantpro.data.entities.User> conflicts=new ArrayList<>();
                if(session!=null && (session.isSuperAdmin || session.canManageUsers))
                    for(var u:AppDatabase.getDatabase(h).userDao().getAllActiveUsersSync())
                        if(!u.isSuperAdmin && company.equals(u.memberCompany) && u.memberRequest!=null && u.memberError!=null)
                            conflicts.add(u);
                var prefs=PrefsManager.getInstance(h);
                var net=h.getSystemService(ConnectivityManager.class);
                var caps=net.getNetworkCapabilities(net.getActiveNetwork());
                boolean online=caps!=null && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED);
                String heading=h.getString(online?R.string.sc_online:R.string.sc_offline)
                        +"\n"+h.getString(R.string.sc_success)+" · "+time(prefs.getLong("sync.ok."+company,0))
                        +"\n"+h.getString(R.string.sc_attempt)+" · "+time(prefs.getLong("sync.attempt."+company,0));
                ReportChart chart=new ReportChart(R.string.sc_pending,false);
                int[] groups={R.string.sc_docs,R.string.sc_stock,R.string.sc_refs};
                for(int i=0;i<groups.length;i++)chart.add(groups[i],counts.get(i).doubleValue());
                h.runOnUiThread(()->{
                    if(!h.valid())return;
                    var live=SessionManager.getInstance(h).getCurrentUser();
                    if(!company.equals(NotificationHelper.company(h)) || session==null || live==null
                            || !Objects.equals(session.id,live.id))return;
                    if(!live.isSuperAdmin && !live.canManageUsers)conflicts.clear();
                    var actions=new ArrayList<>(Arrays.asList(h.getString(R.string.sc_list),h.getString(R.string.sc_retry),
                            h.getString(R.string.sc_refresh),h.getString(R.string.review_duplicates)+" · "+duplicates+"\n"+h.getString(R.string.review_desc)));
                    int detailIndex=actions.size()+conflicts.size();
                    for(var u:conflicts){
                        int reason="email".equals(u.memberError)?R.string.err_email_exists_employee:
                                "phone".equals(u.memberError)?R.string.err_phone_exists_employee:
                                "code".equals(u.memberError)?R.string.sync_code188:R.string.employee_not_registered;
                        actions.add(h.getString(R.string.sync_fix188,u.fullName)+"\n"+h.getString(reason));
                    }
                    actions.add(h.getString(R.string.pending_detail194));
                    h.render(heading,actions,index->{
                        if(!h.valid())return;
                        if(index==detailIndex){
                            if(!company.equals(NotificationHelper.company(h)))return;
                            String[] labels=h.getResources().getStringArray(R.array.pending_types194);
                            var details=new ArrayList<String>();
                            for(int i=0;i<types.size();i++){
                                details.add(labels[i]+"\n"+types.get(i));
                            }
                            h.getOnBackPressedDispatcher().addCallback(h,new androidx.activity.OnBackPressedCallback(true){
                                @Override public void handleOnBackPressed(){remove();open(h);}
                            });
                            h.rows(h.getString(R.string.pending_detail194),details,null);
                            return;
                        }
                        if(index==3){LedgerReview.open(h);return;}
                        if(index>=4){
                            var actor=SessionManager.getInstance(h).getCurrentUser();
                            if(actor==null || !Objects.equals(session.id,actor.id) || !(actor.isSuperAdmin || actor.canManageUsers)
                                    || !company.equals(NotificationHelper.company(h)))return;
                            h.startActivity(new android.content.Intent(h,com.hpp.accountantpro.ui.settings.UsersActivity.class)
                                    .putExtra("conflictUser",conflicts.get(index-4).id));
                        }else if(index==0)documents(h);
                        else if(index==2)h.recreate();
                        else if(SyncManager.canRunCloudSync(h)){
                            SyncManager.triggerSyncNow(h);
                            Toast.makeText(h,R.string.sc_sent,Toast.LENGTH_LONG).show();
                        }
                    },false,chart);
                });
            } catch(RuntimeException failure){h.runOnUiThread(()->error(h));}
        });
    }

    private static void documents(OperationalDetailActivity h){
        h.display(new ProgressBar(h));
        AppExecutors.get().io().execute(()->{
            try {
                var db=AppDatabase.getDatabase(h);
                String company=NotificationHelper.company(h), uid=NotificationHelper.uid();
                List<String> numbers=new ArrayList<>(db.reportsDao().waitingDocuments());
                var vouchers=db.voucherDao().disputedVouchers();
                List<String> disputed=new ArrayList<>();
                for(var voucher:vouchers)disputed.add(voucher.voucherNumber);
                var invoices=db.invoiceDao().disputedInvoices();
                for(var invoice:invoices)disputed.add(invoice.invoiceNumber);
                for(String number:disputed) numbers.remove(number);
                numbers.addAll(0,disputed);
                h.runOnUiThread(()->{
                    if(!h.valid())return;
                    h.getOnBackPressedDispatcher().addCallback(h,new androidx.activity.OnBackPressedCallback(true){
                        @Override public void handleOnBackPressed(){remove();open(h);}
                    });
                    if(!NotificationHelper.active(h,company,uid))return;
                    for(int i=0;i<disputed.size();i++) numbers.set(i,"⚠  "+numbers.get(i));
                    h.rows(disputed.isEmpty()?h.getString(R.string.sc_pending):
                            h.getString(R.string.conflict199,disputed.size()),numbers,index->{
                        if(index<0 || index>=disputed.size() || !NotificationHelper.active(h,company,uid))return;
                        var actor=SessionManager.getInstance(h).getCurrentUser();
                        if(actor==null || !actor.isSuperAdmin)return;
                        boolean voucher=index<vouchers.size();
                        if(voucher){
                            var v=vouchers.get(index);
                            if(v.debtSplit!=null && v.cloudRevision==null && !v.isDeleted){
                                reviewSplit(h,company,uid,v);
                                return;
                            }
                        }
                        String id=voucher?vouchers.get(index).id:invoices.get(index-vouchers.size()).id;
                        reviewAmount(h,company,uid,id,voucher,null);
                    });
                });
            } catch(RuntimeException failure){h.runOnUiThread(()->error(h));}
        });
    }

    private static void reviewAmount(OperationalDetailActivity h,String company,String uid,String id,
                                     boolean voucher,com.hpp.accountantpro.sync.AmountReview prior){
        h.display(new ProgressBar(h));
        AppExecutors.get().io().execute(()->{
            com.hpp.accountantpro.sync.AmountReview result=null;
            try { result=com.hpp.accountantpro.sync.AmountReview.run(h,company,uid,id,voucher,prior); }
            catch(Exception ignored){ /* stay pending */ }
            var r=result;
            h.runOnUiThread(()->{
                if(!h.valid() || !NotificationHelper.active(h,company,uid))return;
                open(h);
                if(r==null || prior!=null){
                    Toast.makeText(h,r==null?R.string.hold202:R.string.done202,Toast.LENGTH_LONG).show();
                    if(r!=null)SyncManager.triggerSyncNow(h);
                    return;
                }
                var sheet=new ActionSheet(h).title(h.getString(R.string.review202,r.number))
                    .setMessage(h.getString(R.string.amount202,UIHelper.formatSmartAmount(r.local),
                        UIHelper.formatSmartAmount(r.remote),UIHelper.formatSmartAmount(r.ledger)))
                    .setNegativeButton(R.string.cancel,null);
                sheet.setPositiveButton(R.string.fix202,(d,w)->reviewAmount(h,company,uid,id,voucher,r)).show();
            });
        });
    }

    private static void reviewSplit(OperationalDetailActivity h,String company,String uid,
                                    com.hpp.accountantpro.data.entities.Voucher v){
        var actor=SessionManager.getInstance(h).getCurrentUser();
        if(actor==null || !actor.isSuperAdmin)return;
        new ActionSheet(h).title(h.getString(R.string.split_title201,v.voucherNumber))
            .setMessage(h.getString(R.string.split_info201,UIHelper.formatSmartAmount(v.amount)))
            .setNegativeButton(R.string.cancel,null)
            .setPositiveButton(R.string.split_apply201,(d,w)->{
                if(!NotificationHelper.active(h,company,uid))return;
                h.display(new ProgressBar(h));
                AppExecutors.get().io().execute(()->{
                    boolean changed=false;
                    try {
                        var c=FirebaseFirestore.getInstance().collection("companies").document(company);
                        var cloud=com.google.android.gms.tasks.Tasks.await(c.collection("vouchers").document(v.id).get(Source.SERVER),
                                15,java.util.concurrent.TimeUnit.SECONDS);
                        var live=SessionManager.getInstance(h).getCurrentUser();
                        if(!cloud.exists() && !cloud.getMetadata().hasPendingWrites() && live!=null &&
                                live.isSuperAdmin && actor.id.equals(live.id) && NotificationHelper.active(h,company,uid)){
                            changed=AppDatabase.getDatabase(h).voucherDao().useAutomaticAllocation(
                                    v.id,v.updatedAt,v.debtSplit,System.currentTimeMillis())==1;
                        }
                    } catch(Exception failure){android.util.Log.w("SyncCenter","Allocation check failed");}
                    boolean ok=changed;
                    h.runOnUiThread(()->{
                        if(!h.valid() || !NotificationHelper.active(h,company,uid))return;
                        Toast.makeText(h,ok?R.string.split_done201:R.string.split_stop201,Toast.LENGTH_LONG).show();
                        if(ok)SyncManager.triggerSyncNow(h);
                        open(h);
                    });
                });
            }).show();
    }

    private static void error(OperationalDetailActivity h){
        if(h.valid())OperationalDetailActivity.failed(h,R.string.sc_error);
    }

    static void devices(OperationalDetailActivity h){
        String company=NotificationHelper.company(h),uid=NotificationHelper.uid();
        if(!h.valid() || !NotificationHelper.active(h,company,uid)){h.finish();return;}
        h.display(new ProgressBar(h));
        NotificationHelper.member(company,uid).getParent().get(Source.SERVER).addOnCompleteListener(task->{
            if(!h.valid() || !NotificationHelper.active(h,company,uid))return;
            if(!task.isSuccessful()){error(h);return;}
            List<String> rows=new ArrayList<>();
            List<Map<String,Object>> requests=new ArrayList<>();
            boolean owner=false;
            for(DocumentSnapshot d:task.getResult())
                if(uid.equals(d.getId()))owner="owner".equals(d.get("role"));
            for(DocumentSnapshot d:task.getResult()){
                if(uid.equals(d.getId()) || Boolean.TRUE.equals(d.get("isDeleted")) || "owner".equals(d.get("role"))
                        || !(d.get("devices") instanceof Map))continue;
                if(!owner && ("admin".equals(d.get("role")) || Boolean.TRUE.equals(d.get("permissions.canManageUsers"))))continue;
                Map<?,?> devices=(Map<?,?>)d.get("devices");
                for(var entry:devices.entrySet()){
                    if(!(entry.getValue() instanceof Map))continue;
                    Map<?,?> info=(Map<?,?>)entry.getValue();
                    long seen=info.get("lastSeenMs") instanceof Number?((Number)info.get("lastSeenMs")).longValue():0;
                    rows.add(Objects.toString(d.get("name"),"—")+" · "+Objects.toString(info.get("deviceName"),"—")
                            +"\n"+Objects.toString(info.get("deviceModel"),"—")+" · "+Objects.toString(info.get("appVersion"),"—")
                            +"\n"+h.getString(R.string.sc_last)+" · "+time(seen));
                    Map<String,Object> request=new HashMap<>();
                    request.put("companyId",company);
                    request.put("memberId",d.getId());
                    request.put("deviceId",entry.getKey());
                    request.put("binding",Objects.toString(info.get("binding"),""));
                    request.put("seen",seen);
                    requests.add(request);
                }
            }
            h.rows(h.getString(R.string.sc_devices)+" · "+rows.size(),rows,i->
                new ActionSheet(h).title(R.string.sc_remove).setMessage(rows.get(i)+"\n\n"+h.getString(R.string.sc_warn))
                    .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.sc_remove,(dialog,which)->{
                        if(!h.valid() || !NotificationHelper.active(h,company,uid))return;
                        h.display(new ProgressBar(h));
                        FirebaseFunctions.getInstance().getHttpsCallable("revokeEmployeeDevice").call(requests.get(i))
                            .addOnCompleteListener(result->{
                                if(!h.valid() || !NotificationHelper.active(h,company,uid))return;
                                if(!result.isSuccessful()){error(h);return;}
                                boolean removed="REMOVED".equals(((Map<?,?>)result.getResult().getData()).get("status"));
                                Toast.makeText(h,removed?R.string.sc_removed:R.string.sc_stale,Toast.LENGTH_LONG).show();
                                devices(h);
                            });
                    }).show());
        });
    }
}
