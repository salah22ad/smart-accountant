package com.hpp.accountantpro.sync;

import android.content.Context;
import com.google.firebase.firestore.*;
import com.hpp.accountantpro.utils.NotificationHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.R;

public final class PeriodLock {
    private static ListenerRegistration watch;
    public static java.time.ZoneId zone(Context c,String company){
        String id=PrefsManager.getInstance(c).getString("business.zone."+company,"");
        return id.isEmpty()?java.time.ZoneId.systemDefault():java.time.ZoneId.of(id);
    }
    public static void rememberZone(Context c,String company,String value){
        if(value!=null)PrefsManager.getInstance(c).saveString("business.zone."+company,java.time.ZoneId.of(value).getId());
    }
    public static com.google.android.gms.tasks.Task<String> initializeZone(String company){
        java.util.Map<String,Object> data=new java.util.HashMap<>();
        data.put("companyId",company);
        data.put("action","zone");
        data.put("timeZone",java.time.ZoneId.systemDefault().getId());
        return com.google.firebase.functions.FirebaseFunctions.getInstance().getHttpsCallable("managePeriod")
                .call(data).continueWith(task->(String)((java.util.Map<?,?>)task.getResult().getData()).get("timeZone"));
    }
    public static DocumentReference state(String company) {
        return FirebaseFirestore.getInstance().collection("companies").document(company)
                .collection("periods").document("current");
    }
    static void stop() {
        if (watch != null) watch.remove();
        watch = null;
    }
    static void watch(Context context) {
        stop();
        String cid = NotificationHelper.company(context), uid = NotificationHelper.uid();
        if (!NotificationHelper.active(context,cid,uid)) return;
        watch = state(cid).addSnapshotListener(MetadataChanges.INCLUDE,(doc,error) -> {
            if (doc == null || doc.getMetadata().hasPendingWrites() || doc.getMetadata().isFromCache() || !NotificationHelper.active(context,cid,uid)) return;
            remember(context,cid,doc.getLong("until"));
            String zone=doc.getString("timeZone");
            var user=com.hpp.accountantpro.utils.SessionManager.getInstance(context).getCurrentUser();
            if(zone!=null)rememberZone(context,cid,zone);
            else if(user!=null && user.isSuperAdmin)
                initializeZone(cid).addOnSuccessListener(id->rememberZone(context,cid,id));
        });
    }
    public static void remember(Context context,String cid,Long until) {
        PrefsManager.getInstance(context).saveLong("closedUntil." + cid, until == null ? 0 : until);
    }
    public static long until(Context context) {
        String cid=NotificationHelper.company(context);
        return cid.isEmpty()?0:PrefsManager.getInstance(context).getLong("closedUntil."+cid,0);
    }

    static boolean closed(long date,long until){
        return until>0 && date<until;
    }

    public static String reason(Context context,long date,long until){
        java.time.ZoneId zone=zone(context,NotificationHelper.company(context));
        return context.getString(R.string.lock_dates189,
                java.time.Instant.ofEpochMilli(date).atZone(zone).toLocalDate().toString(),
                java.time.Instant.ofEpochMilli(until-1).atZone(zone).toLocalDate().toString());
    }

    public static void check(Context context,long date) {
        long boundary=until(context);
        if(closed(date,boundary))throw new IllegalStateException(reason(context,date,boundary));
    }
}
