package com.hpp.accountantpro.utils;

import android.content.Context;
import com.hpp.accountantpro.data.dao.DashboardDao.ExpiryRow;
import com.hpp.accountantpro.data.entities.User;
import java.util.*;

public final class ExpiryNotice {
    public final int count;
    public final String token;
    public static boolean allowed(User user){
        if(user==null || "".equals(StockAuditHelper.scope(user)))return false;
        if(user.isSuperAdmin || "ADMIN".equals(user.roleCode))return true;
        if(user.memberBells==null)return false;
        try{return Boolean.TRUE.equals(new com.google.gson.Gson().fromJson(user.memberBells,Map.class).get("inventory"));}
        catch(RuntimeException invalid){return false;}
    }
    public ExpiryNotice(List<ExpiryRow> rows,User actor){
        if(!allowed(actor) || rows.isEmpty()){count=0;token="";return;}
        Set<String> products=new HashSet<>();
        try{
            var digest=java.security.MessageDigest.getInstance("SHA-256");
            for(var r:rows){
                products.add(r.productId);
                digest.update((r.productId+"\0"+r.storeId+"\0"+r.expiry+"\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            count=products.size();
            token=StockAuditHelper.stockDay(System.currentTimeMillis())+"."+java.util.Base64.getEncoder().encodeToString(digest.digest());
        }catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}
    }
    private static String key(Context c){
        return "expiry.read."+NotificationHelper.company(c)+"."+NotificationHelper.uid();
    }
    public boolean unread(Context c){
        return count>0 && allowed(SessionManager.getInstance(c).getCurrentUser()) &&
                !token.equals(NotificationHelper.prefs(c).getString(key(c),""));
    }
    public void read(Context c){mark(c,token);}
    public static void mark(Context c,String token){
        if(token==null || token.isEmpty())return;
        NotificationHelper.prefs(c).edit().putString(key(c),token).apply();
        c.getSystemService(android.app.NotificationManager.class).cancel(18301);
    }
}
