package com.hpp.accountantpro.ui.reports;

import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class ExpiryFilterTest {
    private static boolean matches(String day,int index,boolean unknown){
        List<String> options=Arrays.asList("all","expired","soon","later","2027-01-31");
        if(unknown)options=Arrays.asList("all","expired","soon","later","unknown","2027-01-31");
        return ExpiryFilter.matches(day,index,unknown,options,"2027-01-01","2027-01-31");
    }

    @Test public void todayAndDayThirtyAreIncluded(){
        assertTrue(matches("2026-12-31",1,false));
        assertFalse(matches("2027-01-01",1,false));
        assertTrue(matches("2027-01-01",2,false));
        assertTrue(matches("2027-01-31",2,false));
        assertTrue(matches("2027-02-01",3,false));
    }

    @Test public void missingDatesStaySeparateFromExactDates(){
        assertTrue(matches("",0,true));
        assertFalse(matches("",1,true));
        assertTrue(matches("",4,true));
        assertFalse(matches("2027-01-31",4,true));
        assertTrue(matches("2027-01-31",5,true));
        assertTrue(matches("2027-01-31",4,false));
        assertFalse(matches("2027-02-01",4,false));
    }
}
