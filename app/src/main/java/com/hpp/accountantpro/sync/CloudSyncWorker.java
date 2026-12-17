package com.hpp.accountantpro.sync;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

/**
 * عامل المزامنة السحابية في الخلفية عبر WorkManager (يضمن إعادة المحاولة التلقائية عند عودة الإنترنت).
 */
public class CloudSyncWorker extends Worker {

    public CloudSyncWorker(@NonNull Context context, @NonNull WorkerParameters workerParams) {
        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {
        boolean ok = CloudSyncEngine.syncNowSync(getApplicationContext());
        if (ok) {
            return Result.success();
        }
        return getRunAttemptCount() < 4 ? Result.retry() : Result.failure();
    }
}
