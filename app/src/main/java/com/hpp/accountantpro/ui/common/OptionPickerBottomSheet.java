package com.hpp.accountantpro.ui.common;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.google.android.material.card.MaterialCardView;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.AppFontHelper;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * شيت اختيار تعبيري (Expressive Option Cards BottomSheet)
 * بديل عصري لقوائم RadioButton و AlertDialog التقليدية (اللغة، المظهر، وضع الاستخدام...).
 */
public class OptionPickerBottomSheet extends ExpressiveBottomSheetDialogFragment {

    public static class OptionItem implements Serializable {
        public final String key;
        public final String title;
        @Nullable
        public final String subtitle;
        @DrawableRes
        public final int iconRes;
        @ColorRes
        public final int iconBgRes;
        @ColorRes
        public final int iconTintRes;

        public OptionItem(@NonNull String key,
                          @NonNull String title,
                          @Nullable String subtitle,
                          @DrawableRes int iconRes,
                          @ColorRes int iconBgRes,
                          @ColorRes int iconTintRes) {
            this.key = key;
            this.title = title;
            this.subtitle = subtitle;
            this.iconRes = iconRes;
            this.iconBgRes = iconBgRes;
            this.iconTintRes = iconTintRes;
        }
    }

    public interface OnOptionSelectedListener {
        void onOptionSelected(int index, @NonNull String key);
    }

    private static final String ARG_TITLE = "arg_title";
    private static final String ARG_SUBTITLE = "arg_subtitle";
    private static final String ARG_HEADER_ICON = "arg_header_icon";
    private static final String ARG_SELECTED_INDEX = "arg_selected_index";
    private static final String ARG_ITEMS = "arg_items";

    private OnOptionSelectedListener listener;

    public static OptionPickerBottomSheet newInstance(@NonNull String title,
                                                      @Nullable String subtitle,
                                                      @DrawableRes int headerIconRes,
                                                      @NonNull ArrayList<OptionItem> items,
                                                      int selectedIndex) {
        OptionPickerBottomSheet sheet = new OptionPickerBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_TITLE, title);
        args.putString(ARG_SUBTITLE, subtitle);
        args.putInt(ARG_HEADER_ICON, headerIconRes);
        args.putInt(ARG_SELECTED_INDEX, selectedIndex);
        args.putSerializable(ARG_ITEMS, items);
        sheet.setArguments(args);
        return sheet;
    }

    public void setOnOptionSelectedListener(@Nullable OnOptionSelectedListener listener) {
        this.listener = listener;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_option_picker;
    }

    @SuppressWarnings("unchecked")
    @Override
    protected void onSheetViewCreated(@NonNull View contentView, @Nullable Bundle savedInstanceState) {
        Bundle args = getArguments();
        if (args == null) return;

        TextView tvTitle = contentView.findViewById(R.id.tvSheetTitle);
        TextView tvSubtitle = contentView.findViewById(R.id.tvSheetSubtitle);
        ImageView ivHeaderIcon = contentView.findViewById(R.id.ivSheetHeaderIcon);
        LinearLayout container = contentView.findViewById(R.id.layoutOptionsContainer);

        tvTitle.setText(args.getString(ARG_TITLE, ""));
        String sub = args.getString(ARG_SUBTITLE, null);
        if (sub != null && !sub.trim().isEmpty()) {
            tvSubtitle.setText(sub);
            tvSubtitle.setVisibility(View.VISIBLE);
        } else {
            tvSubtitle.setVisibility(View.GONE);
        }

        int headerIcon = args.getInt(ARG_HEADER_ICON, R.drawable.ic_settings);
        if (headerIcon != 0) {
            ivHeaderIcon.setImageResource(headerIcon);
        }

        int selectedIndex = args.getInt(ARG_SELECTED_INDEX, -1);
        List<OptionItem> items = (List<OptionItem>) args.getSerializable(ARG_ITEMS);
        if (items == null) return;

        LayoutInflater inflater = LayoutInflater.from(requireContext());
        container.removeAllViews();

        for (int i = 0; i < items.size(); i++) {
            final int idx = i;
            final OptionItem item = items.get(i);
            View card = inflater.inflate(R.layout.item_expressive_option, container, false);

            MaterialCardView iconCard = card.findViewById(R.id.cardOptionIcon);
            ImageView ivIcon = card.findViewById(R.id.ivOptionIcon);
            TextView tvItemTitle = card.findViewById(R.id.tvOptionTitle);
            TextView tvItemSub = card.findViewById(R.id.tvOptionSubtitle);
            ImageView ivCheck = card.findViewById(R.id.ivOptionCheck);

            boolean isSelected = (idx == selectedIndex);
            card.setBackgroundResource(isSelected ? R.drawable.bg_option_card_selected : R.drawable.bg_option_card_normal);
            ivCheck.setVisibility(isSelected ? View.VISIBLE : View.INVISIBLE);

            tvItemTitle.setText(item.title);
            if (item.subtitle != null && !item.subtitle.trim().isEmpty()) {
                tvItemSub.setText(item.subtitle);
                tvItemSub.setVisibility(View.VISIBLE);
            } else {
                tvItemSub.setVisibility(View.GONE);
            }

            if (item.iconRes != 0) {
                ivIcon.setImageResource(item.iconRes);
                iconCard.setCardBackgroundColor(ContextCompat.getColor(requireContext(), item.iconBgRes));
                ivIcon.setColorFilter(ContextCompat.getColor(requireContext(), item.iconTintRes));
                iconCard.setVisibility(View.VISIBLE);
            } else {
                iconCard.setVisibility(View.GONE);
            }

            card.setOnClickListener(v -> {
                dismiss();
                if (listener != null) {
                    listener.onOptionSelected(idx, item.key);
                }
            });

            container.addView(card);
        }

        AppFontHelper.applyFontToViewTree(requireContext(), container);
    }
}
