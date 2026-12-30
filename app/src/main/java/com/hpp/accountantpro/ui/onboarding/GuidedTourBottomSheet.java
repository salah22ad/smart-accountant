package com.hpp.accountantpro.ui.onboarding;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.PrefsManager;

/**
 * شيت الجولة التعريفية التعبيري (6 خطوات متصلة داخل نفس الشيت بسلاسة بدون وميض).
 */
public class GuidedTourBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private View links;
    private int step = 0;

    private final int[] titles = {
            R.string.import128,
            R.string.tour_welcome_title,
            R.string.tour_sales_title,
            R.string.tour_partners_title,
            R.string.tour_help_title,
            R.string.tour_ready_title
    };

    private final int[] messages = {
            R.string.instructions128,
            R.string.tour_welcome_msg,
            R.string.tour_sales_msg,
            R.string.tour_partners_msg,
            R.string.tour_help_msg,
            R.string.tour_ready_msg
    };

    private final int[] icons = {
            R.drawable.ic_inventory,
            R.drawable.ic_app_logo,
            R.drawable.ic_point_of_sale,
            R.drawable.ic_group,
            R.drawable.ic_help_interactive,
            R.drawable.ic_verified_user
    };

    private TextView tvBadge, tvTitle, tvMessage;
    private ImageView ivIcon;
    private LinearLayout layoutDots;
    private MaterialButton btnSkip, btnNext;

    public static GuidedTourBottomSheet newInstance() {
        return new GuidedTourBottomSheet();
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_guided_tour;
    }

    @Override
    protected boolean isSheetCancelable() {
        return false;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        links=v.findViewById(R.id.importLinks);
        com.hpp.accountantpro.utils.ImportTemplates.link(v.findViewById(R.id.downloadProducts),false);
        com.hpp.accountantpro.utils.ImportTemplates.link(v.findViewById(R.id.downloadPartners),true);
        tvBadge = v.findViewById(R.id.tvTourBadge);
        ivIcon = v.findViewById(R.id.ivTourIcon);
        tvTitle = v.findViewById(R.id.tvTourTitle);
        tvMessage = v.findViewById(R.id.tvTourMessage);
        layoutDots = v.findViewById(R.id.layoutTourDots);
        btnSkip = v.findViewById(R.id.btnTourSkip);
        btnNext = v.findViewById(R.id.btnTourNext);

        PrefsManager prefs = PrefsManager.getInstance(requireContext());

        btnSkip.setOnClickListener(view -> {
            prefs.saveBoolean(PrefsManager.KEY_TOUR_DONE, true);
            dismiss();
        });

        btnNext.setOnClickListener(view -> {
            if (step >= titles.length - 1) {
                prefs.saveBoolean(PrefsManager.KEY_TOUR_DONE, true);
                dismiss();
            } else {
                step++;
                renderStep();
            }
        });

        renderStep();
    }

    private void renderStep() {
        links.setVisibility(step==0?View.VISIBLE:View.GONE);
        boolean isLast = (step == titles.length - 1);
        tvBadge.setText(getString(R.string.tour_step_badge, step + 1, titles.length));
        ivIcon.setImageResource(icons[step]);
        tvTitle.setText(titles[step]);
        tvMessage.setText(messages[step]);
        btnNext.setText(isLast ? R.string.btn_finish_tour : R.string.btn_next);
        btnSkip.setVisibility(isLast ? View.GONE : View.VISIBLE);

        renderDots();
    }

    private void renderDots() {
        layoutDots.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        int dotH = (int) (7 * density);
        int activeW = (int) (22 * density);
        int normalW = (int) (7 * density);
        int margin = (int) (4 * density);

        for (int i = 0; i < titles.length; i++) {
            View dot = new View(requireContext());
            boolean active = (i == step);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(active ? activeW : normalW, dotH);
            lp.setMargins(margin, 0, margin, 0);
            dot.setLayoutParams(lp);
            dot.setBackgroundResource(active ? R.drawable.bg_pill_emerald_solid : R.drawable.bg_sheet_handle);
            layoutDots.addView(dot);
        }
    }
}
