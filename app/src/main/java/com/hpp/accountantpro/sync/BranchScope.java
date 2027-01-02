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
        if(revision<=0)return;
        String uid=NotificationHelper.uid();
        var p=prefs(c,company,uid);
        if(p.getLong("revision",0)==revision)return;
        p.edit().putBoolean("pending",true).apply();
        Map<String,Object> args=new HashMap<>();
        args.put("companyId",company);
        args.put("action","scope");
        var response=Tasks.await(FirebaseFunctions.getInstance().getHttpsCallable("branchDesk").call(args),25,TimeUnit.SECONDS);
        Map<?,?> m=(Map<?,?>)response.getData();
        if(!NotificationHelper.active(c,company,uid))throw new IllegalStateException();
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
