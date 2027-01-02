package com.hpp.accountantpro.sync;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
import static com.hpp.accountantpro.sync.DocumentRevision.*;
import static com.hpp.accountantpro.sync.DocumentRevision.Decision.*;
public class DocumentRevisionTest {
    @Test public void concurrentEdits(){
        assertEquals(WRITE,decide(null,null,"one"));
        assertEquals(WRITE,decide("a","a","b"));
        assertEquals(CONFLICT,decide("a","b","c"));
        assertEquals(CONFLICT,decide("a",null,"b"));
        assertEquals(CONFLICT,decide(null,"old","new"));
    }
    @Test public void retryAfterLostResponse(){
        assertEquals(ACK,decide(null,"posted","posted"));
        assertEquals(ACK,decide("old","posted","posted"));
    }
    @Test public void ignoresTransportMetadataAndNumericRepresentation(){
        Map<String,Object> a=new HashMap<>();
        a.put("items",List.of(Map.of("quantity",2L)));
        a.put("deviceId","phone1");
        a.put("notes",null);
        String hash=of(a);
        assertEquals(hash,of(Map.of("items",List.of(Map.of("quantity",2.0)),"deviceId","phone2")));
        assertNotEquals(hash,of(Map.of("items",List.of(Map.of("quantity",3)))));
        a.put("isDeleted",true);
        assertNotEquals(hash,of(a));
    }
    @Test public void amountOnly(){
        Map<String,Object> a=Map.of("amount",20,"partnerId","A"),b=Map.of("amount",30,"partnerId","A");
        assertTrue(AmountReview.repairable(a,b,"amount",2000));
        assertTrue(AmountReview.repairable(a,b,"amount",3000));
        assertFalse(AmountReview.repairable(a,b,"amount",4000));
        assertFalse(AmountReview.repairable(a,Map.of("amount",30,"partnerId","B"),"amount",2000));
    }
}
