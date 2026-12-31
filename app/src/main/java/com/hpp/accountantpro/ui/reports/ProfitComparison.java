package com.hpp.accountantpro.ui.reports;

import android.content.Intent;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.time.*;
import java.util.*;

final class ProfitComparison {
    static boolean allowed(User user){
        return LedgerReview.allowed(user) && (user.isSuperAdmin || user.canViewCostPrice);
    }

    static void open(OperationalDetailActivity host){
        Intent intent=host.getIntent();
        boolean metrics="METRICS".equals(intent.getStringExtra("type"));
        int days=intent.getIntExtra("days",0);
        if(days==0){
            int[] periods={1,7,30,90};
            String[] names=new String[periods.length];
            for(int i=0;i<periods.length;i++) names[i]=host.getString(R.string.idle83_days,periods[i]);
            var picker=new ActionSheet(host).title(metrics?R.string.kpi97_title:R.string.change90_title).setMessage(host.getString(metrics?R.string.kpi97_note:R.string.change90_note))
                    .setItems(names,(d,i)->{
                        intent.putExtra("days",periods[i]);
                        intent.putExtra("today",LocalDate.now().toEpochDay());
                        open(host);
                    });
            picker.setOnCancelListener(d->host.finish());
            picker.show();
            return;
        }
        LocalDate until=LocalDate.ofEpochDay(intent.getLongExtra("today",0)).plusDays(1);
        LocalDate current=until.minusDays(days), previous=current.minusDays(days);
        ZoneId zone=ZoneId.systemDefault();
        long start=previous.atStartOfDay(zone).toInstant().toEpochMilli();
        long split=current.atStartOfDay(zone).toInstant().toEpochMilli();
        long end=until.atStartOfDay(zone).toInstant().toEpochMilli()-1;
        String account=intent.getStringExtra("account");
        AppExecutors.get().io().execute(()->{
            try {
                var dao=AppDatabase.getDatabase(host.getApplicationContext()).dashboardDao();
                List<String> labels=new ArrayList<>();
                List<com.hpp.accountantpro.data.dao.ReportsDao.Finding> sources=new ArrayList<>();
                if(account!=null){
                    for(var entry:dao.profitSources(start,end,account)){
                        sources.add(source(entry.id,entry.number));
                        String date=Instant.ofEpochMilli(entry.posted).atZone(zone).toLocalDate().toString();
                        labels.add(date+" • "+entry.number+"\n"+Objects.toString(entry.label,"")+"\n"+
                                host.getString(entry.posted<split?R.string.change90_prior:R.string.change90_recent)+"  "+amount(entry.amount));
                    }
                    host.runOnUiThread(()->host.rows(intent.getStringExtra("label"),labels,i->new LedgerReview(host).preview(sources.get(i),true,()->open(host))));
                    return;
                }
                if(metrics){
                    var totals=new PerformanceMetrics();
                    List<String> documents=new ArrayList<>();
                    boolean showDocs=intent.getBooleanExtra("documents",false);
                    var db=AppDatabase.getDatabase(host.getApplicationContext());
                    boolean capital=CashForecast.allowed(SessionManager.getInstance(host).getCurrentUser());
                    if(capital && intent.getBooleanExtra("liquidity",false)){
                        var balances=dao.liquidity(end);
                        for(var row:balances){
                            totals.balance(row.code,row.balance);
                            labels.add(row.code+" · "+row.name+"\n"+UIHelper.formatSmartAmount(row.balance));
                        }
                        var chart=new ReportChart(R.string.capital124,false)
                                .add(R.string.seed_acc_current_assets,totals.currentAssets())
                                .add(R.string.seed_acc_current_liabilities,totals.currentLiabilities());
                        host.runOnUiThread(()->host.render(host.getString(R.string.capital124)+" · "+until.minusDays(1),labels,i->{
                            var row=balances.get(i);
                            com.hpp.accountantpro.ui.reports.executive.ExecutiveReportsLiveBinder.openStatement(host,null,row.id,row.name);
                        },true,chart));
                        return;
                    }
                    if(intent.getBooleanExtra("customers",false)){
                        customers(host,dao.customerContributions(split,end),current+" – "+until.minusDays(1));
                        return;
                    }
                    List<String> receipts=new ArrayList<>();
                    boolean showReceipts=intent.getBooleanExtra("collections",false);
                    db.runInTransaction(()->{
                        if(!showDocs)for(var receipt:dao.collectionTimes(split,end)){
                            LocalDate issued=Instant.ofEpochMilli(receipt.issued).atZone(zone).toLocalDate();
                            LocalDate paid=Instant.ofEpochMilli(receipt.paid).atZone(zone).toLocalDate();
                            long delay=paid.toEpochDay()-issued.toEpochDay();
                            totals.collection(delay,receipt.amount);
                            if(showReceipts){
                                receipts.add(receipt.number+" • "+receipt.receipt+"\n"+issued+" – "+paid+
                                        " • "+host.getString(R.string.k147_days,delay)+"\n"+metric(receipt.amount,false));
                                sources.add(source(receipt.id,receipt.number));
                            }
                        }
                        if(showReceipts)return;
                        if(capital && !showDocs){
                            for(var row:dao.liquidity(split-1)) totals.openingBalance(row.code,row.balance);
                            for(var row:dao.liquidity(end)) totals.balance(row.code,row.balance);
                        }
                        if(!showDocs) for(var row:dao.profitChange(start,split,end))
                            totals.ledger(row.code,row.prior,row.recent);
                        for(var doc:dao.salesDocuments(split,end)){
                            boolean refund="SALES_RETURN".equals(doc.kind);
                            totals.document(refund,doc.value);
                            if(showDocs)sources.add(source(doc.id,doc.number));
                            if(showDocs) documents.add(Instant.ofEpochMilli(doc.posted).atZone(zone).toLocalDate()+" • "+
                                    doc.number+"\n"+amount(refund?-doc.value:doc.value));
                        }
                    });
                    String heading=current+" – "+until.minusDays(1);
                    if(showReceipts){
                        host.runOnUiThread(()->host.metrics(heading+" • "+host.getString(R.string.k147_period),receipts,
                                i->new LedgerReview(host).preview(sources.get(i),false,()->open(host))));
                        return;
                    }
                    if(showDocs){
                        host.runOnUiThread(()->host.metrics(heading,documents,i->new LedgerReview(host).preview(sources.get(i),false,()->open(host))));
                        return;
                    }
                    labels.add(host.getString(R.string.kpi97_gross)+"\n"+metric(totals.grossMargin(),true));
                    labels.add(host.getString(R.string.kpi97_net)+"\n"+metric(totals.netMargin(),true));
                    labels.add(host.getString(R.string.kpi97_growth)+"\n"+metric(totals.growth(),true));
                    labels.add(host.getString(R.string.kpi97_average)+"\n"+metric(totals.average(),false));
                    labels.add(host.getString(R.string.kpi97_returns)+"\n"+metric(totals.returnRate(),true));
                    if(capital){
                        labels.add(host.getString(R.string.ratio124)+"\n"+metric(totals.currentRatio(),false));
                        labels.add(host.getString(R.string.capital124)+"\n"+metric(totals.workingCapital(),false));
                        labels.add(host.getString(R.string.turnover132,metric(totals.openingInventory(),false),
                                metric(totals.closingInventory(),false),metric(totals.netCost(),false))
                                +"\n"+metric(totals.turnover(),false));
                    }
                    int extra=labels.size();
                    labels.add(host.getString(R.string.k147_period)+"\n"+metric(totals.collectionDays(),false));
                    labels.add(host.getString(R.string.k147_customers)+"\n‹");
                    labels.add(host.getString(R.string.k147_even)+"\n‹");
                    ReportChart ratios=new ReportChart(R.string.ratios107,true)
                            .add(R.string.kpi97_gross,totals.grossMargin()).add(R.string.kpi97_net,totals.netMargin())
                            .add(R.string.kpi97_growth,totals.growth()).add(R.string.kpi97_returns,totals.returnRate());
                    host.runOnUiThread(()->host.render(heading,labels,i->{
                        Intent detail=new Intent(intent);
                        if(i==extra+2){breakEven(host,totals);return;}
                        if(i==extra+1)detail.putExtra("customers",true);
                        else if(i==extra)detail.putExtra("collections",true);
                        else if(i<3) detail.putExtra("type","PROFIT_CHANGE");
                        else if(i<5)detail.putExtra("documents",true);
                        else detail.putExtra("liquidity",true);
                        host.startActivity(detail);
                    },true,ratios));
                    return;
                }
                ProfitDrivers drivers=new ProfitDrivers();
                var rows=AppDatabase.getDatabase(host.getApplicationContext()).runInTransaction(()->{
                    for(var item:dao.priceVolume(start,split,end))
                        drivers.product(item.beforeQty,item.afterQty,item.beforeAmount,item.afterAmount);
                    return dao.profitChange(start,split,end);
                });
                double prior=0,recent=0;
                for(var row:rows){
                    drivers.ledger(row.code,row.prior,row.recent);
                    prior+=row.prior;
                    recent+=row.recent;
                    labels.add(row.code+" • "+row.label+"\n"+host.getString(R.string.change90_prior)+" "+amount(row.prior)
                            +"   "+host.getString(R.string.change90_recent)+" "+amount(row.recent)
                            +"\n"+host.getString(R.string.change90_effect)+" "+amount(row.recent-row.prior));
                }
                int[] reasons={R.string.p149_qty,R.string.p149_price,R.string.p149_mix,R.string.p149_discount,
                        R.string.p149_returns,R.string.p149_cost,R.string.p149_expenses,R.string.p149_other};
                ReportChart comparison=new ReportChart(R.string.p149_title,false);
                double[] effects=drivers.values();
                for(int k=0;k<reasons.length;k++)comparison.add(reasons[k],effects[k]);
                String explanation=previous+" – "+current.minusDays(1)+"\n"+current+" – "+until.minusDays(1)+"\n"+host.getString(R.string.p149_note);
                var indicators=ReportPanel.indicators(host,R.string.change90_prior,amount(prior),
                        R.string.change90_recent,amount(recent),R.string.change90_effect,amount(recent-prior));
                host.runOnUiThread(()->host.render(explanation,labels,i->{
                    var row=rows.get(i);
                    host.startActivity(new Intent(intent).putExtra("account",row.accountId).putExtra("label",row.code+" • "+row.label));
                },false,comparison,null,indicators));
            }catch(RuntimeException e){
                host.runOnUiThread(()->OperationalDetailActivity.failed(host,R.string.change90_error));
            }
        });
    }
    private static void customers(OperationalDetailActivity host,
            List<com.hpp.accountantpro.data.dao.DashboardDao.CustomerContribution> rows,String period){
        Map<String,List<com.hpp.accountantpro.data.dao.DashboardDao.CustomerContribution>> groups=new LinkedHashMap<>();
        for(var row:rows)groups.computeIfAbsent(row.customer,k->new ArrayList<>()).add(row);
        List<String> labels=new ArrayList<>();
        List<Runnable> actions=new ArrayList<>();
        for(var group:groups.values()){
            var first=group.get(0);
            String name=first.customer.isEmpty()?host.getString(R.string.cash_customer):
                    first.name==null || first.name.equals(first.customer)?host.getString(R.string.staff139_unknown):first.name;
            double sales=0,profit=0;
            boolean complete=true;
            for(var item:group){
                sales+=item.sales;
                if(item.profit==null)complete=false;
                else profit+=item.profit;
            }
            labels.add(name+"\n"+host.getString(R.string.k147_sales,metric(sales,false))+"\n"+
                    (complete?metric(profit,false):host.getString(R.string.pc_missing)));
            actions.add(()->{
                android.content.Intent intent=new Intent(host.getIntent()).putExtra("customerKey",first.customer);
                host.startActivity(intent);
            });
        }
        String key=host.getIntent().getStringExtra("customerKey");
        if(key!=null){
            var group=groups.get(key);
            if(group==null){host.runOnUiThread(host::finish);return;}
            List<String> docs=new ArrayList<>();
            for(var item:group)docs.add(item.number+"\n"+host.getString(R.string.k147_sales,metric(item.sales,false))
                    +"\n"+metric(item.profit,false));
            host.runOnUiThread(()->host.metrics(period+" • "+host.getString(R.string.k147_customers),docs,i->{
                var item=group.get(i);
                new LedgerReview(host).preview(source(item.id,item.number),false,()->open(host));
            }));
            return;
        }
        host.runOnUiThread(()->host.metrics(period+" • "+host.getString(R.string.k147_customers),labels,i->actions.get(i).run()));
    }

