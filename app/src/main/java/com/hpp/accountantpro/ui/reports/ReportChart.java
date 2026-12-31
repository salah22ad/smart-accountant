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

    // Only disjoint groups have meaningful shares. Payroll components can overlap.
    boolean parts(){
        return !percent && min>=0 && (title==R.string.age_title || title==R.string.lot_chart ||
                title==R.string.bank_title || title==R.string.sc_pending || title==R.string.health_scan);
    }

    static String number(double n,boolean percent){
        return "\u2066"+UIHelper.formatSmartAmount(Math.rint(n*100)/100d)+(percent?"%":"")+"\u2069";
    }

    private int tone(int id,double n){
        if(n<0 || (n>0 && (id==R.string.lot_expired || id==R.string.health_pending || id==R.string.bank_check)))
            return R.color.exec_rep_negative;
        if(n>0 && (id==R.string.lot_soon || id==R.string.pay85_outstanding || id==R.string.bank_review
                || id==R.string.expense107 || id==R.string.cash95_out || id==R.string.kpi97_returns))
            return R.color.exec_rep_warning;
        return n==0?R.color.exec_rep_text_secondary:R.color.exec_rep_primary;
    }

    java.util.Map<String,String> indicators(android.content.Context c){
        var result=new java.util.LinkedHashMap<String,String>();
        for(int i=0;i<Math.min(3,labels.size());i++)
            result.put(c.getString(labels.get(i)),number(values.get(i),percent));
        if(title==R.string.capital124 && values.size()==2)
            result.put(c.getString(R.string.capital124),number(values.get(0)-values.get(1),false));
        if(title==R.string.health_scan && values.size()==2)
            result.put(c.getString(R.string.total),number(values.get(0)+values.get(1),false));
        return result;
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
        double total=0;
        for(double value:values)total+=value;
        boolean distribution=parts() && Double.isFinite(total);
        boolean net=title==R.string.p149_title && Double.isFinite(total);
        // Equal share is a descriptive reference, not an accounting limit.
        double reference=distribution && total>0?total/values.size():0;
        if(distribution || net){
            var sum=new TextView(context);
            sum.setText(context.getString(R.string.total)+"   "+number(total,false)
                    +(reference>0?"    ·    "+context.getString(R.string.exec_rep_kpi_avg_value)+" "+number(reference,false):""));
            sum.setTextSize(14);
            sum.setTypeface(null,android.graphics.Typeface.BOLD);
            sum.setTextColor(context.getColor(total<0?R.color.exec_rep_negative:R.color.exec_rep_primary));
            sum.setPadding(0,gap,0,gap);
            card.addView(sum);
        }
        for(int i=0;i<values.size();i++){
            double n=values.get(i);
            int color=context.getColor(tone(labels.get(i),n));
            LinearLayout line=new LinearLayout(context);
            line.setPadding(0,gap,0,gap);
            TextView label=new TextView(context);
            label.setText(labels.get(i));
            label.setTextSize(13);
            label.setTextColor(context.getColor(R.color.exec_rep_text_secondary));
            TextView number=new TextView(context);
            number.setText(number(n,percent)+(distribution && total>0?"  ·  "+number(n/total*100,true):""));
            number.setTextColor(color);
            number.setTypeface(null,android.graphics.Typeface.BOLD);
            number.setGravity(android.view.Gravity.END);
            line.addView(label,new LinearLayout.LayoutParams(0,-2,2));
            line.addView(number,new LinearLayout.LayoutParams(0,-2,3));
            card.addView(line);
            card.addView(new View(context){
                final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG);
                @Override protected void onDraw(Canvas c){
                    float w=getWidth(), h=getHeight();
                    ink.setColor(context.getColor(R.color.exec_rep_border));
                    c.drawRoundRect(0,0,w,h,h/2,h/2,ink);
                    if(max==min)return;
                    float zero=(float)(w*(-min)/(max-min));
                    float x=(float)(w*(n-min)/(max-min));
                    if(getLayoutDirection()==LAYOUT_DIRECTION_RTL){zero=w-zero;x=w-x;}
                    ink.setShader(new android.graphics.LinearGradient(zero,0,x==zero?zero+1:x,0,
                        androidx.core.graphics.ColorUtils.setAlphaComponent(color,150),color,android.graphics.Shader.TileMode.CLAMP));
                    c.drawRoundRect(Math.min(zero,x),0,Math.max(zero,x),h,h/2,h/2,ink);
                    ink.setShader(null);
                    if(reference>0){
                        float marker=(float)(w*reference/max);
                        if(getLayoutDirection()==LAYOUT_DIRECTION_RTL)marker=w-marker;
                        ink.setColor(context.getColor(R.color.exec_rep_text_primary));
                        c.drawRect(marker-gap/7f,0,marker+gap/7f,h,ink);
                    }
                    if(min<0 && max>0){
                        ink.setColor(context.getColor(R.color.exec_rep_text_secondary));
                        c.drawRect(zero-1,0,zero+1,h,ink);
                    }
                }
            },-1,gap*3/2);
        }
    }
}
