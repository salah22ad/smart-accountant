package com.hpp.accountantpro.utils;

import com.hpp.accountantpro.data.dao.AccountDao;
import com.hpp.accountantpro.data.entities.Account;
import java.util.*;
import java.lang.reflect.Proxy;
import org.junit.Test;
import static org.junit.Assert.*;

public class AssetCategorySeederTest {
    final Map<String,Account> rows=new HashMap<>();
    int lines;
    final AccountDao dao=(AccountDao)Proxy.newProxyInstance(AccountDao.class.getClassLoader(),
            new Class<?>[]{AccountDao.class},(proxy,method,args)->{
        switch(method.getName()){
            case "getAccountByCodeSync": return rows.get(args[0]);
            case "countPartnersForAccountSync": case "countVouchersForAccountSync":
            case "countEmployeesForAccountSync": case "countBoxesForAccountSync": return 0;
            case "countJournalLinesForAccountSync": return lines;
            case "insert":
                Account a=(Account)args[0];
                assertNull(rows.put(a.code,a));
                return null;
            case "update": return null;
            default: throw new AssertionError(method.getName());
        }
    });
    public AssetCategorySeederTest(){
        rows.put("12",new Account("Assets","12","ASSET","DEBIT",2,false,"1"));
        rows.put("52",new Account("Expenses","52","EXPENSE","DEBIT",2,false,"5"));
        rows.put("1201",new Account("Existing","1201","ASSET","DEBIT",3,true,rows.get("12").id));
    }
    private AssetCategorySeeder.Result seed(){return AssetCategorySeeder.accounts(dao,id->"label");}
    @Test public void upgradeAndReopen(){
        assertEquals(16,seed().inserted);
        assertFalse(rows.get("1201").isLeaf);
        assertEquals("Existing",rows.get("1201").name);
        for(int i=1;i<=4;i++){
            String code="120"+i;
            Account group=rows.get(code);
            assertEquals(rows.get("12").id,group.parentId);
            assertEquals(group.id,rows.get(code+"01").parentId);
            assertEquals("DEBIT",rows.get(code+"01").nature);
            assertEquals(group.id,rows.get(code+"02").parentId);
            assertEquals("CREDIT",rows.get(code+"02").nature);
            assertEquals(rows.get("5207").id,rows.get("52070"+i).parentId);
            assertEquals("EXPENSE",rows.get("52070"+i).type);
        }
        assertEquals(0,seed().inserted);
        assertTrue(seed().conflicts.isEmpty());
        Account old=rows.remove("120102");
        seed();
        assertEquals(old.id,rows.get("120102").id);
    }
    @Test public void noReparentingHistoricalOrArchivedAccounts(){
        lines=1;
        rows.put("1202",new Account("User","1202","ASSET","DEBIT",3,true,rows.get("12").id));
        rows.get("1202").isDeleted=true;
        var result=seed();
        assertTrue(result.conflicts.containsAll(Arrays.asList("1201","1202")));
        assertTrue(rows.get("1201").isLeaf);
        assertFalse(rows.containsKey("120101"));
        assertFalse(rows.containsKey("120202"));
        assertTrue(rows.get("1202").isDeleted);
        assertTrue(rows.containsKey("120302"));
    }
    @Test public void nonzeroBalanceBlocksPromotion(){
        rows.get("1201").currentBalance=27;
        assertTrue(seed().conflicts.contains("1201"));
        assertEquals(27,rows.get("1201").currentBalance,0);
    }
    @Test public void missingFixedAssetsGroupRestoredUnderAssets(){
        rows.remove("12");
        rows.remove("1201");
        rows.put("1",new Account("Assets","1","ASSET","DEBIT",1,false,null));
        assertTrue(seed().conflicts.isEmpty());
        assertEquals(rows.get("1").id,rows.get("12").parentId);
        assertEquals(4,rows.get("120102").level);
        assertEquals("CREDIT",rows.get("120102").nature);
        assertEquals(0,seed().inserted);
    }
    @Test public void restoredRootWithLegacyLevel(){
        rows.get("12").level=3;
        assertTrue(seed().conflicts.isEmpty());
        assertEquals(3,rows.get("12").level);
        assertEquals("CREDIT",rows.get("120402").nature);
    }
    @Test public void usedRootNeverConverted(){
        rows.get("12").isLeaf=true;
        lines=1;
        assertTrue(seed().conflicts.contains("12"));
        assertTrue(rows.get("12").isLeaf);
        assertFalse(rows.containsKey("120102"));
    }
}
