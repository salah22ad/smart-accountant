package com.hpp.accountantpro;

import com.hpp.accountantpro.data.models.TrialBalanceRow;
import static org.junit.Assert.assertEquals;
import org.junit.Test;

public class OpeningAndShiftTest {
    private TrialBalanceRow line(String type,String nature,double debit,double credit) {
        TrialBalanceRow r=new TrialBalanceRow();
        r.accountType=type;
        r.accountNature=nature;
        r.totalDebit=debit;
        r.totalCredit=credit;
        return r;
    }

    @Test public void ownerCapitalIsNotSales() {
        assertEquals(120000,line("EQUITY","CREDIT",0,120000).getStatementBalance(),0);
        assertEquals(3000,line("REVENUE","CREDIT",0,7000).getStatementBalance()
                -line("EXPENSE","DEBIT",4000,0).getStatementBalance(),0);
    }

    @Test public void cashierReturnReducesRevenueAndRestoresCost() {
        TrialBalanceRow refund=line("REVENUE","DEBIT",1400,0);
        assertEquals(1400,refund.getNetBalance(),0);
        double net=line("REVENUE","CREDIT",0,14000).getStatementBalance()+refund.getStatementBalance();
        assertEquals(12600,net,0);
        assertEquals(5400,net-line("EXPENSE","DEBIT",8000,800).getStatementBalance(),0);
    }

    @Test public void accountantReclassificationLeavesEmployeeSettled() {
        assertEquals(-600,line("LIABILITY","CREDIT",600,0).getStatementBalance(),0);
        assertEquals(0,line("LIABILITY","CREDIT",600,600).getStatementBalance(),0);
        assertEquals(5000,8400-line("EXPENSE","DEBIT",2800+600,0).getStatementBalance(),0);
    }
}
