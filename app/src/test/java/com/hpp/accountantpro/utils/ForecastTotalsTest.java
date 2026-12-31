package com.hpp.accountantpro.utils;

import org.junit.Test;
import java.time.*;
import java.util.Collections;
import static org.junit.Assert.*;

public class ForecastTotalsTest {
    private static final ZoneId ZONE=ZoneId.systemDefault();
    private static final LocalDate TODAY=LocalDate.of(2026,12,29);
    private DebtAging.Part due(int days,double amount,double balance){
        var m=new DebtAging.Movement();
        m.due=TODAY.plusDays(days).atStartOfDay(ZONE).toInstant().toEpochMilli();
        m.amount=amount;
        return new DebtAging(Collections.singletonList(m),balance,
                TODAY.atStartOfDay(ZONE).toInstant().toEpochMilli()).parts.get(0);
    }
    @Test public void shortfallBeforeCollection(){
        var f=new ForecastTotals(10000,3);
        f.include(due(1,140,140),true);
        f.include(due(3,200,200),false);
        assertArrayEquals(new long[]{10000,-4000,-4000,16000},f.closingBalances());
        assertEquals(f.projected(),f.closingBalances()[3]);
    }
    @Test public void separatesPastAndUnknown(){
        var f=new ForecastTotals(50000,7);
        assertTrue(f.include(due(0,200,200),false));
        assertTrue(f.include(due(7,350,350),true));
        assertFalse(f.include(due(8,999,999),true));
        assertFalse(f.include(due(-1,999,999),false));
        assertFalse(f.include(due(2,100,90),false));
        assertEquals(35000,f.projected());
    }
}
