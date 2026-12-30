package com.hpp.accountantpro.ui.reports;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class MemberDirectoryTest {
    @Test public void onlyMissingDistinctMembersOfThisPage(){
        Map<String,String> names=new HashMap<>();
        names.put("a","Ahmed");
        names.put("b","b");
        names.put("c"," ");
        assertEquals(Arrays.asList("b","c","d"),MemberDirectory.missing(
                Arrays.asList(null,"","a","b","c","d","d","other/id"),names));
    }
}
