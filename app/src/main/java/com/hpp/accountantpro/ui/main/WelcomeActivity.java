package com.hpp.accountantpro.ui.main;

import android.content.Intent;
import android.os.Bundle;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.BasicActivity;

public final class WelcomeActivity extends BasicActivity {
    private final Runnable enter = () -> {
        startActivity(new Intent(this, MainActivity.class));
        finish();
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!isTaskRoot()) {
            finish();
            return;
        }
        setContentView(R.layout.activity_welcome);
        androidx.core.view.WindowInsetsControllerCompat bars=androidx.core.view.WindowCompat.getInsetsController(getWindow(),getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(false);
        bars.setAppearanceLightNavigationBars(false);
    }

    @Override protected void onResume() {
        super.onResume();
        if (!isFinishing()) getWindow().getDecorView().postDelayed(enter, 1350);
    }

    @Override protected void onPause() {
        getWindow().getDecorView().removeCallbacks(enter);
        super.onPause();
    }
}
