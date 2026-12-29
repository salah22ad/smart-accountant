package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.widget.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.ReportsDao.Demand;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

final class ReorderReport {
    private final Activity host;
    private final String company,uid;
    private final long now=System.currentTimeMillis();

    static boolean allowed(User u){
        return LedgerReview.allowed(u) && (u.isSuperAdmin || (u.canAccessPurchases && u.canAddPurchaseInvoice && u.canAccessInventory));
    }

    private ReorderReport(Activity host,User u){
        this.host=host;
        uid=u.id;
        company=PrefsManager.getInstance(host).getString(PrefsManager.KEY_ACTIVE_COMPANY_ID);
    }

    private boolean active(){
        if(host.isFinishing() || host.isDestroyed()) return false;
        User u=SessionManager.getInstance(host).getCurrentUser();
        return allowed(u) && Objects.equals(uid,u.id) &&
                Objects.equals(company,PrefsManager.getInstance(host).getString(PrefsManager.KEY_ACTIVE_COMPANY_ID));
    }

    static void open(Activity host){
        User u=SessionManager.getInstance(host).getCurrentUser();
        if(!allowed(u)){host.finish();return;}
        ReorderReport report=new ReorderReport(host,u);
        EditText days=new EditText(host);
        days.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        days.setText("5");
        days.setSelectAllOnFocus(true);
        var sheet=new ActionSheet(host).title(R.string.order94_title)
                .setMessage(host.getString(R.string.order94_note)+"\n"+host.getString(R.string.order94_lead))
                .setView(days).setPositiveButton(R.string.order94_show,null)
                .setNegativeButton(android.R.string.cancel,(d,w)->host.finish());
        sheet.setOnCancelListener(d->host.finish());
        sheet.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            String value=NumericInputHelper.toAsciiDigits(days.getText().toString()).trim();
            if(!value.matches("[0-9]{1,3}") || Integer.parseInt(value)<1 || Integer.parseInt(value)>365){
                days.setError(host.getString(R.string.order94_lead));
                return;
            }
            sheet.dismiss();
            report.load(Integer.parseInt(value));
        });
        sheet.show();
    }

    private void load(int lead){
        AppExecutors.get().io().execute(()->{
            try {
                var rows=AppDatabase.getDatabase(host.getApplicationContext()).reportsDao()
                        .purchaseNeeds(now-TimeUnit.DAYS.toMillis(30),now,lead);
                List<String> lines=new ArrayList<>();
                for(Demand row:rows){
                    double daily=row.sold/30;
                    lines.add(row.name+"  "+Objects.toString(row.barcode,"")+"\n"
                        +host.getString(R.string.order94_stock,qty(row.stock),qty(daily))+"\n"
                        +host.getString(R.string.order94_buy,qty(Math.max(0,row.stock)/daily),
                        qty(ReorderMath.quantity(row.sold,row.stock,lead)),Objects.toString(row.unit,"")));
                }
                host.runOnUiThread(()->{
                    if(active()) OperationalDetailActivity.results(host,host.getString(R.string.order94_summary,lead),
                            lines,index->draft(rows.get(index),lead));
                });
            } catch(RuntimeException e){
                host.runOnUiThread(()->{if(active()) OperationalDetailActivity.failed(host,R.string.idle83_error);});
            }
        });
    }

    private static String qty(double value){return UnitConversionHelper.formatQty(value);}

    private void draft(Demand row,int lead){
        if(!active()) return;
        String name=row.name+"  "+Objects.toString(row.barcode,"");
        EditText input=new EditText(host);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setText(String.valueOf(ReorderMath.quantity(row.sold,row.stock,lead)));
        input.setSelectAllOnFocus(true);
        var sheet=new ActionSheet(host).title(R.string.order94_draft)
                .setMessage(name+"\n"+host.getString(R.string.order94_qty)+" • "+Objects.toString(row.unit,""))
                .setView(input).setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(R.string.order94_share,null);
        sheet.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!active()) return;
            String amount=NumericInputHelper.toAsciiDigits(input.getText().toString()).trim().replace(',','.').replace('٫','.');
            if(!amount.matches("[0-9]{1,15}([.][0-9]{1,3})?") || Double.parseDouble(amount)<=0){
                input.setError(host.getString(R.string.order94_qty));
                return;
            }
            String text=host.getString(R.string.order94_draft)+"\n"+name+"\n"+
                    host.getString(R.string.order94_qty)+" "+amount+" "+Objects.toString(row.unit,"");
            var intent=new android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(android.content.Intent.EXTRA_TEXT,text);
            host.startActivity(android.content.Intent.createChooser(intent,host.getString(R.string.order94_share)));
            sheet.dismiss();
        });
        sheet.show();
    }
}
