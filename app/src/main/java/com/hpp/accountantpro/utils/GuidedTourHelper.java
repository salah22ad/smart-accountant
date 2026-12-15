package com.hpp.accountantpro.utils;

import androidx.fragment.app.FragmentActivity;

import com.hpp.accountantpro.ui.onboarding.GuidedTourBottomSheet;

/**
 * مساعد إطلاق الجولة التعريفية التعبيرية (GuidedTourBottomSheet) مرة واحدة فقط عند أول تشغيل.
 */
public class GuidedTourHelper {

    private static final String TAG_GUIDED_TOUR = "sheet_guided_tour";

    public static void showIfNeeded(FragmentActivity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        PrefsManager prefs = PrefsManager.getInstance(activity);
        if (!prefs.getBoolean(PrefsManager.KEY_ONBOARDING_DONE, false)) return;
        if (prefs.getBoolean(PrefsManager.KEY_TOUR_DONE, false)) return;
        if (activity.getSupportFragmentManager().findFragmentByTag(TAG_GUIDED_TOUR) != null) return;

        GuidedTourBottomSheet.newInstance()
                .show(activity.getSupportFragmentManager(), TAG_GUIDED_TOUR);
    }
}
