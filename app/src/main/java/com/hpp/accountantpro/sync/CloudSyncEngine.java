package com.hpp.accountantpro.sync;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.CollectionReference;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.SetOptions;
import com.google.firebase.firestore.WriteBatch;
import com.hpp.accountantpro.accounting.AccountingEngine;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.cloud.CloudAuthRepository;
import com.hpp.accountantpro.data.cloud.CloudEmployeeRepository;
import com.hpp.accountantpro.data.entities.*;
import com.hpp.accountantpro.data.enums.InvoiceType;
import com.hpp.accountantpro.utils.AccountConstants;
import com.hpp.accountantpro.utils.DeviceInfoHelper;
import com.hpp.accountantpro.utils.ImageMediaManager;
import com.hpp.accountantpro.utils.PrefsManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * محرك المزامنة السحابية الشامل ثنائي الاتجاه (المرحلة S.5):
 * 1) Push Outbox: يرفع السجلات غير المتزامنة (is_synced = 0) على دفعات ذرّية مع تحديث sync_beacons/master.
 * 2) Pull Delta/Full: يسحب البيانات المرجعية والصور والفواتير والسندات والحركات والقيود بالترتيب الهرمي الآمن.
 * 3) Ledger Reconciliation: يعيد احتساب المخزون والحسابات والشركاء والصناديق من الدفاتر غير القابلة للتعديل.
 */
public final class CloudSyncEngine {

    private static final String TAG = "CloudSyncEngine";
    private static final String COL_COMPANIES = "companies";
    private static final int MAX_BATCH_OPS = 320;
    private static final long IO_TIMEOUT_SEC = 25L;
    private static final long CURSOR_OVERLAP_MS = 5000L;

    private static final AtomicBoolean IS_RUNNING = new AtomicBoolean(false);
    private static final AtomicBoolean PENDING_RESYNC = new AtomicBoolean(false);
    private static final Set<Runnable> SYNC_LISTENERS = new CopyOnWriteArraySet<>();

    public static void requestFollowUpIfRunning() {
        if (IS_RUNNING.get()) {
            PENDING_RESYNC.set(true);
        }
    }

    private CloudSyncEngine() {}

    public static void addSyncListener(@NonNull Runnable listener) {
        SYNC_LISTENERS.add(listener);
    }

    public static void removeSyncListener(@NonNull Runnable listener) {
        SYNC_LISTENERS.remove(listener);
    }

    private static void notifySyncListeners() {
        for (Runnable r : SYNC_LISTENERS) {
            try { r.run(); } catch (Throwable ignored) {}
        }
    }

    public static boolean syncNowSync(@NonNull Context context) {
        final Context appCtx = context.getApplicationContext();
        final PrefsManager prefs = PrefsManager.getInstance(appCtx);
        final String authType = prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
        final String companyId = prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");

        if ("GUEST".equals(authType) || companyId.trim().isEmpty()) {
            return true;
        }
        if (!prefs.getBoolean(PrefsManager.KEY_ENABLE_CLOUD_SYNC, true)) {
            return true;
        }
        if (!IS_RUNNING.compareAndSet(false, true)) {
            PENDING_RESYNC.set(true);
            return true;
        }

        try {
            FirebaseFirestore fs = FirebaseFirestore.getInstance();
            AppDatabase roomDb = AppDatabase.getDatabase(appCtx);
            String deviceId = DeviceInfoHelper.getOrCreateDeviceId(appCtx);
            String branchId = DeviceInfoHelper.getOrCreateDefaultBranchId(appCtx);
            String actorId = resolveActorId(prefs);
            boolean isSignedInOwner = FirebaseAuth.getInstance().getCurrentUser() != null;
            DocumentReference compRef = fs.collection(COL_COMPANIES).document(companyId);

            int passes = 0;
            boolean anyError = false;
            do {
                PENDING_RESYNC.set(false);
                passes++;
                int pushedCount = pushAllUnsyncedSync(appCtx, fs, compRef, roomDb, deviceId, branchId, actorId, isSignedInOwner);
                PullOutcome outcome = pullFromCloudSync(appCtx, prefs, compRef, roomDb);
                if (outcome.hadPartialError) {
                    anyError = true;
                }
                prefs.saveLong(PrefsManager.KEY_LAST_SYNC_TIME, System.currentTimeMillis());
                Log.d(TAG, "Sync pass #" + passes + " done: pushed=" + pushedCount + ", pulled=" + outcome.pulledCount + ", partialErr=" + outcome.hadPartialError);
                if (outcome.pulledCount > 0) {
                    notifySyncListeners();
                }
            } while (PENDING_RESYNC.get() && passes < 3);

            return !anyError;
        } catch (Throwable t) {
            Log.w(TAG, "CloudSyncEngine run failed: " + t.getMessage());
            return false;
        } finally {
            IS_RUNNING.set(false);
        }
    }

    // =========================================================================
    // المرحلة 1: دفع التعديلات المحلية (Push Outbox)
    // =========================================================================

