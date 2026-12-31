package com.hpp.accountantpro.accounting;

import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class LotIssueTest {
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
}
