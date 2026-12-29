package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.text.*;
import android.view.*;
import android.widget.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.databinding.ActivityOperationalDetailBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.*;
import java.util.*;

public final class OperationalDetailActivity extends BasicActivity {
    private ActivityOperationalDetailBinding binding;

    public static void launch(Activity host,String type,long start,long end){
        host.startActivity(new Intent(host,OperationalDetailActivity.class).putExtra("type",type)
                .putExtra("from",start).putExtra("to",end)
                .putExtra("company",NotificationHelper.company(host))
                .putExtra("actor",SessionManager.getInstance(host).getCurrentUser().id));
    }

    private boolean valid(){
        var user=SessionManager.getInstance(this).getCurrentUser();
        return !isFinishing() && !isDestroyed() && StaffReports.allowed(user)
                && Objects.equals(user.id,getIntent().getStringExtra("actor"))
                && Objects.equals(NotificationHelper.company(this),getIntent().getStringExtra("company"));
    }

    @Override protected void onResume(){
        super.onResume();
        if(!valid()) finish();
    }

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        if(!valid()){finish();return;}
        binding=ActivityOperationalDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        var user=SessionManager.getInstance(this).getCurrentUser();
        String type=getIntent().getStringExtra("type");
        int title;
        Runnable load;
        switch(type==null?"":type){
            case "QUOTES":
                if(!com.hpp.accountantpro.ui.sales.QuoteSheet.allowed(this)){finish();return;}
                title=R.string.q99_title; load=()->com.hpp.accountantpro.ui.sales.QuoteSheet.register(this); break;
            case "METRICS":
                if(!ProfitComparison.allowed(user)){finish();return;}
                title=R.string.kpi97_title; load=()->ProfitComparison.open(this); break;
            case "PROFIT_CHANGE":
                if(!ProfitComparison.allowed(user)){finish();return;}
                title=R.string.change90_title; load=()->ProfitComparison.open(this); break;
            case "COUNT_SHEET":
                if(!StockCountReport.allowed(user)){finish();return;}
                title=R.string.count80_title; load=()->StockCountReport.open(this); break;
            case "STAFF_HISTORY":
                if(!StaffHistory.allowed(user)){finish();return;}
                title=R.string.staff81_title; load=()->StaffHistory.open(this); break;
            case "ASSETS":
                if(!CenterReport.allowed(user)){finish();return;}
                title=R.string.fa_title; load=()->new AssetReport(this).open(); break;
            case "CENTERS":
                if(!CenterReport.allowed(user)){finish();return;}
                title=R.string.cc103_title; load=()->new CenterReport(this).open(); break;
            case "INSTALLMENTS":
                if(!CashForecast.allowed(user)){finish();return;}
                title=R.string.i102_title; load=()->CashForecast.installments(this); break;
            case "FORECAST":
                if(!CashForecast.allowed(user)){finish();return;}
                title=R.string.cash95_title; load=()->CashForecast.open(this); break;
            case "REORDER":
                if(!ReorderReport.allowed(user)){finish();return;}
                title=R.string.order94_title; load=()->ReorderReport.open(this); break;
            case "IDLE_STOCK":
                if(!IdleReport.allowed(user)){finish();return;}
                title=R.string.idle83_title; load=()->IdleReport.open(this); break;
            case "PAYROLL":
                if(!PayrollSheet.allowed(user)){finish();return;}
                title=R.string.pay85_title; load=()->PayrollSheet.open(this); break;
            case "COMMISSION":
                if(!CommissionReview.allowed(user)){finish();return;}
                title=R.string.com84_title; load=()->CommissionReview.open(this); break;
            case "TOP":
            case "STAFF":
                boolean products="TOP".equals(type);
                if(!user.isSuperAdmin && !("ACCOUNTANT".equals(user.roleCode) && user.canViewReports &&
                        user.canViewCapital && user.canViewCostPrice && (products || user.canViewOthersSales))){finish();return;}
                title=products?R.string.home_top:R.string.home_staff;
                load=()->rankings(products); break;
            default: finish(); return;
        }
        initFloatingToolbar(binding.getRoot(),binding.topBar.getRoot(),binding.reportBody,binding.topBar.toolbar,
                getString(title),R.drawable.ic_back_arrow,null);
        load.run();
    }

    private void rankings(boolean products){
        long start=getIntent().getLongExtra("from",0), end=getIntent().getLongExtra("to",0);
        AppExecutors.get().io().execute(()->{
            var dao=AppDatabase.getDatabase(getApplicationContext()).dashboardDao();
            var ranking=products?dao.productRanking(start,end):dao.staffRanking(start,end);
            List<String> labels=new ArrayList<>();
            for(var row:ranking) labels.add((labels.size()+1)+"   "+row.label+"\n"+
                    (products?UIHelper.formatSmartAmount(row.amount):UIHelper.formatCurrency(row.amount,PrefsManager.getInstance(this))));
            var date=java.text.DateFormat.getDateInstance();
            runOnUiThread(()->{if(valid()) rows(date.format(new Date(start))+" — "+date.format(new Date(end)),labels,null);});
        });
    }

    void display(View body){
        if(!valid())return;
        binding.reportBody.removeAllViews();
        binding.reportBody.addView(body,-1,-1);
        style(body);
    }

    static void style(View v){
        AppFontHelper.applyFontToViewTree(v.getContext(),v);
        NumericInputHelper.applyToViewTree(v.getContext(),v);
    }

    static ArrayAdapter<String> choices(Activity host,List<String> labels){
        ArrayAdapter<String> a=new ArrayAdapter<String>(host,android.R.layout.simple_spinner_item,labels){
            @Override public View getView(int pos,View convert,ViewGroup parent){
                View row=super.getView(pos,convert,parent);
                style(row);
                return row;
            }
            @Override public View getDropDownView(int pos,View convert,ViewGroup parent){
                View row=super.getDropDownView(pos,convert,parent);
                style(row);
                return row;
            }
        };
        a.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        return a;
    }

    public static void failed(Activity host,int message){
        if(host.isFinishing() || host.isDestroyed())return;
        Button retry=new Button(host);
        retry.setText(host.getString(message)+"\n"+host.getString(R.string.staff81_retry));
        retry.setOnClickListener(v->host.recreate());
        LinearLayout container=new LinearLayout(host);
        container.setGravity(Gravity.CENTER);
        container.addView(retry,-1,-2);
        panel(host,container);
    }

    private int dp(int size){return (int)(size*getResources().getDisplayMetrics().density);}
    void rows(String heading,List<String> data,java.util.function.IntConsumer click){
        LinearLayout body=new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        TextView header=new TextView(this);
        header.setPadding(dp(12),dp(8),dp(12),dp(8));
        header.setTextSize(16);
        header.setText(heading);
        body.addView(header);
        EditText search=new EditText(this);
        search.setHint(R.string.search);
        search.setSingleLine();
        body.addView(search);
        TextView count=new TextView(this);
        body.addView(count);
        ListView list=new ListView(this);
        list.setDivider(null);
        body.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        List<Integer> indices=new ArrayList<>();
        ArrayAdapter<Integer> adapter=new ArrayAdapter<Integer>(this,android.R.layout.simple_list_item_1,indices){
            @Override public View getView(int position,View recycled,ViewGroup parent){
                TextView v=(TextView)super.getView(position,recycled,parent);
                v.setSingleLine(false);
                v.setText(data.get(indices.get(position)));
                v.setPadding(dp(14),dp(12),dp(14),dp(12));
                v.setTextSize(16);
                android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
                bg.setCornerRadius(dp(14));
                bg.setColor(getColor(R.color.surface_color));
                bg.setStroke(dp(1),getColor(R.color.card_stroke_color));
                v.setBackground(new android.graphics.drawable.InsetDrawable(bg,0,dp(3),0,dp(3)));
                style(v);
                return v;
            }
        };
        list.setAdapter(adapter);
        if(click!=null) list.setOnItemClickListener((p,v,i,id)->{if(valid()) click.accept(indices.get(i));});
        Runnable filter=()->{
            String term=search.getText().toString().trim().toLowerCase(Locale.ROOT);
            indices.clear();
            for(int i=0;i<data.size();i++) if(data.get(i).toLowerCase(Locale.ROOT).contains(term)) indices.add(i);
            count.setText(getString(R.string.count80_rows)+"  "+indices.size()+" / "+data.size());
            adapter.notifyDataSetChanged();
        };
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable e){filter.run();}
        });
        filter.run();
        display(body);
    }

    static void panel(Activity host,View body){ ((OperationalDetailActivity)host).display(body); }
    public static void results(Activity host,String title,List<String> rows,java.util.function.IntConsumer selection){
        ((OperationalDetailActivity)host).rows(title,rows,selection);
    }
}
