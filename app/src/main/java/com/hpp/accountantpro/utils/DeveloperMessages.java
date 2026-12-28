package com.hpp.accountantpro.utils;

import android.app.*;
import android.content.*;
import androidx.core.app.NotificationCompat;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.*;
import com.google.firebase.messaging.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.main.MainActivity;
import java.util.*;
import java.util.concurrent.TimeUnit;

public final class DeveloperMessages extends FirebaseMessagingService {
    public static void subscribe(Context c) {
        String lang = c.getResources().getConfiguration().getLocales().get(0).getLanguage();
        if ("he".equals(lang)) lang="iw";
        if ("in".equals(lang)) lang="id";
        if ("nb".equals(lang)||"nn".equals(lang)) lang="no";
        if (!" ar en az bg bn cs da de el es fa fi fil fr hi hu id it iw ja ko ms nl no pl pt ro ru sk sv sw th tr uk ur vi zh ".contains(" "+lang+" ")) lang="en";
        String topic="global_"+lang;
        SharedPreferences prefs=NotificationHelper.prefs(c);
        String old=prefs.getString("topic","");
        if (topic.equals(old)) return;
        FirebaseMessaging f=FirebaseMessaging.getInstance();
        if (!old.isEmpty()) f.unsubscribeFromTopic(old);
        prefs.edit().putString("topic",topic).apply();
        Tasks.whenAll(f.subscribeToTopic("all_users"),f.subscribeToTopic(topic))
                .addOnFailureListener(e -> {
                    if (topic.equals(prefs.getString("topic",""))) prefs.edit().remove("topic").apply();
                });
    }
    @Override public void onNewToken(String token) {
        NotificationHelper.prefs(this).edit().remove("topic").apply();
        subscribe(this);
        NotificationHelper.register(this,token);
    }
    private boolean current(Map<String,String> d) {
        return d.get("session")!=null && d.get("session").equals(NotificationHelper.prefs(this).getString("session",""))
                && NotificationHelper.active(this,d.getOrDefault("companyId",""),d.getOrDefault("uid",""));
    }
    @Override public void onMessageReceived(RemoteMessage msg) {
        Map<String,String> d=msg.getData();
        boolean company="company".equals(d.get("kind"));
        String title=d.get("title"), body=d.get("message");
        if (company) {
            if (!current(d)) return;
            try {
                DocumentSnapshot doc=Tasks.await(NotificationHelper.inbox(d.get("companyId"),d.get("uid"))
                    .document(d.get("id")).get(Source.SERVER),6,TimeUnit.SECONDS);
                if (!"announcement".equals(doc.getString("category")) || Boolean.TRUE.equals(doc.getBoolean("read"))) return;
                title=doc.getString("title");
                body=doc.getString("message");
            } catch (Exception unavailable) {
                if (!current(d)) return;
                try {
                    Map<?,?> item=Tasks.await(NotificationHelper.inboxCall(d.get("companyId"),"announcement",d.get("id")),
                            8,TimeUnit.SECONDS);
                    title=(String)item.get("title");
                    body=(String)item.get("message");
                } catch (Exception failed) { return; }
            }
        } else if (msg.getNotification()!=null) {
            if (title==null) title=msg.getNotification().getTitle();
            if (body==null) body=msg.getNotification().getBody();
        }
        if (body==null || (android.os.Build.VERSION.SDK_INT>=33 && checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)) return;
        String channel=company?"announcements":"developer";
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(channel,getString(company?R.string.bell_announcement:R.string.bell_news),NotificationManager.IMPORTANCE_HIGH));
        Intent open=new Intent(this,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (company) open.putExtra("openInbox",true).putExtra("session",d.get("session"));
        else open.putExtra("screen",d.get("screen"));
        int id=Objects.hash(channel,d.getOrDefault("id",d.getOrDefault("notifId",msg.getMessageId())));
        NotificationCompat.Builder b=new NotificationCompat.Builder(this,channel)
            .setSmallIcon(R.drawable.ic_safi_notification).setContentTitle(title).setContentText(body)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setAutoCancel(true)
            .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(PendingIntent.getActivity(this,id,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        synchronized (NotificationHelper.class) {
            if (!company || current(d)) nm.notify(id,b.build());
        }
    }
}
