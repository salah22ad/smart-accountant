package com.hpp.accountantpro.ui.sales;

import android.app.Activity;
import android.content.DialogInterface;
import android.widget.*;
import android.view.View;
import android.text.InputType;
import com.google.firebase.firestore.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.util.*;

public final class PriceSettings {
    private final Activity host;
    private final String company,uid;
    private static final int[] SOURCES={R.string.price150_contract,R.string.last_customer,
            R.string.price150_list,R.string.last_product,R.string.sell_price_retail};
    public static boolean manager(Activity host){
        var user=SessionManager.getInstance(host).getCurrentUser();
        return user!=null && (user.isSuperAdmin || "ADMIN".equals(user.roleCode));
    }
    private PriceSettings(Activity h){
        host=h; company=NotificationHelper.company(h);uid=NotificationHelper.uid();
    }
    private boolean active(){
        return !host.isFinishing() && !host.isDestroyed() && manager(host) && NotificationHelper.active(host,company,uid);
    }
    private static String pref(PrefsManager p){return "priority150."+p.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID);}
    static String priority(PrefsManager p){
        return SellingPrice.order(p.getString(pref(p)),p.getBoolean(PrefsManager.LIST_FIRST,false));
    }
    public static void open(Activity h){
        new PriceSettings(h).menu();
    }
    private void menu(){
        if(!manager(host))return;
        new ActionSheet(host).title(R.string.price150_title)
                .setItems(new String[]{host.getString(R.string.price150_order),host.getString(R.string.price150_assign),
                        host.getString(R.string.price150_list),host.getString(R.string.price150_contract)},(d,i)->{
                    if(i==0){order();return;}
                    if(!active()){error();return;}
                    AppExecutors.get().io().execute(()->{
                        try{
                            var db=AppDatabase.getDatabase(host.getApplicationContext());
                            List<Partner> customers=new ArrayList<>();
                            if(i!=2)for(var customer:db.partnerDao().getAllPartnersSync())
                                if(!customer.isDeleted && !"SUPPLIER".equals(customer.type))customers.add(customer);
                            host.runOnUiThread(()->{if(active())edit(i,customers);});
                        }catch(RuntimeException problem){host.runOnUiThread(this::error);}
                    });
                }).show();
    }
    private void order(){
        var prefs=PrefsManager.getInstance(host);
        StringBuilder sequence=new StringBuilder(priority(prefs));
        LinearLayout form=new LinearLayout(host);
        form.setOrientation(LinearLayout.VERTICAL);
        Button[] buttons=new Button[5];
        Runnable refresh=()->{
            for(int i=0;i<5;i++)buttons[i].setText((i+1)+"  "+host.getString(SOURCES["TCLGB".indexOf(sequence.charAt(i))])+(i>0?"  ↑":""));
        };
        for(int i=0;i<5;i++){
            int index=i;
            var button=new com.google.android.material.button.MaterialButton(host,null,
                    com.google.android.material.R.attr.materialButtonOutlinedStyle);
            buttons[i]=button;
            button.setOnClickListener(v->{
                if(index>0){
                    char item=sequence.charAt(index);
                    sequence.deleteCharAt(index);sequence.insert(index-1,item);refresh.run();
                }
            });
            form.addView(button);
        }
        refresh.run();
        new ActionSheet(host).title(R.string.price150_order).setMessage(host.getString(R.string.price150_help))
                .setView(form).setPositiveButton(R.string.save,(d,w)->{
                    if(manager(host) && company.equals(NotificationHelper.company(host)))prefs.saveString(pref(prefs),sequence.toString());
                }).setNegativeButton(R.string.cancel,null).show();
    }
    private void error(){
        if(!host.isFinishing() && !host.isDestroyed())Toast.makeText(host,R.string.price150_error,Toast.LENGTH_LONG).show();
    }
    private EditText field(LinearLayout form,int label){
        var text=new EditText(host);text.setHint(label);text.setSingleLine(true);form.addView(text);return text;
    }
    private void edit(int mode,List<Partner> customers){
        var form=new LinearLayout(host);
        form.setOrientation(LinearLayout.VERTICAL);
        var customer=new AutoCompleteTextView(host);
        customer.setHint(R.string.price150_customer);
        customer.setThreshold(1);
        form.addView(customer);
        if(mode==2)customer.setVisibility(View.GONE);
        Map<String,String> names=new LinkedHashMap<>();
        for(Partner p:customers){
            String label=p.name+" • "+Objects.toString(p.phone,"");
            String unique=label;
            for(int i=2;names.containsKey(unique);i++)unique=label+" ("+i+")";
            names.put(unique,p.id);
        }
        customer.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_dropdown_item_1line,new ArrayList<>(names.keySet())));
        var list=field(form,R.string.price150_list);
        if(mode==3)list.setVisibility(View.GONE);
        var barcode=field(form,R.string.c145_code);
        if(mode==1)barcode.setVisibility(View.GONE);
        var sheet=new ActionSheet(host).title(mode==1?R.string.price150_assign:mode==2?R.string.price150_list:R.string.price150_contract)
                .setMessage(host.getString(R.string.price150_edit)).setView(form)
                .setPositiveButton(R.string.price150_review,null).setNegativeButton(R.string.cancel,null);
        sheet.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            if(!active())return;
            String partner=names.get(customer.getText().toString());
            String group=list.getText().toString().trim();
            if(mode!=2 && partner==null){customer.setError(host.getString(R.string.price150_customer));return;}
            if(group.length()>64 || (mode==2 && group.isEmpty())){list.setError(host.getString(R.string.price150_list));return;}
            String label=mode==2?group:customer.getText().toString();
            if(mode==1){
                sheet.dismiss();
                review(PriceBook.key("customer",partner),label,group);
                return;
            }
            String code=NumericInputHelper.toAsciiDigits(barcode.getText().toString()).trim();
            if(code.isEmpty()){barcode.setError(host.getString(R.string.c145_code));return;}
            v.setEnabled(false);
            AppExecutors.get().io().execute(()->{
                try{
                    var db=AppDatabase.getDatabase(host.getApplicationContext());
                    var unit=db.productUnitDao().getUnitByBarcodeSync(code);
                    var product=unit==null?db.productDao().getProductByBarcodeSync(code):db.productDao().getProductByIdSync(unit.productId);
                    var base=db.currencyDao().getBaseCurrencySync();
                    if(product==null || product.isDeleted || base==null)throw new IllegalArgumentException();
                    var units=db.productUnitDao().getUnitsForProductSync(product.id);
                    List<String> labels=new ArrayList<>(),keys=new ArrayList<>();
                    labels.add(product.name+" · "+product.unitName);
                    keys.add(PriceBook.item(product.id,null,1,base.id));
                    for(var u:units){
                        labels.add(product.name+" · "+u.unitName+" × "+UIHelper.formatSmartAmount(u.conversionFactor));
                        keys.add(PriceBook.item(product.id,u.id,u.conversionFactor,base.id));
                    }
                    host.runOnUiThread(()->{
                        if(!active() || !sheet.isShowing())return;
                        sheet.dismiss();
                        new ActionSheet(host).title(label).setItems(labels.toArray(new String[0]),(d,index)->
                            review(PriceBook.key(mode==2?"list":"contract",mode==2?group:partner,keys.get(index)),
                                    label+"\n"+labels.get(index)+" • "+base.code,null)).show();
                    });
                }catch(RuntimeException ex){host.runOnUiThread(()->{v.setEnabled(true);error();});}
            });
        });
        sheet.show();
    }
    private void review(String key,String label,String assignment){
        if(!active())return;
        var ref=PriceBook.collection(company).document(key);
        ref.get(Source.SERVER).addOnCompleteListener(task->{
            if(!active())return;
            if(!task.isSuccessful()){error();return;}
            var old=task.getResult();
            var form=new LinearLayout(host);
            var input=field(form,assignment==null?R.string.sell_price:R.string.price150_list);
            if(assignment==null){
                input.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
                if(old.exists())input.setText(java.math.BigDecimal.valueOf(old.getLong("value"),2).toPlainString());
            }else input.setText(assignment.isEmpty()?Objects.toString(old.get("value"),""):assignment);
            var sheet=new ActionSheet(host).title(label).setMessage(host.getString(R.string.price150_delete))
                    .setView(form).setPositiveButton(R.string.save,null).setNegativeButton(R.string.cancel,null);
            sheet.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
                if(!active())return;
                String value=input.getText().toString().trim();
                Object parsed;
                try{
                    parsed=assignment==null?PayrollMath.cents(value):value;
                    if(!value.isEmpty() && (value.length()>64 || parsed.equals(0L)))throw new IllegalArgumentException();
                }catch(IllegalArgumentException invalid){input.setError(host.getString(R.string.price150_error));return;}
                v.setEnabled(false);
                FirebaseFirestore.getInstance().runTransaction(tx->{
                    if(!Objects.equals(tx.get(ref).getData(),old.getData()))throw new IllegalStateException();
                    if(value.isEmpty())tx.delete(ref);
                    else{
                        Map<String,Object> data=new HashMap<>();
                        data.put("author",uid);data.put("value",parsed);data.put("updatedAt",FieldValue.serverTimestamp());
                        tx.set(ref,data);
                    }
                    return true;
                }).addOnCompleteListener(saved->{
                    if(!active())return;
                    sheet.dismiss();
                    Toast.makeText(host,saved.isSuccessful()?R.string.price150_done:R.string.price150_error,Toast.LENGTH_LONG).show();
                });
            });
            sheet.show();
        });
    }
}
