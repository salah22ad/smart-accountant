package com.hpp.accountantpro;
import com.hpp.accountantpro.data.entities.*;
import com.hpp.accountantpro.utils.*;
import static org.junit.Assert.*;
import org.junit.Test;
import java.util.Arrays;

public class ShiftFlowTest {
    @Test public void cashierCannotFallBackToMain() {
        User u = new User();
        RoleManager.applyTemplate(u, RoleManager.ROLE_CASHIER);
        Box main = new Box(), own = new Box();
        own.id = DrawerPolicy.id(u);
        var all = Arrays.asList(main,own);
        assertTrue(u.requireShiftOpening);
        assertTrue(DrawerPolicy.visible(u,all).isEmpty());
        u.defaultBoxId = main.id;
        assertTrue(DrawerPolicy.visible(u,all).isEmpty());
        u.defaultBoxId = own.id;
        assertEquals(Arrays.asList(own),DrawerPolicy.visible(u,all));
        own.isDeleted=true;
        assertTrue(DrawerPolicy.visible(u,all).isEmpty());
    }

    @Test public void representativeCustodyIsOptional() {
        for (String role : new String[]{"SALES_REP","PURCHASE_REP"}) {
            User u = new User();
            RoleManager.applyTemplate(u,role);
            assertFalse(DrawerPolicy.dedicated(u));
            u.requireShiftOpening=true;
            assertTrue(DrawerPolicy.dedicated(u));
            assertFalse(u.useTransitAccountOnShiftClose);
            assertNotEquals("cashier",EmployeeAuthHelper.mapRoleCodeToCloudRole(role,false));
        }
    }

    @Test public void countedCashCanBeShortOrOver() {
        assertEquals(-1,ShiftClosingHelper.classifyVariance(ShiftClosingHelper.calculateVariance(100,99)));
        assertEquals(1,ShiftClosingHelper.classifyVariance(ShiftClosingHelper.calculateVariance(100,101)));
        assertEquals(0,ShiftClosingHelper.classifyVariance(ShiftClosingHelper.calculateVariance(100,100)));
    }
}
