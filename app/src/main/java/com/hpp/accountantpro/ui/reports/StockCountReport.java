package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.core.content.FileProvider;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.ReportsDao.CountLine;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.utils.AppExecutors;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.StaffReports;
import java.util.*;

final class StockCountReport {
    private final Activity host;
    private final User actor;
    private final String company, scope;
    private final Date snapshot = new Date();

    static boolean allowed(User u) {
        if (!StaffReports.allowed(u)) return false;
        if (StaffReports.category(u)==3)
            return u.defaultStoreId!=null && !u.defaultStoreId.trim().isEmpty();
        return StaffReports.category(u)==0 && (u.isSuperAdmin || u.canAccessInventory);
    }

    private StockCountReport(Activity host, User actor) {
        this.host=host;
        this.actor=actor;
        scope=StaffReports.category(actor)==3 ? actor.defaultStoreId : null;
        company=PrefsManager.getInstance(host).getString(PrefsManager.KEY_ACTIVE_COMPANY_ID);
    }

    private boolean valid(boolean export) {
        if (host.isFinishing() || host.isDestroyed()) return false;
        User u=SessionManager.getInstance(host).getCurrentUser();
        return allowed(u) && Objects.equals(actor.id,u.id)
                && Objects.equals(company,PrefsManager.getInstance(host).getString(PrefsManager.KEY_ACTIVE_COMPANY_ID))
                && Objects.equals(scope,StaffReports.category(u)==3 ? u.defaultStoreId : null)
                && (!export || u.isSuperAdmin || u.canExportReports);
    }

    static void open(Activity host) {
        User u=SessionManager.getInstance(host).getCurrentUser();
        if (!allowed(u)) return;
        var report=new StockCountReport(host,u);
        AppExecutors.get().io().execute(()->{
            try {
                var db=AppDatabase.getDatabase(host.getApplicationContext());
                Map<String,Set<String>> dates=new HashMap<>();
                List<CountLine> rows=new ArrayList<>();
                db.runInTransaction(()->{
                    rows.addAll(db.reportsDao().countLines(report.scope));
                    for(var e:db.reportsDao().productExpiries(report.scope))
                        if(e.day!=null) dates.computeIfAbsent(e.storeId+"|"+e.productId,k->new TreeSet<>()).add(e.day);
                });
                host.runOnUiThread(()->{ if (report.valid(false)) report.show(rows,dates); });
            } catch (RuntimeException e) { host.runOnUiThread(()->OperationalDetailActivity.failed(host,R.string.count80_error)); }
        });
    }

    private void error(Exception e) {
        android.util.Log.e("StockCount","Report failed",e);
        host.runOnUiThread(()->{ if(valid(false)) Toast.makeText(host,R.string.count80_error,Toast.LENGTH_LONG).show(); });
    }

    private Spinner filter(LinearLayout layout,List<String> labels) {
        Spinner s=new Spinner(host);
        s.setAdapter(OperationalDetailActivity.choices(host,labels));
        s.setMinimumHeight((int)(48*host.getResources().getDisplayMetrics().density));
        layout.addView(s,-1,-2);
        return s;
    }

