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
                if(account!=null){
                    for(var entry:dao.profitSources(start,end,account)){
                        String date=Instant.ofEpochMilli(entry.posted).atZone(zone).toLocalDate().toString();
                        labels.add(date+" • "+entry.number+"\n"+Objects.toString(entry.label,"")+"\n"+
                                host.getString(entry.posted<split?R.string.change90_prior:R.string.change90_recent)+"  "+amount(entry.amount));
                    }
                    host.runOnUiThread(()->host.rows(intent.getStringExtra("label"),labels,null));
                    return;
                }
                if(metrics){
                    var totals=new PerformanceMetrics();
                    List<String> documents=new ArrayList<>();
                    boolean showDocs=intent.getBooleanExtra("documents",false);
                    var db=AppDatabase.getDatabase(host.getApplicationContext());
                    db.runInTransaction(()->{
                        if(!showDocs) for(var row:dao.profitChange(start,split,end))
                            totals.ledger(row.code,row.prior,row.recent);
                        for(var doc:dao.salesDocuments(split,end)){
                            boolean refund="SALES_RETURN".equals(doc.kind);
                            totals.document(refund,doc.value);
                            if(showDocs) documents.add(Instant.ofEpochMilli(doc.posted).atZone(zone).toLocalDate()+" • "+
                                    doc.number+"\n"+amount(refund?-doc.value:doc.value));
                        }
                    });
                    String heading=current+" – "+until.minusDays(1);
                    if(showDocs){
                        host.runOnUiThread(()->host.metrics(heading,documents,null));
                        return;
                    }
                    labels.add(host.getString(R.string.kpi97_gross)+"\n"+metric(totals.grossMargin(),true));
                    labels.add(host.getString(R.string.kpi97_net)+"\n"+metric(totals.netMargin(),true));
                    labels.add(host.getString(R.string.kpi97_growth)+"\n"+metric(totals.growth(),true));
                    labels.add(host.getString(R.string.kpi97_average)+"\n"+metric(totals.average(),false));
                    labels.add(host.getString(R.string.kpi97_returns)+"\n"+metric(totals.returnRate(),true));
                    ReportChart ratios=new ReportChart(R.string.ratios107,true)
                            .add(R.string.kpi97_gross,totals.grossMargin()).add(R.string.kpi97_net,totals.netMargin())
                            .add(R.string.kpi97_growth,totals.growth()).add(R.string.kpi97_returns,totals.returnRate());
                    host.runOnUiThread(()->host.render(heading,labels,i->{
                        Intent detail=new Intent(intent);
                        if(i<3) detail.putExtra("type","PROFIT_CHANGE");
                        else detail.putExtra("documents",true);
                        host.startActivity(detail);
                    },true,ratios));
                    return;
                }
                var rows=dao.profitChange(start,split,end);
                double prior=0,recent=0;
                for(var row:rows){
                    prior+=row.prior;
                    recent+=row.recent;
                    labels.add(row.code+" • "+row.label+"\n"+host.getString(R.string.change90_prior)+" "+amount(row.prior)
                            +"   "+host.getString(R.string.change90_recent)+" "+amount(row.recent)
                            +"\n"+host.getString(R.string.change90_effect)+" "+amount(row.recent-row.prior));
                }
                String summary=previous+" – "+current.minusDays(1)+"   "+amount(prior)+"\n"
                        +current+" – "+until.minusDays(1)+"   "+amount(recent)+"\n"
                        +host.getString(R.string.change90_effect)+"  "+amount(recent-prior);
                ReportChart comparison=new ReportChart(R.string.profit107,false)
                        .add(R.string.change90_prior,prior).add(R.string.change90_recent,recent);
                host.runOnUiThread(()->host.render(summary,labels,i->{
                    var row=rows.get(i);
                    host.startActivity(new Intent(intent).putExtra("account",row.accountId).putExtra("label",row.code+" • "+row.label));
                },false,comparison));
            }catch(RuntimeException e){
                host.runOnUiThread(()->OperationalDetailActivity.failed(host,R.string.change90_error));
            }
        });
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
