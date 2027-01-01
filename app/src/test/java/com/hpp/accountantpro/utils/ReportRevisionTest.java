package com.hpp.accountantpro.utils;
import org.junit.Test;
import static org.junit.Assert.*;
import java.util.*;
public class ReportRevisionTest {
    @Test public void isolatedByBusinessAndReport(){
        assertNotEquals(ReportRevision.pref("a","centers"),ReportRevision.pref("b","centers"));
        assertNotEquals(ReportRevision.pref("a","centers"),ReportRevision.pref("a","assets"));
    }
    @Test public void confirmedEmptyRemainsEmpty(){
        var data=ReportRevision.encode(Collections.emptyMap(),"v1");
        assertFalse(ReportRevision.decode(data,"v1"));
        assertTrue(data.isEmpty());
        assertTrue(ReportRevision.decode(data,"v2"));
        assertFalse(ReportRevision.decode(data,""));
    }
    @Test public void oldDataRemainsAvailableOffline(){
        var data=ReportRevision.encode(Collections.singletonMap("version",5L),"v1");
        assertTrue(ReportRevision.decode(data,"v2"));
        assertEquals(Collections.singletonMap("version",5L),data);
    }
}
