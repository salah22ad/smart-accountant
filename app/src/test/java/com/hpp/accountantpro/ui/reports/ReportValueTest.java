package com.hpp.accountantpro.ui.reports;

import org.junit.Test;
import static org.junit.Assert.*;

public class ReportValueTest {
    @Test public void isolatesSignedAmountsWithoutChangingCodes(){
        assertArrayEquals(new String[]{"صافي الربح","-1,230.50"},ReportValue.field("صافي الربح -1,230.50"));
        assertArrayEquals(new String[]{"Cost","123"},ReportValue.field("Cost: 123"));
        assertNull(ReportValue.field("2026-12-31"));
        assertFalse(ReportValue.negative("INV-2026-001"));
        assertTrue(ReportValue.negative("−٨٠"));
    }
    @Test public void acceptsOnlyExplicitPercentages(){
        assertEquals(-2.88,ReportValue.percent("-2.88%"),0);
        assertEquals(150,ReportValue.percent("150٪"),0);
        assertNull(ReportValue.percent("2026-12"));
    }
}
