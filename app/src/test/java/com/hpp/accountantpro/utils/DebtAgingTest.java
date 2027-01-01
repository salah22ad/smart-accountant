package com.hpp.accountantpro.utils;

import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
import java.time.*;

public class DebtAgingTest {
    final LocalDate today = LocalDate.of(2026,12,28);
    final long now = date(0);
    long date(int age) { return today.minusDays(age).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(); }
    DebtAging.Movement movement(String source, int days, double amount, String target) {
        DebtAging.Movement m = new DebtAging.Movement();
        m.source=source; m.target=target; m.amount=amount; m.due=date(days);
        return m;
    }
    @Test public void reminderExcludesFutureAndUnmatched(){
        var rows=Arrays.asList(movement("past",61,100,null),movement("today",0,25.5,null),
                movement("future",-1,200,null),movement(null,0,-15,"past"));
        var a=new DebtAging(rows,310.5,now);
        assertEquals(11050,a.reminderCents(-1));
        assertEquals(8500,a.reminderCents(2));
        assertEquals(2550,a.reminderCents(0));
        assertEquals(0,a.reminderCents(DebtAging.FUTURE));
        assertEquals(0,new DebtAging(rows,400,now).reminderCents(-1));
    }
    @Test public void separateTodayFromLateFilters(){
        var a=new DebtAging(Arrays.asList(movement("today",0,12,null),movement("d1",1,30,null),
                movement("d30",30,65,null),movement("d31",31,10,null)),117,now);
        assertEquals(1200,a.reminderCents(DebtAging.TODAY));
        assertEquals(9500,a.reminderCents(DebtAging.LATE_1_30));
        assertEquals(95,a.amount(DebtAging.LATE_1_30),0);
        assertEquals(107,a.amount(0),0);
    }
    @Test public void linkedThenOldest() {
        DebtAging a = new DebtAging(Arrays.asList(movement("b",30,100,null),movement("a",61,100,null),
                movement(null,0,-45.25,null),movement(null,0,-30,"b")),124.75,now);
        assertEquals(54.75,a.amount(2),0);
        assertEquals(70,a.amount(0),0);
        assertEquals(124.75,a.amount(-1),0);
    }
    @Test public void separateTodayAndUnmatched(){
        int[] ages={-1,0,1,30,31,60,61};
        int[] segments={0,1,2,2,3,3,4};
        for(int i=0;i<ages.length;i++){
            DebtAging d=new DebtAging(Collections.singletonList(movement("a",ages[i],20,null)),20,now);
            assertEquals(segments[i],DebtAging.segment(d.parts.get(0)));
        }
        assertEquals(5,DebtAging.segment(new DebtAging(Collections.emptyList(),25,now).parts.get(0)));
    }

    @Test public void boundaries() {
        DebtAging a = new DebtAging(Arrays.asList(movement("a",31,10,null),movement("b",60,20,null),
                movement("c",-1,50,null)),80,now);
        assertEquals(30,a.amount(1),0);
        assertEquals(50,a.amount(DebtAging.FUTURE),0);
    }
    @Test public void incompleteLedger() {
        DebtAging a = new DebtAging(Collections.singletonList(movement("a",80,300,null)),5,now);
        assertEquals(5,a.amount(DebtAging.UNKNOWN),0);
        assertEquals(0,a.amount(2),0);
    }
    @Test public void manualSplitIsExactAndDoesNotChangePartnerNet(){
        var pay=movement(null,0,-30,null);
        pay.split="recent=1700;old=1300";
        var aging=new DebtAging(Arrays.asList(movement("old",50,60,null),
                movement("recent",1,20,null),pay),50,now);
        assertEquals(Long.valueOf(4700),aging.openInvoices().get("old"));
        assertEquals(Long.valueOf(300),aging.openInvoices().get("recent"));
        for(String invalid:Arrays.asList("old=100","old=0","old=1500;old=1500","old=-9","old=NaN"))
            assertTrue(DebtAging.decode(invalid,3000).isEmpty());
    }
}
