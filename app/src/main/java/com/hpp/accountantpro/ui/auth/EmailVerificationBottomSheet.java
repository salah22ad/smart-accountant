package com.hpp.accountantpro.ui.auth;

import android.os.Bundle;
import android.os.CountDownTimer;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;

/**
 * شيت التحقق التلقائي من تفعيل البريد الإلكتروني (مطابق لمنطق تطبيق محفظتي):
 * يفحص `user.reload()` تلقائياً كل 3 ثوانٍ ويدخل المستخدم فوراً بمجرد الضغط على رابط التفعيل،
 * مع عدّاد تنازلي 60 ثانية لإعادة إرسال الرابط وزر فحص فوري وزر إلغاء آمن.
 */
public class EmailVerificationBottomSheet extends ExpressiveBottomSheetDialogFragment {

    public interface VerificationListener {
        void onEmailVerified(@NonNull FirebaseUser verifiedUser);
        void onVerificationCancelled();
    }

    private static final String ARG_EMAIL = "arg_email";
    private static final long POLL_INTERVAL_MS = 3000L;

    private VerificationListener listener;
    private final Handler pollHandler = new Handler(Looper.getMainLooper());
    private CountDownTimer resendTimer;
    private MaterialButton btnResend;
    private boolean isDispatched = false;

    private final Runnable pollRunnable = this::checkVerificationSilently;

    public static EmailVerificationBottomSheet newInstance(@NonNull String email) {
        EmailVerificationBottomSheet sheet = new EmailVerificationBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_EMAIL, email);
        sheet.setArguments(args);
        return sheet;
    }

    public void setVerificationListener(@Nullable VerificationListener listener) {
        this.listener = listener;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_email_verification;
    }

    @Override
    protected boolean isSheetCancelable() {
        return false;
    }

    @Override
    protected boolean isSheetDraggable() {
        return false;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View contentView, @Nullable Bundle savedInstanceState) {
        String email = getArguments() != null ? getArguments().getString(ARG_EMAIL, "") : "";

        TextView tvMsg = contentView.findViewById(R.id.tvVerifyEmailMessage);
        tvMsg.setText(getString(R.string.verify_email_subtitle, email));

        MaterialButton btnCheckNow = contentView.findViewById(R.id.btnCheckVerifyNow);
        btnResend = contentView.findViewById(R.id.btnResendVerify);
        MaterialButton btnCancel = contentView.findViewById(R.id.btnCancelVerify);

        btnCheckNow.setOnClickListener(v -> checkVerificationExplicitly());
        btnResend.setOnClickListener(v -> resendLink());
        btnCancel.setOnClickListener(v -> {
            stopTimers();
            dismissAllowingStateLoss();
            if (listener != null) listener.onVerificationCancelled();
        });

        startResendCountdown();
        pollHandler.postDelayed(pollRunnable, POLL_INTERVAL_MS);
    }

    private void checkVerificationSilently() {
        if (!isAdded() || isDispatched) return;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        user.reload().addOnCompleteListener(task -> {
            if (!isAdded() || isDispatched) return;
            FirebaseUser refreshed = FirebaseAuth.getInstance().getCurrentUser();
            if (refreshed != null && refreshed.isEmailVerified()) {
                dispatchSuccess(refreshed);
            } else {
                pollHandler.postDelayed(pollRunnable, POLL_INTERVAL_MS);
            }
        });
    }

    private void checkVerificationExplicitly() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;

        user.reload().addOnCompleteListener(task -> {
            if (!isAdded() || isDispatched) return;
            FirebaseUser refreshed = FirebaseAuth.getInstance().getCurrentUser();
            if (refreshed != null && refreshed.isEmailVerified()) {
                dispatchSuccess(refreshed);
            } else {
                Toast.makeText(requireContext(), R.string.msg_email_not_verified_yet, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void resendLink() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        btnResend.setEnabled(false);
        user.sendEmailVerification()
                .addOnSuccessListener(unused -> {
                    if (isAdded()) {
                        Toast.makeText(requireContext(), R.string.msg_verification_resent, Toast.LENGTH_SHORT).show();
                        startResendCountdown();
                    }
                })
                .addOnFailureListener(e -> {
                    if (isAdded()) {
                        btnResend.setEnabled(true);
                        Toast.makeText(requireContext(), getString(R.string.err_generic, e.getMessage()), Toast.LENGTH_SHORT).show();
                    }
                });
    }

    private void startResendCountdown() {
        if (resendTimer != null) resendTimer.cancel();
        btnResend.setEnabled(false);
        resendTimer = new CountDownTimer(60_000L, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                if (isAdded() && btnResend != null) {
                    long sec = Math.max(1L, millisUntilFinished / 1000L);
                    btnResend.setText(getString(R.string.resend_countdown_label, sec));
                }
            }

            @Override
            public void onFinish() {
                if (isAdded() && btnResend != null) {
                    btnResend.setEnabled(true);
                    btnResend.setText(R.string.btn_resend_verification);
                }
            }
        }.start();
    }

    private void dispatchSuccess(@NonNull FirebaseUser user) {
        if (isDispatched) return;
        isDispatched = true;
        stopTimers();
        Toast.makeText(requireContext(), R.string.msg_email_verified_success, Toast.LENGTH_SHORT).show();
        dismissAllowingStateLoss();
        if (listener != null) {
            listener.onEmailVerified(user);
        }
    }

    private void stopTimers() {
        pollHandler.removeCallbacksAndMessages(null);
        if (resendTimer != null) {
            resendTimer.cancel();
            resendTimer = null;
        }
    }

    @Override
    public void onDestroyView() {
        stopTimers();
        super.onDestroyView();
    }
}
