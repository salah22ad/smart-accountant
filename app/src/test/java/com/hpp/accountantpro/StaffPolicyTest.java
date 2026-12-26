package com.hpp.accountantpro;

import static org.junit.Assert.*;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.utils.*;
import java.util.HashSet;
import org.junit.Test;

public class StaffPolicyTest {
    @Test public void roleAndPermissionMustAgree() {
        User u = new User();
        for (String role : new String[]{"CASHIER","SALES_REP","PURCHASE_REP","STORE_KEEPER"}) {
            RoleManager.applyTemplate(u,role);
            assertTrue(StaffReports.allowed(u));
            assertEquals(role.equals("STORE_KEEPER") ? 3 : role.equals("PURCHASE_REP") ? 2 : 1,StaffReports.category(u));
            u.canViewReports = true;
            u.canViewMySales = u.canAccessInventory = u.canAccessPurchases = false;
            assertFalse(StaffReports.allowed(u));
        }
        assertFalse(StaffReports.allowed(null));
        RoleManager.applyTemplate(u,"ACCOUNTANT");
        assertEquals(0,StaffReports.category(u));
    }

    @Test public void codeConflictProvidesNewThreeLetterCandidates() {
        HashSet<String> seen = new HashSet<>();
        for (int attempt=0;attempt<64;attempt++) {
            String code = EmployeeCodeHelper.candidate("second-employee",attempt);
            assertTrue(EmployeeCodeHelper.isValid(code));
            assertTrue(seen.add(code));
        }
    }
}
