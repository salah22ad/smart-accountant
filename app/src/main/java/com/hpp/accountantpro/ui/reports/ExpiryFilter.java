package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.widget.*;
import com.hpp.accountantpro.R;
import java.time.LocalDate;
import java.util.*;

final class ExpiryFilter {
    private final Spinner picker;
    private final boolean hasUnknown;
    private final List<String> options;
    private final String today,limit;

    ExpiryFilter(Activity host,LinearLayout container,Collection<String> days){
        LocalDate now=LocalDate.now();
        today=now.toString();
        limit=now.plusDays(30).toString();
        options=new ArrayList<>();
        for(int id:new int[]{R.string.all134,R.string.lot_expired,R.string.lot_soon,R.string.lot_later})
            options.add(host.getString(id));
        hasUnknown=days.contains("");
        if(hasUnknown)options.add(host.getString(R.string.unknown134));
        for(String day:new TreeSet<>(days))if(!day.isEmpty())options.add(day);
        picker=new Spinner(host);
        picker.setAdapter(OperationalDetailActivity.choices(host,options));
        picker.setMinimumHeight(Math.round(48*host.getResources().getDisplayMetrics().density));
        container.addView(picker,-1,-2);
    }

    String label(){return options.get(Math.max(0,picker.getSelectedItemPosition()));}

    void enable(boolean enabled){picker.setEnabled(enabled);}

    void onChange(Runnable update){
        picker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> parent,android.view.View view,int pos,long id){update.run();}
            public void onNothingSelected(AdapterView<?> parent){}
        });
    }

    boolean matches(String day){
        int index=picker.getSelectedItemPosition();
        return matches(day,index,hasUnknown,options,today,limit);
    }

    static boolean matches(String day,int index,boolean hasUnknown,List<String> options,String today,String limit){
        if(index<=0)return true;
        if(day.isEmpty())return index==4 && hasUnknown;
        if(index>=4)return options.get(index).equals(day);
        return index==(day.compareTo(today)<0?1:day.compareTo(limit)<=0?2:3);
    }
}
