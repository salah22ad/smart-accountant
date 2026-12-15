package com.hpp.accountantpro.utils;

import android.content.Context;
import android.content.pm.PackageManager;

import com.google.android.gms.common.ConnectionResult;
import com.google.android.gms.common.GoogleApiAvailability;

/**
 * أداة فحص توفر خدمات جوجل (Google Mobile Services) على الجهاز بأمان تام،
 * مع التمييز بين الأجهزة التي تحتاج تحديثاً للخدمات والأجهزة الخالية من GMS تماماً.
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

    public static boolean isUserResolvable(Context context) {
        if (context == null) return false;
        try {
            int result = getGmsStatusCode(context);
            return result != ConnectionResult.SUCCESS
                    && GoogleApiAvailability.getInstance().isUserResolvableError(result);
        } catch (Throwable t) {
            return false;
        }
    }

    /**
     * يعيد true إذا كانت خدمات Google Play متاحة أو قابلة للتحديث/التفعيل على الجهاز،
     * أو كانت الحزمة com.google.android.gms مثبتة على الجهاز.
     */
    public static boolean canShowGoogleSignIn(Context context) {
        if (context == null) return false;
        int status = getGmsStatusCode(context);
        if (status == ConnectionResult.SUCCESS) return true;
        try {
            if (GoogleApiAvailability.getInstance().isUserResolvableError(status)) {
                return true;
            }
            context.getApplicationContext().getPackageManager().getPackageInfo("com.google.android.gms", 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        } catch (Throwable t) {
            return false;
        }
    }
}
