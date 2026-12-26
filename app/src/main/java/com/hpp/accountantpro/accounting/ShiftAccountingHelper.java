package com.hpp.accountantpro.accounting;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.CashShift;
import com.hpp.accountantpro.data.entities.Employee;
import com.hpp.accountantpro.data.entities.JournalEntry;
import com.hpp.accountantpro.data.entities.JournalEntryLine;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.utils.AccountConstants;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.UUID;

/**
 * محرك القيود المحاسبية لإدارة الوردية والحساب الوسيط (110199 - نقدية تحت التسليم):
 * - إغلاق الوردية: تسوية العجز على ذمة الموظف (2103xx) أو عجز الصندوق (5206)، والزيادة على (4201)،
 *   ثم ترحيل المبلغ المعدود إلى الخزنة الرئيسية (110101) أو الحساب الوسيط (110199) حسب صلاحية الموظف.
 * - اعتماد المحاسب: ترحيل من (110199) إلى الخزنة الرئيسية (110101) وتحميل أي فرق عدّ إضافي على ذمة الكاشير.
 */
public final class ShiftAccountingHelper {

    private ShiftAccountingHelper() {}

    // Run inside the same Room transaction as the shift insert. Never overwrite
    // an existing non-zero balance or post another receipt for pre-funded cash.
    public static void receiveOpeningFloat(AppDatabase db, CashShift shift, User user, boolean confirmed) {
        if (!db.inTransaction() || user == null || !user.id.equals(shift.userId)
                || !Double.isFinite(shift.openingBalance) || shift.openingBalance < 0)
            throw new IllegalStateException("بيانات الوردية غير صالحة");
        Box drawer = db.boxDao().getBoxByIdSync(shift.boxId);
        if (drawer == null || drawer.isDeleted || !Double.isFinite(drawer.balance))
            throw new IllegalStateException("الصندوق غير متاح");
        boolean dedicated = com.hpp.accountantpro.utils.DrawerPolicy.dedicated(user);
        if (dedicated && (!drawer.id.equals(user.defaultBoxId)
                || !drawer.id.equals(com.hpp.accountantpro.utils.DrawerPolicy.id(user))))
            throw new IllegalStateException("الصندوق غير مخصص لهذا الموظف");
        if (round2(drawer.balance) == round2(shift.openingBalance)) return;
        if (!confirmed || !dedicated || !user.requireShiftOpening || round2(drawer.balance) != 0
                || shift.openingBalance <= 0 || drawer.accountId == null)
            throw new IllegalStateException("العهدة لا تطابق رصيد الصندوق. راجع التحويلات قبل فتح الوردية");
        Account account = db.accountDao().getAccountByIdSync(drawer.accountId);
        Account safeAccount = findMainSafeAccount(db);
        if (account == null || safeAccount == null || account.isDeleted || safeAccount.isDeleted || !account.isActive || !safeAccount.isActive
                || !account.id.equals("account_" + drawer.id))
            throw new IllegalStateException("راجع حساب الصندوق والخزينة ثم أعد المزامنة");
        createBalancedEntry(db,shift.openedAt,"SHIFT_FLOAT",shift.id,
                "استلام عهدة افتتاح " + safe(shift.shiftNumber),user.id,account,safeAccount,shift.openingBalance);
        adjustSafeIfVisible(db,safeAccount.id,-shift.openingBalance,shift.openedAt);
        db.boxDao().setBoxBalanceSync(drawer.id,shift.openingBalance);
    }

    private static void adjustSafeIfVisible(AppDatabase db, String id, double amount, long now) {
        // Employee devices receive the chart of accounts but not the main drawer.
        // The owner's ledger replay applies the other side on synchronization.
        for (Box box : db.boxDao().getAllActiveBoxesSync()) {
            if (id.equals(box.accountId)) {
                creditBoxByAccountSync(db,id,amount,now);
                return;
            }
        }
    }

