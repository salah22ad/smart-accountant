package com.hpp.accountantpro.ui.reports;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.dao.ReportsDao;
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
                    boolean trace=mayRead(user);
                    host.render(host.getString(history?R.string.lot_notice:R.string.lot_balance_notice)
                            +"\n"+host.getString(R.string.lot_unknown,unknown)+(history&&trace?"\n"+host.getString(R.string.trace203):""),data,
                            history&&!trace?null:i->{
                                var row=rows.get(i);
                                if(history)preview(host,row.invoiceId,row.number,()->open(host,user,true));
                                else movements(host,row,scope);
                            },true,
                            data.isEmpty()?null:chart,dates,data.isEmpty()?null:chart.indicators(host),toggle);
                });
            }catch(RuntimeException failure){
                host.runOnUiThread(()->{if(host.valid())OperationalDetailActivity.failed(host,R.string.review_error);});
            }
        });
    }

    private static boolean mayRead(User user){
        return user!=null && (user.isSuperAdmin || LedgerReview.allowed(user) &&
                user.canViewCostPrice && user.canAccessPurchases && user.canViewOthersSales);
    }

    private static void preview(OperationalDetailActivity host,String id,String label,Runnable back){
        if(!host.valid() || id==null || !mayRead(SessionManager.getInstance(host).getCurrentUser()))return;
        var source=new ReportsDao.Finding();
        source.target=id;
        source.label=label;
        new LedgerReview(host).preview(source,false,back);
    }

    private static void movements(OperationalDetailActivity host,ReportsDao.ReceiptLot lot,String scope){
        host.display(new android.widget.ProgressBar(host));
        AppExecutors.get().io().execute(()->{
            try{
                var rows=AppDatabase.getDatabase(host).reportsDao().batchMovements(
                        lot.productId,lot.storeId,lot.code,lot.expiry);
                host.runOnUiThread(()->{
                    if(!host.valid())return;
                    var actor=SessionManager.getInstance(host).getCurrentUser();
                    if(actor==null || !Objects.equals(scope,StaffReports.category(actor)==3?actor.defaultStoreId:null)){
                        host.finish();return;
                    }
                    var labels=new ArrayList<String>();
                    for(var row:rows){
                        String ref=mayRead(actor)&&row.number!=null?" · "+row.number+" ↗":"";
                        labels.add(StockAuditHelper.stockDay(row.day)+ref+"\n"+
                                (row.quantity>0?"+":"")+UIHelper.formatSmartAmount(row.quantity)+" "+Objects.toString(lot.unit,""));
                    }
                    var back=new androidx.activity.OnBackPressedCallback(true){
                        @Override public void handleOnBackPressed(){remove();open(host,actor,false);}
                    };
                    host.getOnBackPressedDispatcher().addCallback(host,back);
                    host.rows(host.getString(R.string.lot203)+" · "+lot.name+" · "+lot.code+"\n"+lot.store+" · "+lot.expiry,
                            labels,mayRead(actor)?i->{
                                var row=rows.get(i);
                                if(row.invoiceId!=null && host.valid() && mayRead(SessionManager.getInstance(host).getCurrentUser())){
                                    back.remove();
                                    preview(host,row.invoiceId,row.number,()->movements(host,lot,scope));
                                }
                            }:null);
                });
            }catch(RuntimeException e){host.runOnUiThread(()->{if(host.valid())OperationalDetailActivity.failed(host,R.string.review_error);});}
        });
    }
}
