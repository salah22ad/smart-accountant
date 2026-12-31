package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.content.DialogInterface;
import android.widget.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.*;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.util.*;

final class PurchaseRequest {
    private final Activity host;
    private final ReorderReport.Basket basket;
    private final String company,actor;

    PurchaseRequest(Activity host,ReorderReport.Basket basket,String company,String actor){
        this.host=host;
        this.basket=basket;
        this.company=company;
        this.actor=actor;
    }

    private boolean active(){
        var current=SessionManager.getInstance(host).getCurrentUser();
        return !host.isFinishing() && !host.isDestroyed() && current!=null
            && Objects.equals(actor,current.id) && ReorderReport.allowed(current)
            && Objects.equals(company,NotificationHelper.company(host)) && !LocalSessionReset.pending(host);
    }
    private static boolean supplier(Partner p){
        return p!=null && !p.isDeleted && ("BOTH".equals(p.type) || "SUPPLIER".equals(p.type));
    }
    private void failed(){
        host.runOnUiThread(()->{
            basket.saving.set(false);
            if(active())Toast.makeText(host,R.string.req153_error,Toast.LENGTH_LONG).show();
        });
    }
    void open(){
        if(!basket.saving.compareAndSet(false,true))return;
        AppExecutors.get().io().execute(()->{
            try{
                var db=AppDatabase.getDatabase(host.getApplicationContext());
                var partners=db.partnerDao().getAllPartnersSync();
                partners.removeIf(p->!supplier(p));
                var stores=db.storeDao().getAllStoresSync();
                host.runOnUiThread(()->{
                    basket.saving.set(false);
                    if(!active() || !basket.reviewing)return;
                    var form=new LinearLayout(host);
                    form.setOrientation(LinearLayout.VERTICAL);
                    List<String> labels=new ArrayList<>();
                    labels.add(host.getString(R.string.req153_supplier));
                    for(var p:partners)labels.add(p.name+" • "+Objects.toString(p.phone,""));
                    Spinner vendor=select(form,labels);
                    List<String> names=new ArrayList<>();
                    names.add(host.getString(R.string.req153_store));
                    for(var store:stores)names.add(store.name);
                    Spinner store=select(form,names);
                    var sheet=new ActionSheet(host).title(R.string.request153).setMessage(host.getString(R.string.req153_help))
                            .setView(form).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.save,null);
                    sheet.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
                        int p=vendor.getSelectedItemPosition()-1,s=store.getSelectedItemPosition()-1;
                        if(p<0 || s<0){Toast.makeText(host,R.string.req153_error,Toast.LENGTH_LONG).show();return;}
                        if(!active() || !basket.saving.compareAndSet(false,true))return;
                        var lines=new LinkedHashMap<>(basket.selected);
                        v.setEnabled(false);
                        sheet.setCancelable(false);
                        sheet.getButton(DialogInterface.BUTTON_NEGATIVE).setEnabled(false);
                        AppExecutors.get().io().execute(()->{
                            try{
                                db.runInTransaction(()->{
                                    if(!active() || lines.isEmpty())throw new IllegalStateException();
                                    var invoice=db.invoiceDao();
                                    if(invoice.getInvoiceHeaderByIdSync(basket.requestId)!=null)throw new IllegalStateException();
                                    var user=db.userDao().getUserByIdSync(actor);
                                    String location=stores.get(s).id,partner=partners.get(p).id;
                                    if(user==null || user.isDeleted || !user.isActive || !ReorderReport.allowed(user)
                                        || !supplier(db.partnerDao().getPartnerByIdSync(partner))
                                        || db.storeDao().getAllStoresSync().stream().noneMatch(x->location.equals(x.id)))
                                        throw new IllegalStateException();
                                    var h=new InvoiceHeader();
                                    h.id=basket.requestId;
                                    h.type="PURCHASE";
                                    h.status="DRAFT";
                                    h.invoiceNumber="TMP-PUR-R-"+h.id.substring(0,8);
                                    h.date=System.currentTimeMillis();
                                    h.userId=actor;
                                    h.partnerId=partner;
                                    h.paymentType="CASH";
                                    h.currencyId=db.currencyDao().getBaseCurrencySync().id;
                                    var boxes=DrawerPolicy.visible(user,db.boxDao().getAllActiveBoxesSync());
                                    for(var box:boxes){
                                        if(h.boxId==null || box.id.equals(user.defaultBoxId))h.boxId=box.id;
                                    }
                                    invoice.insertHeader(h);
                                    for(var entry:lines.entrySet()){
                                        var row=entry.getKey();
                                        var product=db.productDao().getProductByIdSync(row.productId);
                                        if(product==null || product.isDeleted || "SERVICE".equals(product.type)
                                            || !Objects.equals(product.unitName,row.unit))throw new IllegalStateException();
                                        var d=new InvoiceDetail();
                                        d.invoiceId=h.id;
                                        d.storeId=location;
                                        d.productId=product.id;
                                        d.unitName=product.unitName;
                                        d.conversionFactor=1;
                                        d.quantity=Double.parseDouble(entry.getValue());
                                        d.price=d.costPrice=product.costPrice;
                                        double gross=d.quantity*d.price;
                                        if(!Double.isFinite(gross) || d.quantity<=0 || gross<0 || gross>=9e13)
                                            throw new IllegalArgumentException();
                                        d.total=Math.round(gross*100)/100d;
                                        invoice.insertDetail(d);
                                    }
                                    invoice.updateInvoiceTotal(h.id);
                                    if(!active())throw new IllegalStateException();
                                });
                                host.runOnUiThread(()->{
                                    basket.selected.clear();
                                    basket.reviewing=false;
                                    basket.saving.set(false);
                                    if(active()){
                                        sheet.dismiss();
                                        Toast.makeText(host,R.string.req153_done,Toast.LENGTH_LONG).show();
                                        host.finish();
                                    }
                                });
                            }catch(RuntimeException e){
                                host.runOnUiThread(()->{if(active())sheet.dismiss();});
                                failed();
                            }
                        });
                    });
                    sheet.show();
                });
            }catch(RuntimeException e){failed();}
        });
    }
    private Spinner select(LinearLayout form,List<String> options){
        var field=new Spinner(host);
        field.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_spinner_dropdown_item,options));
        field.setMinimumHeight((int)(56*host.getResources().getDisplayMetrics().density));
        form.addView(field,-1,-2);
        return field;
    }
}
