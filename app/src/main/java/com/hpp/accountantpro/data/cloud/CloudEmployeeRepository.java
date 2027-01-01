package com.hpp.accountantpro.data.cloud;
import com.hpp.accountantpro.utils.AppExecutors;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.Source;
import com.google.firebase.firestore.WriteBatch;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.models.ActiveDeviceInfo;
import com.hpp.accountantpro.utils.DeviceInfoHelper;
import com.hpp.accountantpro.utils.EmployeeAuthHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.RoleManager;
import com.hpp.accountantpro.utils.SecurityHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import com.hpp.accountantpro.utils.EmployeeCodeHelper;
/**
 * مستودع إدارة ومصادقة الموظفين السحابي بدون Firebase Auth:
 * - يُضاف الموظف كمستند عضو تحت companies/{companyId}/members/{memberId}
 * - يُفهرس بالبريد والهاتف في employee_login_index/{em_hash|ph_hash} للفحص عبر جميع الشركات
 * - يطبّق قيد max_devices (الافتراضي 1) عند الدخول ويفتح شيت إزالة الجهاز عند الامتلاء
 */
public class CloudEmployeeRepository {

    private static final String TAG = "CloudEmployeeRepo";
    private static final String COL_COMPANIES = "companies";
    private static final String COL_MEMBERS = "members";
    private static final String COL_EMP_INDEX = "employee_login_index";
    private static final long CLOUD_TIMEOUT_MS = 8000L;

    public static final int SAVE_OK = 0;
    public static final int SAVE_CONFLICT_EMAIL = 1;
    public static final int SAVE_CONFLICT_PHONE = 2;
    public static final int SAVE_SKIPPED_OFFLINE_OR_GUEST = 3;
    public static final int SAVE_ERROR = 4;
    public static final int SAVE_CONFLICT_CODE = 5;

    public interface SaveEmployeeCallback {
        void onResult(int statusCode, @Nullable String errorMessage);
    }

    public interface EmployeeLoginCallback {
        void onSuccess(@NonNull User employee, @NonNull String companyId, int maxDevices);
        void onRemovalRequested();
        void onDeviceLimitReached(int maxDevices,
                                  @NonNull List<ActiveDeviceInfo> activeDevices,
                                  @NonNull String targetDocPath);
        void onAccountDisabled();
        void onInvalidCredentials();
        void onNotFoundInCloud();
        void onNetworkError(@Nullable String errorMessage);
        void onCloudError(@NonNull String stage);
    }

    /**
     * حفظ/تحديث الموظف في Firestore + التحقق من تفرد البريد والهاتف عبر كل الشركات.
     */
    public static void saveEmployeeToCloud(@NonNull Context context,
                                           @NonNull User employee,
                                           @Nullable String oldEmail,
                                           @Nullable String oldPhone,
                                           boolean isEditMode,
                                           @NonNull SaveEmployeeCallback callback) {
        saveWithCode(context.getApplicationContext(), employee, oldEmail, oldPhone, isEditMode, callback, 0);
    }

