package com.hpp.accountantpro.utils;

public final class PerformanceMetrics {
    private double prior,sales,cost,profit,invoices,returns;
    private int count;

    public void ledger(String code,double before,double current){
        profit+=current;
        if(code==null) return;
        if(code.startsWith(AccountConstants.CODE_SALES_REVENUE) ||
                code.startsWith(AccountConstants.CODE_SERVICE_REVENUE) ||
                code.startsWith(AccountConstants.CODE_SALES_RETURNS) ||
                code.startsWith(AccountConstants.CODE_SALES_DISCOUNT)){
            prior+=before;
            sales+=current;
        }
        if(code.startsWith(AccountConstants.CODE_COGS)) cost-=current;
    }

    public void document(boolean refund,double value){
        if(refund) returns+=value;
        else { invoices+=value; count++; }
    }

    private static Double ratio(double value,double base){
        return base>=0.005?100*value/base:null;
    }

    public Double grossMargin(){return ratio(sales-cost,sales);}
    public Double netMargin(){return ratio(profit,sales);}
    public Double growth(){return ratio(sales-prior,prior);}
    public Double returnRate(){return ratio(returns,invoices);}
    public Double average(){return count>0?invoices/count:null;}
}
