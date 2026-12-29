package com.hpp.accountantpro.utils;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class CreditReviewTest {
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
}
