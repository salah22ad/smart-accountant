package com.hpp.accountantpro.utils;

import android.view.View;
import android.graphics.drawable.Drawable;
import android.widget.TextView;
import com.google.android.material.progressindicator.CircularProgressIndicatorSpec;
import com.google.android.material.progressindicator.IndeterminateDrawable;
import com.google.android.material.button.MaterialButton;

public final class ButtonProgress {
    private final TextView button;
    private final Drawable original;
    private final int originalSize;
    private final int size;
    private final IndeterminateDrawable<CircularProgressIndicatorSpec> spinner;

    public ButtonProgress(View view) {
        button=(TextView)view;
        originalSize=view instanceof MaterialButton ? ((MaterialButton)view).getIconSize() : 0;
        original=view instanceof MaterialButton ? ((MaterialButton)view).getIcon() : button.getCompoundDrawablesRelative()[0];
        CircularProgressIndicatorSpec spec=new CircularProgressIndicatorSpec(view.getContext(),null);
        spec.indicatorColors=new int[]{button.getCurrentTextColor()};
        spinner=IndeterminateDrawable.createCircularDrawable(view.getContext(),spec);
        size=Math.round(20*view.getResources().getDisplayMetrics().density);
        spinner.setBounds(0,0,size,size);
    }

    public void busy(boolean active) {
        button.setEnabled(!active);
        if (!active) spinner.stop();
        Drawable icon=active?spinner:original;
        if (button instanceof MaterialButton) {
            MaterialButton material=(MaterialButton)button;
            material.setIcon(icon);
            material.setIconSize(active?size:originalSize);
        } else {
            Drawable[] d=button.getCompoundDrawablesRelative();
            button.setCompoundDrawablesRelative(icon,d[1],d[2],d[3]);
        }
        if (active) spinner.start();
    }
}
