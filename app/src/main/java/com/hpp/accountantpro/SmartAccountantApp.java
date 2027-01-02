package com.hpp.accountantpro;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.AppFontHelper;

public class SmartAccountantApp extends Application {
    private java.lang.ref.WeakReference<Activity> foreground = new java.lang.ref.WeakReference<>(null);

    public Activity foregroundActivity() { return foreground.get(); }

    @Override
    public void onCreate() {
        super.onCreate();
        com.hpp.accountantpro.utils.CrashLogger.install(this);
        BasicActivity.applySavedThemeMode(this);

        // ضمان توريث خط Cairo على مستوى التطبيق بالكامل لكل شاشة (متوافق مع API 26+)
        registerActivityLifecycleCallbacks(new ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle savedInstanceState) {
                AppFontHelper.applyThemeFontOverlay(activity);
                if (activity.getWindow() != null) {
                    View decor = activity.getWindow().getDecorView();
                    decor.post(() -> AppFontHelper.applyFontToViewTree(activity, decor));
                }
            }

            @Override public void onActivityStarted(@NonNull Activity activity) {}
            @Override public void onActivityResumed(@NonNull Activity activity) { foreground = new java.lang.ref.WeakReference<>(activity); com.hpp.accountantpro.sync.BranchScope.guard(activity); com.hpp.accountantpro.utils.DailyConfig.onResume(activity); }
            @Override public void onActivityPaused(@NonNull Activity activity) { if (foreground.get() == activity) foreground.clear(); }
            @Override public void onActivityStopped(@NonNull Activity activity) {}
            @Override public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle outState) {}
            @Override public void onActivityDestroyed(@NonNull Activity activity) {}
        });
    }
}
