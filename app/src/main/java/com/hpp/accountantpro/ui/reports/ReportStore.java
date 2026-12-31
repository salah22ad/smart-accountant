package com.hpp.accountantpro.ui.reports;

import android.content.Context;
import android.database.sqlite.SQLiteDatabase;
import com.google.gson.*;
import java.io.File;
import java.util.*;

// Derived local projections only. A missing key is different from a confirmed empty allocation.
final class ReportStore implements AutoCloseable {
    private static final Gson JSON=new GsonBuilder().setObjectToNumberStrategy(ToNumberPolicy.LONG_OR_DOUBLE).create();
    private final SQLiteDatabase db;
    private final String scope;
    long oldest=Long.MAX_VALUE;
    ReportStore(Context context,String company,String uid){
        scope=JSON.toJson(Arrays.asList(company,uid));
        db=SQLiteDatabase.openOrCreateDatabase(new File(context.getNoBackupFilesDir(),"operational.db"),null);
        db.execSQL("CREATE TABLE IF NOT EXISTS snapshot(scope TEXT,k TEXT,payload TEXT,stamp INTEGER,PRIMARY KEY(scope,k))");
    }
    @SuppressWarnings("unchecked")
    Map<String,Object> get(String key){
        try(var c=db.rawQuery("SELECT payload,stamp FROM snapshot WHERE scope=? AND k=?",new String[]{scope,key})){
            if(!c.moveToFirst())return null;
            oldest=Math.min(oldest,c.getLong(1));
            return JSON.fromJson(c.getString(0),Map.class);
        }
    }
    void put(String key,Object payload){
        db.execSQL("INSERT OR REPLACE INTO snapshot VALUES(?,?,?,?)",
                new Object[]{scope,key,JSON.toJson(payload),System.currentTimeMillis()});
    }
    List<String> names(){
        Set<String> names=new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        try(var c=db.rawQuery("SELECT DISTINCT payload FROM snapshot WHERE scope=? AND k LIKE 'cc:%'",new String[]{scope})){
            while(c.moveToNext()){
                var parts=JSON.fromJson(c.getString(0),Map.class).get("parts");
                if(parts instanceof List)for(Object part:(List<?>)parts)
                    names.add((String)((Map<?,?>)part).get("name"));
            }
        }
        return new ArrayList<>(names);
    }
    void purge(){
        db.execSQL("DELETE FROM snapshot WHERE scope=?",new Object[]{scope});
    }
    void clearAssets(){
        db.execSQL("DELETE FROM snapshot WHERE scope=? AND k LIKE 'asset:%'",new Object[]{scope});
    }
    @Override public void close(){db.close();}
}
