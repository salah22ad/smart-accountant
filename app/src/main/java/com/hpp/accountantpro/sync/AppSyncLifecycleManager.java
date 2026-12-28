package com.hpp.accountantpro.sync;

import android.content.Context;

import androidx.annotation.NonNull;

import com.hpp.accountantpro.utils.SessionManager;

import java.util.concurrent.atomic.AtomicInteger;

/**
 * مدير دورة حياة المزامنة اللحظية على مستوى التطبيق بالكامل (المرحلة F.2):
 * يُبقي مراقب منارة المزامنة (sync_beacons/master) نشطاً ما دامت أي شاشة في التطبيق مفتوحة
 * (الرئيسية، العملاء، الأصناف، المبيعات، المشتريات) ويوقفه فور تصغير التطبيق لتوفير القراءات.
 */
public final class AppSyncLifecycleManager {

    private static final AtomicInteger FOREGROUND_ACTIVITIES = new AtomicInteger(0);
    private static final CloudBeaconWatcher BEACON_WATCHER = new CloudBeaconWatcher();
    private static volatile boolean beaconStarted = false;

    private AppSyncLifecycleManager() {}

    public static synchronized void onActivityStarted(@NonNull Context context) {
        Context appCtx = context.getApplicationContext();
        int count = FOREGROUND_ACTIVITIES.incrementAndGet();
        if (SessionManager.getInstance(appCtx).isLoggedIn()) {
            if (!beaconStarted || count == 1) {
                BEACON_WATCHER.start(appCtx);
                PeriodLock.watch(appCtx);
                SyncManager.schedulePeriodicSync(appCtx);
                beaconStarted = true;
            }
        }
    }

    public static synchronized void onActivityStopped() {
        int count = FOREGROUND_ACTIVITIES.decrementAndGet();
        if (count <= 0) {
            FOREGROUND_ACTIVITIES.set(0);
            BEACON_WATCHER.stop();
            PeriodLock.stop();
            beaconStarted = false;
        }
    }

    public static synchronized void stopAllOnLogout() {
        BEACON_WATCHER.stop();
        PeriodLock.stop();
        beaconStarted = false;
    }
}