    public static void closeShiftWithSettlementSync(@NonNull AppDatabase db,
                                                    @NonNull CashShift shift,
                                                    @NonNull User cashier,
                                                    double actualCounted,
                                                    @Nullable String notes) {
        if (!CashShift.STATUS_OPEN.equals(shift.status)) {
            throw new IllegalStateException("Shift is not open");
        }
        db.runInTransaction(() -> {
            long now = System.currentTimeMillis();
            CashShift fresh = db.shiftDao().getByIdSync(shift.id);
            if (fresh == null || !CashShift.STATUS_OPEN.equals(fresh.status)
                    || !cashier.id.equals(fresh.userId) || !shift.boxId.equals(fresh.boxId)
                    || !Double.isFinite(actualCounted) || actualCounted < 0)
                throw new IllegalStateException("بيانات الوردية غير صالحة");
            Box cashierBox = db.boxDao().getBoxByIdSync(shift.boxId);
            if (cashierBox == null || cashierBox.accountId == null) {
                throw new IllegalStateException("Cashier box or linked account not found");
            }

            double expected = round2(cashierBox.balance);
            double actual = round2(Math.max(0.0, actualCounted));
            double variance = round2(actual - expected);

            Account cashierAcc = db.accountDao().getAccountByIdSync(cashierBox.accountId);
            if (cashierAcc == null) {
                throw new IllegalStateException("Cashier GL account not found");
            }

            // 1) تسوية العجز أو الزيادة إن وجدت
            if (Math.abs(variance) >= 0.01) {
                if (variance < 0) {
                    double shortage = round2(Math.abs(variance));
                    Account debitAcc = resolveEmployeeReceivableAccount(db, cashier);
                    if (debitAcc == null) throw new IllegalStateException("راجع ربط الموظف بحساب ذمته ثم زامن وسجّل الدخول مجدداً");
                    {
                        createBalancedEntry(
                                db, now, "SHIFT_SHORTAGE", shift.id,
                                "عجز إغلاق وردية " + safe(shift.shiftNumber) + " - " + safe(cashier.fullName),
                                cashier.id, debitAcc, cashierAcc, shortage
                        );
                    }
                } else {
                    Account surplusAcc = findLeafByCode(db, AccountConstants.CODE_CASH_SURPLUS);
                    if (surplusAcc == null) throw new IllegalStateException("حساب فرق الجرد غير موجود");
                    {
                        createBalancedEntry(
                                db, now, "SHIFT_SURPLUS", shift.id,
                                "فائض إغلاق وردية " + safe(shift.shiftNumber) + " - " + safe(cashier.fullName),
                                cashier.id, cashierAcc, surplusAcc, variance
                        );
                    }
                }
            }

            // 2) ترحيل المبلغ الفعلي المعدود: إما إلى الحساب الوسيط (110199) أو مباشرة إلى الخزنة الرئيسية (110101)
            boolean useTransit = cashier.useTransitAccountOnShiftClose;
            if (actual >= 0.01) {
                if (useTransit) {
                    Account transitAcc = findLeafByCode(db, AccountConstants.CODE_CASH_IN_TRANSIT);
                    if (transitAcc == null) {
                        throw new IllegalStateException("Cash-in-transit account (110199) not found");
                    }
                    createBalancedEntry(
                            db, now, "SHIFT_TRANSIT", shift.id,
                            "ترحيل إغلاق وردية إلى نقدية تحت التسليم " + safe(shift.shiftNumber),
                            cashier.id, transitAcc, cashierAcc, actual
                    );
                } else {
                    Account mainSafeAcc = findMainSafeAccount(db);
                    if (mainSafeAcc == null || mainSafeAcc.id.equals(cashierAcc.id))
                        throw new IllegalStateException("يلزم حساب خزينة مستقل");
                    {
                        createBalancedEntry(
                                db, now, "SHIFT_HANDOVER", shift.id,
                                "ترحيل إغلاق وردية إلى الخزنة الرئيسية " + safe(shift.shiftNumber),
                                cashier.id, mainSafeAcc, cashierAcc, actual
                        );
                        adjustSafeIfVisible(db, mainSafeAcc.id, actual, now);
                    }
                }
            }

            cashierBox.balance = 0.0;
            cashierBox.updatedAt = now;
            cashierBox.isSynced = false;
            db.boxDao().update(cashierBox);

            shift.expectedClosingBalance = expected;
            shift.actualClosingBalance = actual;
            shift.variance = variance;
            shift.transitAmount = useTransit ? actual : 0.0;
            shift.status = useTransit ? CashShift.STATUS_PENDING_HANDOVER : CashShift.STATUS_CLOSED;
            shift.closedAt = now;
            shift.notes = safe(shift.notes) + "\n" + safe(notes);
            shift.updatedAt = now;
            shift.isSynced = false;
            db.shiftDao().update(shift);
        });
    }

