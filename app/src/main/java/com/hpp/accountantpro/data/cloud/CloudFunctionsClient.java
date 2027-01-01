package com.hpp.accountantpro.data.cloud;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.functions.FirebaseFunctionsException;
import com.google.firebase.functions.HttpsCallableResult;
import com.hpp.accountantpro.utils.PrefsManager;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * عميل موحّد لاستدعاء Firebase Cloud Functions (v2 HTTPS Callable) المنشورة من مشروع safi-firebase:
 * - resolveEmployeeLogin
 * - assignEmployeeCode
 * - closeFiscalYear
 * - reverseJournalEntry
 */
public final class CloudFunctionsClient {

    private static final String TAG = "CloudFunctionsClient";

    // غيّر المنطقة فقط إذا نشرت الدوال في منطقة غير الافتراضية (us-central1)
    private static final String DEFAULT_REGION = "us-central1";

    public static final String FN_RESOLVE_EMPLOYEE_LOGIN = "resolveEmployeeLogin";
    public static final String FN_ASSIGN_EMPLOYEE_CODE = "assignEmployeeCode";
    public static final String FN_SAVE_EMPLOYEE = "saveEmployee";
    public static final String FN_CLOSE_FISCAL_YEAR = "closeFiscalYear";
    public static final String FN_REVERSE_JOURNAL_ENTRY = "reverseJournalEntry";

    private CloudFunctionsClient() {}

    @NonNull
    private static FirebaseFunctions getFunctions() {
        return FirebaseFunctions.getInstance(DEFAULT_REGION);
    }

    public static final class EmployeeLoginResult {
        public final String companyId;
        public final String memberId;
        public final String employeeCode;
        public final String role;
        public final String customToken;

        public EmployeeLoginResult(@NonNull String companyId,
                                   @NonNull String memberId,
                                   @NonNull String employeeCode,
                                   @NonNull String role,
                                   @NonNull String customToken) {
            this.companyId = companyId;
            this.memberId = memberId;
            this.employeeCode = employeeCode;
            this.role = role;
            this.customToken = customToken;
        }
    }

    public interface Callback<T> {
        void onSuccess(@NonNull T result);
        void onError(@NonNull String errorMessage, @Nullable String errorCode);
    }

