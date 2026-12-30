package com.hpp.accountantpro.ui.reports;

import android.text.*;
import android.view.*;
import android.widget.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.ReportsDao;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportsLiveBinder;
import com.hpp.accountantpro.utils.*;
import java.util.*;

public final class CatalogSearch {
    private final OperationalDetailActivity host;
    private final ReportPanel panel;
    private final List<ReportsDao.Match> items=new ArrayList<>();
    private int generation;

    public static boolean allowed(User user){
        return LedgerReview.allowed(user) && (user.isSuperAdmin || ("ACCOUNTANT".equals(user.roleCode)
                && user.canViewCostPrice && user.canViewCapital && user.canAccessInventory
                && user.canAccessPurchases && user.canViewOthersSales && user.canManageAccounts && user.canManageJournals));
    }

    CatalogSearch(OperationalDetailActivity host){
        this.host=host;
        panel=new ReportPanel(host,null);
    }

    private String text(ReportsDao.Match item){
        int type;
        switch(item.kind){
            case "invoice":type=R.string.cs_invoice;break;
            case "journal":type=R.string.cs_journal;break;
            case "voucher":type=R.string.cs_voucher;break;
            case "account":type=R.string.cs_account;break;
            case "partner":type=R.string.cs_partner;break;
            default:type=R.string.cs_product;
        }
        if("invoice".equals(item.kind)){
            int label="SALES".equals(item.detail)?R.string.sales:"PURCHASE".equals(item.detail)?R.string.purchases:
                    "SALES_RETURN".equals(item.detail)?R.string.invoice_type_sales_return:R.string.invoice_type_purchase_return;
            return host.getString(type)+" · "+item.label+"\n"+host.getString(label);
        }
        return host.getString(type)+" · "+Objects.toString(item.label,"—")+"\n"+Objects.toString(item.detail,"");
    }

    private void details(ReportsDao.Match item){
        int token=++generation;
        AppExecutors.get().io().execute(()->{
            try{
                var db=AppDatabase.getDatabase(host);
                String body;
                if("product".equals(item.kind)){
                    var product=db.productDao().getProductByIdSync(item.target);
                    if(product==null || product.isDeleted)return;
                    body=host.getString(R.string.category)+" · "+Objects.toString(product.categoryName,"—")
                            +"\n"+host.getString(R.string.unit)+" · "+Objects.toString(product.unitName,"—")
                            +"\n"+host.getString(R.string.sell_price_retail)+" · "+UIHelper.formatSmartAmount(product.sellPriceRetail)
                            +"\n"+host.getString(R.string.sell_price_wholesale)+" · "+UIHelper.formatSmartAmount(product.sellPriceWholesale);
                } else if("voucher".equals(item.kind)){
                    var voucher=db.voucherDao().getVoucherByIdSync(item.target);
                    if(voucher==null || voucher.isDeleted)return;
                    body=host.getString("RECEIPT".equals(voucher.type)?R.string.receipt_voucher_receive:R.string.payment_voucher_pay)
                            +"\n"+(voucher.date==null?"—":java.text.DateFormat.getDateInstance().format(new Date(voucher.date)))
                            +"\n"+host.getString(R.string.amount)+" · "+UIHelper.formatSmartAmount(voucher.amount);
                } else body=host.getString(R.string.health_no_account);
                host.runOnUiThread(()->{
                    if(host.valid() && token==generation)new ActionSheet(host).title(text(item)).setMessage(body)
                            .setNegativeButton(R.string.close,null).show();
                });
            }catch(RuntimeException failure){
                host.runOnUiThread(()->{if(host.valid() && token==generation)panel.views.summary.setText(R.string.review_error);});
            }
        });
    }

    void open(){
        var query=panel.views.query;
        var summary=panel.views.summary;
        var records=panel.views.records;
        var adapter=new ArrayAdapter<ReportsDao.Match>(host,android.R.layout.simple_list_item_1,items){
            @Override public View getView(int position,View view,ViewGroup parent){
                var item=items.get(position);
                return ReportPanel.card(parent,view,text(item),item.amount==null?null:UIHelper.formatSmartAmount(item.amount));
            }
        };
        records.setAdapter(adapter);
        records.setOnItemClickListener((parent,v,index,id)->{
            if(!host.valid())return;
            var item=(ReportsDao.Match)parent.getItemAtPosition(index);
            if(item==null)return;
            if("invoice".equals(item.kind)||"journal".equals(item.kind)){
                var finding=new ReportsDao.Finding();
                finding.target=item.target;
                finding.label=item.label;
                new LedgerReview(host).preview(finding,"journal".equals(item.kind),()->panel.attach(host));
            } else if(("partner".equals(item.kind)||"account".equals(item.kind))&&!TextUtils.isEmpty(item.target)){
                ExecutiveReportsLiveBinder.openStatement(host,null,item.target,item.label);
            } else {
                details(item);
            }
        });
        summary.setText(R.string.cs_hint);
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable s){
                int token=++generation;
                String term=ReportPanel.key(s.toString()).trim();
                items.clear();
                adapter.notifyDataSetChanged();
                summary.setText(R.string.cs_hint);
                if(term.length()<2)return;
                summary.setText("…");
                query.postDelayed(()->{
                    if(!host.valid() || token!=generation)return;
                    AppExecutors.get().io().execute(()->{
                        try {
                            var matches=AppDatabase.getDatabase(host).reportsDao().searchCatalog(term);
                            host.runOnUiThread(()->{
                                if(!host.valid() || token!=generation)return;
                                items.addAll(matches.subList(0,Math.min(100,matches.size())));
                                adapter.notifyDataSetChanged();
                                records.setSelection(0);
                                if(matches.size()>100)summary.setText(R.string.cs_limit);
                                else if(items.isEmpty())summary.setText(R.string.report106_empty);
                                else summary.setText(host.getString(R.string.count80_rows)+" · "+items.size());
                            });
                        } catch(RuntimeException failure){
                            host.runOnUiThread(()->{
                                if(host.valid() && token==generation)summary.setText(R.string.review_error);
                            });
                        }
                    });
                },300);
            }
        });
        panel.attach(host);
    }
}
