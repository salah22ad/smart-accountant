package com.hpp.accountantpro.utils;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class ReorderMathTest {
    @Test public void deliveryAndReserve(){
        assertEquals(180,ReorderMath.quantity(600,60,5));
        assertEquals(0,ReorderMath.quantity(600,300,5));
        assertEquals(243,ReorderMath.quantity(600,-3,5));
        assertEquals(1,ReorderMath.quantity(1,0,5));
    }
    @Test(expected=IllegalArgumentException.class) public void badLead(){
        ReorderMath.quantity(600,60,0);
    }
}
