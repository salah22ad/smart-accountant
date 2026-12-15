package com.hpp.accountantpro.utils;

import android.app.Activity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;

/**
 * نقطة الربط المركزية لنظام المساعدة التفاعلية (Animated HTML Guides).
 * يربط كل شاشة بمعرّفها الفريد (screenKey) لتشغيل صفحة HTML التفاعلية المطابقة لها
 * فور الانتهاء من التطوير والتصميمات النهائية لجميع الشاشات.
 */
public class ScreenHelpHelper {

    public static void showHelpForScreen(@NonNull Activity activity, @NonNull String screenKey, @Nullable CharSequence screenTitle) {
        if (activity.isFinishing()) return;
        String displayTitle = (screenTitle != null && screenTitle.length() > 0)
                ? screenTitle.toString()
                : screenKey;

        new MaterialAlertDialogBuilder(activity)
                .setTitle(R.string.help_interactive_title)
                .setIcon(R.drawable.ic_help_interactive)
                .setMessage(activity.getString(R.string.help_interactive_placeholder_msg, displayTitle))
                .setPositiveButton(R.string.close, null)
                .show();
    }
}
