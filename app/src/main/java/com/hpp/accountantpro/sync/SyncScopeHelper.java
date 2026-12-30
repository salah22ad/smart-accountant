package com.hpp.accountantpro.sync;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.firestore.DocumentSnapshot;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.RoleManager;

import java.util.List;
import java.util.Map;

/**
 * محدد نطاق المزامنة الديناميكي حسب الدور والصلاحيات الفعّالة (RBAC / Least-Privilege Sync):
 * - يقرأ roleCode + isSuperAdmin + صلاحيات User الفعلية (بدون تخمين).
 * - يبني توقيع منارة مخصص (Scoped Beacon Signature) بحيث لا يوقظ أي تغيير غير ذي صلة جهاز الموظف.
 * - يوفر مفاتيح مؤشرات (Cursors) وإصدارات (Versions) مستقلة لكل مجموعة لمنع فقدان البيانات عند الترقية.
 */
public final class SyncScopeHelper {

    public static final String CURSOR_PREFIX = "sync_cursor_col_";
    public static final String VER_PREFIX = "sync_ver_scope_";

    private SyncScopeHelper() {}

    public static final class SyncScope {
        public final boolean isFullLedger;
        public final boolean syncMembers;
        public final boolean syncCurrencies;
        public final boolean syncAccounts;
        public final boolean syncWarehouses;
        public final boolean syncBoxes;
        public final boolean syncContacts;
        public final boolean syncEmployees;
        public final boolean syncProducts;
        public final boolean syncAllSales;
        public final boolean syncMySales;
        public final boolean syncAllPurchases;
        public final boolean syncAllReturns;
        public final boolean syncMyReturns;
        public final boolean syncAllVouchers;
        public final boolean syncMyVouchers;
        public final boolean syncAllStockMovements;
        public final boolean syncAllJournals, syncOwnJournals;
        @NonNull public final String userId;
        @NonNull public final String signature;

        SyncScope(boolean isFullLedger,
                  boolean syncMembers,
                  boolean syncCurrencies,
                  boolean syncAccounts,
                  boolean syncWarehouses,
                  boolean syncBoxes,
                  boolean syncContacts,
                  boolean syncEmployees,
                  boolean syncProducts,
                  boolean syncAllSales,
                  boolean syncMySales,
                  boolean syncAllPurchases,
                  boolean syncAllReturns,
                  boolean syncMyReturns,
                  boolean syncAllVouchers,
                  boolean syncMyVouchers,
                  boolean syncAllStockMovements,
                  boolean syncAllJournals, boolean syncOwnJournals,
                  @NonNull String userId) {
            this.isFullLedger = isFullLedger;
            this.syncMembers = syncMembers;
            this.syncCurrencies = syncCurrencies;
            this.syncAccounts = syncAccounts;
            this.syncWarehouses = syncWarehouses;
            this.syncBoxes = syncBoxes;
            this.syncContacts = syncContacts;
            this.syncEmployees = syncEmployees;
            this.syncProducts = syncProducts;
            this.syncAllSales = syncAllSales;
            this.syncMySales = syncMySales;
            this.syncAllPurchases = syncAllPurchases;
            this.syncAllReturns = syncAllReturns;
            this.syncMyReturns = syncMyReturns;
            this.syncAllVouchers = syncAllVouchers;
            this.syncMyVouchers = syncMyVouchers;
            this.syncAllStockMovements = syncAllStockMovements;
            this.syncAllJournals = syncAllJournals;
            this.syncOwnJournals = syncOwnJournals;
            this.userId = userId;
            this.signature = buildSignature();
        }

