package com.hpp.accountantpro.utils;
import static org.junit.Assert.*;
import org.junit.Test;

public class PayrollMathTest {
    @Test public void salaryAndPriorDebits(){
        assertArrayEquals(new long[]{105000,80000},PayrollMath.totals(100000,5000,1000,500,1500,20000,5000));
        assertEquals(0,PayrollMath.totals(100,0,0,0,0,100,0)[1]);
    }
    @Test public void validateMoney(){
        assertEquals(12345,PayrollMath.cents("١٢٣٫٤٥"));
        for(String s:new String[]{"-1","0.001","1e4","1,000","NaN"})
            assertThrows(IllegalArgumentException.class,()->PayrollMath.cents(s));
        assertThrows(IllegalArgumentException.class,()->PayrollMath.totals(100,0,0,0,0,101,0));
    }
}
