package com.hpp.accountantpro.utils;

import java.net.URI;

public final class UpdatePolicy {
    private UpdatePolicy(){}
    public static boolean blocked(long installed,long minimum){
        return installed>0 && minimum>installed;
    }
    public static boolean due(long today,long last){
        return today>last;
    }
    public static String link(boolean google,String packageId,String configured){
        String fallback=google?"https://play.google.com/store/apps/details?id="+packageId:"https://com-hpp-accountantpro-accounting.uptodown.com/android";
        try{
            URI u=URI.create(configured);
            String host=u.getHost();
            if(!"https".equals(u.getScheme())||host==null||u.getUserInfo()!=null||u.getPort()!=-1)return fallback;
            if(google){
                if("play.google.com".equals(host)&&"/store/apps/details".equals(u.getPath())
                    &&("id="+packageId).equals(u.getRawQuery()))return configured;
            }else if((host.equals("uptodown.com")||host.endsWith(".uptodown.com"))&&u.getPath().length()>1)return configured;
        }catch(IllegalArgumentException ignored){}
        return fallback;
    }
}
