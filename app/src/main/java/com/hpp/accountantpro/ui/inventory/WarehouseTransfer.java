package com.hpp.accountantpro.ui.inventory;

import com.hpp.accountantpro.data.dao.StockMovementDao.OperationRow;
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

    static void open(StockOperationsActivity host, OperationRow product, View launch) {
        if(product==null || !launch.isEnabled())return;
        String company=NotificationHelper.company(host), uid=NotificationHelper.uid();
        if(!host.authorized() || !NotificationHelper.active(host,company,uid))return;
        host.busy(true);
        var db=AppDatabase.getDatabase(host.getApplicationContext());
        AppExecutors.get().io().execute(()->{
            var stores=db.storeDao().getAllStoresSync();
            Map<String,Double> balances=new HashMap<>();
            for(var balance:db.stockDao().getBalancesForProductSync(product.id))
                balances.put(balance.storeId,balance.quantity);
            host.runOnUiThread(()->{
                if(host.isFinishing() || host.isDestroyed())return;
                host.busy(false);
                if(!host.authorized() || !NotificationHelper.active(host,company,uid))return;
                if(!stores.removeIf(store->product.storeId.equals(store.id)) || stores.isEmpty()){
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
                int[] destination={-1};
                var source=new TextView(host);
                source.setText(host.getString(R.string.tr_from)+" • "+product.storeName+" • "
                        +UnitConversionHelper.formatQty(product.quantity)+" "+Objects.toString(product.unitName,""));
                form.addView(source);
                var button=new com.google.android.material.button.MaterialButton(host,null,
                        com.google.android.material.R.attr.materialButtonOutlinedStyle);
                String title=host.getString(R.string.tr_to);
                button.setText(title);
                button.setOnClickListener(v->new ActionSheet(host).title(title)
                        .setItems(labels,(d,index)->{
                            destination[0]=index;
                            button.setText(title+" • "+labels[index]);
                        }).show());
                form.addView(button);
                var field=new TextInputLayout(host);
                field.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
                field.setHint(host.getString(R.string.tr_quantity,product.unitName));
                var input=new TextInputEditText(field.getContext());
                input.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
                field.addView(input);
                form.addView(field);
                var serials=new EditText(host);
                serials.setHint(R.string.transfer205);
                form.addView(serials);
                var sheet=new ActionSheet(host).title(R.string.tr_title)
                        .setMessage(product.name+"\n"+host.getString(R.string.tr_note)).setView(form)
                        .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.tr_send,null);
                sheet.show();
                String request=UUID.randomUUID().toString();
                var send=sheet.getButton(DialogInterface.BUTTON_POSITIVE);
                send.setOnClickListener(v->{
                    if(!host.authorized() || !NotificationHelper.active(host,company,uid) ||
                            !allowed(SessionManager.getInstance(host).getCurrentUser())){sheet.dismiss();return;}
                    double qty=NumericInputHelper.parseDouble(input.getText().toString());
                    if(destination[0]<0){
                        field.setError(host.getString(R.string.tr_stores));return;
                    }
                    String from=product.storeId;
                    double expected=balances.getOrDefault(from,0d);
                    if(!Double.isFinite(qty) || qty<=0 || qty>product.quantity || qty>expected || Math.abs(qty*10000-Math.rint(qty*10000))>1e-6){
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
                    data.put("serials",serials.getText().toString().trim());
                    data.put("from",from);data.put("to",stores.get(destination[0]).id);
                    data.put("quantity",qty);data.put("expected",expected);data.put("productId",product.id);
                    FirebaseFunctions.getInstance().getHttpsCallable("transferStock").call(data)
                            .addOnCompleteListener(task->{
                                if(host.isDestroyed() || host.isFinishing())return;
                                sheet.dismiss();
                                if(!host.authorized() || !NotificationHelper.active(host,company,uid))return;
                                SyncManager.triggerSyncNow(host);
                                Toast.makeText(host,task.isSuccessful()?R.string.tr_ok:R.string.tr_failed,Toast.LENGTH_LONG).show();
                            });
                });
            });
        });
    }
}
