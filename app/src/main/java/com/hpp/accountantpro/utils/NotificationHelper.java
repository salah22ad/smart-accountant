package com.hpp.accountantpro.utils;

import android.content.Context;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.AppNotification;
import com.hpp.accountantpro.data.entities.User;
import java.util.concurrent.Executors;

public class NotificationHelper {

    // 1. إرسال إشعار من المدير للجميع
    public static void sendBroadcastNotification(Context context, String title, String message) {
        AppNotification notif = new AppNotification(title, message, "ALL", "INFO");
        saveAndPush(context, notif);
    }

    // 2. إشعار للمدير عند دخول موظف
    public static void notifyAdminUserLogin(Context context, User user) {
        String title = "تسجيل دخول";
        String message = "قام الموظف " + user.fullName + " بالدخول للنظام.";
        AppNotification notif = new AppNotification(title, message, "ADMIN", "ALERT");
        saveAndPush(context, notif);
    }

    // 3. إشعار للمدير عند حفظ فاتورة
    public static void notifyAdminTransaction(Context context, String action, String amount) {
        User currentUser = SessionManager.getInstance(context).getCurrentUser();
        String title = "عملية جديدة: " + action;
        String message = "قام " + currentUser.fullName + " بعملية بقيمة " + amount;
        AppNotification notif = new AppNotification(title, message, "ADMIN", "TRANSACTION");
        saveAndPush(context, notif);
    }

    private static void saveAndPush(Context context, AppNotification notification) {
        // حفظ محلي
        Executors.newSingleThreadExecutor().execute(() -> {
            // AppDatabase.getDatabase(context).notificationDao().insert(notification);
            // هنا يتم استدعاء دالة الإرسال للسيرفر (Firebase Cloud Functions)
            // sendToCloud(notification);
        });
    }
}