package com.hpp.accountantpro.utils;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.InvoiceDao;
import com.hpp.accountantpro.data.dao.VoucherDao;
import com.hpp.accountantpro.data.dao.JournalDao;

/**
 * حارس حدود الاستخدام المركزي: يفحص عدد العمليات قبل أي حفظ،
 * ويمنع الضيوف عند 1000، والحسابات المجانية عند 2000.
 * يُستدعى من نقاط الدخول العامة (SalesActivity, PurchasesActivity, etc).
 */
public final class UsageLimitGuard {
    
    private static final int GUEST_MAX_OPS = 1000;
    private static final int FREE_COMPANY_MAX_OPS = 2000;
    
    private UsageLimitGuard() {}
    
    /**
     * يفحص عدد العمليات ويُرمي استثناءً إن تجاوز الحد.
     * @param context سياق التطبيق
     * @throws UsageLimitExceededException إذا تجاوز الحد
     */
    public static void checkOperationLimit(@NonNull Context context) throws UsageLimitExceededException {
        PrefsManager prefs = PrefsManager.getInstance(context);
        String authType = prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
        
        if ("GUEST".equals(authType)) {
            // حساب الضيف: حد أقصى 1000 عملية
            int count = countLocalOperations(context);
            if (count >= GUEST_MAX_OPS) {
                throw new UsageLimitExceededException(
                    UsageLimitExceededException.Reason.GUEST_LIMIT_REACHED,
                    count, GUEST_MAX_OPS
                );
            }
        } else if ("EMAIL".equals(authType) || "GOOGLE".equals(authType) || "EMPLOYEE".equals(authType)) {
            // حساب موثق: فحص الخطة
            String planType = prefs.getString(PrefsManager.KEY_PLAN_TYPE, "FREE");
            if ("FREE".equals(planType)) {
                int count = getCompanyOperationsCount(context);
                if (count >= FREE_COMPANY_MAX_OPS) {
                    throw new UsageLimitExceededException(
                        UsageLimitExceededException.Reason.FREE_COMPANY_LIMIT_REACHED,
                        count, FREE_COMPANY_MAX_OPS
                    );
                }
            }
            // PRO: مسموح دائماً
        }
    }
    
    /**
     * يعد العمليات المحلية من Room (فواتير + سندات + قيود يدوية).
     * يُستخدم للضيوف أو عند عدم الاتصال.
     */
    public static int countLocalOperations(@NonNull Context context) {
        PrefsManager prefs = PrefsManager.getInstance(context);
        if (isMainThread()) {
            // على الخيط الرئيسي نقرأ الكاش فقط (منع انهيار Room على main)
            return prefs.getInt(PrefsManager.KEY_LOCAL_OPS_COUNT, 0);
        }
        AppDatabase db = AppDatabase.getDatabase(context.getApplicationContext());
        int invoices = db.invoiceDao().countPostedInvoicesSync();
        int vouchers = db.voucherDao().countPostedVouchersSync();
        int journals = db.journalDao().countManualJournalEntriesSync();
        int total = invoices + vouchers + journals + db.shiftDao().completedCount();
        prefs.saveInt(PrefsManager.KEY_LOCAL_OPS_COUNT, total);
        return total;
    }

    private static boolean isMainThread(){ return Looper.myLooper() == Looper.getMainLooper(); }

    private static final String[] GUARD_ROLES = {"CASHIER","SALES_REP","STORE_KEEPER","ACCOUNTANT","AUDITOR"};

    /** يُنفَّذ على خيط IO فقط: يعيد حساب العد المحلي وعدّ الموظفين لكل دور ويحدّث الكاش. */
    public static void recomputeLocalCountsSync(@NonNull Context context){
        countLocalOperations(context);
        try {
            AppDatabase db = AppDatabase.getDatabase(context.getApplicationContext());
            for (String role : GUARD_ROLES){
                int dbn = db.userDao().countActiveStaffByRoleSync(role);
                int j = getLocalEmployeeCount(context, role);
                saveLocalEmployeeCount(context, role, Math.max(dbn, j));
            }
        } catch (Throwable ignored) {}
    }

    /** إعادة حساب غير متزامنة ثم تنفيذ onDone على الخيط الرئيسي. */
    public static void recomputeLocalCountsAsync(@NonNull Context context, @Nullable Runnable onDone){
        AppExecutors.get().io().execute(() -> {
            recomputeLocalCountsSync(context);
            if (onDone != null) new Handler(Looper.getMainLooper()).post(onDone);
        });
    }
    
    /**
     * يجلب عدد عمليات المنشأة (من Firestore cache أو Room).
     * للشركات المجانية فقط.
     */
    private static int getCompanyOperationsCount(@NonNull Context context) {
        PrefsManager prefs = PrefsManager.getInstance(context);
        long syncedAt = prefs.getLong(PrefsManager.KEY_COMPANY_OPS_SYNCED_AT, 0);
        long now = System.currentTimeMillis();
        
        // إذا مضى أكثر من ساعة، يجب تحديث من Firestore (يتم في ViewModel/Activity)
        // هنا نعتمد على القيمة المخزنة أو المحلية (الأعلى)
        int cachedCount = prefs.getInt(PrefsManager.KEY_COMPANY_OPS_COUNT, 0);
        int localCount = countLocalOperations(context);
        
        return Math.max(cachedCount, localCount);
    }
    