    private static void saveWithCode(Context appCtx, User employee, String oldEmail, String oldPhone,
                                     boolean isEditMode, SaveEmployeeCallback callback, int attempt) {
        if (attempt > 0 || !EmployeeCodeHelper.isAssignable(employee.employeeCode)) {
            var dao = AppDatabase.getDatabase(appCtx).userDao();
            int i = attempt;
            while (true) {
                if (i >= 64) {
                    callback.onResult(SAVE_CONFLICT_CODE, null);
                    return;
                }
                String candidate = EmployeeCodeHelper.candidate(employee.id, i++);
                if (EmployeeCodeHelper.isAssignable(candidate)
                        && dao.countByEmployeeCodeExcludingId(candidate, employee.id) == 0) {
                    employee.employeeCode = candidate;
                    attempt = i - 1;
                    break;
                }
            }
        }
        final int next = attempt + 1;
        PrefsManager prefs = PrefsManager.getInstance(appCtx);
        String authType = prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
        String companyId = prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");

        if ("GUEST".equals(authType) || companyId.trim().isEmpty()) {
            callback.onResult(SAVE_SKIPPED_OFFLINE_OR_GUEST, null);
            return;
        }

        try {
            if (FirebaseAuth.getInstance().getCurrentUser() == null) {
                callback.onResult(SAVE_SKIPPED_OFFLINE_OR_GUEST, null);
                return;
            }
        } catch (Throwable t) {
            callback.onResult(SAVE_ERROR, t.getMessage());
            return;
        }

        final String normEmail = EmployeeAuthHelper.normalizeEmail(employee.email);
        final String normPhone = EmployeeAuthHelper.normalizePhone(employee.phone);
        final String emailKey = EmployeeAuthHelper.buildEmailLookupKey(normEmail);
        final String phoneKey = EmployeeAuthHelper.buildPhoneLookupKey(normPhone);
        final String oldEmailKey = EmployeeAuthHelper.buildEmailLookupKey(oldEmail);
        final String oldPhoneKey = EmployeeAuthHelper.buildPhoneLookupKey(oldPhone);

        if (emailKey.isEmpty() && phoneKey.isEmpty()) {
            callback.onResult(SAVE_ERROR, "Email or phone required");
            return;
        }

        final String normalizedEmpCode = EmployeeCodeHelper.sanitizeOrDefault(employee.employeeCode, "EMP");
        final String branchId = DeviceInfoHelper.getOrCreateDefaultBranchId(appCtx);
        final Map<String, Object> memberData = buildMemberDocumentMap(employee, normEmail, normPhone, branchId, isEditMode);
        // إزالة FieldValue.serverTimestamp() لأنها غير قابلة للتسلسل في HTTPS Callable payload (تُضاف على الخادم)
        if(employee.memberRequest!=null){
            if(!companyId.equals(employee.memberCompany)){callback.onResult(SAVE_ERROR,null);return;}
            memberData.put("memberRequestId",employee.memberRequest);
        }
        memberData.remove("updatedAt");
        memberData.remove("serverUpdatedAt");
        memberData.remove("createdAt");

        CloudFunctionsClient.saveEmployeeViaFunction(
                companyId,
                employee.id,
                memberData,
                emailKey,
                phoneKey,
                oldEmailKey,
                oldPhoneKey,
                normalizedEmpCode,
                employee.passwordHash,
                branchId,
                isEditMode,
                new CloudFunctionsClient.Callback<Map<String, Object>>() {
                    @Override
                    public void onSuccess(@NonNull Map<String, Object> res) {
                        String status = res.get("status") != null ? String.valueOf(res.get("status")) : "OK";
                        if ("CONFLICT_EMAIL".equals(status)) {
                            callback.onResult(SAVE_CONFLICT_EMAIL, null);
                        } else if ("CONFLICT_PHONE".equals(status)) {
                            callback.onResult(SAVE_CONFLICT_PHONE, null);
                        } else if ("CONFLICT_CODE".equals(status)) {
                            if (next < 64) {
                                AppExecutors.get().io().execute(() -> saveWithCode(appCtx, employee, oldEmail,
                                        oldPhone, isEditMode, callback, next));
                            } else callback.onResult(SAVE_CONFLICT_CODE, null);
                        } else if ("OK".equals(status) || Boolean.TRUE.equals(res.get("ok"))) {
                            callback.onResult(SAVE_OK, null);
                        } else {
                            callback.onResult(SAVE_ERROR, status);
                        }
                    }

                    @Override
                    public void onError(@NonNull String errorMessage, @Nullable String errorCode) {
                        callback.onResult(SAVE_ERROR, errorMessage);
                    }
                }
        );
    }

    private static boolean isOwnedByAnotherMember(@Nullable DocumentSnapshot snap,
                                                  @NonNull String companyId,
                                                  @NonNull String memberId) {
        if (snap == null || !snap.exists()) return false;
        String docComp = snap.getString("companyId");
        String docMember = snap.getString("memberId");
        return !(companyId.equals(docComp) && memberId.equals(docMember));
    }

    private static Map<String, Object> buildLookupIndexMap(@NonNull String companyId,
                                                           @NonNull User employee,
                                                           @NonNull String identifierType) {
        Map<String, Object> m = new HashMap<>();
        m.put("companyId", companyId);
        m.put("memberId", employee.id);
        m.put("identifierType", identifierType);
        m.put("passwordHash", employee.passwordHash != null ? employee.passwordHash : "");
        m.put("isActive", employee.isActive);
        m.put("serverUpdatedAt", FieldValue.serverTimestamp());
        return m;
    }

