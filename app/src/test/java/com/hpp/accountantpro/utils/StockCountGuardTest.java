package com.hpp.accountantpro.utils;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.hpp.accountantpro.utils.StockAuditHelper.matchesCount;

public class StockCountGuardTest {
    @Test public void staleCountCannotApplyTheSameDifferenceTwice() {
        assertTrue(matchesCount(10,8,25,10,25));
        assertFalse(matchesCount(10,8,25,8,25));
        assertFalse(matchesCount(10,8,25,9,25));
        assertFalse(matchesCount(10,8,25,10,26));
    }
    @Test public void rejectInvalidQuantityAndCost() {
        assertFalse(matchesCount(5,-1,1,5,1));
        assertFalse(matchesCount(5,Double.NaN,1,5,1));
        assertFalse(matchesCount(5,2,Double.POSITIVE_INFINITY,5,1));
        assertTrue(matchesCount(-1,0,1,-1,1));
    }
}
