package com.hpp.accountantpro.data.cloud;
import com.hpp.accountantpro.utils.AppExecutors;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.CurrencyDao;
import com.hpp.accountantpro.data.entities.Currency;
import com.hpp.accountantpro.data.models.ActiveDeviceInfo;
import com.hpp.accountantpro.utils.CountryCurrencyResolver;
import com.hpp.accountantpro.utils.DeviceInfoHelper;
import com.hpp.accountantpro.utils.PrefsManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import com.hpp.accountantpro.utils.EmployeeCodeHelper;
/**
 * مستودع المصادقة والتهيئة والاستعادة السحابية عبر Cloud Firestore وفق المخطط الهرمي المعتمد:
 *
 * 1) `users/{uid}` (للحسابات المسجّلة: Google / Email):
 *    - خريطة أجهزة واحدة فقط: `devices.{deviceId}` (بدون أي خريطة `device` مكررة).
 *    - مستخدم جديد (أول مرة أو لم يُكمل تهيئة منشأته): يُوسم بـ `KEY_PENDING_NEW_USER = true`
 *      ويُوجّه للموقع ← معالج التهيئة ← الجولة التعريفية، ثم يُرفع ملف المنشأة كاملاً بدفعة ذرّية واحدة (`WriteBatch`).
 *    - مستخدم قديم (يمتلك `activeCompanyId` في Firestore): يتم استيراد بيانات الشركة والعملات
 *      محلياً وتخطي الموقع ومعالج التهيئة والجولة التعريفية مباشرة إلى الرئيسية.
 *
 * 2) `guests/{guestUid}` (للضيف):
 *    - معرّف فريد محلي `guestUid` ومستند وحيد فقط يحتوي خريطة `device` واحدة بدون أي مجموعات أخرى.
 */
public class CloudAuthRepository {

    private static final String TAG = "CloudAuthRepository";
    private static final String COLLECTION_USERS = "users";
    private static final String COLLECTION_GUESTS = "guests";
    private static final String COLLECTION_COMPANIES = "companies";
    private static final long CLOUD_TIMEOUT_MS = 7000L;

    public interface UserSyncCallback {
        void onComplete(boolean isNewAccount, boolean syncedWithCloud);

        default void onDeviceLimitReached(int maxDevices,
                                          @NonNull List<ActiveDeviceInfo> activeDevices,
                                          @NonNull String targetDocPath,
                                          boolean isMemberDoc) {}

        default void onAccountDisabled() {}
    }

    public interface DeviceActionCallback {
        void onResult(boolean success, @Nullable String errorMessage);
    }

