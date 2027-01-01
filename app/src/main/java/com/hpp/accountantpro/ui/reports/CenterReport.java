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
    private List<String> suggestions=Collections.emptyList();
    private TextView preview;
    private Button equal,more;
    private long revenueBase,expenseBase,ledgerRevenue,ledgerExpense;
    private boolean adjusting;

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
        start=host.getIntent().getLongExtra("from",0);
        end=host.getIntent().getLongExtra("to",0);
        if(start>0 && end>start && end-start<=TimeUnit.DAYS.toMillis(31)){load();return;}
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

    private long stamp;
    private static final String UNKNOWN="\u0000pending";
    private boolean loading,partial;
    private void load(){load(false);}
    private void load(boolean refresh){
        if(loading)return;
        loading=true;
        if(!active()) return;
        host.display(new ProgressBar(host));
        AppExecutors.get().io().execute(()->{
            try{
                var dao=AppDatabase.getDatabase(host.getApplicationContext()).dashboardDao();
                var rows=dao.centerEntries(start,end);
                ledgerRevenue=ledgerExpense=0;
                for(var row:rows){
                    ledgerRevenue=Math.addExact(ledgerRevenue,row.revenue);
                    ledgerExpense=Math.addExact(ledgerExpense,row.expense);
                }
                Set<String> keys=new LinkedHashSet<>();
                for(var row:rows) keys.add(key(row));
                var all=new ArrayList<>(keys);
                allocations.clear();
                centers.clear();
                try(var store=new ReportStore(host,company,uid)){
                    partial=false;
                    var pending=new ArrayList<String>();
                    Map<String,Map<?,?>> records=new HashMap<>();
                    for(String k:all){
                        var cached=store.get("cc:"+k);
                        if(cached!=null)records.put(k,cached);
                        if(refresh || cached==null || store.stale("cc:"+k))pending.add(k);
                    }
                    stamp=refresh || pending.size()==all.size()?System.currentTimeMillis():Math.min(store.oldest,System.currentTimeMillis());
                    for(int i=0;i<pending.size();i+=100){
                        if(!active())return;
                        var batch=new ArrayList<>(pending.subList(i,Math.min(pending.size(),i+100)));
                        Map<String,Object> data=new HashMap<>();
                        data.put("companyId",company);
                        data.put("action","read");
                        data.put("keys",batch);
                        HttpsCallableResult response;
                        try{
                            response=Tasks.await(FirebaseFunctions.getInstance().getHttpsCallable("costCenters")
                                .call(data),35,TimeUnit.SECONDS);
                        }catch(java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException ex){
                            if(ex.getCause() instanceof FirebaseFunctionsException){
                                var code=((FirebaseFunctionsException)ex.getCause()).getCode();
                                if(code==FirebaseFunctionsException.Code.PERMISSION_DENIED ||
                                   code==FirebaseFunctionsException.Code.UNAUTHENTICATED){
                                    store.purge();
                                    throw ex;
                                }
                            }
                            partial=true;
                            stamp=store.oldest;
                            break;
                        }
                        for(String k:batch)records.put(k,Collections.emptyMap());
                        for(Object record:(List<?>)((Map<?,?>)response.getData()).get("rows")){
                            var doc=(Map<?,?>)record;
                            records.put((String)doc.get("key"),doc);
                        }
                        for(String k:batch)store.put("cc:"+k,records.get(k));
                    }
                    suggestions=store.names();
                    for(String k:all)if(!records.containsKey(k)){
                        Allocation unknown=new Allocation();
                        unknown.weights.put(UNKNOWN,10000);
                        allocations.put(k,unknown);
                    }
                    for(String k:all){
                        var doc=records.get(k);
                        if(doc==null || doc.isEmpty())continue;
                        Allocation allocation=new Allocation();
                        allocation.version=((Number)doc.get("version")).longValue();
                        for(Object raw:(List<?>)doc.get("parts")){
                            var part=(Map<?,?>)raw;
                            allocation.weights.put((String)part.get("name"),((Number)part.get("weight")).intValue());
                        }
                        allocations.put(k,allocation);
                    }
                }
                for(var row:rows){
                    var weights=allocations.computeIfAbsent(key(row),k->new Allocation()).weights;
                    var revenue=CostAllocation.split(row.revenue,weights);
                    var cost=CostAllocation.split(row.expense,weights);
                    for(String name:revenue.keySet())
                        centers.computeIfAbsent(name,k->new ArrayList<>()).add(new Share(row,revenue.get(name),cost.get(name)));
                }
                host.runOnUiThread(()->{loading=false;if(active()) summary();});
            }catch(Exception e){
                if(e instanceof InterruptedException) Thread.currentThread().interrupt();
                host.runOnUiThread(()->{loading=false;if(!active())return;
                    OperationalDetailActivity.failed(host,R.string.cc103_error);});
            }
        });
    }

    private String money(long cents){return UIHelper.formatSmartAmount(cents/100.0);}
    private String name(String value){return UNKNOWN.equals(value)?host.getString(R.string.cc163_unknown):value.isEmpty()?host.getString(R.string.cc103_none):value;}
    private String values(long revenue,long expense){
        return host.getString(R.string.cc103_values,money(revenue),money(expense))+"\n"+
                host.getString(R.string.cc103_net,money(revenue-expense));
    }

    private void summary(){
        List<String> names=new ArrayList<>(centers.keySet()),labels=new ArrayList<>();
        long net=0,totalRevenue=0,totalExpense=0;
        for(String center:names){
            long revenue=0,expense=0;
            for(Share share:centers.get(center)){
                revenue+=share.revenue;
                expense+=share.expense;
            }
            totalRevenue+=revenue;
            totalExpense+=expense;
            net+=revenue-expense;
            labels.add(name(center)+"\n"+values(revenue,expense));
        }
        var format=java.text.DateFormat.getDateInstance();
        if(host.getIntent().getLongExtra("from",0)>0)format.setTimeZone(TimeZone.getTimeZone("Asia/Aden"));
        String dates=format.format(new Date(start))+" – "+format.format(new Date(end));
        if(ledgerRevenue!=totalRevenue || ledgerExpense!=totalExpense){
            OperationalDetailActivity.failed(host,R.string.cc103_error);
            return;
        }
        int unassigned=centers.getOrDefault("",Collections.emptyList()).size();
        int unknown=centers.getOrDefault(UNKNOWN,Collections.emptyList()).size();
        dates+="\n"+host.getString(R.string.center_check188,unassigned,unknown);
        var comparison=new ReportChart(R.string.center107,false)
                .add(R.string.income107,totalRevenue/100d).add(R.string.expense107,totalExpense/100d);
        Button update=new Button(host);
        update.setText(partial?host.getString(R.string.cc163_retry):host.getString(R.string.local162_refresh,java.text.DateFormat.getDateTimeInstance(3,3).format(new Date(stamp))));
        update.setOnClickListener(v->load(true));
        Button create=new Button(host);
        create.setText(R.string.cc163_create);
        create.setTextColor(host.getColor(R.color.exec_rep_primary));
        var user=SessionManager.getInstance(host).getCurrentUser();
        if(!centers.containsKey("") || !(user.isSuperAdmin || "ADMIN".equals(user.roleCode) || user.canManageJournals))
            create.setVisibility(android.view.View.GONE);
        create.setOnClickListener(v->details(""));
        host.render(dates,labels,i->details(names.get(i)),false,comparison,null,
                ReportPanel.indicators(host,R.string.income107,money(totalRevenue),R.string.expense107,money(totalExpense),
                        R.string.exec_rep_kpi_net_profit,money(net)),create,update);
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
        host.rows(center.isEmpty()?host.getString(R.string.cc163_pick):name(center),labels,i->{
            if(!active()) return;
            if(i==0){summary();return;}
            if(UNKNOWN.equals(center)){load(true);return;}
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
        var names=new ArrayList<>(suggestions);
        center.setOnClickListener(v->center.showDropDown());
        center.setAdapter(new ArrayAdapter<>(host,android.R.layout.simple_dropdown_item_1line,names));
        EditText percent=new EditText(host);
        percent.setHint(R.string.cc103_weight);
        percent.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
        if(weight>0) percent.setText(BigDecimal.valueOf(weight,2).stripTrailingZeros().toPlainString());
        line.addView(center,new LinearLayout.LayoutParams(0,-2,2));
        line.addView(percent,new LinearLayout.LayoutParams(0,-2,1));
        Button remove=new Button(host);
        remove.setText("×");
        remove.setContentDescription(host.getString(R.string.cc162_remove));
        remove.setOnClickListener(v->{form.removeView(line);balance(form);});
        line.addView(remove,new LinearLayout.LayoutParams(Math.round(48*host.getResources().getDisplayMetrics().density),-2));
        form.addView(line);
        ActionSheet.styleFields(line);
        OperationalDetailActivity.style(line);
        android.text.TextWatcher watcher=new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable e){if(!adjusting)preview(form);}
        };
        percent.addTextChangedListener(watcher);
        center.addTextChangedListener(watcher);
    }

    private void balance(LinearLayout form){
        adjusting=true;
        for(int i=0;i<form.getChildCount();i++){
            var field=(EditText)((LinearLayout)form.getChildAt(i)).getChildAt(1);
            field.setText(BigDecimal.valueOf(CostAllocation.equalWeight(form.getChildCount(),i),2)
                    .stripTrailingZeros().toPlainString());
        }
        adjusting=false;
        preview(form);
    }

    private void preview(LinearLayout form){
        int n=form.getChildCount();
        equal.setVisibility(n>1?0:8);
        more.setVisibility(n<10?0:8);
        var weights=new LinkedHashMap<String,Integer>();
        long total=0;
        boolean valid=true;
        for(int i=0;i<n;i++){
            var line=(LinearLayout)form.getChildAt(i);
            line.getChildAt(1).setVisibility(n>1?0:8);
            line.getChildAt(2).setVisibility(n>1?0:8);
            try{
                long w=PayrollMath.cents(((EditText)line.getChildAt(1)).getText().toString().replace('٫','.'));
                total+=w;
                if(w<=0 || w>10000)valid=false;
                weights.put(Integer.toString(i),(int)w);
            }catch(IllegalArgumentException bad){valid=false;}
        }
        StringBuilder text=new StringBuilder(n==1?host.getString(R.string.cc162_single):
                host.getString(R.string.cc162_total,money(total)));
        if(valid && total==10000){
            var revenues=CostAllocation.split(revenueBase,weights);
            var expenses=CostAllocation.split(expenseBase,weights);
            for(String k:weights.keySet()){
                var line=(LinearLayout)form.getChildAt(Integer.parseInt(k));
                String label=((EditText)line.getChildAt(0)).getText().toString().trim();
                text.append("\n").append(label.isEmpty()?"#"+(Integer.parseInt(k)+1):label)
                    .append("  ·  ").append(host.getString(R.string.cc103_values,money(revenues.get(k)),money(expenses.get(k))));
            }
        }else text.append("\n").append(host.getString(R.string.cc103_invalid));
        preview.setTextColor(host.getColor(valid && total==10000?R.color.exec_rep_primary:R.color.exec_rep_text_primary));
        preview.setText(text);
    }

    private String formatParts(Object raw){
        List<String> labels=new ArrayList<>();
        for(Object element:(List<?>)raw){
            var part=(Map<?,?>)element;
            long weight=((Number)part.get("weight")).longValue();
            labels.add(part.get("name")+" "+BigDecimal.valueOf(weight,2).stripTrailingZeros().toPlainString()+"%");
        }
        return labels.isEmpty()?host.getString(R.string.cc103_none):android.text.TextUtils.join(" • ",labels);
    }

    private void history(CenterEntry row,List<Long> cursors){
        if(!active()) return;
        host.display(new ProgressBar(host));
        Map<String,Object> request=new HashMap<>();
        request.put("companyId",company);
        request.put("action","history");
        request.put("key",key(row));
        if(!cursors.isEmpty()) request.put("before",cursors.get(cursors.size()-1));
        FirebaseFunctions.getInstance().getHttpsCallable("costCenters").call(request).addOnCompleteListener(host,t->{
            if(!active()) return;
            if(!t.isSuccessful()){
                Toast.makeText(host,R.string.cc103_error,Toast.LENGTH_LONG).show();
                summary();
                return;
            }
            var response=(Map<?,?>)t.getResult().getData();
            var docs=(List<?>)response.get("rows");
            List<String> labels=new ArrayList<>();
            Map<Integer,Runnable> navigation=new HashMap<>();
            navigation.put(0,this::summary);
            labels.add("↩ "+host.getString(R.string.cc103_all));
            if(!cursors.isEmpty()){
                navigation.put(labels.size(),()->history(row,new ArrayList<>(cursors.subList(0,cursors.size()-1))));
                labels.add(host.getString(R.string.q99_prev));
            }
            var format=java.text.DateFormat.getDateTimeInstance();
            for(Object raw:docs){
                var item=(Map<?,?>)raw;
                var date=new Date(((Number)item.get("updatedAt")).longValue());
                String actor=Objects.toString(item.get("actorName"),"").trim();
                if(actor.isEmpty() || actor.equals(item.get("actor")))actor=host.getString(R.string.staff139_unknown);
                String reason=Objects.toString(item.get("reason"),"");
                labels.add("#"+item.get("version")+" • "+format.format(date)+"\n"+actor+
                        "\n"+host.getString(R.string.cc104_before,formatParts(item.get("before")))+
                        "\n"+host.getString(R.string.cc104_after,formatParts(item.get("parts")))+
                        (reason.isEmpty()?"":"\n"+reason));
            }
            if(Boolean.TRUE.equals(response.get("more")) && !docs.isEmpty()){
                var last=(Map<?,?>)docs.get(docs.size()-1);
                var next=new ArrayList<>(cursors);
                next.add(((Number)last.get("version")).longValue());
                navigation.put(labels.size(),()->history(row,next));
                labels.add(host.getString(R.string.q99_next));
            }
            host.rows(host.getString(R.string.cc104_history)+" • "+row.number,labels,i->{
                Runnable run=navigation.get(i);
                if(run!=null) run.run();
            });
        });
    }

    private void edit(CenterEntry row){
        if(saving)return;
        Allocation current=allocations.get(key(row));
        LinearLayout body=new LinearLayout(host), form=new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        form.setOrientation(LinearLayout.VERTICAL);
        revenueBase=expenseBase=0;
        for(var shares:centers.values())for(var share:shares)if(key(share.row).equals(key(row))){
            revenueBase+=share.revenue;
            expenseBase+=share.expense;
        }
        preview=new TextView(host);
        preview.setBackgroundResource(R.drawable.bg_exec_search);
        int gap=Math.round(12*host.getResources().getDisplayMetrics().density);
        preview.setPadding(gap,gap,gap,gap);
        preview.setTextSize(14);
        body.addView(preview);
        body.addView(form);
        if(current.weights.isEmpty()) add(form,"",10000);
        else current.weights.forEach((name,weight)->add(form,name,weight));
        more=new Button(host);
        more.setText(R.string.cc103_add);
        more.setOnClickListener(v->{add(form,"",0);balance(form);});
        equal=new Button(host);
        equal.setText(R.string.cc162_split);
        equal.setOnClickListener(v->balance(form));
        body.addView(equal);
        preview(form);
        body.addView(more);
        EditText reason=new EditText(host);
        reason.setHint(R.string.cc104_reason);
        reason.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(180)});
        body.addView(reason);
        var sheet=new ActionSheet(host).title(host.getString(R.string.cc103_assign)+" • "+row.number)
                .setMessage(host.getString(R.string.cc103_hint)).setView(body)
                .setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.cc103_save,null);
        if(current.version>0){
            Button audit=new Button(host);
            audit.setText(R.string.cc104_history);
            audit.setOnClickListener(v->{sheet.dismiss();history(row,Collections.emptyList());});
            body.addView(audit);
        }
        if(!current.weights.isEmpty()) sheet.setNeutralButton(R.string.cc103_clear,(d,w)->
                new ActionSheet(host).title(R.string.cc103_confirm).setNegativeButton(android.R.string.cancel,null)
                        .setPositiveButton(R.string.cc103_clear,(dialog,which)->save(row,current,Collections.emptyList(),reason.getText().toString())).show());
        sheet.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            List<Map<String,Object>> parts=new ArrayList<>();
            Set<String> names=new HashSet<>();
            int sum=0;
            try{
                for(int i=0;i<form.getChildCount();i++){
                    var line=(LinearLayout)form.getChildAt(i);
                    String name=((EditText)line.getChildAt(0)).getText().toString().trim().replaceAll("\\s+"," ");
                    String raw=((EditText)line.getChildAt(1)).getText().toString().trim();
                    name=java.text.Normalizer.normalize(name,java.text.Normalizer.Form.NFC);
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
            save(row,current,parts,reason.getText().toString());
        });
        sheet.show();
    }

    private void save(CenterEntry row,Allocation current,List<Map<String,Object>> parts,String reason){
        if(!active() || saving)return;
        saving=true;
        host.display(new ProgressBar(host));
        Map<String,Object> data=new HashMap<>();
        data.put("action","assign");
        data.put("reason",reason);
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
                load(stale);
                return;
            }
            var result=(Map<?,?>)t.getResult().getData();
            data.put("version",result.get("version"));
            AppExecutors.get().io().execute(()->{
                boolean ok=false;
                try(var store=new ReportStore(host,company,uid)){
                    Map<String,Object> saved=new HashMap<>();
                    saved.put("version",data.get("version"));
                    saved.put("parts",parts);
                    store.put("cc:"+key(row),saved);
                    ok=true;
                }catch(RuntimeException ignored){ /* Reload authoritative data below. */ }finally{
                    boolean retry=!ok;
                    host.runOnUiThread(()->{if(active())load(retry);});
                }
            });
        });
    }
}
