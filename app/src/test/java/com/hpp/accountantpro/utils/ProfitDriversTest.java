package com.hpp.accountantpro.utils;
import static org.junit.Assert.*;
import org.junit.Test;
public class ProfitDriversTest {
    @Test public void priceAndVolumeBridgeToLedger(){
        var d=new ProfitDrivers();
        d.product(10,12,100,144);
        d.product(0,5,0,50);
        d.product(3,0,30,0);
        d.ledger("410101",130,194);
        d.ledger("410401",-1,-6);
        d.ledger("410301",-8,-4);
        d.ledger("510101",-40,-70);
        d.ledger("5201",-2,-4);
        d.ledger("420101",0,3);
        assertArrayEquals(new double[]{20,24,20,-5,4,-30,-2,3},d.values(),.0001);
    }
    @Test public void incompleteDetailsAreNotInvented(){
        var d=new ProfitDrivers();
        d.ledger("410101",100,10);
        assertEquals(-90,d.values()[7],0);
    }
}
