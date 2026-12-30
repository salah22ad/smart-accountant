package com.hpp.accountantpro.ui.sales;
import org.junit.Test;
import static org.junit.Assert.*;

public class SellingPriceTest {
    @Test public void priorityAndFallback(){
        assertEquals(95,SellingPrice.choose(150,120,false,()->95d,()->110d).amount,0);
        assertEquals(120,SellingPrice.choose(150,120,true,()->{throw new AssertionError();},()->110d).amount,0);
        assertEquals(120,SellingPrice.choose(150,120,false,()->null,()->110d).amount,0);
        assertEquals(110,SellingPrice.choose(150,0,true,()->null,()->110d).amount,0);
        assertEquals(150,SellingPrice.choose(150,Double.NaN,true,()->null,()->null).amount,0);
        assertEquals(0,SellingPrice.choose(150,120,false,()->0d,()->110d).amount,0);
    }
}
