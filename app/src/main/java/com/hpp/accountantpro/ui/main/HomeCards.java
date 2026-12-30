package com.hpp.accountantpro.ui.main;

import android.view.View;
import android.widget.*;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.adapters.StatsCardAdapter;
import com.hpp.accountantpro.ui.adapters.StatsCardAdapter.StatsCardData;
import com.hpp.accountantpro.utils.*;
import java.time.*;
import java.util.*;

final class HomeCards {
    private final MainActivity host;
    private final StatsCardAdapter adapter;
    private final PrefsManager prefs;
    private final User user;
    private final String key;
    private final TextView body, toggle;
    private List<StatsCardData> cards = new ArrayList<>();
    private long rangeStart,rangeEnd;
    private int generation;
    private boolean hidden;

    HomeCards(MainActivity activity, StatsCardAdapter stats, User actor, TextView content, TextView button) {
        host=activity;
        user=actor;
        adapter=stats;
        prefs=PrefsManager.getInstance(host);
        key="dashboard."+NotificationHelper.company(host)+"."+user.id+".";
        body=content;
        toggle=button;
        toggle.setOnClickListener(v -> {
            prefs.saveBoolean(key+"open",!prefs.getBoolean(key+"open",false));
            visibility(hidden);
        });
    }

    void visibility(boolean privacy) {
        hidden=privacy;
        boolean open=!privacy && prefs.getBoolean(key+"open",false);
        toggle.setText(host.getString(R.string.brief_today)+(open?"  ▴":"  ▾"));
        toggle.setEnabled(!privacy);
        host.findViewById(R.id.catalogSearch).setEnabled(!privacy);
        body.setVisibility(open?View.VISIBLE:View.GONE);
    }

    private String money(double amount) { return UIHelper.formatCurrency(amount,prefs); }

    private StatsCardData card(String id,int title,double amount) {
        return new StatsCardData(id,title,amount,R.drawable.ic_account_balance_wallet,0,true,StatsCardAdapter.CardType.CURRENCY);
    }

    void refresh(List<StatsCardData> input, Long[] range, int low) {
        if (range==null || range[0]==null || range[1]==null) return;
        int ticket=++generation;
        List<StatsCardData> next=new ArrayList<>(input);
        AppExecutors.get().io().execute(()->{
            AppDatabase db=AppDatabase.getDatabase(host.getApplicationContext());
            var dao=db.dashboardDao();
            long now=System.currentTimeMillis();
            LocalDate today=LocalDate.now();
            ZoneId zone=ZoneId.systemDefault();
            long start=today.atStartOfDay(zone).toInstant().toEpochMilli();
            long yesterday=today.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli();
            Map<String,List<DebtAging.Movement>> groups=new HashMap<>();
            for (var movement:db.partnerDao().debtMovements())
                groups.computeIfAbsent(movement.partnerId,k->new ArrayList<>()).add(movement);
            int late=0;
            long installmentsDue=0;
            double receivable=0,payable=0;
            for (var row:db.partnerDao().getPartnersWithDebtSync()) {
                boolean supplier="SUPPLIER".equals(row.type);
                double signed=supplier?-row.currentBalance:row.currentBalance;
                if (signed<0) payable-=signed;
                else receivable+=signed;
                if (supplier || signed<=0) continue;
                var aging=new DebtAging(groups.getOrDefault(row.id,Collections.emptyList()),signed,now);
                for(var part:aging.parts) if(part.installment && part.days>=0) installmentsDue+=part.cents;
                for (var part:aging.parts) if (part.due>0 && part.days>0) { late++; break; }
            }
            next.add(card("purchases",R.string.home_purchases,dao.purchases(range[0],range[1])));
            next.add(card("expenses",R.string.home_expenses,dao.expenses(range[0],range[1])));
            next.add(card("stockValue",R.string.home_stock,dao.stockValue()));
            next.add(card("receivable",R.string.home_due,receivable));
            next.add(card("payable",R.string.home_payable,payable));
            var top=dao.topProducts(range[0],range[1]);
            var reps=dao.topStaff(range[0],range[1]);
            next.add(new StatsCardData("top",R.string.home_top,top.isEmpty()?0:top.get(0).amount,R.drawable.ic_inventory,0,true,StatsCardAdapter.CardType.DECIMAL));
            if (user.isSuperAdmin || user.canViewOthersSales)
                next.add(card("staff",R.string.home_staff,reps.isEmpty()?0:reps.get(0).amount));
            double sales=dao.getSalesTotalSync(start,now), previous=dao.getSalesTotalSync(yesterday,start-1);
            double profit=dao.getProfitLossSync(start,now).netProfit(), shortage=dao.shortages();
            int overdue=late;
            long dueNow=installmentsDue;
            host.runOnUiThread(()->{
                if (ticket!=generation || host.isDestroyed() || host.isFinishing()) return;
                body.setText(host.getString(R.string.brief_text,user.fullName==null?"":user.fullName,
                        money(sales),money(previous),money(profit),overdue,low,money(shortage)));
                boolean alert=dueNow>0 && com.hpp.accountantpro.ui.reports.CashForecast.allowed(user);
                if(alert) body.append("\n"+host.getString(R.string.i102_alert,money(dueNow/100.0)));
                body.setOnClickListener(alert?v->{
                    if(!hidden) com.hpp.accountantpro.ui.reports.OperationalDetailActivity.launch(host,"INSTALLMENTS",0,0);
                }:null);
                body.setClickable(alert);
                ActivityOrder.apply(next,c->c.id,prefs.getString(key+"order",""));
                rangeStart=range[0];
                rangeEnd=range[1];
                cards=next;
                display();
            });
        });
    }