    /**
     * يفحص حالة المستخدم المسجل في `users/{uid}`:
     * - إن كان جديداً: ينشئ وثيقته الأولية (مع خريطة `devices` واحدة فقط) ويعيد `isNewAccount = true`.
     * - إن كان قديماً وله شركة: يحدّث آخر ظهور و`devices.{deviceId}` ويستورد بيانات شركته وعملاته محلياً
     *   ويعيد `isNewAccount = false` لتخطي الموقع والتهيئة والجولة.
     */
    public static void syncRegisteredUser(
            @NonNull Context context,
            @Nullable FirebaseUser firebaseUser,
            @NonNull String fullName,
            @NonNull String email,
            @NonNull String authProvider,
            boolean hintIsNewUser,
            @NonNull UserSyncCallback callback
    ) {
        final Context appCtx = context.getApplicationContext();
        final PrefsManager prefs = PrefsManager.getInstance(appCtx);
        final boolean localOnboardingDone = prefs.getBoolean(PrefsManager.KEY_ONBOARDING_DONE, false);

        if (firebaseUser == null) {
            callback.onComplete(hintIsNewUser || !localOnboardingDone, false);
            return;
        }

        final String uid = firebaseUser.getUid();
        prefs.saveString(PrefsManager.KEY_CLOUD_UID, uid);

        final FirebaseFirestore db;
        try {
            db = FirebaseFirestore.getInstance();
        } catch (Throwable t) {
            Log.w(TAG, "Firestore unavailable, proceeding offline", t);
            callback.onComplete(hintIsNewUser || !localOnboardingDone, false);
            return;
        }

        final AtomicBoolean dispatched = new AtomicBoolean(false);
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        final Runnable timeoutFallback = () -> {
            if (dispatched.compareAndSet(false, true)) {
                Log.w(TAG, "Firestore user lookup timed out; continuing safely");
                callback.onComplete(hintIsNewUser || !localOnboardingDone, false);
            }
        };
        mainHandler.postDelayed(timeoutFallback, CLOUD_TIMEOUT_MS);

        final DocumentReference userRef = db.collection(COLLECTION_USERS).document(uid);
        final String deviceId = DeviceInfoHelper.getOrCreateDeviceId(appCtx);
        final Map<String, Object> deviceMap = buildEnrichedDeviceMap(appCtx);
        final String appVersion = DeviceInfoHelper.getAppVersionName(appCtx);

        userRef.get()
                .addOnSuccessListener(snapshot -> {
                    if (dispatched.get()) return;
                    boolean docExists = (snapshot != null && snapshot.exists());

                    if (docExists) {
                        Boolean activeFlag = snapshot.getBoolean("isActive");
                        if (Boolean.FALSE.equals(activeFlag)) {
                            mainHandler.removeCallbacks(timeoutFallback);
                            if (dispatched.compareAndSet(false, true)) {
                                callback.onAccountDisabled();
                            }
                            return;
                        }

                        int maxDevices = extractMaxDevices(snapshot);
                        prefs.saveInt(PrefsManager.KEY_MAX_DEVICES, maxDevices);
                        List<ActiveDeviceInfo> activeDevices = extractActiveDevices(snapshot);
                        List<String> existingIds = new ArrayList<>();
                        for (ActiveDeviceInfo d : activeDevices) {
                            existingIds.add(d.deviceId);
                        }

                        if (!ActiveDeviceInfo.isDeviceAllowed(maxDevices, existingIds, deviceId)) {
                            mainHandler.removeCallbacks(timeoutFallback);
                            if (dispatched.compareAndSet(false, true)) {
                                callback.onDeviceLimitReached(maxDevices, activeDevices, COLLECTION_USERS + "/" + uid, false);
                            }
                            return;
                        }
                    } else {
                        prefs.saveInt(PrefsManager.KEY_MAX_DEVICES, 1);
                    }

                    String existingCompanyId = docExists ? snapshot.getString("activeCompanyId") : null;
                    boolean hasCompletedSetup = docExists && existingCompanyId != null && !existingCompanyId.trim().isEmpty();
                    boolean isNewAccount = !hasCompletedSetup;

                    // خريطة واحدة فقط: devices.{deviceId}
                    Map<String, Object> devicesMap = new HashMap<>();
                    devicesMap.put(deviceId, deviceMap);

                    Map<String, Object> payload = new HashMap<>();
                    payload.put("uid", uid);
                    payload.put("fullName", fullName);
                    payload.put("email", email);
                    payload.put("authProvider", authProvider);
                    payload.put("appVersion", appVersion);
                    payload.put("isActive", true);
                    payload.put("lastLoginAt", FieldValue.serverTimestamp());
                    payload.put("updatedAt", FieldValue.serverTimestamp());
                    payload.put("devices", devicesMap);

                    if (!docExists) {
                        payload.put("createdAt", FieldValue.serverTimestamp());
                        payload.put("loginCount", 1);
                        payload.put("max_devices", 1);
                    } else {
                        payload.put("loginCount", FieldValue.increment(1));
                    }

                    prefs.saveString(PrefsManager.KEY_ACTIVE_MEMBER_ID, uid);
                    userRef.set(payload, SetOptions.merge())
                            .addOnFailureListener(e -> Log.w(TAG, "Failed updating users/" + uid, e));

                    if (!isNewAccount) {
                        // مستخدم قديم -> استيراد بيانات الشركة والعملات من Firestore محلياً قبل الدخول للرئيسية
                        restoreCompanyProfileFromCloud(appCtx, db, existingCompanyId.trim(), () -> {
                            mainHandler.removeCallbacks(timeoutFallback);
                            if (dispatched.compareAndSet(false, true)) {
                                prefs.saveBoolean(PrefsManager.KEY_ONBOARDING_DONE, true);
                                prefs.saveBoolean(PrefsManager.KEY_TOUR_DONE, true);
                                prefs.saveBoolean(PrefsManager.KEY_PENDING_NEW_USER, false);
                                callback.onComplete(false, true);
                            }
                        });
                    } else {
                        // مستخدم جديد -> وسم دائم ليُكمل الموقع + التهيئة + الجولة التعريفية
                        prefs.saveBoolean(PrefsManager.KEY_PENDING_NEW_USER, true);
                        prefs.saveBoolean(PrefsManager.KEY_ONBOARDING_DONE, false);
                        prefs.saveBoolean(PrefsManager.KEY_TOUR_DONE, false);
                        mainHandler.removeCallbacks(timeoutFallback);
                        if (dispatched.compareAndSet(false, true)) {
                            callback.onComplete(true, true);
                        }
                    }
                })
                .addOnFailureListener(e -> {
                    if (dispatched.get()) return;
                    Log.w(TAG, "Failed reading users/" + uid, e);
                    mainHandler.removeCallbacks(timeoutFallback);
                    if (dispatched.compareAndSet(false, true)) {
                        callback.onComplete(hintIsNewUser || !localOnboardingDone, false);
                    }
                });
    }

