package com.hpp.accountantpro.utils;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;

/**
 * جولة تعريفية تعبيرية (Material 3 Expressive) من 5 خطوات مطابقة لهوية الرؤية الزمردية.
 */
public class GuidedTourHelper {

    public static void showIfNeeded(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        PrefsManager prefs = PrefsManager.getInstance(activity);
        if (prefs.getBoolean(PrefsManager.KEY_TOUR_DONE, false)) return;
        showStep(activity, prefs, 0);
    }

    private static void showStep(Activity activity, PrefsManager prefs, int step) {
        if (activity.isFinishing()) return;

        int[] titles = {
                R.string.tour_welcome_title,
                R.string.tour_sales_title,
                R.string.tour_partners_title,
                R.string.tour_help_title,
                R.string.tour_ready_title
        };
        int[] messages = {
                R.string.tour_welcome_msg,
                R.string.tour_sales_msg,
                R.string.tour_partners_msg,
                R.string.tour_help_msg,
                R.string.tour_ready_msg
        };
        int[] icons = {
                R.drawable.ic_app_logo,
                R.drawable.ic_point_of_sale,
                R.drawable.ic_group,
                R.drawable.ic_help_interactive,
                R.drawable.ic_verified_user
        };

        boolean isLast = (step == titles.length - 1);

        View view = LayoutInflater.from(activity).inflate(R.layout.dialog_guided_tour, null);
        AppFontHelper.applyFontToViewTree(activity, view);
        TextView tvBadge = view.findViewById(R.id.tvTourBadge);
        ImageView ivIcon = view.findViewById(R.id.ivTourIcon);
        TextView tvTitle = view.findViewById(R.id.tvTourTitle);
        TextView tvMsg = view.findViewById(R.id.tvTourMessage);
        MaterialButton btnSkip = view.findViewById(R.id.btnTourSkip);
        MaterialButton btnNext = view.findViewById(R.id.btnTourNext);

        tvBadge.setText(activity.getString(R.string.tour_step_badge, step + 1, titles.length));
        ivIcon.setImageResource(icons[step]);
        tvTitle.setText(titles[step]);
        tvMsg.setText(messages[step]);
        btnNext.setText(isLast ? R.string.btn_finish_tour : R.string.btn_next);
        btnSkip.setVisibility(isLast ? View.GONE : View.VISIBLE);

        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setView(view)
                .setCancelable(false)
                .create();

        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        btnSkip.setOnClickListener(v -> {
            prefs.saveBoolean(PrefsManager.KEY_TOUR_DONE, true);
            dialog.dismiss();
        });

        btnNext.setOnClickListener(v -> {
            dialog.dismiss();
            if (isLast) {
                prefs.saveBoolean(PrefsManager.KEY_TOUR_DONE, true);
            } else {
                showStep(activity, prefs, step + 1);
            }
        });

        dialog.show();
    }
}