    private void display() {
        List<StatsCardData> shown=new ArrayList<>();
        for (var card:cards) if (prefs.getBoolean(key+card.id,true)) shown.add(card);
        adapter.setCards(shown.isEmpty()?cards:shown);
    }

    void rankings(boolean items) {
        if (hidden) return;
        com.hpp.accountantpro.ui.reports.OperationalDetailActivity.launch(host,items?"TOP":"STAFF",rangeStart,rangeEnd);
    }

    void edit() {
        BottomSheetDialog sheet=new com.hpp.accountantpro.ui.base.SurfaceSheet(host);
        ScrollView scroll=new ScrollView(host);
        LinearLayout list=new LinearLayout(host);
        list.setOrientation(LinearLayout.VERTICAL);
        int padding=(int)(18*host.getResources().getDisplayMetrics().density);
        list.setPadding(padding,padding,padding,padding);
        scroll.addView(list);
        sheet.setContentView(scroll);
        String initial=order();
        LinearLayout panel=new LinearLayout(host);
        panel.setOrientation(LinearLayout.VERTICAL);
        list.addView(panel);
        TextView title=new TextView(host);
        title.setText(R.string.activity125);
        title.setTextSize(17);
        title.setTypeface(title.getTypeface(),android.graphics.Typeface.BOLD);
        panel.addView(title);
        var choices=new com.google.android.material.chip.ChipGroup(host);
        panel.addView(choices);
        String[] names=host.getResources().getStringArray(R.array.presets125);
        for(ActivityOrder preset:ActivityOrder.values()){
            var chip=new com.google.android.material.chip.Chip(host);
            chip.setText(names[preset.ordinal()]);
            chip.setOnClickListener(v->reorder(list,preset.priority));
            choices.addView(chip);
        }
        var restore=new com.google.android.material.button.MaterialButton(host,null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        restore.setText(R.string.undo125);
        restore.setOnClickListener(v->reorder(list,initial));
        panel.addView(restore);
        populate(list);
        sheet.show();
    }
    private String order(){
        List<String> ids=new ArrayList<>();
        for(var item:cards) ids.add(item.id);
        return String.join(",",ids);
    }

    private void reorder(LinearLayout list,String priority){
        ActivityOrder.apply(cards,c->c.id,priority);
        prefs.saveString(key+"order",order());
        display();
        populate(list);
    }

    private void populate(LinearLayout list) {
        list.removeViews(1,list.getChildCount()-1);
        for (int i=0;i<cards.size();i++) {
            var card=cards.get(i);
            LinearLayout row=new LinearLayout(host);
            CheckBox box=new CheckBox(host);
            box.setText(card.titleRes);
            box.setChecked(prefs.getBoolean(key+card.id,true));
            box.setOnCheckedChangeListener((v,on)->{
                if (!on && cards.stream().noneMatch(c->c!=card && prefs.getBoolean(key+c.id,true))) {
                    box.setChecked(true);
                    Toast.makeText(host,R.string.home_required,Toast.LENGTH_SHORT).show();
                    return;
                }
                prefs.saveBoolean(key+card.id,on);
                display();
            });
            row.addView(box,new LinearLayout.LayoutParams(0,-2,1));
            for (int step:new int[]{-1,1}) {
                Button move=new Button(host);
                move.setText(step<0?"↑":"↓");
                move.setContentDescription(host.getString(step<0?R.string.home_up:R.string.home_down));
                move.setEnabled(i+step>=0 && i+step<cards.size());
                move.setOnClickListener(v->{
                    int pos=-1;
                    for(int n=0;n<cards.size();n++) if(cards.get(n).id.equals(card.id)) pos=n;
                    if(pos<0 || pos+step<0 || pos+step>=cards.size()) return;
                    Collections.swap(cards,pos,pos+step);
                    prefs.saveString(key+"order",order());
                    display();
                    populate(list);
                });
                row.addView(move,new LinearLayout.LayoutParams((int)(52*host.getResources().getDisplayMetrics().density),-2));
            }
            list.addView(row);
            AppFontHelper.applyFontToViewTree(host,row);
            NumericInputHelper.applyToViewTree(host,row);
        }
    }
}
