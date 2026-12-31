package com.hpp.accountantpro.ui.reports;

import android.app.*;
import android.content.*;
import androidx.work.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.utils.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;

public final class InstallmentWorker extends Worker {
    private static final String CHANNEL="installments152";
    private static final int ID=15201;
    public InstallmentWorker(Context context,WorkerParameters args){super(context,args);}

    public static void schedule(Context context){
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(CHANNEL,ExistingPeriodicWorkPolicy.KEEP,
            new PeriodicWorkRequest.Builder(InstallmentWorker.class,4,TimeUnit.HOURS).build());
    }

    @Override public Result doWork(){
        Context c=getApplicationContext();
        NotificationManager nm=c.getSystemService(NotificationManager.class);
        String company=NotificationHelper.company(c),uid=NotificationHelper.uid();
        var user=SessionManager.getInstance(c).getCurrentUser();
        if(!NotificationHelper.active(c,company,uid) || user==null || !CashForecast.allowed(user)){
            nm.cancel(ID);
            return Result.success();
        }
        String actor=user.id;
        var today=LocalDate.now();
        if(LocalTime.now().getHour()<7)return Result.success();
        try{
            var db=AppDatabase.getDatabase(c);
            var snapshot=db.runInTransaction((Callable<CashForecast.Snapshot>)()->new CashForecast.Snapshot(db));
            Map<String,List<DebtAging.Movement>> groups=new HashMap<>();
            for(var m:snapshot.moves)groups.computeIfAbsent(m.partnerId,k->new ArrayList<>()).add(m);
            long now=System.currentTimeMillis();
            int count=0;
            for(var row:snapshot.partners){
                var moves=groups.get(row.id);
                if(row.currentBalance>0 && !"SUPPLIER".equals(row.type) && moves!=null
                        && moves.stream().anyMatch(m->m.installments>1))
                    count+=new DebtAging(moves,row.currentBalance,now).dueInstallments();
            }
            var current=SessionManager.getInstance(c).getCurrentUser();
            if(isStopped() || !NotificationHelper.active(c,company,uid) || current==null
                    || !Objects.equals(current.id,actor) || !CashForecast.allowed(current))return Result.success();
            if(count==0){nm.cancel(ID);return Result.success();}
            var prefs=NotificationHelper.prefs(c);
            String key=CHANNEL+"."+company+"."+uid+"."+actor;
            if(today.toString().equals(prefs.getString(key,"")) || !nm.areNotificationsEnabled())return Result.success();
            String title=c.getString(R.string.i102_title);
            nm.createNotificationChannel(new NotificationChannel(CHANNEL,title,NotificationManager.IMPORTANCE_DEFAULT));
            if(nm.getNotificationChannel(CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE)return Result.success();
            Intent target=new Intent(c,OperationalDetailActivity.class).putExtra("type","INSTALLMENTS")
                    .putExtra("company",company).putExtra("actor",actor);
            var open=PendingIntent.getActivity(c,ID,target,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
            nm.notify(ID,new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_safi_notification)
                .setContentTitle(title).setContentText(c.getString(R.string.installment152,count))
                .setVisibility(Notification.VISIBILITY_SECRET).setAutoCancel(true).setContentIntent(open).build());
            prefs.edit().putString(key,today.toString()).apply();
            return Result.success();
        }catch(SecurityException denied){return Result.success();}
        catch(RuntimeException unavailable){return getRunAttemptCount()<2?Result.retry():Result.failure();}
    }
}
