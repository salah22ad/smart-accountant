package com.hpp.accountantpro.sync;

import static org.junit.Assert.*;
import org.junit.Test;

public class PeriodBoundaryTest {
    @Test public void adenNewYearAndReopening(){
        long until=java.time.Instant.parse("2026-12-31T21:00:00Z").toEpochMilli();
        assertTrue(PeriodLock.closed(until-1,until));
        assertFalse(PeriodLock.closed(until,until));
        assertFalse(PeriodLock.closed(until+1,until));
        assertFalse(PeriodLock.closed(until-1,0));
    }
}