    /**
     * اعتماد المحاسب أو المدير لاستلام المبلغ من الحساب الوسيط (110199) وترحيله إلى الخزنة الرئيسية.
     */
    public static void approveShiftHandoverSync(@NonNull AppDatabase db,
                                                @NonNull CashShift shift,
                                                @NonNull User approver,
                                                double receivedAmount) {
        if (!CashShift.STATUS_PENDING_HANDOVER.equals(shift.status)) {
            throw new IllegalStateException("Shift is not pending handover");
        }
        db.runInTransaction(() -> {
            long now = System.currentTimeMillis();
            CashShift fresh = db.shiftDao().getByIdSync(shift.id);
            if (fresh == null || !CashShift.STATUS_PENDING_HANDOVER.equals(fresh.status)
                    || approver.id.equals(fresh.userId) || !Double.isFinite(receivedAmount)
                    || receivedAmount < 0 || !(Math.abs(fresh.transitAmount - shift.transitAmount) < 0.005)
                    || !(approver.isSuperAdmin || "ADMIN".equals(approver.roleCode) || "ACCOUNTANT".equals(approver.roleCode)))
                throw new IllegalStateException("تعذر اعتماد التسليم");
            double expectedTransit = round2(shift.transitAmount);
            double received = round2(Math.max(0.0, receivedAmount));
            double diff = round2(received - expectedTransit);

            Account transitAcc = findLeafByCode(db, AccountConstants.CODE_CASH_IN_TRANSIT);
            Account mainSafeAcc = findMainSafeAccount(db);
            if (transitAcc == null || mainSafeAcc == null) {
                throw new IllegalStateException("Transit (110199) or main safe account not found");
            }

            if (received >= 0.01) {
                createBalancedEntry(
                        db, now, "SHIFT_APPROVAL", shift.id,
                        "اعتماد استلام وردية " + safe(shift.shiftNumber) + " إلى الخزنة الرئيسية",
                        approver.id, mainSafeAcc, transitAcc, received
                );
                creditBoxByAccountSync(db, mainSafeAcc.id, received, now);
            }

            if (Math.abs(diff) >= 0.01) {
                if (diff < 0) {
                    User cashier = shift.userId != null ? db.userDao().getUserByIdSync(shift.userId) : null;
                    Account debitAcc = cashier != null ? resolveEmployeeReceivableAccount(db, cashier) : null;
                    if (debitAcc == null) throw new IllegalStateException("راجع ربط الموظف بحساب ذمته ثم زامن وسجّل الدخول مجدداً");
                    {
                        createBalancedEntry(
                                db, now, "SHIFT_HANDOVER_SHORTAGE", shift.id,
                                "فرق عجز عند استلام وردية " + safe(shift.shiftNumber),
                                approver.id, debitAcc, transitAcc, round2(Math.abs(diff))
                        );
                    }
                } else {
                    Account surplusAcc = findLeafByCode(db, AccountConstants.CODE_CASH_SURPLUS);
                    if (surplusAcc == null) throw new IllegalStateException("حساب فرق الجرد غير موجود");
                    {
                        createBalancedEntry(
                                db, now, "SHIFT_HANDOVER_SURPLUS", shift.id,
                                "فرق زيادة عند استلام وردية " + safe(shift.shiftNumber),
                                approver.id, transitAcc, surplusAcc, diff
                        );
                    }
                }
            }

            shift.status = CashShift.STATUS_CLOSED;
            shift.approvedBy = approver.id;
            shift.approvedAt = now;
            shift.updatedAt = now;
            shift.isSynced = false;
            db.shiftDao().update(shift);
        });
    }