    /**
     * استيراد بيانات المنشأة والعملات للمستخدم القديم من Firestore إلى PrefsManager و Room.
     */
    public static void restoreCompanyProfileFromCloud(
            @NonNull Context appCtx,
            @NonNull FirebaseFirestore db,
            @NonNull String companyId,
            @NonNull Runnable onFinished
    ) {
        final PrefsManager prefs = PrefsManager.getInstance(appCtx);
        prefs.saveString(PrefsManager.KEY_ACTIVE_COMPANY_ID, companyId);

        DocumentReference compRef = db.collection(COLLECTION_COMPANIES).document(companyId);
        compRef.get()
                .addOnSuccessListener(compDoc -> {
                    final CountryCurrencyResolver.CurrencySpec[] restoredSpecHolder = new CountryCurrencyResolver.CurrencySpec[1];
                    if (compDoc != null && compDoc.exists()) {
                        String shopName = compDoc.getString("name");
                        String phone = compDoc.getString("phone");
                        String template = compDoc.getString("businessTemplate");
                        String curName = compDoc.getString("baseCurrencyName");
                        String curCode = compDoc.getString("baseCurrencyCode");
                        String curSymbol = compDoc.getString("baseCurrencySymbol");
                        String branchId = compDoc.getString("defaultBranchId");
                        String warehouseId = compDoc.getString("defaultWarehouseId");
                        Long modeVal = compDoc.getLong("experienceMode");

                        if (shopName != null && !shopName.trim().isEmpty()) {
                            prefs.saveString(PrefsManager.KEY_SHOP_NAME_AR, shopName);
                            prefs.saveString(PrefsManager.KEY_SHOP_NAME_EN, shopName);
                        }
                        if (phone != null && !phone.trim().isEmpty()) {
                            prefs.saveString(PrefsManager.KEY_PHONE, phone);
                        }
                        if (template != null && !template.trim().isEmpty()) {
                            prefs.saveString(PrefsManager.KEY_BUSINESS_TEMPLATE, template);
                        }
                        if (branchId != null && !branchId.trim().isEmpty()) {
                            prefs.saveString(PrefsManager.KEY_DEFAULT_BRANCH_ID, branchId);
                        }
                        if (warehouseId != null && !warehouseId.trim().isEmpty()) {
                            prefs.saveString(PrefsManager.KEY_DEFAULT_WAREHOUSE_ID, warehouseId);
                        }
                        if (modeVal != null) {
                            prefs.saveInt(PrefsManager.KEY_EXPERIENCE_MODE, modeVal.intValue());
                        }
                        String nameEn = compDoc.getString("nameEn");
                        String address = compDoc.getString("address");
                        String taxNumber = compDoc.getString("taxNumber");
                        String crNumber = compDoc.getString("crNumber");
                        if (nameEn != null && !nameEn.trim().isEmpty()) prefs.saveString(PrefsManager.KEY_SHOP_NAME_EN, nameEn);
                        if (address != null && !address.trim().isEmpty()) prefs.saveString(PrefsManager.KEY_ADDRESS, address);
                        if (taxNumber != null && !taxNumber.trim().isEmpty()) prefs.saveString(PrefsManager.KEY_TAX_NUMBER, taxNumber);
                        if (crNumber != null && !crNumber.trim().isEmpty()) prefs.saveString(PrefsManager.KEY_CR_NUMBER, crNumber);
                        com.hpp.accountantpro.utils.ImageMediaManager.restoreCompanyBrandImagesFromDoc(appCtx, compDoc);
                        if (curName != null && !curName.trim().isEmpty()) {
                            final String safeCode = (curCode != null && !curCode.isEmpty()) ? curCode : curName;
                            final String safeSym = (curSymbol != null && !curSymbol.isEmpty()) ? curSymbol : safeCode;
                            restoredSpecHolder[0] =
                                    new CountryCurrencyResolver.CurrencySpec(curName, curName, safeCode, safeCode, safeSym, false);
                        }
                    }

                    // استيراد العملات الإضافية للمنشأة بشكل متسلسل قبل إطلاق onFinished
                    compRef.collection("currencies").get()
                            .addOnSuccessListener(curSnaps -> finishRestoreAsync(
                                    appCtx,
                                    restoredSpecHolder[0],
                                    curSnaps != null ? curSnaps.getDocuments() : Collections.emptyList(),
                                    onFinished
                            ))
                            .addOnFailureListener(e -> finishRestoreAsync(
                                    appCtx,
                                    restoredSpecHolder[0],
                                    Collections.emptyList(),
                                    onFinished
                            ));
                })
                .addOnFailureListener(e -> onFinished.run());
    }

