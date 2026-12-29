package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.widget.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.ReportsDao.IdleStock;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.text.DateFormat;
import java.util.*;
import java.util.concurrent.TimeUnit;

final class IdleReport {
    private final Activity host;
    private final String company,uid;
    private final long now=System.currentTimeMillis();

    static boolean allowed(User u){
        return LedgerReview.allowed(u) && (u.isSuperAdmin || (u.canViewCostPrice && u.canAccessInventory));
    }

    private IdleReport(Activity host,User u){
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
        User u=SessionManager.getInstance(host).getCurrentUser();
        if(!allowed(u)) return;
        IdleReport report=new IdleReport(host,u);
        int[] days={30,90,365};
        String[] names=new String[days.length];
        for(int i=0;i<days.length;i++) names[i]=host.getString(R.string.idle83_days,days[i]);
        var picker=new ActionSheet(host).title(R.string.idle83_title).setMessage(host.getString(R.string.idle83_note))
                .setItems(names,(dialog,index)->report.load(days[index]));
        picker.setOnCancelListener(d->host.finish());
        picker.show();
    }

    private void load(int days){
        if(!active()) return;
        AppExecutors.get().io().execute(()->{
            try {
                var rows=AppDatabase.getDatabase(host.getApplicationContext()).reportsDao()
                        .idleStock(now,now-TimeUnit.DAYS.toMillis(days));
                host.runOnUiThread(()->{ if(active()) show(rows,days); });
            } catch(RuntimeException e){
                host.runOnUiThread(()->{ if(active()) OperationalDetailActivity.failed(host,R.string.idle83_error); });
            }
        });
    }

    private void show(List<IdleStock> rows,int days){
        double total=0;
        List<String> lines=new ArrayList<>();
        DateFormat format=DateFormat.getDateInstance();
        for(IdleStock r:rows){
            total+=r.amount;
            long age=TimeUnit.MILLISECONDS.toDays(now-r.since);
            lines.add(r.name+"  "+Objects.toString(r.barcode,"")+"\n"
                    +UnitConversionHelper.formatQty(r.quantity)+" "+Objects.toString(r.unit,"")+" • "+UIHelper.formatSmartAmount(r.amount)
                    +"\n"+host.getString(r.sold?R.string.idle83_sale:R.string.idle83_first)+"  "+format.format(new Date(r.since))
                    +"\n"+host.getString(R.string.idle83_days,age)+" • "+host.getString(age>=365?R.string.idle83_clear:
                    age>=90?R.string.idle83_offer:R.string.idle83_review));
        }
        OperationalDetailActivity.results(host,host.getString(R.string.idle83_days,days)+" • "+
                host.getString(R.string.idle83_value,UIHelper.formatSmartAmount(total)),lines,null);
    }
}
