package com.hpp.accountantpro.utils;

import android.content.Context;

import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;

/**
 * أداة فحص صارم لتوفر خدمات جوجل (Google Mobile Services) على الجهاز.
 * تعيد true فقط عندما تكون خدمات Google Play مثبتة ونشطة فعلياً (ConnectionResult.SUCCESS)،
 * حتى يتم إخفاء زر الدخول بجوجل تلقائياً على الأجهزة التي لا تدعم خدمات جوجل (مثل هواوي).
 */
public class GmsHelper {

    public static int getGmsStatusCode(Context context) {
        if (context == null) return ConnectionResult.SERVICE_MISSING;
        try {
            return GoogleApiAvailability.getInstance()
                    .isGooglePlayServicesAvailable(context.getApplicationContext());
        } catch (Throwable t) {
            return ConnectionResult.SERVICE_MISSING;
        }
    }

    public static boolean isGmsAvailable(Context context) {
        if (context == null) return false;
        int result = getGmsStatusCode(context);
        boolean available = (result == ConnectionResult.SUCCESS);
        PrefsManager.getInstance(context).saveBoolean(PrefsManager.KEY_GMS_AVAILABLE, available);
        return available;
    }
}
