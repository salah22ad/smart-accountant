package com.hpp.accountantpro.data.models;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONObject;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * نموذج بيانات الجهاز النشط المسجل في خريطة devices في Firestore
 * بالإضافة إلى منطق فحص حصة الأجهزة (max_devices) المحصّن للاختبار الآلي وR8.
 */
public class ActiveDeviceInfo {

    @NonNull
    public String deviceId;
    @NonNull
    public String deviceName;
    @NonNull
    public String deviceModel;
    @NonNull
    public String osVersion;
    public long lastSeenMs;

    public ActiveDeviceInfo(@NonNull String deviceId,
                            @NonNull String deviceName,
                            @NonNull String deviceModel,
                            @NonNull String osVersion,
                            long lastSeenMs) {
        this.deviceId = deviceId;
        this.deviceName = deviceName;
        this.deviceModel = deviceModel;
        this.osVersion = osVersion;
        this.lastSeenMs = lastSeenMs;
    }

    /**
     * يتحقق هل يُسمح للجهاز الحالي بالدخول ضمن حد maxDevices.
     * - مسموح إذا كان الجهاز مسجلاً مسبقاً.
     * - مسموح إذا كان عدد الأجهزة الحالية أقل من الحد المسموح (بحد أدنى 1).
     */
    public static boolean isDeviceAllowed(int maxDevices,
                                          @Nullable Collection<String> registeredDeviceIds,
                                          @NonNull String currentDeviceId) {
        int limit = Math.max(1, maxDevices);
        if (registeredDeviceIds == null || registeredDeviceIds.isEmpty()) {
            return true;
        }
        if (registeredDeviceIds.contains(currentDeviceId)) {
            return true;
        }
        return registeredDeviceIds.size() < limit;
    }

    public String formatLastSeen() {
        if (lastSeenMs <= 0L) return "-";
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);
        return sdf.format(new Date(lastSeenMs));
    }

    public String getDisplaySubtitle() {
        StringBuilder sb = new StringBuilder();
        if (!deviceModel.isEmpty() && !deviceModel.equalsIgnoreCase(deviceName)) {
            sb.append(deviceModel);
        }
        if (!osVersion.isEmpty()) {
            if (sb.length() > 0) sb.append(" • ");
            sb.append(osVersion);
        }
        return sb.toString();
    }

    @NonNull
    public static String toJsonString(@Nullable List<ActiveDeviceInfo> list) {
        JSONArray arr = new JSONArray();
        if (list != null) {
            for (ActiveDeviceInfo item : list) {
                if (item == null) continue;
                try {
                    JSONObject obj = new JSONObject();
                    obj.put("deviceId", item.deviceId);
                    obj.put("deviceName", item.deviceName);
                    obj.put("deviceModel", item.deviceModel);
                    obj.put("osVersion", item.osVersion);
                    obj.put("lastSeenMs", item.lastSeenMs);
                    arr.put(obj);
                } catch (Exception ignored) {
                }
            }
        }
        return arr.toString();
    }

    @NonNull
    public static List<ActiveDeviceInfo> fromJsonString(@Nullable String json) {
        List<ActiveDeviceInfo> result = new ArrayList<>();
        if (json == null || json.trim().isEmpty()) return result;
        try {
            JSONArray arr = new JSONArray(json);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject obj = arr.optJSONObject(i);
                if (obj == null) continue;
                String id = obj.optString("deviceId", "").trim();
                if (id.isEmpty()) continue;
                String name = obj.optString("deviceName", "");
                String model = obj.optString("deviceModel", "");
                String os = obj.optString("osVersion", "");
                long lastSeen = obj.optLong("lastSeenMs", 0L);
                result.add(new ActiveDeviceInfo(id, name, model, os, lastSeen));
            }
        } catch (Exception ignored) {
        }
        return result;
    }
}
