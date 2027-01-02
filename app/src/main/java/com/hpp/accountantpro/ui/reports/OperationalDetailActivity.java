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
    private static final String XLSX="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private final androidx.activity.result.ActivityResultLauncher<String[]> productsFile=registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),uri->new ProductImport(this).start(uri,false));
    private final androidx.activity.result.ActivityResultLauncher<String> productsTemplate=registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.CreateDocument(XLSX),uri->new ProductImport(this).start(uri,true));
    private final androidx.activity.result.ActivityResultLauncher<String[]> bankFile=registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),uri->BankReport.choose(this,uri));

    public static void launch(Activity host,String type,long start,long end){
        host.startActivity(new Intent(host,OperationalDetailActivity.class).putExtra("type",type)
                .putExtra("from",start).putExtra("to",end)
                .putExtra("company",NotificationHelper.company(host))
                .putExtra("actor",SessionManager.getInstance(host).getCurrentUser().id));
    }

    boolean valid(){
        var user=SessionManager.getInstance(this).getCurrentUser();
        return !isFinishing() && !isDestroyed() && StaffReports.allowed(user)
                && (!"METRICS".equals(getIntent().getStringExtra("type")) || ProfitComparison.allowed(user))
                && (!"PROFIT_CHANGE".equals(getIntent().getStringExtra("type")) || ProfitComparison.allowed(user))
                && (!getIntent().getBooleanExtra("liquidity",false) || CashForecast.allowed(user))
                && (!"LOCK_HISTORY".equals(getIntent().getStringExtra("type")) || (LedgerReview.allowed(user)
                    && com.hpp.accountantpro.sync.ShiftSync.supervisor(user)))
                && (!"ASSISTANT".equals(getIntent().getStringExtra("type")) || LocalAssistant.allowed(user))
                && (!"ACCOUNT_IMPORT".equals(getIntent().getStringExtra("type")) || user.isSuperAdmin)
                && (!"PARTNER_IMPORT".equals(getIntent().getStringExtra("type")) || user.isSuperAdmin)
                && (!"IMPORT".equals(getIntent().getStringExtra("type")) || user.isSuperAdmin)
                && (!"BANK".equals(getIntent().getStringExtra("type")) || CashForecast.allowed(user))
                && (!"AGING".equals(getIntent().getStringExtra("type")) || CashForecast.allowed(user))
                && (!"LOTS".equals(getIntent().getStringExtra("type")) || StockCountReport.allowed(user))
                && (!"SEARCH".equals(getIntent().getStringExtra("type")) || CatalogSearch.allowed(user))
                && (!"SYNC".equals(getIntent().getStringExtra("type")) || LedgerReview.allowed(user))
                && (!"DEVICES".equals(getIntent().getStringExtra("type")) || StaffHistory.allowed(user))
                && (!"APPROVALS".equals(getIntent().getStringExtra("type")) || ApprovalCenter.allowed(user))
                && (!"REVIEW".equals(getIntent().getStringExtra("type")) || LedgerReview.allowed(user))
                && Objects.equals(user.id,getIntent().getStringExtra("actor"))
                && Objects.equals(NotificationHelper.company(this),getIntent().getStringExtra("company"));
    }

    @Override protected void onStart(){
        super.onStart();
        if(valid() && "APPROVALS".equals(getIntent().getStringExtra("type"))) ApprovalCenter.open(this);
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
            case "LOCK_HISTORY":
                title=R.string.lock_history; load=()->PeriodReview.history(this,null,new ArrayList<>()); break;
            case "ASSISTANT":
                title=R.string.ask_title; load=()->LocalAssistant.open(this); break;
            case "ACCOUNT_IMPORT":
                title=R.string.ac155_title;
                load=()->rows(getString(R.string.ac155_help),Arrays.asList(getString(R.string.imp_template),getString(R.string.imp_open)),
                        i->{if(i==0)productsTemplate.launch(ProductImport.accountFile(this));else productsFile.launch(new String[]{XLSX});});
                break;
            case "PARTNER_IMPORT":
                title=R.string.pi_title;
                load=()->rows(getString(R.string.pi_help),Arrays.asList(getString(R.string.imp_template),getString(R.string.imp_open)),
                        i->{if(i==0)productsTemplate.launch(com.hpp.accountantpro.utils.ImportTemplates.file(this,true));else productsFile.launch(new String[]{XLSX});});
                break;
            case "IMPORT":
                title=R.string.imp_title;
                load=()->rows(getString(R.string.imp_help),Arrays.asList(getString(R.string.imp_template),getString(R.string.imp_open)),
                        i->{if(i==0)productsTemplate.launch(com.hpp.accountantpro.utils.ImportTemplates.file(this,false));else productsFile.launch(new String[]{XLSX});});
                break;
            case "BANK":
                title=R.string.bank_title;
                load=()->rows(getString(R.string.bank_help),Collections.singletonList(getString(R.string.bank_open)),
                        i->bankFile.launch(new String[]{"text/*","application/csv","application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"}));
                break;
            case "AGING":
                title=R.string.age_title; load=()->CashForecast.aging(this); break;
            case "LOTS":
                title=R.string.lot_title; load=()->ReceiptLots.open(this,user); break;
            case "SEARCH":
                title=R.string.cs_title; load=()->new CatalogSearch(this).open(); break;
            case "SYNC":
                title=R.string.sc_title; load=()->SyncCenter.open(this); break;
            case "DEVICES":
                title=R.string.sc_devices; load=()->SyncCenter.devices(this); break;
            case "APPROVALS":
                title=R.string.ap_title; load=()->{}; break;
            case "REVIEW":
                if(!LedgerReview.allowed(user)){finish();return;}
                title=R.string.review_center; load=()->new LedgerReview(this).scan(); break;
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
        if(!com.hpp.accountantpro.ui.base.BasicActivity.isAdvancedMode(this)){
            int[] merchant=MerchantReports.labels(type);
            if(merchant!=null)title=merchant[0];
        }
        initFloatingToolbar(binding.getRoot(),binding.topBar.getRoot(),binding.reportBody,binding.topBar.toolbar,
                getString(title),R.drawable.ic_back_arrow,null);
        if ("AGING".equals(type) || "INSTALLMENTS".equals(type) || "LOTS".equals(type) || "REVIEW".equals(type) || "REORDER".equals(type)) binding.topBar.toolbar.setNavigationOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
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
            runOnUiThread(()->{if(valid()) metrics(date.format(new Date(start))+" — "+date.format(new Date(end)),labels,null);});
        });
    }

    void display(View body){
        if(!valid())return;
        binding.reportBody.removeAllViews();
        if(body instanceof ProgressBar){
            int size=Math.round(44*getResources().getDisplayMetrics().density);
            binding.reportBody.addView(body,new FrameLayout.LayoutParams(size,size,Gravity.CENTER));
        }else binding.reportBody.addView(body,-1,-1);
        style(body);
    }

    static void style(View v){
        AppFontHelper.applyFontToViewTree(v.getContext(),v);
        NumericInputHelper.applyToViewTree(v.getContext(),v);
    }

    static ArrayAdapter<String> choices(Activity host,List<String> labels){
        ArrayAdapter<String> a=new ArrayAdapter<String>(host,android.R.layout.simple_spinner_item,labels){
            @Override public View getView(int pos,View convert,ViewGroup parent){
                TextView row=(TextView)super.getView(pos,convert,parent);
                int gap=Math.round(6*host.getResources().getDisplayMetrics().density);
                row.setSingleLine(false);
                row.setTextSize(14);
                row.setMinHeight(8*gap);
                row.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);
                row.setPadding(2*gap,gap,2*gap,gap);
                row.setBackgroundResource(R.drawable.bg_exec_search);
                row.setTextColor(host.getColor(R.color.exec_rep_primary));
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

    void rows(String heading,List<String> data,java.util.function.IntConsumer click){
        render(heading,data,click,false,null);
    }

    void metrics(String heading,List<String> data,java.util.function.IntConsumer click){
        render(heading,data,click,true,null);
    }

    public void render(String heading,List<String> data,java.util.function.IntConsumer click,boolean highlight,ReportChart chart){
        render(heading,data,click,highlight,chart,null);
    }

    void render(String heading,List<String> data,java.util.function.IntConsumer click,boolean highlight,ReportChart chart,List<String> dates){
        render(heading,data,click,highlight,chart,dates,chart==null?null:chart.indicators(this));
    }

    void render(String heading,List<String> data,java.util.function.IntConsumer click,boolean highlight,
                ReportChart chart,List<String> dates,Map<String,String> kpis, View... controls){
        renderFiltered(heading,data,click,highlight,chart,dates,kpis,null,null,null,controls);
    }

    void renderFiltered(String heading,List<String> data,java.util.function.IntConsumer click,boolean highlight,
                ReportChart chart,List<String> dates,Map<String,String> kpis,int[] bands,List<Integer> segments,
                List<Long> cents,View... controls){
        ReportPanel panel=new ReportPanel(this,heading);
        if(kpis!=null && !kpis.isEmpty())panel.kpis(kpis);
        String type=getIntent().getStringExtra("type");
        boolean counts=kpis==null && data.size()>1 && type!=null && !type.endsWith("IMPORT") &&
                !"ASSISTANT".equals(type) && !"BANK".equals(type);
        for(View control:controls)panel.filters.addView(control);
        ExpiryFilter expiry=dates==null?null:new ExpiryFilter(this,panel.filters,dates);
        if(chart!=null)chart.mount(panel.filters);
        Spinner picker=bands==null?null:new Spinner(this);
        if(bands!=null){
            List<String> choices=new ArrayList<>();
            choices.add(getString(R.string.audit_filter_all));
            for(int label:bands)choices.add(getString(label));
            picker.setAdapter(choices(this,choices));
            panel.filters.addView(picker,-1,-2);
        }
        if(chart!=null || counts || kpis!=null)panel.section(R.string.report161_detail);
        EditText search=panel.views.query;
        if(bands==null && highlight && data.size()<=5)search.setVisibility(View.GONE);
        TextView count=panel.views.summary;
        ListView list=panel.views.records;
        List<Integer> indices=new ArrayList<>();
        ArrayAdapter<Integer> adapter=new ArrayAdapter<Integer>(this,android.R.layout.simple_list_item_1,indices){
            @Override public View getView(int position,View recycled,ViewGroup parent){
                String text=data.get(indices.get(position));
                int split=highlight?text.lastIndexOf('\n'):-1;
                return split<0 ? ReportPanel.card(parent,recycled,text,null)
                        : ReportPanel.card(parent,recycled,text.substring(0,split),text.substring(split+1));
            }
        };
        list.setAdapter(adapter);
        if(click!=null) list.setOnItemClickListener((p,v,i,id)->{
            Object index=p.getItemAtPosition(i);
            if(valid() && index instanceof Integer) click.accept((Integer)index);
        });
        Runnable filter=()->{
            String term=ReportPanel.key(search.getText().toString()).trim();
            indices.clear();
            int band=bands==null?-1:picker.getSelectedItemPosition()-1;
            long subtotal=0;
            for(int i=0;i<data.size();i++){
                if(band>=0 && segments.get(i)!=band)continue;
                if(expiry!=null && !expiry.matches(dates.get(i)))continue;
                if(!ReportPanel.key(data.get(i)).contains(term))continue;
                indices.add(i);
                if(cents!=null)subtotal=Math.addExact(subtotal,cents.get(i));
            }
            if(counts)panel.kpis(ReportPanel.indicators(this,R.string.records,String.valueOf(data.size()),
                    R.string.report161_matches,String.valueOf(indices.size()),
                    R.string.report161_share,ReportChart.number(indices.size()*100d/data.size(),true)));
            count.setText(indices.isEmpty()?getString(R.string.report106_empty):
                    getString(R.string.count80_rows)+"  "+indices.size()+" / "+data.size());
            if(cents!=null && !indices.isEmpty())count.append("  •  "+getString(R.string.total)+"  "+UIHelper.formatSmartAmount(subtotal/100d));
            adapter.notifyDataSetChanged();
        };
        if(bands!=null)picker.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
            public void onItemSelected(AdapterView<?> p,View v,int i,long id){filter.run();}
            public void onNothingSelected(AdapterView<?> p){filter.run();}
        });
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int count,int after){}
            public void onTextChanged(CharSequence s,int start,int before,int count){}
            public void afterTextChanged(Editable e){filter.run();}
        });
        if(expiry!=null)expiry.onChange(filter);
        filter.run();
        panel.attach(this);
    }

    static void panel(Activity host,View body){ ((OperationalDetailActivity)host).display(body); }
    public static void results(Activity host,String title,List<String> rows,java.util.function.IntConsumer selection){
        ((OperationalDetailActivity)host).rows(title,rows,selection);
    }
}
