package com.hpp.accountantpro.data.cloud;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.hpp.accountantpro.utils.DeviceInfoHelper;
import com.hpp.accountantpro.utils.PrefsManager;

import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * مستودع المصادقة والملف السحابي عبر Cloud Firestore:
 * 1) الحسابات المسجلة (Google أو Email): مجموعة `users/{uid}` — عند أول دخول يُنشأ المستند
 *    ويُعاد `isNewAccount = true` لإظهار معالج تجهيز المشروع، وعند العودة يُحدَّث آخر ظهور فقط.
 * 2) الضيوف (Guest): مجموعة `guests/{deviceId}` — مستند واحد فقط لتسجيل الجهاز وتاريخ الإنشاء
 *    وإصدار التطبيق وآخر ظهور دون إنشاء أي مجموعات فرعية أو حسابات سحابية أخرى.
 */
public class CloudAuthRepository {

    private static final String TAG = "CloudAuthRepository";
    private static final String COLLECTION_USERS = "users";
    private static final String COLLECTION_GUESTS = "guests";
    private static final long CLOUD_CHECK_TIMEOUT_MS = 6000L;

    public interface UserSyncCallback {
        void onComplete(boolean isNewAccount, boolean syncedWithCloud);
    }

    /**
     * فحص/إنشاء/تحديث مستند المستخدم في `users/{uid}` مع مهلة زمنية ذكية
     * بحيث لا يتعطل الدخول أبداً عند انقطاع الإنترنت أو ضعف الشبكة.
     */
    public static void syncRegisteredUser(
            @NonNull Context context,
            @Nullable FirebaseUser firebaseUser,
            @NonNull String fullName,
            @NonNull String email,
            @NonNull String authProvider,
            @NonNull UserSyncCallback callback
    ) {
        Context appCtx = context.getApplicationContext();
        PrefsManager prefs = PrefsManager.getInstance(appCtx);
        boolean localOnboardingDone = prefs.getBoolean(PrefsManager.KEY_ONBOARDING_DONE, false);

        if (firebaseUser == null) {
            callback.onComplete(!localOnboardingDone, false);
            return;
        }

        final String uid = firebaseUser.getUid();
        prefs.saveString(PrefsManager.KEY_CLOUD_UID, uid);

        FirebaseFirestore db;
        try {
            db = FirebaseFirestore.getInstance();
        } catch (Throwable t) {
            Log.w(TAG, "Firestore unavailable, proceeding offline", t);
            callback.onComplete(!localOnboardingDone, false);
            return;
        }

        final AtomicBoolean callbackDispatched = new AtomicBoolean(false);
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final Runnable timeoutFallback = () -> {
            if (callbackDispatched.compareAndSet(false, true)) {
                Log.w(TAG, "Firestore check timed out; continuing smoothly offline");
                callback.onComplete(!localOnboardingDone, false);
            }
        };
        mainHandler.postDelayed(timeoutFallback, CLOUD_CHECK_TIMEOUT_MS);

        DocumentReference userRef = db.collection(COLLECTION_USERS).document(uid);
        userRef.get()
                .addOnSuccessListener(snapshot -> {
                    boolean isNewAccount = (snapshot == null || !snapshot.exists());
                    String appVersion = DeviceInfoHelper.getAppVersionName(appCtx);
                    Map<String, Object> deviceMap = DeviceInfoHelper.buildDeviceMap(appCtx);

                    Map<String, Object> payload = new HashMap<>();
                    payload.put("uid", uid);
                    payload.put("fullName", fullName);
                    payload.put("email", email);
                    payload.put("authProvider", authProvider);
                    payload.put("appVersion", appVersion);
                    payload.put("lastLoginAt", FieldValue.serverTimestamp());
                    payload.put("device", deviceMap);

                    if (isNewAccount) {
                        payload.put("createdAt", FieldValue.serverTimestamp());
                    }

                    // حفظ غير معطِّل في الخلفية (يعمل مع ذاكرة Firestore المؤقتة أوفلاين أيضاً)
                    userRef.set(payload, SetOptions.merge())
                            .addOnFailureListener(e -> Log.w(TAG, "Failed writing users/" + uid, e));

                    mainHandler.removeCallbacks(timeoutFallback);
                    if (callbackDispatched.compareAndSet(false, true)) {
                        callback.onComplete(isNewAccount, true);
                    }
                })
                .addOnFailureListener(e -> {
                    Log.w(TAG, "Failed reading users/" + uid + ", writing optimistically", e);
                    // نكتب التحديث محلياً في طابور Firestore ليُرفع فور عودة الشبكة
                    Map<String, Object> fallbackPayload = new HashMap<>();
                    fallbackPayload.put("uid", uid);
                    fallbackPayload.put("fullName", fullName);
                    fallbackPayload.put("email", email);
                    fallbackPayload.put("authProvider", authProvider);
                    fallbackPayload.put("appVersion", DeviceInfoHelper.getAppVersionName(appCtx));
                    fallbackPayload.put("lastLoginAt", FieldValue.serverTimestamp());
                    fallbackPayload.put("device", DeviceInfoHelper.buildDeviceMap(appCtx));
                    if (!localOnboardingDone) {
                        fallbackPayload.put("createdAt", FieldValue.serverTimestamp());
                    }
                    userRef.set(fallbackPayload, SetOptions.merge());

                    mainHandler.removeCallbacks(timeoutFallback);
                    if (callbackDispatched.compareAndSet(false, true)) {
                        callback.onComplete(!localOnboardingDone, false);
                    }
                });
    }

    /**
     * تسجيل الضيف في مستند وحيد ضمن مجموعة `guests/{deviceId}` فقط
     * بدون إنشاء أي مجموعات أخرى للضيوف، وبأسلوب غير معطّل (Offline-First).
     */
    public static void syncGuestDevice(@NonNull Context context) {
        Context appCtx = context.getApplicationContext();
        String deviceId = DeviceInfoHelper.getOrCreateDeviceId(appCtx);
        long deviceCreatedAt = DeviceInfoHelper.getOrCreateDeviceCreatedAt(appCtx);

        try {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            Map<String, Object> guestDoc = new HashMap<>();
            guestDoc.put("deviceId", deviceId);
            guestDoc.put("appVersion", DeviceInfoHelper.getAppVersionName(appCtx));
            guestDoc.put("createdAt", new Timestamp(new Date(deviceCreatedAt)));
            guestDoc.put("lastSeenAt", FieldValue.serverTimestamp());
            guestDoc.put("device", DeviceInfoHelper.buildDeviceMap(appCtx));

            db.collection(COLLECTION_GUESTS)
                    .document(deviceId)
                    .set(guestDoc, SetOptions.merge())
                    .addOnFailureListener(e -> Log.w(TAG, "Guest sync queued/failed: " + e.getMessage()));
        } catch (Throwable t) {
            Log.w(TAG, "Firestore unavailable for guest sync", t);
        }
    }
}
