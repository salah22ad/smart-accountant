package com.hpp.accountantpro.ui.inventory;

import android.app.*;
import android.content.*;
import androidx.work.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.utils.*;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

public final class ExpiryWorker extends Worker {
    private static final String CHANNEL="inventory_expiry_183";
    private static final int ID=18301;
    public ExpiryWorker(Context context,WorkerParameters args){super(context,args);}

    public static void schedule(Context context){
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(CHANNEL,ExistingPeriodicWorkPolicy.KEEP,
                new PeriodicWorkRequest.Builder(ExpiryWorker.class,4,TimeUnit.HOURS).build());
    }

    @Override public Result doWork(){
        Context c=getApplicationContext();
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        String company=NotificationHelper.company(c),uid=NotificationHelper.uid();
        var actor=SessionManager.getInstance(c).getCurrentUser();
        String scope=StockAuditHelper.scope(actor);
        if(!NotificationHelper.active(c,company,uid) || actor==null || "".equals(scope)){
            nm.cancel(ID);
            return Result.success();
        }
        try{
            int days=StockAuditHelper.warningDays(c);
            long now=System.currentTimeMillis();
            var notice=new ExpiryNotice(AppDatabase.getDatabase(c).dashboardDao().alertsSync(
                    StockAuditHelper.expiryThresholdMillis(now,days),scope,days),actor);
            int count=notice.count;
            var live=SessionManager.getInstance(c).getCurrentUser();
            if(isStopped() || live==null || !NotificationHelper.active(c,company,uid)
                    || !Objects.equals(actor.id,live.id) || !Objects.equals(scope,StockAuditHelper.scope(live)))
                return Result.success();
            if(!notice.unread(c)){nm.cancel(ID);return Result.success();}
            var prefs=NotificationHelper.prefs(c);
            String key=CHANNEL+"."+company+"."+uid+"."+live.id;
            String today=StockAuditHelper.stockDay(now).toString();
            if(java.time.LocalTime.now().getHour()<7 || today.equals(prefs.getString(key,"")) || !nm.areNotificationsEnabled())
                return Result.success();
            String title=c.getString(R.string.expiry_alert_title);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,title,NotificationManager.IMPORTANCE_DEFAULT));
            if(nm.getNotificationChannel(CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE)return Result.success();
            Intent target=new Intent(c,ProductListActivity.class)
                    .putExtra("expiryNotice",notice.token).putExtra("expiryCompany",company).putExtra("expiryActor",actor.id);
            var open=PendingIntent.getActivity(c,ID,target,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            nm.notify(ID,new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_safi_notification)
                    .setContentTitle(title).setContentText(c.getString(R.string.expiry_alert_desc_fmt,count))
                    .setVisibility(Notification.VISIBILITY_SECRET).setAutoCancel(true).setContentIntent(open).build());
            prefs.edit().putString(key,today).apply();
            return Result.success();
        }catch(SecurityException denied){return Result.success();}
        catch(RuntimeException failure){return getRunAttemptCount()<2?Result.retry():Result.failure();}
    }
}
