package com.hpp.accountantpro.utils;

import java.util.Locale;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReminderTest {
    @Test public void systemAndExplicitLanguage(){
        Locale ar=Locale.forLanguageTag("ar-YE");
        assertTrue(DebtCollectionHelper.arabicReminder("system",ar));
        assertTrue(DebtCollectionHelper.arabicReminder("ar",Locale.US));
        assertTrue(DebtCollectionHelper.arabicReminder("ar_YE",Locale.US));
        assertFalse(DebtCollectionHelper.arabicReminder("en",ar));
        assertFalse(DebtCollectionHelper.arabicReminder("system",Locale.US));
    }
    @Test public void localizedBusinessAndBalance(){
        assertEquals("متجر",DebtCollectionHelper.businessName("متجر","Store",true));
        assertEquals("Store",DebtCollectionHelper.businessName("متجر","Store",false));
        assertEquals("متجر",DebtCollectionHelper.businessName("متجر"," ",false));
        String ar=DebtCollectionHelper.buildWhatsAppReminderMessage("متجر","عميل 1",57000,"﷼","2026-12-31",true);
        assertTrue(ar.contains("عميل 1") && ar.contains("57,000.00 ﷼") && ar.contains("2026-12-31"));
        assertFalse(ar.contains("Hello"));
        String en=DebtCollectionHelper.buildWhatsAppReminderMessage("Store","Customer",57000,"YER","",false);
        assertTrue(en.contains("Hello Customer") && !en.contains("Last activity"));
    }
}
