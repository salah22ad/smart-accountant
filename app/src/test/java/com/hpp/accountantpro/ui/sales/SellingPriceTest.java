package com.hpp.accountantpro.ui.sales;
import org.junit.Test;
import static org.junit.Assert.*;

public class SellingPriceTest {
    @Test public void contractListUnitAndCurrency(){
        var map=new java.util.HashMap<String,Object>();
        String item=PriceBook.item("p","box",12,"YER");
        map.put(PriceBook.key("customer","client"),"dealers");
        map.put(PriceBook.key("list","dealers",item),8000L);
        map.put(PriceBook.key("contract","client",item),7500L);
        double[] special=PriceBook.resolve(map,"client",item);
        assertArrayEquals(new double[]{75,80},special,0);
        assertEquals(75,SellingPrice.choose(150,120,special,"TCLGB",()->90d,()->110d).amount,0);
        assertEquals(80,SellingPrice.choose(150,120,special,"LTCGB",()->90d,()->110d).amount,0);
        assertEquals("TCLGB",SellingPrice.order("TTTTT",false));
        assertEquals(0,PriceBook.resolve(map,"other",item)[0],0);
        assertEquals(0,PriceBook.resolve(map,"client",PriceBook.item("p","box",6,"YER"))[0],0);
        assertEquals(0,PriceBook.resolve(map,"client",PriceBook.item("p","box",12,"USD"))[1],0);
    }
    @Test public void priorityAndFallback(){
        assertEquals(95,SellingPrice.choose(150,120,false,()->95d,()->110d).amount,0);
        assertEquals(120,SellingPrice.choose(150,120,true,()->{throw new AssertionError();},()->110d).amount,0);
        assertEquals(120,SellingPrice.choose(150,120,false,()->null,()->110d).amount,0);
        assertEquals(110,SellingPrice.choose(150,0,true,()->null,()->110d).amount,0);
        assertEquals(150,SellingPrice.choose(150,Double.NaN,true,()->null,()->null).amount,0);
        assertEquals(0,SellingPrice.choose(150,120,false,()->0d,()->110d).amount,0);
    }
}
