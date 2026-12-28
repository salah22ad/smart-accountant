package com.hpp.accountantpro.utils;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.cloud.CloudAuthRepository;
import com.hpp.accountantpro.sync.AppSyncLifecycleManager;
import com.hpp.accountantpro.sync.SyncScopeHelper;
import java.util.concurrent.atomic.AtomicBoolean;

/** Full application reset. Never open another session in the process holding the old Room instance. */
public final class LocalSessionReset {
    private LocalSessionReset() {}
    private static final AtomicBoolean resetting=new AtomicBoolean();
    private static final String FILE="local_session_reset";
    public static boolean pending(Context ctx) {
        return resetting.get() || ctx.getSharedPreferences(FILE,0).getBoolean("pending",false);
    }

    public static boolean hasLocalRows(AppDatabase db) {
        var sql=db.getOpenHelper().getReadableDatabase();
        try (var tables=sql.query("SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%' AND name NOT LIKE 'room_%' AND name<>'android_metadata'")) {
            while (tables.moveToNext()) {
                String table=tables.getString(0).replace("\"","\"\"");
                try (var row=sql.query("SELECT 1 FROM \""+table+"\" LIMIT 1")) {
                    if (row.moveToFirst()) return true;
                }
            }
        }
        return false;
    }

    public static void confirm(Activity host,Runnable stopWatcher) {
        Context ctx=host.getApplicationContext();
        AppExecutors.get().io().execute(() -> {
            int message=R.string.reset_warning;
            try {
                var db=AppDatabase.getDatabase(ctx);
                var user=SessionManager.getInstance(ctx).getCurrentUser();
                if ("GUEST".equals(PrefsManager.getInstance(ctx).getString(PrefsManager.KEY_AUTH_TYPE,"GUEST")))
                    message=R.string.reset_guest;
                else if (user!=null && db.shiftDao().getOpenShiftForUserSync(user.id)!=null)
                    message=R.string.reset_shift;
                else if (SyncScopeHelper.hasAnyUnsyncedRecordsSync(db))
                    message=R.string.reset_pending;
            } catch (RuntimeException ex) { message=R.string.reset_pending; }
            int warning=message;
            host.runOnUiThread(() -> {
                if (host.isFinishing() || host.isDestroyed() || pending(host)) return;
                var warningDialog = new MaterialAlertDialogBuilder(host).setTitle(R.string.menu_logout)
                    .setMessage(host.getString(warning)+"\n\n"+host.getString(R.string.reset_effect))
                    .setNegativeButton(R.string.cancel,null)
                    .setPositiveButton(R.string.reset_now,(d,w)->{
                        stopWatcher.run();
                        begin(host,true);
                    });
                if (com.hpp.accountantpro.sync.SyncManager.canRunCloudSync(ctx) && warning!=R.string.reset_shift)
                    warningDialog.setNeutralButton(R.string.sync_exit,(d,w)->syncExit(host,stopWatcher));
                warningDialog.show();
            });
        });
    }

    // Previous versions removed session keys without erasing Room. No account may inherit these rows.
    private static void syncExit(Activity host,Runnable stopWatcher) {
        String cid=NotificationHelper.company(host),uid=NotificationHelper.uid();
        var wait=new MaterialAlertDialogBuilder(host).setMessage(R.string.sync_exit_wait)
                .setCancelable(false).show();
        AppExecutors.get().io().execute(()->{
            boolean ready=false;
            try {
                AppDatabase db=AppDatabase.getDatabase(host.getApplicationContext());
                var actor=SessionManager.getInstance(host).getCurrentUser();
                ready=actor!=null && NotificationHelper.active(host,cid,uid)
                        && com.hpp.accountantpro.sync.CloudSyncEngine.flushBeforeLogout(host)
                        && !SyncScopeHelper.hasAnyUnsyncedRecordsSync(db)
                        && !db.reportsDao().hasLocalInvoiceDrafts()
                        && db.shiftDao().getOpenShiftForUserSync(actor.id)==null;
            } catch (RuntimeException ignored) { /* Keep local data on failure. */ }
            boolean success=ready;
            host.runOnUiThread(()->{
                if (host.isFinishing() || host.isDestroyed()) return;
                wait.dismiss();
                if (success && NotificationHelper.active(host,cid,uid)) {
                    stopWatcher.run();
                    begin(host,true);
                } else {
                    FeedbackTone.play(host,true);
                    new MaterialAlertDialogBuilder(host).setMessage(R.string.sync_exit_failed)
                            .setPositiveButton(android.R.string.ok,null).show();
                }
            });
        });
    }

    public static void blockOldData(Activity host) {
        if (host.isFinishing() || host.isDestroyed()) return;
        new MaterialAlertDialogBuilder(host).setTitle(R.string.reset_old)
            .setMessage(host.getString(R.string.reset_pending)+"\n\n"+host.getString(R.string.reset_effect))
            .setCancelable(false).setNegativeButton(android.R.string.cancel,(d,w)->host.finishAffinity())
            .setPositiveButton(R.string.reset_now,(d,w)->begin(host,false)).show();
    }

    public static void begin(Activity host,boolean releaseDevice) {
        if (!resetting.compareAndSet(false,true)) return;
        Context ctx=host.getApplicationContext();
        ctx.getSharedPreferences(FILE,0).edit().putBoolean("pending",true).commit();
        AppSyncLifecycleManager.stopAllOnLogout();
        try { NotificationHelper.release(ctx); } catch (RuntimeException ignored) { /* continue local wipe */ }
        host.getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        android.widget.ProgressBar waiting=new android.widget.ProgressBar(host);
        host.setContentView(waiting,new android.widget.FrameLayout.LayoutParams(
                android.view.ViewGroup.LayoutParams.WRAP_CONTENT,android.view.ViewGroup.LayoutParams.WRAP_CONTENT,
                android.view.Gravity.CENTER));
        AtomicBoolean finished=new AtomicBoolean();
        Runnable erase=()->{
            if (!finished.compareAndSet(false,true)) return;
            try {
                // Android terminates this process and clears Room, WAL, preferences, jobs and Firestore caches.
                if (ctx.getSystemService(ActivityManager.class).clearApplicationUserData()) return;
            } catch (RuntimeException ignored) {}
            resetting.set(false);
            if (!host.isFinishing() && !host.isDestroyed()) {
                host.getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
                new MaterialAlertDialogBuilder(host).setMessage(R.string.reset_failed).setCancelable(false)
                    .setPositiveButton(android.R.string.ok,(d,w)->host.finishAffinity()).show();
            }
        };
        if (!releaseDevice) { erase.run(); return; }
        Handler main=new Handler(Looper.getMainLooper());
        main.postDelayed(erase,5000);
        try {
            CloudAuthRepository.unregisterCurrentDeviceOnLogout(ctx,(ok,error)->main.post(erase));
        } catch (RuntimeException ignored) { erase.run(); }
    }
}
