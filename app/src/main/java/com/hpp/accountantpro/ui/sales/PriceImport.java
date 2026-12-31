package com.hpp.accountantpro.ui.sales;

import android.app.Activity;
import android.content.DialogInterface;
import android.net.Uri;
import android.widget.Toast;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public final class PriceImport {
    private final Activity host;
    private final String company,uid;
    private final Map<String,Long> changes=new LinkedHashMap<>();
    private final Map<String,Map<String,Object>> previous=new HashMap<>();

    private boolean active(){
        return !host.isFinishing() && !host.isDestroyed() && PriceSettings.manager(host)
                && NotificationHelper.active(host,company,uid);
    }

    public PriceImport(Activity activity,Uri file){
        host=activity;
        company=NotificationHelper.company(host);
        uid=NotificationHelper.uid();
        if(active()){
            Toast.makeText(host,R.string.price151_loading,Toast.LENGTH_SHORT).show();
            AppExecutors.get().io().execute(()->load(file));
        }
    }

    private void load(Uri file){
        int row=0;
        try(var stream=host.getContentResolver().openInputStream(file)){
            var lines=PriceWorkbook.read(stream);
            var db=AppDatabase.getDatabase(host.getApplicationContext());
            var base=db.currencyDao().getBaseCurrencySync();
            Map<String,String> labels=new LinkedHashMap<>();
            for(var line:lines){
                row=line.row;
                if(db.productDao().checkBarcodeExists(line.barcode)!=1)throw new IllegalArgumentException();
                var product=db.productDao().getProductByBarcodeSync(line.barcode);
                String key=PriceBook.key("list",line.list,PriceBook.item(product.id,null,1,base.id));
                if(changes.put(key,line.cents)!=null)throw new IllegalArgumentException();
                labels.put(key,line.list+" • "+product.name+" ("+product.unitName+") • "+line.barcode);
            }
            row=0;
            if(!active())return;
            var refs=PriceBook.collection(company);
            List<String> keys=new ArrayList<>(changes.keySet());
            for(int i=0;i<keys.size();i+=10){
                var query=refs.whereIn(FieldPath.documentId(),keys.subList(i,Math.min(keys.size(),i+10)));
                for(var doc:Tasks.await(query.get(Source.SERVER),20,TimeUnit.SECONDS))
                    previous.put(doc.getId(),doc.getData());
            }
            StringBuilder preview=new StringBuilder(base.code);
            for(String key:keys){
                Map<String,Object> old=previous.get(key);
                preview.append("\n\n").append(labels.get(key)).append("\n")
                    .append(old==null?"—":UIHelper.formatSmartAmount((Long)old.get("value")/100d))
                    .append("  →  ").append(UIHelper.formatSmartAmount(changes.get(key)/100d));
            }
            host.runOnUiThread(()->review(preview.toString()));
        }catch(Exception invalid){
            String detail=row>0?String.valueOf(row):invalid instanceof IllegalArgumentException?invalid.getMessage():null;
            String message=detail!=null && detail.matches("[0-9]+")?
                    host.getString(R.string.price151_row,detail):host.getString(R.string.price150_error);
            host.runOnUiThread(()->{if(active())Toast.makeText(host,message,Toast.LENGTH_LONG).show();});
        }
    }

    private void review(String preview){
        if(!active())return;
        var sheet=new ActionSheet(host).title(R.string.price151_import).setMessage(preview)
            .setPositiveButton(R.string.save,null).setNegativeButton(R.string.cancel,null);
        sheet.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!active())return;
            v.setEnabled(false);
            sheet.setCancelable(false);
            var refs=PriceBook.collection(company);
            FirebaseFirestore.getInstance().runTransaction(tx->{
                for(String key:changes.keySet()){
                    if(!Objects.equals(previous.get(key),tx.get(refs.document(key)).getData()))
                        throw new IllegalStateException();
                }
                for(var entry:changes.entrySet()){
                    Map<String,Object> data=new HashMap<>();
                    data.put("value",entry.getValue());
                    data.put("author",uid);
                    data.put("updatedAt",FieldValue.serverTimestamp());
                    tx.set(refs.document(entry.getKey()),data);
                }
                return true;
            }).addOnCompleteListener(task->{
                sheet.dismiss();
                if(active())Toast.makeText(host,task.isSuccessful()?R.string.price150_done:R.string.price150_error,Toast.LENGTH_LONG).show();
            });
        });
        sheet.show();
    }
}