    /**
     * يزيد عداد العمليات محلياً بعد نجاح الحفظ.
     * @param context سياق التطبيق
     */
    public static void incrementOperationCount(@NonNull Context context) {
        PrefsManager prefs = PrefsManager.getInstance(context);
        int current = prefs.getInt(PrefsManager.KEY_COMPANY_OPS_COUNT, 0);
        prefs.saveInt(PrefsManager.KEY_COMPANY_OPS_COUNT, current + 1);
        prefs.saveLong(PrefsManager.KEY_COMPANY_OPS_SYNCED_AT, System.currentTimeMillis());
    }

    /**
     * يفحص هل توجد عمليات فعلية للضيف (فواتير + سندات + قيود يدوية).
     * يُستخدم لتحديد ما إذا كان يحتاج لحوار قرار الترقية.
     */
    public static boolean hasGuestOperationalData(@NonNull Context context) {
        AppDatabase db = AppDatabase.getDatabase(context.getApplicationContext());
        int invoices = db.invoiceDao().countPostedInvoicesForGuestCheckSync();
        int vouchers = db.voucherDao().countPostedVouchersForGuestCheckSync();
        int journals = db.journalDao().countManualJournalsForGuestCheckSync();
        return (invoices + vouchers + journals) > 0;
    }

    /** يعرض حوار الحد الأقصى: الضيف → تسجيل الدخول، المجاني → شاشة الاشتراك */
    public static void showLimitDialog(@NonNull android.app.Activity activity, @NonNull UsageLimitExceededException e){
        boolean guest = e.getReason() == UsageLimitExceededException.Reason.GUEST_LIMIT_REACHED;
        boolean emp = e.getReason() == UsageLimitExceededException.Reason.EMPLOYEE_ROLE_LIMIT_REACHED;
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(activity)
            .setTitle(activity.getString(com.hpp.accountantpro.R.string.usage_limit_title))
            .setMessage(activity.getString(emp
                ? com.hpp.accountantpro.R.string.err_employee_role_limit
                : (guest ? com.hpp.accountantpro.R.string.err_guest_limit_reached
                         : com.hpp.accountantpro.R.string.err_free_company_limit_reached)))
            .setCancelable(false)
            .setPositiveButton(guest
                ? com.hpp.accountantpro.R.string.action_sign_in_now
                : com.hpp.accountantpro.R.string.action_upgrade_to_pro, (d,w) -> {
                    if (guest) {
                        activity.startActivity(new android.content.Intent(activity, com.hpp.accountantpro.ui.auth.LoginActivity.class));
                    } else {
                        openSubscription(activity);
                    }
                })
            .setNegativeButton(com.hpp.accountantpro.R.string.cancel, null)
            .show();
    }

