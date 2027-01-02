package com.hpp.accountantpro.ui.inventory;

import android.app.Activity;
import com.hpp.accountantpro.accounting.SerialHold;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.utils.AppExecutors;
import com.hpp.accountantpro.sync.SyncManager;
import android.text.InputType;
import android.widget.*;
import com.google.firebase.functions.FirebaseFunctions;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.NotificationHelper;
import java.util.*;
import java.util.function.Consumer;
import java.text.DateFormat;

public final class BranchDesk {
    private final Activity host;
    private final String company,uid;
    private boolean busy;
    public BranchDesk(Activity a){
        host=a;
        company=NotificationHelper.company(a);
        uid=NotificationHelper.uid();
    }
    private String s(int id){return host.getString(id);}
    private ActionSheet sheet(int title){return new ActionSheet(host).title(title);}
    private LinearLayout group(){
        var layout=new LinearLayout(host);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }
    private EditText field(LinearLayout form,int hint){
        var input=new EditText(host);
        input.setHint(hint);
        form.addView(input);
        return input;
    }
    private void call(String action,Consumer<Map<?,?>> done,Object... args){
        if(busy||!NotificationHelper.active(host,company,uid))return;
        busy=true;
        var wait=sheet(R.string.wait205).setView(new ProgressBar(host));
        wait.setCancelable(false);
        wait.show();
        var data=new HashMap<String,Object>();
        data.put("companyId",company);
        data.put("action",action);
        for(int i=0;i<args.length;i+=2)data.put((String)args[i],args[i+1]);
        FirebaseFunctions.getInstance().getHttpsCallable("branchDesk").call(data).addOnCompleteListener(t->{
            busy=false;
            wait.dismiss();
            if(host.isDestroyed()||host.isFinishing()||!NotificationHelper.active(host,company,uid))return;
            if(t.isSuccessful()){done.accept((Map<?,?>)t.getResult().getData());return;}
            String msg=String.valueOf(t.getException().getMessage());
            int error="access".equals(msg)?R.string.access205:"assignment".equals(msg)?R.string.assignment205:
                "missing".equals(msg)?R.string.missing205:"source".equals(msg)?R.string.source205:
                "duplicate".equals(msg)?R.string.duplicate205:"serial".equals(msg)?R.string.invalid205:R.string.error205;
            sheet(error).setNegativeButton(android.R.string.ok,null).show();
        });
    }
    @SuppressWarnings("unchecked")
    private List<Map<?,?>> rows(Map<?,?> data,String key){return (List<Map<?,?>>)data.get(key);}
    public void branches(){
        call("list",m->{
            var items=rows(m,"branches");
            boolean owner=Boolean.TRUE.equals(m.get("owner"));
            var labels=new ArrayList<String>();
            if(owner){labels.add(s(R.string.new205));labels.add(s(R.string.compare205));}
            for(var b:items)labels.add(b.get("name").toString());
            sheet(R.string.branch205).setMessage(s(owner?R.string.branch_help205:R.string.member205))
                .setItems(labels.toArray(new String[0]),(d,i)->{
                    if(!owner){serials();return;}
                    if(i==1){compare();return;}
                    edit(m,i==0?null:items.get(i-2));
                }).show();
        });
    }
    private void edit(Map<?,?> data,Map<?,?> current){
        var form=group();
        var name=field(form,R.string.name205);
        if(current!=null)name.setText(current.get("name").toString());
        var selected=new ArrayList<Map<String,Object>>();
        for(var r:rows(data,"resources")){
            var box=new CheckBox(host);
            String group=r.get("group").toString();
            String label=s(group.equals("members")?R.string.employee205:group.equals("boxes")?R.string.box205:R.string.store205);
            for(var b:rows(data,"branches"))if(b.get("id").equals(r.get("branch")))label+=" · "+b.get("name");
            box.setText(r.get("name")+"\n"+label);
            if(current!=null&&current.get("id").equals(r.get("branch"))){
                box.setChecked(true);
                box.setEnabled(false);
            }
            var item=new HashMap<String,Object>();
            item.put("group",group);
            item.put("id",r.get("id"));
            box.setOnCheckedChangeListener((v,on)->{if(on)selected.add(item);else selected.remove(item);});
            form.addView(box);
        }
        sheet(R.string.branch205).setMessage(s(R.string.assign205)).setView(form)
            .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.review205,(d,w)->
              sheet(R.string.review205).setMessage(name.getText()+" · "+selected.size()+"\n"+s(R.string.assign205))
                .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.save205,(x,y)->
                  call("save",v->{SyncManager.triggerSyncNow(host);branches();},"name",name.getText().toString(),"revision",data.get("revision"),
                    "branch",current==null?null:current.get("id"),"resources",selected)).show()).show();
    }
    private void compare(){
        call("compare",m->{
            var form=group();
            for(var row:rows(m,"rows")){
                var card=new TextView(host);
                card.setBackgroundResource(R.drawable.bg_exec_search);
                card.setTextSize(16);
                int gap=(int)(14*host.getResources().getDisplayMetrics().density);
                card.setPadding(gap,gap,gap,gap);
                card.setText(host.getString(R.string.values205,row.get("name"),number(row,"sales"),number(row,"buy"),
                    number(row,"incoming"),number(row,"outgoing")));
                form.addView(card);
            }
            sheet(R.string.compare205).setMessage(s(R.string.compare_help205)+" "+m.get("unmatched"))
                .setView(form).setNegativeButton(android.R.string.ok,null).show();
        });
    }
    private String number(Map<?,?> m,String k){
        return new java.text.DecimalFormat("#,##0.####").format(m.get(k));
    }
    public void drafts(){
        var prefs=SerialHold.prefs(host,company);
        AppExecutors.get().io().execute(()->{
            var dao=AppDatabase.getDatabase(host).invoiceDao();
            var labels=new ArrayList<String>();
            var actions=new ArrayList<Runnable>();
            for(var h:dao.getDraftInvoicesByTypeSync("SALES")){
                for(var line:dao.getInvoiceDetailsSync(h.id)){
                    if(!prefs.getBoolean("tracked/"+line.productId,false))continue;
                    double qty=line.quantity*line.conversionFactor;
                    String key=SerialHold.key(h.id,line.productId,line.id);
                    String existing=prefs.getString(key+"/ids","");
                    String label=h.invoiceNumber+" · "+line.productName+" × "+qty;
                    labels.add(label+(existing.isEmpty()?"":" ✓"));
                    actions.add(()->{
                        var form=group();
                        var input=field(form,R.string.transfer205);
                        input.setText(existing);
                        input.setEnabled(existing.isEmpty());
                        var days=field(form,R.string.days205);
                        days.setInputType(InputType.TYPE_CLASS_NUMBER);
                        days.setVisibility(existing.isEmpty()?0:8);
                        var view=sheet(R.string.hold205).setMessage(label).setView(form);
                        view.setNegativeButton(R.string.cancel,null);
                        boolean release=!existing.isEmpty();
                        view.setPositiveButton(release?R.string.release205:R.string.hold205,(d,w)->{
                            String ids=input.getText().toString().trim();
                            int warranty=0;
                            try{if(days.length()>0)warranty=Integer.parseInt(days.getText().toString());}
                            catch(NumberFormatException e){warranty=-1;}
                            if(warranty<0||warranty>3650){
                                Toast.makeText(host,R.string.days205,Toast.LENGTH_LONG).show();
                                drafts();return;
                            }
                            if(release)prefs.edit().remove(key+"/store").apply();
                            call(release?"release":"reserve",result->{
                                var edit=prefs.edit();
                                if(release)edit.remove(key+"/ids").remove(key+"/qty").remove(key+"/store");
                                else edit.putString(key+"/ids",ids).putString(key+"/store",(String)result.get("store"))
                                    .putInt(key+"/qty",(int)qty);
                                edit.apply();
                                drafts();
                            },"days",warranty,"product",line.productId,"invoice",h.id,"line",line.id,"qty",release?prefs.getInt(key+"/qty",0):qty,"serials",ids);
                        }).show();
                    });
                }
            }
            host.runOnUiThread(()->{
                if(host.isFinishing()||host.isDestroyed()||!NotificationHelper.active(host,company,uid))return;
                sheet(R.string.hold205).setMessage(s(labels.isEmpty()?R.string.empty205:R.string.required205))
                    .setItems(labels.toArray(new String[0]),(d,i)->actions.get(i).run()).show();
            });
        });
    }
    public void serials(){
        var form=group();
        var serial=field(form,R.string.lookup205);
        sheet(R.string.serial205).setMessage(s(R.string.instructions205)).setView(form)
            .setPositiveButton(R.string.search205,(d,w)->call("lookup",this::result,"serials",serial.getText().toString()))
            .setNegativeButton(R.string.movements205,(d,w)->moves(null)).show();
    }
    private String kind(Object key){
        switch(key.toString()){
            case "PURCHASE":return s(R.string.purchase205);
            case "SALE":return s(R.string.sale205);
            case "SALES_RETURN":return s(R.string.return205);
            case "PURCHASE_RETURN":return s(R.string.supplier205);
            case "TRANSFER":return s(R.string.tr_title);
            case "IN":return s(R.string.available205);
            case "SOLD":return s(R.string.sold205);
            default:return s(R.string.returned205);
        }
    }
    private void result(Map<?,?> m){
        long until=((Number)m.get("until")).longValue();
        var dates=DateFormat.getDateInstance();
        var detail=new StringBuilder().append(m.get("name")).append(" · ").append(m.get("store"))
            .append("\n").append(kind(m.get("state"))).append("\n");
        if(until>0)detail.append(s(until>System.currentTimeMillis()?R.string.until205:R.string.expired205)).append(" ").append(dates.format(new Date(until)));
        else detail.append(s(R.string.none205));
        detail.append("\n").append(m.get("customer")).append("\n");
        for(var e:rows(m,"history"))detail.append("\n").append(dates.format(new Date(((Number)e.get("time")).longValue())))
            .append(" · ").append(kind(e.get("kind"))).append(" · ").append(e.get("source"));
        sheet(R.string.serial205).setMessage(detail).setNegativeButton(android.R.string.ok,null).show();
    }
    private void moves(Object cursor){
        call("moves",m->{
            var items=rows(m,"rows");
            var labels=new ArrayList<String>();
            for(var r:items)labels.add(kind(r.get("kind"))+" · "+r.get("number")+"\n"+r.get("name")+" × "+r.get("qty")+" · "+r.get("store")+
                (rows(r,"serials").isEmpty()?"":" ✓"));
            if(m.get("cursor")!=null)labels.add(s(R.string.next205));
            var view=sheet(R.string.movements205).setMessage(s(labels.isEmpty()?R.string.empty205:R.string.instructions205));
            view.setItems(labels.toArray(new String[0]),(d,i)->{
                if(i==items.size())moves(m.get("cursor"));
                else bind(items.get(i));
            }).show();
        },"cursor",cursor);
    }
    private void bind(Map<?,?> row){
        var list=(List<?>)row.get("serials");
        if(!list.isEmpty()){
            sheet(R.string.serial205).setItems(list.toArray(new String[0]),(d,i)->
                call("lookup",this::result,"serials",list.get(i))).show();
            return;
        }
        var form=group();
        var serial=field(form,R.string.transfer205);
        var days=field(form,R.string.days205);
        days.setInputType(InputType.TYPE_CLASS_NUMBER);
        days.setVisibility("SALE".equals(row.get("kind"))?0:8);
        sheet(R.string.serial205).setMessage(row.get("name")+" × "+row.get("qty")+" · "+row.get("number")+"\n"+s(R.string.bind205))
            .setView(form).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.review205,(d,w)->{
                int n;
                try{n=days.length()==0?0:Integer.parseInt(days.getText().toString());}
                catch(NumberFormatException ex){n=-1;}
                if(n<0||n>3650){Toast.makeText(host,R.string.days205,Toast.LENGTH_LONG).show();bind(row);return;}
                final int warranty=n;
                sheet(R.string.review205).setMessage(row.get("name")+" · "+row.get("number")+"\n"+serial.getText()+"\n"+s(R.string.days205)+" · "+n)
                    .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.save205,(x,y)->
                    call("bind",v->{
                        if("PURCHASE".equals(row.get("kind")))SerialHold.prefs(host,company).edit().putBoolean("tracked/"+row.get("product"),true).apply();
                        SyncManager.triggerSyncNow(host);
                        Toast.makeText(host,R.string.saved205,Toast.LENGTH_LONG).show();
                    },
                        "id",row.get("id"),"serials",serial.getText().toString(),"days",warranty)).show();
            }).show();
    }
}
