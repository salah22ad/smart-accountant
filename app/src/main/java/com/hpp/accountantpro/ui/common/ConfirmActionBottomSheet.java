package com.hpp.accountantpro.ui.common;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;

/**
 * شيت تأكيد تعبيري قابل لإعادة الاستخدام عبر كامل التطبيق (بديل عصري عن AlertDialog التأكيد).
 */
public class ConfirmActionBottomSheet extends ExpressiveBottomSheetDialogFragment {

    public interface OnConfirmListener {
        void onConfirmed();
    }

    private static final String ARG_TITLE = "arg_title";
    private static final String ARG_MESSAGE = "arg_message";
    private static final String ARG_POSITIVE = "arg_positive";
    private static final String ARG_ICON = "arg_icon";
    private static final String ARG_DESTRUCTIVE = "arg_destructive";

    private OnConfirmListener listener;

    public static ConfirmActionBottomSheet newInstance(@NonNull String title,
                                                       @NonNull String message,
                                                       @NonNull String positiveLabel,
                                                       @DrawableRes int iconRes,
                                                       boolean isDestructive) {
        ConfirmActionBottomSheet sheet = new ConfirmActionBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_TITLE, title);
        args.putString(ARG_MESSAGE, message);
        args.putString(ARG_POSITIVE, positiveLabel);
        args.putInt(ARG_ICON, iconRes);
        args.putBoolean(ARG_DESTRUCTIVE, isDestructive);
        sheet.setArguments(args);
        return sheet;
    }

    public void setOnConfirmListener(@Nullable OnConfirmListener listener) {
        this.listener = listener;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_confirm_action;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        Bundle args = getArguments();
        if (args == null) return;

        MaterialCardView cardIcon = v.findViewById(R.id.cardConfirmIcon);
        ImageView ivIcon = v.findViewById(R.id.ivConfirmIcon);
        TextView tvTitle = v.findViewById(R.id.tvConfirmTitle);
        TextView tvMessage = v.findViewById(R.id.tvConfirmMessage);
        MaterialButton btnCancel = v.findViewById(R.id.btnConfirmCancel);
        MaterialButton btnPositive = v.findViewById(R.id.btnConfirmPositive);

        boolean destructive = args.getBoolean(ARG_DESTRUCTIVE, false);
        int iconRes = args.getInt(ARG_ICON, R.drawable.ic_warning);

        tvTitle.setText(args.getString(ARG_TITLE, ""));
        tvMessage.setText(args.getString(ARG_MESSAGE, ""));
        btnPositive.setText(args.getString(ARG_POSITIVE, getString(R.string.confirm)));

        if (iconRes != 0) ivIcon.setImageResource(iconRes);

        int bgRes = destructive ? R.color.pastel_rose_bg : R.color.pastel_emerald_bg;
        int tintRes = destructive ? R.color.icon_danger : R.color.primary_color;
        cardIcon.setCardBackgroundColor(ContextCompat.getColor(requireContext(), bgRes));
        ivIcon.setColorFilter(ContextCompat.getColor(requireContext(), tintRes));
        btnPositive.setBackgroundTintList(ColorStateList.valueOf(ContextCompat.getColor(requireContext(), tintRes)));

        btnCancel.setOnClickListener(btn -> dismiss());
        btnPositive.setOnClickListener(btn -> {
            dismiss();
            if (listener != null) listener.onConfirmed();
        });
    }
}
