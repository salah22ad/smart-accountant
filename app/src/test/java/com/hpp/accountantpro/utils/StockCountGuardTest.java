package com.hpp.accountantpro.utils;

import org.junit.Test;
import static org.junit.Assert.*;
import static com.hpp.accountantpro.utils.StockAuditHelper.matchesCount;

public class StockCountGuardTest {
    @Test public void expiryWindowEndsAtLocalMidnight(){
        long now=java.time.Instant.parse("2027-01-01T09:00:00Z").toEpochMilli();
        assertEquals(30, StockAuditHelper.DEFAULT_WARN_DAYS);
        for(int days:new int[]{1,7,30,365}){
            long end=StockAuditHelper.expiryThresholdMillis(now,days);
            assertEquals(days,StockAuditHelper.daysUntilExpiry(end,now));
            assertEquals(days+1,StockAuditHelper.daysUntilExpiry(end+1,now));
        }
    }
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
