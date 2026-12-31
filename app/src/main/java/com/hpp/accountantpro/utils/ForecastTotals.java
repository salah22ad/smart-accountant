package com.hpp.accountantpro.utils;

public final class ForecastTotals {
    public final long cash;
    private final int horizon;
    public long receipts,payments;
    private final long[] incoming,outgoing;

    public long incoming(int day){return incoming[day];}
    public long outgoing(int day){return outgoing[day];}
    public long[] closingBalances(){
        long[] balances=new long[horizon+1];
        long balance=cash;
        for(int i=0;i<=horizon;i++){
            balance=Math.subtractExact(Math.addExact(balance,incoming[i]),outgoing[i]);
            balances[i]=balance;
        }
        return balances;
    }

    public ForecastTotals(long cash,int horizon){
        this.cash=cash;
        this.horizon=horizon;
        incoming=new long[horizon+1];
        outgoing=new long[horizon+1];
    }

    public boolean include(DebtAging.Part part,boolean supplier){
        if(part.due<=0 || part.days>0 || part.days < -horizon) return false;
        long[] daily=supplier?outgoing:incoming;
        daily[-part.days]=Math.addExact(daily[-part.days],part.cents);
        if(supplier) payments=Math.addExact(payments,part.cents);
        else receipts=Math.addExact(receipts,part.cents);
        return true;
    }

    public long projected(){return Math.subtractExact(Math.addExact(cash,receipts),payments);}
}
