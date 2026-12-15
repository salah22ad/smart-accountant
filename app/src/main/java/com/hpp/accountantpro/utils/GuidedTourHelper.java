package com.hpp.accountantpro.utils;

import android.app.Activity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;

/**
 * جولة تعريفية تفاعلية خفيفة من 5 خطوات تظهر مرة واحدة فقط عند أول وصول للرئيسية،
 * وتتضمن التعريف بأيقونة المساعدة التفاعلية الموجودة أعلى كل شاشة.
 */
public class GuidedTourHelper {

    public static void showIfNeeded(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        PrefsManager prefs = PrefsManager.getInstance(activity);
        if (prefs.getBoolean(PrefsManager.KEY_TOUR_DONE, false)) return;
        showStep(activity, prefs, 0);
    }

    private static void showStep(Activity activity, PrefsManager prefs, int step) {
        if (activity.isFinishing()) return;

        int[] titles = {
                R.string.tour_welcome_title,
                R.string.tour_sales_title,
                R.string.tour_partners_title,
                R.string.tour_help_title,
                R.string.tour_ready_title
        };
        int[] messages = {
                R.string.tour_welcome_msg,
                R.string.tour_sales_msg,
                R.string.tour_partners_msg,
                R.string.tour_help_msg,
                R.string.tour_ready_msg
        };
        int[] icons = {
                R.drawable.ic_app_logo,
                R.drawable.ic_point_of_sale,
                R.drawable.ic_group,
                R.drawable.ic_help_interactive,
                R.drawable.ic_verified_user
        };

        boolean isLast = (step == titles.length - 1);

        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(activity)
                .setTitle(titles[step])
                .setMessage(messages[step])
                .setIcon(icons[step])
                .setCancelable(false)
                .setPositiveButton(isLast ? R.string.btn_finish_tour : R.string.btn_next, (d, w) -> {
                    if (isLast) {
                        prefs.saveBoolean(PrefsManager.KEY_TOUR_DONE, true);
                    } else {
                        showStep(activity, prefs, step + 1);
                    }
                });

        if (!isLast) {
            builder.setNegativeButton(R.string.btn_skip_tour, (d, w) ->
                    prefs.saveBoolean(PrefsManager.KEY_TOUR_DONE, true));
        }

        builder.show();
    }
}
