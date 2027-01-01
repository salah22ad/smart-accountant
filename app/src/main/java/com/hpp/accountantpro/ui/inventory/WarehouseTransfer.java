package com.hpp.accountantpro.ui.inventory;

import android.app.Activity;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.View;
import android.widget.*;
import com.google.android.material.textfield.*;
import com.google.firebase.functions.FirebaseFunctions;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.*;
import com.hpp.accountantpro.sync.SyncManager;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.util.*;

final class WarehouseTransfer {
    static boolean allowed(User actor) {
        return actor!=null && (actor.isSuperAdmin || (actor.canAccessInventory && actor.canEditStock
                && StaffReports.category(actor)!=3));
    }

    static void open(Activity host, Product product, View launch) {
        if(product==null || !launch.isEnabled())return;
        String company=NotificationHelper.company(host), uid=NotificationHelper.uid();
        if(!NotificationHelper.active(host,company,uid))return;
        launch.setEnabled(false);
        var db=AppDatabase.getDatabase(host.getApplicationContext());
        AppExecutors.get().io().execute(()->{
            var stores=db.storeDao().getAllStoresSync();
            Map<String,Double> balances=new HashMap<>();
            for(var balance:db.stockDao().getBalancesForProductSync(product.id))
                balances.put(balance.storeId,balance.quantity);
            host.runOnUiThread(()->{
                if(host.isFinishing() || host.isDestroyed())return;
                launch.setEnabled(true);
                if(!NotificationHelper.active(host,company,uid))return;
                if(stores.size()<2){
                    Toast.makeText(host,R.string.tr_stores,Toast.LENGTH_LONG).show();
                    return;
                }
                var form=new LinearLayout(host);
                form.setOrientation(LinearLayout.VERTICAL);
                String[] labels=new String[stores.size()];
                for(int i=0;i<labels.length;i++){
                    Store s=stores.get(i);
                    labels[i]=s.name+"  •  "+UnitConversionHelper.formatQty(balances.getOrDefault(s.id,0d));
                }
                int[] selected={-1,-1};
                for(int i=0;i<2;i++){
                    int position=i;
                    var button=new com.google.android.material.button.MaterialButton(host,null,
                            com.google.android.material.R.attr.materialButtonOutlinedStyle);
                    String title=host.getString(i==0?R.string.tr_from:R.string.tr_to);
                    button.setText(title);
                    button.setOnClickListener(v->new ActionSheet(host).title(title)
                            .setItems(labels,(d,index)->{
                                selected[position]=index;
                                button.setText(title+" • "+labels[index]);
                            }).show());
                    form.addView(button);
                }
                var field=new TextInputLayout(host);
                field.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
                field.setHint(host.getString(R.string.tr_quantity,product.unitName));
                var input=new TextInputEditText(field.getContext());
                input.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
                field.addView(input);
                form.addView(field);
                var sheet=new ActionSheet(host).title(R.string.tr_title)
                        .setMessage(product.name+"\n"+host.getString(R.string.tr_note)).setView(form)
                        .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.tr_send,null);
                sheet.show();
                String request=UUID.randomUUID().toString();
                var send=sheet.getButton(DialogInterface.BUTTON_POSITIVE);
                send.setOnClickListener(v->{
                    if(!NotificationHelper.active(host,company,uid) ||
                            !allowed(SessionManager.getInstance(host).getCurrentUser())){sheet.dismiss();return;}
                    double qty=NumericInputHelper.parseDouble(input.getText().toString());
                    if(selected[0]<0 || selected[1]<0 || selected[0]==selected[1]){
                        field.setError(host.getString(R.string.tr_stores));return;
                    }
                    String from=stores.get(selected[0]).id;
                    double expected=balances.getOrDefault(from,0d);
                    if(!Double.isFinite(qty) || qty<=0 || qty>expected || Math.abs(qty*10000-Math.rint(qty*10000))>1e-6){
                        field.setError(host.getString(R.string.tr_invalid));return;
                    }
                    field.setError(null);
                    send.setEnabled(false);
                    sheet.setCancelable(false);
                    sheet.getButton(DialogInterface.BUTTON_NEGATIVE).setEnabled(false);
                    input.setEnabled(false);
                    for(int i=0;i<2;i++)form.getChildAt(i).setEnabled(false);
                    Map<String,Object> data=new HashMap<>();
                    data.put("companyId",company);data.put("requestId",request);
                    data.put("from",from);data.put("to",stores.get(selected[1]).id);
                    data.put("quantity",qty);data.put("expected",expected);data.put("productId",product.id);
                    FirebaseFunctions.getInstance().getHttpsCallable("transferStock").call(data)
                            .addOnCompleteListener(task->{
                                if(host.isDestroyed() || host.isFinishing())return;
                                sheet.dismiss();
                                if(!NotificationHelper.active(host,company,uid))return;
                                SyncManager.triggerSyncNow(host);
                                Toast.makeText(host,task.isSuccessful()?R.string.tr_ok:R.string.tr_failed,Toast.LENGTH_LONG).show();
                            });
                });
            });
        });
    }
}
