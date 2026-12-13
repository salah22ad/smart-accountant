package com.hpp.accountantpro.utils;

import com.hpp.accountantpro.R;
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
        String title = context.getString(R.string.login);
        String message = context.getString(R.string.notif_user_login_msg, user.fullName);
        AppNotification notif = new AppNotification(title, message, "ADMIN", "ALERT");
        saveAndPush(context, notif);
    }

    // 3. إشعار للمدير عند حفظ فاتورة
    public static void notifyAdminTransaction(Context context, String action, String amount) {
        User currentUser = SessionManager.getInstance(context).getCurrentUser();
        String title = context.getString(R.string.notif_new_operation_title, action);
        String message = context.getString(R.string.notif_new_operation_msg, currentUser.fullName, amount);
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