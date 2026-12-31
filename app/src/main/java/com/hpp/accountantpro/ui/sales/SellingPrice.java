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
        return choose(retail,wholesale,new double[2],listFirst?"TLCGB":"TCLGB",customer,general);
    }
    static String order(String value,boolean listFirst){
        if(value!=null && value.length()==5 && value.chars().distinct().count()==5
                && value.chars().allMatch(c->"TCLGB".indexOf(c)>=0))return value;
        return listFirst?"TLCGB":"TCLGB";
    }

    static SellingPrice choose(double retail,double wholesale,double[] special,String priority,
                               Supplier<Double> customer,Supplier<Double> general){
        for(char source:order(priority,false).toCharArray()){
            Double price;
            switch(source){
                case 'T':if(special[0]>0)return new SellingPrice(special[0],R.string.price150_contract);break;
                case 'C':price=customer.get();
                    if(price!=null)return new SellingPrice(price,R.string.last_customer);break;
                case 'L':
                    if(special[1]>0)return new SellingPrice(special[1],R.string.price150_list);
                    if(Double.isFinite(wholesale) && wholesale>0)return new SellingPrice(wholesale,R.string.sell_price_wholesale);
                    break;
                case 'G':price=general.get();
                    if(price!=null)return new SellingPrice(price,R.string.last_product);break;
                case 'B':return retail(retail);
            }
        }
        return retail(retail);
    }
}
