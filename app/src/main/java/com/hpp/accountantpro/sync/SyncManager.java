package com.hpp.accountantpro.sync;

import android.content.Context;
import androidx.work.Constraints;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;
import com.hpp.accountantpro.utils.SessionManager;

public class SyncManager {

    // علامات (Tags) للتعرف على المهام
    public static final String TAG_SYNC_LOCAL = "sync_local_server";
    public static final String TAG_SYNC_CLOUD = "sync_cloud_firebase";

    public static void triggerSync(Context context) {
        SessionManager session = SessionManager.getInstance(context);

        // 1. التحقق من النسخة المدفوعة
        if (!session.isProVersion()) {
            return;
        }

        // 2. فحص الإعدادات وتوجيه المزامنة
        if (session.isLocalServerEnabled()) {
            scheduleLocalSync(context);
        } 
        
        if (session.isCloudSyncEnabled()) {
            scheduleCloudSync(context);
        }
    }

    private static void scheduleLocalSync(Context context) {
        // يتطلب اتصال بالواي فاي عادة
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();

        // يفترض وجود كلاس LocalServerWorker (سيتم إنشاؤه لاحقاً في البكج sync)
        /* OneTimeWorkRequest syncRequest = new OneTimeWorkRequest.Builder(LocalServerWorker.class)
                .setConstraints(constraints)
                .addTag(TAG_SYNC_LOCAL)
                .build();
        WorkManager.getInstance(context).enqueue(syncRequest);
        */
    }

    private static void scheduleCloudSync(Context context) {
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();

        // يفترض وجود كلاس CloudSyncWorker
        /*
        OneTimeWorkRequest syncRequest = new OneTimeWorkRequest.Builder(CloudSyncWorker.class)
                .setConstraints(constraints)
                .addTag(TAG_SYNC_CLOUD)
                .build();
        WorkManager.getInstance(context).enqueue(syncRequest);
        */
    }
}