    /**
     * رفع بيانات تهيئة المنشأة الأولية للمستخدم المسجل (Google / Email) في دفعة ذرّية واحدة (`WriteBatch`)
     * متوافقة 100% مع `firestore.rules` (إنشاء company + owner member + main branch + main warehouse
     * + currencies + master sync_beacon + تحديث users/{uid}).
     * لا يُستدعى أبداً للضيف (GUEST).
     */
    public static void uploadOnboardingCompanySetupBatch(
            @NonNull Context context,
            @NonNull String shopName,
            @NonNull String phone,
            @NonNull String businessTemplate,
            int experienceMode,
            @NonNull CountryCurrencyResolver.CurrencySpec baseSpec
    ) {
        final Context appCtx = context.getApplicationContext();
        final PrefsManager prefs = PrefsManager.getInstance(appCtx);
        String authType = prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
        if ("GUEST".equals(authType) || "EMPLOYEE".equals(authType)) {
            return;
        }

        FirebaseUser fUser;
        FirebaseFirestore db;
        try {
            fUser = FirebaseAuth.getInstance().getCurrentUser();
            db = FirebaseFirestore.getInstance();
        } catch (Throwable t) {
            return;
        }
        if (fUser == null) return;

        final String uid = fUser.getUid();
        final String ownerName = (fUser.getDisplayName() != null && !fUser.getDisplayName().trim().isEmpty())
                ? fUser.getDisplayName()
                : prefs.getString(PrefsManager.KEY_PENDING_NEW_USER_NAME, shopName);
        final String companyId = DeviceInfoHelper.getOrCreateCompanyId(appCtx);
        final String branchId = DeviceInfoHelper.getOrCreateDefaultBranchId(appCtx);
        final String warehouseId = DeviceInfoHelper.getOrCreateDefaultWarehouseId(appCtx);
        final String deviceId = DeviceInfoHelper.getOrCreateDeviceId(appCtx);
        final long nowMs = System.currentTimeMillis();

        final String curName = baseSpec.getDisplayName(appCtx);
        final String curCode = baseSpec.getDisplayCode(appCtx);
        final String curSymbol = baseSpec.symbol;

        WriteBatch batch = db.batch();

        // 1. وثيقة المنشأة: companies/{companyId}
        DocumentReference compRef = db.collection(COLLECTION_COMPANIES).document(companyId);
        Map<String, Object> compData = new HashMap<>();
        compData.put("id", companyId);
        compData.put("name", shopName);
        compData.put("phone", phone);
        compData.put("businessTemplate", businessTemplate);
        compData.put("baseCurrencyName", curName);
        compData.put("baseCurrencyCode", curCode);
        compData.put("baseCurrencySymbol", curSymbol);
        compData.put("experienceMode", experienceMode);
        compData.put("defaultBranchId", branchId);
        compData.put("defaultWarehouseId", warehouseId);
        compData.put("ownerUid", uid);
        compData.put("isActive", true);
        compData.put("createdAt", FieldValue.serverTimestamp());
        compData.put("serverUpdatedAt", FieldValue.serverTimestamp());
        batch.set(compRef, compData, SetOptions.merge());

        // 2. وثيقة عضوية المالك: companies/{companyId}/members/{uid}
        DocumentReference memberRef = compRef.collection("members").document(uid);
        Map<String, Object> perms = new HashMap<>();
        perms.put("canSell", true);
        perms.put("canPurchase", true);
        perms.put("canReturn", true);
        perms.put("canViewReports", true);
        perms.put("canManageStock", true);
        perms.put("canManageUsers", true);

        Map<String, Object> memberData = new HashMap<>();
        memberData.put("uid", uid);
        memberData.put("name", ownerName);
        memberData.put("email", fUser.getEmail() != null ? fUser.getEmail() : "");
        memberData.put("phone", phone);
        memberData.put("role", "owner");
        memberData.put("employeeCode", EmployeeCodeHelper.DEFAULT_OWNER_CODE);
        batch.set(compRef.collection("employee_codes").document(EmployeeCodeHelper.DEFAULT_OWNER_CODE),
                java.util.Collections.singletonMap("uid", uid));
        memberData.put("isActive", true);
        memberData.put("max_devices", 1);
        memberData.put("branchIds", Collections.singletonList(branchId));
        memberData.put("permissions", perms);
        memberData.put("serverUpdatedAt", FieldValue.serverTimestamp());
        batch.set(memberRef, memberData, SetOptions.merge());

        // 3. الفرع الرئيسي: companies/{companyId}/branches/{branchId}
        DocumentReference branchRef = compRef.collection("branches").document(branchId);
        Map<String, Object> branchData = new HashMap<>();
        branchData.put("id", branchId);
        branchData.put("name", appCtx.getString(R.string.main_branch_default_name));
        branchData.put("isMain", true);
        branchData.put("createdBy", uid);
        branchData.put("deviceId", deviceId);
        branchData.put("clientUpdatedAt", nowMs);
        branchData.put("serverUpdatedAt", FieldValue.serverTimestamp());
        branchData.put("isDeleted", false);
        batch.set(branchRef, branchData, SetOptions.merge());

        // 4. المخزن الرئيسي: companies/{companyId}/warehouses/{warehouseId}
        DocumentReference whRef = compRef.collection("warehouses").document(warehouseId);
        Map<String, Object> whData = new HashMap<>();
        whData.put("id", warehouseId);
        whData.put("branchId", branchId);
        whData.put("name", appCtx.getString(R.string.main_warehouse_default_name));
        whData.put("isMain", true);
        whData.put("createdBy", uid);
        whData.put("deviceId", deviceId);
        whData.put("clientUpdatedAt", nowMs);
        whData.put("serverUpdatedAt", FieldValue.serverTimestamp());
        whData.put("isDeleted", false);
        batch.set(whRef, whData, SetOptions.merge());

        // 5. العملة الأساسية: companies/{companyId}/currencies/cur_base
        DocumentReference baseCurRef = compRef.collection("currencies").document("cur_base");
        Map<String, Object> baseCurData = new HashMap<>();
        baseCurData.put("id", "cur_base");
        baseCurData.put("name", curName);
        baseCurData.put("code", curCode);
        baseCurData.put("symbol", com.hpp.accountantpro.utils.CurrencySubunitHelper.normalizeSymbol(curCode, curSymbol));
        baseCurData.put("subunitName", baseSpec.getDisplaySubunit(appCtx));
        baseCurData.put("exchangeRate", 1.0);
        baseCurData.put("isBaseCurrency", true);
        baseCurData.put("createdBy", uid);
        baseCurData.put("deviceId", deviceId);
        baseCurData.put("clientUpdatedAt", nowMs);
        baseCurData.put("serverUpdatedAt", FieldValue.serverTimestamp());
        baseCurData.put("isDeleted", false);
        batch.set(baseCurRef, baseCurData, SetOptions.merge());

        // 6. عملة الدولار الثانية (إذا لم تكن هي الأساسية)
        if (!"USD".equalsIgnoreCase(curCode) && !"$".equals(curSymbol)) {
            DocumentReference usdCurRef = compRef.collection("currencies").document("cur_usd");
            Map<String, Object> usdData = new HashMap<>();
            usdData.put("id", "cur_usd");
            usdData.put("name", appCtx.getString(R.string.cur_pill_usd_label));
            usdData.put("code", "USD");
            usdData.put("symbol", "$");
            usdData.put("subunitName", com.hpp.accountantpro.utils.CurrencySubunitHelper.resolveDefaultSubunit("USD", true));
            usdData.put("exchangeRate", 1.0);
            usdData.put("isBaseCurrency", false);
            usdData.put("createdBy", uid);
            usdData.put("deviceId", deviceId);
            usdData.put("clientUpdatedAt", nowMs);
            usdData.put("serverUpdatedAt", FieldValue.serverTimestamp());
            usdData.put("isDeleted", false);
            batch.set(usdCurRef, usdData, SetOptions.merge());
        }

        // 7. منارة المزامنة المرجعية: companies/{companyId}/sync_beacons/master
        DocumentReference beaconRef = compRef.collection("sync_beacons").document("master");
        Map<String, Object> beaconData = new HashMap<>();
        beaconData.put("masterVer", 1);
        beaconData.put("productsVer", 1);
        beaconData.put("salesVer", 0);
        beaconData.put("purchasesVer", 0);
        beaconData.put("returnsVer", 0);
        beaconData.put("stockVer", 0);
        beaconData.put("vouchersVer", 0);
        beaconData.put("journalVer", 0);
        beaconData.put("stockMapVersion", 1);
        beaconData.put("userTxVer", Collections.emptyMap());
        beaconData.put("lastDeviceId", deviceId);
        beaconData.put("serverUpdatedAt", FieldValue.serverTimestamp());
        batch.set(beaconRef, beaconData, SetOptions.merge());

        // 8. ربط المنشأة بحساب المستخدم: users/{uid}
        DocumentReference userRef = db.collection(COLLECTION_USERS).document(uid);
        Map<String, Object> userUpdate = new HashMap<>();
        userUpdate.put("phone", phone);
        userUpdate.put("activeCompanyId", companyId);
        userUpdate.put("companyIds", Collections.singletonList(companyId));
        userUpdate.put("onboardingCompleted", true);
        userUpdate.put("updatedAt", FieldValue.serverTimestamp());
        batch.set(userRef, userUpdate, SetOptions.merge());

        batch.commit()
                .addOnSuccessListener(unused -> Log.d(TAG, "Company onboarding batch committed: " + companyId))
                .addOnFailureListener(e -> Log.w(TAG, "Company onboarding batch queued/failed: " + e.getMessage()));
    }

