package com.hpp.accountantpro.ui.sales;
import org.junit.Test;
import static org.junit.Assert.*;
public class LotDateTest {
    @Test public void dates(){
        assertTrue(LotSheet.validDate("2028-02-29"));
        assertFalse(LotSheet.validDate("2027-02-29"));
        assertFalse(LotSheet.validDate("2027-04-31"));
        assertFalse(LotSheet.validDate("2027-4-1"));
    }
}
