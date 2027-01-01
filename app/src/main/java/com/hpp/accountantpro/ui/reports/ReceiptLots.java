package com.hpp.accountantpro.ui.reports;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.utils.*;
import java.time.LocalDate;
import java.util.*;

final class ReceiptLots {
    static void open(OperationalDetailActivity host,User actor){
        open(host,actor,false);
    }

    private static void open(OperationalDetailActivity host,User actor,boolean history){
        String scope=StaffReports.category(actor)==3?actor.defaultStoreId:null;
        AppExecutors.get().io().execute(()->{
            try{
                var dao=AppDatabase.getDatabase(host).reportsDao();
                var rows=history?dao.receiptLots(scope):dao.remainingLots(scope);
                long unknown=dao.unknownLots(scope);
                LocalDate date=StockAuditHelper.stockDay(System.currentTimeMillis());
                String today=date.toString(),limit=date.plusDays(StockAuditHelper.warningDays(host)).toString();
                int[] labels={R.string.lot_expired,R.string.lot_soon,R.string.lot_later};
                int[] counts=new int[3];
                List<String> data=new ArrayList<>();
                List<String> dates=new ArrayList<>();
                for(var row:rows){
                    dates.add(row.expiry);
                    int status=row.expiry.compareTo(today)<0?0:row.expiry.compareTo(row.warningDays==null?limit:date.plusDays(row.warningDays).toString())<=0?1:2;
                    counts[status]++;
                    data.add(row.name+" · "+row.code+"\n"+row.expiry+" · "+host.getString(labels[status])
                            +"\n"+row.store+" · "+(history?row.number+" · ":"")+Objects.toString(row.barcode,"")
                            +"\n"+UIHelper.formatSmartAmount(row.quantity)+" "+Objects.toString(row.unit,""));
                }
                host.runOnUiThread(()->{
                    if(!host.valid())return;
                    var user=SessionManager.getInstance(host).getCurrentUser();
                    if(!Objects.equals(scope,StaffReports.category(user)==3?user.defaultStoreId:null)){host.finish();return;}
                    ReportChart chart=new ReportChart(history?R.string.lot_chart:R.string.lot_balance_chart,false);
                    for(int n=0;n<3;n++)chart.add(labels[n],(double)counts[n]);
                    var toggle=new com.google.android.material.button.MaterialButton(host);
                    toggle.setText(history?R.string.lot_current:R.string.lot_history);
                    toggle.setOnClickListener(v->{
                        if(!host.valid())return;
                        v.setEnabled(false);
                        open(host,user,!history);
                    });
                    host.render(host.getString(history?R.string.lot_notice:R.string.lot_balance_notice)
                            +"\n"+host.getString(R.string.lot_unknown,unknown),data,null,true,
                            data.isEmpty()?null:chart,dates,data.isEmpty()?null:chart.indicators(host),toggle);
                });
            }catch(RuntimeException failure){
                host.runOnUiThread(()->{if(host.valid())OperationalDetailActivity.failed(host,R.string.review_error);});
            }
        });
    }
}
