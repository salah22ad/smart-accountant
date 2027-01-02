package com.hpp.accountantpro.accounting;

import android.content.Context;
import android.content.SharedPreferences;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.utils.NotificationHelper;

public final class SerialHold {
    private SerialHold(){}
    public static SharedPreferences prefs(Context c,String company){
        return c.getSharedPreferences("serials205_"+company,Context.MODE_PRIVATE);
    }
    public static String key(String invoice,String product,String line){
        return NotificationHelper.uid()+"/"+invoice+"/"+product+"/"+line;
    }
    static void require(Context c,String invoice,String product,String line,String store,double qty){
        var p=prefs(c,NotificationHelper.company(c));
        if(!p.getBoolean("tracked/"+product,false))return;
        String key=key(invoice,product,line);
        if(!store.equals(p.getString(key+"/store",""))||qty!=p.getInt(key+"/qty",0))
            throw new IllegalStateException(c.getString(R.string.required205));
    }

    public static boolean finish(Context c,String company,com.hpp.accountantpro.data.AppDatabase db){
        var p=prefs(c,company);
        String uid=NotificationHelper.uid();
        boolean ok=true;
        for(String k:p.getAll().keySet()){
            if(!k.startsWith(uid+"/")||!k.endsWith("/ids"))continue;
            String[] parts=k.split("/");
            if(parts.length!=5)continue;
            var h=db.invoiceDao().getInvoiceHeaderByIdSync(parts[1]);
            if(h==null||!"POSTED".equals(h.status))continue;
            if(!NotificationHelper.active(c,company,uid))return false;
            var data=new java.util.HashMap<String,Object>();
            data.put("action","finish");
            data.put("companyId",company);
            data.put("line",parts[3]);
            try{
                var task=com.google.firebase.functions.FirebaseFunctions.getInstance().getHttpsCallable("branchDesk").call(data);
                var result=(java.util.Map<?,?>)com.google.android.gms.tasks.Tasks.await(task,25,java.util.concurrent.TimeUnit.SECONDS).getData();
                if(Boolean.TRUE.equals(result.get("finished"))){
                    String key=k.substring(0,k.length()-4);
                    p.edit().remove(k).remove(key+"/qty").remove(key+"/store").apply();
                }else ok=false;
            }catch(Exception failure){ok=false;}
        }
        return ok;
    }
}
