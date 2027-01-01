package com.hpp.accountantpro.ui.reports;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class PendingSummaryTest {
    @Test public void everyKindCountedOnceIncludingShiftsAndMembers(){
        for(int i=0;i<13;i++){
            var types=new ArrayList<>(Collections.nCopies(13,0L));
            types.set(i,1L);
            var groups=PendingSummary.groups(types);
            assertEquals(1L,groups.stream().mapToLong(Long::longValue).sum());
            assertEquals(Long.valueOf(1),groups.get(i<4?0:i==4?1:2));
        }
    }
}
