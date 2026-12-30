package com.hpp.accountantpro.data.cloud;

import com.hpp.accountantpro.data.entities.User;
import org.junit.Test;
import static org.junit.Assert.*;

public class MemberAccessTest {
    @Test public void everyToggleChangesTheSessionEvenForSameCashierRole() throws Exception {
        User u=new User();
        u.roleCode="CASHIER";
        var before=CloudEmployeeRepository.permissions(u);
        assertEquals(28,before.size());
        for(String key:before.keySet()){
            var field=User.class.getField(key);
            boolean previous=field.getBoolean(u);
            field.setBoolean(u,!previous);
            assertNotEquals(key,before,CloudEmployeeRepository.permissions(u));
            field.setBoolean(u,previous);
            assertEquals(before,CloudEmployeeRepository.permissions(u));
        }
    }
}
