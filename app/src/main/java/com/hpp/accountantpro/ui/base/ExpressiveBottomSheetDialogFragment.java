package com.hpp.accountantpro.ui.base;

import android.app.Dialog;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;

import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.utils.AppFontHelper;

/**
 * الكلاس الأساسي الموحّد لجميع الشيتات التفاعلية (Android 17 Material 3 Expressive).
 * يوفر مركزياً:
 * 1. مقبض السحب العلوي وحواف دائرية 28dp مطابقة لصفحة الرؤية.
 * 2. فتح تلقائي بحالة EXPANDED وتوافق كامل مع لوحة المفاتيح و Edge-to-Edge.
 * 3. توريث تلقائي لنظام الخطوط الموحّد (AppFontHelper).
 */
public abstract class ExpressiveBottomSheetDialogFragment extends BottomSheetDialogFragment {

    @LayoutRes
    protected abstract int getContentLayoutRes();

    protected void onSheetViewCreated(@NonNull View contentView, @Nullable Bundle savedInstanceState) {
    }

    protected boolean isSheetCancelable() {
        return true;
    }

    protected boolean isSheetDraggable() {
        return true;
    }

    @Override
    public int getTheme() {
        return R.style.Theme_AccountantPro_ExpressiveBottomSheet;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        setCancelable(isSheetCancelable());
        dialog.setCanceledOnTouchOutside(isSheetCancelable());
        dialog.setOnShowListener(d -> {
            BottomSheetDialog bsd = (BottomSheetDialog) d;
            FrameLayout bottomSheet = bsd.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundResource(android.R.color.transparent);
                BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setSkipCollapsed(true);
                behavior.setDraggable(isSheetDraggable());
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
            }
            Window window = bsd.getWindow();
            if (window != null) {
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            }
        });
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View shell = inflater.inflate(R.layout.layout_expressive_sheet_shell, container, false);
        FrameLayout contentContainer = shell.findViewById(R.id.expressiveSheetContentContainer);
        inflater.inflate(getContentLayoutRes(), contentContainer, true);
        return shell;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        final int baseBottomPadding = view.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(view, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.navigationBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), baseBottomPadding + sys.bottom);
            return insets;
        });

        FrameLayout contentContainer = view.findViewById(R.id.expressiveSheetContentContainer);
        View contentView = (contentContainer != null && contentContainer.getChildCount() > 0)
                ? contentContainer.getChildAt(0)
                : view;

        onSheetViewCreated(contentView, savedInstanceState);
        AppFontHelper.applyFontToViewTree(requireContext(), view);
    }
}
