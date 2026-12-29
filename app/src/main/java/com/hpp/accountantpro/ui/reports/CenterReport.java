package com.hpp.accountantpro.ui.reports;

import android.content.DialogInterface;
import android.text.InputType;
import android.widget.*;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.functions.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.DashboardDao.CenterEntry;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

final class CenterReport {
    private final OperationalDetailActivity host;
    private final String uid,company;
    private final Map<String,Allocation> allocations=new HashMap<>();
    private final Map<String,List<Share>> centers=new TreeMap<>();
    private long start,end;
    private boolean saving;

    private static final class Allocation {
        long version;
        final Map<String,Integer> weights=new LinkedHashMap<>();
    }

    private static final class Share {
        final CenterEntry row;
        final long revenue,expense;
        Share(CenterEntry row,long revenue,long expense){
            this.row=row;
            this.revenue=revenue;
            this.expense=expense;
        }
    }

    static boolean allowed(User u){
        return u!=null && (u.isSuperAdmin || "ADMIN".equals(u.roleCode) ||
                ("ACCOUNTANT".equals(u.roleCode) && u.canViewReports && u.canViewCostPrice));
    }

    CenterReport(OperationalDetailActivity host){
        this.host=host;
        uid=NotificationHelper.uid();
        company=NotificationHelper.company(host);
    }

    private boolean active(){
        return !host.isFinishing() && !host.isDestroyed() && NotificationHelper.active(host,company,uid)
                && allowed(SessionManager.getInstance(host).getCurrentUser());
    }

    void open(){
        if(!active()){host.finish();return;}
        int[] periods={1,7,30,90,365};
        String[] labels=new String[periods.length];
        for(int i=0;i<periods.length;i++) labels[i]=host.getString(R.string.idle83_days,periods[i]);
        var picker=new ActionSheet(host).title(R.string.cc103_title).setMessage(host.getString(R.string.cc103_note))
                .setItems(labels,(d,i)->{
                    ZoneId zone=ZoneId.systemDefault();
                    LocalDate tomorrow=LocalDate.now(zone).plusDays(1);
                    start=tomorrow.minusDays(periods[i]).atStartOfDay(zone).toInstant().toEpochMilli();
                    end=tomorrow.atStartOfDay(zone).toInstant().toEpochMilli()-1;
                    load();
                });
        picker.setOnCancelListener(d->host.finish());
        picker.show();
    }

    private static String key(CenterEntry row){
        return CostAllocation.key(row.sourceId,row.kind,row.ref);
    }

    private void load(){
        if(!active()) return;
        host.display(new ProgressBar(host));
        AppExecutors.get().io().execute(()->{
            try{
                var dao=AppDatabase.getDatabase(host.getApplicationContext()).dashboardDao();
                var rows=dao.centerEntries(start,end);
                Set<String> keys=new LinkedHashSet<>();
                for(var row:rows) keys.add(key(row));
                var all=new ArrayList<>(keys);
                allocations.clear();
                centers.clear();
                for(int i=0;i<all.size();i+=100){
                    if(!active())return;
                    Map<String,Object> data=new HashMap<>();
                    data.put("companyId",company);
                    data.put("action","read");
                    data.put("keys",new ArrayList<>(all.subList(i,Math.min(all.size(),i+100))));
                    var response=Tasks.await(FirebaseFunctions.getInstance().getHttpsCallable("costCenters")
                            .call(data),35,TimeUnit.SECONDS);
                    for(Object record:(List<?>)((Map<?,?>)response.getData()).get("rows")){
                        var doc=(Map<?,?>)record;
                        Allocation allocation=new Allocation();
                        allocation.version=((Number)doc.get("version")).longValue();
                        for(Object raw:(List<?>)doc.get("parts")){
                            var part=(Map<?,?>)raw;
                            allocation.weights.put((String)part.get("name"),((Number)part.get("weight")).intValue());
                        }
                        allocations.put((String)doc.get("key"),allocation);
                    }
                }
                for(var row:rows){
                    var weights=allocations.computeIfAbsent(key(row),k->new Allocation()).weights;
                    var revenue=CostAllocation.split(row.revenue,weights);
                    var cost=CostAllocation.split(row.expense,weights);
                    for(String name:revenue.keySet())
                        centers.computeIfAbsent(name,k->new ArrayList<>()).add(new Share(row,revenue.get(name),cost.get(name)));
                }
                host.runOnUiThread(()->{if(active()) summary();});
            }catch(Exception e){
                if(e instanceof InterruptedException) Thread.currentThread().interrupt();
                host.runOnUiThread(()->{if(active()) OperationalDetailActivity.failed(host,R.string.cc103_error);});
            }
        });
    }

    private String money(long cents){return UIHelper.formatSmartAmount(cents/100.0);}
    private String name(String value){return value.isEmpty()?host.getString(R.string.cc103_none):value;}
    private String values(long revenue,long expense){
        return host.getString(R.string.cc103_values,money(revenue),money(expense))+"\n"+
                host.getString(R.string.cc103_net,money(revenue-expense));
    }

    private void summary(){
        List<String> names=new ArrayList<>(centers.keySet()),labels=new ArrayList<>();
        long net=0;
        for(String center:names){
            long revenue=0,expense=0;
            for(Share share:centers.get(center)){
                revenue+=share.revenue;
                expense+=share.expense;
            }
            net+=revenue-expense;
            labels.add(name(center)+"\n"+values(revenue,expense));
        }
        var format=java.text.DateFormat.getDateInstance();
        String dates=format.format(new Date(start))+" – "+format.format(new Date(end));
        host.rows(dates+"\n"+host.getString(R.string.cc103_net,money(net)),labels,i->details(names.get(i)));
    }

