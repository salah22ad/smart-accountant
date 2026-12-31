package com.hpp.accountantpro.ui.vouchers;

import org.junit.Test;
import static org.junit.Assert.*;

public class ExpenseScheduleTest {
    @Test public void cloudOccurrenceUsesAssignedVoucherId(){
        ExpenseSchedule s=new ExpenseSchedule();
        s.cloud=true; s.occurrenceId="voucher-a";
        assertEquals("voucher-a",s.occurrence());
        s.occurrenceId="voucher-b";
        assertEquals("voucher-b",s.occurrence());
    }
    @Test public void keepsAnchorAndIdentity(){
        ExpenseSchedule s=new ExpenseSchedule();
        s.id="rent";s.first="2028-01-31";s.interval=1;
        String key=s.occurrence();
        assertEquals(key,s.occurrence());
        s.index=1;
        assertNotEquals(key,s.occurrence());
        assertEquals("2028-02-29",s.due().toString());
        s.index=2;
        assertEquals("2028-03-31",s.due().toString());
        s.interval=0;
        assertEquals("2028-02-14",s.due().toString());
        s.interval=2;s.first="2028-02-29";s.index=1;
        assertEquals("2029-02-28",s.due().toString());
    }
}