    /**
     * تسجيل الضيف في مستند وحيد ضمن `guests/{guestUid}` فقط:
     * معرّف فريد محلي `guestUid` + رقم الإصدار + تاريخ الإنشاء + آخر ظهور + خريطة `device` واحدة فقط
     * (بدون أي مجموعات فرعية أو أي مجموعات أخرى للضيوف).
     */
    public static void syncGuestDevice(@NonNull Context context) {
        Context appCtx = context.getApplicationContext();
        String guestUid = DeviceInfoHelper.getOrCreateGuestUid(appCtx);
        long deviceCreatedAt = DeviceInfoHelper.getOrCreateDeviceCreatedAt(appCtx);

        try {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            Map<String, Object> guestDoc = new HashMap<>();
            guestDoc.put("guestUid", guestUid);
            guestDoc.put("appVersion", DeviceInfoHelper.getAppVersionName(appCtx));
            guestDoc.put("createdAt", new Timestamp(new Date(deviceCreatedAt)));
            guestDoc.put("lastSeenAt", FieldValue.serverTimestamp());
            guestDoc.put("device", DeviceInfoHelper.buildDeviceMap(appCtx));

            db.collection(COLLECTION_GUESTS)
                    .document(guestUid)
                    .set(guestDoc, SetOptions.merge())
                    .addOnFailureListener(e -> Log.w(TAG, "Guest sync queued/failed: " + e.getMessage()));
        } catch (Throwable t) {
            Log.w(TAG, "Firestore unavailable for guest sync", t);
        }
    }

