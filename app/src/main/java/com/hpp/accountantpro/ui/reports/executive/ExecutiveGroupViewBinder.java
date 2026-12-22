package com.hpp.accountantpro.ui.reports.executive;

import android.content.Context;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ItemExecReportGroupBinding;
import com.hpp.accountantpro.databinding.ItemExecReportLineBinding;

import java.util.List;

public final class ExecutiveGroupViewBinder {

    private ExecutiveGroupViewBinder() {}

    public static void bindGroups(@NonNull Context context,
                                  @NonNull LinearLayout container,
                                  @NonNull List<ExecutiveReportModels.ReportGroup> groups,
                                  @NonNull String currencySymbol) {
        container.removeAllViews();
        LayoutInflater inflater = LayoutInflater.from(context);
        int textPrimary = ContextCompat.getColor(context, R.color.exec_rep_text_primary);
        int textNegative = ContextCompat.getColor(context, R.color.exec_rep_negative);
        int accent = ContextCompat.getColor(context, R.color.exec_rep_accent);

        for (ExecutiveReportModels.ReportGroup group : groups) {
            ItemExecReportGroupBinding gb = ItemExecReportGroupBinding.inflate(inflater, container, false);
            gb.tvGroupTitle.setText(group.title);
            gb.tvGroupTotalLabel.setText(group.totalLabel);
            gb.tvGroupTotalAmount.setText(ExecutiveReportModels.formatCurrency(group.totalAmount, currencySymbol));

            for (int i = 0; i < group.items.size(); i++) {
                ExecutiveReportModels.ReportLineItem line = group.items.get(i);
                ItemExecReportLineBinding lb = ItemExecReportLineBinding.inflate(inflater, gb.llGroupItems, false);
                lb.tvLineLabel.setText(line.label);
                if (line.subtitle != null && !line.subtitle.trim().isEmpty()) {
                    lb.tvLineSubtitle.setText(line.subtitle);
                    lb.tvLineSubtitle.setVisibility(View.VISIBLE);
                } else {
                    lb.tvLineSubtitle.setVisibility(View.GONE);
                }
                lb.tvLineAmount.setText(ExecutiveReportModels.formatCurrency(line.amount, currencySymbol));
                lb.tvLineAmount.setTextColor((line.isDeduction || line.amount < 0) ? textNegative : textPrimary);
                lb.viewLineDivider.setVisibility(i == group.items.size() - 1 ? View.GONE : View.VISIBLE);
                gb.llGroupItems.addView(lb.getRoot());
            }

            boolean expanded = group.expandedByDefault;
            gb.llGroupBody.setVisibility(expanded ? View.VISIBLE : View.GONE);
            gb.ivGroupChevron.setRotation(expanded ? 0f : -180f);

            gb.llGroupHeader.setOnClickListener(v -> {
                boolean willExpand = gb.llGroupBody.getVisibility() != View.VISIBLE;
                gb.llGroupBody.setVisibility(willExpand ? View.VISIBLE : View.GONE);
                gb.ivGroupChevron.animate().rotation(willExpand ? 0f : -180f).setDuration(180).start();
            });

            container.addView(gb.getRoot());

            if (group.highlightBannerLabel != null && group.highlightBannerAmount != null) {
                container.addView(buildHighlightBanner(
                        context, group.highlightBannerLabel,
                        ExecutiveReportModels.formatCurrency(group.highlightBannerAmount, currencySymbol),
                        accent, textPrimary));
            }
        }
    }

    private static View buildHighlightBanner(@NonNull Context context,
                                             @NonNull String label,
                                             @NonNull String amountText,
                                             int accentColor,
                                             int textPrimary) {
        float dp = context.getResources().getDisplayMetrics().density;
        LinearLayout row = new LinearLayout(context);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Math.round(10 * dp);
        row.setLayoutParams(lp);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_exec_gross_profit);
        int ph = Math.round(14 * dp);
        int pv = Math.round(11 * dp);
        row.setPaddingRelative(ph, pv, ph, pv);

        ImageView icon = new ImageView(context);
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(
                Math.round(18 * dp), Math.round(18 * dp));
        iconLp.setMarginEnd(Math.round(8 * dp));
        icon.setLayoutParams(iconLp);
        icon.setImageResource(R.drawable.ic_exec_check_circle);
        icon.setColorFilter(accentColor);
        row.addView(icon);

        TextView tvLabel = new TextView(context);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tvLabel.setLayoutParams(labelLp);
        tvLabel.setText(label);
        tvLabel.setTextColor(textPrimary);
        tvLabel.setTextSize(13.5f);
        tvLabel.getPaint().setFakeBoldText(true);
        row.addView(tvLabel);

        TextView tvAmount = new TextView(context);
        tvAmount.setText(amountText);
        tvAmount.setTextColor(textPrimary);
        tvAmount.setTextSize(14f);
        tvAmount.getPaint().setFakeBoldText(true);
        row.addView(tvAmount);

        return row;
    }
}