    private static void breakEven(OperationalDetailActivity host,PerformanceMetrics totals){
        var form=new android.widget.LinearLayout(host);
        form.setOrientation(android.widget.LinearLayout.VERTICAL);
        var fixed=new android.widget.EditText(host);
        var variable=new android.widget.EditText(host);
        fixed.setHint(R.string.k147_fixed);
        variable.setHint(R.string.k147_variable);
        for(var field:Arrays.asList(fixed,variable)){
            field.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
            form.addView(field);
        }
        var result=new android.widget.TextView(host);
        result.setTextSize(18);
        form.addView(result);
        var sheet=new ActionSheet(host).title(R.string.k147_even).setMessage(host.getString(R.string.k147_hint))
                .setView(form).setPositiveButton(R.string.c145_calc,null).setNegativeButton(R.string.close,null);
        sheet.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            try{
                if(fixed.getText().toString().trim().isEmpty())throw new IllegalArgumentException();
                Double value=totals.breakEven(PayrollMath.cents(fixed.getText().toString())/100d,
                        PayrollMath.cents(variable.getText().toString())/100d);
                result.setText(value==null?host.getString(R.string.k147_invalid):host.getString(R.string.k147_sales,metric(value,false)));
            }catch(IllegalArgumentException invalid){result.setText(R.string.k147_invalid);}
        });
        sheet.show();
    }

    private static com.hpp.accountantpro.data.dao.ReportsDao.Finding source(String id,String number){
        var result=new com.hpp.accountantpro.data.dao.ReportsDao.Finding();
        result.target=id;
        result.label=number;
        return result;
    }

    private static String metric(Double value,boolean percent){
        if(value==null) return "—";
        return "\u2066"+UIHelper.formatSmartAmount(Math.round(value*100)/100.0)+(percent?"%":"")+"\u2069";
    }
    private static String amount(double v){
        double value=Math.round(v*100)/100.0;
        return "\u2066"+(value>0?"+":"")+UIHelper.formatSmartAmount(value)+"\u2069";
    }
}