    private void show(List<CountLine> rows,Map<String,Set<String>> dates) {
        Map<CountLine,Set<String>> byRow=new IdentityHashMap<>();
        Set<String> days=new TreeSet<>();
        for(CountLine row:rows){
            Set<String> values=dates.getOrDefault(row.storeId+"|"+row.productId,Collections.singleton(""));
            byRow.put(row,values);
            days.addAll(values);
        }

        ReportPanel panel=new ReportPanel(host,host.getString(R.string.count80_title));
        LinearLayout box=panel.filters;
        TextView title=panel.views.summary;
        EditText search=panel.views.query;
        Map<String,String> stores=new LinkedHashMap<>();
        Set<String> groups=new TreeSet<>();
        for (CountLine row:rows) {
            stores.put(row.storeId,row.storeName);
            groups.add(row.groupName);
        }
        List<String> ids=new ArrayList<>(stores.keySet()), categories=new ArrayList<>(groups);
        List<String> names=new ArrayList<>(), labels=new ArrayList<>();
        names.add(host.getString(R.string.count80_stores));
        names.addAll(stores.values());
        labels.add(host.getString(R.string.count80_groups));
        for(String g:categories) labels.add(group(host,g));
        Spinner warehouse=filter(box,names), category=filter(box,labels);
        ExpiryFilter expiry=new ExpiryFilter(host,box,days);
        if(scope!=null && !ids.isEmpty()) {
            warehouse.setSelection(1);
            warehouse.setEnabled(false);
        }
        panel.section(R.string.report161_detail);
        ListView list=panel.views.records;
        Button pdf=new com.google.android.material.button.MaterialButton(host);
        pdf.setText(R.string.count80_pdf);
        if(valid(true)) panel.views.getRoot().addView(pdf,-1,-2);
        List<CountLine> selected=new ArrayList<>();
        Map<CountLine,List<String>> matching=new IdentityHashMap<>();
        ArrayAdapter<CountLine> adapter=new ArrayAdapter<>(host,android.R.layout.simple_list_item_1,selected) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                CountLine row=getItem(position);
                return ReportPanel.card(parent,recycled,row.name+"\n"+safe(row.barcode)+"\n"+
                        row.storeName+" • "+group(host,row.groupName)+"\n"+
                        android.text.TextUtils.join(" · ",matching.get(row)),quantity(row)+" "+safe(row.unit));
            }
        };
        list.setAdapter(adapter);
        Runnable update=()->{
            int s=warehouse.getSelectedItemPosition(), g=category.getSelectedItemPosition();
            selected.clear();
            matching.clear();
            String term=ReportPanel.key(search.getText().toString()).trim();
            for(CountLine row:rows)
                if(ReportPanel.key(row.name+" "+safe(row.barcode)).contains(term) && (s<=0 || ids.get(s-1).equals(row.storeId)) && (g<=0 || categories.get(g-1).equals(row.groupName)))
                {
                    List<String> hits=new ArrayList<>();
                    for(String day:byRow.get(row))if(expiry.matches(day))hits.add(day);
                    if(hits.isEmpty())continue;
                    matching.put(row,hits);
                    selected.add(row);
                }
            panel.kpis(ReportPanel.indicators(host,R.string.sc_kpi_items,String.valueOf(selected.stream().map(x->x.productId).distinct().count()),
                    R.string.tab_warehouses,String.valueOf(selected.stream().map(x->x.storeId).distinct().count()),
                    R.string.report161_groups,String.valueOf(selected.stream().map(x->x.groupName).distinct().count())));
            adapter.notifyDataSetChanged();
            title.setText(host.getString(R.string.count80_rows)+" "+selected.size()+"\n"+host.getString(R.string.stock_hint134));
            pdf.setEnabled(!selected.isEmpty());
        };
        var listener=new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> a,View v,int i,long id){ update.run(); }
            public void onNothingSelected(AdapterView<?> a){}
        };
        expiry.onChange(update);
        warehouse.setOnItemSelectedListener(listener);
        category.setOnItemSelectedListener(listener);
        search.addTextChangedListener(new android.text.TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(android.text.Editable e){update.run();}
        });
        update.run();
        pdf.setOnClickListener(v->{
            if(!valid(true)) return;
            var copy=new ArrayList<>(selected);
            String filterLabel=expiry.label();
            Map<CountLine,List<String>> datesForPdf=new IdentityHashMap<>(matching);
            pdf.setEnabled(false);
            warehouse.setEnabled(false);
            category.setEnabled(false);
            expiry.enable(false);
            search.setEnabled(false);
            AppExecutors.get().io().execute(()->{
                try {
                    var file=StockCountPdf.write(host,copy,snapshot,safe(actor.fullName),filterLabel,datesForPdf);
                    host.runOnUiThread(()->{
                        if(!valid(true)) return;
                        try {
                            var uri=FileProvider.getUriForFile(host,host.getPackageName()+".provider",file);
                            host.startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("application/pdf")
                                    .putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),null));
                        } catch(RuntimeException e){ error(e); }
                    });
                } catch(Exception e){ error(e); }
                finally { host.runOnUiThread(()->{
                    warehouse.setEnabled(scope==null);
                    category.setEnabled(true);
                    expiry.enable(true);
                    search.setEnabled(true);
                    update.run();
                }); }
            });
        });
        panel.attach(host);
    }

    static String group(Activity host,String g){ return g.isEmpty()?host.getString(R.string.count80_none):g; }
    static String safe(String s){ return s==null?"":s; }
    static String quantity(CountLine row){
        return java.math.BigDecimal.valueOf(row.quantity).stripTrailingZeros().toPlainString();
    }
}
