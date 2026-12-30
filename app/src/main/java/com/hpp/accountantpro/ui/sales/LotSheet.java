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

final class LotSheet {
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
        form.addView(date);
        ActionSheet sheet=new ActionSheet(context).title(R.string.lot_edit)
                .setMessage(context.getString(R.string.lot_help)).setView(form)
                .setPositiveButton(R.string.save_data,null).setNegativeButton(R.string.cancel,null);
        sheet.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            String lot=number.getText().toString().trim();
            String day=NumericInputHelper.toAsciiDigits(date.getText().toString()).trim();
            if(lot.isEmpty() && day.isEmpty()){
                save.accept(null,null);
            }else{
                if(lot.isEmpty() || lot.length()>64){number.setError(context.getString(R.string.lot_code));return;}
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
