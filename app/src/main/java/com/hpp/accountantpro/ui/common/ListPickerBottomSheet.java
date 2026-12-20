package com.hpp.accountantpro.ui.common;

import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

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
        this.listener = l; return this;
    }

    @Override
    protected View onCreateContentView(@NonNull android.view.LayoutInflater inflater,
                                       @Nullable Bundle savedInstanceState) {
        Bundle a = getArguments();
        title = a != null ? a.getString("title", "") : "";
        options = a != null ? a.getStringArray("options") : new String[0];

        android.content.Context ctx = requireContext();
        LinearLayout root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        TextView tv = new TextView(ctx);
        tv.setText(title);
        tv.setTextSize(18f);
        tv.setGravity(Gravity.CENTER);
        root.addView(tv);

        for (int i = 0; i < options.length; i++) {
            String opt = options[i];
            TextView item = new TextView(ctx);
            item.setText(opt);
            item.setTextSize(16f);
            item.setPadding(0, pad, 0, pad);
            item.setOnClickListener(v -> {
                if (listener != null) listener.onPick(root.indexOfChild((View) v.getParent()) >= 0
                        ? findIndex(opt) : -1, opt);
                dismiss();
            });
            root.addView(item);
        }
        return root;
    }

    private int findIndex(String label) {
        for (int i = 0; i < options.length; i++) if (options[i].equals(label)) return i;
        return -1;
    }
}