    private static void openSubscription(android.content.Context c){
        String[] candidates = {
            "com.hpp.accountantpro.ui.settings.ActivationActivity",
            "com.hpp.accountantpro.ui.settings.SubscriptionActivity",
            "com.hpp.accountantpro.ui.auth.SubscriptionActivity"
        };
        for (String cn : candidates){
            try {
                Class<?> cl = Class.forName(cn);
                c.startActivity(new android.content.Intent(c, cl).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
                return;
            } catch (Throwable ignored) {}
        }
        android.widget.Toast.makeText(c, com.hpp.accountantpro.R.string.action_upgrade_to_pro, android.widget.Toast.LENGTH_LONG).show();
    }

    /** بعد نجاح عملية محتسبة: زيادة محلية + زيادة ذرية في Firestore companies/{companyId}.operationsCount */
    public static void recordOperationSuccess(@NonNull Context context){
        PrefsManager prefs = PrefsManager.getInstance(context);
        prefs.saveInt(PrefsManager.KEY_COMPANY_OPS_COUNT, prefs.getInt(PrefsManager.KEY_COMPANY_OPS_COUNT, 0) + 1);
        prefs.saveLong(PrefsManager.KEY_COMPANY_OPS_SYNCED_AT, System.currentTimeMillis());
        String companyId = prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");
        if (!companyId.isEmpty()){
            try {
                com.google.firebase.firestore.FirebaseFirestore.getInstance()
                    .collection("companies").document(companyId)
                    .update("operationsCount", com.google.firebase.firestore.FieldValue.increment(1), "serverUpdatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp());
            } catch (Throwable ignored) {}
        }
    }

    // ===== Phase 4: employee-per-role guard (FREE plan) =====
    public static int getLocalEmployeeCount(@NonNull Context context, @NonNull String roleCode){
        String json = PrefsManager.getInstance(context).getString(PrefsManager.KEY_EMPLOYEE_COUNT_BY_ROLE, "{}");
        try { return new org.json.JSONObject(json).optInt(roleCode, 0); } catch (Exception e){ return 0; }
    }
    private static void saveLocalEmployeeCount(@NonNull Context context, @NonNull String roleCode, int val){
        try {
            org.json.JSONObject o = new org.json.JSONObject(PrefsManager.getInstance(context).getString(PrefsManager.KEY_EMPLOYEE_COUNT_BY_ROLE, "{}"));
            o.put(roleCode, Math.max(0, val));
            PrefsManager.getInstance(context).saveString(PrefsManager.KEY_EMPLOYEE_COUNT_BY_ROLE, o.toString());
        } catch (Exception ignored) {}
    }
    public static void checkEmployeeRoleLimit(@NonNull Context context, @NonNull String roleCode){
        PrefsManager prefs = PrefsManager.getInstance(context);
        String auth = prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
        if ("GUEST".equals(auth)) return;
        if (!"FREE".equals(prefs.getString(PrefsManager.KEY_PLAN_TYPE, "FREE"))) return;
        int n = getLocalEmployeeCount(context, roleCode);
        if (!isMainThread()) {
            try {
                int dbn = com.hpp.accountantpro.data.AppDatabase.getDatabase(context.getApplicationContext())
                        .userDao().countActiveStaffByRoleSync(roleCode);
                n = Math.max(n, dbn);
            } catch (Throwable ignored) {}
        }
        if (n >= 1) throw new UsageLimitExceededException(UsageLimitExceededException.Reason.EMPLOYEE_ROLE_LIMIT_REACHED, n, 1);
    }
    public static void recordEmployeeAdded(@NonNull Context context, @NonNull String roleCode){
        saveLocalEmployeeCount(context, roleCode, getLocalEmployeeCount(context, roleCode) + 1);
        String companyId = PrefsManager.getInstance(context).getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");
        if (!companyId.isEmpty()){
            try { com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("companies").document(companyId)
                .update("employeeCountByRole." + roleCode, com.google.firebase.firestore.FieldValue.increment(1), "serverUpdatedAt", com.google.firebase.firestore.FieldValue.serverTimestamp()); } catch (Throwable ignored) {}
        }
    }
    public static void recordEmployeeRemoved(@NonNull Context context, @NonNull String roleCode){
        saveLocalEmployeeCount(context, roleCode, getLocalEmployeeCount(context, roleCode) - 1);
        String companyId = PrefsManager.getInstance(context).getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");
        if (!companyId.isEmpty()){
            try { com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("companies").document(companyId)
                .update("employeeCountByRole." + roleCode, com.google.firebase.firestore.FieldValue.increment(-1)); } catch (Throwable ignored) {}
        }
    }
    public static void refreshEmployeeCountsFromCloud(@NonNull Context context){
        String companyId = PrefsManager.getInstance(context).getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");
        if (companyId.isEmpty()) return;
        try {
            com.google.firebase.firestore.FirebaseFirestore.getInstance().collection("companies").document(companyId)
                .get().addOnSuccessListener(snap -> {
                    if (snap.exists() && !snap.contains("operationsCount")) {
                        snap.getReference().update("operationsCount", 0);
                    }
                    if (snap.exists() && !snap.contains("employeeCountByRole")) {
                        java.util.Map<String,Object> zeros = new java.util.HashMap<>();
                        for (String r : new String[]{"CASHIER","SALES_REP","STORE_KEEPER","ACCOUNTANT","AUDITOR"}) zeros.put(r, 0);
                        snap.getReference().update("employeeCountByRole", zeros);
                    }
                    Object m = snap.get("employeeCountByRole");
                    PrefsManager prefs = PrefsManager.getInstance(context);
                    String cloudPlan = snap.getString("planType");
                    if (cloudPlan != null) prefs.saveString(PrefsManager.KEY_PLAN_TYPE, cloudPlan);
                    Long cloudOps = snap.getLong("operationsCount");
                    if (cloudOps != null) prefs.saveInt(PrefsManager.KEY_COMPANY_OPS_COUNT, cloudOps.intValue());
                    if (m instanceof java.util.Map){
                        org.json.JSONObject o = new org.json.JSONObject();
                        for (Object e : ((java.util.Map<?,?>) m).entrySet()){
                            java.util.Map.Entry<?,?> en = (java.util.Map.Entry<?,?>) e;
                            putSafe(o, String.valueOf(en.getKey()), ((Number) en.getValue()).intValue());
                        }
                        PrefsManager.getInstance(context).saveString(PrefsManager.KEY_EMPLOYEE_COUNT_BY_ROLE, o.toString());
                    }
                });
        } catch (Throwable ignored) {}
    }

    private static void putSafe(org.json.JSONObject o, String key, int val){
        try { o.put(key, val); } catch (Exception ignored) {}
    }
}
