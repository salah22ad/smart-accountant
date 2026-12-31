package com.hpp.accountantpro.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hpp.accountantpro.data.entities.Account;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * بوابة حوكمة معيار SAP لدليل الحسابات والسندات:
 * 1) حماية الحسابات الأساسية (is_system).
 * 2) قصر الحسابات الأب على التجميعية (is_leaf = false) واستبعاد حسابات الرقابة.
 * 3) قصر «حساب عام» في السندات على الحسابات الفرعية النهائية فقط (is_leaf = true)
 *    مع استبعاد العملاء والموردين والمخزون والصندوق المختار.
 */
public final class SapAccountGuard {

    private SapAccountGuard() {}

    public static boolean isSystemAccount(@Nullable Account account) {
        if (account == null) return false;
        return account.isSystem || AccountConstants.isSystemCode(account.code);
    }

    public static boolean isValidParentForManualAccount(@Nullable Account candidate) {
        if (candidate == null || candidate.isDeleted || !candidate.isActive) return false;
        if (candidate.isLeaf) return false;
        if (candidate.level != 2 && candidate.level != 3) return false;
        return !AccountConstants.isRestrictedControlCode(candidate.code);
    }

    public static boolean isValidParentForManualAccount(@Nullable Account candidate,
                                                        @NonNull Map<String, Account> byId) {
        if (!isValidParentForManualAccount(candidate)) return false;
        return !isUnderControlGroup(candidate, byId, AccountConstants.CODE_CUSTOMERS)
                && !isUnderControlGroup(candidate, byId, AccountConstants.CODE_SUPPLIERS)
                && !isUnderControlGroup(candidate, byId, AccountConstants.CODE_EMPLOYEES)
                && !isUnderControlGroup(candidate, byId, AccountConstants.CODE_CASH_BOXES)
                && !isUnderControlGroup(candidate, byId, AccountConstants.CODE_BANKS)
                && !isUnderControlGroup(candidate, byId, AccountConstants.CODE_INVENTORY);
    }

    @NonNull
    public static List<Account> filterEligibleParentAccounts(@Nullable List<Account> allAccounts) {
        List<Account> result = new ArrayList<>();
        if (allAccounts == null) return result;
        Map<String, Account> byId = new HashMap<>();
        for (Account a : allAccounts) {
            if (a != null && a.id != null) {
                byId.put(a.id, a);
            }
        }
        for (Account a : allAccounts) {
            if (isValidParentForManualAccount(a, byId)) {
                result.add(a);
            }
        }
        return result;
    }

    public static boolean isUnderControlGroup(@Nullable Account account,
                                              @NonNull Map<String, Account> byId,
                                              @NonNull String controlCode) {
        if (account == null) return false;
        if (account.code != null && (controlCode.equals(account.code)
                || (account.code.startsWith(controlCode) && account.code.length() > controlCode.length()))) {
            return true;
        }
        String pid = account.parentId;
        int guard = 0;
        while (pid != null && !pid.isEmpty() && guard < 12) {
            Account parent = byId.get(pid);
            if (parent == null) break;
            if (controlCode.equals(parent.code)) return true;
            pid = parent.parentId;
            guard++;
        }
        return false;
    }

    /**
     * يفلتر قائمة الحسابات المتاحة في وضع «حساب عام» بسندات القبض والصرف:
     * - حسابات فرعية نهائية قابلة للترحيل فقط (is_leaf = true)
     * - يستبعد العملاء (1103.*) والموردين (2101.*) لأن لهم تبويب الشركاء المخصص
     * - يستبعد المخزون (1104) وحساب النقدية بالصناديق (1101) والصندوق المختار نفسه
     */
    @NonNull
    public static List<Account> filterVoucherGeneralAccounts(@Nullable List<Account> allAccounts,
                                                             @Nullable String selectedBoxAccountId) {
        List<Account> result = new ArrayList<>();
        if (allAccounts == null) return result;

        Map<String, Account> byId = new HashMap<>();
        for (Account a : allAccounts) {
            if (a != null && a.id != null) {
                byId.put(a.id, a);
            }
        }

        for (Account a : allAccounts) {
            if (a == null || a.isDeleted || !a.isActive) continue;
            // الحسابات العامة في سندي القبض والصرف محصورة بالمستوى الرابع القابل للترحيل.
            if (a.level != 4 || !a.isLeaf) continue;

            if (selectedBoxAccountId != null && selectedBoxAccountId.equals(a.id)) continue;
            if (isUnderControlGroup(a, byId, AccountConstants.CODE_CASH_BOXES)) continue;
            if (isUnderControlGroup(a, byId, AccountConstants.CODE_BANKS)) continue;
            if (isUnderControlGroup(a, byId, AccountConstants.CODE_INVENTORY)) continue;
            if (isUnderControlGroup(a, byId, AccountConstants.CODE_CUSTOMERS)) continue;
            if (isUnderControlGroup(a, byId, AccountConstants.CODE_SUPPLIERS)) continue;
            if (isUnderControlGroup(a, byId, AccountConstants.CODE_COGS)) continue;

            result.add(a);
        }
        return result;
    }

    /** يتحقق من أن المعرّف لا يزال ضمن الحسابات المسموح بها وقت حفظ السند. */
    public static boolean isEligibleVoucherGeneralAccount(@Nullable List<Account> allAccounts,
                                                           @Nullable String accountId,
                                                           @Nullable String selectedBoxAccountId) {
        if (accountId == null || accountId.trim().isEmpty()) return false;
        for (Account account : filterVoucherGeneralAccounts(allAccounts, selectedBoxAccountId)) {
            if (accountId.equals(account.id)) return true;
        }
        return false;
    }

    /** حساب مرتبط بفئة أصول (أصل/مجمع/مصروف) — يمنع حذفه أو إعادة تسميته. */
    public static boolean isAssetLinkedAccount(@Nullable com.hpp.accountantpro.data.AppDatabase db,
                                               @Nullable String code) {
        if (db == null || code == null || code.trim().isEmpty()) return false;
        try { return db.accountDao().countCategoriesUsingCodeSync(code.trim()) > 0; }
        catch (Throwable ignored) { return false; }
    }

    @Nullable
    public static String assetLinkedCategoryName(@Nullable com.hpp.accountantpro.data.AppDatabase db,
                                                 @Nullable String code) {
        if (db == null || code == null || code.trim().isEmpty()) return null;
        try {
            String id = db.accountDao().firstCategoryUsingCodeSync(code.trim());
            if (id == null) return null;
            com.hpp.accountantpro.data.entities.FixedAssetCategory c =
                    db.fixedAssetCategoryDao().byIdSync(id);
            return c != null ? (c.nameAr != null ? c.nameAr : c.nameEn) : id;
        } catch (Throwable ignored) { return null; }
    }
}
