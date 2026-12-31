package com.hpp.accountantpro.utils;

import org.junit.Test;
import static org.junit.Assert.*;

public class PerformanceMetricsTest {
    @Test public void linkedReceiptsAndBreakEven(){
        var m=new PerformanceMetrics();
        assertNull(m.collectionDays());
        m.collection(10,100);m.collection(30,300);
        assertEquals(25,m.collectionDays(),0.001);
        m.ledger("410101",0,1000);m.ledger("510101",0,-600);
        assertEquals(1000,m.breakEven(300,100),0.001);
        assertNull(m.breakEven(300,400));
    }
    @Test public void liquidity(){
        PerformanceMetrics m=new PerformanceMetrics();
        m.balance("110101",500.15);
        m.balance("1201",800);
        assertNull(m.currentRatio());
        m.balance("210101",200.06);
        assertEquals(2.5,m.currentRatio(),0.0001);
        assertEquals(300.09,m.workingCapital(),0.0001);
        m.balance("2102",-201);
        assertNull(m.currentRatio());
    }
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
    @Test public void turnoverUsesInventoryOnlyAndNetCost(){
        PerformanceMetrics m=new PerformanceMetrics();
        assertNull(m.turnover());
        m.openingBalance("110401",100);
        m.openingBalance("1101",900);
        m.balance("1104",180);
        m.balance("110402",20);
        m.balance("1103",500);
        m.ledger("5101",-700,-350);
        m.ledger("510101",0,50);
        assertEquals(2,m.turnover(),0.000001);
        m.balance("1104",-201);
        assertNull(m.turnover());
    }

    @Test public void turnoverRejectsNetReturns(){
        PerformanceMetrics m=new PerformanceMetrics();
        m.balance("1104",100);
        assertEquals(0,m.turnover(),0);
        m.ledger("5101",0,10);
        assertNull(m.turnover());
    }
}
