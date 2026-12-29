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
        assertTrue(due.parts.get(0).installment);
        assertEquals(5000000,due.parts.get(0).scheduled);
        assertEquals(2500000,due.parts.get(0).cents);
        assertEquals(25000,due.amount(0),0);
        assertEquals(450000,due.amount(DebtAging.FUTURE),0);
        assertEquals(475000,due.amount(-1),0);
    }
    @Test public void reversedDepositIsSeparateFromPlan(){
        var sale=new DebtAging.Movement();
        sale.source="sale";sale.amount=120;sale.installments=2;sale.principal=10000;
        sale.due=date("2027-01-31");
        var aging=new DebtAging(Collections.singletonList(sale),120,date("2027-01-31"));
        assertEquals(3,aging.parts.size());
        assertFalse(aging.parts.get(0).installment);
        assertEquals(2000,aging.parts.get(0).cents);
        assertEquals(120,aging.amount(-1),0);
        assertEquals(10000,aging.parts.stream().filter(p->p.installment).mapToLong(p->p.cents).sum());
    }

    @Test public void unlinkedPaymentCoversEarliestDateAcrossInvoices(){
        var plan=new DebtAging.Movement();
        plan.source="plan";plan.amount=100;plan.installments=2;plan.principal=10000;
        plan.due=date("2027-01-31");
        var other=new DebtAging.Movement();
        other.source="other";other.amount=10;other.due=date("2027-02-10");
        var receipt=new DebtAging.Movement();
        receipt.amount=-65;
        var aging=new DebtAging(Arrays.asList(plan,other,receipt),45,date("2027-02-12"));
        assertEquals(1,aging.parts.size());
        var open=aging.parts.get(0);
        assertEquals(date("2027-02-28"),open.due);
        assertEquals(5000,open.scheduled);
        assertEquals(4500,open.cents);
        assertEquals(45,aging.amount(DebtAging.FUTURE),0);
        var forecast=new ForecastTotals(0,30);
        assertTrue(forecast.include(open,false));
        assertEquals(4500,forecast.projected());
    }
}
