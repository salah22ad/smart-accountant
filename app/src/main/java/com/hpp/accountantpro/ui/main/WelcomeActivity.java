package com.hpp.accountantpro.ui.main;

import android.content.*;
import android.os.*;
import android.view.View;
import android.widget.Toast;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.DailyConfig;

public final class WelcomeActivity extends BasicActivity {
    private long started;
    private boolean resumed;
    private final Runnable check=this::refreshGate;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if(!isTaskRoot()){finish();return;}
        setContentView(R.layout.activity_welcome);
        var bars=androidx.core.view.WindowCompat.getInsetsController(getWindow(),getWindow().getDecorView());
        bars.setAppearanceLightStatusBars(false);
        bars.setAppearanceLightNavigationBars(false);
        started=SystemClock.elapsedRealtime();
        findViewById(R.id.update_now206).setOnClickListener(v->{
            try{
                startActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse(DailyConfig.store(this))));
            }catch(ActivityNotFoundException|SecurityException error){
                Toast.makeText(this,R.string.update_browser206,Toast.LENGTH_LONG).show();
            }
        });
    }

    public void refreshGate(){
        if(!resumed||isFinishing()||isDestroyed())return;
        View root=getWindow().getDecorView();
        root.removeCallbacks(check);
        boolean blocked=DailyConfig.blocked(this);
        findViewById(R.id.update_panel206).setVisibility(blocked?View.VISIBLE:View.GONE);
        if(blocked)return;
        long wait=(DailyConfig.loading()?4000:1350)-(SystemClock.elapsedRealtime()-started);
        if(wait>0){root.postDelayed(check,wait);return;}
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    @Override protected void onResume() {
        super.onResume();
        resumed=true;
        refreshGate();
    }

    @Override protected void onPause() {
        resumed=false;
        getWindow().getDecorView().removeCallbacks(check);
        super.onPause();
    }
}
