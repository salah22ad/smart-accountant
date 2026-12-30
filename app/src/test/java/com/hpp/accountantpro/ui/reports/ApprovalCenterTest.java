package com.hpp.accountantpro.ui.reports;

import org.junit.Test;
import static org.junit.Assert.*;

public class ApprovalCenterTest {
    @Test public void pendingPeriodStopsCountingAtExpiryOrRemoval(){
        assertFalse(ApprovalCenter.livePeriod(null,100));
        assertTrue(ApprovalCenter.livePeriod(101L,100));
        assertFalse(ApprovalCenter.livePeriod(100L,100));
        assertFalse(ApprovalCenter.livePeriod(99L,100));
    }
}