    /**
     * يبني خريطة الجهاز كاملةً باسم الجهاز وموديله وإصدار النظام وآخر ظهور للعرض في شيت إدارة الأجهزة.
     */
    @NonNull
    public static Map<String, Object> buildEnrichedDeviceMap(@NonNull Context context) {
        Map<String, Object> base = DeviceInfoHelper.buildDeviceMap(context);
        Map<String, Object> map = base != null ? new HashMap<>(base) : new HashMap<>();
        String manufacturer = android.os.Build.MANUFACTURER != null ? android.os.Build.MANUFACTURER.trim() : "";
        String model = android.os.Build.MODEL != null ? android.os.Build.MODEL.trim() : "";
        String friendlyName = model;
        if (!manufacturer.isEmpty() && !model.toLowerCase(java.util.Locale.ROOT).startsWith(manufacturer.toLowerCase(java.util.Locale.ROOT))) {
            friendlyName = manufacturer.substring(0, 1).toUpperCase(java.util.Locale.US) + manufacturer.substring(1) + " " + model;
        }
        map.put("deviceId", DeviceInfoHelper.getOrCreateDeviceId(context));
        map.put("deviceName", friendlyName.isEmpty() ? "Android Device" : friendlyName);
        map.put("deviceModel", model);
        map.put("osVersion", "Android " + android.os.Build.VERSION.RELEASE);
        map.put("appVersion", DeviceInfoHelper.getAppVersionName(context));
        map.put("lastSeenMs", System.currentTimeMillis());
        map.put("lastSeenAt", FieldValue.serverTimestamp());
        return map;
    }

    private static void finishRestoreAsync(@NonNull Context appCtx,
                                           @Nullable CountryCurrencyResolver.CurrencySpec restoredSpec,
                                           @Nullable List<DocumentSnapshot> curDocs,
                                           @NonNull Runnable onFinished) {
        final Handler mainHandler = new Handler(Looper.getMainLooper());
        AppExecutors.get().io().execute(() -> {
            try {
                if (restoredSpec != null) {
                    CountryCurrencyResolver.applyBaseCurrencySync(appCtx, restoredSpec);
                }
                if (curDocs != null && !curDocs.isEmpty()) {
                    AppDatabase roomDb = AppDatabase.getDatabase(appCtx);
                    CurrencyDao dao = roomDb.currencyDao();
                    for (DocumentSnapshot doc : curDocs) {
                        if (Boolean.TRUE.equals(doc.getBoolean("isDeleted"))) continue;
                        String code = doc.getString("code");
                        String name = doc.getString("name");
                        String symbol = doc.getString("symbol");
                        Object rateObj = doc.get("exchangeRate");
                        double rate = (rateObj instanceof Number) ? ((Number) rateObj).doubleValue() : 0.0;
                        Boolean isBase = doc.getBoolean("isBaseCurrency");
                        if (code == null || code.trim().isEmpty()) continue;
                        Currency existing = dao.getCurrencyByCodeSync(code);
                        if (existing == null) {
                            Currency c = new Currency();
                            c.id = doc.getId();
                            c.name = name != null ? name : code;
                            c.code = code;
                            c.symbol = symbol != null ? symbol : code;
                            c.exchangeRate = (Double.isFinite(rate) && rate > 0.0) ? rate : 1.0;
                            c.isBaseCurrency = Boolean.TRUE.equals(isBase) && dao.getBaseCurrencySync() == null;
                            dao.insert(c);
                        }
                    }
                }
            } catch (Throwable t) {
                Log.w(TAG, "Currency restore warning: " + t.getMessage());
            } finally {
                mainHandler.post(onFinished);
            }
        });
    }

