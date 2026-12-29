package com.hpp.accountantpro.utils;
import java.time.*;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class InstallmentsTest {
    private long date(String iso){return LocalDate.parse(iso).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();}
    @Test public void calendarAndCents(){
        assertEquals(date("2028-02-29"),Installments.due(date("2028-01-31"),1));
        assertEquals(date("2028-03-31"),Installments.due(date("2028-01-31"),2));
        for(int n=2;n<=120;n++){
            long total=0;
            for(int i=0;i<n;i++) total+=Installments.amount(10001,n,i);
            assertEquals(10001,total);
        }
    }
    @Test public void applyDownPaymentThenPartial(){
        var sale=new DebtAging.Movement();
        sale.source="s";sale.amount=600000;sale.due=date("2027-01-01");sale.installments=10;sale.principal=50000000;
        var payment=new DebtAging.Movement();
        payment.target="s";payment.amount=-125000;
        var due=new DebtAging(Arrays.asList(sale,payment),475000,date("2027-01-10"));
        assertEquals(10,due.parts.size());
        assertEquals(25000,due.amount(0),0);
        assertEquals(450000,due.amount(DebtAging.FUTURE),0);
        assertEquals(475000,due.amount(-1),0);
    }
}
