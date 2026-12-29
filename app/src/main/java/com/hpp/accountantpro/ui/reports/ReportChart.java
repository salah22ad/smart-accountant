package com.hpp.accountantpro.ui.reports;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.utils.UIHelper;
import java.util.ArrayList;

/** Compare like units only. The zero axis is shared by all bars. */
public final class ReportChart {
    private final int title;
    private final ArrayList<Integer> labels=new ArrayList<>();
    private final ArrayList<Double> values=new ArrayList<>();
    private double min,max;
    private final boolean percent;

    public ReportChart(int title,boolean percent){
        this.title=title;
        this.percent=percent;
    }

    public ReportChart add(int label,Double value){
        if(value!=null && Double.isFinite(value)){
            labels.add(label);
            values.add(value);
            min=Math.min(min,value);
            max=Math.max(max,value);
        }
        return this;
    }

    void mount(LinearLayout parent){
        if(values.isEmpty())return;
        var context=parent.getContext();
        int gap=Math.round(context.getResources().getDisplayMetrics().density*6);
        LinearLayout card=new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(2*gap,2*gap,2*gap,2*gap);
        card.setBackgroundResource(R.drawable.bg_exec_card);
        var lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=gap;
        parent.addView(card,lp);
        TextView heading=new TextView(context);
        heading.setText(title);
        heading.setTextSize(16);
        heading.setTypeface(null,android.graphics.Typeface.BOLD);
        heading.setTextColor(context.getColor(R.color.exec_rep_text_primary));
        card.addView(heading);
        for(int i=0;i<values.size();i++){
            double n=values.get(i);
            int color=context.getColor(n<0?R.color.exec_rep_negative:i%2==0?R.color.exec_rep_primary:R.color.exec_rep_warning);
            LinearLayout line=new LinearLayout(context);
            line.setPadding(0,gap,0,gap);
            TextView label=new TextView(context);
            label.setText(labels.get(i));
            label.setTextSize(13);
            label.setTextColor(context.getColor(R.color.exec_rep_text_secondary));
            TextView number=new TextView(context);
            number.setText("\u2066"+UIHelper.formatSmartAmount(Math.round(n*100)/100d)+(percent?"%":"")+"\u2069");
            number.setTextColor(color);
            number.setTypeface(null,android.graphics.Typeface.BOLD);
            number.setGravity(android.view.Gravity.END);
            line.addView(label,new LinearLayout.LayoutParams(0,-2,3));
            line.addView(number,new LinearLayout.LayoutParams(0,-2,2));
            card.addView(line);
            card.addView(new View(context){
                final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas c){
                    float w=getWidth(), h=getHeight();
                    ink.setColor(context.getColor(R.color.exec_rep_surface_alt));
                    c.drawRoundRect(0,0,w,h,h/2,h/2,ink);
                    if(max==min)return;
                    float zero=(float)(w*(-min)/(max-min));
                    float x=(float)(w*(n-min)/(max-min));
                    ink.setColor(color);
                    c.drawRoundRect(Math.min(zero,x),0,Math.max(zero,x),h,h/2,h/2,ink);
                    if(min<0 && max>0){
                        ink.setColor(context.getColor(R.color.exec_rep_text_secondary));
                        c.drawRect(zero-1,0,zero+1,h,ink);
                    }
                }
            },-1,gap);
        }
    }
}
