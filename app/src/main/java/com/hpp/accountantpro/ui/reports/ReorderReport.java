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

public final class ReorderReport {
    public static final class Basket extends androidx.lifecycle.ViewModel {
        final Map<Demand,String> selected=new LinkedHashMap<>();
        List<Demand> rows;
        List<String> labels;
        int lead;
        boolean reviewing;
        final String requestId=UUID.randomUUID().toString();
        final java.util.concurrent.atomic.AtomicBoolean saving=new java.util.concurrent.atomic.AtomicBoolean();
    }
    private final Basket basket;
    private final Activity host;
    private final String company,uid;
    private final long now=System.currentTimeMillis();

    static boolean allowed(User u){
        return LedgerReview.allowed(u) && (u.isSuperAdmin || (u.canAccessPurchases && u.canAddPurchaseInvoice && u.canAccessInventory));
    }

    private ReorderReport(Activity host,User u){
        this.host=host;
        basket=new androidx.lifecycle.ViewModelProvider((OperationalDetailActivity)host).get(Basket.class);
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
        OperationalDetailActivity page=(OperationalDetailActivity)host;
        page.getOnBackPressedDispatcher().addCallback(page,new androidx.activity.OnBackPressedCallback(true){
            @Override public void handleOnBackPressed(){
                if(report.basket.reviewing)report.show(false);
                else if(report.basket.selected.isEmpty())host.finish();
                else new ActionSheet(host).title(R.string.order94_draft)
                        .setMessage(host.getString(R.string.req_discard))
                        .setNegativeButton(R.string.cancel,null)
                        .setPositiveButton(R.string.req_leave,(dialog,which)->host.finish()).show();
            }
        });
        if(report.basket.rows!=null){report.show(report.basket.reviewing);return;}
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
                        +(row.pending>0?host.getString(R.string.req153_pending,qty(row.pending))+"\n":"")
                        +host.getString(R.string.order94_buy,qty(Math.max(0,row.stock)/daily),
                        qty(ReorderMath.quantity(row.sold,row.stock+row.pending,lead)),Objects.toString(row.unit,"")));
                }
                host.runOnUiThread(()->{
                    if(!active())return;
                    basket.rows=rows;
                    basket.labels=lines;
                    basket.lead=lead;
                    show(false);
                });
            } catch(RuntimeException e){
                host.runOnUiThread(()->{if(active()) OperationalDetailActivity.failed(host,R.string.idle83_error);});
            }
        });
    }

    private static String qty(double value){return UnitConversionHelper.formatQty(value);}

    private String line(Demand row){
        return row.name+"  "+Objects.toString(row.barcode,"")+"\n"+
                host.getString(R.string.order94_qty)+" · "+basket.selected.get(row)+" "+Objects.toString(row.unit,"");
    }

    private void show(boolean review){
        if(!active())return;
        basket.reviewing=review && !basket.selected.isEmpty();
        OperationalDetailActivity page=(OperationalDetailActivity)host;
        List<Demand> visible=basket.reviewing?new ArrayList<>(basket.selected.keySet()):basket.rows;
        List<String> labels=new ArrayList<>();
        for(int i=0;i<visible.size();i++){
            Demand row=visible.get(i);
            String amount=basket.selected.get(row);
            labels.add(basket.reviewing?line(row):basket.labels.get(i)+(amount==null?"":"\n✓ "+amount+" "+Objects.toString(row.unit,"")));
        }
        page.rows(basket.reviewing?host.getString(R.string.req_note):host.getString(R.string.order94_summary,basket.lead),
                labels,i->draft(visible.get(i),basket.lead));
        if(basket.selected.isEmpty())return;
        LinearLayout panel=(LinearLayout)host.findViewById(R.id.summary).getParent();
        var action=new com.google.android.material.button.MaterialButton(host);
        action.setText(host.getString(basket.reviewing?R.string.order94_share:R.string.req_review)+" · "+basket.selected.size());
        action.setAllCaps(false);
        action.setOnClickListener(v->{
            if(!active())return;
            if(!basket.reviewing){show(true);return;}
            StringBuilder text=new StringBuilder(host.getString(R.string.order94_draft));
            int index=0;
            for(Demand row:basket.selected.keySet()){
                text.append("\n\n").append(++index).append(". ").append(line(row));
                if(text.length()>60000){
                    Toast.makeText(host,R.string.req_limit,Toast.LENGTH_LONG).show();
                    return;
                }
            }
            var intent=new android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                    .putExtra(android.content.Intent.EXTRA_TEXT,text.toString());
            host.startActivity(android.content.Intent.createChooser(intent,host.getString(R.string.order94_share)));
        });
        panel.addView(action,-1,-2);
        OperationalDetailActivity.style(action);
        if(basket.reviewing){
            var create=new com.google.android.material.button.MaterialButton(host);
            create.setText(R.string.request153);
            create.setOnClickListener(v->{if(active())new PurchaseRequest(host,basket,company,uid).open();});
            panel.addView(create,-1,-2);
            OperationalDetailActivity.style(create);
        }
    }

    private void draft(Demand row,int lead){
        if(!active()) return;
        String name=row.name+"  "+Objects.toString(row.barcode,"");
        EditText input=new EditText(host);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        input.setText(basket.selected.getOrDefault(row,String.valueOf(ReorderMath.quantity(row.sold,row.stock+row.pending,lead))));
        input.setSelectAllOnFocus(true);
        var sheet=new ActionSheet(host).title(R.string.order94_draft)
                .setMessage(name+"\n"+host.getString(R.string.order94_qty)+" • "+Objects.toString(row.unit,""))
                .setView(input).setNegativeButton(android.R.string.cancel,null)
                .setPositiveButton(basket.selected.containsKey(row)?R.string.save_data:R.string.req_add,null);
        if(basket.selected.containsKey(row))sheet.setNeutralButton(R.string.req_remove,(dialog,which)->{
            if(active()){basket.selected.remove(row);show(basket.reviewing);}
        });
        sheet.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!active()) return;
            String amount=NumericInputHelper.toAsciiDigits(input.getText().toString()).trim().replace(',','.').replace('٫','.');
            if(!amount.matches("[0-9]{1,15}([.][0-9]{1,3})?") || Double.parseDouble(amount)<=0){
                input.setError(host.getString(R.string.order94_qty));
                return;
            }
            basket.selected.put(row,amount);
            show(basket.reviewing);
            sheet.dismiss();
        });
        sheet.show();
    }
}
