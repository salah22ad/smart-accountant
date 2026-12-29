package com.hpp.accountantpro.ui.base;

import android.content.Context;
import android.content.DialogInterface;
import android.view.View;
import android.widget.*;
import com.hpp.accountantpro.R;
import android.view.ViewGroup;
import com.google.android.material.button.MaterialButton;

/** Scrollable form, report or choice sheet. Confirmations retain their alert dialogs. */
public final class ActionSheet extends SurfaceSheet {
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
        heading.setTextColor(context.getColor(R.color.exec_rep_primary));
        message=new TextView(context);
        message.setTextColor(context.getColor(R.color.exec_rep_text_secondary));
        message.setTextSize(14);
        message.setLineSpacing(pad/6f,1f);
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
        styleFields(child);
        body.addView(child,2);
        if (child instanceof androidx.recyclerview.widget.RecyclerView)
            child.getLayoutParams().height=(int)(getContext().getResources().getDisplayMetrics().heightPixels*0.55);
        return this;
    }
    public static void styleFields(View view){
        int gap=Math.round(6*view.getResources().getDisplayMetrics().density);
        if(view instanceof LinearLayout){
            LinearLayout layout=(LinearLayout)view;
            for(int i=0;i<layout.getChildCount();i++) styleFields(layout.getChildAt(i));
        }else if(view instanceof EditText || view.getClass()==Button.class){
            TextView field=(TextView)view;
            field.setBackgroundTintList(null);
            field.setBackgroundResource(R.drawable.bg_exec_search);
            field.setMinHeight(8*gap);
            field.setTextSize(15);
            field.setTextColor(view.getContext().getColor(view instanceof EditText?R.color.exec_rep_text_primary:R.color.exec_rep_primary));
            field.setHintTextColor(view.getContext().getColor(R.color.exec_rep_text_secondary));
            field.setPadding(2*gap,gap,2*gap,gap);
            if(view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams){
                var lp=(ViewGroup.MarginLayoutParams)view.getLayoutParams();
                lp.topMargin=gap;
                lp.bottomMargin=gap;
                lp.setMarginEnd(gap/2);
            }
        }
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
        button.setTextSize(14);
        button.setSingleLine(false);
        button.setMaxLines(Integer.MAX_VALUE);
        if(which==BUTTON_POSITIVE){
            button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getContext().getColor(R.color.exec_rep_header_bg)));
            button.setTextColor(android.graphics.Color.WHITE);
        }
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
    public ActionSheet setNegativeButton(int id,DialogInterface.OnClickListener l) {return action(getContext().getText(id==android.R.string.cancel?R.string.cancel:id),BUTTON_NEGATIVE,l);}
    public ActionSheet setNeutralButton(int id,DialogInterface.OnClickListener l) {return action(getContext().getText(id),BUTTON_NEUTRAL,l);}
    public ActionSheet setPositiveButton(String label,DialogInterface.OnClickListener l) {return action(label,BUTTON_POSITIVE,l);}
    public ActionSheet setNegativeButton(String label,DialogInterface.OnClickListener l) {return action(label,BUTTON_NEGATIVE,l);}
    public ActionSheet setNeutralButton(String label,DialogInterface.OnClickListener l) {return action(label,BUTTON_NEUTRAL,l);}
}
