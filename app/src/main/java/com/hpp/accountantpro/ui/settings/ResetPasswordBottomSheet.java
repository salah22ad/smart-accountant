package com.hpp.accountantpro.ui.settings;
import com.hpp.accountantpro.utils.AppExecutors;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.textfield.TextInputEditText;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.SecurityHelper;

import java.util.concurrent.Executors;

/**
 * شيت إعادة تعيين كلمة مرور الموظف (بديل عصري عن AlertDialog).
 */
public class ResetPasswordBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private static final String ARG_USER_ID = "arg_user_id";
    private static final String ARG_USER_LABEL = "arg_user_label";

    public static ResetPasswordBottomSheet newInstance(@NonNull String userId, @NonNull String userLabel) {
        ResetPasswordBottomSheet sheet = new ResetPasswordBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_USER_ID, userId);
        args.putString(ARG_USER_LABEL, userLabel);
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_reset_password;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View contentView, @Nullable Bundle savedInstanceState) {
        Bundle args = getArguments();
        if (args == null) return;

        String userId = args.getString(ARG_USER_ID, "");
        String userLabel = args.getString(ARG_USER_LABEL, "");

        TextView tvUserLabel = contentView.findViewById(R.id.tvResetUserLabel);
        TextInputEditText etNewPassword = contentView.findViewById(R.id.etNewPassword);
        View btnConfirm = contentView.findViewById(R.id.btnConfirmResetPassword);

        tvUserLabel.setText(userLabel);

        btnConfirm.setOnClickListener(v -> {
            String raw = etNewPassword.getText() != null ? etNewPassword.getText().toString().trim() : "";
            if (raw.length() < 6) {
                etNewPassword.setError(getString(R.string.err_weak_password));
                return;
            }
            btnConfirm.setEnabled(false);
            Context appCtx = requireContext().getApplicationContext();
            String hash = SecurityHelper.hashPassword(raw);
            AppExecutors.get().io().execute(() -> {
                var dao = AppDatabase.getDatabase(appCtx).userDao();
                var user = dao.getUserByIdSync(userId);
                if (user == null) return;
                user.passwordHash = hash;
                user.updatedAt = System.currentTimeMillis();
                Runnable persist = () -> {
                    dao.update(user);
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                        if (!isAdded()) return;
                        Toast.makeText(appCtx, R.string.msg_password_reset_done, Toast.LENGTH_SHORT).show();
                        dismissAllowingStateLoss();
                    });
                };
                if (user.isSuperAdmin || "GUEST".equals(com.hpp.accountantpro.utils.PrefsManager.getInstance(appCtx)
                        .getString(com.hpp.accountantpro.utils.PrefsManager.KEY_AUTH_TYPE, "GUEST"))) {
                    persist.run();
                    return;
                }
                com.hpp.accountantpro.data.cloud.CloudEmployeeRepository.saveEmployeeToCloud(
                        appCtx,user,user.email,user.phone,true,(status,error) -> {
                    if (status == com.hpp.accountantpro.data.cloud.CloudEmployeeRepository.SAVE_OK) {
                        AppExecutors.get().io().execute(persist);
                    } else new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                        if (!isAdded()) return;
                        btnConfirm.setEnabled(true);
                        Toast.makeText(appCtx,R.string.employee_not_registered,Toast.LENGTH_LONG).show();
                    });
                });
            });
        });
    }
}