        private String buildSignature() {
            return (isFullLedger ? "1" : "0")
                    + (syncMembers ? "1" : "0")
                    + (syncCurrencies ? "1" : "0")
                    + (syncAccounts ? "1" : "0")
                    + (syncWarehouses ? "1" : "0")
                    + (syncBoxes ? "1" : "0")
                    + (syncContacts ? "1" : "0")
                    + (syncEmployees ? "1" : "0")
                    + (syncProducts ? "1" : "0")
                    + (syncAllSales ? "1" : "0")
                    + (syncMySales ? "1" : "0")
                    + (syncAllPurchases ? "1" : "0")
                    + (syncAllReturns ? "1" : "0")
                    + (syncMyReturns ? "1" : "0")
                    + (syncAllVouchers ? "1" : "0")
                    + (syncMyVouchers ? "1" : "0")
                    + (syncAllStockMovements ? "1" : "0")
                    + (syncAllJournals ? "1" : "0") + (syncOwnJournals ? "1" : "0")
                    + "|" + userId;
        }

        public boolean usesMasterBeacon() {
            return syncMembers || syncCurrencies || syncAccounts || syncWarehouses
                    || syncBoxes || syncContacts || syncEmployees;
        }

        public boolean usesMyTxBeacon() {
            return syncMySales || syncMyReturns || syncMyVouchers;
        }
    }

    @NonNull
    public static SyncScope resolve(@Nullable User user, @Nullable String fallbackActorId) {
        String effectiveUserId = (user != null && user.id != null && !user.id.trim().isEmpty())
                ? user.id.trim()
                : (fallbackActorId != null ? fallbackActorId.trim() : "");

        if (user == null) {
            return new SyncScope(true, true, true, true, true, true, true, true, true,
                    true, false, true, true, false, true, false, true, true, false, effectiveUserId);
        }

        String rc = user.roleCode != null ? user.roleCode.trim().toUpperCase(java.util.Locale.US) : "";
        boolean isAdminRole = user.isSuperAdmin || RoleManager.ROLE_ADMIN.equals(rc);
        boolean isAccountant = RoleManager.ROLE_ACCOUNTANT.equals(rc);
        boolean isAuditor = RoleManager.ROLE_AUDITOR.equals(rc);
        boolean isStoreKeeper = RoleManager.ROLE_STORE_KEEPER.equals(rc);
        boolean isCashier = RoleManager.ROLE_CASHIER.equals(rc);
        boolean isSalesRep = RoleManager.ROLE_SALES_REP.equals(rc);

        // مدير النظام / المالك / المحاسب / المراجع -> جميع أقسام المنشأة
        boolean isFullLedger = isAdminRole || isAccountant || isAuditor;

        // الجداول المرجعية الضرورية لسلامة المفاتيح الأجنبية في Room (boxes/partners/products)
        // مقفولة بـ masterVer فلا تسبب أي قراءة أثناء البيع/الشراء/السندات اليومية
        boolean syncCurrencies = true;
        boolean syncAccounts = true;
        boolean syncWarehouses = true;
        boolean syncBoxes = true;
        boolean syncContacts = true;
        boolean syncProducts = true;

        boolean syncEmployees = isAdminRole || user.canManageUsers;

        boolean syncAllSales = isFullLedger
                || user.canViewOthersSales
                || user.canViewReports
                || isStoreKeeper
                || (user.canAccessInventory && !isCashier && !isSalesRep);
        boolean syncMySales = !syncAllSales && (user.canOpenPOS || user.canViewMySales || user.canDoReturn);

        boolean syncAllPurchases = isFullLedger
                || isStoreKeeper
                || user.canAccessPurchases
                || user.canAddPurchaseInvoice
                || user.canDoPurchaseReturn
                || user.canViewReports;

        boolean syncAllReturns = isFullLedger
                || isStoreKeeper
                || user.canViewOthersSales
                || user.canViewReports
                || syncAllPurchases;
        boolean syncMyReturns = !syncAllReturns && (user.canDoReturn || user.canOpenPOS || user.canViewMySales);

        boolean syncAllVouchers = isFullLedger
                || user.canViewReports
                || user.canViewCapital
                || user.canManageJournals;
        boolean syncMyVouchers = !syncAllVouchers
                && (user.canCreateReceipt || user.canCreatePayment || user.canAddExpense
                || user.canCloseShift || user.canOpenPOS);

        boolean syncAllStockMovements = isFullLedger
                || isStoreKeeper
                || user.canEditStock
                || user.canViewReports;

        boolean syncAllJournals = isFullLedger
                || user.canManageJournals
                || user.canViewReports
                || user.canViewCapital;

        boolean syncMembers = isFullLedger || user.canManageUsers || syncAllSales;

        return new SyncScope(
                isFullLedger,
                syncMembers,
                syncCurrencies,
                syncAccounts,
                syncWarehouses,
                syncBoxes,
                syncContacts,
                syncEmployees,
                syncProducts,
                syncAllSales,
                syncMySales,
                syncAllPurchases,
                syncAllReturns,
                syncMyReturns,
                syncAllVouchers,
                syncMyVouchers,
                syncAllStockMovements,
                syncAllJournals, !syncAllJournals && !effectiveUserId.isEmpty()
                        && user.requireShiftOpening && com.hpp.accountantpro.utils.StaffReports.allowed(user),
                effectiveUserId
        );
    }

