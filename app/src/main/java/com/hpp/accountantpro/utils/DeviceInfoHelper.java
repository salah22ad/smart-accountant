package com.hpp.accountantpro.utils;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;
import android.provider.Settings;

import androidx.annotation.NonNull;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.FieldValue;

import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * أداة توليد وحفظ المعرّفات الثابتة (deviceId, guestUid, companyId, branchId, warehouseId)
 * وبناء خريطة الجهاز السحابية الموحّدة لكل من المستخدمين المسجلين (users.devices) والضيوف (guests.device).
 */
public class DeviceInfoHelper {

    @SuppressLint("HardwareIds")
    @NonNull
    public static String getOrCreateDeviceId(@NonNull Context context) {
        PrefsManager prefs = PrefsManager.getInstance(context);
        String savedId = prefs.getString(PrefsManager.KEY_DEVICE_ID, "");
        if (!savedId.isEmpty()) {
            return savedId;
        }
        String candidate = null;
        try {
            String androidId = Settings.Secure.getString(
                    context.getApplicationContext().getContentResolver(),
                    Settings.Secure.ANDROID_ID
            );
            if (androidId != null && !androidId.trim().isEmpty() && !"9774d56d682e549c".equals(androidId)) {
                candidate = androidId.trim();
            }
        } catch (Throwable ignored) {
        }
        if (candidate == null || candidate.isEmpty()) {
            candidate = UUID.randomUUID().toString();
        }
        prefs.saveString(PrefsManager.KEY_DEVICE_ID, candidate);
        getOrCreateDeviceCreatedAt(context);
        return candidate;
    }

    /**
     * يولّد ويحفظ معرّفاً فريداً ثابتاً للضيف محلياً (UUID) لاستخدامه كـ Document ID
     * في مستند الضيوف الوحيد `guests/{guestUid}`.
     */
    @NonNull
    public static String getOrCreateGuestUid(@NonNull Context context) {
        PrefsManager prefs = PrefsManager.getInstance(context);
        String saved = prefs.getString(PrefsManager.KEY_GUEST_UID, "");
        if (!saved.isEmpty()) {
            return saved;
        }
        String generated = "guest_" + UUID.randomUUID().toString().replace("-", "");
        prefs.saveString(PrefsManager.KEY_GUEST_UID, generated);
        return generated;
    }

    @NonNull
    public static String getOrCreateCompanyId(@NonNull Context context) {
        PrefsManager prefs = PrefsManager.getInstance(context);
        String saved = prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");
        if (!saved.isEmpty()) return saved;
        String generated = "comp_" + UUID.randomUUID().toString().replace("-", "");
        prefs.saveString(PrefsManager.KEY_ACTIVE_COMPANY_ID, generated);
        return generated;
    }

    @NonNull
    public static String getOrCreateDefaultBranchId(@NonNull Context context) {
        PrefsManager prefs = PrefsManager.getInstance(context);
        String saved = prefs.getString(PrefsManager.KEY_DEFAULT_BRANCH_ID, "");
        if (!saved.isEmpty()) return saved;
        String generated = "br_main_" + UUID.randomUUID().toString().substring(0, 8);
        prefs.saveString(PrefsManager.KEY_DEFAULT_BRANCH_ID, generated);
        return generated;
    }

    @NonNull
    public static String getOrCreateDefaultWarehouseId(@NonNull Context context) {
        PrefsManager prefs = PrefsManager.getInstance(context);
        String saved = prefs.getString(PrefsManager.KEY_DEFAULT_WAREHOUSE_ID, "");
        if (!saved.isEmpty()) return saved;
        String generated = "wh_main_" + UUID.randomUUID().toString().substring(0, 8);
        prefs.saveString(PrefsManager.KEY_DEFAULT_WAREHOUSE_ID, generated);
        return generated;
    }

    public static long getOrCreateDeviceCreatedAt(@NonNull Context context) {
        PrefsManager prefs = PrefsManager.getInstance(context);
        long saved = prefs.getLong(PrefsManager.KEY_DEVICE_CREATED_AT, 0L);
        if (saved > 0L) {
            return saved;
        }
        long now = System.currentTimeMillis();
        prefs.saveLong(PrefsManager.KEY_DEVICE_CREATED_AT, now);
        return now;
    }

    @NonNull
    public static String getDeviceDisplayName() {
        return formatDeviceDisplayName(Build.MANUFACTURER, Build.MODEL);
    }

    @NonNull
    public static String formatDeviceDisplayName(String manufacturer, String model) {
        String mfg = manufacturer != null ? manufacturer.trim() : "";
        String mdl = (model != null && !model.trim().isEmpty()) ? model.trim() : "Android";
        if (mfg.isEmpty()) {
            return mdl;
        }
        if (mdl.toLowerCase(Locale.US).startsWith(mfg.toLowerCase(Locale.US))) {
            return capitalize(mdl);
        }
        return capitalize(mfg) + " " + mdl;
    }

    @NonNull
    public static String getAppVersionName(@NonNull Context context) {
        try {
            PackageInfo info = context.getApplicationContext()
                    .getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            if (info.versionName != null && !info.versionName.trim().isEmpty()) {
                return info.versionName;
            }
        } catch (Throwable ignored) {
        }
        return "1.0.0";
    }

    /**
     * خريطة الجهاز الموحّدة (تُخزّن داخل `users/{uid}.devices.{deviceId}` أو `guests/{guestUid}.device`):
     * deviceId, deviceName, deviceModel, manufacturer, androidVersion, sdkInt, createdAt, lastSeenAt
     */
    @NonNull
    public static Map<String, Object> buildDeviceMap(@NonNull Context context) {
        String deviceId = getOrCreateDeviceId(context);
        long deviceCreatedAt = getOrCreateDeviceCreatedAt(context);

        Map<String, Object> device = new HashMap<>();
        device.put("deviceId", deviceId);
        device.put("deviceName", getDeviceDisplayName());
        device.put("deviceModel", Build.MODEL != null ? Build.MODEL : "Unknown");
        device.put("manufacturer", Build.MANUFACTURER != null ? Build.MANUFACTURER : "Unknown");
        device.put("androidVersion", Build.VERSION.RELEASE != null ? Build.VERSION.RELEASE : "Unknown");
        device.put("sdkInt", Build.VERSION.SDK_INT);
        device.put("createdAt", new Timestamp(new Date(deviceCreatedAt)));
        device.put("lastSeenAt", FieldValue.serverTimestamp());
        return device;
    }

    private static String capitalize(String s) {
        if (s == null || s.isEmpty()) return "";
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
