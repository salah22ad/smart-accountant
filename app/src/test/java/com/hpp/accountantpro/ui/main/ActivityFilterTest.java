package com.hpp.accountantpro.ui.main;

import static org.junit.Assert.*;
import org.junit.Test;
import com.hpp.accountantpro.ui.main.MainViewModel.ActivityItem;

public class ActivityFilterTest {
    @Test public void largeNumbersAndReservedCodes() {
        ActivityItem row = new ActivityItem("id",1,"sale","client",1,10000000);
        assertTrue(ActivityFilter.ALL.matches(row,"10,000,000",false));
        assertFalse(ActivityFilter.ALL.matches(row,",",false));
        for (String code : new String[]{" emp ","GUS","MAN"})
            assertFalse(com.hpp.accountantpro.utils.EmployeeCodeHelper.isAssignable(code));
    }
    @Test public void eachDocumentHasOneCategoryBesidesAll() {
        check(ActivityItem.TYPE_INVOICE,false,ActivityFilter.SALES);
        check(ActivityItem.TYPE_PURCHASE,false,ActivityFilter.PURCHASES);
        check(ActivityItem.TYPE_INVOICE,true,ActivityFilter.RETURNS);
        check(ActivityItem.TYPE_PURCHASE,true,ActivityFilter.RETURNS);
        check(ActivityItem.TYPE_RECEIPT,false,ActivityFilter.VOUCHERS);
        check(ActivityItem.TYPE_PAYMENT,false,ActivityFilter.VOUCHERS);
    }

    private void check(int kind,boolean reversed,ActivityFilter expected) {
        ActivityItem row = new ActivityItem("id",kind,"Sale","عميل",1,1234);
        row.isReturn = reversed;
        for (ActivityFilter f : ActivityFilter.values()) {
            assertEquals(f==ActivityFilter.ALL || f==expected,f.matches(row,"",false));
        }
        assertTrue(expected.matches(row,"عميل",true));
        assertTrue(expected.matches(row,"1,234",false));
        assertFalse(expected.matches(row,"1234",true));
    }
}
