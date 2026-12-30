package com.hpp.accountantpro.ui.main;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public class ActivityOrderTest {
    @Test public void presetsRespectAvailableCardsAndUndo() {
        List<String> original=Arrays.asList("extra","cash","inventory","sales","newCard");
        for(ActivityOrder preset:ActivityOrder.values()){
            List<String> cards=new ArrayList<>(original);
            ActivityOrder.apply(cards,x->x,preset.priority);
            assertFalse(cards.contains("staff"));
            assertTrue(cards.indexOf("extra")<cards.indexOf("newCard"));
            if(preset==ActivityOrder.GROCERY) assertEquals("sales",cards.get(0));
            ActivityOrder.apply(cards,x->x,String.join(",",original));
            assertEquals(original,cards);
        }
    }
}
