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
import androidx.core.view.WindowCompat;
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
 * 2. حركة سلسة ودقيقة مع لوحة المفاتيح (IME) بدون أي طبقة بيضاء تغطي الحقول:
 *    عبر تعطيل التحجيم المزدوج للنافذة (`SOFT_INPUT_ADJUST_NOTHING`) ورفع `design_bottom_sheet`
 *    بهامش سفلي يساوي ارتفاع لوحة المفاتيح مع تقييد `maxHeight` بالمساحة المتاحة فوقها.
 * 3. توريث تلقائي لنظام الخطوط الموحّد (`AppFontHelper` — خط Cairo).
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
            Window window = bsd.getWindow();
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false);
                window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING);
            }

            View coordinator = bsd.findViewById(com.google.android.material.R.id.coordinator);
            FrameLayout bottomSheet = bsd.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            View sheetRoot = getView();

            if (bottomSheet != null) {
                bottomSheet.setBackgroundResource(android.R.color.transparent);
                BottomSheetBehavior<FrameLayout> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setSkipCollapsed(true);
                behavior.setDraggable(isSheetDraggable());
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);

                final int baseRootBottomPad = sheetRoot != null ? sheetRoot.getPaddingBottom() : 0;
                final int topGapPx = Math.round(12f * getResources().getDisplayMetrics().density);

                View targetForInsets = coordinator != null ? coordinator : bottomSheet;
                ViewCompat.setOnApplyWindowInsetsListener(targetForInsets, (v, insets) -> {
                    Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
                    Insets nav = insets.getInsets(WindowInsetsCompat.Type.navigationBars());
                    Insets topBars = insets.getInsets(
                            WindowInsetsCompat.Type.statusBars() | WindowInsetsCompat.Type.displayCutout()
                    );

                    int imeBottom = ime.bottom;
                    int navBottom = nav.bottom;
                    int statusTop = topBars.top;

                    // نرفع حاوية الشيت فوق لوحة المفاتيح عبر bottomMargin خارجي (وليس padding داخلي أبيض!)
                    ViewGroup.LayoutParams lp = bottomSheet.getLayoutParams();
                    if (lp instanceof ViewGroup.MarginLayoutParams) {
                        ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                        if (mlp.bottomMargin != imeBottom || mlp.topMargin != statusTop + topGapPx) {
                            mlp.bottomMargin = imeBottom;
                            mlp.topMargin = statusTop + topGapPx;
                            bottomSheet.setLayoutParams(mlp);
                        }
                    }

                    // نضيف حشو شريط التنقل السفلي فقط عندما تكون لوحة المفاتيح مغلقة
                    if (sheetRoot != null) {
                        int desiredBottomPad = baseRootBottomPad + (imeBottom > 0 ? 0 : navBottom);
                        if (sheetRoot.getPaddingBottom() != desiredBottomPad) {
                            sheetRoot.setPadding(
                                    sheetRoot.getPaddingLeft(),
                                    sheetRoot.getPaddingTop(),
                                    sheetRoot.getPaddingRight(),
                                    desiredBottomPad
                            );
                        }
                    }

                    // تقييد أقصى ارتفاع للشيت بالمساحة المتاحة فوق لوحة المفاتيح ليمرر بسلاسة دون قص الحقول
                    int hostHeight = v.getHeight();
                    if (hostHeight <= 0) {
                        hostHeight = getResources().getDisplayMetrics().heightPixels;
                    }
                    int availableHeight = hostHeight - statusTop - imeBottom - topGapPx;
                    if (availableHeight > 200) {
                        behavior.setMaxHeight(availableHeight);
                    }

                    if (imeBottom > 0) {
                        bottomSheet.post(() -> behavior.setState(BottomSheetBehavior.STATE_EXPANDED));
                    }

                    return WindowInsetsCompat.CONSUMED;
                });
                ViewCompat.requestApplyInsets(targetForInsets);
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
    }
}
