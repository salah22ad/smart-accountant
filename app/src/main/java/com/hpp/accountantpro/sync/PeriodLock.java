package com.hpp.accountantpro.sync;

import android.content.Context;
import com.google.firebase.firestore.*;
import com.hpp.accountantpro.utils.NotificationHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.R;

public final class PeriodLock {
    private static ListenerRegistration watch;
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
        java.time.ZoneOffset zone=java.time.ZoneOffset.ofHours(3);
        return context.getString(R.string.lock_dates189,
                java.time.Instant.ofEpochMilli(date).atOffset(zone).toLocalDate().toString(),
                java.time.Instant.ofEpochMilli(until-1).atOffset(zone).toLocalDate().toString());
    }

    public static void check(Context context,long date) {
        long boundary=until(context);
        if(closed(date,boundary))throw new IllegalStateException(reason(context,date,boundary));
    }
}
