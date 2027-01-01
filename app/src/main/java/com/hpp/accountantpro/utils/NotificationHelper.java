package com.hpp.accountantpro.utils;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.widget.TextView;
import android.view.View;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.*;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.messaging.FirebaseMessaging;
import java.util.*;

public final class NotificationHelper {
    private NotificationHelper() {}
    public static String silentKey(String company,String uid){
        return "announcementSilent."+company+"."+uid;
    }

    public static String company(Context c) {
        return PrefsManager.getInstance(c).getString(PrefsManager.KEY_ACTIVE_COMPANY_ID,"");
    }
    public static String uid() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        return user == null ? "" : user.getUid();
    }
    public static boolean active(Context c, String company, String uid) {
        return !company.isEmpty() && !uid.isEmpty() && company.equals(company(c)) && uid.equals(uid())
                && SessionManager.getInstance(c).isLoggedIn() && !LocalSessionReset.pending(c);
    }
    public static DocumentReference member(String company, String uid) {
        return FirebaseFirestore.getInstance().collection("companies").document(company).collection("members").document(uid);
    }
    public static boolean manager(DocumentSnapshot doc) {
        return Boolean.TRUE.equals(doc.getBoolean("isActive")) &&
                ("owner".equals(doc.getString("role")) || "admin".equals(doc.getString("role")));
    }
    public static CollectionReference inbox(String company, String uid) {
        return FirebaseFirestore.getInstance().collection("companies").document(company)
                .collection("notifications").document(uid).collection("items");
    }
    static int badgeTotal(int remote,boolean expiry){return remote+(expiry?1:0);}
    public static void renderBadge(TextView badge,int remote){
        badge.setTag(com.hpp.accountantpro.R.id.viewNotifDot,remote);
        int total=badgeTotal(remote,Boolean.TRUE.equals(badge.getTag(com.hpp.accountantpro.R.id.cardExpiryAlertBanner)));
        badge.setText(total>99?"99+":String.valueOf(total));
        badge.setVisibility(total==0?View.GONE:View.VISIBLE);
    }
    public static void localBadge(TextView badge,boolean unread){
        badge.setTag(com.hpp.accountantpro.R.id.cardExpiryAlertBanner,unread);
        Object remote=badge.getTag(com.hpp.accountantpro.R.id.viewNotifDot);
        renderBadge(badge,remote instanceof Integer?(Integer)remote:0);
    }
    public static ListenerRegistration start(Activity host, TextView badge) {
        badge.setVisibility(View.GONE);
        if (Build.VERSION.SDK_INT >= 33 && host.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0
                && !prefs(host).getBoolean("asked",false)) {
            prefs(host).edit().putBoolean("asked",true).apply();
            host.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 832);
        }
        DeveloperMessages.subscribe(host);
        String company = company(host), uid = uid();
        if (!active(host,company,uid)) return null;
        FirebaseMessaging.getInstance().getToken().addOnSuccessListener(host, token -> {
            if (active(host,company,uid)) register(host,token);
        });
        final int[] previous={-1};
        return inbox(company,uid).whereEqualTo("read",false).addSnapshotListener((docs,error)->{
            if (error != null && active(host,company,uid)) {
                refreshUnread(host,badge,company,uid);
                return;
            }
            int count = error == null && docs != null && active(host,company,uid) ? docs.size() : 0;
            if (docs!=null && !docs.getMetadata().isFromCache() && active(host,company,uid)) {
                if(previous[0]>=0 && count>previous[0]){
                    for(DocumentChange change:docs.getDocumentChanges()){
                        if(change.getType()==DocumentChange.Type.ADDED &&
                                !"announcement".equals(change.getDocument().getString("category"))){
                            FeedbackTone.play(host,false);
                            break;
                        }
                    }
                }
                previous[0]=count;
            }
            renderBadge(badge,count);
        });
    }
    public static com.google.android.gms.tasks.Task<Map<?,?>> inboxCall(String company,String action,String id) {
        Map<String,Object> data=new HashMap<>();
        data.put("companyId",company);
        data.put("action",action);
        if (id!=null) data.put("id",id);
        return FirebaseFunctions.getInstance().getHttpsCallable("companyInbox").call(data)
                .continueWith(task -> (Map<?,?>)task.getResult().getData());
    }

    public static void refreshUnread(Activity host, TextView badge, String company, String uid) {
        inboxCall(company,"unread",null).addOnSuccessListener(host,values->{
            if (!active(host,company,uid) || !(values.get("count") instanceof Number)) return;
            int count=((Number)values.get("count")).intValue();
            renderBadge(badge,count);
        });
    }

    public static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences("safi_push",Context.MODE_PRIVATE);
    }
    static synchronized void register(Context c,String token) {
        String company = company(c), uid = uid();
        if (!active(c,company,uid)) return;
        SharedPreferences p = prefs(c);
        String session = p.getString("session","");
        if (session.isEmpty() || !company.equals(p.getString("company","")) || !uid.equals(p.getString("uid","")))
            session = UUID.randomUUID().toString();
        if (session.equals(p.getString("registered","")) && token.equals(p.getString("token",""))
                && Math.abs(System.currentTimeMillis()-p.getLong("registeredAt",0))<86400000L) return;
        p.edit().putString("company",company).putString("uid",uid).putString("token",token)
                .putString("session",session).remove("registered").apply();
        String current = session;
        deviceCall("registerAnnouncementDevice",company,session,token).addOnSuccessListener(result -> {
            if (current.equals(p.getString("session","")) && token.equals(p.getString("token","")))
                p.edit().putString("registered",current).putLong("registeredAt",System.currentTimeMillis()).apply();
        });
    }
    private static com.google.android.gms.tasks.Task<com.google.firebase.functions.HttpsCallableResult> deviceCall(
            String method,String company,String session,String token) {
        Map<String,Object> data = new HashMap<>();
        data.put("companyId",company);
        data.put("token",token);
        data.put("session",session);
        return FirebaseFunctions.getInstance().getHttpsCallable(method).call(data);
    }
    public static synchronized void release(Context c) {
        SharedPreferences p = prefs(c);
        String old = p.getString("session","");
        p.edit().remove("session").remove("registered").apply();
        c.getSystemService(android.app.NotificationManager.class).cancelAll();
        if (!old.isEmpty()) deviceCall("releaseAnnouncementDevice",p.getString("company",""),old,p.getString("token",""));
    }
}
