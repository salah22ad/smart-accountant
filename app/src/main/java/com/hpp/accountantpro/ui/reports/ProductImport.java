package com.hpp.accountantpro.ui.reports;

import android.net.Uri;
import android.widget.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.sync.SyncManager;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.util.*;

final class ProductImport {
    private final OperationalDetailActivity host;
    private boolean saving;
    ProductImport(OperationalDetailActivity host){this.host=host;}

    void start(Uri uri,boolean template){
        if(!host.valid() || uri==null)return;
        if(!"content".equals(uri.getScheme())){fail(R.string.imp_invalid);return;}
        host.display(new ProgressBar(host));
        AppExecutors.get().io().execute(()->{
            try{
                if(template){
                    try(var in=host.getAssets().open("products.xlsx");var out=host.getContentResolver().openOutputStream(uri,"wt")){
                        byte[] block=new byte[4096];
                        for(int n;(n=in.read(block))!=-1;)out.write(block,0,n);
                    }
                    host.runOnUiThread(()->{if(host.valid())host.recreate();});
                    return;
                }
                List<ProductWorkbook.Row> rows;
                try(var in=host.getContentResolver().openInputStream(uri)){rows=ProductWorkbook.read(in);}
                var dao=AppDatabase.getDatabase(host).productDao();
                List<String> labels=new ArrayList<>();
                int duplicates=0;
                for(var row:rows){
                    boolean conflict=dao.importConflict(row.barcode);
                    if(conflict)duplicates++;
                    labels.add((conflict?host.getString(R.string.imp_duplicate)+" · ":"")+row.number+" · "+row.name+
                            "\n"+row.barcode+" · "+row.unit+"\n"+host.getString(R.string.imp_prices,
                            UIHelper.formatSmartAmount(row.cost),UIHelper.formatSmartAmount(row.retail),UIHelper.formatSmartAmount(row.wholesale)));
                }
                int count=duplicates;
                host.runOnUiThread(()->{
                    if(!host.valid())return;
                    host.rows(host.getString(R.string.imp_preview,rows.size(),count),labels,null);
                    if(count>0)return;
                    var button=new com.google.android.material.button.MaterialButton(host);
                    button.setText(host.getString(R.string.imp_save,rows.size()));
                    button.setOnClickListener(v->new ActionSheet(host).title(R.string.imp_title)
                            .setMessage(host.getString(R.string.imp_confirm,rows.size()))
                            .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.save_data,(d,w)->save(rows)).show());
                    ((LinearLayout)host.findViewById(R.id.summary).getParent()).addView(button,-1,-2);
                    OperationalDetailActivity.style(button);
                });
            }catch(Exception invalid){
                String line=Objects.toString(invalid.getMessage(),"");
                if(invalid instanceof IllegalArgumentException && line.matches("[0-9]+"))
                    host.runOnUiThread(()->{if(host.valid())Toast.makeText(host,host.getString(R.string.imp_line,line),Toast.LENGTH_LONG).show();});
                fail(R.string.imp_invalid);
            }
        });
    }

    private void fail(int message){
        host.runOnUiThread(()->{if(host.valid())OperationalDetailActivity.failed(host,message);});
    }

    private void save(List<ProductWorkbook.Row> rows){
        if(!host.valid() || saving)return;
        saving=true;
        host.display(new ProgressBar(host));
        AppExecutors.get().io().execute(()->{
            try{
                var db=AppDatabase.getDatabase(host);
                db.runInTransaction(()->{
                    if(!host.valid())throw new IllegalStateException();
                    var store=Objects.requireNonNull(db.storeDao().getDefaultStoreSync());
                    for(var row:rows){
                        if(db.productDao().importConflict(row.barcode))throw new IllegalStateException();
                        Product product=new Product();
                        product.name=row.name;
                        product.barcode=row.barcode;
                        product.unitName=row.unit;
                        product.costPrice=row.cost;
                        product.sellPriceRetail=row.retail;
                        product.sellPriceWholesale=row.wholesale;
                        product.defaultStoreId=store.id;
                        db.productDao().insertImported(product);
                    }
                    if(!host.valid())throw new IllegalStateException();
                });
            }catch(RuntimeException error){fail(R.string.imp_failed);return;}
            host.runOnUiThread(()->{
                if(!host.valid())return;
                SyncManager.triggerSync(host);
                Toast.makeText(host,host.getString(R.string.imp_done,rows.size()),Toast.LENGTH_LONG).show();
                host.finish();
            });
        });
    }
}
