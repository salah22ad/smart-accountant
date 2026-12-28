package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.content.Intent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import androidx.core.content.FileProvider;
import com.google.android.material.bottomsheet.BottomSheetDialog;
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
                var rows=AppDatabase.getDatabase(host.getApplicationContext()).reportsDao().countLines(report.scope);
                host.runOnUiThread(()->{ if (report.valid(false)) report.show(rows); });
            } catch (RuntimeException e) { report.error(e); }
        });
    }

    private void error(Exception e) {
        android.util.Log.e("StockCount","Report failed",e);
        host.runOnUiThread(()->{ if(valid(false)) Toast.makeText(host,R.string.count80_error,Toast.LENGTH_LONG).show(); });
    }

    private Spinner filter(LinearLayout layout,List<String> labels) {
        Spinner s=new Spinner(host);
        var adapter=new ArrayAdapter<>(host,android.R.layout.simple_spinner_item,labels);
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        s.setAdapter(adapter);
        layout.addView(s,-1,(int)(48*host.getResources().getDisplayMetrics().density));
        return s;
    }

    private void show(List<CountLine> rows) {
        BottomSheetDialog sheet=new BottomSheetDialog(host);
        LinearLayout box=new LinearLayout(host);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad=(int)(16*host.getResources().getDisplayMetrics().density);
        box.setPadding(pad,pad,pad,pad);
        TextView title=new TextView(host);
        title.setTextSize(18);
        box.addView(title);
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
        if(scope!=null && !ids.isEmpty()) {
            warehouse.setSelection(1);
            warehouse.setEnabled(false);
        }
        ListView list=new ListView(host);
        box.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        Button pdf=new Button(host);
        pdf.setText(R.string.count80_pdf);
        if(valid(true)) box.addView(pdf,-1,-2);
        List<CountLine> selected=new ArrayList<>();
        ArrayAdapter<CountLine> adapter=new ArrayAdapter<>(host,android.R.layout.simple_list_item_1,selected) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                TextView v=(TextView)super.getView(position,recycled,parent);
                CountLine row=getItem(position);
                v.setSingleLine(false);
                v.setText(row.name+"   "+safe(row.barcode)+"\n"+row.storeName+" • "+group(host,row.groupName)
                        +"   "+quantity(row)+" "+safe(row.unit));
                v.setPadding(pad,pad/2,pad,pad/2);
                return v;
            }
        };
        list.setAdapter(adapter);
        Runnable update=()->{
            int s=warehouse.getSelectedItemPosition(), g=category.getSelectedItemPosition();
            selected.clear();
            for(CountLine row:rows)
                if((s<=0 || ids.get(s-1).equals(row.storeId)) && (g<=0 || categories.get(g-1).equals(row.groupName)))
                    selected.add(row);
            adapter.notifyDataSetChanged();
            title.setText(host.getString(R.string.count80_title)+" • "+host.getString(R.string.count80_rows)+" "+selected.size());
            pdf.setEnabled(!selected.isEmpty());
        };
        var listener=new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> a,View v,int i,long id){ update.run(); }
            public void onNothingSelected(AdapterView<?> a){}
        };
        warehouse.setOnItemSelectedListener(listener);
        category.setOnItemSelectedListener(listener);
        update.run();
        pdf.setOnClickListener(v->{
            if(!valid(true)) return;
            var copy=new ArrayList<>(selected);
            pdf.setEnabled(false);
            warehouse.setEnabled(false);
            category.setEnabled(false);
            AppExecutors.get().io().execute(()->{
                try {
                    var file=StockCountPdf.write(host,copy,snapshot,safe(actor.fullName));
                    host.runOnUiThread(()->{
                        if(!sheet.isShowing() || !valid(true)) return;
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
                    update.run();
                }); }
            });
        });
        sheet.setContentView(box);
        box.getLayoutParams().height=(int)(host.getResources().getDisplayMetrics().heightPixels*0.77);
        sheet.getBehavior().setState(com.google.android.material.bottomsheet.BottomSheetBehavior.STATE_EXPANDED);
        sheet.show();
    }

    static String group(Activity host,String g){ return g.isEmpty()?host.getString(R.string.count80_none):g; }
    static String safe(String s){ return s==null?"":s; }
    static String quantity(CountLine row){
        return java.math.BigDecimal.valueOf(row.quantity).stripTrailingZeros().toPlainString();
    }
}
