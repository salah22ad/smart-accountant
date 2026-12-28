package com.hpp.accountantpro.ui.base;

import android.content.Context;
import android.content.DialogInterface;
import android.view.View;
import android.widget.*;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.button.MaterialButton;

/** Scrollable form, report or choice sheet. Confirmations retain their alert dialogs. */
public final class ActionSheet extends BottomSheetDialog {
    private final LinearLayout body;
    private final TextView heading, message;
    private final android.util.SparseArray<Button> buttons=new android.util.SparseArray<>();

    public ActionSheet(Context context) {
        super(context);
        int pad=(int)(20*context.getResources().getDisplayMetrics().density);
        body=new LinearLayout(context);
        body.setPadding(pad,pad,pad,pad);
        body.setOrientation(LinearLayout.VERTICAL);
        heading=new TextView(context);
        heading.setTextSize(20);
        heading.setTypeface(null,android.graphics.Typeface.BOLD);
        message=new TextView(context);
        message.setPadding(0,pad,0,pad);
        message.setVisibility(View.GONE);
        heading.setVisibility(View.GONE);
        body.addView(heading);
        body.addView(message);
        var scroll=new androidx.core.widget.NestedScrollView(context);
        scroll.addView(body);
        setContentView(scroll);
        getBehavior().setSkipCollapsed(true);
        getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
    }

    public ActionSheet title(int id) { return title(getContext().getText(id)); }
    public ActionSheet title(CharSequence value) {
        heading.setVisibility(View.VISIBLE);
        heading.setText(value);
        return this;
    }
    public ActionSheet setMessage(CharSequence text) {
        message.setVisibility(View.VISIBLE);
        message.setText(text);
        return this;
    }
    public ActionSheet setView(View child) {
        body.addView(child,2);
        if (child instanceof androidx.recyclerview.widget.RecyclerView)
            child.getLayoutParams().height=(int)(getContext().getResources().getDisplayMetrics().heightPixels*0.55);
        return this;
    }
    public ActionSheet setItems(CharSequence[] names,DialogInterface.OnClickListener select) {
        for(int i=0;i<names.length;i++) action(names[i],i,select);
        return this;
    }
    private ActionSheet action(CharSequence label,int which,DialogInterface.OnClickListener listener) {
        MaterialButton button=new MaterialButton(getContext(),null,which==BUTTON_POSITIVE ?
                com.google.android.material.R.attr.materialButtonStyle : com.google.android.material.R.attr.materialButtonOutlinedStyle);
        button.setText(label);
        button.setAllCaps(false);
        button.setOnClickListener(v->{
            dismiss();
            if(listener!=null) listener.onClick(this,which);
        });
        buttons.put(which,button);
        body.addView(button);
        return this;
    }
    public Button getButton(int which) { return buttons.get(which); }
    public ActionSheet setPositiveButton(int id,DialogInterface.OnClickListener l) {return action(getContext().getText(id),BUTTON_POSITIVE,l);}
    public ActionSheet setNegativeButton(int id,DialogInterface.OnClickListener l) {return action(getContext().getText(id),BUTTON_NEGATIVE,l);}
    public ActionSheet setNeutralButton(int id,DialogInterface.OnClickListener l) {return action(getContext().getText(id),BUTTON_NEUTRAL,l);}
    public ActionSheet setPositiveButton(String label,DialogInterface.OnClickListener l) {return action(label,BUTTON_POSITIVE,l);}
    public ActionSheet setNegativeButton(String label,DialogInterface.OnClickListener l) {return action(label,BUTTON_NEGATIVE,l);}
    public ActionSheet setNeutralButton(String label,DialogInterface.OnClickListener l) {return action(label,BUTTON_NEUTRAL,l);}
}
