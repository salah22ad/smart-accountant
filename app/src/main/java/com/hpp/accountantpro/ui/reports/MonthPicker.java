package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.widget.*;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.NumericInputHelper;
import com.hpp.accountantpro.R;

final class MonthPicker {
    static void show(Activity host,EditText field,int title){
        java.time.YearMonth start=field.length()==0 ? java.time.YearMonth.now()
                : java.time.YearMonth.parse(NumericInputHelper.toAsciiDigits(field.getText().toString()));
        LinearLayout row=new LinearLayout(host);
        NumberPicker month=new NumberPicker(host),year=new NumberPicker(host);
        month.setMinValue(1);
        month.setMaxValue(12);
        month.setDisplayedValues(java.util.Arrays.copyOf(new java.text.DateFormatSymbols(
                host.getResources().getConfiguration().getLocales().get(0)).getMonths(),12));
        month.setValue(start.getMonthValue());
        year.setMinValue(2000);
        year.setMaxValue(2099);
        year.setWrapSelectorWheel(false);
        year.setValue(start.getYear());
        for(NumberPicker picker:new NumberPicker[]{month,year}){
            picker.setDescendantFocusability(android.view.ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            row.addView(picker,new LinearLayout.LayoutParams(0,-2,1));
        }
        new ActionSheet(host).title(title).setView(row)
                .setNegativeButton(R.string.cancel,null)
                .setPositiveButton(android.R.string.ok,(dialog,which)->
                    field.setText(java.time.YearMonth.of(year.getValue(),month.getValue()).toString())).show();
    }

}
