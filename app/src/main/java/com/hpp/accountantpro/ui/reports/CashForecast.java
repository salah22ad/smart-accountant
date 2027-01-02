package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.widget.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.text.DateFormat;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

public final class CashForecast {
    private final Activity host;
    private final String company,uid;
    private final long now=System.currentTimeMillis();

    public static boolean allowed(User u){
        return LedgerReview.allowed(u) && (u.isSuperAdmin || (u.canViewCapital));
    }

    private CashForecast(Activity host,User u){
        this.host=host;
        uid=u.id;
        company=PrefsManager.getInstance(host).getString(PrefsManager.KEY_ACTIVE_COMPANY_ID);
    }

    private boolean active(){
        if(host.isFinishing() || host.isDestroyed()) return false;
        User u=SessionManager.getInstance(host).getCurrentUser();
        return allowed(u) && Objects.equals(uid,u.id) &&
                Objects.equals(company,PrefsManager.getInstance(host).getString(PrefsManager.KEY_ACTIVE_COMPANY_ID));
    }

    static void open(Activity host){
        User user=SessionManager.getInstance(host).getCurrentUser();
        if(!allowed(user)){host.finish();return;}
        CashForecast report=new CashForecast(host,user);
        int[] horizons={7,30,90};
        String[] names=new String[horizons.length];
        for(int i=0;i<names.length;i++) names[i]=host.getString(R.string.idle83_days,horizons[i]);
        var picker=new ActionSheet(host).title(R.string.cash95_title).setMessage(host.getString(R.string.cash95_note))
                .setItems(names,(dialog,index)->report.load(horizons[index]));
        picker.setOnCancelListener(d->host.finish());
        picker.show();
    }

    private String amount(int label,long cents){
        return host.getString(label)+"  "+UIHelper.formatSmartAmount(cents/100.0);
    }

    private final int[] kinds={R.string.fc165_payroll,R.string.fc165_rent,R.string.fc165_other};
    private long[] amounts=new long[kinds.length];
    private int[] dueDays=new int[kinds.length];
    private int horizon,rate=100;
    private boolean dailyView;

