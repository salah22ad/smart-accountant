package com.hpp.accountantpro.utils;

import android.app.Activity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.FragmentActivity;

import com.hpp.accountantpro.ui.common.ScreenHelpBottomSheet;

/**
 * نقطة الربط المركزية لنظام المساعدة التفاعلية (Animated HTML Guides).
 * يفتح ScreenHelpBottomSheet تعبيراً عن كل شاشة بمعرّفها الفريد (screenKey)
 * تمهيداً لربط صفحات assets/help/*.html التفاعلية في المرحلة النهائية (Phase E).
 */
public class ScreenHelpHelper {

    private static final String TAG_SCREEN_HELP = "sheet_screen_help";

    public static void showHelpForScreen(@NonNull Activity activity, @NonNull String screenKey, @Nullable CharSequence screenTitle) {
        if (activity.isFinishing()) return;
        String displayTitle = (screenTitle != null && screenTitle.length() > 0)
                ? screenTitle.toString()
                : screenKey;

        if (activity instanceof FragmentActivity) {
            FragmentActivity fa = (FragmentActivity) activity;
            if (fa.isDestroyed() || fa.getSupportFragmentManager().findFragmentByTag(TAG_SCREEN_HELP) != null) {
                return;
            }
            ScreenHelpBottomSheet.newInstance(screenKey, displayTitle)
                    .show(fa.getSupportFragmentManager(), TAG_SCREEN_HELP);
        }
    }
}
