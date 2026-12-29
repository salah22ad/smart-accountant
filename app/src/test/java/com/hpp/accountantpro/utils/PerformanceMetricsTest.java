package com.hpp.accountantpro.utils;

import org.junit.Test;
import static org.junit.Assert.*;

public class PerformanceMetricsTest {
    @Test public void marginsAndGrowth(){
        PerformanceMetrics m=new PerformanceMetrics();
        assertNull(m.growth());
        assertNull(m.average());
        assertNull(m.returnRate());
        m.ledger("410101",80,120);
        m.ledger("4103",0,-15);
        m.ledger("4104",0,-5);
        m.ledger("5101",0,-60);
        m.ledger("5201",0,-20);
        m.document(false,80);
        m.document(false,40);
        m.document(true,15);
        assertEquals(40,m.grossMargin(),0.001);
        assertEquals(20,m.netMargin(),0.001);
        assertEquals(25,m.growth(),0.001);
        assertEquals(12.5,m.returnRate(),0.001);
        assertEquals(60,m.average(),0.001);
    }
}
