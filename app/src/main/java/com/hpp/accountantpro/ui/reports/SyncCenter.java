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
                List<Long> counts=dao.pendingGroups();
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
                    h.render(heading,Arrays.asList(h.getString(R.string.sc_list),h.getString(R.string.sc_retry),
                            h.getString(R.string.sc_refresh)),index->{
                        if(!h.valid())return;
                        if(index==0)documents(h);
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
                List<String> numbers=AppDatabase.getDatabase(h).reportsDao().waitingDocuments();
                h.runOnUiThread(()->{
                    if(!h.valid())return;
                    h.getOnBackPressedDispatcher().addCallback(h,new androidx.activity.OnBackPressedCallback(true){
                        @Override public void handleOnBackPressed(){remove();open(h);}
                    });
                    h.rows(h.getString(R.string.sc_pending),numbers,null);
                });
            } catch(RuntimeException failure){h.runOnUiThread(()->error(h));}
        });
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