    private void details(String center){
        if(!active())return;
        List<String> labels=new ArrayList<>();
        labels.add("↩ "+host.getString(R.string.cc103_all));
        var shares=centers.get(center);
        var format=java.text.DateFormat.getDateInstance();
        for(var share:shares){
            var row=share.row;
            labels.add(row.number+" • "+format.format(new Date(row.posted))+"\n"+
                    Objects.toString(row.label,"")+"\n"+values(share.revenue,share.expense));
        }
        host.rows(name(center),labels,i->{
            if(!active()) return;
            if(i==0){summary();return;}
            var actor=SessionManager.getInstance(host).getCurrentUser();
            if(!actor.isSuperAdmin && !"ADMIN".equals(actor.roleCode) && !actor.canManageJournals){
                Toast.makeText(host,R.string.err_no_journal_permission,Toast.LENGTH_SHORT).show();
                return;
            }
            edit(shares.get(i-1).row);
        });
    }

    private void add(LinearLayout form,String name,int weight){
        if(form.getChildCount()>=10)return;
        LinearLayout line=new LinearLayout(host);
        AutoCompleteTextView center=new AutoCompleteTextView(host);
        center.setHint(R.string.cc103_name);
        center.setText(name);
        center.setThreshold(1);
        var names=new ArrayList<>(centers.keySet());
        names.remove("");
        center.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_dropdown_item_1line,names));
        EditText percent=new EditText(host);
        percent.setHint(R.string.cc103_weight);
        percent.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if(weight>0) percent.setText(BigDecimal.valueOf(weight,2).stripTrailingZeros().toPlainString());
        line.addView(center,new LinearLayout.LayoutParams(0,-2,2));
        line.addView(percent,new LinearLayout.LayoutParams(0,-2,1));
        form.addView(line);
        OperationalDetailActivity.style(line);
    }

    private void edit(CenterEntry row){
        if(saving)return;
        Allocation current=allocations.get(key(row));
        LinearLayout body=new LinearLayout(host), form=new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        form.setOrientation(LinearLayout.VERTICAL);
        body.addView(form);
        if(current.weights.isEmpty()) add(form,"",10000);
        else current.weights.forEach((name,weight)->add(form,name,weight));
        Button more=new Button(host);
        more.setText(R.string.cc103_add);
        more.setOnClickListener(v->add(form,"",0));
        body.addView(more);
        var sheet=new ActionSheet(host).title(host.getString(R.string.cc103_assign)+" • "+row.number)
                .setMessage(host.getString(R.string.cc103_hint)).setView(body)
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.cc103_save,null);
        if(!current.weights.isEmpty()) sheet.setNeutralButton(R.string.cc103_clear,(d,w)->
                new ActionSheet(host).title(R.string.cc103_confirm).setNegativeButton(android.R.string.cancel,null)
                        .setPositiveButton(R.string.cc103_clear,(dialog,which)->save(row,current,Collections.emptyList())).show());
        sheet.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            List<Map<String,Object>> parts=new ArrayList<>();
            Set<String> names=new HashSet<>();
            int sum=0;
            try{
                for(int i=0;i<form.getChildCount();i++){
                    var line=(LinearLayout)form.getChildAt(i);
                    String name=((EditText)line.getChildAt(0)).getText().toString().trim().replaceAll("\\s+"," ");
                    String raw=((EditText)line.getChildAt(1)).getText().toString().trim();
                    if(name.isEmpty() && raw.isEmpty()) continue;
                    long weight=PayrollMath.cents(raw.replace('٫','.'));
                    if(name.isEmpty() || name.length()>48 || !names.add(name.toLowerCase(Locale.ROOT))
                            || weight<1 || weight>10000) throw new IllegalArgumentException();
                    Map<String,Object> part=new HashMap<>();
                    part.put("name",name);
                    part.put("weight",weight);
                    parts.add(part);
                    sum+=(int)weight;
                }
                if(sum!=10000) throw new IllegalArgumentException();
            }catch(IllegalArgumentException e){
                Toast.makeText(host,R.string.cc103_invalid,Toast.LENGTH_LONG).show();
                return;
            }
            sheet.dismiss();
            save(row,current,parts);
        });
        sheet.show();
    }

    private void save(CenterEntry row,Allocation current,List<Map<String,Object>> parts){
        if(!active() || saving)return;
        saving=true;
        host.display(new ProgressBar(host));
        Map<String,Object> data=new HashMap<>();
        data.put("action","assign");
        data.put("companyId",company);
        data.put("entryId",row.sourceId);
        data.put("key",key(row));
        data.put("version",current.version);
        data.put("parts",parts);
        FirebaseFunctions.getInstance().getHttpsCallable("costCenters").call(data).addOnCompleteListener(host,t->{
            saving=false;
            if(!active())return;
            if(!t.isSuccessful()){
                Exception e=t.getException();
                boolean stale=e instanceof FirebaseFunctionsException &&
                        ((FirebaseFunctionsException)e).getCode()==FirebaseFunctionsException.Code.ABORTED;
                Toast.makeText(host,stale?R.string.cc103_stale:R.string.cc103_denied,Toast.LENGTH_LONG).show();
            }
            load();
        });
    }
}
