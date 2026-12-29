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
        int split=text.indexOf('\n');
        row.label.setText(split<0?text:text.substring(0,split));
        row.details.setVisibility(split<0?View.GONE:View.VISIBLE);
        row.details.setText(split<0?"":text.substring(split+1));
        row.quantity.setVisibility(quantity==null?View.GONE:View.VISIBLE);
        row.quantity.setMaxWidth((int)(parent.getResources().getDisplayMetrics().widthPixels*0.46));
        row.quantity.setText(quantity);
        boolean negative=quantity!=null && (quantity.contains("-") || quantity.startsWith("⚠"));
        row.quantity.setBackgroundResource(negative?R.drawable.bg_exec_badge_negative:R.drawable.bg_exec_badge_positive);
        row.quantity.setTextColor(parent.getContext().getColor(negative?R.color.exec_rep_negative:R.color.exec_rep_positive));
        OperationalDetailActivity.style(row.getRoot());
        return row.getRoot();
    }
}
