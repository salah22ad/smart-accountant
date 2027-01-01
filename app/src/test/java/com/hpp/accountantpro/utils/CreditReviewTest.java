package com.hpp.accountantpro.utils;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class CreditReviewTest {
    @Test public void splitPaymentCountsOnceAndUnknownDueIsNotLate(){
        var history=new CreditReview.History();
        long day=86400000L;
        history.receipt("a",day,5*day,2*day,25);
        history.receipt("a",day,9*day,2*day,75);
        assertEquals(7,history.days(),.001);
        history.receipt("instalment",day,8*day,0,20);
        assertEquals(1,history.late());
        assertEquals(1,history.dated());
        assertFalse(history.repeatDelay());
        history.receipt("b",day,4*day,day,20);
        assertEquals(1,new CreditReview(Collections.emptyList(),0,100,day*10,history).level(20));
    }
    @Test public void oldBalanceSurvivesNewSale(){
        long now=System.currentTimeMillis();
        var old=new DebtAging.Movement();
        old.source="old"; old.amount=100; old.due=now-90*86400000L;
        var recent=new DebtAging.Movement();
        recent.source="new"; recent.amount=5; recent.due=now;
        var review=new CreditReview(Arrays.asList(old,recent),105,0,now);
        assertEquals(2,review.level(105));
        assertEquals(10000,review.overdue);
        var pay=new DebtAging.Movement();
        pay.target="old"; pay.amount=-100;
        var cleared=new CreditReview(Arrays.asList(old,recent,pay),5,100,now);
        assertEquals(0,cleared.level(5));
        assertEquals(1,cleared.level(80));
        assertEquals(2,cleared.level(101));
        assertTrue(new CreditReview(Collections.emptyList(),5,100,now).unknown);
    }
    @Test public void onlyOutstandingPastDueAmountsShowArrears(){
        long now=System.currentTimeMillis(),day=86400000L;
        var invoice=new DebtAging.Movement();
        invoice.source="sale";
        invoice.amount=700;
        var rows=Collections.singletonList(invoice);
        for(long due:new long[]{now,now+day}){
            invoice.due=due;
            assertFalse(new CreditReview(rows,700,500,now).hasOverdueBalance());
        }
        invoice.due=now-day;
        assertTrue(new CreditReview(rows,700,0,now).hasOverdueBalance());
        assertFalse(new CreditReview(rows,0,0,now).hasOverdueBalance());
        assertFalse(new CreditReview(Collections.emptyList(),700,0,now).hasOverdueBalance());
    }
}