    /**
     * دخول الموظف بالبريد/الهاتف (lookupKey) + password مع فحص max_devices على الخادم.
     * يُرجع خريطة النتيجة الكاملة تحتوي على: status (OK | LIMIT | DISABLED | INVALID | NOT_FOUND),
     * companyId, memberId, maxDevices, memberData, customToken أو activeDevices عند الامتلاء.
     */
    public static void authenticateEmployeeViaFunction(@NonNull String lookupKey,
                                                         @NonNull String password,
                                                         @NonNull String deviceId,
                                                         @NonNull Map<String, Object> deviceMap,
                                                         @NonNull Callback<Map<String, Object>> callback) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("lookupKey", lookupKey.trim());
        payload.put("password", password);
        payload.put("deviceId", deviceId);
        // Callable JSON cannot carry Firestore timestamps or write transforms.
        Map<String, Object> device = new HashMap<>();
        device.put("deviceName", deviceMap.get("deviceName"));
        device.put("deviceModel", deviceMap.get("deviceModel"));
        device.put("appVersion", deviceMap.get("appVersion"));
        if (deviceMap.containsKey("requestRemoval")) payload.put("requestRemoval",deviceMap.get("requestRemoval"));
        payload.put("deviceMap", device);
        call(FN_RESOLVE_EMPLOYEE_LOGIN, payload, callback);
    }

    /**
     * التحقق من رمز الموظف (ورمز التحقق إن وُجد) واستلام customToken من السحابة
     * دون فتح employee_login_index للقراءة المباشرة من العميل.
     */
    public static void resolveEmployeeLogin(@Nullable String companyId,
                                            @NonNull String employeeCode,
                                            @Nullable String verificationCode,
                                            @NonNull Callback<EmployeeLoginResult> callback) {
        String cleanCode = employeeCode.trim().toUpperCase(Locale.US);
        if (cleanCode.isEmpty()) {
            callback.onError("Employee code is required", "invalid-argument");
            return;
        }

        Map<String, Object> payload = new HashMap<>();
        if (companyId != null && !companyId.trim().isEmpty()) {
            payload.put("companyId", companyId.trim());
        }
        payload.put("employeeCode", cleanCode);
        payload.put("verificationCode", verificationCode != null ? verificationCode.trim() : "");

        call(FN_RESOLVE_EMPLOYEE_LOGIN, payload, new Callback<Map<String, Object>>() {
            @Override
            public void onSuccess(@NonNull Map<String, Object> data) {
                String resCompanyId = str(data.get("companyId"));
                String resMemberId = str(data.get("memberId"));
                String resCode = str(data.get("employeeCode"));
                String resRole = str(data.get("role"));
                String resToken = str(data.get("customToken"));

                if (resCompanyId.isEmpty() || resMemberId.isEmpty() || resToken.isEmpty()) {
                    callback.onError("Incomplete login response from server", "internal");
                    return;
                }
                callback.onSuccess(new EmployeeLoginResult(
                        resCompanyId,
                        resMemberId,
                        resCode.isEmpty() ? cleanCode : resCode,
                        resRole.isEmpty() ? "employee" : resRole,
                        resToken
                ));
            }

            @Override
            public void onError(@NonNull String errorMessage, @Nullable String errorCode) {
                callback.onError(errorMessage, errorCode);
            }
        });
    }

    /**
     * يتحقق من رمز الموظف ثم يسجّل الدخول مباشرةً في FirebaseAuth عبر customToken،
     * ويحفظ بيانات الشركة والعضو في PrefsManager.
     */
    public static void resolveAndSignInEmployee(@NonNull Context context,
                                                @Nullable String companyId,
                                                @NonNull String employeeCode,
                                                @Nullable String verificationCode,
                                                @NonNull Callback<EmployeeLoginResult> callback) {
        final Context appCtx = context.getApplicationContext();
        resolveEmployeeLogin(companyId, employeeCode, verificationCode, new Callback<EmployeeLoginResult>() {
            @Override
            public void onSuccess(@NonNull EmployeeLoginResult result) {
                try {
                    FirebaseAuth.getInstance()
                            .signInWithCustomToken(result.customToken)
                            .addOnSuccessListener(authResult -> {
                                PrefsManager prefs = PrefsManager.getInstance(appCtx);
                                prefs.saveString(PrefsManager.KEY_ACTIVE_COMPANY_ID, result.companyId);
                                prefs.saveString(PrefsManager.KEY_ACTIVE_MEMBER_ID, result.memberId);
                                prefs.saveString(PrefsManager.KEY_AUTH_TYPE, "EMPLOYEE");
                                callback.onSuccess(result);
                            })
                            .addOnFailureListener(e -> {
                                Log.w(TAG, "signInWithCustomToken failed", e);
                                callback.onError(
                                        e.getMessage() != null ? e.getMessage() : "Custom token sign-in failed",
                                        "auth-error"
                                );
                            });
                } catch (Throwable t) {
                    Log.w(TAG, "FirebaseAuth unavailable", t);
                    callback.onError(
                            t.getMessage() != null ? t.getMessage() : "FirebaseAuth unavailable",
                            "auth-unavailable"
                    );
                }
            }

            @Override
            public void onError(@NonNull String errorMessage, @Nullable String errorCode) {
                callback.onError(errorMessage, errorCode);
            }
        });
    }

    /**
     * حفظ/تحديث الموظف ذرّياً عبر Cloud Function (saveEmployee) بدلاً من الكتابة المباشرة في employee_login_index.
     */
    public static void saveEmployeeViaFunction(@NonNull String companyId,
                                               @NonNull String memberId,
                                               @NonNull Map<String, Object> memberData,
                                               @Nullable String emailKey,
                                               @Nullable String phoneKey,
                                               @Nullable String oldEmailKey,
                                               @Nullable String oldPhoneKey,
                                               @NonNull String employeeCode,
                                               @Nullable String passwordHash,
                                               @Nullable String branchId,
                                               boolean isEditMode,
                                               @NonNull Callback<Map<String, Object>> callback) {
        Map<String, Object> payload = new HashMap<>();
        payload.put("companyId", companyId.trim());
        payload.put("memberId", memberId.trim());
        payload.put("memberData", memberData);
        payload.put("emailKey", emailKey != null ? emailKey.trim() : "");
        payload.put("phoneKey", phoneKey != null ? phoneKey.trim() : "");
        payload.put("oldEmailKey", oldEmailKey != null ? oldEmailKey.trim() : "");
        payload.put("oldPhoneKey", oldPhoneKey != null ? oldPhoneKey.trim() : "");
        payload.put("employeeCode", employeeCode.trim().toUpperCase(Locale.US));
        payload.put("passwordHash", passwordHash != null ? passwordHash : "");
        payload.put("branchId", branchId != null ? branchId.trim() : "");
        payload.put("isEditMode", isEditMode);
        call(FN_SAVE_EMPLOYEE, payload, callback);
    }

    /**
     * إسناد أو تحديث رمز الموظف وربطه ذرّياً في employee_codes و employee_login_index.
     * يتطلب مستخدماً مصادقاً بصلاحية owner/admin أو canManageUsers.
     */
    public static void assignEmployeeCode(@NonNull String companyId,
                                          @NonNull String memberUid,
                                          @NonNull String employeeCode,
                                          @Nullable String verificationCode,
                                          @NonNull Callback<Map<String, Object>> callback) {
        String cleanCompany = companyId.trim();
        String cleanMember = memberUid.trim();
        String cleanCode = employeeCode.trim().toUpperCase(Locale.US);

        if (cleanCompany.isEmpty() || cleanMember.isEmpty() || cleanCode.isEmpty()) {
            callback.onError("companyId, memberUid and employeeCode are required", "invalid-argument");
            return;
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("companyId", cleanCompany);
        payload.put("memberUid", cleanMember);
        payload.put("employeeCode", cleanCode);
        if (verificationCode != null && !verificationCode.trim().isEmpty()) {
            payload.put("verificationCode", verificationCode.trim());
        }

        call(FN_ASSIGN_EMPLOYEE_CODE, payload, callback);
    }

    /**
     * إقفال السنة المالية ذرّياً وحفظ لقطات الأرصدة balance_snapshots.
     * كل عنصر في snapshots يحتوي: id, accountId, accountCode, closingBalance, snapshotType.
     */
    public static void closeFiscalYear(@NonNull String companyId,
                                       int year,
                                       @NonNull String timeZone,
                                       @Nullable String closingEntryId,
                                       @Nullable List<Map<String, Object>> snapshots,
                                       @NonNull Callback<Map<String, Object>> callback) {
        String cleanCompany = companyId.trim();
        if (cleanCompany.isEmpty() || year < 2000 || year > 2100) {
            callback.onError("Valid companyId and year are required", "invalid-argument");
            return;
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("companyId", cleanCompany);
        payload.put("year", year);
        payload.put("timeZone",timeZone);
        payload.put("closingEntryId", closingEntryId != null ? closingEntryId.trim() : "");
        payload.put("snapshots", snapshots != null ? snapshots : Collections.emptyList());

        call(FN_CLOSE_FISCAL_YEAR, payload, callback);
    }

    /**
     * عكس قيد يومي ذرّياً في Firestore (حيث تمنع firestore.rules التعديل المباشر على journal_entries).
     * يجب أن تحتوي خريطة reversalEntry على المفتاح "id".
     */
    public static void reverseJournalEntry(@NonNull String companyId,
                                           @NonNull String entryId,
                                           @NonNull Map<String, Object> reversalEntry,
                                           @Nullable String reason,
                                           @NonNull Callback<Map<String, Object>> callback) {
        String cleanCompany = companyId.trim();
        String cleanEntryId = entryId.trim();
        if (cleanCompany.isEmpty() || cleanEntryId.isEmpty() || str(reversalEntry.get("id")).isEmpty()) {
            callback.onError("companyId, entryId and reversalEntry.id are required", "invalid-argument");
            return;
        }

        Map<String, Object> payload = new HashMap<>();
        payload.put("companyId", cleanCompany);
        payload.put("entryId", cleanEntryId);
        payload.put("reversalEntry", reversalEntry);
        payload.put("reason", reason != null ? reason.trim() : "");

        call(FN_REVERSE_JOURNAL_ENTRY, payload, callback);
    }

    @SuppressWarnings("unchecked")
    private static void call(@NonNull String functionName,
                             @NonNull Map<String, Object> payload,
                             @NonNull Callback<Map<String, Object>> callback) {
        try {
            getFunctions()
                    .getHttpsCallable(functionName)
                    .call(payload)
                    .addOnSuccessListener((HttpsCallableResult result) -> {
                        Object raw = result != null ? result.getData() : null;
                        if (raw instanceof Map) {
                            callback.onSuccess((Map<String, Object>) raw);
                        } else {
                            callback.onSuccess(Collections.emptyMap());
                        }
                    })
                    .addOnFailureListener(e -> {
                        String code = null;
                        String msg = e.getMessage() != null ? e.getMessage() : "Cloud function call failed";
                        if (e instanceof FirebaseFunctionsException) {
                            FirebaseFunctionsException ffe = (FirebaseFunctionsException) e;
                            code = ffe.getCode().name();
                            if (ffe.getMessage() != null && !ffe.getMessage().trim().isEmpty()) {
                                msg = ffe.getMessage();
                            }
                        }
                        Log.w(TAG, functionName + " failed [" + code + "]: " + msg);
                        callback.onError(msg, code);
                    });
        } catch (Throwable t) {
            Log.w(TAG, "FirebaseFunctions unavailable for " + functionName, t);
            callback.onError(
                    t.getMessage() != null ? t.getMessage() : "FirebaseFunctions unavailable",
                    "unavailable"
            );
        }
    }

    @NonNull
    private static String str(@Nullable Object val) {
        return val == null ? "" : String.valueOf(val).trim();
    }
}
