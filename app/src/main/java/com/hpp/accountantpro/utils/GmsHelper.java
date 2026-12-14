package com.hpp.accountantpro.utils;

import android.content.Context;
import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;

/**
 * أداة فحص توفر خدمات جوجل (Google Mobile Services) على الجهاز بأمان تام.
 */
public class GmsHelper {

    public static boolean isGmsAvailable(Context context) {
        if (context == null) return false;
        try {
            int result = GoogleApiAvailability.getInstance()
                    .isGooglePlayServicesAvailable(context.getApplicationContext());
            boolean available = (result == ConnectionResult.SUCCESS);
            PrefsManager.getInstance(context).saveBoolean(PrefsManager.KEY_GMS_AVAILABLE, available);
            return available;
        } catch (Throwable t) {
            PrefsManager.getInstance(context).saveBoolean(PrefsManager.KEY_GMS_AVAILABLE, false);
            return false;
        }
    }
}
