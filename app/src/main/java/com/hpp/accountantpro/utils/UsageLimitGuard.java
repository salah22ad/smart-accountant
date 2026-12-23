package com.hpp.accountantpro.utils;

import android.content.Context;
import androidx.annotation.NonNull;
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
        AppDatabase db = AppDatabase.getDatabase(context.getApplicationContext());
        InvoiceDao invDao = db.invoiceDao();
        VoucherDao vDao = db.voucherDao();
        JournalDao jDao = db.journalDao();
        
        int invoices = invDao.countPostedInvoicesSync();
        int vouchers = vDao.countPostedVouchersSync();
        int journals = jDao.countManualJournalEntriesSync();
        
        return invoices + vouchers + journals;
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
}
