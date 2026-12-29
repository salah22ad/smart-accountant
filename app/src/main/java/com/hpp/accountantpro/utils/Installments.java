package com.hpp.accountantpro.utils;

import java.time.Instant;
import java.time.ZoneId;

public final class Installments {
    private Installments() {}
    public static long amount(long principal,int count,int index){
        if(count<2 || count>120 || principal<count || index<0 || index>=count)
            throw new IllegalArgumentException();
        return principal/count+(index<principal%count?1:0);
    }
    public static long due(long first,int index){
        return Instant.ofEpochMilli(first).atZone(ZoneId.systemDefault()).plusMonths(index).toInstant().toEpochMilli();
    }
}
