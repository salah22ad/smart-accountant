package com.hpp.accountantpro.ui.sales;

import com.hpp.accountantpro.R;
import java.util.function.Supplier;

final class SellingPrice {
    final double amount;
    final int source;

    private SellingPrice(double amount,int source){
        this.amount=amount;
        this.source=source;
    }

    static SellingPrice retail(double price){
        return new SellingPrice(price,R.string.sell_price_retail);
    }

    static SellingPrice choose(double retail,double wholesale,boolean listFirst,
                               Supplier<Double> customer,Supplier<Double> general){
        boolean listed=Double.isFinite(wholesale) && wholesale>0;
        if(listFirst && listed)return new SellingPrice(wholesale,R.string.sell_price_wholesale);
        Double price=customer.get();
        if(price!=null)return new SellingPrice(price,R.string.last_customer);
        if(listed)return new SellingPrice(wholesale,R.string.sell_price_wholesale);
        price=general.get();
        return price==null?retail(retail):new SellingPrice(price,R.string.last_product);
    }
}
