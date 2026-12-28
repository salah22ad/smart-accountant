package com.hpp.accountantpro.utils;

import static org.junit.Assert.*;
import org.junit.Test;

public class CommissionMathTest {
    @Test public void basisAndArabicDecimals() {
        assertEquals("3.75",CommissionMath.estimate(200,50,true,"٢٫٥").toPlainString());
        assertEquals("5.00",CommissionMath.estimate(200,50,false,"2.5").toPlainString());
    }

    @Test public void floorAndRoundOnce() {
        assertEquals("0.00",CommissionMath.estimate(10,20,true,"10").toPlainString());
        assertEquals("0.01",CommissionMath.estimate(1,0,true,"0.5").toPlainString());
    }

    @Test public void rejectInvalidRates() {
        for(String rate:new String[]{"","-1","100.01","NaN","1e2","1.0.5"})
            assertNull(CommissionMath.estimate(200,50,true,rate));
    }
}
