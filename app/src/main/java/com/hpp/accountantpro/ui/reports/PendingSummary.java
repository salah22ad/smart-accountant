package com.hpp.accountantpro.ui.reports;

import java.util.*;

final class PendingSummary {
    private PendingSummary() {}
    static List<Long> groups(List<Long> types){
        if(types.size()!=13) throw new IllegalArgumentException("Unexpected upload categories");
        long documents=0, references=0;
        for(int i=0;i<4;i++) documents=Math.addExact(documents,types.get(i));
        for(int i=5;i<types.size();i++) references=Math.addExact(references,types.get(i));
        return Arrays.asList(documents,types.get(4),references);
    }
}
