package com.hpp.accountantpro.utils;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;

public class CostAllocationTest {
    @Test public void equalSharesConserveCents(){
        for(int n=1;n<=10;n++){
            Map<String,Integer> shares=new LinkedHashMap<>();
            for(int i=0;i<n;i++)shares.put("C"+i,CostAllocation.equalWeight(n,i));
            assertEquals(10000,shares.values().stream().mapToInt(Integer::intValue).sum());
            for(long amount:new long[]{1,-1,100000,-1234567})
                assertEquals(amount,CostAllocation.split(amount,shares).values().stream().mapToLong(Long::longValue).sum());
        }
    }
    @Test public void reconcileAndReverse(){
        Map<String,Integer> shares=new LinkedHashMap<>();
        shares.put("A",3333);shares.put("B",3333);shares.put("C",3334);
        for(long n:new long[]{0,1,2,100,10001,1234567890123L}){
            var positive=CostAllocation.split(n,shares);
            var negative=CostAllocation.split(-n,shares);
            assertEquals(n,positive.values().stream().mapToLong(Long::longValue).sum());
            for(String key:shares.keySet()) assertEquals(0,positive.get(key)+negative.get(key));
        }
        assertEquals(CostAllocation.key("1","SALES","i"),CostAllocation.key("2","COGS","i"));
        assertEquals(CostAllocation.key("3","SALES_RETURN","r"),CostAllocation.key("4","COGS_RETURN","r"));
        assertEquals(-100L,(long)CostAllocation.split(-100,Collections.emptyMap()).get(""));
    }
    @Test(expected=IllegalArgumentException.class) public void incomplete(){
        CostAllocation.split(100,Collections.singletonMap("A",9999));
    }
}