    static Map<String,Object> permissions(User u){
        Map<String, Object> perms = new HashMap<>();
        perms.put("canOpenPOS", u.canOpenPOS);
        perms.put("canApplyDiscount", u.canApplyDiscount);
        perms.put("canChangePrice", u.canChangePrice);
        perms.put("canDeleteItem", u.canDeleteItem);
        perms.put("canDoReturn", u.canDoReturn);
        perms.put("canViewMySales", u.canViewMySales);
        perms.put("canViewOthersSales", u.canViewOthersSales);
        perms.put("canAccessPurchases", u.canAccessPurchases);
        perms.put("canAddPurchaseInvoice", u.canAddPurchaseInvoice);
        perms.put("canDoPurchaseReturn", u.canDoPurchaseReturn);
        perms.put("canViewCostPrice", u.canViewCostPrice);
        perms.put("canAccessInventory", u.canAccessInventory);
        perms.put("canEditStock", u.canEditStock);
        perms.put("canViewCapital", u.canViewCapital);
        perms.put("canViewReports", u.canViewReports);
        perms.put("canAddExpense", u.canAddExpense);
        perms.put("canCreateReceipt", u.canCreateReceipt);
        perms.put("canCreatePayment", u.canCreatePayment);
        perms.put("canTransferBoxes", u.canTransferBoxes);
        perms.put("canCloseShift", u.canCloseShift);
        perms.put("requireShiftOpening", u.requireShiftOpening);
        perms.put("useTransitAccountOnShiftClose", u.useTransitAccountOnShiftClose);
        perms.put("canManageAccounts", u.canManageAccounts);
        perms.put("canManageJournals", u.canManageJournals);
        perms.put("canExportReports", u.canExportReports);
        perms.put("canManageUsers", u.canManageUsers);
        perms.put("canAccessSettings", u.canAccessSettings);
        perms.put("canManageBackup", u.canManageBackup);

        return perms;
    }

    private static Map<String, Object> buildMemberDocumentMap(@NonNull User u,
                                                              @NonNull String normEmail,
                                                              @NonNull String normPhone,
                                                              @NonNull String defaultBranchId,
                                                              boolean isEditMode) {
        Map<String,Object> perms=permissions(u);
        Map<String, Object> data = new HashMap<>();
        data.put("uid", u.id);
        data.put("memberId", u.id);
        data.put("name", u.fullName != null ? u.fullName : "");
        data.put("email", normEmail);
        data.put("phone", normPhone);
        data.put("passwordHash", u.passwordHash != null ? u.passwordHash : "");
        data.put("role", EmployeeAuthHelper.mapRoleCodeToCloudRole(u.roleCode, false));
        data.put("roleCode", u.roleCode != null ? u.roleCode : RoleManager.ROLE_CASHIER);
        data.put("employeeCode", EmployeeCodeHelper.sanitizeOrDefault(u.employeeCode, "EMP"));
        data.put("roleTitle", u.roleTitle != null ? u.roleTitle : "");
        data.put("jobDescription", u.jobDescription != null ? u.jobDescription : "");
        data.put("employeeId", u.employeeId != null ? u.employeeId : "");
        data.put("defaultBoxId", u.defaultBoxId != null ? u.defaultBoxId : "");
        data.put("defaultStoreId", u.defaultStoreId != null ? u.defaultStoreId : "");
        data.put("maxDiscountPercent", u.maxDiscountPercent);
        data.put("isActive", u.isActive);
        data.put("permissions", perms);
        if (u.notificationPrefs != null) data.put("notificationPrefs",u.notificationPrefs);
        data.put("updatedAt", FieldValue.serverTimestamp());
        data.put("serverUpdatedAt", FieldValue.serverTimestamp());

        // عند الإنشاء فقط نعيّن max_devices = 1 والفروع الافتراضية حتى لا نمسح تعديلات الإدارة
        if (!isEditMode) {
            data.put("branchIds", Collections.singletonList(defaultBranchId));
            data.put("max_devices", 1);
            data.put("createdAt", FieldValue.serverTimestamp());
        }
        return data;
    }

