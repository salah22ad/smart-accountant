package com.hpp.accountantpro.utils;

import android.app.Activity;
import android.content.*;
import android.net.*;
import android.os.*;
import com.hpp.accountantpro.SmartAccountantApp;
import com.hpp.accountantpro.ui.main.WelcomeActivity;
import com.google.android.gms.common.GoogleApiAvailability;
import com.google.android.gms.common.ConnectionResult;
import org.json.JSONObject;
import java.net.*;
import java.io.*;
import java.time.LocalDate;
import java.nio.charset.StandardCharsets;
import java.text.NumberFormat;
import java.util.*;

public final class DailyConfig {
    private static final String URL_CONFIG="https://us-central1-safi-hpp.cloudfunctions.net/androidAppConfig";
    private static final String MIN="min_version",PRICE="pro_monthly_usd_cents";
    private static final String PLAY="google_play_url",ALT="uptodown_url";
    private static final String BANNER="admob_banner_id",REWARD="admob_rewarded_id";
    private static boolean loading;
    private DailyConfig(){}
    private static SharedPreferences prefs(Context c){
        return c.getSharedPreferences("public_android_config",Context.MODE_PRIVATE);
    }
    public static boolean blocked(Context c){
        try{
            var info=c.getPackageManager().getPackageInfo(c.getPackageName(),0);
            long installed=Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;
            return UpdatePolicy.blocked(installed,prefs(c).getLong(MIN,1));
        }catch(android.content.pm.PackageManager.NameNotFoundException e){return false;}
    }
    public static String price(Context c){
        NumberFormat f=NumberFormat.getCurrencyInstance(c.getResources().getConfiguration().getLocales().get(0));
        f.setCurrency(Currency.getInstance("USD"));
        f.setMinimumFractionDigits(2);
        f.setMaximumFractionDigits(2);
        return f.format(java.math.BigDecimal.valueOf(prefs(c).getLong(PRICE,2999),2));
    }
    public static String adUnit(Context c,boolean rewarded){
        return prefs(c).getString(rewarded?REWARD:BANNER,"");
    }
    public static String store(Context c){
        int status=GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(c);
        boolean google=status==ConnectionResult.SUCCESS||status==ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED
            ||status==ConnectionResult.SERVICE_UPDATING||status==ConnectionResult.SERVICE_DISABLED;
        return UpdatePolicy.link(google,c.getPackageName(),prefs(c).getString(google?PLAY:ALT,""));
    }
    public static boolean loading(){return loading;}
    public static void onResume(Activity a){
        var app=(SmartAccountantApp)a.getApplication();
        long day=LocalDate.now().toEpochDay();
        if(!loading&&UpdatePolicy.due(day,prefs(app).getLong("attempt",-1))){
            var net=app.getSystemService(ConnectivityManager.class);
            if(net!=null&&net.getActiveNetwork()!=null){
                loading=true;
                prefs(app).edit().putLong("attempt",day).apply();
                AppExecutors.get().io().execute(()->{
                    try{fetch(app);}catch(Exception failure){
                        android.util.Log.w("DailyConfig","Using last valid public settings");
                    }finally{
                        new Handler(Looper.getMainLooper()).post(()->{
                            loading=false;
                            enforce(app.foregroundActivity());
                        });
                    }
                });
            }
        }
        enforce(a);
    }
    private static void enforce(Activity a){
        if(a==null||a.isFinishing()||a.isDestroyed())return;
        if(a instanceof WelcomeActivity){
            ((WelcomeActivity)a).refreshGate();
        }else if(blocked(a)){
            a.startActivity(new Intent(a,WelcomeActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));
        }
    }
    private static void fetch(Context c)throws Exception{
        var connection=(HttpURLConnection)new URL(URL_CONFIG).openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(4500);
        connection.setReadTimeout(4500);
        connection.setUseCaches(false);
        try{
            if(connection.getResponseCode()!=200)return;
            var buffer=new ByteArrayOutputStream();
            try(var in=connection.getInputStream()){
                byte[] chunk=new byte[1024];
                int n;
                while((n=in.read(chunk))!=-1){
                    if(buffer.size()+n>16384)return;
                    buffer.write(chunk,0,n);
                }
            }
            JSONObject json=new JSONObject(buffer.toString(StandardCharsets.UTF_8.name()));
            long minimum=json.getLong(MIN);
            if(minimum<1||minimum>2100000000L)return;
            var editor=prefs(c).edit().putLong(MIN,minimum);
            long amount=json.optLong(PRICE,0);
            if(amount>0&&amount<=100000000)editor.putLong(PRICE,amount);
            for(String key:new String[]{PLAY,ALT,BANNER,REWARD}){
                if(json.opt(key) instanceof String)editor.putString(key,json.getString(key));
            }
            editor.apply();
        }finally{connection.disconnect();}
    }
}
