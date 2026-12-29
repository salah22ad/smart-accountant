package com.hpp.accountantpro.utils;

import java.util.List;

public final class CreditReview {
    public final int oldest;
    public final long overdue;
    public final boolean unknown;
    public final double limit;
    public CreditReview(List<DebtAging.Movement> moves,double balance,double limit,long now){
        this.limit=limit;
        int days=0;
        long late=0;
        boolean uncertain=false;
        if(balance>0.005){
            for(var part:new DebtAging(moves,balance,now).parts){
                if(part.bucket==DebtAging.UNKNOWN) uncertain=true;
                else if(part.days>0){
                    days=Math.max(days,part.days);
                    late=Math.addExact(late,part.cents);
                }
            }
        }
        unknown=uncertain;
        oldest=days;
        overdue=late;
    }
    public int level(double projected){
        if(oldest>60 || (limit>0 && projected>limit)) return 2;
        if(unknown || overdue>0 || (limit>0 && projected>=limit*0.8)) return 1;
        return 0;
    }
}
