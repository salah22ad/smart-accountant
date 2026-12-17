package com.hpp.accountantpro.utils;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.gson.Gson;
import com.hpp.accountantpro.data.entities.User;

public class SessionManager {
    private static SessionManager instance;
    private final SharedPreferences prefs;
    private User currentUser;
    private final PrefsManager appPrefs;

    private static final String PREF_NAME = "AppSession";
    private static final String KEY_USER_DATA = "current_user_data";
    private static final String KEY_IS_PRO = "is_pro_version"; // حالة الاشتراك

    private SessionManager(Context context) {
        prefs = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
        appPrefs = new PrefsManager(context);
        loadUserFromPrefs();
    }

    public static synchronized SessionManager getInstance(Context context) {
        if (instance == null) {
            instance = new SessionManager(context.getApplicationContext());
        }
        return instance;
    }

    public void loginUser(User user) {
        this.currentUser = user;
        // حفظ كائن المستخدم كاملاً كـ JSON (يعتمد على User ProGuard rules)
        String userJson = new Gson().toJson(user);
        prefs.edit().putString(KEY_USER_DATA, userJson).apply();
    }

    public void logout() {
        this.currentUser = null;
        prefs.edit().remove(KEY_USER_DATA).apply();
    }

    public User getCurrentUser() {
        return currentUser;
    }

    public boolean isLoggedIn() {
        return currentUser != null;
    }

    private void loadUserFromPrefs() {
        String json = prefs.getString(KEY_USER_DATA, null);
        if (json != null) {
            try {
                currentUser = new Gson().fromJson(json, User.class);
            } catch (Exception e) {
                e.printStackTrace();
                logout(); // بيانات فاسدة، خروج
            }
        }
    }

    // --- منطق الترخيص والميزات المدفوعة ---

    public boolean isProVersion() {
        return prefs.getBoolean(KEY_IS_PRO, false);
    }

    public void activateProVersion() {
        prefs.edit().putBoolean(KEY_IS_PRO, true).apply();
    }

    // هل ميزة السيرفر المحلي متاحة؟ (حصري للنسخة المدفوعة)
    public boolean isLocalServerFeatureUnlocked() {
        return isProVersion();
    }
    
    // قراءة إعدادات المزامنة
    public boolean isLocalServerEnabled() {
        return isProVersion() && appPrefs.getBoolean(PrefsManager.KEY_ENABLE_LOCAL_SYNC, false);
    }
    
    public boolean isCloudSyncEnabled() {
        String authType = appPrefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
        String companyId = appPrefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");
        if ("GUEST".equals(authType) || companyId.trim().isEmpty()) {
            return false;
        }
        return appPrefs.getBoolean(PrefsManager.KEY_ENABLE_CLOUD_SYNC, true);
    }
}