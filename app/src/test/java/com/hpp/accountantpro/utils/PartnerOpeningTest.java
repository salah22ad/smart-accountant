package com.hpp.accountantpro.utils;
import org.junit.Test;
import static org.junit.Assert.*;

public class PartnerOpeningTest {
    @Test public void bothDirectionsForEachNature(){
        double value=PartnerOpening.read("١٬٢٣٤٫٥٦",false);
        assertEquals(1234.56,value,0);
        assertEquals(value,PartnerOpening.forAccount(value,"DEBIT"),0);
        assertEquals(-value,PartnerOpening.forAccount(value,"CREDIT"),0);
        double credit=PartnerOpening.read("1,234.56",true);
        assertEquals(-value,PartnerOpening.forAccount(credit,"DEBIT"),0);
        assertEquals(value,PartnerOpening.forAccount(credit,"CREDIT"),0);
        assertEquals(0,PartnerOpening.read("",false),0);
    }
    @Test public void restrictedToActiveFinancialUsers(){
        var user=new com.hpp.accountantpro.data.entities.User();
        assertFalse(PartnerOpening.allowed(null));
        assertFalse(PartnerOpening.allowed(user));
        user.canManageAccounts=true;
        assertTrue(PartnerOpening.allowed(user));
        user.canManageAccounts=false;
        user.canManageJournals=true;
        assertTrue(PartnerOpening.allowed(user));
        user.isActive=false;
        assertFalse(PartnerOpening.allowed(user));
        user.isActive=true;
        user.isDeleted=true;
        assertFalse(PartnerOpening.allowed(user));
    }
    @Test public void invalidAmounts(){
        for(String s:new String[]{"-1","1.234","1e4","NaN","1,23","1000000000000","."}){
            try { PartnerOpening.read(s,false); fail(s); } catch(IllegalArgumentException expected){}
        }
    }
}
