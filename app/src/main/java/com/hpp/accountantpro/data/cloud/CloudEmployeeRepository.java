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
        void onDeviceLimitReached(int maxDevices,
                                  @NonNull List<ActiveDeviceInfo> activeDevices,
                                  @NonNull String targetDocPath);
        void onAccountDisabled();
        void onInvalidCredentials();
        void onNotFoundInCloud();
        void onNetworkError(@Nullable String errorMessage);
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
        Context appCtx = context.getApplicationContext();
        PrefsManager prefs = PrefsManager.getInstance(appCtx);
        String authType = prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
        String companyId = prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");

        if ("GUEST".equals(authType) || companyId.trim().isEmpty()) {
            callback.onResult(SAVE_SKIPPED_OFFLINE_OR_GUEST, null);
            return;
        }

        FirebaseFirestore db;
        try {
            if (FirebaseAuth.getInstance().getCurrentUser() == null) {
                callback.onResult(SAVE_SKIPPED_OFFLINE_OR_GUEST, null);
                return;
            }
            db = FirebaseFirestore.getInstance();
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

        final boolean hasEmail = !emailKey.isEmpty();
        final boolean hasPhone = !phoneKey.isEmpty();
        if (!hasEmail && !hasPhone) {
            callback.onResult(SAVE_ERROR, "Email or phone required");
            return;
        }

        final DocumentReference emailIdxRef = hasEmail ? db.collection(COL_EMP_INDEX).document(emailKey) : null;
        final DocumentReference phoneIdxRef = hasPhone ? db.collection(COL_EMP_INDEX).document(phoneKey) : null;

        final Task<DocumentSnapshot> tEmail = (emailIdxRef != null) ? emailIdxRef.get(Source.SERVER) : null;
        final Task<DocumentSnapshot> tPhone = (phoneIdxRef != null) ? phoneIdxRef.get(Source.SERVER) : null;

        String normalizedEmpCode = EmployeeCodeHelper.sanitizeOrDefault(employee.employeeCode, "EMP");
        DocumentReference codeRef = db.collection(COL_COMPANIES).document(companyId)
                .collection("employee_codes").document(normalizedEmpCode);
        final Task<DocumentSnapshot> tCode = codeRef.get(Source.SERVER);

        List<Task<DocumentSnapshot>> checks = new ArrayList<>();
        if (tEmail != null) checks.add(tEmail);
        if (tPhone != null) checks.add(tPhone);
        checks.add(tCode);

        Tasks.whenAllComplete(checks).addOnCompleteListener(allTask -> {
            if ((tEmail != null && !tEmail.isSuccessful())
                    || (tPhone != null && !tPhone.isSuccessful())
                    || !tCode.isSuccessful()) {
                Exception ex = (tEmail != null && !tEmail.isSuccessful()) ? tEmail.getException()
                        : ((tPhone != null && !tPhone.isSuccessful()) ? tPhone.getException() : tCode.getException());
                callback.onResult(SAVE_ERROR, ex != null ? ex.getMessage() : "Index/code lookup failed");
                return;
            }

            if (tEmail != null && isOwnedByAnotherMember(tEmail.getResult(), companyId, employee.id)) {
                callback.onResult(SAVE_CONFLICT_EMAIL, null);
                return;
            }

            if (tPhone != null && isOwnedByAnotherMember(tPhone.getResult(), companyId, employee.id)) {
                callback.onResult(SAVE_CONFLICT_PHONE, null);
                return;
            }

            DocumentSnapshot codeDoc = tCode.getResult();
            if (codeDoc != null && codeDoc.exists()) {
                String existingUid = codeDoc.getString("uid");
                if (existingUid != null && !existingUid.trim().isEmpty() && !existingUid.equals(employee.id)) {
                    callback.onResult(SAVE_CONFLICT_CODE, null);
                    return;
                }
            }

            String branchId = DeviceInfoHelper.getOrCreateDefaultBranchId(appCtx);
            WriteBatch batch = db.batch();

            DocumentReference memberRef = db.collection(COL_COMPANIES)
                    .document(companyId)
                    .collection(COL_MEMBERS)
                    .document(employee.id);

            Map<String, Object> memberData = buildMemberDocumentMap(employee, normEmail, normPhone, branchId, isEditMode);
            batch.set(memberRef, memberData, SetOptions.merge());

            if (hasEmail && emailIdxRef != null) {
                Map<String, Object> emailIdxData = buildLookupIndexMap(companyId, employee, "EMAIL");
                batch.set(emailIdxRef, emailIdxData, SetOptions.merge());
            }

            if (hasPhone && phoneIdxRef != null) {
                Map<String, Object> phoneIdxData = buildLookupIndexMap(companyId, employee, "PHONE");
                batch.set(phoneIdxRef, phoneIdxData, SetOptions.merge());
            }

            // حذف المفاتيح القديمة عند تعديل بريد أو هاتف الموظف
            if (isEditMode && !oldEmailKey.isEmpty() && !oldEmailKey.equals(emailKey)) {
                batch.delete(db.collection(COL_EMP_INDEX).document(oldEmailKey));
            }
            if (isEditMode && !oldPhoneKey.isEmpty() && !oldPhoneKey.equals(phoneKey)) {
                batch.delete(db.collection(COL_EMP_INDEX).document(oldPhoneKey));
            }

            batch.set(codeRef, java.util.Collections.singletonMap("uid", employee.id), SetOptions.merge());
            batch.commit()
                    .addOnSuccessListener(unused -> callback.onResult(SAVE_OK, null))
                    .addOnFailureListener(e -> {
                        Log.w(TAG, "Failed committing employee batch", e);
                        callback.onResult(SAVE_ERROR, e.getMessage());
                    });
        });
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

    private static Map<String, Object> buildMemberDocumentMap(@NonNull User u,
                                                              @NonNull String normEmail,
                                                              @NonNull String normPhone,
                                                              @NonNull String defaultBranchId,
                                                              boolean isEditMode) {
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
        perms.put("canManageAccounts", u.canManageAccounts);
        perms.put("canManageJournals", u.canManageJournals);
        perms.put("canExportReports", u.canExportReports);
        perms.put("canManageUsers", u.canManageUsers);
        perms.put("canAccessSettings", u.canAccessSettings);
        perms.put("canManageBackup", u.canManageBackup);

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
                                            @NonNull EmployeeLoginCallback callback) {
        final Context appCtx = context.getApplicationContext();
        final String lookupKey = EmployeeAuthHelper.buildLookupKeyForInput(rawIdentifier);
        if (lookupKey.length() < 10) {
            callback.onInvalidCredentials();
            return;
        }
        final String passwordHash = SecurityHelper.hashPassword(rawPassword);

        final FirebaseFirestore db;
        try {
            db = FirebaseFirestore.getInstance();
        } catch (Throwable t) {
            callback.onNetworkError(t.getMessage());
            return;
        }

        final AtomicBoolean done = new AtomicBoolean(false);
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final Runnable timeout = () -> {
            if (done.compareAndSet(false, true)) {
                callback.onNetworkError("Timeout");
            }
        };
        mainHandler.postDelayed(timeout, CLOUD_TIMEOUT_MS);

        db.collection(COL_EMP_INDEX).document(lookupKey).get(Source.SERVER)
                .addOnSuccessListener(idxSnap -> {
                    if (done.get()) return;
                    if (idxSnap == null || !idxSnap.exists()) {
                        mainHandler.removeCallbacks(timeout);
                        if (done.compareAndSet(false, true)) callback.onNotFoundInCloud();
                        return;
                    }

                    Boolean idxActive = idxSnap.getBoolean("isActive");
                    if (Boolean.FALSE.equals(idxActive)) {
                        mainHandler.removeCallbacks(timeout);
                        if (done.compareAndSet(false, true)) callback.onAccountDisabled();
                        return;
                    }

                    String idxHash = idxSnap.getString("passwordHash");
                    if (idxHash == null || !idxHash.equals(passwordHash)) {
                        mainHandler.removeCallbacks(timeout);
                        if (done.compareAndSet(false, true)) callback.onInvalidCredentials();
                        return;
                    }

                    final String companyId = idxSnap.getString("companyId");
                    final String memberId = idxSnap.getString("memberId");
                    if (companyId == null || companyId.trim().isEmpty() || memberId == null || memberId.trim().isEmpty()) {
                        mainHandler.removeCallbacks(timeout);
                        if (done.compareAndSet(false, true)) callback.onInvalidCredentials();
                        return;
                    }

                    final String memberDocPath = COL_COMPANIES + "/" + companyId + "/" + COL_MEMBERS + "/" + memberId;
                    final DocumentReference memberRef = db.document(memberDocPath);
                    final String currentDeviceId = DeviceInfoHelper.getOrCreateDeviceId(appCtx);
                    final Map<String, Object> deviceMap = CloudAuthRepository.buildEnrichedDeviceMap(appCtx);

                    db.runTransaction(transaction -> {
                        DocumentSnapshot mSnap = transaction.get(memberRef);
                        if (mSnap == null || !mSnap.exists()) {
                            return new Object[]{"INVALID"};
                        }
                        Boolean memberActive = mSnap.getBoolean("isActive");
                        if (Boolean.FALSE.equals(memberActive)) {
                            return new Object[]{"DISABLED"};
                        }
                        String memberHash = mSnap.getString("passwordHash");
                        if (memberHash == null || !memberHash.equals(passwordHash)) {
                            return new Object[]{"INVALID"};
                        }
                        int maxDev = CloudAuthRepository.extractMaxDevices(mSnap);
                        List<ActiveDeviceInfo> activeDev = CloudAuthRepository.extractActiveDevices(mSnap);
                        List<String> existingIds = new ArrayList<>();
                        for (ActiveDeviceInfo d : activeDev) {
                            existingIds.add(d.deviceId);
                        }
                        if (!ActiveDeviceInfo.isDeviceAllowed(maxDev, existingIds, currentDeviceId)) {
                            return new Object[]{"LIMIT", maxDev, activeDev};
                        }
                        transaction.update(
                                memberRef,
                                FieldPath.of("devices", currentDeviceId), deviceMap,
                                FieldPath.of("lastLoginAt"), FieldValue.serverTimestamp(),
                                FieldPath.of("updatedAt"), FieldValue.serverTimestamp(),
                                FieldPath.of("serverUpdatedAt"), FieldValue.serverTimestamp()
                        );
                        return new Object[]{"OK", mSnap, maxDev};
                    }).addOnSuccessListener(txRes -> {
                        if (done.get()) return;
                        String status = (txRes != null && txRes.length > 0 && txRes[0] instanceof String)
                                ? (String) txRes[0] : "INVALID";
                        if ("DISABLED".equals(status)) {
                            mainHandler.removeCallbacks(timeout);
                            if (done.compareAndSet(false, true)) callback.onAccountDisabled();
                            return;
                        }
                        if ("LIMIT".equals(status)) {
                            int maxDev = ((Number) txRes[1]).intValue();
                            @SuppressWarnings("unchecked")
                            List<ActiveDeviceInfo> activeDev = (List<ActiveDeviceInfo>) txRes[2];
                            mainHandler.removeCallbacks(timeout);
                            if (done.compareAndSet(false, true)) {
                                callback.onDeviceLimitReached(maxDev, activeDev, memberDocPath);
                            }
                            return;
                        }
                        if (!"OK".equals(status)) {
                            mainHandler.removeCallbacks(timeout);
                            if (done.compareAndSet(false, true)) callback.onInvalidCredentials();
                            return;
                        }

                        final DocumentSnapshot memberSnap = (DocumentSnapshot) txRes[1];
                        final int maxDevices = ((Number) txRes[2]).intValue();
                        final User employee = mapMemberDocToUser(memberSnap, memberId, maxDevices);

                        AppExecutors.get().io().execute(() -> {
                            try {
                                AppDatabase.getDatabase(appCtx).userDao().upsert(employee);
                            } catch (Throwable ignored) {}
                            mainHandler.post(() -> {
                                if (done.get()) return;
                                PrefsManager.getInstance(appCtx).saveInt(PrefsManager.KEY_MAX_DEVICES, maxDevices);
                                CloudAuthRepository.restoreCompanyProfileFromCloud(appCtx, db, companyId, () -> {
                                    mainHandler.removeCallbacks(timeout);
                                    if (done.compareAndSet(false, true)) {
                                        callback.onSuccess(employee, companyId, maxDevices);
                                    }
                                });
                            });
                        });
                    }).addOnFailureListener(e -> {
                        if (done.get()) return;
                        mainHandler.removeCallbacks(timeout);
                        if (done.compareAndSet(false, true)) callback.onNetworkError(e.getMessage());
                    });
                })
                .addOnFailureListener(e -> {
                    if (done.get()) return;
                    mainHandler.removeCallbacks(timeout);
                    if (done.compareAndSet(false, true)) callback.onNetworkError(e.getMessage());
                });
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
            u.canManageAccounts = boolFlag(p, "canManageAccounts");
            u.canManageJournals = boolFlag(p, "canManageJournals");
            u.canExportReports = boolFlag(p, "canExportReports");
            u.canManageUsers = boolFlag(p, "canManageUsers");
            u.canAccessSettings = boolFlag(p, "canAccessSettings");
            u.canManageBackup = boolFlag(p, "canManageBackup");
        }
        return u;
    }

    private static boolean boolFlag(Map<?, ?> map, String key) {
        Object v = map.get(key);
        return Boolean.TRUE.equals(v);
    }
}
