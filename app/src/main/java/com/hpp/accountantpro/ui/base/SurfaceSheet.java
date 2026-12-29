package com.hpp.accountantpro.ui.base;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.view.View;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.utils.AppFontHelper;

/** Shared opaque surface for dynamically assembled sheets. */
public class SurfaceSheet extends BottomSheetDialog {
    public SurfaceSheet(Context context){ super(context); }

    @Override protected void onStart(){
        super.onStart();
        View panel=findViewById(com.google.android.material.R.id.design_bottom_sheet);
        if(panel!=null){
            float corner=24*getContext().getResources().getDisplayMetrics().density;
            GradientDrawable shape=new GradientDrawable();
            shape.setColor(getContext().getColor(R.color.surface_color) | 0xff000000);
            shape.setCornerRadii(new float[]{corner,corner,corner,corner,0,0,0,0});
            panel.setBackground(shape);
            panel.setClipToOutline(true);
        }
        AppFontHelper.applyFontToDialog(getContext(),this);
    }
}
