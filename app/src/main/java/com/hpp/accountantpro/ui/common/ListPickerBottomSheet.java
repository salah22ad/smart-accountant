package com.hpp.accountantpro.ui.common;

import android.content.Context;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;

/**
 * P2-6 مرحلة 1: مُنتقي قائمة عام قابل لإعادة الاستخدام (Sheet-First)
 * ليُستخدم في: مصدر صورة المنتج، الوحدة المخصصة، اختيار الصنف/الفاتورة في الباركود، اختيار الشريك.
 */
public class ListPickerBottomSheet extends ExpressiveBottomSheetDialogFragment {

    public interface OnPickListener { void onPick(int index, String label); }

    private String title;
    private String[] options;
    private OnPickListener listener;

    public static ListPickerBottomSheet newInstance(@NonNull String title, @NonNull String[] options) {
        ListPickerBottomSheet f = new ListPickerBottomSheet();
        Bundle args = new Bundle();
        args.putString("title", title);
        args.putStringArray("options", options);
        f.setArguments(args);
        return f;
    }

    public ListPickerBottomSheet setOnPickListener(@Nullable OnPickListener l) {
        this.listener = l;
        return this;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_list_picker;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View contentView, @Nullable Bundle savedInstanceState) {
        Bundle a = getArguments();
        title = a != null ? a.getString("title", "") : "";
        options = a != null ? a.getStringArray("options") : new String[0];
        if (options == null) options = new String[0];

        TextView tv = contentView.findViewById(R.id.tv_picker_title);
        if (title.isEmpty()) {
            tv.setVisibility(View.GONE);
        } else {
            tv.setVisibility(View.VISIBLE);
            tv.setText(title);
        }

        LinearLayout itemsContainer = contentView.findViewById(R.id.ll_picker_items);
        itemsContainer.removeAllViews();

        Context ctx = requireContext();
        float density = getResources().getDisplayMetrics().density;
        int padV = (int) (14 * density);
        int padH = (int) (8 * density);
        TypedValue ripple = new TypedValue();
        boolean hasRipple = ctx.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true);

        for (int i = 0; i < options.length; i++) {
            final int idx = i;
            final String opt = options[i];
            TextView item = new TextView(ctx);
            item.setText(opt);
            item.setTextSize(16f);
            item.setPadding(padH, padV, padH, padV);
            item.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
            item.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            item.setClickable(true);
            item.setFocusable(true);
            if (hasRipple && ripple.resourceId != 0) {
                item.setBackgroundResource(ripple.resourceId);
            }
            item.setOnClickListener(v -> {
                if (listener != null) listener.onPick(idx, opt);
                dismiss();
            });
            itemsContainer.addView(item);
        }
    }
}