    private void scenario(){
        if(!active())return;
        int[] rates={100,90,75,50,25,0};
        String[] options=new String[rates.length];
        for(int i=0;i<rates.length;i++)options[i]=host.getString(R.string.fc166_rate,rates[i]);
        new ActionSheet(host).title(R.string.cash95_title).setMessage(host.getString(R.string.fc166_note))
                .setItems(options,(dialog,i)->{rate=rates[i];load(horizon);})
                .setNeutralButton(R.string.fc166_reset,(dialog,w)->{
                    Arrays.fill(amounts,0);
                    Arrays.fill(dueDays,0);
                    rate=100;
                    load(horizon);
                }).setNegativeButton(android.R.string.cancel,null).show();
    }
    private void plan(){
        if(!active())return;
        LinearLayout body=new LinearLayout(host);
        body.setOrientation(LinearLayout.VERTICAL);
        EditText[] costs=new EditText[kinds.length],dates=new EditText[kinds.length];
        for(int i=0;i<kinds.length;i++){
            LinearLayout row=new LinearLayout(host);
            EditText cost=costs[i]=new EditText(host),day=dates[i]=new EditText(host);
            cost.setHint(kinds[i]);
            day.setHint(R.string.fc165_day);
            cost.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
            day.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            if(amounts[i]>0){
                cost.setText(java.math.BigDecimal.valueOf(amounts[i],2).toPlainString());
                day.setText(String.valueOf(dueDays[i]));
            }
            TextView label=new TextView(host);
            label.setText(kinds[i]);
            body.addView(label);
            row.addView(cost,new LinearLayout.LayoutParams(0,-2,3));
            row.addView(day,new LinearLayout.LayoutParams(0,-2,2));
            body.addView(row);
        }
        var sheet=new ActionSheet(host).title(R.string.fc165_title).setMessage(host.getString(R.string.fc165_note))
                .setView(body).setNegativeButton(android.R.string.cancel,null).setPositiveButton(R.string.fc165_apply,null);
        sheet.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            long[] values=new long[kinds.length];
            int[] days=new int[kinds.length];
            for(int i=0;i<kinds.length;i++){
                String raw=costs[i].getText().toString().trim();
                if(raw.isEmpty())continue;
                try{
                    values[i]=PayrollMath.cents(raw.replace('٫','.'));
                    days[i]=Integer.parseInt(NumericInputHelper.toAsciiDigits(dates[i].getText().toString()).trim());
                    if(values[i]<=0 || days[i]<1 || days[i]>31)throw new IllegalArgumentException();
                }catch(IllegalArgumentException bad){
                    Toast.makeText(host,R.string.fc165_error,Toast.LENGTH_LONG).show();
                    return;
                }
            }
            amounts=values;
            dueDays=days;
            sheet.dismiss();
            load(horizon);
        });
        sheet.show();
    }

    private void load(int days){
        if(!active())return;
        horizon=days;
        ((OperationalDetailActivity)host).display(new ProgressBar(host));
        AppExecutors.get().io().execute(()->{
            try {
                var db=AppDatabase.getDatabase(host.getApplicationContext());
                var snapshot=db.runInTransaction((java.util.concurrent.Callable<Snapshot>)()->new Snapshot(db));
                ForecastTotals full=new ForecastTotals(Math.round(snapshot.cash*100),days);
                Map<String,List<DebtAging.Movement>> byPartner=new HashMap<>();
                for(var m:snapshot.moves) byPartner.computeIfAbsent(m.partnerId,k->new ArrayList<>()).add(m);
                List<String> lines=new ArrayList<>();
                DateFormat date=DateFormat.getDateInstance();
                for(var row:snapshot.partners){
                    boolean supplier="SUPPLIER".equals(row.type);
                    var aging=new DebtAging(byPartner.getOrDefault(row.id,Collections.emptyList()),row.currentBalance,now);
                    for(var part:aging.parts){
                        if(part.days < -days && part.due>0) continue;
                        boolean included=full.include(part,supplier);
                        int kind=supplier?R.string.cash95_out:R.string.fc166_due;
                        String status=included?"":host.getString(part.due>0?R.string.cash95_late:R.string.cash95_unknown)+"\n";
                        lines.add(status+row.name+"  "+Objects.toString(part.label,"")+"\n"
                            +(part.due>0?date.format(new Date(part.due))+"  •  ":"")+amount(kind,part.cents));
                    }
                }
                LocalDate today=Instant.ofEpochMilli(now).atZone(ZoneId.systemDefault()).toLocalDate();
                var format=DateTimeFormatter.ofPattern("dd/MM/yyyy",Locale.getDefault());
                for(int i=0;i<kinds.length;i++)if(amounts[i]>0){
                    for(LocalDate due:full.monthly(today,dueDays[i],amounts[i]))
                        lines.add(host.getString(kinds[i])+" • "+host.getString(R.string.fc165_estimate)+"\n"+
                                due.format(format)+" • "+amount(R.string.cash95_out,amounts[i]));
                }
                ForecastTotals sums=full.scenario(rate);
                lines.add(0,amount(R.string.cash95_cash,sums.cash)+"\n"+amount(R.string.cash95_in,sums.receipts)
                    +"\n"+amount(R.string.cash95_out,sums.payments)+"\n"+amount(R.string.cash95_net,sums.projected())+(sums.planned>0?"\n"+amount(R.string.fc165_total,sums.planned):""));
                Calendar until=Calendar.getInstance();
                until.setTimeInMillis(now);
                until.add(Calendar.DATE,days);
                String title=host.getString(R.string.cash95_until,date.format(until.getTime()));
                ReportChart chart=new ReportChart(R.string.forecast107,false)
                        .add(R.string.cash95_in,sums.receipts/100d).add(R.string.cash95_out,sums.payments/100d);
                long[] balances=sums.closingBalances();
                List<String> daily=new ArrayList<>();
                int low=0,first=-1;
                for(int i=0;i<=days;i++){
                    if(balances[i]<balances[low])low=i;
                    if(first<0 && balances[i]<0)first=i;
                    daily.add(today.plusDays(i).format(format)+"\n"+
                            amount(R.string.cash95_in,sums.incoming(i))+" • "+amount(R.string.cash95_out,sums.outgoing(i))+
                            "\n"+amount(R.string.fc164_close,balances[i]));
                }
                String heading=title+"\n"+amount(R.string.fc164_low,balances[low])+" • "+today.plusDays(low).format(format)
                        +"\n"+(first<0?host.getString(R.string.fc164_ok):host.getString(R.string.fc164_first,today.plusDays(first).format(format)));
                String comparison=heading+(rate==100?"":"\n"+amount(R.string.fc166_base,full.projected()))
                        +(balances[low]<0?"\n"+amount(R.string.fc166_gap,Math.negateExact(balances[low])):"");
                host.runOnUiThread(()->{if(active())display(comparison,lines,daily,sums,chart,dailyView);});
            }catch(RuntimeException e){
                host.runOnUiThread(()->{if(active()) OperationalDetailActivity.failed(host,R.string.cash95_error);});
            }
        });
    }

    private void display(String heading,List<String> lines,List<String> daily,ForecastTotals sums,ReportChart chart,boolean calendar){
        if(!active())return;
        dailyView=calendar;
        Button option=new Button(host);
        option.setText(host.getString(R.string.fc166_rate,rate));
        option.setOnClickListener(v->scenario());
        Button commitments=new Button(host);
        commitments.setText(R.string.fc165_title);
        commitments.setOnClickListener(v->plan());
        Button toggle=new Button(host);
        toggle.setText(calendar?R.string.fc164_details:R.string.fc164_daily);
        toggle.setOnClickListener(v->display(heading,lines,daily,sums,chart,!calendar));
        ((OperationalDetailActivity)host).render(heading,calendar?daily:lines,null,false,chart,null,
                ReportPanel.indicators(host,R.string.cash95_in,UIHelper.formatSmartAmount(sums.receipts/100d),
                        R.string.cash95_out,UIHelper.formatSmartAmount(sums.payments/100d),
                        R.string.cash95_net,UIHelper.formatSmartAmount(sums.projected()/100d)),toggle,commitments,option);
    }

    static void aging(OperationalDetailActivity host){
        var user=SessionManager.getInstance(host).getCurrentUser();
        if(!allowed(user)){host.finish();return;}
        var report=new CashForecast(host,user);
        AppExecutors.get().io().execute(()->{
            try{
                var db=AppDatabase.getDatabase(host.getApplicationContext());
                var snapshot=db.runInTransaction((java.util.concurrent.Callable<Snapshot>)()->new Snapshot(db));
                Map<String,List<DebtAging.Movement>> groups=new HashMap<>();
                for(var m:snapshot.moves)groups.computeIfAbsent(m.partnerId,k->new ArrayList<>()).add(m);
                int[] bands={R.string.i102_future,R.string.i102_today,R.string.age_first,R.string.age_second,
                        R.string.age_old,R.string.c100_unknown};
                long[] totals=new long[bands.length];
                List<Integer> groupsByRow=new ArrayList<>();
                List<Long> amountsByRow=new ArrayList<>();
                var ordered=new TreeMap<Long,List<Integer>>();
                List<String> text=new ArrayList<>(),names=new ArrayList<>(),accounts=new ArrayList<>(),origins=new ArrayList<>();
                DateFormat date=DateFormat.getDateInstance();
                for(var row:snapshot.partners){
                    if(row.currentBalance<=0 || "SUPPLIER".equals(row.type))continue;
                    DebtAging debt=new DebtAging(groups.getOrDefault(row.id,Collections.emptyList()),row.currentBalance,report.now);
                    for(var part:debt.parts){
                        int band=DebtAging.segment(part);
                        groupsByRow.add(band);
                        amountsByRow.add(part.cents);
                        totals[band]=Math.addExact(totals[band],part.cents);
                        ordered.computeIfAbsent(part.due>0?part.due:Long.MAX_VALUE,k->new ArrayList<>()).add(text.size());
                        origins.add(part.source);
                        names.add(row.name);
                        accounts.add(row.accountId);
                        String detail=host.getString(bands[band]);
                        if(part.due>0)detail+=" · "+date.format(new Date(part.due));
                        text.add(row.name+" · "+Objects.toString(part.label,"—")+"\n"+detail+"\n"+
                                UIHelper.formatSmartAmount(part.cents/100d));
                    }
                }
                List<Integer> indices=new ArrayList<>();
                for(var group:ordered.values())indices.addAll(group);
                List<String> labels=new ArrayList<>();
                List<Integer> segments=new ArrayList<>();
                List<Long> cents=new ArrayList<>();
                for(int i:indices){
                    labels.add(text.get(i));
                    segments.add(groupsByRow.get(i));
                    cents.add(amountsByRow.get(i));
                }
                var chart=new ReportChart(R.string.age_title,false);
                for(int i=0;i<bands.length;i++)chart.add(bands[i],totals[i]/100d);
                long overdue=Math.addExact(Math.addExact(totals[2],totals[3]),totals[4]);
                host.runOnUiThread(()->{
                    if(!report.active())return;
                    host.renderFiltered(null,labels,index->{
                        if(!report.active())return;
                        int i=indices.get(index);
                        Runnable statement=()->{
                            if(!report.active())return;
                            if(android.text.TextUtils.isEmpty(accounts.get(i))){
                                Toast.makeText(host,R.string.health_no_account,Toast.LENGTH_SHORT).show();
                                return;
                            }
                            com.hpp.accountantpro.ui.reports.executive.ExecutiveReportsLiveBinder.openStatement(
                                    host,null,accounts.get(i),names.get(i));
                        };
                        if(origins.get(i)==null || !(user.isSuperAdmin || (user.canViewOthersSales && user.canAccessPurchases))){
                            statement.run();return;
                        }
                        new com.hpp.accountantpro.ui.base.ActionSheet(host).title(names.get(i))
                                .setItems(new String[]{host.getString(R.string.health_source),host.getString(R.string.account_statement)},(dialog,option)->{
                                    if(!report.active())return;
                                    if(option==1){statement.run();return;}
                                    var live=SessionManager.getInstance(host).getCurrentUser();
                                    if(!allowed(live) || !(live.isSuperAdmin || (live.canViewOthersSales && live.canAccessPurchases)))return;
                                    var source=new com.hpp.accountantpro.data.dao.ReportsDao.Finding();
                                    source.target=origins.get(i);
                                    source.label=text.get(i).split("\n",2)[0];
                                    new LedgerReview(host).preview(source,false,()->aging(host));
                                }).show();
                    },true,labels.isEmpty()?null:chart,null,
                            ReportPanel.indicators(host,R.string.i102_late,UIHelper.formatSmartAmount(overdue/100d),
                                R.string.i102_today,UIHelper.formatSmartAmount(totals[1]/100d),
                                R.string.c100_unknown,UIHelper.formatSmartAmount(totals[5]/100d)),bands,segments,cents);
                });
            }catch(RuntimeException failure){
                host.runOnUiThread(()->{if(report.active())OperationalDetailActivity.failed(host,R.string.cash95_error);});
            }
        });
    }

    static void installments(OperationalDetailActivity host){
        var user=SessionManager.getInstance(host).getCurrentUser();
        if(!allowed(user)){host.finish();return;}
        var report=new CashForecast(host,user);
        AppExecutors.get().io().execute(()->{
            try {
                var db=AppDatabase.getDatabase(host.getApplicationContext());
                var snapshot=db.runInTransaction((java.util.concurrent.Callable<Snapshot>)()->new Snapshot(db));
                Map<String,List<DebtAging.Movement>> groups=new HashMap<>();
                for(var m:snapshot.moves) groups.computeIfAbsent(m.partnerId,k->new ArrayList<>()).add(m);
                Map<Long,List<String>> ordered=new TreeMap<>();
                Map<Long,List<String>> sources=new TreeMap<>();
                long outstanding=0,due=0;
                int uncertain=0;
                DateFormat date=DateFormat.getDateInstance();
                for(var row:snapshot.partners){
                    var moves=groups.get(row.id);
                    if(row.currentBalance<=0 || "SUPPLIER".equals(row.type) || moves==null ||
                            moves.stream().noneMatch(m->m.installments>1)) continue;
                    for(var part:new DebtAging(moves,row.currentBalance,report.now).parts){
                        if(part.bucket==DebtAging.UNKNOWN){
                            uncertain++;
                            sources.computeIfAbsent(Long.MIN_VALUE,k->new ArrayList<>()).add(null);
                            ordered.computeIfAbsent(Long.MIN_VALUE,k->new ArrayList<>()).add(row.name+" • "+host.getString(R.string.c100_unknown));
                        }
                        if(!part.installment) continue;
                        outstanding=Math.addExact(outstanding,part.cents);
                        if(part.days>=0) due=Math.addExact(due,part.cents);
                        String status=host.getString(part.days>0?R.string.i102_late:part.days==0?R.string.i102_today:R.string.i102_future);
                        String amounts=host.getString(R.string.i102_amounts,
                                UIHelper.formatSmartAmount(part.scheduled/100.0),UIHelper.formatSmartAmount(part.cents/100.0));
                        sources.computeIfAbsent(part.due,k->new ArrayList<>()).add(part.source);
                        ordered.computeIfAbsent(part.due,k->new ArrayList<>()).add(row.name+" • "+part.label+"\n"+
                                date.format(new Date(part.due))+" • "+status+"\n"+amounts);
                    }
                }
                List<String> labels=new ArrayList<>();
                List<String> ids=new ArrayList<>();
                for(var day:ordered.keySet()){
                    labels.addAll(ordered.get(day));
                    ids.addAll(sources.get(day));
                }
                var indicators=ReportPanel.indicators(host,R.string.report161_due,UIHelper.formatSmartAmount(due/100d),
                        R.string.i102_future,UIHelper.formatSmartAmount((outstanding-due)/100d),
                        R.string.total,UIHelper.formatSmartAmount(outstanding/100d));
                String note=uncertain==0?null:host.getString(R.string.i102_excluded,uncertain);
                host.runOnUiThread(()->{
                    if(!report.active())return;
                    boolean trace=user.isSuperAdmin || user.canViewOthersSales;
                    host.render(trace?(note==null?"":note+"\n")+host.getString(R.string.trace203):note,labels,trace?index->{
                        var live=SessionManager.getInstance(host).getCurrentUser();
                        if(!report.active() || !allowed(live) || !(live.isSuperAdmin||live.canViewOthersSales) || ids.get(index)==null)return;
                        var source=new com.hpp.accountantpro.data.dao.ReportsDao.Finding();
                        source.label=labels.get(index).split("\n",2)[0];
                        source.target=ids.get(index);
                        new LedgerReview(host).preview(source,false,()->installments(host));
                    }:null,false,null,null,indicators);
                });
            }catch(RuntimeException e){
                host.runOnUiThread(()->{if(report.active()) OperationalDetailActivity.failed(host,R.string.cash95_error);});
            }
        });
    }

    static final class Snapshot {
        final double cash;
        final List<DebtAging.Movement> moves;
        final List<com.hpp.accountantpro.data.dao.PartnerDao.PartnerDebtRow> partners;
        Snapshot(AppDatabase db){
            cash=db.dashboardDao().forecastCash();
            moves=db.partnerDao().debtMovements();
            partners=db.partnerDao().getPartnersWithDebtSync();
        }
    }
}
