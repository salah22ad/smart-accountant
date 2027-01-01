package com.hpp.accountantpro.data.cloud;
import com.hpp.accountantpro.utils.AppExecutors;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.utils.DeviceInfoHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;

import java.util.Map;
import java.util.concurrent.Executors;

/**
 * مراقب خفيف لوثيقة المستخدم الحالية (وثيقة واحدة فقط أثناء ظهور التطبيق).
 * - يكتشف فوراً إزالة الجهاز من جهاز آخر ويُخرج الجلسة بأمان.
 * - يكتشف إيقاف الحساب (isActive = false).
 * - يزامن تحديث max_devices إذا قمت برفعه من لوحة Firebase Console.
 */
public class DeviceSessionWatcher {

    public static final int REASON_DEVICE_REMOVED = 1;
    public static final int REASON_ACCOUNT_DISABLED = 2;

    private static final String TAG = "DeviceSessionWatcher";

    public interface SessionRevokedListener {
        void onSessionRevoked(int reasonCode);
    }

    private Runnable onAccessChanged;
    public void setOnAccessChanged(Runnable callback){onAccessChanged=callback;}
    private ListenerRegistration registration;
    private boolean alreadyRevoked = false;

    public void start(@NonNull Context context, @Nullable SessionRevokedListener listener) {
        stop();
        Context appCtx = context.getApplicationContext();
        PrefsManager prefs = PrefsManager.getInstance(appCtx);
        String authType = prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
        if ("GUEST".equals(authType)) return;

        String docPath;
        if ("EMPLOYEE".equals(authType)) {
            String companyId = prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");
            String memberId = prefs.getString(PrefsManager.KEY_ACTIVE_MEMBER_ID, "");
            if (companyId.isEmpty() || memberId.isEmpty()) return;
            docPath = "companies/" + companyId + "/members/" + memberId;
        } else {
            String uid = prefs.getString(PrefsManager.KEY_CLOUD_UID, "");
            if (uid.isEmpty()) return;
            docPath = "users/" + uid;
        }

        final String currentDeviceId = DeviceInfoHelper.getOrCreateDeviceId(appCtx);
        try {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            DocumentReference ref = db.document(docPath);
            registration = ref.addSnapshotListener(com.google.firebase.firestore.MetadataChanges.INCLUDE,(snapshot, error) -> {
                if (error != null || snapshot == null || !snapshot.exists()) return;
                if (snapshot.getMetadata().isFromCache() || snapshot.getMetadata().hasPendingWrites()) return;
                handleFreshSnapshot(appCtx, prefs, snapshot, currentDeviceId, listener);
            });
        } catch (Throwable t) {
            Log.w(TAG, "Watcher unavailable: " + t.getMessage());
        }
    }

