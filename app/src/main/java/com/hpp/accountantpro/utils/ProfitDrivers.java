package com.hpp.accountantpro.utils;

/** Mid-period assortment changes stay separate from like-for-like price changes. */
public final class ProfitDrivers {
    private double quantity,price,mix,cost,discount,returns,expenses;
    private long change;
    public void product(double beforeQty,double afterQty,double beforeAmount,double afterAmount){
        if(beforeQty<=0 || afterQty<=0){
            mix+=afterAmount-beforeAmount;
            return;
        }
        double baseline=beforeAmount/beforeQty;
        quantity+=(afterQty-beforeQty)*baseline;
        price+=afterAmount-afterQty*baseline;
    }
    public void ledger(String code,double prior,double current){
        double delta=current-prior;
        change+=Math.round(current*100)-Math.round(prior*100);
        if(code==null)return;
        if(code.startsWith(AccountConstants.CODE_COGS))cost+=delta;
        else if(code.startsWith(AccountConstants.CODE_SALES_DISCOUNT))discount+=delta;
        else if(code.startsWith(AccountConstants.CODE_SALES_RETURNS))returns+=delta;
        else if(code.startsWith(AccountConstants.CODE_EXPENSES))expenses+=delta;
    }
    public double[] values(){
        double[] effects={quantity,price,mix,discount,returns,cost,expenses,0};
        long remaining=change;
        for(int i=0;i<effects.length-1;i++){
            long cents=Math.round(effects[i]*100);
            effects[i]=cents/100d;
            remaining-=cents;
        }
        effects[effects.length-1]=remaining/100d;
        return effects;
    }
}
