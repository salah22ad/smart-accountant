package com.hpp.accountantpro.utils;

import org.junit.Test;
import static org.junit.Assert.*;

public class PartnerWorkbookTest {
    @Test public void readsTemplateWithLeadingZero() throws Exception {
        var rows=PartnerWorkbook.read(getClass().getResourceAsStream("/partners127.xlsx"));
        assertEquals(1,rows.size());
        assertEquals("00712",rows.get(0).phone);
        assertEquals("CUSTOMER",rows.get(0).create().type);
        assertEquals(12.25,rows.get(0).debit,0);
    }

    @Test public void conflictsAndDirection(){
        var cells=new String[]{"Supplier","مورد","0123","","","٣٠"};
        var row=new PartnerWorkbook.Row(cells,2);
        assertEquals(-30,row.debit,0);
        var index=new PartnerWorkbook.Index(java.util.Collections.singletonList(row.create()));
        assertFalse(index.add("supplier",""));
        assertFalse(index.add("other","٠١٢٣"));
        assertTrue(index.add("new",""));
        assertFalse(index.add("New",""));
        cells[1]="BOTH";
        assertEquals("BOTH",new PartnerWorkbook.Row(cells,3).type);
        cells[4]="10";
        try { new PartnerWorkbook.Row(cells,4); fail(); } catch(IllegalArgumentException expected){}
    }
}
