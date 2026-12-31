package com.hpp.accountantpro.utils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

public final class CostAllocation {
    private CostAllocation(){}
    public static int equalWeight(int count,int index){
        if(count<1 || count>10 || index<0 || index>=count) throw new IllegalArgumentException();
        return 10000/count+(index<10000%count?1:0);
    }

    public static String key(String id,String type,String reference){
        if(reference!=null && !reference.isEmpty() && Arrays.asList("SALES","COGS","SALES_RETURN",
                "COGS_RETURN","PURCHASE","PURCHASE_RETURN").contains(type)) return "inv_"+reference;
        return "je_"+id;
    }

    // Difference of rounded cumulative shares conserves cents, even for negative amounts.
    public static Map<String,Long> split(long cents,Map<String,Integer> weights){
        Map<String,Long> out=new LinkedHashMap<>();
        if(weights.isEmpty()){
            out.put("",cents);
            return out;
        }
        int sum=0;
        long previous=0;
        for(var part:weights.entrySet()){
            int weight=part.getValue();
            if(part.getKey().trim().isEmpty() || weight<=0 || weight>10000-sum) throw new IllegalArgumentException();
            sum+=weight;
            long next=BigDecimal.valueOf(cents).multiply(BigDecimal.valueOf(sum,4))
                    .setScale(0,RoundingMode.HALF_UP).longValueExact();
            out.put(part.getKey(),next-previous);
            previous=next;
        }
        if(sum!=10000) throw new IllegalArgumentException();
        return out;
    }
}
