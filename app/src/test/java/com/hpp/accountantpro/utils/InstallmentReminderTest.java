package com.hpp.accountantpro.utils;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class InstallmentReminderTest {
    @Test public void onlyOpenReconciledInstallments(){
        var sale=new DebtAging.Movement();
        sale.amount=120; sale.principal=12000; sale.installments=3;
        sale.due=1704103200000L; sale.source="sale";
        var payment=new DebtAging.Movement();
        payment.target="sale";payment.amount=-30;
        var movements=Arrays.asList(sale,payment);
        assertEquals(0,new DebtAging(movements,90,sale.due-86400000).dueInstallments());
        assertEquals(1,new DebtAging(movements,90,sale.due).dueInstallments());
        assertEquals(0,new DebtAging(movements,91,sale.due).dueInstallments());
        payment.amount=-40;
        assertEquals(0,new DebtAging(movements,80,sale.due).dueInstallments());
        assertEquals(2,new DebtAging(movements,80,Installments.due(sale.due,2)).dueInstallments());
        payment.amount=-120;
        assertEquals(0,new DebtAging(movements,0,Installments.due(sale.due,2)).dueInstallments());
    }
}
