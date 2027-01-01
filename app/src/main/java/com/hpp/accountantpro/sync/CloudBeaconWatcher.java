package com.hpp.accountantpro.sync;

import android.content.Context;
import com.hpp.accountantpro.utils.ReportRevision;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.utils.DeviceInfoHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;

/**
 * مراقب منارة المزامنة (وثيقة واحدة فقط: companies/{companyId}/sync_beacons/master).
 * يفلتر التغييرات حسب نطاق صلاحيات الموظف (SyncScopeHelper) بحيث لا تستيقظ المزامنة
 * ولا تُنفَّذ أي قراءة عند تعديل أقسام لا يملك الموظف صلاحيتها أو حركات موظفين آخرين.
 */
public class CloudBeaconWatcher {

    private static final String TAG = "CloudBeaconWatcher";
    private ListenerRegistration registration;

    public void start(@NonNull Context context) {
        stop();
        Context appCtx = context.getApplicationContext();
        PrefsManager prefs = PrefsManager.getInstance(appCtx);
        if (!SessionManager.getInstance(appCtx).isLoggedIn()) return;
        String authType = prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
        String companyId = prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");
        if ("GUEST".equals(authType) || companyId.trim().isEmpty()) return;
        if (!prefs.getBoolean(PrefsManager.KEY_ENABLE_CLOUD_SYNC, true)) return;

        final String currentDeviceId = DeviceInfoHelper.getOrCreateDeviceId(appCtx);
        try {
            DocumentReference ref = FirebaseFirestore.getInstance()
                    .collection("companies")
                    .document(companyId)
                    .collection("sync_beacons")
                    .document("master");

            registration = ref.addSnapshotListener(com.google.firebase.firestore.MetadataChanges.INCLUDE,(snapshot, error) -> {
                if (error != null || snapshot == null || !snapshot.exists()) return;
                if (snapshot.getMetadata().isFromCache() || snapshot.getMetadata().hasPendingWrites()) return;
                for(String field:new String[]{ReportRevision.ASSETS,ReportRevision.CENTERS}){
                    Object token=snapshot.get(field);
                    String key=ReportRevision.pref(companyId,field);
                    if(token instanceof String && ((String)token).length()==36 && !token.equals(prefs.getString(key,"")))
                        prefs.saveString(key,(String)token);
                }
                handleBeaconChange(appCtx, prefs, snapshot, currentDeviceId);
            });
        } catch (Throwable t) {
            Log.w(TAG, "Beacon watcher unavailable: " + t.getMessage());
        }
    }

    private void handleBeaconChange(Context appCtx, PrefsManager prefs, DocumentSnapshot snap, String currentDeviceId) {
        User currentUser = SessionManager.getInstance(appCtx).getCurrentUser();
        String actorId = prefs.getString(PrefsManager.KEY_ACTIVE_MEMBER_ID, "");
        if (actorId.trim().isEmpty()) actorId = prefs.getString(PrefsManager.KEY_CLOUD_UID, "");

        SyncScopeHelper.SyncScope scope = SyncScopeHelper.resolve(currentUser, actorId);
        SyncScopeHelper.handleScopeTransition(prefs, scope);

        String sig = SyncScopeHelper.buildBeaconSignatureFromSnap(snap, scope);
        String lastSig = prefs.getString(PrefsManager.KEY_LAST_BEACON_SIG, "");
        String lastDevice = snap.getString("lastDeviceId");

        if (sig.equals(lastSig)) return;
        prefs.saveString(PrefsManager.KEY_LAST_BEACON_SIG, sig);

        if (lastDevice == null || !lastDevice.equals(currentDeviceId)) {
            SyncManager.triggerSyncAfterRemoteBeacon(appCtx);
        }
    }

    @NonNull
    public static String buildBeaconSignature(@NonNull DocumentSnapshot snap) {
        return val(snap, "masterVer") + ":"
                + val(snap, "productsVer") + ":"
                + val(snap, "salesVer") + ":"
                + val(snap, "purchasesVer") + ":"
                + val(snap, "returnsVer") + ":"
                + val(snap, "stockVer") + ":"
                + val(snap, "vouchersVer") + ":"
                + val(snap, "journalVer");
    }

    private static long val(DocumentSnapshot snap, String key) {
        Long v = snap.getLong(key);
        return v != null ? v : 0L;
    }

    public void stop() {
        if (registration != null) {
            try { registration.remove(); } catch (Throwable ignored) {}
            registration = null;
        }
    }
}
