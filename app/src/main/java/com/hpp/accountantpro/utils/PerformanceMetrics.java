package com.hpp.accountantpro.utils;

public final class PerformanceMetrics {
    private double prior,sales,cost,profit,invoices,returns;
    private int count;
    private long assets,liabilities,openingStock,closingStock;

    public void openingBalance(String code,double value){
        if(code.startsWith(AccountConstants.CODE_INVENTORY))
            openingStock=Math.addExact(openingStock,Math.round(value*100));
    }

    public Double turnover(){
        if(openingStock<0 || closingStock<0 || cost<0) return null;
        double average=(openingStock+(double)closingStock)/200d;
        return average>0 ? cost/average : null;
    }

    public double openingInventory(){return openingStock/100d;}
    public double closingInventory(){return closingStock/100d;}
    public double netCost(){return cost;}

    public void balance(String code,double value){
        long cents=Math.round(value*100);
        if(code.startsWith(AccountConstants.CODE_INVENTORY))closingStock=Math.addExact(closingStock,cents);
        if(code.startsWith("11"))assets=Math.addExact(assets,cents);
        if(code.startsWith("21"))liabilities=Math.addExact(liabilities,cents);
    }
    public Double currentRatio(){return liabilities>0?(double)assets/liabilities:null;}
    public double workingCapital(){return Math.subtractExact(assets,liabilities)/100d;}
    public double currentAssets(){return assets/100d;}
    public double currentLiabilities(){return liabilities/100d;}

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
