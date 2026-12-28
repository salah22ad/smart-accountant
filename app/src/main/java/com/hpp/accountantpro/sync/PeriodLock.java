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
        watch = state(cid).addSnapshotListener((doc,error) -> {
            if (doc == null || doc.getMetadata().isFromCache() || !NotificationHelper.active(context,cid,uid)) return;
            remember(context,cid,doc.getLong("until"));
        });
    }
    public static void remember(Context context,String cid,Long until) {
        PrefsManager.getInstance(context).saveLong("closedUntil." + cid, until == null ? 0 : until);
    }
    public static void check(Context context,long date) {
        String cid = NotificationHelper.company(context);
        if (!cid.isEmpty() && date < PrefsManager.getInstance(context).getLong("closedUntil." + cid,0))
            throw new IllegalStateException(context.getString(R.string.locked_period));
    }
}