    /**
     * مصادقة الموظف عبر البريد الإلكتروني أو رقم الهاتف + كلمة المرور عبر جميع الشركات في Firestore،
     * مع فرض قيد max_devices واستيراد بيانات المنشأة والصلاحيات تلقائياً.
     */
    public static void authenticateEmployee(@NonNull Context context,
                                            @NonNull String rawIdentifier,
                                            @NonNull String rawPassword,
                                            String requestRemoval,
                                            @NonNull EmployeeLoginCallback callback) {
        final Context appCtx = context.getApplicationContext();
        final String lookupKey = EmployeeAuthHelper.buildLookupKeyForInput(rawIdentifier);
        if (lookupKey.length() < 10) {
            callback.onInvalidCredentials();
            return;
        }
        final String passwordHash = SecurityHelper.hashPassword(rawPassword);
        final String currentDeviceId = DeviceInfoHelper.getOrCreateDeviceId(appCtx);
        final Map<String, Object> deviceMap = CloudAuthRepository.buildEnrichedDeviceMap(appCtx);
        if (requestRemoval != null) deviceMap.put("requestRemoval",requestRemoval);

        final AtomicBoolean done = new AtomicBoolean(false);
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final Runnable timeout = () -> {
            if (done.compareAndSet(false, true)) {
                callback.onNetworkError("Timeout");
            }
        };
        mainHandler.postDelayed(timeout, CLOUD_TIMEOUT_MS + 4000L);

        CloudFunctionsClient.authenticateEmployeeViaFunction(
                lookupKey,
                rawPassword,
                currentDeviceId,
                deviceMap,
                new CloudFunctionsClient.Callback<Map<String, Object>>() {
                    @Override
                    public void onSuccess(@NonNull Map<String, Object> res) {
                        if (done.get()) return;
                        String status = res.get("status") != null ? String.valueOf(res.get("status")) : "INVALID";

                        if ("NOT_FOUND".equals(status)) {
                            mainHandler.removeCallbacks(timeout);
                            if (done.compareAndSet(false, true)) callback.onNotFoundInCloud();
                            return;
                        }
                        if ("DISABLED".equals(status)) {
                            mainHandler.removeCallbacks(timeout);
                            if (done.compareAndSet(false, true)) callback.onAccountDisabled();
                            return;
                        }
                        if ("REQUESTED".equals(status)) {
                            mainHandler.removeCallbacks(timeout);
                            if(done.compareAndSet(false,true)) callback.onRemovalRequested();
                            return;
                        }
                        if ("LIMIT".equals(status)) {
                            int maxDev = res.get("maxDevices") instanceof Number
                                    ? ((Number) res.get("maxDevices")).intValue() : 1;
                            String targetDocPath = res.get("targetDocPath") != null
                                    ? String.valueOf(res.get("targetDocPath")) : "";
                            List<ActiveDeviceInfo> activeDev = new ArrayList<>();
                            Object rawList = res.get("activeDevices");
                            if (rawList instanceof List) {
                                for (Object item : (List<?>) rawList) {
                                    if (item instanceof Map) {
                                        Map<?, ?> dm = (Map<?, ?>) item;
                                        String dId = dm.get("deviceId") != null ? String.valueOf(dm.get("deviceId")) : "";
                                        String dName = dm.get("deviceName") != null ? String.valueOf(dm.get("deviceName")) : "Device";
                                        String dPlat = dm.get("platform") != null ? String.valueOf(dm.get("platform")) : "android";
                                        if (!dId.isEmpty()) {
                                            activeDev.add(new ActiveDeviceInfo(dId, dName, "", dPlat, 0L));
                                        }
                                    }
                                }
                            }
                            mainHandler.removeCallbacks(timeout);
                            if (done.compareAndSet(false, true)) {
                                callback.onDeviceLimitReached(maxDev, activeDev, targetDocPath);
                            }
                            return;
                        }
                        if (!"OK".equals(status)) {
                            mainHandler.removeCallbacks(timeout);
                            if (done.compareAndSet(false, true)) callback.onInvalidCredentials();
                            return;
                        }

                        final String companyId = res.get("companyId") != null ? String.valueOf(res.get("companyId")) : "";
                        final String memberId = res.get("memberId") != null ? String.valueOf(res.get("memberId")) : "";
                        final String customToken = res.get("customToken") != null ? String.valueOf(res.get("customToken")) : "";
                        final int maxDevices = res.get("maxDevices") instanceof Number
                                ? ((Number) res.get("maxDevices")).intValue() : 1;

                        if (companyId.isEmpty() || memberId.isEmpty() || customToken.isEmpty()) {
                            mainHandler.removeCallbacks(timeout);
                            if (done.compareAndSet(false, true)) callback.onInvalidCredentials();
                            return;
                        }

                        @SuppressWarnings("unchecked")
                        Map<String, Object> memberData = res.get("memberData") instanceof Map
                                ? (Map<String, Object>) res.get("memberData") : Collections.emptyMap();
                        final User employee = mapMemberMapToUser(memberData, memberId, maxDevices);
                        employee.passwordHash = passwordHash;

                        FirebaseAuth.getInstance().signInWithCustomToken(customToken)
                                .addOnSuccessListener(authResult -> AppExecutors.get().io().execute(() -> {
                                    try {
                                        AppDatabase.getDatabase(appCtx).userDao().mergeMember(employee);
                                    } catch (Throwable ignored) {}
                                    mainHandler.post(() -> {
                                        if (done.get()) return;
                                        PrefsManager prefs = PrefsManager.getInstance(appCtx);
                                        prefs.saveInt(PrefsManager.KEY_MAX_DEVICES, maxDevices);
                                        prefs.saveString(PrefsManager.KEY_ACTIVE_COMPANY_ID, companyId);
                                        prefs.saveString(PrefsManager.KEY_ACTIVE_MEMBER_ID, memberId);
                                        prefs.saveString(PrefsManager.KEY_AUTH_TYPE, "EMPLOYEE");
                                        CloudAuthRepository.restoreCompanyProfileFromCloud(
                                                appCtx, FirebaseFirestore.getInstance(), companyId, () -> {
                                                    mainHandler.removeCallbacks(timeout);
                                                    if (done.compareAndSet(false, true)) {
                                                        callback.onSuccess(employee, companyId, maxDevices);
                                                    }
                                                });
                                    });
                                }))
                                .addOnFailureListener(e -> {
                                    if (done.get()) return;
                                    mainHandler.removeCallbacks(timeout);
                                    if (done.compareAndSet(false, true)) {
                                        if (e instanceof com.google.firebase.FirebaseNetworkException) {
                                            callback.onNetworkError(null);
                                        } else {
                                            String code = e instanceof com.google.firebase.auth.FirebaseAuthException
                                                    ? ((com.google.firebase.auth.FirebaseAuthException) e).getErrorCode()
                                                    : e.getClass().getSimpleName();
                                            callback.onCloudError("AUTH/" + code);
                                        }
                                    }
                                });
                    }

                    @Override
                    public void onError(@NonNull String errorMessage, @Nullable String errorCode) {
                        if (done.get()) return;
                        mainHandler.removeCallbacks(timeout);
                        if (done.compareAndSet(false, true)) {
                            if ("UNAVAILABLE".equals(errorCode) || "DEADLINE_EXCEEDED".equals(errorCode)) {
                                callback.onNetworkError(null);
                            } else {
                                String reason = "SIGNBLOB_DENIED".equals(errorMessage)
                                        || "SIGNING_API_DISABLED".equals(errorMessage)
                                        || "TOKEN_SIGNING".equals(errorMessage)
                                        ? errorMessage : (errorCode == null ? "UNKNOWN" : errorCode);
                                callback.onCloudError("FUNCTION/" + reason);
                            }
                        }
                    }
                }
        );
    }

