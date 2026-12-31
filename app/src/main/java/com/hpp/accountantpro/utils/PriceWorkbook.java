package com.hpp.accountantpro.utils;

import java.io.InputStream;
import java.util.*;

public final class PriceWorkbook {
    public final String list,barcode;
    public final long cents;
    public final int row;
    private PriceWorkbook(String[] values,int number){
        list=values[0];
        barcode=values[1];
        cents=PayrollMath.cents(values[2]);
        row=number;
        if(list.isEmpty() || list.length()>64 || barcode.isEmpty() || cents<=0)
            throw new IllegalArgumentException();
    }

    public static List<PriceWorkbook> read(InputStream stream)throws Exception{
        Set<List<String>> unique=new HashSet<>();
        return ProductWorkbook.readRows(stream,new String[]{"القائمة","الباركود","السعر"},
                new String[]{"List","Barcode","Price"},50,2,(values,n)->{
                    PriceWorkbook line=new PriceWorkbook(values,n);
                    if(!unique.add(Arrays.asList(line.list,line.barcode)))throw new IllegalArgumentException();
                    return line;
                });
    }
}
