package com.hpp.accountantpro.ui.sales;

import android.content.Context;
import android.content.DialogInterface;
import android.widget.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.NumericInputHelper;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.function.BiConsumer;

public final class LotSheet {
    public static void quick(Context context,SalesViewModel model,com.hpp.accountantpro.data.entities.Product product){
        if("SERVICE".equals(product.type) || !com.hpp.accountantpro.utils.PrefsManager.getInstance(context)
                .getBoolean(com.hpp.accountantpro.utils.PrefsManager.PURCHASE_EXPIRY,true)){
            model.addProductToInvoice(product,1.0);
            return;
        }
        edit(context,null,null,(code,day)->model.addWithLot(product,1.0,null,-1.0,true,code,day));
    }

    static void edit(Context context,String code,String expiry,BiConsumer<String,String> save){
        LinearLayout form=new LinearLayout(context);
        form.setOrientation(LinearLayout.VERTICAL);
        EditText number=new EditText(context),date=new EditText(context);
        number.setHint(R.string.lot_code);
        date.setHint(R.string.lot_date);
        number.setSingleLine();
        date.setSingleLine();
        number.setText(code);
        date.setText(expiry);
        form.addView(number);
        date.setFocusable(false);
        date.setCompoundDrawablesRelativeWithIntrinsicBounds(android.R.drawable.ic_menu_my_calendar,0,0,0);
        date.setOnClickListener(v->{
            LocalDate initial=date.length()==0 ? LocalDate.now() :
                    LocalDate.parse(NumericInputHelper.toAsciiDigits(date.getText().toString()));
            new android.app.DatePickerDialog(context,(picker,y,m,d)->
                    date.setText(LocalDate.of(y,m+1,d).toString()),initial.getYear(),
                    initial.getMonthValue()-1,initial.getDayOfMonth()).show();
        });
        form.addView(date);
        Button clear=new com.google.android.material.button.MaterialButton(context);
        clear.setText(R.string.clear134);
        clear.setOnClickListener(v->{number.setText("");date.setText("");});
        form.addView(clear);
        ActionSheet sheet=new ActionSheet(context).title(R.string.lot_edit)
                .setMessage(context.getString(R.string.lot_help)).setView(form)
                .setPositiveButton(R.string.save_data,null).setNegativeButton(R.string.cancel,null);
        sheet.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            String lot=number.getText().toString().trim();
            String day=NumericInputHelper.toAsciiDigits(date.getText().toString()).trim();
            if(lot.isEmpty() && day.isEmpty()){
                save.accept(null,null);
            }else{
                if(lot.isEmpty())lot="EXP-"+day;
                if(lot.length()>64){number.setError(context.getString(R.string.lot_code));return;}
                if(!validDate(day)){date.setError(context.getString(R.string.lot_date));return;}
                save.accept(lot,day);
            }
            sheet.dismiss();
        });
        sheet.show();
    }

    static boolean validDate(String date){
        if(!date.matches("[1-9][0-9]{3}-[0-9]{2}-[0-9]{2}"))return false;
        try{LocalDate.parse(date);return true;}
        catch(DateTimeParseException invalid){return false;}
    }
}
