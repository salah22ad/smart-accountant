package com.hpp.accountantpro.utils;

import java.util.*;

public final class ReportRevision {
    private ReportRevision() {}
    public static final String ASSETS="assetsRevision", CENTERS="centersRevision";
    public static String pref(String company,String field){return "reports."+field+"."+company;}

    // Embed the version atomically in derived data without migrating the accounting database.
    public static Map<String,Object> encode(Map<?,?> source,String revision){
        Map<String,Object> copy=new LinkedHashMap<>();
        for(var e:source.entrySet()) copy.put((String)e.getKey(),e.getValue());
        copy.put("_revision",revision);
        return copy;
    }
    public static boolean decode(Map<String,Object> record,String revision){
        Object stored=record.remove("_revision");
        return !revision.isEmpty() && !revision.equals(stored);
    }
}
