package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.text.*;
import android.widget.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.ReportsDao.CommissionBase;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.math.*;
import java.time.*;
import java.util.*;
import static com.hpp.accountantpro.utils.UIHelper.formatSmartAmount;

final class CommissionReview {
    private final Activity host;
    private final String company,uid;
    private static final ZoneId ZONE=ZoneId.of("Asia/Aden");

    static boolean allowed(User u){
        return LedgerReview.allowed(u) && (u.isSuperAdmin || "ADMIN".equals(u.roleCode) ||
                ("ACCOUNTANT".equals(u.roleCode) && u.canManageUsers));
    }
    private CommissionReview(Activity host,User user){
        this.host=host;
        uid=user.id;
        company=PrefsManager.getInstance(host).getString(PrefsManager.KEY_ACTIVE_COMPANY_ID);
    }
    private boolean active(){
        if(host.isFinishing() || host.isDestroyed()) return false;
        User user=SessionManager.getInstance(host).getCurrentUser();
        return allowed(user) && Objects.equals(uid,user.id) &&
                Objects.equals(company,PrefsManager.getInstance(host).getString(PrefsManager.KEY_ACTIVE_COMPANY_ID));
    }
    static void open(Activity host){
        User user=SessionManager.getInstance(host).getCurrentUser();
        if(!allowed(user)) return;
        CommissionReview review=new CommissionReview(host,user);
        YearMonth month=YearMonth.now(ZONE);
        String[] months=new String[12];
        for(int i=0;i<months.length;i++) months[i]=month.minusMonths(i).toString();
        var picker=new ActionSheet(host).title(R.string.com84_title).setMessage(host.getString(R.string.com84_note))
                .setItems(months,(d,i)->review.load(month.minusMonths(i)));
        picker.setOnCancelListener(d->host.finish());
        picker.show();
    }
    private void load(YearMonth month){
        if(!active()) return;
        long start=month.atDay(1).atStartOfDay(ZONE).toInstant().toEpochMilli();
        long end=month.plusMonths(1).atDay(1).atStartOfDay(ZONE).toInstant().toEpochMilli();
        AppExecutors.get().io().execute(()->{
            try {
                var rows=AppDatabase.getDatabase(host.getApplicationContext()).reportsDao().commissionBases(start,end);
                host.runOnUiThread(()->{ if(active()) show(month,rows); });
            } catch(RuntimeException e){
                host.runOnUiThread(()->{ if(active()) OperationalDetailActivity.failed(host,R.string.com84_error); });
            }
        });
    }
    private void show(YearMonth month,List<CommissionBase> rows){

        if(rows.isEmpty()){
            OperationalDetailActivity.results(host,host.getString(R.string.com84_empty),Collections.emptyList(),null);
            return;
        }
        String[] labels=new String[rows.size()];
        for(int i=0;i<rows.size();i++){
            var row=rows.get(i);
            labels[i]=(TextUtils.isEmpty(row.seller)?host.getString(R.string.com84_unknown):
                    (TextUtils.isEmpty(row.name)||row.seller.equals(row.name)?host.getString(R.string.staff139_unknown):row.name))
                    +"\n"+host.getString(R.string.com84_gross)+" "+formatSmartAmount(row.sales)
                    +" • "+host.getString(R.string.com84_refunds)+" "+formatSmartAmount(row.refunds);
        }
        OperationalDetailActivity.results(host,month.toString(),Arrays.asList(labels),i->{
            if(!active()) return;
            var row=rows.get(i);
            if(TextUtils.isEmpty(row.seller)){
                Toast.makeText(host,R.string.com84_unknown,Toast.LENGTH_LONG).show();
                return;
            }
            var box=new LinearLayout(host);
            box.setOrientation(LinearLayout.VERTICAL);
            RadioGroup basis=new RadioGroup(host);
            RadioButton sales=new RadioButton(host),net=new RadioButton(host),profit=new RadioButton(host);
            sales.setText(host.getString(R.string.com84_gross)+" "+formatSmartAmount(row.sales));
            profit.setText(row.grossProfit==null?host.getString(R.string.pc_missing):
                    host.getString(R.string.pc_profit)+" "+formatSmartAmount(row.grossProfit));
            profit.setEnabled(row.grossProfit!=null);
            basis.addView(sales);
            basis.addView(net);
            basis.addView(profit);
            net.setChecked(true);
            net.setText(host.getString(R.string.com84_net)+" "+formatSmartAmount(row.sales-row.refunds));
            box.addView(basis);
            EditText rate=new EditText(host);
            rate.setHint(R.string.com84_rate);
            rate.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL);
            box.addView(rate);
            TextView result=new TextView(host);
            result.setTextSize(18);
            box.addView(result);
            Runnable calculate=()->{
                BigDecimal amount=CommissionMath.estimate(profit.isChecked()?row.grossProfit:row.sales,row.refunds,net.isChecked(),rate.getText().toString());
                if(amount==null){
                    result.setText(R.string.com84_invalid);
                    return;
                }
                result.setText(host.getString(R.string.com84_estimate)+"  "+amount.toPlainString());
            };
            basis.setOnCheckedChangeListener((v,checked)->calculate.run());
            rate.addTextChangedListener(new TextWatcher(){
                public void beforeTextChanged(CharSequence s,int i,int n,int m){}
                public void onTextChanged(CharSequence s,int i,int n,int m){}
                public void afterTextChanged(Editable e){ calculate.run(); }
            });
            new ActionSheet(host).title(month+" • "+labels[i]).setMessage(host.getString(R.string.com84_note))
                    .setView(box).setNegativeButton(R.string.close,null).show();
        });
    }
}
