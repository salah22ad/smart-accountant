package com.hpp.accountantpro.ui.base;

import com.hpp.accountantpro.ui.reports.MerchantReports;
import org.junit.Test;
import static org.junit.Assert.*;

public class ExperienceTest {
    @Test public void gridRespectsAvailableWidthAndFont() {
        assertEquals(1,WindowGrid.spans(360,320,3,1));
        assertEquals(2,WindowGrid.spans(740,320,3,1));
        assertEquals(1,WindowGrid.spans(740,320,3,1.6f));
        assertEquals(5,WindowGrid.spans(820,155,5,1));
    }
    @Test public void merchantCatalogAndDetailsAgree() {
        for (String type : new String[]{"TRIAL_BALANCE","OPEN_JOURNALS","BALANCE_SHEET","VAT_REPORT","OPEN_STOCK_CARD"})
            assertNull(MerchantReports.labels(type));
        for (String type : new String[]{"SALES_ITEM","PURCHASE_ITEM","STOCK_LOW","INCOME_STATEMENT"})
            assertNotNull(MerchantReports.labels(type));
        assertArrayEquals(MerchantReports.labels("EXPENSES"),MerchantReports.labels("EXPENSES_SUMMARY"));
        assertArrayEquals(MerchantReports.labels("STOCK_VALUATION"),MerchantReports.labels("INVENTORY_VALUATION"));
    }
}
