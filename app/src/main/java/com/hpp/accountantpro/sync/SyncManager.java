package com.hpp.accountantpro.sync;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;

import java.util.concurrent.TimeUnit;

/**
 * مدير جدولة المزامنة السحابية الموحد (Debounced + Immediate + Periodic).
 */
public class SyncManager {

    public static final String TAG_SYNC_LOCAL = "sync_local_server";
    public static final String TAG_SYNC_CLOUD = "sync_cloud_firebase";
    private static final String UNIQUE_CLOUD_SYNC = "safi_unique_cloud_sync";
    private static final String UNIQUE_PERIODIC_SYNC = "safi_periodic_cloud_sync";

    private static boolean canRunCloudSync(@NonNull Context context) {
        Context appCtx = context.getApplicationContext();
        PrefsManager prefs = PrefsManager.getInstance(appCtx);
        String authType = prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
        String companyId = prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");
        if ("GUEST".equals(authType) || companyId.trim().isEmpty()) {
            return false;
        }
        return prefs.getBoolean(PrefsManager.KEY_ENABLE_CLOUD_SYNC, true);
    }

    /**
     * يُستدعى بعد أي عملية محلية (فاتورة/صنف/سند/قيد): ينتظر ثانية واحدة لتجميع المعاملات ثم يزامن.
     */
    public static void triggerSync(@NonNull Context context) {
        if (!canRunCloudSync(context)) return;
        scheduleCloudSync(context.getApplicationContext(), 1L, ExistingWorkPolicy.REPLACE);
    }

    /**
     * مزامنة فورية بدون تأخير (عند فتح التطبيق أو تسجيل الدخول أو إشعار منارة المزامنة).
     */
    public static void triggerSyncNow(@NonNull Context context) {
        if (!canRunCloudSync(context)) return;
        scheduleCloudSync(context.getApplicationContext(), 0L, ExistingWorkPolicy.REPLACE);
    }

    /**
     * مزامنة دورية احتياطية كل 15 دقيقة عند توفر الاتصال بالإنترنت.
     */
    public static void schedulePeriodicSync(@NonNull Context context) {
        if (!canRunCloudSync(context)) return;
        try {
            Constraints constraints = new Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build();
            PeriodicWorkRequest periodic = new PeriodicWorkRequest.Builder(
                    CloudSyncWorker.class, 15, TimeUnit.MINUTES)
                    .setConstraints(constraints)
                    .addTag(TAG_SYNC_CLOUD)
                    .build();
            WorkManager.getInstance(context.getApplicationContext())
                    .enqueueUniquePeriodicWork(UNIQUE_PERIODIC_SYNC, ExistingPeriodicWorkPolicy.KEEP, periodic);
        } catch (Throwable ignored) {
        }
    }

    private static void scheduleCloudSync(Context appCtx, long delaySeconds, ExistingWorkPolicy policy) {
        try {
            Constraints constraints = new Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .build();
            OneTimeWorkRequest.Builder builder = new OneTimeWorkRequest.Builder(CloudSyncWorker.class)
                    .setConstraints(constraints)
                    .addTag(TAG_SYNC_CLOUD);
            if (delaySeconds > 0L) {
                builder.setInitialDelay(delaySeconds, TimeUnit.SECONDS);
            }
            WorkManager.getInstance(appCtx)
                    .enqueueUniqueWork(UNIQUE_CLOUD_SYNC, policy, builder.build());
        } catch (Throwable ignored) {
        }
    }
}
