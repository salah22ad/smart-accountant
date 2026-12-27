package com.hpp.accountantpro.ui.auth;

import android.os.Bundle;
import android.util.Patterns;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;

/**
 * شيت تسجيل الدخول / إنشاء الحساب / استعادة كلمة المرور عبر البريد الإلكتروني
 * (مع تحقق كامل من الاسم، البريد، كلمة المرور، وتطابق تأكيد كلمة المرور كما في تطبيق محفظتي).
 */
public class EmailAuthBottomSheet extends ExpressiveBottomSheetDialogFragment {

    public interface EmailAuthListener {
        void onEmailSignIn(@NonNull String email, @NonNull String password);
        void onEmailRegister(@NonNull String fullName, @NonNull String email, @NonNull String password);
        void onPasswordReset(@NonNull String email);
    }

    private static final int MODE_SIGN_IN = 0;
    private static final int MODE_REGISTER = 1;
    private static final int MODE_RESET = 2;

    private int currentMode = MODE_SIGN_IN;
    private EmailAuthListener listener;

    public static EmailAuthBottomSheet newInstance() {
        return new EmailAuthBottomSheet();
    }

    public void setEmailAuthListener(@Nullable EmailAuthListener listener) {
        this.listener = listener;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_email_auth;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View contentView, @Nullable Bundle savedInstanceState) {
        TextView tvTitle = contentView.findViewById(R.id.tvEmailSheetTitle);
        TextView tvSubtitle = contentView.findViewById(R.id.tvEmailSheetSubtitle);
        View layoutModeTabs = contentView.findViewById(R.id.layoutEmailModeTabs);
        TextView tabSignIn = contentView.findViewById(R.id.tabSignIn);
        TextView tabRegister = contentView.findViewById(R.id.tabRegister);

        TextInputLayout tilOwnerName = contentView.findViewById(R.id.tilSheetOwnerName);
        TextInputEditText etOwnerName = contentView.findViewById(R.id.etSheetOwnerName);
        TextInputLayout tilEmail = contentView.findViewById(R.id.tilSheetEmail);
        TextInputEditText etEmail = contentView.findViewById(R.id.etSheetEmail);
        TextInputLayout tilPassword = contentView.findViewById(R.id.tilSheetPassword);
        TextInputEditText etPassword = contentView.findViewById(R.id.etSheetPassword);
        TextInputLayout tilConfirmPassword = contentView.findViewById(R.id.tilSheetConfirmPassword);
        TextInputEditText etConfirmPassword = contentView.findViewById(R.id.etSheetConfirmPassword);

        MaterialButton btnForgot = contentView.findViewById(R.id.btnSheetForgotPassword);
        MaterialButton btnSubmit = contentView.findViewById(R.id.btnSheetSubmit);
        progress=new com.hpp.accountantpro.utils.ButtonProgress(btnSubmit);
        MaterialButton btnBackToLogin = contentView.findViewById(R.id.btnBackToLogin);

        Runnable renderMode = () -> {
            int white = ContextCompat.getColor(requireContext(), android.R.color.white);
            int muted = ContextCompat.getColor(requireContext(), R.color.secondary_text_color);

            tilOwnerName.setError(null);
            tilEmail.setError(null);
            tilPassword.setError(null);
            tilConfirmPassword.setError(null);

            if (currentMode == MODE_RESET) {
                tvTitle.setText(R.string.reset_password_title);
                tvSubtitle.setText(R.string.reset_password_hint);
                layoutModeTabs.setVisibility(View.GONE);
                tilOwnerName.setVisibility(View.GONE);
                tilPassword.setVisibility(View.GONE);
                tilConfirmPassword.setVisibility(View.GONE);
                btnForgot.setVisibility(View.GONE);
                btnSubmit.setText(R.string.send_reset_link);
                btnBackToLogin.setVisibility(View.VISIBLE);
            } else {
                boolean isRegister = (currentMode == MODE_REGISTER);
                tvTitle.setText(R.string.continue_with_email);
                tvSubtitle.setText(R.string.email_sheet_subtitle);
                layoutModeTabs.setVisibility(View.VISIBLE);

                tabSignIn.setBackgroundResource(isRegister ? android.R.color.transparent : R.drawable.bg_currency_pill_selected);
                tabSignIn.setTextColor(isRegister ? muted : white);
                tabRegister.setBackgroundResource(isRegister ? R.drawable.bg_currency_pill_selected : android.R.color.transparent);
                tabRegister.setTextColor(isRegister ? white : muted);

                tilOwnerName.setVisibility(isRegister ? View.VISIBLE : View.GONE);
                tilPassword.setVisibility(View.VISIBLE);
                tilConfirmPassword.setVisibility(isRegister ? View.VISIBLE : View.GONE);
                btnForgot.setVisibility(isRegister ? View.GONE : View.VISIBLE);
                btnSubmit.setText(isRegister ? R.string.create_new_account : R.string.login);
                btnBackToLogin.setVisibility(View.GONE);
            }
        };

        tabSignIn.setOnClickListener(v -> {
            currentMode = MODE_SIGN_IN;
            renderMode.run();
        });
        tabRegister.setOnClickListener(v -> {
            currentMode = MODE_REGISTER;
            renderMode.run();
        });
        btnForgot.setOnClickListener(v -> {
            currentMode = MODE_RESET;
            renderMode.run();
        });
        btnBackToLogin.setOnClickListener(v -> {
            currentMode = MODE_SIGN_IN;
            renderMode.run();
        });

        btnSubmit.setOnClickListener(v -> {
            if (signingIn) return;
            tilOwnerName.setError(null);
            tilEmail.setError(null);
            tilPassword.setError(null);
            tilConfirmPassword.setError(null);

            String email = etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
            String pass = etPassword.getText() != null ? etPassword.getText().toString().trim() : "";
            String confirmPass = etConfirmPassword.getText() != null ? etConfirmPassword.getText().toString().trim() : "";
            String ownerName = etOwnerName.getText() != null ? etOwnerName.getText().toString().trim() : "";

            if (currentMode == MODE_REGISTER && ownerName.isEmpty()) {
                tilOwnerName.setError(getString(R.string.err_required));
                return;
            }

            if (email.isEmpty() || !Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
                tilEmail.setError(getString(R.string.err_invalid_email));
                return;
            }

            if (currentMode == MODE_RESET) {
                dismiss();
                if (listener != null) listener.onPasswordReset(email);
                return;
            }

            if (pass.length() < 6) {
                tilPassword.setError(getString(R.string.err_weak_password));
                return;
            }

            if (currentMode == MODE_REGISTER && !pass.equals(confirmPass)) {
                tilConfirmPassword.setError(getString(R.string.err_password_mismatch));
                return;
            }

            if (listener != null) {
                if (currentMode == MODE_REGISTER) {
                    dismiss();
                    listener.onEmailRegister(ownerName, email, pass);
                } else {
                    listener.onEmailSignIn(email, pass);
                }
            }
        });

        renderMode.run();
    }

    private com.hpp.accountantpro.utils.ButtonProgress progress;
    private boolean signingIn;
    void lockSignIn(boolean lock) {
        if (progress==null || getDialog()==null) return;
        signingIn=lock;
        progress.busy(lock);
        setCancelable(!lock);
        android.view.Window window=getDialog().getWindow();
        if (window==null) return;
        int flag=android.view.WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE;
        if (lock) {
            androidx.core.view.WindowCompat.getInsetsController(window,window.getDecorView()).hide(androidx.core.view.WindowInsetsCompat.Type.ime());
            window.addFlags(flag);
        } else window.clearFlags(flag);
    }
}
