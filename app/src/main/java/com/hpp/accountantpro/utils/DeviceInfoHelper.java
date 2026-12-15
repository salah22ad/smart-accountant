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
 * أداة توليد وحفظ بصمة الجهاز وخريطة بياناته السحابية (device map) لكل من
 * المستخدمين المسجلين (users) والضيوف (guests) في Cloud Firestore.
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
        String manufacturer = Build.MANUFACTURER != null ? Build.MANUFACTURER.trim() : "";
        String model = Build.MODEL != null ? Build.MODEL.trim() : "Android";
        if (manufacturer.isEmpty()) {
            return model;
        }
        if (model.toLowerCase(Locale.US).startsWith(manufacturer.toLowerCase(Locale.US))) {
            return capitalize(model);
        }
        return capitalize(manufacturer) + " " + model;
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
     * خريطة الجهاز الكاملة (device map) المعتمدة للتخزين في Firestore:
     * - deviceId: المعرف الفريد الثابت للجهاز
     * - deviceName: اسم الجهاز المقروء
     * - deviceModel: موديل الجهاز
     * - manufacturer: الشركة المصنّعة
     * - androidVersion: إصدار نظام أندرويد
     * - sdkInt: رقم SDK
     * - createdAt: تاريخ إنشاء سجل الجهاز
     * - lastSeenAt: آخر ظهور للجهاز (توقيت الخادم)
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
