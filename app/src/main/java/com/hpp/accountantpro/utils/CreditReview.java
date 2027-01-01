package com.hpp.accountantpro.utils;

import java.util.List;

public final class CreditReview {
    public static final class History {
        private final java.util.Set<String> dated=new java.util.HashSet<>(),late=new java.util.HashSet<>();
        private final PerformanceMetrics metrics=new PerformanceMetrics();
        public Long first;
        public void receipt(String invoice,long issued,long paid,long due,double amount){
            if(invoice==null || invoice.isEmpty() || issued<=0 || paid<issued || !(amount>0))return;
            metrics.collection(day(paid)-day(issued),amount);
            if(due<=0 || due<issued)return;
            dated.add(invoice);
            if(day(paid)>day(due))late.add(invoice);
        }
        private static long day(long ms){
            return java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay();
        }
        public Double days(){return metrics.collectionDays();}
        public int dated(){return dated.size();}
        public int late(){return late.size();}
        public boolean repeatDelay(){return late.size()>=2;}
    }

    public final History history;
    public final int oldest;
    public final long overdue;
    public final boolean unknown;
    public final double limit;
    public CreditReview(List<DebtAging.Movement> moves,double balance,double limit,long now){
        this(moves,balance,limit,now,new History());
    }
    public CreditReview(List<DebtAging.Movement> moves,double balance,double limit,long now,History history){
        this.history=history;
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
    public boolean hasOverdueBalance(){
        return overdue>0;
    }

    public int level(double projected){
        if(oldest>60 || (limit>0 && projected>limit)) return 2;
        if(history.repeatDelay() || unknown || overdue>0 || (limit>0 && projected>=limit*0.8)) return 1;
        return 0;
    }
}