    private static int pushAllUnsyncedSync(Context appCtx,
                                           FirebaseFirestore fs,
                                           DocumentReference compRef,
                                           AppDatabase roomDb,
                                           String deviceId,
                                           String branchId,
                                           String actorId,
                                           boolean isSignedInOwner) throws Exception {
        // خرائط مساعدة لتضمين الرموز (code) مع المعرّفات لضمان التطابق بين الأجهزة
        Map<String, Account> accById = new HashMap<>();
        List<Account> allAccs = roomDb.accountDao().getAllAccountsFullSync();
        if (allAccs != null) {
            for (Account a : allAccs) accById.put(a.id, a);
        }
        Map<String, Currency> curById = new HashMap<>();
        List<Currency> allCurs = roomDb.currencyDao().getAllCurrenciesSync();
        if (allCurs != null) {
            for (Currency c : allCurs) curById.put(c.id, c);
        }

        int totalPushed = 0;
        boolean touchedMaster = false;
        boolean touchedSales = false;
        boolean touchedPurchases = false;
        boolean touchedReturns = false;
        boolean touchedStock = false;
        boolean touchedJournal = false;

        // 1. العملات
        List<Currency> unsyncedCurs = roomDb.currencyDao().getUnsyncedCurrenciesSync();
        if (unsyncedCurs != null && !unsyncedCurs.isEmpty()) {
            List<PendingWrite> writes = new ArrayList<>();
            for (Currency c : unsyncedCurs) {
                Map<String, Object> m = baseCloudMap(c.id, c.createdAt, c.updatedAt, c.isDeleted, deviceId, actorId);
                m.put("name", safeStr(c.name));
                m.put("code", safeStr(c.code));
                m.put("symbol", safeStr(c.symbol));
                m.put("subunitName", safeStr(c.subunitName));
                m.put("exchangeRate", c.exchangeRate);
                m.put("isBaseCurrency", c.isBaseCurrency);
                writes.add(new PendingWrite(compRef.collection("currencies").document(c.id), m, true));
            }
            if (commitBatchedWritesSafe(fs, writes, "currencies")) {
                for (Currency c : unsyncedCurs) roomDb.currencyDao().markSyncedSync(c.id);
            }
            totalPushed += unsyncedCurs.size();
            touchedMaster = true;
        }

        // 2. الحسابات
        List<Account> unsyncedAccs = roomDb.accountDao().getUnsyncedAccountsSync();
        if (unsyncedAccs != null && !unsyncedAccs.isEmpty()) {
            List<PendingWrite> writes = new ArrayList<>();
            for (Account a : unsyncedAccs) {
                Map<String, Object> m = baseCloudMap(a.id, a.createdAt, a.updatedAt, a.isDeleted, deviceId, actorId);
                m.put("name", safeStr(a.name));
                m.put("code", safeStr(a.code));
                m.put("parentId", a.parentId);
                Account parent = a.parentId != null ? accById.get(a.parentId) : null;
                m.put("parentCode", parent != null ? safeStr(parent.code) : "");
                m.put("type", safeStr(a.type));
                m.put("nature", safeStr(a.nature));
                m.put("level", a.level);
                m.put("isLeaf", a.isLeaf);
                m.put("isActive", a.isActive);
                m.put("isSystem", a.isSystem);
                writes.add(new PendingWrite(compRef.collection("accounts").document(a.id), m, true));
            }
            if (commitBatchedWritesSafe(fs, writes, "accounts")) {
                for (Account a : unsyncedAccs) roomDb.accountDao().markSyncedSync(a.id);
            }
            totalPushed += unsyncedAccs.size();
            touchedMaster = true;
        }

        // 3. المخازن (تُرفع بواسطة المالك/المسجّل توافقاً مع firestore.rules)
        if (isSignedInOwner) {
            List<Store> unsyncedStores = roomDb.storeDao().getUnsyncedStoresSync();
            if (unsyncedStores != null && !unsyncedStores.isEmpty()) {
                List<PendingWrite> writes = new ArrayList<>();
                for (Store s : unsyncedStores) {
                    Map<String, Object> m = baseCloudMap(s.id, s.createdAt, s.updatedAt, s.isDeleted, deviceId, actorId);
                    m.put("branchId", branchId);
                    m.put("name", safeStr(s.name));
                    m.put("location", safeStr(s.location));
                    writes.add(new PendingWrite(compRef.collection("warehouses").document(s.id), m, true));
                }
                if (commitBatchedWritesSafe(fs, writes, "warehouses")) {
                    for (Store s : unsyncedStores) roomDb.storeDao().markSyncedSync(s.id);
                }
                totalPushed += unsyncedStores.size();
                touchedMaster = true;
            }
        }

        // 4. الصناديق
        List<Box> unsyncedBoxes = roomDb.boxDao().getUnsyncedBoxesSync();
        if (unsyncedBoxes != null && !unsyncedBoxes.isEmpty()) {
            List<PendingWrite> writes = new ArrayList<>();
            for (Box b : unsyncedBoxes) {
                Map<String, Object> m = baseCloudMap(b.id, b.createdAt, b.updatedAt, b.isDeleted, deviceId, actorId);
                m.put("name", safeStr(b.name));
                m.put("currencyId", b.currencyId);
                Currency cur = b.currencyId != null ? curById.get(b.currencyId) : null;
                m.put("currencyCode", cur != null ? safeStr(cur.code) : "");
                m.put("accountId", b.accountId);
                Account acc = b.accountId != null ? accById.get(b.accountId) : null;
                m.put("accountCode", acc != null ? safeStr(acc.code) : AccountConstants.CODE_CASH_BOXES);
                writes.add(new PendingWrite(compRef.collection("boxes").document(b.id), m, true));
            }
            if (commitBatchedWritesSafe(fs, writes, "boxes")) {
                for (Box b : unsyncedBoxes) roomDb.boxDao().markSyncedSync(b.id);
            }
            totalPushed += unsyncedBoxes.size();
            touchedMaster = true;
        }

        // 5. العملاء والموردون (contacts)
        List<Partner> unsyncedPartners = roomDb.partnerDao().getUnsyncedPartnersSync();
        if (unsyncedPartners != null && !unsyncedPartners.isEmpty()) {
            List<PendingWrite> writes = new ArrayList<>();
            for (Partner p : unsyncedPartners) {
                Map<String, Object> m = baseCloudMap(p.id, p.createdAt, p.updatedAt, p.isDeleted, deviceId, actorId);
                m.put("name", safeStr(p.name));
                m.put("businessName", safeStr(p.businessName));
                m.put("type", safeStr(p.type));
                m.put("phone", safeStr(p.phone));
                m.put("email", safeStr(p.email));
                m.put("address", safeStr(p.address));
                m.put("taxNumber", safeStr(p.taxNumber));
                m.put("bankAccount", safeStr(p.bankAccount));
                m.put("notes", safeStr(p.notes));
                m.put("creditLimit", p.creditLimit);
                m.put("accountId", p.accountId);
                Account acc = p.accountId != null ? accById.get(p.accountId) : null;
                m.put("accountCode", acc != null ? safeStr(acc.code) : "");
                writes.add(new PendingWrite(compRef.collection("contacts").document(p.id), m, true));
            }
            if (commitBatchedWritesSafe(fs, writes, "contacts")) {
                for (Partner p : unsyncedPartners) roomDb.partnerDao().markSyncedSync(p.id);
            }
            totalPushed += unsyncedPartners.size();
            touchedMaster = true;
        }

        // 5.ب الموظفون (employees المربوطون بالأستاذ العام 2103)
        List<Employee> unsyncedEmps = roomDb.employeeDao().getUnsyncedEmployeesSync();
        if (unsyncedEmps != null && !unsyncedEmps.isEmpty()) {
            List<PendingWrite> writes = new ArrayList<>();
            for (Employee e : unsyncedEmps) {
                Map<String, Object> m = baseCloudMap(e.id, e.createdAt, e.updatedAt, e.isDeleted, deviceId, actorId);
                m.put("fullName", safeStr(e.fullName));
                m.put("phone", safeStr(e.phone));
                m.put("email", safeStr(e.email));
                m.put("jobTitle", safeStr(e.jobTitle));
                m.put("jobDescription", safeStr(e.jobDescription));
                m.put("baseSalary", e.baseSalary);
                m.put("hireDate", e.hireDate);
                m.put("accountId", e.accountId);
                Account acc = e.accountId != null ? accById.get(e.accountId) : null;
                m.put("accountCode", acc != null ? safeStr(acc.code) : "");
                m.put("isActive", e.isActive);
                m.put("notes", safeStr(e.notes));
                writes.add(new PendingWrite(compRef.collection("employees").document(e.id), m, true));
            }
            if (commitBatchedWritesSafe(fs, writes, "employees")) {
                for (Employee e : unsyncedEmps) roomDb.employeeDao().markSyncedSync(e.id);
                totalPushed += unsyncedEmps.size();
                touchedMaster = true;
            }
        }

        // 6. الأصناف + وحدات التعبئة المضمّنة + رفع صورها المضغوطة
        List<Product> unsyncedProds = roomDb.productDao().getUnsyncedProductsSync();
        if (unsyncedProds != null && !unsyncedProds.isEmpty()) {
            List<PendingWrite> writes = new ArrayList<>();
            for (Product p : unsyncedProds) {
                Map<String, Object> m = baseCloudMap(p.id, p.createdAt, p.updatedAt, p.isDeleted, deviceId, actorId);
                m.put("name", safeStr(p.name));
                m.put("barcode", p.barcode);
                m.put("type", safeStr(p.type));
                m.put("description", safeStr(p.description));
                m.put("imageMediaId", p.imageMediaId);
                m.put("imageHash", p.imageHash);
                m.put("costPrice", p.costPrice);
                m.put("sellPriceRetail", p.sellPriceRetail);
                m.put("sellPriceWholesale", p.sellPriceWholesale);
                m.put("taxPercent", p.taxPercent);
                m.put("unitName", safeStr(p.unitName));
                m.put("categoryName", safeStr(p.categoryName));
                m.put("minStockAlert", p.minStockAlert);
                m.put("expiryDate", p.expiryDate);
                m.put("defaultStoreId", p.defaultStoreId);
                m.put("defaultSupplierId", p.defaultSupplierId);
                m.put("isActive", p.isActive);

                List<ProductUnit> pUnits = roomDb.productUnitDao().getUnitsForProductSync(p.id);
                List<Map<String, Object>> unitMaps = new ArrayList<>();
                if (pUnits != null) {
                    for (ProductUnit u : pUnits) {
                        Map<String, Object> um = new HashMap<>();
                        um.put("id", u.id);
                        um.put("unitName", safeStr(u.unitName));
                        um.put("conversionFactor", u.conversionFactor);
                        um.put("barcode", u.barcode);
                        um.put("sellPriceRetail", u.sellPriceRetail);
                        um.put("sellPriceWholesale", u.sellPriceWholesale);
                        um.put("costPrice", u.costPrice);
                        um.put("isDefaultPurchase", u.isDefaultPurchase);
                        um.put("sortOrder", u.sortOrder);
                        unitMaps.add(um);
                    }
                }
                m.put("units", unitMaps);
                List<StockBalance> prodBalances = roomDb.stockDao().getBalancesForProductSync(p.id);
                List<Map<String, Object>> stockMaps = new ArrayList<>();
                if (prodBalances != null) {
                    for (StockBalance sb : prodBalances) {
                        Map<String, Object> sm = new HashMap<>();
                        sm.put("storeId", sb.storeId);
                        sm.put("quantity", sb.quantity);
                        sm.put("lastUpdated", sb.lastUpdated);
                        stockMaps.add(sm);
                    }
                }
                m.put("stockBalances", stockMaps);
                writes.add(new PendingWrite(compRef.collection("products").document(p.id), m, true));

                if (p.imagePath != null && !p.imagePath.trim().isEmpty()
                        && p.imageMediaId != null && !p.imageMediaId.trim().isEmpty()) {
                    ImageMediaManager.uploadMediaAsync(appCtx, p.imageMediaId, "PRODUCT", p.imagePath, p.imageHash);
                }
            }
            if (commitBatchedWritesSafe(fs, writes, "products")) {
                for (Product p : unsyncedProds) roomDb.productDao().markSyncedSync(p.id);
            }
            totalPushed += unsyncedProds.size();
            touchedMaster = true;
        }

        // 7. الفواتير المرحّلة (sales / purchases / returns) بسطورها المضمّنة
        List<InvoiceHeader> unsyncedInvs = roomDb.invoiceDao().getUnsyncedPostedHeadersSync();
        if (unsyncedInvs != null && !unsyncedInvs.isEmpty()) {
            List<PendingWrite> writes = new ArrayList<>();
            for (InvoiceHeader h : unsyncedInvs) {
                String col;
                if (InvoiceType.PURCHASE.name().equals(h.type)) {
                    col = "purchases";
                    touchedPurchases = true;
                } else if (InvoiceType.SALES_RETURN.name().equals(h.type) || InvoiceType.PURCHASE_RETURN.name().equals(h.type)) {
                    col = "returns";
                    touchedReturns = true;
                } else {
                    col = "sales";
                    touchedSales = true;
                }

                Map<String, Object> m = baseCloudMap(h.id, h.createdAt, h.updatedAt, h.isDeleted, deviceId, actorId);
                m.put("branchId", branchId);
                m.put("invoiceNumber", safeStr(h.invoiceNumber));
                m.put("date", h.date != null ? h.date : System.currentTimeMillis());
                m.put("type", safeStr(h.type));
                m.put("status", safeStr(h.status));
                m.put("paymentType", safeStr(h.paymentType));
                m.put("partnerId", h.partnerId);
                m.put("userId", h.userId);
                m.put("boxId", h.boxId);
                m.put("currencyId", h.currencyId);
                m.put("referenceInvoiceId", h.referenceInvoiceId);
                m.put("notes", h.notes);
                m.put("exchangeRate", h.exchangeRate);
                m.put("receivedAmount", h.receivedAmount);
                m.put("localEquivalent", h.localEquivalent);
                m.put("totalAmount", h.totalAmount);
                m.put("discountAmount", h.discountAmount);
                m.put("totalDiscount", h.totalDiscount);
                m.put("taxAmount", h.taxAmount);
                m.put("netAmount", h.netAmount);
                m.put("paidAmount", h.paidAmount);
                m.put("remainingAmount", h.remainingAmount);

                List<InvoiceDetail> rawDetails = roomDb.invoiceDao().getRawDetailsByInvoiceIdSync(h.id);
                List<Map<String, Object>> itemMaps = new ArrayList<>();
                if (rawDetails != null) {
                    for (InvoiceDetail d : rawDetails) {
                        Map<String, Object> dm = new HashMap<>();
                        dm.put("id", d.id);
                        dm.put("productId", d.productId);
                        dm.put("storeId", d.storeId);
                        dm.put("unitName", d.unitName);
                        dm.put("unitId", d.unitId);
                        dm.put("conversionFactor", d.conversionFactor > 0.0 ? d.conversionFactor : 1.0);
                        dm.put("quantity", d.quantity);
                        dm.put("price", d.price);
                        dm.put("costPrice", d.costPrice);
                        dm.put("discount", d.discount);
                        dm.put("taxAmount", d.taxAmount);
                        dm.put("total", d.total);
                        itemMaps.add(dm);
                    }
                }
                m.put("items", itemMaps);
                writes.add(new PendingWrite(compRef.collection(col).document(h.id), m, true));
            }
            if (commitBatchedWritesSafe(fs, writes, "invoices")) {
                for (InvoiceHeader h : unsyncedInvs) roomDb.invoiceDao().markHeaderSyncedSync(h.id);
            }
            totalPushed += unsyncedInvs.size();
        }

        // 8. السندات (vouchers)
        List<Voucher> unsyncedVouchers = roomDb.voucherDao().getUnsyncedVouchersSync();
        if (unsyncedVouchers != null && !unsyncedVouchers.isEmpty()) {
            List<PendingWrite> writes = new ArrayList<>();
            for (Voucher v : unsyncedVouchers) {
                Map<String, Object> m = baseCloudMap(v.id, v.createdAt, v.updatedAt, v.isDeleted, deviceId, actorId);
                m.put("branchId", branchId);
                m.put("voucherNumber", safeStr(v.voucherNumber));
                m.put("type", safeStr(v.type));
                m.put("amount", v.amount);
                m.put("boxId", v.boxId);
                m.put("partnerId", v.partnerId);
                m.put("accountId", v.accountId);
                Account acc = v.accountId != null ? accById.get(v.accountId) : null;
                m.put("accountCode", acc != null ? safeStr(acc.code) : "");
                m.put("userId", v.userId);
                m.put("description", v.description);
                m.put("date", v.date != null ? v.date : System.currentTimeMillis());
                m.put("invoiceId", v.invoiceId);
                m.put("currencyAmount", v.currencyAmount);
                m.put("currencySymbol", v.currencySymbol);
                m.put("exchangeRate", v.exchangeRate);
                writes.add(new PendingWrite(compRef.collection("vouchers").document(v.id), m, true));
            }
            if (commitBatchedWritesSafe(fs, writes, "vouchers")) {
                for (Voucher v : unsyncedVouchers) roomDb.voucherDao().markSyncedSync(v.id);
            }
            totalPushed += unsyncedVouchers.size();
            touchedJournal = true;
        }

        // 9. حركات المخزون (Append-Only: stock_movements)
        List<StockMovement> unsyncedMoves = roomDb.stockMovementDao().getUnsyncedMovementsSync();
        if (unsyncedMoves != null && !unsyncedMoves.isEmpty()) {
            List<PendingWrite> writes = new ArrayList<>();
            for (StockMovement sm : unsyncedMoves) {
                Map<String, Object> m = baseCloudMap(sm.id, sm.createdAt, sm.updatedAt, sm.isDeleted, deviceId, actorId);
                m.put("branchId", branchId);
                m.put("movementDate", sm.movementDate);
                m.put("productId", sm.productId);
                m.put("storeId", sm.storeId);
                m.put("movementType", safeStr(sm.movementType));
                m.put("quantityIn", sm.quantityIn);
                m.put("quantityOut", sm.quantityOut);
                m.put("unitCost", sm.unitCost);
                m.put("balanceAfter", sm.balanceAfter);
                m.put("referenceType", sm.referenceType);
                m.put("referenceId", sm.referenceId);
                m.put("notes", sm.notes);
                m.put("userId", sm.userId);
                writes.add(new PendingWrite(compRef.collection("stock_movements").document(sm.id), m, false));
            }
            if (commitAppendOnlyWritesSafe(fs, writes, "stock_movements")) {
                for (StockMovement sm : unsyncedMoves) roomDb.stockMovementDao().markSyncedSync(sm.id);
            }
            totalPushed += unsyncedMoves.size();
            touchedStock = true;
        }

        // 10. قيود اليومية (Append-Only: journal_entries مع سطورها المضمّنة)
        List<JournalEntry> unsyncedJes = roomDb.journalDao().getUnsyncedEntriesSync();
        if (unsyncedJes != null && !unsyncedJes.isEmpty()) {
            List<PendingWrite> writes = new ArrayList<>();
            for (JournalEntry je : unsyncedJes) {
                Map<String, Object> m = baseCloudMap(je.id, je.createdAt, je.updatedAt, je.isDeleted, deviceId, actorId);
                m.put("branchId", branchId);
                m.put("entryNumber", safeStr(je.entryNumber));
                m.put("entryDate", je.entryDate);
                m.put("referenceType", je.referenceType);
                m.put("referenceId", je.referenceId);
                m.put("description", je.description);
                m.put("totalDebit", je.totalDebit);
                m.put("totalCredit", je.totalCredit);
                m.put("status", safeStr(je.status));
                m.put("reversedByEntryId", je.reversedByEntryId);
                m.put("userId", je.userId);
                m.put("fiscalYear", je.fiscalYear);

                List<JournalEntryLine> jeLines = roomDb.journalDao().getLinesByEntryIdSync(je.id);
                List<Map<String, Object>> lineMaps = new ArrayList<>();
                if (jeLines != null) {
                    for (JournalEntryLine l : jeLines) {
                        Map<String, Object> lm = new HashMap<>();
                        lm.put("id", l.id);
                        lm.put("accountId", l.accountId);
                        Account acc = accById.get(l.accountId);
                        lm.put("accountCode", acc != null ? safeStr(acc.code) : "");
                        lm.put("partnerId", l.partnerId);
                        lm.put("description", l.description);
                        lm.put("debit", l.debit);
                        lm.put("credit", l.credit);
                        lm.put("currencyId", l.currencyId);
                        lm.put("exchangeRate", l.exchangeRate);
                        lm.put("foreignAmount", l.foreignAmount);
                        lm.put("lineOrder", l.lineOrder);
                        lineMaps.add(lm);
                    }
                }
                m.put("lines", lineMaps);
                writes.add(new PendingWrite(compRef.collection("journal_entries").document(je.id), m, false));
            }
            if (commitAppendOnlyWritesSafe(fs, writes, "journal_entries")) {
                for (JournalEntry je : unsyncedJes) roomDb.journalDao().markEntrySyncedSync(je.id);
            }
            totalPushed += unsyncedJes.size();
            touchedJournal = true;
        }

        // 11. ترقية منارة المزامنة (sync_beacons/master) لإشعار بقية الأجهزة لحظياً
        if (totalPushed > 0) {
            Map<String, Object> beacon = new HashMap<>();
            if (touchedMaster) beacon.put("masterVer", FieldValue.increment(1));
            if (touchedSales) beacon.put("salesVer", FieldValue.increment(1));
            if (touchedPurchases) beacon.put("purchasesVer", FieldValue.increment(1));
            if (touchedReturns) beacon.put("returnsVer", FieldValue.increment(1));
            if (touchedStock) beacon.put("stockVer", FieldValue.increment(1));
            if (touchedJournal) beacon.put("journalVer", FieldValue.increment(1));
            beacon.put("lastDeviceId", deviceId);
            beacon.put("serverUpdatedAt", FieldValue.serverTimestamp());
            Tasks.await(compRef.collection("sync_beacons").document("master").set(beacon, SetOptions.merge()),
                    IO_TIMEOUT_SEC, TimeUnit.SECONDS);
        }

        return totalPushed;
    }

