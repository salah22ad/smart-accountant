package com.hpp.accountantpro.accounting;
import org.junit.Test;
import static org.junit.Assert.*;
public class ReturnMathTest {
    @Test public void historicalCostBlendsIntoExistingStock() {
        assertEquals(90, ReturnMath.incomingCost(6,100,2,60),0);
        assertEquals(60, ReturnMath.incomingCost(0,100,2,60),0);
    }
    @Test public void invalidReturnLines() {
        assertTrue(ReturnMath.valid(2,100,200,12));
        assertFalse(ReturnMath.valid(2,100,100,12));
        assertFalse(ReturnMath.valid(Double.NaN,100,200,12));
        assertFalse(ReturnMath.valid(2,100,200,0));
    }
}