    public static int extractMaxDevices(@Nullable DocumentSnapshot snapshot) {
        if (snapshot == null || !snapshot.exists()) return 1;
        Object raw = snapshot.get("max_devices");
        if (!(raw instanceof Number)) return 1;
        int val = ((Number) raw).intValue();
        return Math.max(1, val);
    }

    @NonNull
    public static List<ActiveDeviceInfo> extractActiveDevices(@Nullable DocumentSnapshot snapshot) {
        List<ActiveDeviceInfo> result = new ArrayList<>();
        if (snapshot == null || !snapshot.exists()) return result;
        Object rawObj = snapshot.get("devices");
        if (!(rawObj instanceof Map)) return result;

        Map<?, ?> devicesMap = (Map<?, ?>) rawObj;
        for (Map.Entry<?, ?> entry : devicesMap.entrySet()) {
            if (entry.getKey() == null) continue;
            String devId = String.valueOf(entry.getKey()).trim();
            if (devId.isEmpty()) continue;

            String name = "";
            String model = "";
            String osVer = "";
            long lastSeenMs = 0L;

            if (entry.getValue() instanceof Map) {
                Map<?, ?> d = (Map<?, ?>) entry.getValue();
                name = pickFirstString(d, "deviceName", "name", "brand", "manufacturer");
                model = pickFirstString(d, "deviceModel", "model");
                osVer = pickFirstString(d, "osVersion", "androidVersion", "os");
                lastSeenMs = pickLastSeenMillis(d);
            }
            if (name.isEmpty()) name = !model.isEmpty() ? model : devId;
            result.add(new ActiveDeviceInfo(devId, name, model, osVer, lastSeenMs));
        }

        Collections.sort(result, (a, b) -> Long.compare(b.lastSeenMs, a.lastSeenMs));
        return result;
    }

    private static String pickFirstString(Map<?, ?> map, String... keys) {
        for (String k : keys) {
            Object v = map.get(k);
            if (v != null) {
                String s = String.valueOf(v).trim();
                if (!s.isEmpty() && !"null".equalsIgnoreCase(s)) return s;
            }
        }
        return "";
    }

    private static long pickLastSeenMillis(Map<?, ?> map) {
        for (String k : new String[]{"lastSeenAt", "lastLoginAt", "updatedAt", "createdAt"}) {
            Object v = map.get(k);
            if (v instanceof Timestamp) {
                return ((Timestamp) v).toDate().getTime();
            }
            if (v instanceof Number) {
                long num = ((Number) v).longValue();
                if (num > 0L) return num;
            }
        }
        Object ms = map.get("lastSeenMs");
        if (ms instanceof Number) return ((Number) ms).longValue();
        return 0L;
    }

    /**
     * يزيل جهازاً محدداً من خريطة devices في وثيقة المالك (users/{uid}) أو الموظف (companies/{cid}/members/{mid}).
     */
    public static void removeDeviceFromDoc(@NonNull String targetDocPath,
                                           @NonNull String targetDeviceId,
                                           boolean isMemberDoc,
                                           @NonNull DeviceActionCallback callback) {
        try {
            FirebaseFirestore db = FirebaseFirestore.getInstance();
            DocumentReference ref = db.document(targetDocPath);
            com.google.android.gms.tasks.Task<Void> task;
            if (isMemberDoc) {
                task = ref.update(
                        FieldPath.of("devices", targetDeviceId), FieldValue.delete(),
                        FieldPath.of("updatedAt"), FieldValue.serverTimestamp(),
                        FieldPath.of("serverUpdatedAt"), FieldValue.serverTimestamp()
                );
            } else {
                task = ref.update(
                        FieldPath.of("devices", targetDeviceId), FieldValue.delete(),
                        FieldPath.of("updatedAt"), FieldValue.serverTimestamp()
                );
            }
            task.addOnSuccessListener(unused -> callback.onResult(true, null))
                    .addOnFailureListener(e -> callback.onResult(false, e.getMessage()));
        } catch (Throwable t) {
            callback.onResult(false, t.getMessage());
        }
    }

