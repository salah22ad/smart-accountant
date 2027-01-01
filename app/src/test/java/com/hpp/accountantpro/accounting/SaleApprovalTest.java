package com.hpp.accountantpro.accounting;

import org.junit.Test;
import static org.junit.Assert.*;

public class SaleApprovalTest {
    @Test public void creditLimitOnlyWhenDebtIncreases(){
        assertFalse(SaleApproval.overCredit(500,0,100));
        assertFalse(SaleApproval.overCredit(500,100,0));
        assertFalse(SaleApproval.overCredit(80,20,100));
        assertFalse(SaleApproval.overCredit(-20,120,100));
        assertTrue(SaleApproval.overCredit(80,20.01,100));
    }
}
