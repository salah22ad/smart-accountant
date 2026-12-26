package com.hpp.accountantpro.utils;

import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.Currency;
import com.hpp.accountantpro.data.entities.User;
import java.util.ArrayList;
import java.util.List;

public final class DrawerPolicy {
    private DrawerPolicy() {}

    public static boolean cashier(User u) {
        return u != null && !u.isSuperAdmin && RoleManager.ROLE_CASHIER.equalsIgnoreCase(u.roleCode);
    }

    public static boolean dedicated(User u) {
        return cashier(u) || (u != null && !u.isSuperAdmin && u.requireShiftOpening
                && ("SALES_REP".equals(u.roleCode) || "PURCHASE_REP".equals(u.roleCode)));
    }

    public static String id(User u) { return "cashier_" + u.id; }

    public static List<Box> visible(User u, List<Box> boxes) {
        List<Box> out = new ArrayList<>();
        if (boxes == null) return out;
        for (Box b : boxes) {
            if (b == null || b.isDeleted) continue;
            if (dedicated(u) && (!id(u).equals(b.id) || !b.id.equals(u.defaultBoxId))) continue;
            out.add(b);
        }
        return out;
    }

    public static void provision(AppDatabase db, User u) {
        if (!dedicated(u)) return;
        db.runInTransaction(() -> {
            String id = id(u);
            Box existing = db.boxDao().getBoxByIdSync(id);
            if (existing != null) {
                if (existing.isDeleted) throw new IllegalStateException("الصندوق موقوف");
                return;
            }
            Account parent = db.accountDao().getAccountByCodeSync(AccountConstants.CODE_CASH_BOXES);
            Currency base = db.currencyDao().getBaseCurrencySync();
            if (parent == null || base == null) throw new IllegalStateException("أكمل تهيئة الحسابات والعملة");
            String name = "صندوق " + u.fullName + " · " + u.employeeCode;
            String code = parent.code + (1000000000L + (u.id.hashCode() & 0x7fffffffL));
            if (db.accountDao().getAccountByCodeSync(code) != null)
                throw new IllegalStateException("تعارض رقم حساب الصندوق");
            Account a = new Account(name, code, parent.type, parent.nature, parent.level + 1, true, parent.id);
            a.id = "account_" + id;
            a.isActive = true;
            db.accountDao().insert(a);
            Box b = new Box();
            b.id = id;
            b.accountId = a.id;
            b.currencyId = base.id;
            b.name = name;
            db.boxDao().insert(b);
        });
        u.defaultBoxId = id(u);
    }
}