    /**
     * عند تسجيل الخروج اليدوي، يُحرّر الجهاز مقعده تلقائياً في Firestore.
     */
    public static void unregisterCurrentDeviceOnLogout(@NonNull Context context) {
        Context appCtx = context.getApplicationContext();
        PrefsManager prefs = PrefsManager.getInstance(appCtx);
        String authType = prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
        if ("GUEST".equals(authType)) return;

        String deviceId = DeviceInfoHelper.getOrCreateDeviceId(appCtx);
        if (deviceId == null || deviceId.trim().isEmpty()) return;

        if ("EMPLOYEE".equals(authType)) {
            String companyId = prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");
            String memberId = prefs.getString(PrefsManager.KEY_ACTIVE_MEMBER_ID, "");
            if (!companyId.isEmpty() && !memberId.isEmpty()) {
                removeDeviceFromDoc(COLLECTION_COMPANIES + "/" + companyId + "/members/" + memberId,
                        deviceId, true, (ok, err) -> {});
            }
        } else {
            String uid = prefs.getString(PrefsManager.KEY_CLOUD_UID, "");
            if (!uid.isEmpty()) {
                removeDeviceFromDoc(COLLECTION_USERS + "/" + uid, deviceId, false, (ok, err) -> {});
            }
        }
    }

    /**
     * يُرحل بيانات الضيف المحلية إلى حساب المالك الرسمي الجديد.
     * يُحدّث userId/createdBy في جميع السجلات ويُعلّمها على أنها غير مزامنة.
     */
    public static void migrateGuestDataToOfficialOwner(Context context, String newOwnerId, String newCompanyId) {
        if (context == null || newOwnerId == null || newOwnerId.trim().isEmpty()
                || newCompanyId == null || newCompanyId.trim().isEmpty()) {
            Log.w(TAG, "migrateGuestDataToOfficialOwner skipped: missing context/owner/company");
            return;
        }
        final Context appCtx = context.getApplicationContext();
        final String ownerId = newOwnerId.trim();
        final String companyId = newCompanyId.trim();
        AppExecutors.get().io().execute(() -> {
            try {
                AppDatabase db = AppDatabase.getDatabase(appCtx);
                long now = System.currentTimeMillis();

                db.runInTransaction(() -> {
                    // تحديث جميع الفواتير
                    db.invoiceDao().updateAllInvoicesOwnerSync(ownerId, now);
                    // تحديث جميع السندات
                    db.voucherDao().updateAllVouchersOwnerSync(ownerId, now);
                    // تحديث جميع القيود
                    db.journalDao().updateAllJournalsOwnerSync(ownerId, now);
                    // تحديث جميع الأصناف ووحداتها
                    db.productDao().markAllProductsUnsyncedSync(now);
                    db.productUnitDao().markAllProductUnitsUnsyncedSync(now);
                    // تحديث جميع الشركاء
                    db.partnerDao().markAllPartnersUnsyncedSync(now);
                    // تحديث الصناديق والمخازن والعملات
                    db.boxDao().markAllBoxesUnsyncedSync(now);
                    db.storeDao().markAllStoresUnsyncedSync(now);
                    db.currencyDao().markAllCurrenciesUnsyncedSync(now);
                });

                // تحديث PrefsManager بعد نجاح الترحيل فقط
                PrefsManager prefs = PrefsManager.getInstance(appCtx);
                prefs.saveString(PrefsManager.KEY_ACTIVE_COMPANY_ID, companyId);
                prefs.saveString(PrefsManager.KEY_ACTIVE_MEMBER_ID, ownerId);

                // إطلاق المزامنة
                com.hpp.accountantpro.sync.SyncManager.triggerSyncNow(appCtx);

                Log.i(TAG, "Guest data migrated to owner: " + ownerId);
            } catch (Throwable t) {
                Log.e(TAG, "Guest data migration failed", t);
            }
        });
    }

    /**
     * يُفرغ قاعدة البيانات المحلية استعداداً لتحميل بيانات الحساب القديم من السحابة.
     */
    public static void clearGuestDataAndPrepareSync(Context context) {
        if (context == null) return;
        final Context appCtx = context.getApplicationContext();
        AppExecutors.get().io().execute(() -> {
            try {
                AppDatabase db = AppDatabase.getDatabase(appCtx);

                db.runInTransaction(() -> {
                    db.invoiceDao().deleteAllInvoicesSync();
                    db.voucherDao().deleteAllVouchersSync();
                    db.journalDao().deleteAllJournalsSync();
                    db.stockMovementDao().deleteAllMovementsSync();
                });

                // إعادة تعيين حالة المزامنة
                PrefsManager prefs = PrefsManager.getInstance(appCtx);
                com.hpp.accountantpro.sync.SyncScopeHelper.resetAllSyncState(prefs);

                Log.i(TAG, "Guest data cleared, ready for cloud sync");
            } catch (Throwable t) {
                Log.e(TAG, "clearGuestDataAndPrepareSync failed", t);
            }
        });
    }
}
