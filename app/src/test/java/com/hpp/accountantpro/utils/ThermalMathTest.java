package com.hpp.accountantpro.utils;

import org.junit.Test;
import static org.junit.Assert.*;

public class ThermalMathTest {
    @Test public void customerCanMoveFromDebitToCredit() {
        assertEquals(650,200+ThermalMath.movement("SALES",850,400),0.001);
        assertEquals(-50,100+ThermalMath.movement("SALES",450,600),0.001);
        assertEquals(0,ThermalMath.movement("SALES",850,850),0.001);
    }
    @Test public void suppliersAndReturnsUseLedgerSigns() {
        assertEquals(-650,-200+ThermalMath.movement("PURCHASE",850,400),0.001);
        assertEquals(450,ThermalMath.movement("PURCHASE_RETURN",850,400),0.001);
        assertEquals(-450,ThermalMath.movement("SALES_RETURN",850,400),0.001);
    }
    @Test public void firstColumnMirrorsAcrossPaper() {
        for (int width:new int[]{384,576}) {
            int end=(width-16)*34/100;
            assertEquals(8,ThermalMath.columnStart(width,0,end,false));
            assertEquals(width-8,ThermalMath.columnStart(width,0,end,true)+end);
        }
    }
}
