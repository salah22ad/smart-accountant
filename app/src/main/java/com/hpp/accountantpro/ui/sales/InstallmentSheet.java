package com.hpp.accountantpro.ui.sales;

import android.app.Activity;
import android.content.DialogInterface;
import android.text.InputType;
import android.widget.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.text.DateFormat;
import java.util.Date;

final class InstallmentSheet {
    static void open(Activity host,InvoiceHeader header,double remaining){
        EditText count=new EditText(host);
        count.setInputType(InputType.TYPE_CLASS_NUMBER);
        count.setText(Integer.toString(header.installmentCount>0?header.installmentCount:10));
        count.setSelectAllOnFocus(true);
        var sheet=new ActionSheet(host).title(R.string.plan101_title).setMessage(host.getString(R.string.plan101_note))
                .setView(count).setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.plan101_preview,null);
        if(header.installmentCount>0) sheet.setNeutralButton(R.string.plan101_remove,(d,w)->save(host,header.id,0));
        sheet.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            String n=NumericInputHelper.toAsciiDigits(count.getText().toString()).trim();
            int periods=n.matches("[0-9]{1,3}")?Integer.parseInt(n):0;
            long cents=Math.round(remaining*100);
            if(periods<2 || periods>120 || cents<periods || header.dueDate==null || header.date==null || header.dueDate<header.date){
                count.setError(host.getString(R.string.plan101_invalid));return;
            }
            StringBuilder text=new StringBuilder();
            DateFormat date=DateFormat.getDateInstance();
            for(int i=0;i<periods;i++){
                text.append(i+1).append(" • ").append(date.format(new Date(Installments.due(header.dueDate,i))))
                    .append("    ").append(UIHelper.formatSmartAmount(Installments.amount(cents,periods,i)/100.0)).append("\n");
            }
            sheet.dismiss();
            new ActionSheet(host).title(R.string.plan101_title).setMessage(text.toString())
                .setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.plan101_save,(d,w)->save(host,header.id,periods)).show();
        });
        sheet.show();
    }

    private static void save(Activity host,String id,int count){
        AppExecutors.get().io().execute(()->{
            int message=R.string.plan101_invalid;
            try{
                if(AppDatabase.getDatabase(host.getApplicationContext()).invoiceDao().planInstallments(id,count)==1)
                    message=R.string.plan101_saved;
            }catch(RuntimeException ignored){}
            int result=message;
            host.runOnUiThread(()->{
                if(!host.isDestroyed() && !host.isFinishing()) Toast.makeText(host,result,Toast.LENGTH_LONG).show();
            });
        });
    }
}
