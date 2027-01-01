package com.hpp.accountantpro.ui.inventory;

import com.hpp.accountantpro.data.dao.StockMovementDao.OperationRow;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import com.google.android.material.textfield.*;
import com.google.firebase.functions.FirebaseFunctions;
import com.hpp.accountantpro.R;

import com.hpp.accountantpro.sync.SyncManager;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.util.*;

final class ExpiredInventory {
    private final StockOperationsActivity host;
    private final OperationRow product;
    private final String company,uid;
    private final View launch;

    ExpiredInventory(StockOperationsActivity host,OperationRow product,View launch){
        this.host=host;
        this.product=product;
        this.launch=launch;
        company=NotificationHelper.company(host);
        uid=NotificationHelper.uid();
    }

    private boolean active(){
        return host.authorized() && !host.isFinishing() && !host.isDestroyed() && NotificationHelper.active(host,company,uid);
    }

    private void message(int resource){
        Toast.makeText(host,resource,Toast.LENGTH_LONG).show();
    }

    void open(){
        if(!active() || !launch.isEnabled())return;
        host.busy(true);
        var data=new HashMap<String,Object>();
        data.put("companyId",company);
        data.put("productId",product.id);
        data.put("action","list");
        FirebaseFunctions.getInstance().getHttpsCallable("expiredInventory").call(data).addOnCompleteListener(task->{
            if(!active())return;
            host.busy(false);
            if(!task.isSuccessful()){message(R.string.exp_failed);return;}
            var rows=new ArrayList<Map<?,?>>();
            for(Object raw:(List<?>)((Map<?,?>)task.getResult().getData()).get("rows")){
                var row=(Map<?,?>)raw;
                if(product.storeId.equals(row.get("store")))rows.add(row);
            }
            if(rows.size()==1){edit(rows.get(0));return;}
            if(rows.isEmpty()){message(R.string.exp_empty);return;}
            String[] labels=new String[rows.size()];
            for(int i=0;i<rows.size();i++)labels[i]=label((Map<?,?>)rows.get(i));
            new ActionSheet(host).title(product.name).setMessage(host.getString(R.string.exp_help))
                    .setItems(labels,(d,i)->edit((Map<?,?>)rows.get(i))).show();
        });
    }

    private String label(Map<?,?> row){
        String code=(String)row.get("lot");
        return row.get("name")+" • "+(code.isEmpty()?host.getString(R.string.exp_legacy):code)
                +"\n"+row.get("expiry")+" • "+UnitConversionHelper.formatQty(((Number)row.get("quantity")).doubleValue())
                +" "+product.unitName;
    }

    private TextInputEditText field(LinearLayout form,int hint,int type){
        var box=new TextInputLayout(host);
        box.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        box.setHint(hint);
        var input=new TextInputEditText(box.getContext());
        input.setInputType(type);
        box.addView(input);
        var params=new LinearLayout.LayoutParams(-1,-2);
        params.topMargin=(int)(14*host.getResources().getDisplayMetrics().density);
        form.addView(box,params);
        return input;
    }

    private void edit(Map<?,?> row){
        double available=((Number)row.get("quantity")).doubleValue();
        double cost=((Number)row.get("cost")).doubleValue();
        var form=new LinearLayout(host);
        form.setOrientation(LinearLayout.VERTICAL);
        var qty=field(form,R.string.exp_quantity,InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        var reason=field(form,R.string.exp_reason,InputType.TYPE_CLASS_TEXT);
        var sheet=new ActionSheet(host).title(R.string.exp_title).setMessage(product.name+"\n"+label(row)+"\n"+host.getString(R.string.exp_help)).setView(form)
                .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.exp_review,null);
        sheet.show();
        String key=UUID.randomUUID().toString();
        var review=sheet.getButton(DialogInterface.BUTTON_POSITIVE);
        review.setOnClickListener(v->{
            double q=NumericInputHelper.parseDouble(qty.getText().toString());
            String note=reason.getText().toString().trim();
            if(!Double.isFinite(q)||q<=0||q>available||Math.abs(q*10000-Math.rint(q*10000))>1e-6){
                qty.setError(host.getString(R.string.tr_invalid));return;
            }
            if(note.length()<3 || note.length()>250){reason.setError(host.getString(R.string.exp_reason));return;}
            var request=new HashMap<String,Object>();
            for(String k:new String[]{"store","lot","expiry","book","cost"})request.put(k,row.get(k));
            request.put("companyId",company);
            request.put("productId",product.id);
            request.put("action","dispose");
            request.put("requestId",key);
            request.put("quantity",q);
            request.put("available",available);
            request.put("reason",note);
            review.setEnabled(false);
            var confirm=new ActionSheet(host).title(product.name)
                    .setMessage(label(row)+"\n"+host.getString(R.string.exp_confirm,UnitConversionHelper.formatQty(q),
                            UIHelper.formatSmartAmount(Math.round(q*cost*100+1e-8)/100d))+"\n"+note)
                    .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.exp_post,(d,i)->{
                        sheet.dismiss();
                        if(!active())return;
                        host.busy(true);
                        FirebaseFunctions.getInstance().getHttpsCallable("expiredInventory").call(request)
                                .addOnCompleteListener(task->{
                                    if(!active())return;
                                    host.busy(false);
                                    SyncManager.triggerSyncNow(host);
                                    message(task.isSuccessful()?R.string.exp_done:R.string.exp_failed);
                                });
                    });
            confirm.setOnDismissListener(d->review.setEnabled(true));
            confirm.show();
        });
    }
}
