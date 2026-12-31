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
    @Test public void monthEndsDoNotDrift(){
        var f=new ForecastTotals(50000,60);
        var dates=f.monthly(LocalDate.of(2028,1,31),31,10001);
        assertEquals(java.util.Arrays.asList(LocalDate.of(2028,1,31),LocalDate.of(2028,2,29),LocalDate.of(2028,3,31)),dates);
        assertEquals(30003,f.planned);
        assertEquals(19997,f.closingBalances()[60]);
        assertEquals(f.projected(),f.closingBalances()[60]);
    }
    @Test public void excludesPastAndFutureCommitments(){
        var f=new ForecastTotals(0,7);
        assertTrue(f.monthly(TODAY,28,1000).isEmpty());
        assertEquals(1,f.monthly(TODAY,5,1200).size());
        assertEquals(-1200,f.projected());
    }
    @Test public void scenariosPreserveDuesAndReconcile(){
        var f=new ForecastTotals(100,7);
        f.include(due(0,0.01,0.01),false);
        f.include(due(1,0.01,0.01),false);
        f.include(due(2,1,1),true);
        f.monthly(TODAY,31,50);
        assertEquals(-49,f.scenario(50).projected());
        assertEquals(-50,f.scenario(0).projected());
        assertEquals(-48,f.projected());
        for(int rate=0;rate<=100;rate++){
            var s=f.scenario(rate);
            assertEquals(s.projected(),s.closingBalances()[7]);
            assertEquals(150,s.payments);
            assertEquals(50,s.planned);
        }
    }
    @Test(expected=IllegalArgumentException.class) public void rejectsExcessRate(){
        new ForecastTotals(0,7).scenario(101);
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
