package com.hpp.accountantpro.ui.base;

import android.app.Dialog;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.utils.AppFontHelper;

/**
 * الكلاس الأساسي الموحّد لجميع الشيتات التفاعلية (Android 17 Material 3 Expressive).
 * يعتمد السلوك القياسي النظيف لـ Material BottomSheetDialog دون أي تدخل برمجي يدوي
 * بحركة لوحة المفاتيح أو الهوامش؛ مما يضمن ارتفاع الشيت تلقائياً فوق الكيبورد وبقاء أزراره
 * واضحة بالكامل فوق شريط التنقل (مطابق تماماً لتجربة تطبيق محفظتي).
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
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
                BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
                behavior.setDraggable(isSheetDraggable());
            }
            if (isAdded()) {
                AppFontHelper.applyFontToDialog(requireContext(), bsd);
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
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(shell, (view, insets) -> {
            int keyboard = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.ime()).bottom;
            int nav = insets.getInsets(androidx.core.view.WindowInsetsCompat.Type.navigationBars()).bottom;
            view.setPadding(0, view.getPaddingTop(), 0, Math.max(0, keyboard - nav));
            return insets;
        });
        FrameLayout contentContainer = shell.findViewById(R.id.expressiveSheetContentContainer);
        inflater.inflate(getContentLayoutRes(), contentContainer, true);
        return shell;
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        FrameLayout contentContainer = view.findViewById(R.id.expressiveSheetContentContainer);
        View contentView = (contentContainer != null && contentContainer.getChildCount() > 0)
                ? contentContainer.getChildAt(0)
                : view;

        onSheetViewCreated(contentView, savedInstanceState);
        AppFontHelper.applyFontToViewTree(requireContext(), view);
        com.hpp.accountantpro.utils.NumericInputHelper.applyToViewTree(requireContext(), view);
        com.hpp.accountantpro.utils.InputHintHelper.applyToViewTree(requireContext(), view);
    }
}
