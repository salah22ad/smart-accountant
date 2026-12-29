package com.hpp.accountantpro.utils;

public final class ForecastTotals {
    public final long cash;
    private final int horizon;
    public long receipts,payments;

    public ForecastTotals(long cash,int horizon){
        this.cash=cash;
        this.horizon=horizon;
    }

    public boolean include(DebtAging.Part part,boolean supplier){
        if(part.due<=0 || part.days>0 || part.days < -horizon) return false;
        if(supplier) payments=Math.addExact(payments,part.cents);
        else receipts=Math.addExact(receipts,part.cents);
        return true;
    }

    public long projected(){return Math.subtractExact(Math.addExact(cash,receipts),payments);}
}
