package com.hpp.accountantpro.sync;
import org.junit.Test;
import java.util.Set;
import static org.junit.Assert.*;
public class BranchBoundaryTest {
    @Test public void preservesOldScope(){
        var a=Set.of("a");
        var b=Set.of("b");
        assertTrue(BranchBoundary.changed("a","b",false,a,a,a,a));
        assertTrue(BranchBoundary.changed("a","a",false,a,a,b,a));
        assertTrue(BranchBoundary.changed("a","a",false,a,a,a,b));
        assertFalse(BranchBoundary.changed("a","a",true,a,a,Set.of("a","b"),a));
        assertTrue(BranchBoundary.changed(null,"a",true,a,a,a,a));
        assertFalse(BranchBoundary.changed(null,"a",false,a,a,a,a));
    }
}
