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

    static String accountFile(android.content.Context c){
        return "ar".equals(c.getResources().getConfiguration().getLocales().get(0).getLanguage())?"accounts-ar.xlsx":"accounts-en.xlsx";
    }

    void start(Uri uri,boolean template){
        if(!host.valid() || uri==null)return;
        if(!"content".equals(uri.getScheme())){fail(R.string.imp_invalid);return;}
        boolean chart="ACCOUNT_IMPORT".equals(host.getIntent().getStringExtra("type"));
        boolean partners="PARTNER_IMPORT".equals(host.getIntent().getStringExtra("type"));
        host.display(new ProgressBar(host));
        AppExecutors.get().io().execute(()->{
            try{
                if(template){
                    try(var in=host.getAssets().open(chart?accountFile(host):ImportTemplates.file(host,partners).replace("-ar.xlsx",".xlsx"));var out=host.getContentResolver().openOutputStream(uri,"wt")){
                        byte[] block=new byte[4096];
                        for(int n;(n=in.read(block))!=-1;)out.write(block,0,n);
                    }
                    host.runOnUiThread(()->{if(host.valid())host.recreate();});
                    return;
                }
                if(chart){
                    try(var in=host.getContentResolver().openInputStream(uri)){previewAccounts(AccountWorkbook.read(in));}
                    return;
                }
                if(partners){
                    try(var in=host.getContentResolver().openInputStream(uri)){previewPartners(PartnerWorkbook.read(in));}
                    return;
                }
                List<ProductWorkbook.Row> rows;
                try(var in=host.getContentResolver().openInputStream(uri)){rows=ProductWorkbook.read(in);}
                var previewDb=AppDatabase.getDatabase(host);
                var dao=previewDb.productDao();
                var destinations=destinations(previewDb,rows);
                List<String> labels=new ArrayList<>();
                int duplicates=0;
                for(var row:rows){
                    boolean conflict=dao.importConflict(row.barcode);
                    if(conflict)duplicates++;
                    labels.add((conflict?host.getString(R.string.imp_duplicate)+" · ":"")+row.number+" · "+row.name+
                            "\n"+row.barcode+" · "+row.unit+"\n"+host.getString(R.string.imp_prices,
                            UIHelper.formatSmartAmount(row.cost),UIHelper.formatSmartAmount(row.retail),UIHelper.formatSmartAmount(row.wholesale))+(row.opening==0?"":"\n"+host.getString(R.string.stock156,
                                    row.warehouse,UnitConversionHelper.formatQty(row.opening),row.unit,
                                    UIHelper.formatSmartAmount(Math.round(row.opening*row.cost*100)/100d))));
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
                            .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.save_data,(d,w)->save(rows,destinations)).show());
                    ((LinearLayout)host.findViewById(R.id.summary).getParent()).addView(button,-1,-2);
                    OperationalDetailActivity.style(button);
                });
            }catch(Exception invalid){
                String line=Objects.toString(invalid.getMessage(),"");
                if(invalid instanceof IllegalArgumentException && line.matches("[0-9]+"))
                    host.runOnUiThread(()->{if(host.valid())Toast.makeText(host,host.getString(R.string.imp_line,line),Toast.LENGTH_LONG).show();});
                fail(chart?R.string.ac155_invalid:partners?R.string.pi_invalid:R.string.imp_invalid);
            }
        });
    }

    private List<com.hpp.accountantpro.data.entities.Account> accounts(AppDatabase db,List<AccountWorkbook> rows){
        var dao=db.accountDao();
        var byId=new HashMap<String,com.hpp.accountantpro.data.entities.Account>();
        for(var a:dao.getAllAccountsFullSync())byId.put(a.id,a);
        List<com.hpp.accountantpro.data.entities.Account> result=new ArrayList<>();
        for(var row:rows){
            var parent=dao.getAccountByCodeSync(row.parent);
            if(!SapAccountGuard.isValidParentForManualAccount(parent,byId) || dao.getAccountByCodeSync(row.code)!=null)
                throw new IllegalArgumentException(String.valueOf(row.line));
            row.opening(parent.nature);
            result.add(parent);
        }
        return result;
    }

    private void previewAccounts(List<AccountWorkbook> rows){
        var db=AppDatabase.getDatabase(host.getApplicationContext());
        var parents=accounts(db,rows);
        var labels=new ArrayList<String>();
        long debit=0,credit=0;
        for(int i=0;i<rows.size();i++){
            var row=rows.get(i);
            debit+=row.debit;
            credit+=row.credit;
            labels.add(row.code+" • "+row.name+"\n"+row.parent+" • "+parents.get(i).name+"\n"+
                    host.getString(R.string.ac155_totals,UIHelper.formatSmartAmount(row.debit/100d),UIHelper.formatSmartAmount(row.credit/100d)));
        }
        String summary=host.getString(R.string.ac155_totals,UIHelper.formatSmartAmount(debit/100d),UIHelper.formatSmartAmount(credit/100d));
        host.runOnUiThread(()->{
            if(!host.valid())return;
            host.rows(summary,labels,null);
            var button=new com.google.android.material.button.MaterialButton(host);
            button.setText(host.getString(R.string.imp_save,rows.size()));
            button.setOnClickListener(v->new ActionSheet(host).title(R.string.ac155_title)
                .setMessage(summary+"\n"+host.getString(R.string.ac155_confirm))
                .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.save_data,(dialog,which)->{
                    if(!host.valid() || saving)return;
                    saving=true;
                    button.setEnabled(false);
                    host.display(new ProgressBar(host));
                    AppExecutors.get().io().execute(()->{
                        try{
                            db.runInTransaction(()->{
                                if(!host.valid() || LocalSessionReset.pending(host))throw new IllegalStateException();
                                var current=accounts(db,rows);
                                var engine=new com.hpp.accountantpro.accounting.AccountingEngine(host.getApplicationContext(),db);
                                for(int i=0;i<rows.size();i++){
                                    var row=rows.get(i);
                                    var parent=current.get(i);
                                    var seen=parents.get(i);
                                    if(!Objects.equals(seen.id,parent.id) || !Objects.equals(seen.name,parent.name)
                                        || !Objects.equals(seen.nature,parent.nature) || !Objects.equals(seen.type,parent.type)
                                        || seen.level!=parent.level)throw new IllegalStateException();
                                    var account=new com.hpp.accountantpro.data.entities.Account(row.name,row.code,parent.type,
                                            parent.nature,parent.level+1,true,parent.id);
                                    account.isSynced=false;
                                    db.accountDao().insert(account);
                                    if(row.credit+row.debit>0)engine.postAccountOpeningBalanceSync(account,
                                            row.opening(parent.nature),host.getIntent().getStringExtra("actor"));
                                }
                                if(!host.valid() || LocalSessionReset.pending(host))throw new IllegalStateException();
                            });
                        }catch(RuntimeException e){fail(R.string.ac155_invalid);return;}
                        SyncManager.triggerSync(host.getApplicationContext());
                        host.runOnUiThread(()->{
                            if(!host.valid())return;
                            Toast.makeText(host,host.getString(R.string.ac155_done,rows.size()),Toast.LENGTH_LONG).show();
                            host.finish();
                        });
                    });
                }).show());
            ((LinearLayout)host.findViewById(R.id.summary).getParent()).addView(button,-1,-2);
            OperationalDetailActivity.style(button);
        });
    }

    private void previewPartners(List<PartnerWorkbook.Row> rows){
        var dao=AppDatabase.getDatabase(host).partnerDao();
        var index=new PartnerWorkbook.Index(dao.includingArchivedForImport());
        List<String> labels=new ArrayList<>();
        int duplicates=0;
        java.math.BigDecimal due=java.math.BigDecimal.ZERO,owed=due;
        for(var row:rows){
            boolean conflict=!index.add(row.name,row.phone);
            if(conflict)duplicates++;
            if(row.debit>0)due=due.add(java.math.BigDecimal.valueOf(row.debit));
            else owed=owed.subtract(java.math.BigDecimal.valueOf(row.debit));
            int type="CUSTOMER".equals(row.type)?R.string.partner_option_customer:
                    "SUPPLIER".equals(row.type)?R.string.partner_option_supplier:R.string.partner_option_both;
            labels.add((conflict?host.getString(R.string.pi_duplicate)+" · ":"")+row.number+" · "+row.name+
                    " · "+host.getString(type)+"\n"+row.phone+" "+row.address+"\n"+
                    host.getString(row.debit==0?R.string.ops_opening:row.debit>0?R.string.debit126:R.string.credit126)+
                    " "+UIHelper.formatSmartAmount(Math.abs(row.debit)));
        }
        int conflicts=duplicates;
        String summary=host.getString(R.string.pi_preview,rows.size(),conflicts,due.toPlainString(),owed.toPlainString());
        host.runOnUiThread(()->{
            if(!host.valid())return;
            host.rows(summary,labels,null);
            if(conflicts>0)return;
            var button=new com.google.android.material.button.MaterialButton(host);
            button.setText(host.getString(R.string.imp_save,rows.size()));
            button.setOnClickListener(v->new ActionSheet(host).title(R.string.pi_title)
                    .setMessage(summary+"\n"+host.getString(R.string.pi_confirm))
                    .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.save_data,(d,w)->{
                        if(saving || !host.valid())return;
                        saving=true;
                        button.setEnabled(false);
                        host.display(new ProgressBar(host));
                        AppExecutors.get().io().execute(()->{
                            try{
                                com.hpp.accountantpro.data.AppRepository.getInstance(host.getApplication())
                                        .importPartnersSync(rows,host.getIntent().getStringExtra("company"),
                                                host.getIntent().getStringExtra("actor"));
                            }catch(RuntimeException invalid){fail(R.string.pi_failed);return;}
                            host.runOnUiThread(()->{
                                if(!host.valid())return;
                                Toast.makeText(host,host.getString(R.string.pi_done,rows.size()),Toast.LENGTH_LONG).show();
                                host.finish();
                            });
                        });
                    }).show());
            ((LinearLayout)host.findViewById(R.id.summary).getParent()).addView(button,-1,-2);
            OperationalDetailActivity.style(button);
        });
    }

    private void fail(int message){
        host.runOnUiThread(()->{if(host.valid())OperationalDetailActivity.failed(host,message);});
    }

    private static Map<String,String> destinations(AppDatabase db,List<ProductWorkbook.Row> rows){
        var stores=db.storeDao().getAllStoresSync();
        Map<String,String> result=new HashMap<>();
        for(var row:rows){
            if(row.warehouse.isEmpty())continue;
            String id=null;
            for(var store:stores){
                if(!row.warehouse.equals(Objects.toString(store.name,"").trim()))continue;
                if(id!=null)throw new IllegalArgumentException(String.valueOf(row.number));
                id=store.id;
            }
            if(id==null)throw new IllegalArgumentException(String.valueOf(row.number));
            result.put(row.barcode,id);
        }
        return result;
    }

    private void save(List<ProductWorkbook.Row> rows,Map<String,String> destinations){
        if(!host.valid() || saving)return;
        saving=true;
        host.display(new ProgressBar(host));
        AppExecutors.get().io().execute(()->{
            try{
                var db=AppDatabase.getDatabase(host);
                db.runInTransaction(()->{
                    if(!host.valid())throw new IllegalStateException();
                    var store=Objects.requireNonNull(db.storeDao().getDefaultStoreSync());
                    if(!destinations.equals(destinations(db,rows)) || LocalSessionReset.pending(host))throw new IllegalStateException();
                    var engine=new com.hpp.accountantpro.accounting.AccountingEngine(host.getApplicationContext(),db);
                    for(var row:rows){
                        if(db.productDao().importConflict(row.barcode))throw new IllegalStateException();
                        Product product=new Product();
                        product.name=row.name;
                        product.barcode=row.barcode;
                        product.unitName=row.unit;
                        product.costPrice=row.cost;
                        product.sellPriceRetail=row.retail;
                        product.sellPriceWholesale=row.wholesale;
                        product.defaultStoreId=destinations.getOrDefault(row.barcode,store.id);
                        db.productDao().insertImported(product);
                        if(row.opening>0){
                            db.stockDao().insert(new com.hpp.accountantpro.data.entities.StockBalance(product.id,product.defaultStoreId,row.opening));
                            engine.recordOpeningStockSync(product.id,product.defaultStoreId,row.opening,row.cost,host.getIntent().getStringExtra("actor"));
                        }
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