    @Nullable
    private static Account resolveEmployeeReceivableAccount(@NonNull AppDatabase db, @NonNull User cashier) {
        if (cashier.employeeId != null && !cashier.employeeId.trim().isEmpty()) {
            Employee emp = db.employeeDao().getEmployeeByIdSync(cashier.employeeId.trim());
            if (emp!=null && emp.isDeleted) return null;
            String id=emp==null?cashier.employeeAccountId:emp.accountId;
            Account account=id==null?null:db.accountDao().getAccountByIdSync(id);
            if (account!=null && account.isLeaf && account.code!=null && account.code.startsWith(AccountConstants.CODE_EMPLOYEES))
                return account;
        }
        return null;
    }

    @Nullable
    private static Account findMainSafeAccount(@NonNull AppDatabase db) {
        return findLeafByCode(db, AccountConstants.CODE_CASH_BOXES + "01");
    }

    @Nullable
    private static Account findLeafByCode(@NonNull AppDatabase db, @NonNull String code) {
        Account acc = db.accountDao().getAccountByCodeSync(code);
        if (acc == null) return null;
        if (acc.isLeaf) return acc;
        Account child = db.accountDao().getAccountByCodeSync(code + "01");
        return child != null ? child : acc;
    }

    public static void transferShortage(AppDatabase db,User manager,String sourceId,boolean toExpense) {
        if (!com.hpp.accountantpro.sync.ShiftSync.supervisor(manager)) throw new SecurityException();
        db.runInTransaction(() -> {
            JournalEntry source=db.journalDao().getEntryByIdSync(sourceId);
            if (source==null || source.isDeleted || !"POSTED".equals(source.status)
                    || !("SHIFT_SHORTAGE".equals(source.referenceType) || "SHIFT_HANDOVER_SHORTAGE".equals(source.referenceType)))
                throw new IllegalStateException("تعذر التحقق من القيد");
            CashShift shift=db.shiftDao().getByIdSync(source.referenceId);
            String staffId=shift!=null?shift.userId:"SHIFT_SHORTAGE".equals(source.referenceType)?source.userId:null;
            User staff=staffId==null?null:db.userDao().getUserByIdSync(staffId);
            Account employee=staff==null?null:resolveEmployeeReceivableAccount(db,staff);
            Account expense=findLeafByCode(db,AccountConstants.CODE_CASH_SHORTAGE);
            if (employee==null || expense==null || manager.id.equals(staffId))
                throw new IllegalStateException("راجع ربط الموظف بحسابه وصلاحية الاعتماد");
            String type="SHIFT_REALLOC_"+source.referenceType;
            for (JournalEntry e:db.journalDao().getEntriesByReferenceSync(source.referenceId))
                if (type.equals(e.referenceType)) throw new IllegalStateException("سبق تحويل العجز");
            Account from=toExpense?employee:expense, to=toExpense?expense:employee;
            var lines=db.journalDao().getLinesByEntryIdSync(sourceId);
            if (lines.size()!=2 || Math.abs(source.totalDebit-source.totalCredit)>=0.005)
                throw new IllegalStateException("راجع توازن القيد");
            for (JournalEntryLine l:lines) {
                if (!l.isDeleted && from.id.equals(l.accountId) && l.debit>0 && Math.abs(l.debit-source.totalDebit)<0.005) {
                    createBalancedEntry(db,System.currentTimeMillis(),type,source.referenceId,
                        "تحويل عجز "+source.entryNumber+" · "+staff.fullName,manager.id,to,from,l.debit);
                    return;
                }
            }
            throw new IllegalStateException("لم يُنشأ قيد جديد. تحقق من الحساب الحالي للعجز");
        });
    }

