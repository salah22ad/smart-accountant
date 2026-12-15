package com.hpp.accountantpro.ui.common;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.ui.onboarding.GuidedTourBottomSheet;

/**
 * شيت المساعدة التفاعلية الموحّد لكل شاشات التطبيق (Android 17 Material 3 Expressive).
 * مصمم لاحتضان صفحات assets/help/*.html التفاعلية المتحركة في المرحلة النهائية (Phase E).
 */
public class ScreenHelpBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private static final String ARG_SCREEN_KEY = "arg_screen_key";
    private static final String ARG_SCREEN_TITLE = "arg_screen_title";

    public static ScreenHelpBottomSheet newInstance(@NonNull String screenKey, @NonNull String screenTitle) {
        ScreenHelpBottomSheet sheet = new ScreenHelpBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_SCREEN_KEY, screenKey);
        args.putString(ARG_SCREEN_TITLE, screenTitle);
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_screen_help;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        Bundle args = getArguments();
        if (args == null) return;

        String screenKey = args.getString(ARG_SCREEN_KEY, "");
        String screenTitle = args.getString(ARG_SCREEN_TITLE, screenKey);

        TextView tvScreenLabel = v.findViewById(R.id.tvHelpScreenLabel);
        TextView tvMessage = v.findViewById(R.id.tvHelpMessage);
        TextView tvScreenKey = v.findViewById(R.id.tvHelpScreenKey);

        tvScreenLabel.setText(screenTitle);
        tvMessage.setText(getString(R.string.help_interactive_placeholder_msg, screenTitle));
        tvScreenKey.setText(getString(R.string.help_screen_id_label, screenKey));

        v.findViewById(R.id.btnReplayGuidedTour).setOnClickListener(btn -> {
            dismiss();
            if (getActivity() != null && !getActivity().isFinishing()) {
                GuidedTourBottomSheet.newInstance()
                        .show(getActivity().getSupportFragmentManager(), "sheet_guided_tour_replay");
            }
        });

        v.findViewById(R.id.btnCloseHelp).setOnClickListener(btn -> dismiss());
    }
}
