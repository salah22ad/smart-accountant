package com.hpp.accountantpro.utils;

import androidx.annotation.NonNull;
import androidx.fragment.app.FragmentActivity;

import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.CashShift;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.vouchers.ShiftOpeningBottomSheet;

/**
 * حارس فتح الوردية عند الطلب (Just-in-Time):
 * - إذا كان requireShiftOpening غير مفعّل للمستخدم يمرّ فوراً.
 * - إذا كان مفعّلاً وتوجد وردية بحالة OPEN يمرّ فوراً.
 * - غير ذلك يعرض ShiftOpeningBottomSheet وبعد الحفظ ينفّذ onReady تلقائياً.
 */
public final class ShiftGuard {

    private static final String TAG_SHEET = "ShiftOpeningBottomSheet";

    private ShiftGuard() {}

    public static void ensureOpenShift(@NonNull FragmentActivity activity,
                                       @NonNull Runnable onReady) {
        User currentUser = SessionManager.getInstance(activity).getCurrentUser();
        if (currentUser == null || !currentUser.requireShiftOpening) {
            onReady.run();
            return;
        }

        AppDatabase db = AppDatabase.getDatabase(activity.getApplicationContext());
        final String userId = currentUser.id;
        AppExecutors.get().io().execute(() -> {
            CashShift openShift = db.shiftDao().getOpenShiftForUserSync(userId);
            if (activity.isFinishing() || activity.isDestroyed()) return;
            activity.runOnUiThread(() -> {
                if (activity.isFinishing() || activity.isDestroyed()) return;
                if (openShift != null) {
                    onReady.run();
                    return;
                }
                if (activity.getSupportFragmentManager().findFragmentByTag(TAG_SHEET) != null) {
                    return;
                }
                ShiftOpeningBottomSheet sheet = ShiftOpeningBottomSheet.newInstance();
                sheet.setOnShiftOpenedListener(shift -> onReady.run());
                sheet.show(activity.getSupportFragmentManager(), TAG_SHEET);
            });
        });
    }
}
