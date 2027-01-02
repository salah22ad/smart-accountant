package com.hpp.accountantpro.accounting;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class LotIssueTest {
    @Test public void linkedReturnsRequireUnambiguousSource() {
        var first=new com.hpp.accountantpro.data.entities.StockMovement();
        first.storeId="s"; first.productId="p"; first.movementType="SALE";
        first.lotCode="A"; first.lotExpiry="2027-01-01";
        var rows=new ArrayList<com.hpp.accountantpro.data.entities.StockMovement>();
        rows.add(first);
        assertEquals("A",LotIssue.source(rows,"p","s","SALE").code);
        assertNull(LotIssue.source(rows,"p","other","SALE"));
        assertNull(LotIssue.source(rows,"p","s","PURCHASE"));
        var second=new com.hpp.accountantpro.data.entities.StockMovement();
        second.storeId="s"; second.productId="p"; second.movementType="SALE";
        rows.add(second);
        assertNull(LotIssue.source(rows,"p","s","SALE"));
        second.lotCode="B"; second.lotExpiry=first.lotExpiry;
        assertNull(LotIssue.source(rows,"p","s","SALE"));
        second.lotCode="A";
        assertEquals("A",LotIssue.source(rows,"p","s","SALE").code);
    }

    @Test public void quarantinedUnitsNeverFillSales() {
        assertTrue(LotIssue.canIssue(10,6,6,4,false));
        assertFalse(LotIssue.canIssue(10,6.01,6,4,false));
        assertFalse(LotIssue.canIssue(10,1,0,0,true));
        assertTrue(LotIssue.canIssue(10,3,3,0,true));
        assertFalse(LotIssue.canIssue(10,4,3,0,true));
        assertFalse(LotIssue.canIssue(2,3,4,1,true));
        assertTrue(LotIssue.canIssue(0,1,0,0,false));
    }

    @Test public void expiryIncludesTheWholePrintedDay() {
        long expiry=java.time.Instant.parse("2027-01-01T00:00:00Z").toEpochMilli();
        long midnight=java.time.Instant.parse("2027-01-01T21:00:00Z").toEpochMilli();
        assertEquals(0,com.hpp.accountantpro.utils.StockAuditHelper.daysUntilExpiry(expiry,midnight-1));
        assertEquals(-1,com.hpp.accountantpro.utils.StockAuditHelper.daysUntilExpiry(expiry,midnight));
    }

    private LotIssue lot(String code,double qty) {
        LotIssue lot=new LotIssue();
        lot.code=code;
        lot.expiry="2027-03-01";
        lot.available=qty;
        return lot;
    }

    @Test public void splitAndLeaveUntrackedRemainder() {
        List<String> rows=new ArrayList<>();
        LotIssue.issue(Arrays.asList(lot("A",2),lot("B",3)),7,1,
                (code,date,q,b)->rows.add(code+"/"+q+"/"+b));
        assertEquals(Arrays.asList("A/2.0/6.0","B/3.0/3.0","null/2.0/1.0"),rows);
    }

    @Test public void partialLotStopsAndPreservesCostBasis() {
        List<Double> quantities=new ArrayList<>();
        LotIssue.issue(Arrays.asList(lot("A",2),lot("B",3)),1.5,5,
                (code,date,q,b)->{
                    assertEquals("A",code);
                    assertEquals("2027-03-01",date);
                    assertEquals(5,b,0);
                    quantities.add(q);
                });
        assertEquals(Collections.singletonList(1.5),quantities);
    }
    @Test public void fullLinkedReturnPreservesLotsAndDeductsEarlierReturns(){
        var a=new com.hpp.accountantpro.data.entities.StockMovement();
        var b=new com.hpp.accountantpro.data.entities.StockMovement();
        var prev=new com.hpp.accountantpro.data.entities.StockMovement();
        for(var row:Arrays.asList(a,b,prev)){
            row.storeId="s";row.productId="p";row.movementType="SALE";
            row.lotCode="A";row.lotExpiry="2027-01-01";
        }
        a.quantityOut=4;b.quantityOut=6;b.lotCode="B";
        prev.quantityIn=1;prev.movementType="SALES_RETURN";
        var original=Arrays.asList(a,b);
        var returned=Arrays.asList(prev);
        var result=LotIssue.fullReturn(original,returned,"p","s","SALE",9);
        assertEquals(2,result.size());
        assertEquals(3,result.get(0).available,0);
        assertEquals(6,result.get(1).available,0);
        assertTrue(LotIssue.fullReturn(original,returned,"p","s","SALE",7).isEmpty());
        assertTrue(LotIssue.fullReturn(original,returned,"p","other","SALE",9).isEmpty());
        a.movementType=b.movementType="PURCHASE";
        a.quantityIn=4;b.quantityIn=6;prev.quantityOut=2;
        assertEquals(2,LotIssue.fullReturn(original,returned,"p","s","PURCHASE",8).size());
        prev.lotCode=null;
        assertTrue(LotIssue.fullReturn(original,returned,"p","s","PURCHASE",8).isEmpty());
    }
}