    // =========================================================================
    // المرحلة 2: سحب البيانات من السحابة وإعادة توازن دفتر الأستاذ (Pull)
    // =========================================================================

    private static class PullOutcome {
        final int pulledCount;
        final boolean hadPartialError;
        PullOutcome(int pulledCount, boolean hadPartialError) {
            this.pulledCount = pulledCount;
            this.hadPartialError = hadPartialError;
        }
    }

    private static List<DocumentSnapshot> fetchCollectionSafe(CollectionReference col,
                                                              long querySinceMs,
                                                              long[] maxServerMs,
                                                              boolean[] hadErrorFlag,
                                                              String label) {
        try {
            return fetchCollection(col, querySinceMs, maxServerMs);
        } catch (Throwable t) {
            Log.w(TAG, "Pull failed for collection [" + label + "]: " + t.getMessage());
            hadErrorFlag[0] = true;
            return Collections.emptyList();
        }
    }

    private static PullOutcome pullFromCloudSync(Context appCtx,
                                                 PrefsManager prefs,
                                                 DocumentReference compRef,
                                                 AppDatabase roomDb) {
        long cursorMs = prefs.getLong(PrefsManager.KEY_SYNC_CURSOR_MS, 0L);
        long querySinceMs = cursorMs > CURSOR_OVERLAP_MS ? (cursorMs - CURSOR_OVERLAP_MS) : 0L;
        long[] maxServerMs = new long[]{cursorMs};
        boolean[] hadPartialError = new boolean[]{false};

        int pulledTotal = 0;
        boolean needFinancialReconcile = false;

        // 0. تحديث بيانات وصور المنشأة (الشعار/الختم/التوقيع) عند الاستعادة الكاملة
        if (cursorMs == 0L) {
            try {
                DocumentSnapshot compDoc = Tasks.await(compRef.get(), IO_TIMEOUT_SEC, TimeUnit.SECONDS);
                if (compDoc != null && compDoc.exists()) {
                    ImageMediaManager.restoreCompanyBrandImagesFromDoc(appCtx, compDoc);
                }
            } catch (Throwable t) {
                Log.w(TAG, "Brand image restore skipped: " + t.getMessage());
            }
        }

        // خرائط مطابقة المعرّفات بين الأجهزة (لضمان عدم كسر FK أو UNIQUE code)
        Map<String, String> currencyIdRemap = new HashMap<>();
        Map<String, String> accountIdRemap = new HashMap<>();
        Map<String, String> storeIdRemap = new HashMap<>();
        Map<String, String> boxIdRemap = new HashMap<>();

        // 1. الأعضاء والموظفون (members -> users)
        List<DocumentSnapshot> memberDocs = fetchCollectionSafe(compRef.collection("members"), querySinceMs, maxServerMs, hadPartialError, "members");
        for (DocumentSnapshot doc : memberDocs) {
            String role = doc.getString("role");
            if ("owner".equalsIgnoreCase(role)) continue;
            String memberId = doc.getId();
            int maxDev = CloudAuthRepository.extractMaxDevices(doc);
            User emp = CloudEmployeeRepository.mapMemberDocToUser(doc, memberId, maxDev);
            emp.isSynced = true;
            User existing = roomDb.userDao().getUserByIdSync(memberId);
            if (existing != null) roomDb.userDao().update(emp); else roomDb.userDao().insert(emp);
            pulledTotal++;
        }

        // 2. العملات (currencies)
        List<DocumentSnapshot> curDocs = fetchCollectionSafe(compRef.collection("currencies"), querySinceMs, maxServerMs, hadPartialError, "currencies");
        for (DocumentSnapshot doc : curDocs) {
            String remoteId = doc.getId();
            String code = safeStr(doc.getString("code"));
            if (code.isEmpty()) continue;

            Currency byId = roomDb.currencyDao().getCurrencyByIdSync(remoteId);
            Currency byCode = roomDb.currencyDao().getCurrencyByCodeSync(code);
            if (byId != null) {
                fillCurrencyFromDoc(byId, doc);
                roomDb.currencyDao().update(byId);
                currencyIdRemap.put(remoteId, byId.id);
            } else if (byCode != null) {
                fillCurrencyFromDoc(byCode, doc);
                roomDb.currencyDao().update(byCode);
                currencyIdRemap.put(remoteId, byCode.id);
            } else {
                Currency created = new Currency();
                created.id = remoteId;
                fillCurrencyFromDoc(created, doc);
                roomDb.currencyDao().insert(created);
                currencyIdRemap.put(remoteId, created.id);
            }
            pulledTotal++;
        }

        // 3. شجرة الحسابات (accounts) — مرتّبة هرمياً (المستوى ثم الرمز)
        List<DocumentSnapshot> accDocs = fetchCollectionSafe(compRef.collection("accounts"), querySinceMs, maxServerMs, hadPartialError, "accounts");
        Collections.sort(accDocs, (a, b) -> {
            long la = a.getLong("level") != null ? a.getLong("level") : 99L;
            long lb = b.getLong("level") != null ? b.getLong("level") : 99L;
            int cmp = Long.compare(la, lb);
            if (cmp != 0) return cmp;
            return safeStr(a.getString("code")).compareTo(safeStr(b.getString("code")));
        });
        for (DocumentSnapshot doc : accDocs) {
            String remoteId = doc.getId();
            String code = safeStr(doc.getString("code"));
            if (code.isEmpty()) continue;

            Account byId = roomDb.accountDao().getAccountByIdSync(remoteId);
            Account byCode = roomDb.accountDao().getAccountByCodeSync(code);
            if (byId != null) {
                fillAccountFromDoc(byId, doc, accountIdRemap, roomDb);
                roomDb.accountDao().update(byId);
                accountIdRemap.put(remoteId, byId.id);
            } else if (byCode != null) {
                fillAccountFromDoc(byCode, doc, accountIdRemap, roomDb);
                roomDb.accountDao().update(byCode);
                accountIdRemap.put(remoteId, byCode.id);
            } else {
                Account created = new Account();
                created.id = remoteId;
                fillAccountFromDoc(created, doc, accountIdRemap, roomDb);
                roomDb.accountDao().insert(created);
                accountIdRemap.put(remoteId, created.id);
            }
            pulledTotal++;
        }

        // 4. المخازن (warehouses -> stores)
        List<DocumentSnapshot> storeDocs = fetchCollectionSafe(compRef.collection("warehouses"), querySinceMs, maxServerMs, hadPartialError, "warehouses");
        for (DocumentSnapshot doc : storeDocs) {
            String remoteId = doc.getId();
            String name = safeStr(doc.getString("name"));
            if (name.isEmpty()) continue;

            Store existing = roomDb.storeDao().getStoreByIdSync(remoteId);
            if (existing != null) {
                existing.name = name;
                existing.location = safeStr(doc.getString("location"));
                existing.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
                existing.isSynced = true;
                existing.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());
                roomDb.storeDao().update(existing);
                storeIdRemap.put(remoteId, existing.id);
            } else {
                // تنظيف المخزن الافتراضي الفارغ على الجهاز الجديد إذا تطابق اسمه لتفادي التكرار البصري
                List<Store> locals = roomDb.storeDao().getAllStoresFullSync();
                if (locals != null) {
                    for (Store ls : locals) {
                        if (ls.name != null && ls.name.equalsIgnoreCase(name)
                                && !ls.id.equals(remoteId)
                                && roomDb.stockMovementDao().countMovementsByStoreSync(ls.id) == 0
                                && roomDb.invoiceDao().countDetailsByStoreSync(ls.id) == 0
                                && roomDb.productDao().countProductsByStoreSync(ls.id) == 0) {
                            roomDb.storeDao().deleteStoreByIdSync(ls.id);
                            break;
                        }
                    }
                }
                Store created = new Store();
                created.id = remoteId;
                created.name = name;
                created.location = safeStr(doc.getString("location"));
                created.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
                created.isSynced = true;
                created.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());
                roomDb.storeDao().insert(created);
                storeIdRemap.put(remoteId, created.id);
            }
            pulledTotal++;
        }

        // 5. الصناديق (boxes)
        List<DocumentSnapshot> boxDocs = fetchCollectionSafe(compRef.collection("boxes"), querySinceMs, maxServerMs, hadPartialError, "boxes");
        for (DocumentSnapshot doc : boxDocs) {
            String remoteId = doc.getId();
            String name = safeStr(doc.getString("name"));
            if (name.isEmpty()) continue;

            String resolvedCurId = resolveCurrencyId(doc.getString("currencyId"), doc.getString("currencyCode"), currencyIdRemap, roomDb);
            String resolvedAccId = resolveAccountId(doc.getString("accountId"), doc.getString("accountCode"), accountIdRemap, roomDb, AccountConstants.CODE_CASH_BOXES);

            Box existing = roomDb.boxDao().getBoxByIdSync(remoteId);
            if (existing != null) {
                existing.name = name;
                if (resolvedCurId != null) existing.currencyId = resolvedCurId;
                if (resolvedAccId != null) existing.accountId = resolvedAccId;
                existing.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
                existing.isSynced = true;
                existing.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());
                roomDb.boxDao().update(existing);
                boxIdRemap.put(remoteId, existing.id);
            } else {
                // إزالة الصندوق الافتراضي الفارغ المكرر على الجهاز الجديد
                List<Box> localBoxes = roomDb.boxDao().getAllBoxesSync();
                if (localBoxes != null) {
                    for (Box lb : localBoxes) {
                        if (lb.name != null && lb.name.equalsIgnoreCase(name)
                                && !lb.id.equals(remoteId)
                                && Math.abs(lb.balance) < 0.005
                                && roomDb.voucherDao().countVouchersByBoxSync(lb.id) == 0
                                && roomDb.invoiceDao().countInvoicesByBoxSync(lb.id) == 0) {
                            roomDb.boxDao().deleteBoxByIdSync(lb.id);
                            break;
                        }
                    }
                }
                Box created = new Box();
                created.id = remoteId;
                created.name = name;
                created.currencyId = resolvedCurId;
                created.accountId = resolvedAccId;
                created.balance = 0.0;
                created.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
                created.isSynced = true;
                created.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());
                roomDb.boxDao().insert(created);
                boxIdRemap.put(remoteId, created.id);
            }
            pulledTotal++;
        }

        // 6. العملاء والموردون (contacts -> partners)
        List<DocumentSnapshot> partnerDocs = fetchCollectionSafe(compRef.collection("contacts"), querySinceMs, maxServerMs, hadPartialError, "contacts");
        for (DocumentSnapshot doc : partnerDocs) {
            String remoteId = doc.getId();
            String resolvedAccId = resolveAccountId(doc.getString("accountId"), doc.getString("accountCode"), accountIdRemap, roomDb, null);
            Partner existing = roomDb.partnerDao().getPartnerByIdSync(remoteId);
            Partner p = existing != null ? existing : new Partner();
            p.id = remoteId;
            p.name = safeStr(doc.getString("name"));
            p.businessName = doc.getString("businessName");
            p.type = safeStr(doc.getString("type"));
            p.phone = doc.getString("phone");
            p.email = doc.getString("email");
            p.address = doc.getString("address");
            p.taxNumber = doc.getString("taxNumber");
            p.bankAccount = doc.getString("bankAccount");
            p.notes = doc.getString("notes");
            p.creditLimit = readDouble(doc, "creditLimit", 0.0);
            p.accountId = resolvedAccId;
            p.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
            p.isSynced = true;
            p.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());
            if (existing != null) roomDb.partnerDao().update(p); else roomDb.partnerDao().insert(p);
            pulledTotal++;
        }

        // 6.ب الموظفون (employees)
        List<DocumentSnapshot> empDocs = fetchCollectionSafe(compRef.collection("employees"), querySinceMs, maxServerMs, hadPartialError, "employees");
        for (DocumentSnapshot doc : empDocs) {
            String remoteId = doc.getId();
            String resolvedAccId = resolveAccountId(doc.getString("accountId"), doc.getString("accountCode"), accountIdRemap, roomDb, null);
            Employee existing = roomDb.employeeDao().getEmployeeByIdSync(remoteId);
            Employee e = existing != null ? existing : new Employee();
            e.id = remoteId;
            e.fullName = safeStr(doc.getString("fullName"));
            e.phone = doc.getString("phone");
            e.email = doc.getString("email");
            e.jobTitle = doc.getString("jobTitle");
            e.jobDescription = doc.getString("jobDescription");
            e.baseSalary = readDouble(doc, "baseSalary", 0.0);
            e.hireDate = readLong(doc, "hireDate", System.currentTimeMillis());
            e.accountId = resolvedAccId;
            e.isActive = !Boolean.FALSE.equals(doc.getBoolean("isActive"));
            e.notes = doc.getString("notes");
            e.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
            e.isSynced = true;
            e.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());
            if (existing != null) roomDb.employeeDao().update(e); else roomDb.employeeDao().insert(e);
            pulledTotal++;
        }

        // 7. الأصناف + وحدات التعبئة + استيراد الصور المضغوطة
        List<DocumentSnapshot> prodDocs = fetchCollectionSafe(compRef.collection("products"), querySinceMs, maxServerMs, hadPartialError, "products");
        for (DocumentSnapshot doc : prodDocs) {
            String remoteId = doc.getId();
            Product existing = roomDb.productDao().getProductByIdSync(remoteId);
            Product p = existing != null ? existing : new Product();
            p.id = remoteId;
            p.name = safeStr(doc.getString("name"));

            String bc = doc.getString("barcode");
            if (bc != null && bc.trim().isEmpty()) bc = null;
            if (bc != null && roomDb.productDao().checkBarcodeExistsExcluding(bc, remoteId) > 0) {
                bc = null; // تجنب كسر UNIQUE(barcode) عند التعارض الأوفلاين
            }
            p.barcode = bc;
            p.type = safeStr(doc.getString("type")).isEmpty() ? "GOODS" : doc.getString("type");
            p.description = doc.getString("description");
            p.imageMediaId = doc.getString("imageMediaId");
            p.imageHash = doc.getString("imageHash");
            if (p.imageMediaId != null && !p.imageMediaId.trim().isEmpty()) {
                p.imagePath = ImageMediaManager.getLocalMediaFile(appCtx, p.imageMediaId).getAbsolutePath();
                ImageMediaManager.downloadMediaAsync(appCtx, p.imageMediaId, p.imageHash, null);
            }
            p.costPrice = readDouble(doc, "costPrice", 0.0);
            p.sellPriceRetail = readDouble(doc, "sellPriceRetail", 0.0);
            p.sellPriceWholesale = readDouble(doc, "sellPriceWholesale", p.sellPriceRetail);
            p.taxPercent = readDouble(doc, "taxPercent", 0.0);
            p.unitName = safeStr(doc.getString("unitName"));
            p.categoryName = safeStr(doc.getString("categoryName"));
            p.minStockAlert = readDouble(doc, "minStockAlert", 0.0);
            p.expiryDate = doc.getLong("expiryDate");
            p.defaultStoreId = resolveValidStoreId(doc.getString("defaultStoreId"), storeIdRemap, roomDb);
            String supId = doc.getString("defaultSupplierId");
            p.defaultSupplierId = (supId != null && roomDb.partnerDao().getPartnerByIdSync(supId) != null) ? supId : null;
            p.isActive = !Boolean.FALSE.equals(doc.getBoolean("isActive"));
            p.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
            p.isSynced = true;
            p.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());

            if (existing != null) roomDb.productDao().update(p); else roomDb.productDao().insert(p);

            // استيراد وحدات التعبئة المضمّنة
            Object unitsObj = doc.get("units");
            if (unitsObj instanceof List) {
                roomDb.productUnitDao().deleteByProductId(p.id);
                List<ProductUnit> parsedUnits = new ArrayList<>();
                List<?> rawUnits = (List<?>) unitsObj;
                int order = 0;
                for (Object item : rawUnits) {
                    if (!(item instanceof Map)) continue;
                    Map<?, ?> um = (Map<?, ?>) item;
                    ProductUnit u = new ProductUnit();
                    String uId = asStr(um.get("id"));
                    if (!uId.isEmpty()) u.id = uId;
                    u.productId = p.id;
                    u.unitName = asStr(um.get("unitName"));
                    if (u.unitName.isEmpty()) continue;
                    u.conversionFactor = asDouble(um.get("conversionFactor"), 1.0);
                    String ubc = asStr(um.get("barcode"));
                    if (!ubc.isEmpty() && roomDb.productUnitDao().countBarcodeInOtherProductsSync(ubc, p.id) == 0) {
                        u.barcode = ubc;
                    } else {
                        u.barcode = null;
                    }
                    u.sellPriceRetail = asDouble(um.get("sellPriceRetail"), 0.0);
                    u.sellPriceWholesale = asDouble(um.get("sellPriceWholesale"), u.sellPriceRetail);
                    u.costPrice = asDouble(um.get("costPrice"), 0.0);
                    u.isDefaultPurchase = Boolean.TRUE.equals(um.get("isDefaultPurchase"));
                    u.sortOrder = (int) asLong(um.get("sortOrder"), order++);
                    u.isSynced = true;
                    u.isDeleted = false;
                    parsedUnits.add(u);
                }
                if (!parsedUnits.isEmpty()) {
                    roomDb.productUnitDao().insertAll(parsedUnits);
                }
            }

            // استعادة أرصدة المخزون الاحتياطية المرفقة بالصنف (تضمن ظهور المخزون للموظف حتى للأصناف القديمة بدون حركات)
            Object stockObj = doc.get("stockBalances");
            if (stockObj instanceof List) {
                for (Object sItem : (List<?>) stockObj) {
                    if (!(sItem instanceof Map)) continue;
                    Map<?, ?> sm = (Map<?, ?>) sItem;
                    String stId = resolveValidStoreId(asStr(sm.get("storeId")), storeIdRemap, roomDb);
                    if (stId == null) continue;
                    double qty = asDouble(sm.get("quantity"), 0.0);
                    List<StockMovement> existingMoves = roomDb.stockMovementDao().getMovementsByProductAndStoreSync(p.id, stId);
                    if (existingMoves == null || existingMoves.isEmpty()) {
                        StockBalance sb = new StockBalance(p.id, stId, qty);
                        sb.lastUpdated = asLong(sm.get("lastUpdated"), System.currentTimeMillis());
                        roomDb.stockDao().insert(sb);
                    }
                }
            }
            pulledTotal++;
        }

        // 8. الفواتير (sales + purchases + returns)
        for (String invCol : new String[]{"sales", "purchases", "returns"}) {
            List<DocumentSnapshot> invDocs = fetchCollectionSafe(compRef.collection(invCol), querySinceMs, maxServerMs, hadPartialError, invCol);
            for (DocumentSnapshot doc : invDocs) {
                if (upsertPulledInvoice(doc, roomDb, storeIdRemap, boxIdRemap, currencyIdRemap)) {
                    pulledTotal++;
                    needFinancialReconcile = true;
                }
            }
        }

        // 9. السندات (vouchers)
        List<DocumentSnapshot> voucherDocs = fetchCollectionSafe(compRef.collection("vouchers"), querySinceMs, maxServerMs, hadPartialError, "vouchers");
        for (DocumentSnapshot doc : voucherDocs) {
            String remoteId = doc.getId();
            Voucher existing = roomDb.voucherDao().getVoucherByIdSync(remoteId);
            Voucher v = existing != null ? existing : new Voucher();
            v.id = remoteId;
            v.voucherNumber = safeStr(doc.getString("voucherNumber"));
            v.type = safeStr(doc.getString("type"));
            v.amount = readDouble(doc, "amount", 0.0);
            v.boxId = resolveValidBoxId(doc.getString("boxId"), boxIdRemap, roomDb);
            String pId = doc.getString("partnerId");
            v.partnerId = (pId != null && roomDb.partnerDao().getPartnerByIdSync(pId) != null) ? pId : null;
            v.accountId = resolveAccountId(doc.getString("accountId"), doc.getString("accountCode"), accountIdRemap, roomDb, null);
            String uId = doc.getString("userId");
            v.userId = (uId != null && roomDb.userDao().getUserByIdSync(uId) != null) ? uId : null;
            v.description = doc.getString("description");
            v.date = readLong(doc, "date", System.currentTimeMillis());
            v.invoiceId = doc.getString("invoiceId");
            v.currencyAmount = readDouble(doc, "currencyAmount", 0.0);
            v.currencySymbol = doc.getString("currencySymbol");
            v.exchangeRate = readDouble(doc, "exchangeRate", 1.0);
            v.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
            v.isSynced = true;
            v.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());
            if (existing != null) roomDb.voucherDao().update(v); else roomDb.voucherDao().insert(v);
            pulledTotal++;
            needFinancialReconcile = true;
        }

        // 10. حركات المخزون (stock_movements)
        List<DocumentSnapshot> moveDocs = fetchCollectionSafe(compRef.collection("stock_movements"), querySinceMs, maxServerMs, hadPartialError, "stock_movements");
        for (DocumentSnapshot doc : moveDocs) {
            String remoteId = doc.getId();
            String prodId = doc.getString("productId");
            String storeId = resolveValidStoreId(doc.getString("storeId"), storeIdRemap, roomDb);
            if (prodId == null || storeId == null || roomDb.productDao().getProductByIdSync(prodId) == null) continue;

            if (roomDb.stockMovementDao().getMovementByIdSync(remoteId) != null) continue;
            StockMovement sm = new StockMovement();
            sm.id = remoteId;
            sm.movementDate = readLong(doc, "movementDate", System.currentTimeMillis());
            sm.productId = prodId;
            sm.storeId = storeId;
            sm.movementType = safeStr(doc.getString("movementType"));
            sm.quantityIn = readDouble(doc, "quantityIn", 0.0);
            sm.quantityOut = readDouble(doc, "quantityOut", 0.0);
            sm.unitCost = readDouble(doc, "unitCost", 0.0);
            sm.balanceAfter = readDouble(doc, "balanceAfter", 0.0);
            sm.referenceType = doc.getString("referenceType");
            sm.referenceId = doc.getString("referenceId");
            sm.notes = doc.getString("notes");
            sm.userId = doc.getString("userId");
            sm.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
            sm.isSynced = true;
            sm.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());
            roomDb.stockMovementDao().insert(sm);
            pulledTotal++;
            needFinancialReconcile = true;
        }

        // 11. قيود اليومية وسطورها المضمّنة (journal_entries)
        List<DocumentSnapshot> jeDocs = fetchCollectionSafe(compRef.collection("journal_entries"), querySinceMs, maxServerMs, hadPartialError, "journal_entries");
        for (DocumentSnapshot doc : jeDocs) {
            if (upsertPulledJournalEntry(doc, roomDb, accountIdRemap)) {
                pulledTotal++;
                needFinancialReconcile = true;
            }
        }

        // 12. إعادة احتساب ومطابقة الأرصدة المشتقة لضمان توازن 100% للدورة المالية
        if (needFinancialReconcile || (cursorMs == 0L && pulledTotal > 0)) {
            try {
                new AccountingEngine(appCtx, roomDb).recalculateDerivedBalancesSync();
            } catch (Throwable t) {
                Log.w(TAG, "Ledger reconciliation warning: " + t.getMessage());
                hadPartialError[0] = true;
            }
        }

        // لا نُقدّم المؤشر الزمني إذا حدث خطأ جزئي في أي مجموعة حتى يُعاد سحبها كاملة في الدورة التالية
        if (!hadPartialError[0]) {
            if (maxServerMs[0] > cursorMs) {
                prefs.saveLong(PrefsManager.KEY_SYNC_CURSOR_MS, maxServerMs[0]);
            } else if (cursorMs == 0L) {
                prefs.saveLong(PrefsManager.KEY_SYNC_CURSOR_MS, System.currentTimeMillis());
            }
        }

        return new PullOutcome(pulledTotal, hadPartialError[0]);
    }

    private static boolean upsertPulledInvoice(DocumentSnapshot doc,
                                               AppDatabase roomDb,
                                               Map<String, String> storeIdRemap,
                                               Map<String, String> boxIdRemap,
                                               Map<String, String> currencyIdRemap) {
        String remoteId = doc.getId();
        InvoiceHeader existing = roomDb.invoiceDao().getInvoiceHeaderByIdSync(remoteId);
        InvoiceHeader h = existing != null ? existing : new InvoiceHeader();
        h.id = remoteId;
        h.invoiceNumber = safeStr(doc.getString("invoiceNumber"));
        h.date = readLong(doc, "date", System.currentTimeMillis());
        h.type = safeStr(doc.getString("type"));
        h.status = safeStr(doc.getString("status"));
        h.paymentType = doc.getString("paymentType");
        String pId = doc.getString("partnerId");
        h.partnerId = (pId != null && roomDb.partnerDao().getPartnerByIdSync(pId) != null) ? pId : null;
        String uId = doc.getString("userId");
        h.userId = (uId != null && roomDb.userDao().getUserByIdSync(uId) != null) ? uId : null;
        h.boxId = resolveValidBoxId(doc.getString("boxId"), boxIdRemap, roomDb);
        h.currencyId = resolveCurrencyId(doc.getString("currencyId"), null, currencyIdRemap, roomDb);
        h.referenceInvoiceId = doc.getString("referenceInvoiceId");
        h.notes = doc.getString("notes");
        h.exchangeRate = readDouble(doc, "exchangeRate", 1.0);
        h.receivedAmount = readDouble(doc, "receivedAmount", 0.0);
        h.localEquivalent = readDouble(doc, "localEquivalent", 0.0);
        h.totalAmount = readDouble(doc, "totalAmount", 0.0);
        h.discountAmount = readDouble(doc, "discountAmount", 0.0);
        h.totalDiscount = readDouble(doc, "totalDiscount", 0.0);
        h.taxAmount = readDouble(doc, "taxAmount", 0.0);
        h.netAmount = readDouble(doc, "netAmount", 0.0);
        h.paidAmount = readDouble(doc, "paidAmount", 0.0);
        h.remainingAmount = readDouble(doc, "remainingAmount", 0.0);
        h.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
        h.isSynced = true;
        h.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());

        if (existing != null) roomDb.invoiceDao().updateHeader(h); else roomDb.invoiceDao().insertHeader(h);

        Object itemsObj = doc.get("items");
        if (itemsObj instanceof List) {
            roomDb.invoiceDao().deleteDetailsByInvoiceIdSync(h.id);
            for (Object it : (List<?>) itemsObj) {
                if (!(it instanceof Map)) continue;
                Map<?, ?> dm = (Map<?, ?>) it;
                String prodId = asStr(dm.get("productId"));
                if (prodId.isEmpty() || roomDb.productDao().getProductByIdSync(prodId) == null) continue;

                InvoiceDetail d = new InvoiceDetail();
                String dId = asStr(dm.get("id"));
                if (!dId.isEmpty()) d.id = dId;
                d.invoiceId = h.id;
                d.productId = prodId;
                d.storeId = resolveValidStoreId(asStr(dm.get("storeId")), storeIdRemap, roomDb);
                d.unitName = asStr(dm.get("unitName"));
                String unitId = asStr(dm.get("unitId"));
                d.unitId = unitId.isEmpty() ? null : unitId;
                double f = asDouble(dm.get("conversionFactor"), 1.0);
                d.conversionFactor = f > 0.0 ? f : 1.0;
                d.quantity = asDouble(dm.get("quantity"), 0.0);
                d.price = asDouble(dm.get("price"), 0.0);
                d.costPrice = asDouble(dm.get("costPrice"), 0.0);
                d.discount = asDouble(dm.get("discount"), 0.0);
                d.taxAmount = asDouble(dm.get("taxAmount"), 0.0);
                d.total = asDouble(dm.get("total"), 0.0);
                d.isSynced = true;
                roomDb.invoiceDao().insertDetail(d);
            }
        }
        return true;
    }

    private static boolean upsertPulledJournalEntry(DocumentSnapshot doc,
                                                    AppDatabase roomDb,
                                                    Map<String, String> accountIdRemap) {
        String remoteId = doc.getId();
        JournalEntry existing = roomDb.journalDao().getEntryByIdSync(remoteId);
        if (existing != null) return false; // Append-Only: موجود مسبقاً

        String entryNumber = safeStr(doc.getString("entryNumber"));
        if (!entryNumber.isEmpty()) {
            JournalEntry numClash = roomDb.journalDao().getEntryByNumberSync(entryNumber);
            if (numClash != null && !remoteId.equals(numClash.id)) {
                String suffix = remoteId.length() >= 4 ? remoteId.substring(0, 4).toUpperCase(java.util.Locale.US) : "SYNC";
                entryNumber = entryNumber + "-" + suffix;
            }
        }

        Object linesObj = doc.get("lines");
        if (!(linesObj instanceof List)) return false;

        List<JournalEntryLine> parsedLines = new ArrayList<>();
        int order = 1;
        for (Object lo : (List<?>) linesObj) {
            if (!(lo instanceof Map)) continue;
            Map<?, ?> lm = (Map<?, ?>) lo;
            String accId = resolveAccountId(asStr(lm.get("accountId")), asStr(lm.get("accountCode")), accountIdRemap, roomDb, null);
            if (accId == null || accId.isEmpty()) continue;

            JournalEntryLine line = new JournalEntryLine();
            String lId = asStr(lm.get("id"));
            if (!lId.isEmpty()) line.id = lId;
            line.journalEntryId = remoteId;
            line.accountId = accId;
            String pId = asStr(lm.get("partnerId"));
            line.partnerId = pId.isEmpty() ? null : pId;
            line.description = asStr(lm.get("description"));
            line.debit = asDouble(lm.get("debit"), 0.0);
            line.credit = asDouble(lm.get("credit"), 0.0);
            String curId = asStr(lm.get("currencyId"));
            line.currencyId = curId.isEmpty() ? null : curId;
            line.exchangeRate = asDouble(lm.get("exchangeRate"), 1.0);
            line.foreignAmount = asDouble(lm.get("foreignAmount"), 0.0);
            line.lineOrder = (int) asLong(lm.get("lineOrder"), order++);
            line.isSynced = true;
            parsedLines.add(line);
        }
        if (parsedLines.isEmpty()) return false;

        JournalEntry je = new JournalEntry();
        je.id = remoteId;
        je.entryNumber = entryNumber;
        je.entryDate = readLong(doc, "entryDate", System.currentTimeMillis());
        je.referenceType = doc.getString("referenceType");
        je.referenceId = doc.getString("referenceId");
        je.description = doc.getString("description");
        je.totalDebit = readDouble(doc, "totalDebit", 0.0);
        je.totalCredit = readDouble(doc, "totalCredit", 0.0);
        je.status = safeStr(doc.getString("status")).isEmpty() ? "POSTED" : doc.getString("status");
        je.reversedByEntryId = doc.getString("reversedByEntryId");
        je.userId = doc.getString("userId");
        je.fiscalYear = (int) readLong(doc, "fiscalYear", 2026L);
        je.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
        je.isSynced = true;
        je.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());

        roomDb.journalDao().insertEntry(je);
        roomDb.journalDao().insertLines(parsedLines);
        return true;
    }

    // =========================================================================
    // أدوات مساعدة للدفع والسحب وحل المعرّفات
    // =========================================================================

    private static class PendingWrite {
        final DocumentReference ref;
        final Map<String, Object> data;
        final boolean merge;
        PendingWrite(DocumentReference ref, Map<String, Object> data, boolean merge) {
            this.ref = ref;
            this.data = data;
            this.merge = merge;
        }
    }

    private static boolean commitBatchedWritesSafe(FirebaseFirestore fs, List<PendingWrite> writes, String label) {
        try {
            commitBatchedWrites(fs, writes);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "Push failed for [" + label + "]: " + t.getMessage());
            throw new IllegalStateException("Push failed for [" + label + "]", t);
        }
    }

    private static boolean commitAppendOnlyWritesSafe(FirebaseFirestore fs, List<PendingWrite> writes, String label) {
        try {
            commitAppendOnlyWrites(fs, writes);
            return true;
        } catch (Throwable t) {
            Log.w(TAG, "Append-only push failed for [" + label + "]: " + t.getMessage());
            throw new IllegalStateException("Append-only push failed for [" + label + "]", t);
        }
    }

    private static void commitBatchedWrites(FirebaseFirestore fs, List<PendingWrite> writes) throws Exception {
        for (int i = 0; i < writes.size(); i += MAX_BATCH_OPS) {
            int end = Math.min(writes.size(), i + MAX_BATCH_OPS);
            WriteBatch batch = fs.batch();
            for (int j = i; j < end; j++) {
                PendingWrite pw = writes.get(j);
                if (pw.merge) batch.set(pw.ref, pw.data, SetOptions.merge());
                else batch.set(pw.ref, pw.data);
            }
            Tasks.await(batch.commit(), IO_TIMEOUT_SEC, TimeUnit.SECONDS);
        }
    }

    private static void commitAppendOnlyWrites(FirebaseFirestore fs, List<PendingWrite> writes) throws Exception {
        try {
            commitBatchedWrites(fs, writes);
        } catch (Exception batchEx) {
            // في حال إعادة المحاولة وكان أحد المستندات غير القابلة للتعديل موجوداً مسبقاً، ندفع الباقي فردياً
            for (PendingWrite pw : writes) {
                try {
                    Tasks.await(pw.ref.set(pw.data), IO_TIMEOUT_SEC, TimeUnit.SECONDS);
                } catch (Exception singleEx) {
                    DocumentSnapshot existing = Tasks.await(pw.ref.get(), IO_TIMEOUT_SEC, TimeUnit.SECONDS);
                    if (existing == null || !existing.exists()) {
                        throw singleEx;
                    }
                }
            }
        }
    }

    private static List<DocumentSnapshot> fetchCollection(CollectionReference col,
                                                          long querySinceMs,
                                                          long[] maxServerMs) throws Exception {
        Query q = (querySinceMs > 0L)
                ? col.whereGreaterThan("serverUpdatedAt", new Timestamp(new Date(querySinceMs)))
                : col;
        QuerySnapshot snap = Tasks.await(q.get(), IO_TIMEOUT_SEC, TimeUnit.SECONDS);
        List<DocumentSnapshot> docs = (snap != null) ? snap.getDocuments() : Collections.emptyList();
        for (DocumentSnapshot d : docs) {
            Timestamp ts = d.getTimestamp("serverUpdatedAt");
            if (ts != null) {
                long ms = ts.toDate().getTime();
                if (ms > maxServerMs[0]) maxServerMs[0] = ms;
            }
        }
        return docs;
    }

    private static void fillCurrencyFromDoc(Currency c, DocumentSnapshot doc) {
        c.name = safeStr(doc.getString("name"));
        c.code = safeStr(doc.getString("code"));
        c.symbol = com.hpp.accountantpro.utils.CurrencySubunitHelper.normalizeSymbol(c.code, safeStr(doc.getString("symbol")));
        String sub = safeStr(doc.getString("subunitName"));
        c.subunitName = !sub.isEmpty() ? sub : com.hpp.accountantpro.utils.CurrencySubunitHelper.resolveDefaultSubunit(c.code, true);
        double rate = readDouble(doc, "exchangeRate", 1.0);
        c.exchangeRate = rate > 0.0 ? rate : 1.0;
        c.isBaseCurrency = Boolean.TRUE.equals(doc.getBoolean("isBaseCurrency"));
        c.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
        c.isSynced = true;
        c.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());
    }

    private static void fillAccountFromDoc(Account a, DocumentSnapshot doc, Map<String, String> remap, AppDatabase roomDb) {
        a.name = safeStr(doc.getString("name"));
        a.code = safeStr(doc.getString("code"));
        a.type = safeStr(doc.getString("type"));
        a.nature = safeStr(doc.getString("nature"));
        a.level = (int) readLong(doc, "level", 3L);
        a.isLeaf = Boolean.TRUE.equals(doc.getBoolean("isLeaf"));
        a.isActive = !Boolean.FALSE.equals(doc.getBoolean("isActive"));
        a.isSystem = Boolean.TRUE.equals(doc.getBoolean("isSystem")) || AccountConstants.isSystemCode(a.code);
        a.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
        String pId = resolveAccountId(doc.getString("parentId"), doc.getString("parentCode"), remap, roomDb, null);
        a.parentId = (pId != null && !pId.equals(a.id)) ? pId : null;
        a.isSynced = true;
        a.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());
    }

    @Nullable
    private static String resolveCurrencyId(@Nullable String remoteId,
                                            @Nullable String code,
                                            Map<String, String> remap,
                                            AppDatabase roomDb) {
        if (remoteId != null && remap.containsKey(remoteId)) return remap.get(remoteId);
        if (remoteId != null && !remoteId.trim().isEmpty() && roomDb.currencyDao().getCurrencyByIdSync(remoteId) != null) {
            return remoteId;
        }
        if (code != null && !code.trim().isEmpty()) {
            Currency c = roomDb.currencyDao().getCurrencyByCodeSync(code.trim());
            if (c != null) return c.id;
        }
        Currency base = roomDb.currencyDao().getBaseCurrencySync();
        return base != null ? base.id : null;
    }

    @Nullable
    private static String resolveAccountId(@Nullable String remoteId,
                                           @Nullable String code,
                                           Map<String, String> remap,
                                           AppDatabase roomDb,
                                           @Nullable String fallbackCode) {
        if (remoteId != null && remap.containsKey(remoteId)) return remap.get(remoteId);
        if (remoteId != null && !remoteId.trim().isEmpty() && roomDb.accountDao().getAccountByIdSync(remoteId) != null) {
            return remoteId;
        }
        if (code != null && !code.trim().isEmpty()) {
            Account a = roomDb.accountDao().getAccountByCodeSync(code.trim());
            if (a != null) return a.id;
        }
        if (fallbackCode != null) {
            Account a = roomDb.accountDao().getAccountByCodeSync(fallbackCode);
            if (a != null) return a.id;
        }
        return null;
    }

    @Nullable
    private static String resolveValidStoreId(@Nullable String remoteId, Map<String, String> remap, AppDatabase roomDb) {
        if (remoteId != null && remap.containsKey(remoteId)) return remap.get(remoteId);
        if (remoteId != null && !remoteId.trim().isEmpty() && roomDb.storeDao().getStoreByIdSync(remoteId) != null) {
            return remoteId;
        }
        List<Store> stores = roomDb.storeDao().getAllStoresSync();
        return (stores != null && !stores.isEmpty()) ? stores.get(0).id : null;
    }

    @Nullable
    private static String resolveValidBoxId(@Nullable String remoteId, Map<String, String> remap, AppDatabase roomDb) {
        if (remoteId != null && remap.containsKey(remoteId)) return remap.get(remoteId);
        if (remoteId != null && !remoteId.trim().isEmpty() && roomDb.boxDao().getBoxByIdSync(remoteId) != null) {
            return remoteId;
        }
        List<Box> boxes = roomDb.boxDao().getAllBoxesSync();
        return (boxes != null && !boxes.isEmpty()) ? boxes.get(0).id : null;
    }

    private static Map<String, Object> baseCloudMap(String id, Long createdAt, Long updatedAt, boolean isDeleted, String deviceId, String actorId) {
        Map<String, Object> m = new HashMap<>();
        long now = System.currentTimeMillis();
        m.put("id", id);
        m.put("createdBy", actorId);
        m.put("deviceId", deviceId);
        m.put("createdAt", createdAt != null ? createdAt : now);
        m.put("clientUpdatedAt", updatedAt != null ? updatedAt : now);
        m.put("isDeleted", isDeleted);
        m.put("serverUpdatedAt", FieldValue.serverTimestamp());
        return m;
    }

    private static String resolveActorId(PrefsManager prefs) {
        String memberId = prefs.getString(PrefsManager.KEY_ACTIVE_MEMBER_ID, "");
        if (!memberId.trim().isEmpty()) return memberId;
        String uid = prefs.getString(PrefsManager.KEY_CLOUD_UID, "");
        return !uid.trim().isEmpty() ? uid : "unknown";
    }

    private static String safeStr(@Nullable String s) {
        return s != null ? s.trim() : "";
    }

    private static long readLong(DocumentSnapshot doc, String key, long def) {
        Long v = doc.getLong(key);
        return v != null ? v : def;
    }

    private static double readDouble(DocumentSnapshot doc, String key, double def) {
        Double v = doc.getDouble(key);
        return v != null ? v : def;
    }

    private static String asStr(@Nullable Object o) {
        return o != null ? String.valueOf(o).trim() : "";
    }

    private static double asDouble(@Nullable Object o, double def) {
        if (o instanceof Number) return ((Number) o).doubleValue();
        try { return o != null ? Double.parseDouble(String.valueOf(o)) : def; } catch (Exception e) { return def; }
    }

    private static long asLong(@Nullable Object o, long def) {
        if (o instanceof Number) return ((Number) o).longValue();
        try { return o != null ? Long.parseLong(String.valueOf(o)) : def; } catch (Exception e) { return def; }
    }
}