    @NonNull
    private static User mapMemberMapToUser(@NonNull Map<String, Object> doc,
                                           @NonNull String memberId,
                                           int maxDevices) {
        User u = new User();
        u.id = memberId;
        String email = doc.get("email") != null ? String.valueOf(doc.get("email")) : null;
        String phone = doc.get("phone") != null ? String.valueOf(doc.get("phone")) : null;
        String name = doc.get("name") != null ? String.valueOf(doc.get("name")) : null;

        u.fullName = (name != null && !name.trim().isEmpty()) ? name.trim() : (email != null ? email : memberId);
        u.email = email != null ? email.trim() : null;
        u.phone = phone != null ? phone.trim() : null;
        u.username = (u.email != null && !u.email.isEmpty()) ? u.email : (u.phone != null ? u.phone : memberId);
        u.passwordHash = doc.get("passwordHash") != null ? String.valueOf(doc.get("passwordHash")) : null;
        u.roleCode = doc.get("roleCode") != null ? String.valueOf(doc.get("roleCode")) : null;
        u.employeeCode = EmployeeCodeHelper.sanitizeOrDefault(
                doc.get("employeeCode") != null ? String.valueOf(doc.get("employeeCode")) : null, "EMP");
        u.roleTitle = doc.get("roleTitle") != null ? String.valueOf(doc.get("roleTitle")) : null;
        String jd = doc.get("jobDescription") != null ? String.valueOf(doc.get("jobDescription")) : null;
        if (doc.get("employeeAccountId") instanceof String)
            u.employeeAccountId=(String)doc.get("employeeAccountId");
        String eid = doc.get("employeeId") != null ? String.valueOf(doc.get("employeeId")) : null;
        u.jobDescription = (jd != null && !jd.trim().isEmpty()) ? jd.trim() : null;
        u.employeeId = (eid != null && !eid.trim().isEmpty()) ? eid.trim() : null;
        String defBox = doc.get("defaultBoxId") != null ? String.valueOf(doc.get("defaultBoxId")) : null;
        String defStore = doc.get("defaultStoreId") != null ? String.valueOf(doc.get("defaultStoreId")) : null;
        u.defaultBoxId = (defBox != null && !defBox.trim().isEmpty()) ? defBox.trim() : null;
        u.defaultStoreId = (defStore != null && !defStore.trim().isEmpty()) ? defStore.trim() : null;
        u.maxDiscountPercent = doc.get("maxDiscountPercent") instanceof Number
                ? ((Number) doc.get("maxDiscountPercent")).doubleValue() : 0.0;
        u.isActive = !Boolean.FALSE.equals(doc.get("isActive"));
        u.isSuperAdmin = false;
        u.isDeleted = false;
        u.maxDevices = Math.max(1, maxDevices);
        u.updatedAt = System.currentTimeMillis();

        Object permsObj = doc.get("permissions");
        if (permsObj instanceof Map) {
            Map<?, ?> p = (Map<?, ?>) permsObj;
            u.canOpenPOS = boolFlag(p, "canOpenPOS");
            u.canApplyDiscount = boolFlag(p, "canApplyDiscount");
            u.canChangePrice = boolFlag(p, "canChangePrice");
            u.canDeleteItem = boolFlag(p, "canDeleteItem");
            u.canDoReturn = boolFlag(p, "canDoReturn");
            u.canViewMySales = boolFlag(p, "canViewMySales");
            u.canViewOthersSales = boolFlag(p, "canViewOthersSales");
            u.canAccessPurchases = boolFlag(p, "canAccessPurchases");
            u.canAddPurchaseInvoice = boolFlag(p, "canAddPurchaseInvoice");
            u.canDoPurchaseReturn = boolFlag(p, "canDoPurchaseReturn");
            u.canViewCostPrice = boolFlag(p, "canViewCostPrice");
            u.canAccessInventory = boolFlag(p, "canAccessInventory");
            u.canEditStock = boolFlag(p, "canEditStock");
            u.canViewCapital = boolFlag(p, "canViewCapital");
            u.canViewReports = boolFlag(p, "canViewReports");
            u.canAddExpense = boolFlag(p, "canAddExpense");
            u.canCreateReceipt = boolFlag(p, "canCreateReceipt");
            u.canCreatePayment = boolFlag(p, "canCreatePayment");
            u.canTransferBoxes = boolFlag(p, "canTransferBoxes");
            u.canCloseShift = boolFlag(p, "canCloseShift");
            u.requireShiftOpening = boolFlag(p, "requireShiftOpening");
            u.useTransitAccountOnShiftClose = boolFlag(p, "useTransitAccountOnShiftClose");
            u.canManageAccounts = boolFlag(p, "canManageAccounts");
            u.canManageJournals = boolFlag(p, "canManageJournals");
            u.canExportReports = boolFlag(p, "canExportReports");
            u.canManageUsers = boolFlag(p, "canManageUsers");
            u.canAccessSettings = boolFlag(p, "canAccessSettings");
            u.canManageBackup = boolFlag(p, "canManageBackup");
        }
        Object bells=doc.get("notificationPrefs");
        if(bells instanceof Map)u.memberBells=new com.google.gson.Gson().toJson(new java.util.TreeMap<>((Map<?,?>)bells));
        return u;
    }

