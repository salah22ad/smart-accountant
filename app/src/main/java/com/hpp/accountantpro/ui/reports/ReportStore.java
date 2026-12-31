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
    void clearAssets(){
        db.execSQL("DELETE FROM snapshot WHERE scope=? AND k LIKE 'asset:%'",new Object[]{scope});
    }
    @Override public void close(){db.close();}
}
