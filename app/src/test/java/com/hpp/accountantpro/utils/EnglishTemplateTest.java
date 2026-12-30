package com.hpp.accountantpro.utils;
import org.junit.Test;
import static org.junit.Assert.*;

public class EnglishTemplateTest {
    @Test public void bothImportsPreserveLeadingZeros() throws Exception {
        var partner=PartnerWorkbook.read(getClass().getResourceAsStream("/partners-test.xlsx")).get(0);
        assertEquals("00712",partner.phone);
        assertEquals(12.25,partner.debit,0);
        var product=ProductWorkbook.read(getClass().getResourceAsStream("/products-test.xlsx")).get(0);
        assertEquals("001234",product.barcode);
        assertEquals(15,product.wholesale,0);
    }
}