    @NonNull
    public static String buildBeaconSignatureFromSnap(@NonNull DocumentSnapshot snap, @NonNull SyncScope scope) {
        StringBuilder sb = new StringBuilder();
        sb.append(scope.signature).append("#");
        if (scope.usesMasterBeacon()) sb.append("M").append(readLong(snap, "masterVer")).append(":");
        if (scope.syncProducts) sb.append("P").append(readProductsBeaconVer(snap)).append(":");
        if (scope.syncAllSales) sb.append("S").append(readLong(snap, "salesVer")).append(":");
        if (scope.syncAllPurchases) sb.append("B").append(readLong(snap, "purchasesVer")).append(":");
        if (scope.syncAllReturns) sb.append("R").append(readLong(snap, "returnsVer")).append(":");
        if (scope.syncAllStockMovements) sb.append("K").append(readLong(snap, "stockVer")).append(":");
        if (scope.syncAllVouchers) sb.append("V").append(readVouchersBeaconVer(snap)).append(":");
        if (scope.syncAllJournals || scope.syncOwnJournals) sb.append("J").append(readLong(snap, "journalVer")).append(":");
        if (scope.usesMyTxBeacon()) sb.append("U").append(readUserTxVersion(snap, scope.userId));
        return sb.toString();
    }

    public static long readProductsBeaconVer(@NonNull DocumentSnapshot snap) {
        if (snap.contains("productsVer")) {
            return readLong(snap, "productsVer");
        }
        return readLong(snap, "masterVer") + readLong(snap, "stockVer");
    }

    public static long readVouchersBeaconVer(@NonNull DocumentSnapshot snap) {
        if (snap.contains("vouchersVer")) {
            return readLong(snap, "vouchersVer");
        }
        return readLong(snap, "journalVer");
    }

    public static long readUserTxVersion(@NonNull DocumentSnapshot snap, @Nullable String userId) {
        if (userId == null || userId.trim().isEmpty()) return 0L;
        Object raw = snap.get("userTxVer");
        if (raw instanceof Map) {
            Object v = ((Map<?, ?>) raw).get(userId.trim());
            if (v instanceof Number) return ((Number) v).longValue();
        }
        return readLong(snap, "salesVer") + readLong(snap, "returnsVer") + readLong(snap, "journalVer");
    }

    public static String cursorKey(@NonNull String collection) {
        return CURSOR_PREFIX + collection;
    }

    public static String myCursorKey(@NonNull String collection, @NonNull String userId) {
        return CURSOR_PREFIX + "my_" + collection + "_" + userId;
    }

    public static String verKey(@NonNull String scopeName) {
        return VER_PREFIX + scopeName;
    }

    public static void resetAllSyncState(@NonNull PrefsManager prefs) {
        prefs.clearKeysWithPrefix(CURSOR_PREFIX);
        prefs.clearKeysWithPrefix(VER_PREFIX);
        prefs.saveLong(PrefsManager.KEY_SYNC_CURSOR_MS, 0L);
        prefs.saveString(PrefsManager.KEY_LAST_BEACON_SIG, "");
        prefs.saveString(PrefsManager.KEY_LAST_SYNC_SCOPE_SIG, "");
    }

