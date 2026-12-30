package com.hpp.accountantpro.utils;

import com.hpp.accountantpro.data.entities.User;
import java.math.BigDecimal;

public final class PartnerOpening {
    private PartnerOpening() {}

    public static boolean allowed(User actor) {
        return actor!=null && actor.isActive && !actor.isDeleted &&
                (actor.isSuperAdmin || actor.canManageAccounts || actor.canManageJournals);
    }

    public static double read(String raw, boolean credit) {
        String s=NumericInputHelper.toAsciiDigits(raw).trim();
        if(s.isEmpty()) return 0;
        if(!s.matches("(?:[0-9]+|[0-9]{1,3}(?:,[0-9]{3})+)(?:[.][0-9]{1,2})?|[.][0-9]{1,2}"))
            throw new IllegalArgumentException();
        BigDecimal amount=new BigDecimal(s.replace(",",""));
        if(amount.compareTo(new BigDecimal("999999999999.99"))>0) throw new IllegalArgumentException();
        return credit ? -amount.doubleValue() : amount.doubleValue();
    }

    // The UI uses debit-positive; the engine uses the normal side of the account.
    public static double forAccount(double debit, String nature) {
        if(!Double.isFinite(debit) || Math.abs(debit)>999999999999.99 ||
                BigDecimal.valueOf(debit).stripTrailingZeros().scale()>2) throw new IllegalArgumentException();
        if("CREDIT".equals(nature)) return -debit;
        if("DEBIT".equals(nature)) return debit;
        throw new IllegalStateException();
    }
}
