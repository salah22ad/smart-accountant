package com.hpp.accountantpro.ui.reports;
import com.hpp.accountantpro.data.models.TrialBalanceRow;
import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.*;
public class AnnualReviewTest {
    private TrialBalanceRow row(double d,double c){
        var r=new TrialBalanceRow();
        r.currentBalance=999999;
        r.totalDebit=d;
        r.totalCredit=c;
        return r;
    }
    @Test public void netsEachLeafAndIgnoresCurrentBalance(){
        var a=new AnnualReview(Arrays.asList(row(107.25,7),row(0,100.25),row(300,300)),0,1);
        assertEquals(10025,a.debit);
        assertEquals(10025,a.credit);
        assertEquals(1,a.pending);
    }
    @Test public void retainsDifferenceAndRoundsPerAccount(){
        var a=new AnnualReview(Arrays.asList(row(0,1.005),row(1,0)),1,0);
        assertEquals(-1,a.debit-a.credit);
        assertEquals(1,a.gaps);
    }
}
