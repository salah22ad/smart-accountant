package com.hpp.accountantpro.ui.reports;

import java.util.regex.Pattern;

final class ReportValue {
    private static final Pattern PERCENT=Pattern.compile("^([+−-]?[0-9]+(?:[.][0-9]+)?)\\s*[%٪]$");
    private static final Pattern FIELD=Pattern.compile("^(.{1,90}?)(?:[:：]\\s+|\\s+)([+−-]?[\\p{Nd}][\\p{Nd},.٬٫]*[%٪]?)$");

    static String[] field(String line){
        var m=FIELD.matcher(line.trim());
        if(!m.matches() || !m.group(1).matches(".*[\\p{L}].*"))return null;
        return new String[]{m.group(1),m.group(2)};
    }
    static Double percent(String text){
        if(text==null)return null;
        var m=PERCENT.matcher(text.trim().replace('٫','.').replace('−','-'));
        if(!m.matches())return null;
        double n=Double.parseDouble(m.group(1));
        return Double.isFinite(n)?n:null;
    }
    static boolean negative(String text){
        return text!=null && text.trim().matches("^(?:⚠.*|[−-]\\s*\\p{Nd}.*)$");
    }
}
