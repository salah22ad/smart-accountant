package com.hpp.accountantpro;

import android.app.Application;
import com.hpp.accountantpro.ui.base.BasicActivity;

public class SmartAccountantApp extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        BasicActivity.applySavedThemeMode(this);
    }
}
