package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.view.*;
import android.widget.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ItemOperationalReportBinding;
import com.hpp.accountantpro.databinding.PanelOperationalReportBinding;

/** A scrolling header keeps the results accessible at large font scales. */
final class ReportPanel {
    final PanelOperationalReportBinding views;
    final LinearLayout filters;

    ReportPanel(Activity host,String heading){
        views=PanelOperationalReportBinding.inflate(host.getLayoutInflater());
        filters=new LinearLayout(host);
        filters.setOrientation(LinearLayout.VERTICAL);
        int unit=Math.round(4*host.getResources().getDisplayMetrics().density);
        if(heading!=null && !heading.isEmpty() && !heading.equals(host.getString(R.string.count80_title)) && !heading.equals(host.getString(R.string.staff81_title))){
            TextView title=new TextView(host);
            title.setText(heading);
            title.setTextSize(13);
            title.setTextColor(host.getColor(R.color.exec_rep_primary));
            title.setBackgroundResource(R.drawable.bg_exec_search);
            title.setPadding(4*unit,3*unit,4*unit,3*unit);
            filters.addView(title,-1,-2);
        }
        views.records.addHeaderView(filters,null,false);
    }

    private final TextView[] metrics=new TextView[3];
    private final TextView[] captions=new TextView[3];
    private LinearLayout strip;

    static java.util.Map<String,String> indicators(android.content.Context c,
            int a,String x,int b,String y,int d,String z){
        var map=new java.util.LinkedHashMap<String,String>();
        map.put(c.getString(a),x);
        map.put(c.getString(b),y);
        map.put(c.getString(d),z);
        return map;
    }