    @NonNull
    public static User mapMemberDocToUser(@NonNull DocumentSnapshot doc,
                                          @NonNull String memberId,
                                          int maxDevices) {
        User u = new User();
        u.id = memberId;
        String email = doc.getString("email");
        String phone = doc.getString("phone");
        String name = doc.getString("name");

        u.fullName = (name != null && !name.trim().isEmpty()) ? name.trim() : (email != null ? email : memberId);
        u.email = email != null ? email.trim() : null;
        u.phone = phone != null ? phone.trim() : null;
        u.username = (u.email != null && !u.email.isEmpty()) ? u.email : (u.phone != null ? u.phone : memberId);
        u.passwordHash = doc.getString("passwordHash");
        u.roleCode = doc.getString("roleCode");
        u.employeeCode = EmployeeCodeHelper.sanitizeOrDefault(doc.getString("employeeCode"), "EMP");
        u.roleTitle = doc.getString("roleTitle");
        String jd = doc.getString("jobDescription");
        u.employeeAccountId=doc.getString("employeeAccountId");
        String eid = doc.getString("employeeId");
        u.jobDescription = (jd != null && !jd.trim().isEmpty()) ? jd.trim() : null;
        u.employeeId = (eid != null && !eid.trim().isEmpty()) ? eid.trim() : null;
        String defBox = doc.getString("defaultBoxId");
        String defStore = doc.getString("defaultStoreId");
        u.defaultBoxId = (defBox != null && !defBox.trim().isEmpty()) ? defBox.trim() : null;
        u.defaultStoreId = (defStore != null && !defStore.trim().isEmpty()) ? defStore.trim() : null;
        Double maxDisc = doc.getDouble("maxDiscountPercent");
        u.maxDiscountPercent = maxDisc != null ? maxDisc : 0.0;
        u.isActive = !Boolean.FALSE.equals(doc.getBoolean("isActive"));
        u.isSuperAdmin = false;
        u.isDeleted = false;
        u.maxDevices = Math.max(1, maxDevices);
        u.updatedAt = System.currentTimeMillis();

        Object permsObj = doc.get("permissions");
        if (permsObj instanceof Map) {
            Map<?, ?> p = (Map<?, ?>) permsObj;
            u.canOpenPOS = boolFlag(p, "canOpenPOS");
            u.canApplyDiscount = boolFlag(p, "canApplyDiscount");
            u.canChangePrice = boolFlag(p, "canChangePrice");
            u.canDeleteItem = boolFlag(p, "canDeleteItem");
            u.canDoReturn = boolFlag(p, "canDoReturn");
            u.canViewMySales = boolFlag(p, "canViewMySales");
            u.canViewOthersSales = boolFlag(p, "canViewOthersSales");
            u.canAccessPurchases = boolFlag(p, "canAccessPurchases");
            u.canAddPurchaseInvoice = boolFlag(p, "canAddPurchaseInvoice");
            u.canDoPurchaseReturn = boolFlag(p, "canDoPurchaseReturn");
            u.canViewCostPrice = boolFlag(p, "canViewCostPrice");
            u.canAccessInventory = boolFlag(p, "canAccessInventory");
            u.canEditStock = boolFlag(p, "canEditStock");
            u.canViewCapital = boolFlag(p, "canViewCapital");
            u.canViewReports = boolFlag(p, "canViewReports");
            u.canAddExpense = boolFlag(p, "canAddExpense");
            u.canCreateReceipt = boolFlag(p, "canCreateReceipt");
            u.canCreatePayment = boolFlag(p, "canCreatePayment");
            u.canTransferBoxes = boolFlag(p, "canTransferBoxes");
            u.canCloseShift = boolFlag(p, "canCloseShift");
            u.requireShiftOpening = boolFlag(p, "requireShiftOpening");
            u.useTransitAccountOnShiftClose = boolFlag(p, "useTransitAccountOnShiftClose");
            u.canManageAccounts = boolFlag(p, "canManageAccounts");
            u.canManageJournals = boolFlag(p, "canManageJournals");
            u.canExportReports = boolFlag(p, "canExportReports");
            u.canManageUsers = boolFlag(p, "canManageUsers");
            u.canAccessSettings = boolFlag(p, "canAccessSettings");
            u.canManageBackup = boolFlag(p, "canManageBackup");
        }
        Object bells=doc.get("notificationPrefs");
        if(bells instanceof Map)u.memberBells=new com.google.gson.Gson().toJson(new java.util.TreeMap<>((Map<?,?>)bells));
        return u;
    }

    private static boolean boolFlag(Map<?, ?> map, String key) {
        Object v = map.get(key);
        return Boolean.TRUE.equals(v);
    }
}