    private void handleFreshSnapshot(Context appCtx,
                                     PrefsManager prefs,
                                     DocumentSnapshot snapshot,
                                     String currentDeviceId,
                                     @Nullable SessionRevokedListener listener) {
        // 1. تحديث max_devices محلياً إذا عُدّلت من لوحة الإدارة
        int serverMax = CloudAuthRepository.extractMaxDevices(snapshot);
        if (prefs.getInt(PrefsManager.KEY_MAX_DEVICES, 1) != serverMax) {
            prefs.saveInt(PrefsManager.KEY_MAX_DEVICES, serverMax);
            User cur = SessionManager.getInstance(appCtx).getCurrentUser();
            if (cur != null && cur.id != null) {
                cur.maxDevices = serverMax;
                SessionManager.getInstance(appCtx).loginUser(cur);
                AppExecutors.get().io().execute(() ->
                        AppDatabase.getDatabase(appCtx).userDao().updateMaxDevicesSync(cur.id, serverMax, System.currentTimeMillis()));
            }
        }

        // 2. فحص إيقاف الحساب
        Boolean active = snapshot.getBoolean("isActive");
        if (Boolean.FALSE.equals(active)) {
            dispatchRevoked(REASON_ACCOUNT_DISABLED, listener);
            return;
        }

        // 2.ب تحديث صلاحيات الموظف لحظياً عند تعديلها من المدير وتنشيط مزامنة النطاق الجديد
        String authType = prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
        if ("EMPLOYEE".equals(authType)) {
            String memberId = prefs.getString(PrefsManager.KEY_ACTIVE_MEMBER_ID, "");
            User oldUser = SessionManager.getInstance(appCtx).getCurrentUser();
            if (!memberId.isEmpty() && snapshot.getId().equals(memberId)) {
                User updated = CloudEmployeeRepository.mapMemberDocToUser(snapshot, memberId, serverMax);
                if (updated.employeeAccountId==null && oldUser!=null && updated.id.equals(oldUser.id) && updated.employeeId!=null
                        && updated.employeeId.equals(oldUser.employeeId)) updated.employeeAccountId=oldUser.employeeAccountId;
                if (oldUser != null && (updated.passwordHash == null || updated.passwordHash.isEmpty())) {
                    updated.passwordHash = oldUser.passwordHash;
                }
                String oldScopeSig = com.hpp.accountantpro.sync.SyncScopeHelper.resolve(oldUser, memberId).signature;
                String newScopeSig = com.hpp.accountantpro.sync.SyncScopeHelper.resolve(updated, memberId).signature;
                String oldBox = oldUser != null && oldUser.defaultBoxId != null ? oldUser.defaultBoxId : "";
                String newBox = updated.defaultBoxId != null ? updated.defaultBoxId : "";
                String oldStore = oldUser != null && oldUser.defaultStoreId != null ? oldUser.defaultStoreId : "";
                String newStore = updated.defaultStoreId != null ? updated.defaultStoreId : "";
                if (oldUser==null || !updated.id.equals(oldUser.id))return;
                if (!CloudEmployeeRepository.permissions(oldUser).equals(CloudEmployeeRepository.permissions(updated))
                        || !java.util.Objects.equals(oldUser.memberBells,updated.memberBells)
                        || !java.util.Objects.equals(oldUser.roleCode,updated.roleCode)
                        || !java.util.Objects.equals(oldUser.employeeCode,updated.employeeCode)
                        || !java.util.Objects.equals(oldUser.employeeId,updated.employeeId)
                        || !java.util.Objects.equals(oldUser.employeeAccountId,updated.employeeAccountId)
                        || !java.util.Objects.equals(oldUser.fullName,updated.fullName)
                        || !java.util.Objects.equals(oldUser.roleTitle,updated.roleTitle)
                        || Double.compare(oldUser.maxDiscountPercent,updated.maxDiscountPercent)!=0
                        || !oldScopeSig.equals(newScopeSig) || !oldBox.equals(newBox) || !oldStore.equals(newStore)) {
                    updated.isSynced=true;
                    SessionManager.getInstance(appCtx).loginUser(updated);
                    AppExecutors.get().io().execute(() ->
                            AppDatabase.getDatabase(appCtx).userDao().mergeMember(updated));
                    com.hpp.accountantpro.sync.SyncManager.triggerSync(appCtx);
                    if(onAccessChanged!=null)onAccessChanged.run();
                }
            }
        }

        // 3. فحص وجود الجهاز الحالي داخل خريطة devices
        Object rawDevices = snapshot.get("devices");
        if (rawDevices instanceof Map) {
            Map<?, ?> devicesMap = (Map<?, ?>) rawDevices;
            if (!devicesMap.containsKey(currentDeviceId)) {
                dispatchRevoked(REASON_DEVICE_REMOVED, listener);
            }
        }
    }

    private void dispatchRevoked(int reason, @Nullable SessionRevokedListener listener) {
        if (alreadyRevoked) return;
        alreadyRevoked = true;
        stop();
        if (listener != null) {
            listener.onSessionRevoked(reason);
        }
    }

    public void stop() {
        if (registration != null) {
            try {
                registration.remove();
            } catch (Throwable ignored) {
            }
            registration = null;
        }
    }
}
