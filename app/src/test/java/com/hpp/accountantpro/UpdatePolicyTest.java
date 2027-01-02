package com.hpp.accountantpro;
import org.junit.Test;
import static org.junit.Assert.*;
import com.hpp.accountantpro.utils.UpdatePolicy;
public class UpdatePolicyTest {
    @Test public void day(){
        assertTrue(UpdatePolicy.due(80,-1));
        assertFalse(UpdatePolicy.due(80,80));
        assertTrue(UpdatePolicy.due(81,80));
    }
    @Test public void minimum(){
        assertTrue(UpdatePolicy.blocked(1,2));
        assertFalse(UpdatePolicy.blocked(2,2));
        assertFalse(UpdatePolicy.blocked(3,2));
    }
    @Test public void store(){
        String id="com.hpp.safi.accounting",url="https://example.en.uptodown.com/android";
        assertEquals(url,UpdatePolicy.link(false,id,url));
        assertEquals("https://com-hpp-accountantpro-accounting.uptodown.com/android",UpdatePolicy.link(false,id,"https://uptodown.com.evil.test/a"));
        assertEquals("https://play.google.com/store/apps/details?id="+id,UpdatePolicy.link(true,id,url));
    }
}