    private static void createBalancedEntry(@NonNull AppDatabase db,
                                            long now,
                                            @NonNull String refType,
                                            @NonNull String refId,
                                            @NonNull String desc,
                                            @Nullable String userId,
                                            @NonNull Account debitAcc,
                                            @NonNull Account creditAcc,
                                            double amount) {
        if (!Double.isFinite(amount) || debitAcc.isDeleted || creditAcc.isDeleted || !debitAcc.isActive
                || !creditAcc.isActive || debitAcc.id.equals(creditAcc.id) || !debitAcc.isLeaf || !creditAcc.isLeaf || !(amount > 0))
            throw new IllegalStateException("راجع حسابات ترحيل الوردية");
        JournalEntry entry = new JournalEntry();
        entry.id = refType.startsWith("SHIFT_REALLOC_")
                ? UUID.nameUUIDFromBytes((refType+":"+refId).getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString()
                : UUID.randomUUID().toString();
        entry.entryNumber = "JV-" + new SimpleDateFormat("yyMMddHHmmss", Locale.US).format(new Date(now))
                + "-" + entry.id.substring(0, 4).toUpperCase(Locale.US);
        entry.entryDate = now;
        entry.referenceType = refType;
        entry.referenceId = refId;
        entry.description = desc;
        entry.totalDebit = amount;
        entry.totalCredit = amount;
        entry.status = "POSTED";
        entry.userId = userId;
        entry.fiscalYear = Integer.parseInt(new SimpleDateFormat("yyyy", Locale.US).format(new Date(now)));
        entry.createdAt = now;
        entry.updatedAt = now;
        entry.isSynced = false;
        entry.isDeleted = false;
        db.journalDao().insertEntry(entry);

        JournalEntryLine debit = new JournalEntryLine();
        debit.id = UUID.randomUUID().toString();
        debit.journalEntryId = entry.id;
        debit.accountId = debitAcc.id;
        debit.description = desc;
        debit.debit = amount;
        debit.credit = 0.0;
        debit.exchangeRate = 1.0;
        debit.lineOrder = 1;
        debit.createdAt = now;
        debit.updatedAt = now;
        debit.isSynced = false;
        debit.isDeleted = false;
        JournalEntryLine credit = new JournalEntryLine();
        credit.id = UUID.randomUUID().toString();
        credit.journalEntryId = entry.id;
        credit.accountId = creditAcc.id;
        credit.description = desc;
        credit.debit = 0.0;
        credit.credit = amount;
        credit.exchangeRate = 1.0;
        credit.lineOrder = 2;
        credit.createdAt = now;
        credit.updatedAt = now;
        credit.isSynced = false;
        credit.isDeleted = false;
        db.journalDao().insertLines(java.util.Arrays.asList(debit, credit));
        for (Account side : new Account[]{debitAcc, creditAcc}) {
            Account a = side;
            for (int depth = 0; a != null && depth < 12; depth++) {
                double delta = (side == debitAcc ? amount : -amount);
                db.accountDao().updateAccountBalance(a.id, "CREDIT".equals(a.nature) ? -delta : delta);
                a = a.parentId == null ? null : db.accountDao().getAccountByIdSync(a.parentId);
            }
            db.accountDao().syncLinkedBalances(side.id);
        }
    }

    private static void creditBoxByAccountSync(@NonNull AppDatabase db,
                                                 @NonNull String accountId,
                                                 double amount,
                                                 long now) {
        java.util.List<Box> boxes = db.boxDao().getAllActiveBoxesSync();
        int matches = 0;
        for (Box b : boxes) if (accountId.equals(b.accountId)) matches++;
        if (matches != 1) throw new IllegalStateException("يلزم صندوق رئيسي واحد مرتبط بالخزينة");
        for (Box b : boxes) {
            if (b != null && accountId.equals(b.accountId)) {
                b.balance = round2(b.balance + amount);
                b.updatedAt = now;
                b.isSynced = false;
                db.boxDao().update(b);
                break;
            }
        }
    }

    private static double round2(double val) {
        return Math.round(val * 100.0) / 100.0;
    }

    private static String safe(@Nullable String s) {
        return s == null ? "" : s.trim();
    }
}
