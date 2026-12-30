package com.hpp.accountantpro.utils;
import org.junit.Test;
import static org.junit.Assert.*;
import java.io.StringReader;
import java.util.*;
public class BankComparisonTest {
    private List<BankComparison.Line> read(String rows)throws Exception{
        return BankComparison.read(new StringReader("date,amount,reference\n"+rows));
    }
    @Test public void comparison() throws Exception{
        var bank=read("2026-01-02,-10.25,A\n2026-01-01,10,B");
        var book=read("2026-01-02,-10.25,J\n2026-01-01,-10,C");
        var results=BankComparison.compare(bank,book);
        assertEquals(3,results.size());
        assertEquals(1,results.get(0).category);
        assertEquals(3,results.get(1).category);
        assertEquals("J",results.get(2).ledger);
        assertEquals(-1025,results.get(2).line.cents);
    }
    @Test public void duplicateCannotMatchTwice()throws Exception{
        var bank=read("2026-01-02,90,A\n2026-01-02,90,B");
        var book=read("2026-01-02,90,C");
        var results=BankComparison.compare(bank,book);
        assertEquals(3,results.size());
        for(var result:results)assertNotEquals(0,result.category);
    }
    @Test(expected=IllegalArgumentException.class)public void rejectsPrecisionLoss()throws Exception{
        read("2026-01-02,1.123,A");
    }
}
