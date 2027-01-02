package com.hpp.accountantpro.sync;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.functions.FirebaseFunctions;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.utils.NotificationHelper;
import java.util.*;
import java.util.concurrent.TimeUnit;

public final class BranchScope {
    private BranchScope(){}
    private static final ThreadLocal<SharedPreferences> current=new ThreadLocal<>();
    static void enter(Context c,String company){current.set(prefs(c,company,NotificationHelper.uid()));}
    static void leave(){current.remove();}
    static String limited(){
        var p=current.get();
        if(p==null)return null;
        if(p.getBoolean("pending",false))throw new IllegalStateException("Branch refresh required");
        return p.getBoolean("global",false)?null:p.getString("branch",null);
    }
    static java.util.Set<String> allowed(String group){
        return current.get().getStringSet(group,Collections.emptySet());
    }
    static String assigned(String group,String id,String fallback){
        var p=current.get();
        if(p==null||id==null||id.isEmpty()||"DEFAULT".equals(id)||!p.getBoolean("global",false))return fallback;
        return p.getString("assignment/"+group+"/"+id,"main");
    }
    static boolean scoped(String name){
        return Arrays.asList("sales","purchases","returns","vouchers","stock_movements","journal_entries").contains(name);
    }
    private static SharedPreferences prefs(Context c,String company,String uid){
        return c.getSharedPreferences("branch205_"+company+"_"+uid,Context.MODE_PRIVATE);
    }
    static void refresh(Context c,String company,long revision) throws Exception {
        String uid=NotificationHelper.uid();
        var p=prefs(c,company,uid);
        if(revision<=0 && (p.contains("revision")||p.getBoolean("pending",false))) throw new IllegalStateException("Missing branch revision");
        if(!p.getBoolean("pending",false)&&p.getLong("revision",0)==revision)return;
        p.edit().putBoolean("pending",true).apply();
        Map<String,Object> args=new HashMap<>();
        args.put("companyId",company);
        args.put("action","scope");
        var response=Tasks.await(FirebaseFunctions.getInstance().getHttpsCallable("branchDesk").call(args),25,TimeUnit.SECONDS);
        Map<?,?> m=(Map<?,?>)response.getData();
        if(!NotificationHelper.active(c,company,uid))throw new IllegalStateException();
        if(!Boolean.TRUE.equals(m.get("global"))){
            var settings=com.hpp.accountantpro.utils.PrefsManager.getInstance(c);
            boolean legacy=settings.getLong(com.hpp.accountantpro.utils.PrefsManager.KEY_LAST_SYNC_TIME,0)>0
                || SyncScopeHelper.hasAnyUnsyncedRecordsSync(com.hpp.accountantpro.data.AppDatabase.getDatabase(c))
                || com.hpp.accountantpro.data.AppDatabase.getDatabase(c).reportsDao().hasLocalInvoiceDrafts();
            if(p.getBoolean("global",false)||BranchBoundary.changed(p.getString("branch",null),
                (String)m.get("branch"),legacy,p.getStringSet("warehouses",Collections.emptySet()),
                p.getStringSet("boxes",Collections.emptySet()),new HashSet<>((List<?>)m.get("warehouses")),
                new HashSet<>((List<?>)m.get("boxes")))){
                p.edit().putBoolean("blocked",true).putBoolean("pending",true).commit();
                var app=(com.hpp.accountantpro.SmartAccountantApp)c.getApplicationContext();
                new android.os.Handler(android.os.Looper.getMainLooper()).post(()->guard(app.foregroundActivity()));
                throw new IllegalStateException("Branch reassignment");
            }
        }
        var e=p.edit().clear().putBoolean("pending",false).putBoolean("global",Boolean.TRUE.equals(m.get("global")))
            .putString("branch",(String)m.get("branch")).putLong("revision",((Number)m.get("revision")).longValue());
        for(String group:new String[]{"warehouses","boxes"}){
            Set<String> ids=new HashSet<>();
            for(Object id:(List<?>)m.get(group))ids.add((String)id);
            e.putStringSet(group,ids);
        }
        if(m.get("assignments") instanceof Map){
            var assignments=(Map<?,?>)m.get("assignments");
            for(var group:assignments.entrySet())
                for(var a:((Map<?,?>)group.getValue()).entrySet())
                    e.putString("assignment/"+group.getKey()+"/"+a.getKey(),(String)a.getValue());
        }
        e.apply();
        SyncScopeHelper.resetAllSyncState(com.hpp.accountantpro.utils.PrefsManager.getInstance(c));
    }
    private static android.app.AlertDialog gate;
    public static void guard(android.app.Activity host){
        if(host==null||host.isFinishing()||host.isDestroyed())return;
        String company=NotificationHelper.company(host), uid=NotificationHelper.uid();
        var p=prefs(host,company,uid);
        if(!p.getBoolean("blocked",false)||!NotificationHelper.active(host,company,uid))return;
        if(gate!=null&&gate.isShowing()&&gate.getOwnerActivity()==host)return;
        var root=host.findViewById(android.R.id.content);
        root.setVisibility(android.view.View.INVISIBLE);
        var dialog=new android.app.AlertDialog.Builder(host).setCancelable(false)
            .setMessage(R.string.branch_lock207)
            .setNeutralButton(android.R.string.cancel,(d,w)->host.finishAffinity())
            .setPositiveButton(R.string.reset_now,null)
            .setNegativeButton(R.string.retry207,null).create();
        gate=dialog;
        dialog.setOwnerActivity(host);
        dialog.setOnDismissListener(d->{if(gate==dialog)gate=null;});
        dialog.show();
        var retry=dialog.getButton(-2);
        var reset=dialog.getButton(-1);
        android.view.View.OnClickListener check=v->{
            reset.setEnabled(false);
            retry.setEnabled(false);
            com.hpp.accountantpro.utils.AppExecutors.get().io().execute(()->{
                boolean clean=false;
                try{
                    if(v==retry) CloudSyncEngine.syncNowSync(host);
                    else {
                        var db=com.hpp.accountantpro.data.AppDatabase.getDatabase(host);
                        var user=com.hpp.accountantpro.utils.SessionManager.getInstance(host).getCurrentUser();
                        clean=user!=null&&!SyncScopeHelper.hasAnyUnsyncedRecordsSync(db)
                            &&!db.reportsDao().hasLocalInvoiceDrafts()
                            &&db.shiftDao().getOpenShiftForUserSync(user.id)==null
                            &&db.reportsDao().disputedIds().isEmpty();
                    }
                }catch(RuntimeException ignored){}
                boolean ready=clean;
                host.runOnUiThread(()->{
                    if(!dialog.isShowing()||!NotificationHelper.active(host,company,uid))return;
                    if(!p.getBoolean("blocked",false)){
                        dialog.dismiss();
                        root.setVisibility(android.view.View.VISIBLE);
                        host.recreate();
                    }else if(ready){
                        com.hpp.accountantpro.utils.LocalSessionReset.begin(host,true);
                    }else{
                        reset.setEnabled(true);
                        retry.setEnabled(true);
                        dialog.setMessage(host.getString(v==retry ? R.string.branch_lock207 : R.string.sync_exit_failed));
                    }
                });
            });
        };
        retry.setOnClickListener(check);
        reset.setOnClickListener(check);
    }
    static String id(Context c,String company,String fallback){
        var p=prefs(c,company,NotificationHelper.uid());
        return p.getString("branch",fallback);
    }
    public static void require(Context c,String group,String id){
        var p=prefs(c,NotificationHelper.company(c),NotificationHelper.uid());
        if(p.getBoolean("pending",false)||(p.contains("revision")&&!p.getBoolean("global",false)
            &&!p.getStringSet(group,Collections.emptySet()).contains(id)))
            throw new IllegalStateException(c.getString(R.string.scope205));
    }
}