    public static void handleScopeTransition(@NonNull PrefsManager prefs, @NonNull SyncScope scope) {
        String prevSig = prefs.getString(PrefsManager.KEY_LAST_SYNC_SCOPE_SIG, "");
        if (scope.signature.equals(prevSig)) return;

        int prevPipe = prevSig.indexOf('|');
        int newPipe = scope.signature.indexOf('|');
        String prevUid = prevPipe >= 0 ? prevSig.substring(prevPipe + 1) : "";
        String newUid = newPipe >= 0 ? scope.signature.substring(newPipe + 1) : "";

        if (prevSig.isEmpty() || !prevUid.equals(newUid) || prevPipe != newPipe) {
            prefs.saveString(PrefsManager.KEY_LAST_BEACON_SIG, "");
            if (!prevUid.isEmpty() && !prevUid.equals(newUid)) {
                resetAllSyncState(prefs);
            }
            prefs.saveString(PrefsManager.KEY_LAST_SYNC_SCOPE_SIG, scope.signature);
            return;
        }

        String[] collectionsByBit = new String[]{
                null, "members", "currencies", "accounts", "warehouses", "boxes",
                "contacts", "employees", "products", "sales", null, "purchases",
                "returns", null, "vouchers", null, "stock_movements", "journal_entries"
        };
        String[] verByBit = new String[]{
                null, "master", "master", "master", "master", "master", "master", "master",
                "products", "sales", "myTx", "purchases", "returns", "myTx", "vouchers", "myTx",
                "stock", "journal"
        };

        for (int i = 0; i < prevPipe && i < collectionsByBit.length; i++) {
            if (prevSig.charAt(i) == '0' && scope.signature.charAt(i) == '1') {
                String col = collectionsByBit[i];
                if (col != null) prefs.saveLong(cursorKey(col), 0L);
                if (verByBit[i] != null) prefs.saveLong(verKey(verByBit[i]), -1L);
                if (i == 10) prefs.saveLong(myCursorKey("sales", scope.userId), 0L);
                if (i == 13) prefs.saveLong(myCursorKey("returns", scope.userId), 0L);
                if (i == 15) prefs.saveLong(myCursorKey("vouchers", scope.userId), 0L);
            }
        }
        prefs.saveString(PrefsManager.KEY_LAST_BEACON_SIG, "");
        prefs.saveString(PrefsManager.KEY_LAST_SYNC_SCOPE_SIG, scope.signature);
    }

    public static boolean hasAnyUnsyncedRecordsSync(@NonNull AppDatabase db) {
        return db.userDao().hasPendingMembers() || isNotEmpty(db.shiftDao().getUnsyncedShiftsSync())
                || isNotEmpty(db.currencyDao().getUnsyncedCurrenciesSync())
                || isNotEmpty(db.accountDao().getUnsyncedAccountsSync())
                || isNotEmpty(db.storeDao().getUnsyncedStoresSync())
                || isNotEmpty(db.boxDao().getUnsyncedBoxesSync())
                || isNotEmpty(db.partnerDao().getUnsyncedPartnersSync())
                || isNotEmpty(db.employeeDao().getUnsyncedEmployeesSync())
                || isNotEmpty(db.productDao().getUnsyncedProductsSync())
                || isNotEmpty(db.invoiceDao().getUnsyncedPostedHeadersSync())
                || isNotEmpty(db.voucherDao().getUnsyncedVouchersSync())
                || isNotEmpty(db.stockMovementDao().getUnsyncedMovementsSync())
                || isNotEmpty(db.journalDao().getUnsyncedEntriesSync());
    }

    private static boolean isNotEmpty(@Nullable List<?> list) {
        return list != null && !list.isEmpty();
    }

    private static long readLong(@NonNull DocumentSnapshot snap, @NonNull String key) {
        Long v = snap.getLong(key);
        return v != null ? v : 0L;
    }
}
