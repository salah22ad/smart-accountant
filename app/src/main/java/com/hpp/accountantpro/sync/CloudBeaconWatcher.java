package com.hpp.accountantpro.sync;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.hpp.accountantpro.utils.DeviceInfoHelper;
import com.hpp.accountantpro.utils.PrefsManager;

/**
 * مراقب منارة المزامنة (وثيقة واحدة فقط: companies/{companyId}/sync_beacons/master).
 * فور إدخال أي فاتورة أو صنف أو سند من جهاز آخر، يستدعي السحب السحابي تلقائياً لتحديث البيانات لحظياً.
 */
public class CloudBeaconWatcher {

    private static final String TAG = "CloudBeaconWatcher";
    private ListenerRegistration registration;

    public void start(@NonNull Context context) {
        stop();
        Context appCtx = context.getApplicationContext();
        PrefsManager prefs = PrefsManager.getInstance(appCtx);
        if (!com.hpp.accountantpro.utils.SessionManager.getInstance(appCtx).isLoggedIn()) return;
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

            registration = ref.addSnapshotListener((snapshot, error) -> {
                if (error != null || snapshot == null || !snapshot.exists()) return;
                if (snapshot.getMetadata().isFromCache() || snapshot.getMetadata().hasPendingWrites()) return;
                handleBeaconChange(appCtx, prefs, snapshot, currentDeviceId);
            });
        } catch (Throwable t) {
            Log.w(TAG, "Beacon watcher unavailable: " + t.getMessage());
        }
    }

    private void handleBeaconChange(Context appCtx, PrefsManager prefs, DocumentSnapshot snap, String currentDeviceId) {
        String sig = buildBeaconSignature(snap);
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
                + val(snap, "salesVer") + ":"
                + val(snap, "purchasesVer") + ":"
                + val(snap, "returnsVer") + ":"
                + val(snap, "stockVer") + ":"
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
