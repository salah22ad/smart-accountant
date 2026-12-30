package com.hpp.accountantpro.ui.reports;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportsLiveBinder;
import com.hpp.accountantpro.utils.*;
import java.time.*;
import java.util.*;

final class LocalAssistant {
    static boolean allowed(User u){
        return u!=null && u.isActive && !u.isDeleted && ProfitComparison.allowed(u) &&
                CashForecast.allowed(u) && (u.isSuperAdmin || ("ACCOUNTANT".equals(u.roleCode)
                && u.canViewOthersSales && u.canAccessInventory && u.canViewReports));
    }

    static void open(OperationalDetailActivity host){
        AppExecutors.get().io().execute(()->{
            try {
                if(!host.valid())return;
                var db=AppDatabase.getDatabase(host.getApplicationContext());
                var answers=new LocalAssistant(host);
                db.runInTransaction(()->answers.read(db));
                host.runOnUiThread(()->{
                    if(host.valid())host.metrics(host.getString(R.string.ask_hint)+" · "+answers.today,
                            answers.labels,index->answers.actions.get(index).run());
                });
            }catch(RuntimeException failure){
                host.runOnUiThread(()->{if(host.valid())OperationalDetailActivity.failed(host,R.string.cash95_error);});
            }
        });
    }

    private final OperationalDetailActivity host;
    private final List<String> labels=new ArrayList<>();
    private final List<Runnable> actions=new ArrayList<>();
    private final ZoneId zone=ZoneId.systemDefault();
    private final LocalDate today=LocalDate.now(zone);
    private final long start=today.atStartOfDay(zone).toInstant().toEpochMilli();
    private final long end=today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()-1;
    private LocalAssistant(OperationalDetailActivity host){this.host=host;}

    private String money(double value){return UIHelper.formatCurrency(value,PrefsManager.getInstance(host));}
    private void add(int question,String answer,Runnable action){
        labels.add(host.getString(question)+"\n"+answer);
        actions.add(action);
    }
    private void report(String type){OperationalDetailActivity.launch(host,type,start,end);}

    private void read(AppDatabase db){
        var dao=db.dashboardDao();
        var profit=dao.getProfitLossSync(start,end);
        add(R.string.ask_profit,money(profit.netProfit()),()->report("METRICS"));
        var staff=dao.topStaff(start,end);
        String none=host.getString(R.string.ask_none);
        add(R.string.ask_staff,staff.isEmpty() || staff.get(0).amount<=0?none:
                staff.get(0).label+" · "+money(staff.get(0).amount),()->report("STAFF"));
        var stock=db.reportsDao().getLowStockItems();
        StringJoiner names=new StringJoiner("، ");
        for(int i=0;i<Math.min(3,stock.size());i++)names.add(stock.get(i).name);
        add(R.string.ask_stock,stock.isEmpty()?none:stock.size()+" · "+names,()->{
            List<String> details=new ArrayList<>();
            for(var item:stock)details.add(item.name+"\n"+host.getString(R.string.ask_units,
                    UnitConversionHelper.formatQty(item.count),UnitConversionHelper.formatQty(item.total),item.alertUnit));
            host.rows(host.getString(R.string.ask_stock),details,null);
        });
        var partners=db.partnerDao().getPartnersWithDebtSync();
        var top=partners.stream().filter(p->!"SUPPLIER".equals(p.type) && p.currentBalance>0)
                .max(Comparator.comparingDouble(p->p.currentBalance)).orElse(null);
        add(R.string.ask_customer,top==null?none:top.name+" · "+money(top.currentBalance),()->{
            if(top==null || top.accountId==null)report("AGING");
            else ExecutiveReportsLiveBinder.openStatement(host,null,top.accountId,top.name);
        });
        var forecast=new ForecastTotals(0,7);
        Map<String,List<DebtAging.Movement>> byPartner=new HashMap<>();
        for(var m:db.partnerDao().debtMovements())byPartner.computeIfAbsent(m.partnerId,k->new ArrayList<>()).add(m);
        for(var p:partners)if("SUPPLIER".equals(p.type)){
            var aging=new DebtAging(byPartner.getOrDefault(p.id,Collections.emptyList()),p.currentBalance,start);
            for(var part:aging.parts)forecast.include(part,true);
        }
        add(R.string.ask_pay,money(forecast.payments/100d),()->report("FORECAST"));
        long first=today.minusDays(59).atStartOfDay(zone).toInstant().toEpochMilli();
        var rows=dao.profitChange(first,today.minusDays(29).atStartOfDay(zone).toInstant().toEpochMilli(),end);
        double diff=0,worst=0;
        String reason="";
        for(var row:rows){
            double impact=row.recent-row.prior;
            diff+=impact;
            if(impact<worst){worst=impact;reason=row.label;}
        }
        add(R.string.ask_change,money(diff)+(worst<0?" · "+reason+" "+money(worst):""),()->report("PROFIT_CHANGE"));
    }
}
