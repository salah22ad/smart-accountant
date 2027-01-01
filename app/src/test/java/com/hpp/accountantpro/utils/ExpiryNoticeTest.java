package com.hpp.accountantpro.utils;
import com.hpp.accountantpro.data.dao.DashboardDao.ExpiryRow;
import com.hpp.accountantpro.data.entities.User;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class ExpiryNoticeTest {
    @Test public void badgeRetainsRemoteCount(){
        assertEquals(4,NotificationHelper.badgeTotal(3,true));
        assertEquals(3,NotificationHelper.badgeTotal(3,false));
        assertEquals(0,NotificationHelper.badgeTotal(0,false));
    }
    @Test public void scopeAndPreferenceAreRequired(){
        User u=new User();
        u.roleCode="STORE_KEEPER";
        u.canAccessInventory=true;
        u.memberBells="{\"inventory\":true}";
        assertFalse(ExpiryNotice.allowed(u));
        u.defaultStoreId="w";
        assertTrue(ExpiryNotice.allowed(u));
        u.memberBells="{\"inventory\":false}";
        assertFalse(ExpiryNotice.allowed(u));
    }
    @Test public void sameCountDifferentItemsRefreshesNotice(){
        User u=new User();
        u.isSuperAdmin=true;
        ExpiryRow row=new ExpiryRow();
        row.productId="item";
        row.storeId="A";
        row.expiry=1;
        var first=new ExpiryNotice(Arrays.asList(row,row),u);
        assertEquals(1,first.count);
        assertEquals(first.token,new ExpiryNotice(Arrays.asList(row,row),u).token);
        row.productId="other";
        assertNotEquals(first.token,new ExpiryNotice(Arrays.asList(row,row),u).token);
    }
}