    void kpis(java.util.Map<String,String> values){
        var c=filters.getContext();
        int gap=Math.round(4*c.getResources().getDisplayMetrics().density);
        if(strip==null){
            strip=new LinearLayout(c);
            strip.setBaselineAligned(false);
            strip.setPadding(0,gap,0,gap);
            var config=c.getResources().getConfiguration();
            boolean stack=config.screenWidthDp/config.fontScale<295;
            strip.setOrientation(stack?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
            for(int i=0;i<3;i++){
                LinearLayout card=new LinearLayout(c);
                card.setOrientation(stack?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
                card.setGravity(Gravity.CENTER);
                card.setBackgroundResource(R.drawable.bg_exec_card);
                card.setPadding(gap*2,gap*3,gap*2,gap*3);
                var lp=stack?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-1,1f);
                if(i>0){if(stack)lp.topMargin=gap;else lp.setMarginStart(gap*2);}
                strip.addView(card,lp);
                var label=captions[i]=new TextView(c);
                label.setTextSize(12);
                label.setTextColor(c.getColor(R.color.exec_rep_text_secondary));
                label.setGravity(stack?Gravity.START:Gravity.CENTER);
                var value=metrics[i]=new TextView(c);
                value.setTextSize(15);
                value.setTypeface(null,android.graphics.Typeface.BOLD);
                value.setGravity(stack?Gravity.END:Gravity.CENTER);
                if(stack){
                    card.addView(label,new LinearLayout.LayoutParams(0,-2,1));
                    card.addView(value,new LinearLayout.LayoutParams(0,-2,1));
                }else{
                    card.addView(label,-1,-2);
                    value.setPadding(0,gap,0,0);
                    card.addView(value,-1,-2);
                }
            }
            filters.addView(strip,0,new LinearLayout.LayoutParams(-1,-2));
        }
        int i=0;
        for(var entry:values.entrySet()){
            if(i>=3)break;
            strip.getChildAt(i).setVisibility(View.VISIBLE);
            captions[i].setText(entry.getKey());
            String amount=entry.getValue();
            metrics[i].setText("\u2066"+amount+"\u2069");
            metrics[i].setTextColor(c.getColor(ReportValue.negative(amount)?R.color.exec_rep_negative:
                    i==0?R.color.exec_rep_primary:i==1?R.color.exec_rep_info:R.color.exec_rep_text_primary));
            i++;
        }
        while(i<3)strip.getChildAt(i++).setVisibility(View.GONE);
        OperationalDetailActivity.style(strip);
    }

    void section(int title){
        var c=filters.getContext();
        int gap=Math.round(4*c.getResources().getDisplayMetrics().density);
        var section=new TextView(c);
        section.setText(title);
        section.setTextSize(14);
        section.setTextColor(c.getColor(R.color.exec_rep_primary));
        section.setTypeface(null,android.graphics.Typeface.BOLD);
        section.setPadding(gap,3*gap,gap,gap);
        filters.addView(section,-1,-2);
    }

    void attach(Activity host){
        OperationalDetailActivity.style(filters);
        OperationalDetailActivity.panel(host,views.getRoot());
    }

    static String key(String value){
        return com.hpp.accountantpro.utils.NumericInputHelper.toAsciiDigits(value).toLowerCase(java.util.Locale.ROOT);
    }

    static View card(ViewGroup parent,View recycled,String text,String quantity){
        var row=recycled==null ? ItemOperationalReportBinding.inflate(LayoutInflater.from(parent.getContext()),parent,false)
                : ItemOperationalReportBinding.bind(recycled);
        var context=parent.getContext();
        int gap=Math.round(context.getResources().getDisplayMetrics().density*4);
        String[] parts=text.split("\n",2);
        row.label.setText(parts[0]);
        row.label.setTextSize(16);
        String details=parts.length>1?parts[1]:"";
        var fields=row.fields;
        int used=0;
        StringBuilder notes=new StringBuilder();
        Double ratio=ReportValue.percent(quantity==null?null:key(quantity));
        for(String line:details.split("\n")){
            if(line.trim().isEmpty())continue;
            String[] items=line.split("\\s+[•·]\\s+");
            boolean structured=items.length>0;
            for(String item:items)if(ReportValue.field(item)==null){structured=false;break;}
            if(!structured){
                if(notes.length()>0)notes.append("\n");
                notes.append(line);
                continue;
            }
            for(String item:items){
                String[] pair=ReportValue.field(item);
                LinearLayout strip=(LinearLayout)fields.getChildAt(used);
                if(strip==null){
                    strip=new LinearLayout(context);
                    strip.setGravity(Gravity.CENTER_VERTICAL);
                    strip.setPadding(2*gap,2*gap,2*gap,2*gap);
                    strip.setBaselineAligned(false);
                    var label=new TextView(context);
                    label.setTextColor(context.getColor(R.color.exec_rep_text_secondary));
                    label.setTextSize(13);
                    var value=new TextView(context);
                    value.setGravity(Gravity.END);
                    value.setTextSize(14);
                    value.setTypeface(null,android.graphics.Typeface.BOLD);
                    strip.addView(label,new LinearLayout.LayoutParams(0,-2,1));
                    strip.addView(value,-2,-2);
                    fields.addView(strip,-1,-2);
                }
                strip.setBackgroundColor(context.getColor(used%2==0?R.color.exec_rep_surface:R.color.exec_rep_surface_alt));
                used++;
                ((TextView)strip.getChildAt(0)).setText(pair[0]);
                TextView value=(TextView)strip.getChildAt(1);
                value.setMaxWidth(Math.max(1,(parent.getWidth()>0?parent.getWidth():parent.getResources().getDisplayMetrics().widthPixels)/2));
                value.setText("\u2066"+pair[1]+"\u2069");
                value.setTextColor(context.getColor(ReportValue.negative(pair[1])?R.color.exec_rep_negative:R.color.exec_rep_primary));
                if(ratio==null)ratio=ReportValue.percent(key(pair[1]));
            }
        }
        if(fields.getChildCount()>used)fields.removeViews(used,fields.getChildCount()-used);
        row.details.setVisibility(notes.length()==0?View.GONE:View.VISIBLE);
        row.details.setText(notes);
        row.quantity.setVisibility(quantity==null || quantity.isEmpty()?View.GONE:View.VISIBLE);
        int width=parent.getWidth()>0?parent.getWidth():parent.getResources().getDisplayMetrics().widthPixels;
        row.quantity.setMaxWidth((int)(width*0.46));
        row.quantity.setText(quantity==null?null:"\u2068"+quantity+"\u2069");
        boolean negative=ReportValue.negative(quantity);
        boolean numeric=quantity!=null && quantity.matches(".*\\p{Nd}.*");
        row.quantity.setBackgroundResource(negative?R.drawable.bg_exec_badge_negative:
                numeric?R.drawable.bg_exec_badge_positive:R.drawable.bg_exec_badge_info);
        row.quantity.setTextColor(context.getColor(negative?R.color.exec_rep_negative:
                numeric?R.color.exec_rep_positive:R.color.exec_rep_info));
        row.ratio.setVisibility(ratio==null?View.GONE:View.VISIBLE);
        if(ratio!=null){
            row.ratio.setProgressTintList(android.content.res.ColorStateList.valueOf(context.getColor(
                    ratio<0?R.color.exec_rep_negative:ratio>100?R.color.exec_rep_warning:R.color.exec_rep_primary)));
            row.ratio.setProgress((int)Math.round(Math.min(100,Math.abs(ratio))*10));
            row.ratio.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        OperationalDetailActivity.style(row.getRoot());
        return row.getRoot();
    }
}
