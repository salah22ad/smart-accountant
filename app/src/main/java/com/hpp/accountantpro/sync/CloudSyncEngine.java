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
import com.hpp.accountantpro.utils.SessionManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * محرك المزامنة السحابية الذكي حسب الصلاحيات وبأقل استهلاك قراءات من Firestore:
 * 1) Push Outbox: يرفع السجلات غير المتزامنة (is_synced = 0) مع تحديث ذرّي لـ stockByStore عبر FieldValue.increment
 *    وترقية عدّادات sync_beacons/master (بما فيها userTxVer.{userId}) عند نجاح الكتابة فعلياً فقط.
 * 2) Scoped Beacon-Gated Pull: يقرأ المنارة مرة واحدة، يتخطى المجموعات التي لم يتغيّر إصدارها (0 قراءات)،
 *    ويجلب فقط البيانات المسموح بها لدور/صلاحيات الموظف بمؤشرات مستقلة وPagination.
 * 3) Role-Safe Reconciliation: إعادة بناء الدفاتر المالية للأدوار الكاملة فقط، والمخزون فقط لأمين المخزن،
 *    والرصيد الذرّي + الفروق المحلية غير المرفوعة للكاشير ومندوب المبيعات.
 */
public final class CloudSyncEngine {

    private static final String TAG = "CloudSyncEngine";
    private static final String COL_COMPANIES = "companies";
    private static final int MAX_BATCH_OPS = 320;
    private static final int MAX_MOVEMENT_BATCH = 150;
    private static final int PAGE_SIZE = 250;
    private static final int MAX_PAGES = 20;
    private static final long IO_TIMEOUT_SEC = 25L;
    private static final long CURSOR_OVERLAP_MS = 60_000L;
    private static final long CURRENT_STOCK_MAP_VERSION = 1L;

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
        return syncNowSync(context,false);
    }

    public static boolean flushBeforeLogout(Context context) {
        return syncNowSync(context,true);
    }

    private static boolean syncNowSync(Context context, boolean logout) {
        if (com.hpp.accountantpro.utils.LocalSessionReset.pending(context)
                || !SessionManager.getInstance(context).isLoggedIn()) return !logout;
        final Context appCtx = context.getApplicationContext();
        final PrefsManager prefs = PrefsManager.getInstance(appCtx);
        final String authType = prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
        final String companyId = prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");

        if ("GUEST".equals(authType) || companyId.trim().isEmpty()
                || !prefs.getBoolean(PrefsManager.KEY_ONBOARDING_DONE, false)) {
            return !logout;
        }
        if (!prefs.getBoolean(PrefsManager.KEY_ENABLE_CLOUD_SYNC, true)) {
            return !logout;
        }
        if (!IS_RUNNING.compareAndSet(false, true)) {
            PENDING_RESYNC.set(true);
            return !logout;
        }

        try {
            prefs.saveLong("sync.attempt."+companyId,System.currentTimeMillis());
            FirebaseFirestore fs = FirebaseFirestore.getInstance();
            AppDatabase roomDb = AppDatabase.getDatabase(appCtx);
            String deviceId = DeviceInfoHelper.getOrCreateDeviceId(appCtx);
            String branchId = BranchScope.id(appCtx,companyId,DeviceInfoHelper.getOrCreateDefaultBranchId(appCtx));
            String actorId = resolveActorId(prefs);
            User currentUser = SessionManager.getInstance(appCtx).getCurrentUser();
            SyncScopeHelper.SyncScope scope = SyncScopeHelper.resolve(currentUser, actorId);
            SyncScopeHelper.handleScopeTransition(prefs, scope);

            boolean isSignedInOwner = !"EMPLOYEE".equals(authType) && FirebaseAuth.getInstance().getCurrentUser() != null;
            DocumentReference compRef = fs.collection(COL_COMPANIES).document(companyId);

            BranchScope.enter(appCtx,companyId);
            if(!isSignedInOwner){
                var beacon=Tasks.await(compRef.collection("sync_beacons").document("master").get(com.google.firebase.firestore.Source.SERVER),
                      IO_TIMEOUT_SEC,TimeUnit.SECONDS);
                BranchScope.refresh(appCtx,companyId,readLong(beacon,"branchRevision",0L));
            }
            // A new installation must read the company's references before writing anything.
            if (roomDb.accountDao().getCount() == 0) {
                SyncScopeHelper.resetAllSyncState(prefs);
                prefs.remove(SyncScopeHelper.myCursorKey("journal_entries",scope.userId));
                prefs.remove(SyncScopeHelper.verKey("journal_my_"+scope.userId));
                prefs.remove("shift_pull_v2_" + companyId + "_" + actorId);
                PullOutcome first = pullFromCloudSync(appCtx, fs, prefs, compRef, roomDb, deviceId, scope, isSignedInOwner);
                if (first.pulledCount > 0) notifySyncListeners();
                if (first.hadPartialError || roomDb.accountDao().getCount() == 0) return false;
            }
            int passes = 0;
            boolean anyError = false;
            do {
                PENDING_RESYNC.set(false);
                passes++;
                branchId=BranchScope.id(appCtx,companyId,branchId);
                int pushedCount = pushAllUnsyncedSync(appCtx, fs, compRef, roomDb, deviceId, branchId, actorId, isSignedInOwner);
                if (!com.hpp.accountantpro.accounting.SerialHold.finish(appCtx,companyId,roomDb))anyError=true;
                if (!MemberDelivery.flush(appCtx,roomDb,compRef,isSignedInOwner)) anyError=true;
                try {
                    ShiftSync.exchange(appCtx, roomDb, compRef, deviceId);
                } catch (Exception failure) {
                    anyError = true;
                    Log.w(TAG,"Shift sync pending",failure);
                }
                PullOutcome outcome = pullFromCloudSync(appCtx, fs, prefs, compRef, roomDb, deviceId, scope, isSignedInOwner);
                if (outcome.hadPartialError || !roomDb.reportsDao().disputedIds().isEmpty()) {
                    anyError = true;
                }
                prefs.saveLong(PrefsManager.KEY_LAST_SYNC_TIME, System.currentTimeMillis());
                Log.d(TAG, "Sync pass #" + passes + " done: roleScope=" + scope.signature
                        + ", pushed=" + pushedCount + ", pulled=" + outcome.pulledCount
                        + ", partialErr=" + outcome.hadPartialError);
                if (outcome.pulledCount > 0) {
                    notifySyncListeners();
                }
            } while (PENDING_RESYNC.get() && passes < 3);

            if (!anyError && !SyncScopeHelper.hasAnyUnsyncedRecordsSync(roomDb)) {
                prefs.saveLong("sync.ok."+companyId,System.currentTimeMillis());
                return true;
            }
            return !logout && !anyError;
        } catch (Throwable t) {
            Log.w(TAG, "CloudSyncEngine run failed: " + t.getMessage());
            return false;
        } finally {
            BranchScope.leave();
            IS_RUNNING.set(false);
        }
    }

    // =========================================================================
    // المرحلة 1: دفع التعديلات المحلية (Push Outbox) مع ذرّية stockByStore
    // =========================================================================

    private static int pushAllUnsyncedSync(Context appCtx,
                                           FirebaseFirestore fs,
                                           DocumentReference compRef,
                                           AppDatabase roomDb,
                                           String deviceId,
                                           String branchId,
                                           String actorId,
                                           boolean isSignedInOwner) throws Exception {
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
        boolean touchedProducts = false;
        boolean touchedSales = false;
        boolean touchedPurchases = false;
        boolean touchedReturns = false;
        boolean touchedStock = false;
        boolean touchedVouchers = false;
        boolean touchedJournal = false;
        Set<String> touchedUserIds = new HashSet<>();

        // 1. العملات
        List<Currency> unsyncedCurs = roomDb.currencyDao().getUnsyncedCurrenciesSync();
        if (isSignedInOwner && unsyncedCurs != null && !unsyncedCurs.isEmpty()) {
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
                totalPushed += unsyncedCurs.size();
                touchedMaster = true;
            }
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
                m.put("codeStatus", a.codeStatus != null ? a.codeStatus : "CONFIRMED");
                m.put("requestedCode", safeStr(a.requestedCode));
                m.put("codeConfirmedAt", a.codeConfirmedAt);
                m.put("createdByCode", safeStr(a.createdByCode));
                writes.add(new PendingWrite(compRef.collection("accounts").document(a.id), m, true));
            }
            if (commitBatchedWritesSafe(fs, writes, "accounts")) {
                for (Account a : unsyncedAccs) roomDb.accountDao().markSyncedSync(a.id);
                totalPushed += unsyncedAccs.size();
                touchedMaster = true;
            }
        }

        // 3. المخازن (تُرفع بواسطة المالك/المسجّل توافقاً مع firestore.rules)
        User storeActor = SessionManager.getInstance(appCtx).getCurrentUser();
        if (isSignedInOwner || (storeActor != null && storeActor.canEditStock && actorId.equals(storeActor.id))) {
            List<Store> unsyncedStores = roomDb.storeDao().getUnsyncedStoresSync();
            if (unsyncedStores != null && !unsyncedStores.isEmpty()) {
                List<PendingWrite> writes = new ArrayList<>();
                for (Store s : unsyncedStores) {
                    Map<String, Object> m = baseCloudMap(s.id, s.createdAt, s.updatedAt, s.isDeleted, deviceId, actorId);
                    m.put("branchId", branchId);
                    m.put("name", safeStr(s.name));
                    m.put("location", safeStr(s.location));
                    if(s.keeper!=null)m.put("keeper",s.keeper);
                    if(s.contactPhone!=null)m.put("contactPhone",s.contactPhone);
                    if(s.notes!=null)m.put("notes",s.notes);
                    writes.add(new PendingWrite(compRef.collection("warehouses").document(s.id), m, true));
                }
                if (commitBatchedWritesSafe(fs, writes, "warehouses")) {
                    for (Store s : unsyncedStores) roomDb.storeDao().markSyncedSync(s.id);
                    totalPushed += unsyncedStores.size();
                    touchedMaster = true;
                }
            }
        }

        // 4. الصناديق
        List<Box> unsyncedBoxes = roomDb.boxDao().getUnsyncedBoxesSync();
        if (isSignedInOwner && unsyncedBoxes != null && !unsyncedBoxes.isEmpty()) {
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
                totalPushed += unsyncedBoxes.size();
                touchedMaster = true;
            }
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
                m.put("wholesale", p.wholesale);
                m.put("accountId", p.accountId);
                Account acc = p.accountId != null ? accById.get(p.accountId) : null;
                m.put("accountCode", acc != null ? safeStr(acc.code) : "");
                writes.add(new PendingWrite(compRef.collection("contacts").document(p.id), m, true));
            }
            if (commitBatchedWritesSafe(fs, writes, "contacts")) {
                for (Partner p : unsyncedPartners) roomDb.partnerDao().markSyncedSync(p.id);
                totalPushed += unsyncedPartners.size();
                touchedMaster = true;
            }
        }

        // 5.ب الموظفون (employees المربوطون بالأستاذ العام 2103)
        List<Employee> unsyncedEmps = roomDb.employeeDao().getUnsyncedEmployeesSync();
        if (isSignedInOwner && unsyncedEmps != null && !unsyncedEmps.isEmpty()) {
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
                for (Employee e : unsyncedEmps) roomDb.employeeDao().confirmUpload(e.id,e.updatedAt);
                totalPushed += unsyncedEmps.size();
                touchedMaster = true;
            }
        }

        // 6. الأصناف + وحدات التعبئة + صورها (بدون الكتابة فوق stockByStore الذرّي)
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
                m.put("minStockAlertUnitId", p.minStockAlertUnitId);
                m.put("expiryDate", p.expiryDate);
                m.put("expiryWarningDays",p.expiryWarningDays);
                m.put("defaultStoreId", p.defaultStoreId);
                m.put("defaultSupplierId", p.defaultSupplierId);
                m.put("isActive", p.isActive);

                List<ProductUnit> pUnits = roomDb.productUnitDao().getUnitsForProductSync(p.id);
                List unitMaps = new ArrayList<>();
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
                List stockMaps = new ArrayList<>();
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
                totalPushed += unsyncedProds.size();
                touchedProducts = true;
            }
        }

        // 7. الفواتير المرحّلة (sales / purchases / returns) بسطورها المضمّنة
        List<InvoiceHeader> unsyncedInvs = roomDb.invoiceDao().getUnsyncedPostedHeadersSync();
        if (unsyncedInvs != null && !unsyncedInvs.isEmpty()) {
            List<PendingWrite> writes = new ArrayList<>();
            boolean batchSales = false;
            boolean batchPurchases = false;
            boolean batchReturns = false;
            Set<String> batchInvUsers = new HashSet<>();

            for (InvoiceHeader h : unsyncedInvs) {
                String col;
                if (InvoiceType.PURCHASE.name().equals(h.type)) {
                    col = "purchases";
                    batchPurchases = true;
                } else if (InvoiceType.SALES_RETURN.name().equals(h.type) || InvoiceType.PURCHASE_RETURN.name().equals(h.type)) {
                    col = "returns";
                    batchReturns = true;
                } else {
                    col = "sales";
                    batchSales = true;
                }

                String effUserId = (h.userId != null && !h.userId.trim().isEmpty()) ? h.userId.trim() : actorId;
                batchInvUsers.add(effUserId);

                var m=encodeInvoiceHeader(roomDb,h,deviceId,actorId,effUserId,branchId);
                writes.add(new PendingWrite(compRef.collection(col).document(h.id), m, true));
                writes.get(writes.size()-1).base = h.cloudRevision;
                writes.get(writes.size()-1).stamp = h.updatedAt;
            }
            int deliveredInvoice = deliverDocuments(fs, roomDb, writes, false);
            if (deliveredInvoice > 0) {
                totalPushed += deliveredInvoice;
                if (batchSales) touchedSales = true;
                if (batchPurchases) touchedPurchases = true;
                if (batchReturns) touchedReturns = true;
                touchedUserIds.addAll(batchInvUsers);
            }
        }

        // 8. السندات (vouchers)
        List<Voucher> unsyncedVouchers = roomDb.voucherDao().getUnsyncedVouchersSync();
        if (unsyncedVouchers != null && !unsyncedVouchers.isEmpty()) {
            List<PendingWrite> writes = new ArrayList<>();
            Set<String> batchVoucherUsers = new HashSet<>();
            for (Voucher v : unsyncedVouchers) {
                String effUserId = (v.userId != null && !v.userId.trim().isEmpty()) ? v.userId.trim() : actorId;
                batchVoucherUsers.add(effUserId);

                var m=encodeVoucher(roomDb,v,deviceId,actorId,effUserId,branchId,v.accountId==null?null:accById.get(v.accountId));
                writes.add(new PendingWrite(compRef.collection("vouchers").document(v.id), m, true));
                writes.get(writes.size()-1).base = v.cloudRevision;
                writes.get(writes.size()-1).stamp = v.updatedAt;
            }
            int deliveredVoucher = deliverDocuments(fs, roomDb, writes, true);
            if (deliveredVoucher > 0) {
                totalPushed += deliveredVoucher;
                touchedVouchers = true;
                touchedUserIds.addAll(batchVoucherUsers);
            }
        }

        // 9. حركات المخزون (Append-Only) + تحديث ذرّي لخريطة stockByStore في products
        Set<String> disputed=new HashSet<>(roomDb.reportsDao().disputedIds());
        List<StockMovement> unsyncedMoves = roomDb.stockMovementDao().getUnsyncedMovementsSync();
        if (unsyncedMoves != null) unsyncedMoves.removeIf(row -> disputed.contains(row.referenceId));
        if (unsyncedMoves != null && !unsyncedMoves.isEmpty()) {
            int pushedMoves = pushStockMovementsWithAtomicStockDelta(
                    fs, compRef, roomDb, unsyncedMoves, deviceId, branchId, actorId);
            if (pushedMoves > 0) {
                totalPushed += pushedMoves;
                touchedStock = true;
                touchedProducts = true;
            }
        }

        // 10. قيود اليومية (Append-Only: journal_entries مع سطورها المضمّنة)
        List<JournalEntry> unsyncedJes = roomDb.journalDao().getUnsyncedEntriesSync();
        if (unsyncedJes != null) unsyncedJes.removeIf(row -> disputed.contains(row.referenceId));
        if (unsyncedJes != null && !unsyncedJes.isEmpty()) {
            List<PendingWrite> writes = new ArrayList<>();
            for (JournalEntry je : unsyncedJes) {
                String effUserId = (je.userId != null && !je.userId.trim().isEmpty()) ? je.userId.trim() : actorId;
                Map<String, Object> m = baseCloudMap(je.id, je.createdAt, je.updatedAt, je.isDeleted, deviceId, actorId);
                m.put("branchId", branchId);
                m.put("entryNumber", safeStr(je.entryNumber));
                m.put("entryDate", je.entryDate);
                m.put("referenceType", je.referenceType);
                m.put("referenceId", je.referenceId);
                m.put("description", je.description);
                m.put("totalDebit", je.totalDebit);
                m.put("totalCredit", je.totalCredit);
                // Publish only immutable originals and separate reversal documents.
                m.put("status", "REVERSED".equals(je.status) ? "POSTED" : safeStr(je.status));
                m.put("reversedByEntryId", null);
                m.put("userId", effUserId);
                m.put("fiscalYear", je.fiscalYear);

                List<JournalEntryLine> jeLines = roomDb.journalDao().getLinesByEntryIdSync(je.id);
                List lineMaps = new ArrayList<>();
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
                totalPushed += unsyncedJes.size();
                touchedJournal = true;
            }
        }

        // 11. ترقية منارة المزامنة الموحدة (sync_beacons/master) بالعدّادات المتأثرة فعلياً فقط
        if (totalPushed > 0) {
            Map<String, Object> beacon = new HashMap<>();
            if (touchedMaster) beacon.put("masterVer", FieldValue.increment(1));
            if (touchedProducts) beacon.put("productsVer", FieldValue.increment(1));
            if (touchedSales) beacon.put("salesVer", FieldValue.increment(1));
            if (touchedPurchases) beacon.put("purchasesVer", FieldValue.increment(1));
            if (touchedReturns) beacon.put("returnsVer", FieldValue.increment(1));
            if (touchedStock) beacon.put("stockVer", FieldValue.increment(1));
            if (touchedVouchers) beacon.put("vouchersVer", FieldValue.increment(1));
            if (touchedJournal) beacon.put("journalVer", FieldValue.increment(1));
            if (!touchedUserIds.isEmpty()) {
                Map<String, Object> userTxMap = new HashMap<>();
                for (String uid : touchedUserIds) {
                    if (uid != null && !uid.trim().isEmpty()) {
                        userTxMap.put(uid.trim(), FieldValue.increment(1));
                    }
                }
                if (!userTxMap.isEmpty()) {
                    beacon.put("userTxVer", userTxMap);
                }
            }
            beacon.put("lastDeviceId", deviceId);
            beacon.put("serverUpdatedAt", FieldValue.serverTimestamp());
            Tasks.await(compRef.collection("sync_beacons").document("master").set(beacon, SetOptions.merge()),
                    IO_TIMEOUT_SEC, TimeUnit.SECONDS);
        }

        return totalPushed;
    }

    private static int pushStockMovementsWithAtomicStockDelta(FirebaseFirestore fs,
                                                              DocumentReference compRef,
                                                              AppDatabase roomDb,
                                                              List<StockMovement> moves,
                                                              String deviceId,
                                                              String branchId,
                                                              String actorId) throws Exception {
        int totalMarked = 0;
        for (int start = 0; start < moves.size(); start += MAX_MOVEMENT_BATCH) {
            int end = Math.min(moves.size(), start + MAX_MOVEMENT_BATCH);
            List<StockMovement> chunk = moves.subList(start, end);
            List<PendingWrite> movWrites = new ArrayList<>();
            Map<String, Map<String, Double>> deltaByProdStore = new HashMap<>();

            for (StockMovement sm : chunk) {
                String effUserId = (sm.userId != null && !sm.userId.trim().isEmpty()) ? sm.userId.trim() : actorId;
                Map<String, Object> m = baseCloudMap(sm.id, sm.createdAt, sm.updatedAt, sm.isDeleted, deviceId, actorId);
                m.put("branchId", BranchScope.assigned("warehouses",sm.storeId,branchId));
                m.put("shiftId", sm.shiftId);
                m.put("movementDate", sm.movementDate);
                m.put("productId", sm.productId);
                m.put("storeId", sm.storeId);
                m.put("movementType", safeStr(sm.movementType));
                m.put("quantityIn", sm.quantityIn);
                m.put("quantityOut", sm.quantityOut);
                m.put("unitCost", sm.unitCost);
                m.put("balanceAfter", sm.balanceAfter);
                if (sm.lotCode != null && sm.lotExpiry != null) {
                    m.put("lotCode", sm.lotCode);
                    m.put("lotExpiry", sm.lotExpiry);
                }
                m.put("referenceType", sm.referenceType);
                m.put("referenceId", sm.referenceId);
                m.put("notes", sm.notes);
                m.put("userId", effUserId);
                movWrites.add(new PendingWrite(compRef.collection("stock_movements").document(sm.id), m, false));

                double delta = round4(sm.quantityIn - sm.quantityOut);
                if (!sm.isDeleted && Math.abs(delta) > 0.00001
                        && !safeStr(sm.productId).isEmpty() && !safeStr(sm.storeId).isEmpty()) {
                    Map<String, Double> perStore = deltaByProdStore.get(sm.productId);
                    if (perStore == null) {
                        perStore = new HashMap<>();
                        deltaByProdStore.put(sm.productId, perStore);
                    }
                    Double prev = perStore.get(sm.storeId);
                    perStore.put(sm.storeId, round4((prev != null ? prev : 0.0) + delta));
                }
            }

            try {
                WriteBatch batch = fs.batch();
                for (PendingWrite pw : movWrites) {
                    batch.set(pw.ref, pw.data);
                }
                for (Map.Entry<String, Map<String, Double>> prodEntry : deltaByProdStore.entrySet()) {
                    Map<String, Object> stockMap = new HashMap<>();
                    for (Map.Entry<String, Double> stEntry : prodEntry.getValue().entrySet()) {
                        if (Math.abs(stEntry.getValue()) > 0.00001) {
                            stockMap.put(stEntry.getKey(), FieldValue.increment(stEntry.getValue()));
                        }
                    }
                    if (!stockMap.isEmpty()) {
                        Map<String, Object> prodUpdate = new HashMap<>();
                        prodUpdate.put("stockByStore", stockMap);
                        prodUpdate.put("serverUpdatedAt", FieldValue.serverTimestamp());
                        batch.set(compRef.collection("products").document(prodEntry.getKey()),
                                prodUpdate, SetOptions.merge());
                    }
                }
                Tasks.await(batch.commit(), IO_TIMEOUT_SEC, TimeUnit.SECONDS);
                for (StockMovement sm : chunk) {
                    roomDb.stockMovementDao().markSyncedSync(sm.id);
                    totalMarked++;
                }
            } catch (Exception batchEx) {
                Log.w(TAG, "Stock movement batch retry individually: " + batchEx.getMessage());
                for (int k = 0; k < chunk.size(); k++) {
                    StockMovement sm = chunk.get(k);
                    PendingWrite pw = movWrites.get(k);
                    DocumentSnapshot existing = Tasks.await(pw.ref.get(), IO_TIMEOUT_SEC, TimeUnit.SECONDS);
                    if (existing != null && existing.exists()) {
                        roomDb.stockMovementDao().markSyncedSync(sm.id);
                        totalMarked++;
                        continue;
                    }
                    WriteBatch single = fs.batch();
                    single.set(pw.ref, pw.data);
                    double delta = round4(sm.quantityIn - sm.quantityOut);
                    if (!sm.isDeleted && Math.abs(delta) > 0.00001
                            && !safeStr(sm.productId).isEmpty() && !safeStr(sm.storeId).isEmpty()) {
                        Map<String, Object> stockMap = new HashMap<>();
                        stockMap.put(sm.storeId, FieldValue.increment(delta));
                        Map<String, Object> prodUpdate = new HashMap<>();
                        prodUpdate.put("stockByStore", stockMap);
                        prodUpdate.put("serverUpdatedAt", FieldValue.serverTimestamp());
                        single.set(compRef.collection("products").document(sm.productId),
                                prodUpdate, SetOptions.merge());
                    }
                    Tasks.await(single.commit(), IO_TIMEOUT_SEC, TimeUnit.SECONDS);
                    roomDb.stockMovementDao().markSyncedSync(sm.id);
                    totalMarked++;
                }
            }
        }
        return totalMarked;
    }

    // =========================================================================
    // المرحلة 2: سحب ذكي محكوم بالمنارة وصلاحيات الدور (Scoped Delta Pull)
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
                                                              @Nullable String filterUserId,
                                                              long[] maxServerMs,
                                                              boolean[] hadErrorFlag,
                                                              String label) {
        try {
            return fetchCollectionPaged(col, querySinceMs, filterUserId, maxServerMs);
        } catch (Throwable t) {
            Log.w(TAG, "Pull failed for collection [" + label + "]: " + t.getMessage());
            hadErrorFlag[0] = true;
            return Collections.emptyList();
        }
    }

    private static boolean shouldPullScope(PrefsManager prefs, String scopeName, long remoteVer, long cursorMs) {
        if (cursorMs <= 0L) return true;
        if (remoteVer < 0L) return true;
        long lastVer = prefs.getLong(SyncScopeHelper.verKey(scopeName), -1L);
        return lastVer != remoteVer;
    }

    private static void saveCollectionCursor(PrefsManager prefs, String key, long prevCursor, long fetchedMaxMs, boolean hadError) {
        if (hadError) return;
        if (fetchedMaxMs > prevCursor) {
            prefs.saveLong(key, fetchedMaxMs);
        } else if (prevCursor == 0L) {
            prefs.saveLong(key, System.currentTimeMillis());
        }
    }

    private static PullOutcome pullFromCloudSync(Context appCtx,
                                                 FirebaseFirestore fs,
                                                 PrefsManager prefs,
                                                 DocumentReference compRef,
                                                 AppDatabase roomDb,
                                                 String deviceId,
                                                 SyncScopeHelper.SyncScope scope,
                                                 boolean isSignedInOwner) {
        int pulledTotal = 0;
        boolean anyError = false;
        boolean needStockReconcile = false;
        boolean needAccountingReconcile = false;

        long remoteMasterVer = -1L;
        long remoteProductsVer = -1L;
        long remoteSalesVer = -1L;
        long remotePurchasesVer = -1L;
        long remoteReturnsVer = -1L;
        long remoteStockVer = -1L;
        long remoteVouchersVer = -1L;
        long remoteJournalVer = -1L;
        long remoteMyTxVer = -1L;
        long remoteStockMapVersion = 0L;

        DocumentSnapshot beaconSnap = null;
        try {
            beaconSnap = Tasks.await(compRef.collection("sync_beacons").document("master").get(),
                    IO_TIMEOUT_SEC, TimeUnit.SECONDS);
        } catch (Throwable t) {
            Log.w(TAG, "Beacon fetch skipped: " + t.getMessage());
        }

        if (beaconSnap != null && beaconSnap.exists()) {
            try { BranchScope.refresh(appCtx,compRef.getId(),readLong(beaconSnap,"branchRevision",0L)); }
            catch (Exception unavailable) { return new PullOutcome(0,true); }
            remoteMasterVer = readLong(beaconSnap, "masterVer", 0L);
            remoteProductsVer = SyncScopeHelper.readProductsBeaconVer(beaconSnap);
            remoteSalesVer = readLong(beaconSnap, "salesVer", 0L);
            remotePurchasesVer = readLong(beaconSnap, "purchasesVer", 0L);
            remoteReturnsVer = readLong(beaconSnap, "returnsVer", 0L);
            remoteStockVer = readLong(beaconSnap, "stockVer", 0L);
            remoteVouchersVer = SyncScopeHelper.readVouchersBeaconVer(beaconSnap);
            remoteJournalVer = readLong(beaconSnap, "journalVer", 0L);
            remoteMyTxVer = SyncScopeHelper.readUserTxVersion(beaconSnap, scope.userId);
            remoteStockMapVersion = readLong(beaconSnap, "stockMapVersion", 0L);

            prefs.saveString(PrefsManager.KEY_LAST_BEACON_SIG,
                    SyncScopeHelper.buildBeaconSignatureFromSnap(beaconSnap, scope));
        }

        long curMasterCursor = prefs.getLong(SyncScopeHelper.cursorKey("currencies"), 0L);
        if (curMasterCursor == 0L) {
            try {
                DocumentSnapshot compDoc = Tasks.await(compRef.get(), IO_TIMEOUT_SEC, TimeUnit.SECONDS);
                if (compDoc != null && compDoc.exists()) {
                    ImageMediaManager.restoreCompanyBrandImagesFromDoc(appCtx, compDoc);
                }
            } catch (Throwable t) {
                Log.w(TAG, "Brand image restore skipped: " + t.getMessage());
            }
        }

        Set<String> disputed=new HashSet<>(roomDb.reportsDao().disputedIds());
        Map<String, String> currencyIdRemap = new HashMap<>();
        Map<String, String> accountIdRemap = new HashMap<>();
        Map<String, String> storeIdRemap = new HashMap<>();
        Map<String, String> boxIdRemap = new HashMap<>();

        boolean pullMaster = scope.usesMasterBeacon()
                && shouldPullScope(prefs, "master", remoteMasterVer, curMasterCursor);
        boolean masterHadErr = false;

        if (pullMaster) {
            if (scope.syncMembers) {
                String k = SyncScopeHelper.cursorKey("members");
                long c = prefs.getLong(k, 0L);
                long[] maxMs = new long[]{c};
                boolean[] err = new boolean[]{false};
                List<DocumentSnapshot> memberDocs = fetchCollectionSafe(compRef.collection("members"), overlap(c), null, maxMs, err, "members");
                for (DocumentSnapshot doc : memberDocs) {
                    String role = doc.getString("role");
                    if ("owner".equalsIgnoreCase(role)) continue;
                    String memberId = doc.getId();
                    int maxDev = CloudAuthRepository.extractMaxDevices(doc);
                    User emp = CloudEmployeeRepository.mapMemberDocToUser(doc, memberId, maxDev);
                    emp.isSynced = true;
                    roomDb.userDao().mergeMember(emp);
                    pulledTotal++;
                }
                saveCollectionCursor(prefs, k, c, maxMs[0], err[0]);
                if (err[0]) { masterHadErr = true; anyError = true; }
            }

            if (scope.syncCurrencies) {
                String k = SyncScopeHelper.cursorKey("currencies");
                long c = prefs.getLong(k, 0L);
                long[] maxMs = new long[]{c};
                boolean[] err = new boolean[]{false};
                List<DocumentSnapshot> curDocs = fetchCollectionSafe(compRef.collection("currencies"), overlap(c), null, maxMs, err, "currencies");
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
                    needAccountingReconcile = true;
                    pulledTotal++;
                }
                saveCollectionCursor(prefs, k, c, maxMs[0], err[0]);
                if (err[0]) { masterHadErr = true; anyError = true; }
            }

            if (scope.syncAccounts) {
                String k = SyncScopeHelper.cursorKey("accounts");
                long c = prefs.getLong(k, 0L);
                long[] maxMs = new long[]{c};
                boolean[] err = new boolean[]{false};
                List<DocumentSnapshot> accDocs = fetchCollectionSafe(compRef.collection("accounts"), overlap(c), null, maxMs, err, "accounts");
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
                    needAccountingReconcile = true;
                    pulledTotal++;
                }
                saveCollectionCursor(prefs, k, c, maxMs[0], err[0]);
                if (err[0]) { masterHadErr = true; anyError = true; }
            }

            if (scope.syncWarehouses) {
                String k = SyncScopeHelper.cursorKey("warehouses");
                long c = prefs.getLong(k, 0L);
                long[] maxMs = new long[]{c};
                boolean[] err = new boolean[]{false};
                List<DocumentSnapshot> storeDocs = fetchCollectionSafe(compRef.collection("warehouses"), overlap(c), null, maxMs, err, "warehouses");
                for (DocumentSnapshot doc : storeDocs) {
                    String remoteId = doc.getId();
                    String name = safeStr(doc.getString("name"));
                    if (name.isEmpty()) continue;

                    Store existing = roomDb.storeDao().getStoreByIdSync(remoteId);
                    if (existing != null) {
                        existing.name = name;
                        existing.location = safeStr(doc.getString("location"));
                        if(doc.contains("keeper"))existing.keeper=doc.getString("keeper");
                        if(doc.contains("contactPhone"))existing.contactPhone=doc.getString("contactPhone");
                        if(doc.contains("notes"))existing.notes=doc.getString("notes");
                        existing.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
                        existing.isSynced = true;
                        existing.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());
                        roomDb.storeDao().update(existing);
                        storeIdRemap.put(remoteId, existing.id);
                    } else {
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
                        if(doc.contains("keeper"))created.keeper=doc.getString("keeper");
                        if(doc.contains("contactPhone"))created.contactPhone=doc.getString("contactPhone");
                        if(doc.contains("notes"))created.notes=doc.getString("notes");
                        created.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
                        created.isSynced = true;
                        created.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());
                        roomDb.storeDao().insert(created);
                        storeIdRemap.put(remoteId, created.id);
                    }
                    pulledTotal++;
                }
                saveCollectionCursor(prefs, k, c, maxMs[0], err[0]);
                if (err[0]) { masterHadErr = true; anyError = true; }
            }

            if (scope.syncBoxes) {
                String k = SyncScopeHelper.cursorKey("boxes");
                long c = prefs.getLong(k, 0L);
                long[] maxMs = new long[]{c};
                boolean[] err = new boolean[]{false};
                List<DocumentSnapshot> boxDocs = new ArrayList<>();
                User operator = SessionManager.getInstance(appCtx).getCurrentUser();
                if (com.hpp.accountantpro.utils.DrawerPolicy.dedicated(operator)) {
                    try {
                        DocumentSnapshot own = Tasks.await(compRef.collection("boxes")
                                .document(com.hpp.accountantpro.utils.DrawerPolicy.id(operator)).get(),
                                IO_TIMEOUT_SEC, TimeUnit.SECONDS);
                        if (own.exists()) boxDocs.add(own);
                        else err[0] = true;
                    } catch (Exception unavailable) { err[0] = true; }
                } else {
                    boxDocs = fetchCollectionSafe(compRef.collection("boxes"), overlap(c), null, maxMs, err, "boxes");
                }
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
                        // Never delete a historical drawer based on a display name.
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
                    needAccountingReconcile = true;
                    pulledTotal++;
                }
                saveCollectionCursor(prefs, k, c, maxMs[0], err[0]);
                if (err[0]) { masterHadErr = true; anyError = true; }
            }

            if (scope.syncContacts) {
                String k = SyncScopeHelper.cursorKey("contacts");
                long c = prefs.getLong(k, 0L);
                long[] maxMs = new long[]{c};
                boolean[] err = new boolean[]{false};
                List<DocumentSnapshot> partnerDocs = fetchCollectionSafe(compRef.collection("contacts"), overlap(c), null, maxMs, err, "contacts");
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
                    if(doc.get("wholesale") instanceof Boolean) p.wholesale = Boolean.TRUE.equals(doc.get("wholesale"));
                    p.accountId = resolvedAccId;
                    p.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
                    p.isSynced = true;
                    p.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());
                    if (existing != null) roomDb.partnerDao().update(p); else roomDb.partnerDao().insert(p);
                    needAccountingReconcile = true;
                    pulledTotal++;
                }
                saveCollectionCursor(prefs, k, c, maxMs[0], err[0]);
                if (err[0]) { masterHadErr = true; anyError = true; }
            }

            if (scope.syncEmployees) {
                String k = SyncScopeHelper.cursorKey("employees");
                long c = prefs.getLong(k, 0L);
                long[] maxMs = new long[]{c};
                boolean[] err = new boolean[]{false};
                List<DocumentSnapshot> empDocs = fetchCollectionSafe(compRef.collection("employees"), overlap(c), null, maxMs, err, "employees");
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
                    roomDb.employeeDao().mergeSynced(e);
                    needAccountingReconcile = true;
                    pulledTotal++;
                }
                saveCollectionCursor(prefs, k, c, maxMs[0], err[0]);
                if (err[0]) { masterHadErr = true; anyError = true; }
            }

            if (!masterHadErr && remoteMasterVer >= 0L) {
                prefs.saveLong(SyncScopeHelper.verKey("master"), remoteMasterVer);
            }
        }

        // 7. الأصناف + وحدات التعبئة + رصيد المخزون الحي (stockByStore)
        if (scope.syncProducts) {
            String k = SyncScopeHelper.cursorKey("products");
            long c = prefs.getLong(k, 0L);
            if (shouldPullScope(prefs, "products", remoteProductsVer, c)) {
                long[] maxMs = new long[]{c};
                boolean[] err = new boolean[]{false};
                List<CatalogRow> prodDocs=new ArrayList<>();
                if(BranchScope.limited()==null){
                    for(var d:fetchCollectionSafe(compRef.collection("products"),overlap(c),null,maxMs,err,"products"))
                        prodDocs.add(new CatalogRow(d.getId(),d.getData()));
                }else{
                    try{
                        Map<String,Object> request=new java.util.HashMap<>();
                        request.put("companyId",compRef.getId());
                        request.put("action","catalog");
                        do{
                            var call=com.google.firebase.functions.FirebaseFunctions.getInstance().getHttpsCallable("branchDesk").call(request);
                            var page=(Map<?,?>)Tasks.await(call,IO_TIMEOUT_SEC,TimeUnit.SECONDS).getData();
                            for(Object item:(List<?>)page.get("rows")){
                                Map<?,?> row=(Map<?,?>)item;
                                prodDocs.add(new CatalogRow((String)row.get("id"),row));
                                maxMs[0]=Math.max(maxMs[0],((Number)row.get("updated")).longValue());
                            }
                            request.put("after",page.get("after"));
                        }while(request.get("after")!=null);
                    }catch(Exception error){err[0]=true;prodDocs.clear();}
                }
                for (CatalogRow doc : prodDocs) {
                    String remoteId = doc.getId();
                    Product existing = roomDb.productDao().getProductByIdSync(remoteId);
                    if(Boolean.TRUE.equals(doc.getBoolean("serialTracking")))com.hpp.accountantpro.accounting.SerialHold.prefs(appCtx,compRef.getId()).edit().putBoolean("tracked/"+remoteId,true).apply();
                    Product p = existing != null ? existing : new Product();
                    p.id = remoteId;
                    p.name = safeStr(doc.getString("name"));

                    String bc = doc.getString("barcode");
                    if (bc != null && bc.trim().isEmpty()) bc = null;
                    if (bc != null && roomDb.productDao().checkBarcodeExistsExcluding(bc, remoteId) > 0) {
                        bc = null;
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
                    if (doc.contains("minStockAlertUnitId")) p.minStockAlertUnitId = doc.getString("minStockAlertUnitId");
                    p.expiryDate = doc.getLong("expiryDate");
                    Long days189=doc.getLong("expiryWarningDays");
                    p.expiryWarningDays=days189!=null && days189>=1 && days189<=365?days189.intValue():null;
                    p.defaultStoreId = resolveValidStoreId(doc.getString("defaultStoreId"), storeIdRemap, roomDb);
                    String supId = doc.getString("defaultSupplierId");
                    p.defaultSupplierId = (supId != null && roomDb.partnerDao().getPartnerByIdSync(supId) != null) ? supId : null;
                    p.isActive = !Boolean.FALSE.equals(doc.getBoolean("isActive"));
                    p.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
                    p.isSynced = true;
                    p.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());

                    if (existing != null) roomDb.productDao().update(p); else roomDb.productDao().insert(p);

                    Object unitsObj = doc.get("units");
                    if (unitsObj instanceof List) {
                        roomDb.productUnitDao().deleteByProductId(p.id);
                        List<ProductUnit> parsedUnits = new ArrayList<>();
                        int order = 0;
                        for (Object item : (List<?>) unitsObj) {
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

                    applyPulledStockSnapshot(doc, p, roomDb, storeIdRemap, scope);
                    pulledTotal++;
                }
                saveCollectionCursor(prefs, k, c, maxMs[0], err[0]);
                if (!err[0] && remoteProductsVer >= 0L) {
                    prefs.saveLong(SyncScopeHelper.verKey("products"), remoteProductsVer);
                }
                if (err[0]) anyError = true;
            }
        }

        // 8. الفواتير (sales / purchases / returns) — كاملة أو خاصة بالموظف فقط
        if (scope.syncAllSales) {
            int pulled = pullInvoicesCollection(prefs, compRef, roomDb, "sales", "sales",
                    SyncScopeHelper.cursorKey("sales"), null, remoteSalesVer,
                    storeIdRemap, boxIdRemap, currencyIdRemap);
            if (pulled < 0) anyError = true;
            else if (pulled > 0) { pulledTotal += pulled; needAccountingReconcile = true; }
        } else if (scope.syncMySales && !scope.userId.isEmpty()) {
            int pulled = pullInvoicesCollection(prefs, compRef, roomDb, "sales", "myTx",
                    SyncScopeHelper.myCursorKey("sales", scope.userId), scope.userId, remoteMyTxVer,
                    storeIdRemap, boxIdRemap, currencyIdRemap);
            if (pulled < 0) anyError = true;
            else pulledTotal += pulled;
        }

        if (scope.syncAllPurchases) {
            int pulled = pullInvoicesCollection(prefs, compRef, roomDb, "purchases", "purchases",
                    SyncScopeHelper.cursorKey("purchases"), null, remotePurchasesVer,
                    storeIdRemap, boxIdRemap, currencyIdRemap);
            if (pulled < 0) anyError = true;
            else if (pulled > 0) { pulledTotal += pulled; needAccountingReconcile = true; }
        }

        if (scope.syncAllReturns) {
            int pulled = pullInvoicesCollection(prefs, compRef, roomDb, "returns", "returns",
                    SyncScopeHelper.cursorKey("returns"), null, remoteReturnsVer,
                    storeIdRemap, boxIdRemap, currencyIdRemap);
            if (pulled < 0) anyError = true;
            else if (pulled > 0) { pulledTotal += pulled; needAccountingReconcile = true; }
        } else if (scope.syncMyReturns && !scope.userId.isEmpty()) {
            int pulled = pullInvoicesCollection(prefs, compRef, roomDb, "returns", "myTx",
                    SyncScopeHelper.myCursorKey("returns", scope.userId), scope.userId, remoteMyTxVer,
                    storeIdRemap, boxIdRemap, currencyIdRemap);
            if (pulled < 0) anyError = true;
            else pulledTotal += pulled;
        }

        // 9. السندات (vouchers) — كاملة أو خاصة بالموظف فقط
        if (scope.syncAllVouchers || (scope.syncMyVouchers && !scope.userId.isEmpty())) {
            boolean ownOnly = !scope.syncAllVouchers;
            String k = ownOnly ? SyncScopeHelper.myCursorKey("vouchers", scope.userId) : SyncScopeHelper.cursorKey("vouchers");
            String verScope = ownOnly ? "myTx" : "vouchers";
            long remoteV = ownOnly ? remoteMyTxVer : remoteVouchersVer;
            long c = prefs.getLong(k, 0L);

            if (shouldPullScope(prefs, verScope, remoteV, c)) {
                long[] maxMs = new long[]{c};
                boolean[] err = new boolean[]{false};
                List<DocumentSnapshot> voucherDocs = fetchCollectionSafe(
                        compRef.collection("vouchers"), overlap(c), ownOnly ? scope.userId : null, maxMs, err, "vouchers");
                for (DocumentSnapshot doc : voucherDocs) {
                    String remoteId = doc.getId();
                    boolean applied = roomDb.runInTransaction(() -> {
                        Voucher existing = roomDb.voucherDao().getVoucherByIdSync(remoteId);
                        if (existing != null && !existing.isSynced) return false;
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
                        v.shiftId = doc.getString("shiftId");
                        v.userId = (uId != null && roomDb.userDao().getUserByIdSync(uId) != null) ? uId : null;
                        v.description = doc.getString("description");
                        v.date = readLong(doc, "date", System.currentTimeMillis());
                        v.invoiceId = doc.getString("invoiceId");
                        v.debtSplit = doc.getString("debtSplit");
                        v.currencyAmount = readDouble(doc, "currencyAmount", 0.0);
                        v.currencySymbol = doc.getString("currencySymbol");
                        v.exchangeRate = readDouble(doc, "exchangeRate", 1.0);
                        v.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
                        v.isSynced = true;
                        v.cloudRevision = DocumentRevision.of(doc.getData());
                        v.cloudConflict = false;
                        v.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());
                        if (existing != null) roomDb.voucherDao().update(v); else roomDb.voucherDao().insert(v);
                        return true;
                    });
                    if (!applied) { err[0]=true; continue; }
                    pulledTotal++;
                    if (!ownOnly) needAccountingReconcile = true;
                }
                saveCollectionCursor(prefs, k, c, maxMs[0], err[0]);
                if (!err[0] && !ownOnly && remoteV >= 0L) {
                    prefs.saveLong(SyncScopeHelper.verKey("vouchers"), remoteV);
                }
                if (err[0]) anyError = true;
            }
        }

        if (!anyError && scope.usesMyTxBeacon() && remoteMyTxVer >= 0L) {
            prefs.saveLong(SyncScopeHelper.verKey("myTx"), remoteMyTxVer);
        }

        // 10. حركات المخزون (لأمين المخزن والمدير والمحاسب والمراجع فقط)
        if (scope.syncAllStockMovements) {
            String k = SyncScopeHelper.cursorKey("stock_movements");
            long c = prefs.getLong(k, 0L);
            if (shouldPullScope(prefs, "stock", remoteStockVer, c)) {
                long[] maxMs = new long[]{c};
                boolean[] err = new boolean[]{false};
                List<DocumentSnapshot> moveDocs = fetchCollectionSafe(compRef.collection("stock_movements"), overlap(c), null, maxMs, err, "stock_movements");
                for (DocumentSnapshot doc : moveDocs) {
                    if (disputed.contains(doc.getString("referenceId"))) {
                        err[0]=true;
                        continue;
                    }
                    String remoteId = doc.getId();
                    String prodId = doc.getString("productId");
                    String storeId = resolveValidStoreId(doc.getString("storeId"), storeIdRemap, roomDb);
                    if (prodId == null || storeId == null || roomDb.productDao().getProductByIdSync(prodId) == null) {
                        err[0] = true;
                        continue;
                    }
                    if (roomDb.stockMovementDao().getMovementByIdSync(remoteId) != null) continue;
                    StockMovement sm = new StockMovement();
                    sm.id = remoteId;
                    if (doc.get("lotCode") instanceof String && doc.get("lotExpiry") instanceof String) {
                        sm.lotCode = doc.getString("lotCode");
                        sm.lotExpiry = doc.getString("lotExpiry");
                    }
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
                    sm.shiftId = doc.getString("shiftId");
                    sm.userId = doc.getString("userId");
                    sm.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
                    sm.isSynced = true;
                    sm.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());
                    roomDb.stockMovementDao().insert(sm);
                    pulledTotal++;
                    needStockReconcile = true;
                }
                saveCollectionCursor(prefs, k, c, maxMs[0], err[0]);
                if (!err[0] && remoteStockVer >= 0L) {
                    prefs.saveLong(SyncScopeHelper.verKey("stock"), remoteStockVer);
                }
                if (err[0]) anyError = true;
            }
        }

        // Keep the personal journal cursor independent of the company ledger.
        boolean ownJournal = scope.syncOwnJournals;
        if (scope.syncAllJournals || ownJournal) {
            String k = ownJournal ? SyncScopeHelper.myCursorKey("journal_entries",scope.userId)
                                  : SyncScopeHelper.cursorKey("journal_entries");
            String journalScope = ownJournal ? "journal_my_"+scope.userId : "journal";
            long c = prefs.getLong(k, 0L);
            if (shouldPullScope(prefs, journalScope, remoteJournalVer, c)) {
                long[] maxMs = new long[]{c};
                boolean[] err = new boolean[]{false};
                List<DocumentSnapshot> jeDocs = fetchCollectionSafe(compRef.collection("journal_entries"), overlap(c), ownJournal ? scope.userId : null, maxMs, err, "journal_entries");
                // Keep a durable list of rejected ids, never financial payloads.
                var rejected = appCtx.getSharedPreferences("journal_rejections", Context.MODE_PRIVATE);
                for (DocumentSnapshot doc : jeDocs) {
                    if (disputed.contains(doc.getString("referenceId"))) {
                        err[0]=true;
                        continue;
                    }
                    int status = upsertPulledJournalEntry(doc, roomDb, accountIdRemap);
                    String rejectionKey = doc.getReference().getPath();
                    if (status == INVALID_JOURNAL) {
                        if (!rejected.edit().putBoolean(rejectionKey,true).commit()) err[0] = true;
                        Log.w(TAG,"Invalid journal excluded from ledger; review journal_rejections");
                        continue;
                    }
                    if (status >= 0 && rejected.contains(rejectionKey))
                        rejected.edit().remove(rejectionKey).apply();
                    if (status < 0) {
                        err[0] = true;
                    } else if (status > 0) {
                        pulledTotal++;
                        needAccountingReconcile = true;
                    }
                }
                if (roomDb.journalDao().deriveReversals() > 0) needAccountingReconcile = true;
                saveCollectionCursor(prefs, k, c, maxMs[0], err[0]);
                if (!err[0] && remoteJournalVer >= 0L) {
                    prefs.saveLong(SyncScopeHelper.verKey(journalScope), remoteJournalVer);
                }
                if (err[0]) anyError = true;
            }
        }

        // 12. إعادة احتساب الأرصدة المشتقة بما يطابق نطاق الدور
        AccountingEngine engine = new AccountingEngine(appCtx, roomDb);
        if (scope.isFullLedger) {
            boolean firstRun = (curMasterCursor == 0L && pulledTotal > 0);
            if (needStockReconcile || needAccountingReconcile || firstRun) {
                try {
                    engine.recalculateDerivedBalancesSync();
                } catch (Throwable t) {
                    Log.w(TAG, "Ledger reconciliation warning: " + t.getMessage());
                    anyError = true;
                }
            }
            if (isSignedInOwner && !anyError && remoteStockMapVersion < CURRENT_STOCK_MAP_VERSION) {
                List<StockMovement> stillUnsynced = roomDb.stockMovementDao().getUnsyncedMovementsSync();
                if (stillUnsynced == null || stillUnsynced.isEmpty()) {
                    try {
                        backfillStockByStoreOnce(fs, compRef, roomDb, deviceId);
                    } catch (Throwable t) {
                        Log.w(TAG, "stockByStore backfill skipped: " + t.getMessage());
                    }
                }
            }
        } else if (scope.syncAllStockMovements) {
            if (needStockReconcile || (curMasterCursor == 0L && pulledTotal > 0)) {
                try {
                    engine.recalculateDerivedBalancesForScopeSync(true, false);
                } catch (Throwable t) {
                    Log.w(TAG, "Stock-only reconciliation warning: " + t.getMessage());
                    anyError = true;
                }
            }
        }

        return new PullOutcome(pulledTotal, anyError);
    }

    private static final class CatalogRow {
        final String id;
        final Map<?,?> data;
        CatalogRow(String id,Map<?,?> data){this.id=id;this.data=data;}
        String getId(){return id;}
        Object get(String key){return data.get(key);}
        boolean contains(String key){return data.containsKey(key);}
        String getString(String key){return (String)get(key);}
        Boolean getBoolean(String key){return (Boolean)get(key);}
        Long getLong(String key){Object n=get(key);return n instanceof Number?((Number)n).longValue():null;}
    }
    private static long readLong(CatalogRow row,String key,long fallback){
        Long n=row.getLong(key);
        return n==null?fallback:n;
    }
    private static double readDouble(CatalogRow row,String key,double fallback){
        return asDouble(row.get(key),fallback);
    }
    private static void applyPulledStockSnapshot(CatalogRow doc,
                                                 Product p,
                                                 AppDatabase roomDb,
                                                 Map<String, String> storeIdRemap,
                                                 SyncScopeHelper.SyncScope scope) {
        if ("SERVICE".equalsIgnoreCase(p.type)) return;

        Object stockByStoreObj = doc.get("stockByStore");
        if (stockByStoreObj instanceof Map) {
            Map<?, ?> sbs = (Map<?, ?>) stockByStoreObj;
            for (Map.Entry<?, ?> entry : sbs.entrySet()) {
                if(BranchScope.limited()!=null&&!BranchScope.allowed("warehouses").contains(asStr(entry.getKey())))continue;
                String stId = resolveValidStoreId(asStr(entry.getKey()), storeIdRemap, roomDb);
                if (stId == null) continue;
                double serverQty = asDouble(entry.getValue(), 0.0);
                if (!scope.syncAllStockMovements) {
                    double localPending = roomDb.stockMovementDao().getUnsyncedNetQtySync(p.id, stId);
                    StockBalance sb = new StockBalance(p.id, stId, round4(serverQty + localPending));
                    sb.lastUpdated = System.currentTimeMillis();
                    roomDb.stockDao().insert(sb);
                } else {
                    List<StockMovement> existingMoves = roomDb.stockMovementDao().getMovementsByProductAndStoreSync(p.id, stId);
                    if (existingMoves == null || existingMoves.isEmpty()) {
                        StockBalance sb = new StockBalance(p.id, stId, round4(serverQty));
                        sb.lastUpdated = System.currentTimeMillis();
                        roomDb.stockDao().insert(sb);
                    }
                }
            }
            return;
        }

        Object stockObj = doc.get("stockBalances");
        if (stockObj instanceof List) {
            for (Object sItem : (List<?>) stockObj) {
                if (!(sItem instanceof Map)) continue;
                Map<?, ?> sm = (Map<?, ?>) sItem;
                String stId = resolveValidStoreId(asStr(sm.get("storeId")), storeIdRemap, roomDb);
                if (stId == null) continue;
                double qty = asDouble(sm.get("quantity"), 0.0);
                if (!scope.syncAllStockMovements) {
                    double localPending = roomDb.stockMovementDao().getUnsyncedNetQtySync(p.id, stId);
                    StockBalance sb = new StockBalance(p.id, stId, round4(qty + localPending));
                    sb.lastUpdated = asLong(sm.get("lastUpdated"), System.currentTimeMillis());
                    roomDb.stockDao().insert(sb);
                } else {
                    List<StockMovement> existingMoves = roomDb.stockMovementDao().getMovementsByProductAndStoreSync(p.id, stId);
                    if (existingMoves == null || existingMoves.isEmpty()) {
                        StockBalance sb = new StockBalance(p.id, stId, qty);
                        sb.lastUpdated = asLong(sm.get("lastUpdated"), System.currentTimeMillis());
                        roomDb.stockDao().insert(sb);
                    }
                }
            }
        }
    }

    private static void backfillStockByStoreOnce(FirebaseFirestore fs,
                                                 DocumentReference compRef,
                                                 AppDatabase roomDb,
                                                 String deviceId) throws Exception {
        List<Product> allProducts = roomDb.productDao().getAllProductsSync();
        List<PendingWrite> writes = new ArrayList<>();
        if (allProducts != null) {
            for (Product p : allProducts) {
                if (p == null || "SERVICE".equalsIgnoreCase(p.type)) continue;
                List<StockBalance> balances = roomDb.stockDao().getBalancesForProductSync(p.id);
                if (balances == null || balances.isEmpty()) continue;
                Map<String, Object> stockMap = new HashMap<>();
                for (StockBalance sb : balances) {
                    if (sb.storeId != null && !sb.storeId.trim().isEmpty()) {
                        stockMap.put(sb.storeId, round4(sb.quantity));
                    }
                }
                if (!stockMap.isEmpty()) {
                    Map<String, Object> upd = new HashMap<>();
                    upd.put("stockByStore", stockMap);
                    upd.put("serverUpdatedAt", FieldValue.serverTimestamp());
                    writes.add(new PendingWrite(compRef.collection("products").document(p.id), upd, true));
                }
            }
        }
        if (!writes.isEmpty()) {
            commitBatchedWrites(fs, writes);
        }
        Map<String, Object> beacon = new HashMap<>();
        beacon.put("stockMapVersion", CURRENT_STOCK_MAP_VERSION);
        beacon.put("productsVer", FieldValue.increment(1));
        beacon.put("lastDeviceId", deviceId);
        beacon.put("serverUpdatedAt", FieldValue.serverTimestamp());
        Tasks.await(compRef.collection("sync_beacons").document("master").set(beacon, SetOptions.merge()),
                IO_TIMEOUT_SEC, TimeUnit.SECONDS);
    }

    private static int pullInvoicesCollection(PrefsManager prefs,
                                              DocumentReference compRef,
                                              AppDatabase roomDb,
                                              String colName,
                                              String verScope,
                                              String cursorKey,
                                              @Nullable String filterUserId,
                                              long remoteVer,
                                              Map<String, String> storeIdRemap,
                                              Map<String, String> boxIdRemap,
                                              Map<String, String> currencyIdRemap) {
        long c = prefs.getLong(cursorKey, 0L);
        if (!shouldPullScope(prefs, verScope, remoteVer, c)) {
            return 0;
        }
        long[] maxMs = new long[]{c};
        boolean[] err = new boolean[]{false};
        List<DocumentSnapshot> invDocs = fetchCollectionSafe(
                compRef.collection(colName), overlap(c), filterUserId, maxMs, err, colName);
        int pulled = 0;
        for (DocumentSnapshot doc : invDocs) {
            int res = roomDb.runInTransaction(() -> upsertPulledInvoice(doc, roomDb, storeIdRemap, boxIdRemap, currencyIdRemap));
            if (res < 0) err[0] = true;
            else if (res > 0) pulled++;
        }
        saveCollectionCursor(prefs, cursorKey, c, maxMs[0], err[0]);
        if (!err[0] && filterUserId == null && remoteVer >= 0L) {
            prefs.saveLong(SyncScopeHelper.verKey(verScope), remoteVer);
        }
        return err[0] ? -1 : pulled;
    }

    private static int upsertPulledInvoice(DocumentSnapshot doc,
                                           AppDatabase roomDb,
                                           Map<String, String> storeIdRemap,
                                           Map<String, String> boxIdRemap,
                                           Map<String, String> currencyIdRemap) {
        String remoteId = doc.getId();
        boolean missingProductRef = false;

        InvoiceHeader existing = roomDb.invoiceDao().getInvoiceHeaderByIdSync(remoteId);
        if (existing != null && !existing.isSynced) return -1;
        java.util.Map<String,InvoiceDetail> previousLots=new java.util.HashMap<>();
        if(existing!=null && "PURCHASE".equals(existing.type) && "PURCHASE".equals(doc.getString("type"))){
            for(InvoiceDetail old:roomDb.invoiceDao().getRawDetailsByInvoiceIdSync(remoteId))
                if(!old.isDeleted && old.lotCode!=null)previousLots.put(old.id,old);
        }
        Object itemsObj = doc.get("items");
        List<InvoiceDetail> parsedDetails = new ArrayList<>();
        if (itemsObj instanceof List) {
            for (Object it : (List<?>) itemsObj) {
                if (!(it instanceof Map)) continue;
                Map<?, ?> dm = (Map<?, ?>) it;
                String prodId = asStr(dm.get("productId"));
                if (prodId.isEmpty() || roomDb.productDao().getProductByIdSync(prodId) == null) {
                    missingProductRef = true;
                    continue;
                }
                InvoiceDetail d = new InvoiceDetail();
                String dId = asStr(dm.get("id"));
                if (!dId.isEmpty()) d.id = dId;
                d.invoiceId = remoteId;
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
                if(dm.get("lotCode") instanceof String && dm.get("lotExpiry") instanceof String){
                    d.lotCode=(String)dm.get("lotCode");
                    d.lotExpiry=(String)dm.get("lotExpiry");
                } else if(!dId.isEmpty() && !dm.containsKey("lotCode") && !dm.containsKey("lotExpiry")){
                    // A legacy client may resend an existing line without lot metadata.
                    InvoiceDetail prior=previousLots.get(dId);
                    if(prior!=null && remoteId.equals(prior.invoiceId) && prodId.equals(prior.productId)
                            && java.util.Objects.equals(d.unitId,prior.unitId) && java.util.Objects.equals(d.storeId,prior.storeId)){
                        d.lotCode=prior.lotCode;
                        d.lotExpiry=prior.lotExpiry;
                    }
                }
                d.discount = asDouble(dm.get("discount"), 0.0);
                d.taxAmount = asDouble(dm.get("taxAmount"), 0.0);
                d.total = asDouble(dm.get("total"), 0.0);
                d.isSynced = true;
                parsedDetails.add(d);
            }
        }
        if (missingProductRef) return -1;

        InvoiceHeader h = existing != null ? existing : new InvoiceHeader();
        h.id = remoteId;
        h.invoiceNumber = safeStr(doc.getString("invoiceNumber"));
        h.date = readLong(doc, "date", System.currentTimeMillis());
        long dueDate = readLong(doc, "dueDate", 0L);
        h.dueDate = dueDate > 0 ? dueDate : null;
        long periods=readLong(doc,"installmentCount",0);
        h.installmentCount=periods>=2 && periods<=120?(int)periods:0;
        h.financedCents=readLong(doc,"financedCents",0);
        h.type = safeStr(doc.getString("type"));
        h.status = safeStr(doc.getString("status"));
        h.paymentType = doc.getString("paymentType");
        String pId = doc.getString("partnerId");
        h.partnerId = (pId != null && roomDb.partnerDao().getPartnerByIdSync(pId) != null) ? pId : null;
        String uId = doc.getString("userId");
        h.shiftId = doc.getString("shiftId");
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
        h.cloudRevision = DocumentRevision.of(doc.getData());
        h.cloudConflict = false;
        h.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());
        if (existing != null) roomDb.invoiceDao().updateHeader(h); else roomDb.invoiceDao().insertHeader(h);

        if (itemsObj instanceof List) {
            roomDb.invoiceDao().deleteDetailsByInvoiceIdSync(h.id);
            for (InvoiceDetail d : parsedDetails) {
                roomDb.invoiceDao().insertDetail(d);
            }
        }
        return 1;
    }

    private static final int INVALID_JOURNAL = -2;

    private static int upsertPulledJournalEntry(DocumentSnapshot doc,
                                                AppDatabase roomDb,
                                                Map<String, String> accountIdRemap) {
        String remoteId = doc.getId();
        String remoteStatus = safeStr(doc.getString("status")).isEmpty() ? "POSTED" : safeStr(doc.getString("status"));
        JournalEntry existing = roomDb.journalDao().getEntryByIdSync(remoteId);
        if (existing != null) return 0;
        if (!"POSTED".equals(remoteStatus) && !"REVERSED".equals(remoteStatus)) return INVALID_JOURNAL;

        Object linesObj = doc.get("lines");
        if (!(linesObj instanceof List)) return INVALID_JOURNAL;

        List<JournalEntryLine> parsedLines = new ArrayList<>();
        int order = 1;
        for (Object lo : (List<?>) linesObj) {
            if (!(lo instanceof Map)) return INVALID_JOURNAL;
            Map<?, ?> lm = (Map<?, ?>) lo;
            String accId = resolveAccountId(asStr(lm.get("accountId")), asStr(lm.get("accountCode")), accountIdRemap, roomDb, null);
            if (accId == null || accId.isEmpty()) return -1;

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
        if (parsedLines.isEmpty()) return INVALID_JOURNAL;

        String entryNumber = safeStr(doc.getString("entryNumber"));
        if (!entryNumber.isEmpty()) {
            JournalEntry numClash = roomDb.journalDao().getEntryByNumberSync(entryNumber);
            if (numClash != null && !remoteId.equals(numClash.id)) {
                String suffix = remoteId.length() >= 4 ? remoteId.substring(0, 4).toUpperCase(java.util.Locale.US) : "SYNC";
                entryNumber = entryNumber + "-" + suffix;
            }
        }

        JournalEntry je = new JournalEntry();
        je.id = remoteId;
        je.entryNumber = entryNumber;
        je.entryDate = readLong(doc, "entryDate", System.currentTimeMillis());
        je.referenceType = doc.getString("referenceType");
        je.referenceId = doc.getString("referenceId");
        je.description = doc.getString("description");
        je.totalDebit = readDouble(doc, "totalDebit", 0.0);
        je.totalCredit = readDouble(doc, "totalCredit", 0.0);
        je.status = "POSTED";
        je.reversedByEntryId = null;
        je.userId = doc.getString("userId");
        je.fiscalYear = (int) readLong(doc, "fiscalYear", 2026L);
        je.isDeleted = Boolean.TRUE.equals(doc.getBoolean("isDeleted"));
        je.isSynced = true;
        je.updatedAt = readLong(doc, "clientUpdatedAt", System.currentTimeMillis());

        double debit = 0, credit = 0;
        for (JournalEntryLine line : parsedLines) {
            if (!Double.isFinite(line.debit) || !Double.isFinite(line.credit)
                    || line.debit < 0 || line.credit < 0 || (line.debit > 0 && line.credit > 0)) return INVALID_JOURNAL;
            debit += line.debit;
            credit += line.credit;
        }
        if (!Double.isFinite(debit) || !Double.isFinite(credit)
                || !Double.isFinite(je.totalDebit) || !Double.isFinite(je.totalCredit)
                || parsedLines.size() < 2 || debit <= 0 || Math.abs(debit-credit) >= 0.005
                || Math.abs(je.totalDebit-debit) >= 0.005 || Math.abs(je.totalCredit-credit) >= 0.005) return INVALID_JOURNAL;
        roomDb.runInTransaction(() -> {
            roomDb.journalDao().insertEntry(je);
            roomDb.journalDao().insertLines(parsedLines);
        });
        return 1;
    }

    // =========================================================================
    // أدوات مساعدة للدفع والسحب وحل المعرّفات
    // =========================================================================

    private static long overlap(long cursorMs) {
        return cursorMs > CURSOR_OVERLAP_MS ? (cursorMs - CURSOR_OVERLAP_MS) : 0L;
    }

    static Map<String,Object> encodeVoucher(AppDatabase roomDb,Voucher v,String deviceId,
            String actorId,String effUserId,String branchId,Account acc) {
        Map<String, Object> m = baseCloudMap(v.id, v.createdAt, v.updatedAt, v.isDeleted, deviceId, actorId);
        m.put("branchId", BranchScope.assigned("boxes",v.boxId,branchId));
        m.put("shiftId", v.shiftId);
        m.put("voucherNumber", safeStr(v.voucherNumber));
        m.put("type", safeStr(v.type));
        m.put("amount", v.amount);
        m.put("boxId", v.boxId);
        m.put("partnerId", v.partnerId);
        m.put("accountId", v.accountId);
        m.put("accountCode", acc != null ? safeStr(acc.code) : "");
        m.put("userId", effUserId);
        m.put("description", v.description);
        m.put("date", v.date != null ? v.date : System.currentTimeMillis());
        m.put("invoiceId", v.invoiceId);
        m.put("debtSplit",v.debtSplit);
        m.put("currencyAmount", v.currencyAmount);
        m.put("currencySymbol", v.currencySymbol);
        m.put("exchangeRate", v.exchangeRate);
        return m;
    }

    static Map<String,Object> encodeInvoiceHeader(AppDatabase roomDb,InvoiceHeader h,String deviceId,
            String actorId,String effUserId,String branchId) {
        Map<String, Object> m = baseCloudMap(h.id, h.createdAt, h.updatedAt, h.isDeleted, deviceId, actorId);
        m.put("branchId", branchId);
        m.put("shiftId", h.shiftId);
        m.put("invoiceNumber", safeStr(h.invoiceNumber));
        m.put("date", h.date != null ? h.date : System.currentTimeMillis());
        m.put("dueDate", h.dueDate);
        m.put("installmentCount",h.installmentCount);
        m.put("financedCents",h.financedCents);
        m.put("type", safeStr(h.type));
        m.put("status", safeStr(h.status));
        m.put("paymentType", safeStr(h.paymentType));
        m.put("partnerId", h.partnerId);
        m.put("userId", effUserId);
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
        List itemMaps = new ArrayList<>();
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
                if(d.lotCode!=null){
                    dm.put("lotCode",d.lotCode);
                    dm.put("lotExpiry",d.lotExpiry);
                }
                dm.put("discount", d.discount);
                dm.put("taxAmount", d.taxAmount);
                dm.put("total", d.total);
                itemMaps.add(dm);
            }
        }
        if(BranchScope.limited()==null&&rawDetails!=null){
            java.util.Set<String> assigned=new java.util.HashSet<>();
            for(InvoiceDetail d:rawDetails){
                if(d.storeId!=null&&!d.storeId.isEmpty()&&!"DEFAULT".equals(d.storeId))
                    assigned.add(BranchScope.assigned("warehouses",d.storeId,branchId));
            }
            if(h.boxId!=null&&!h.boxId.isEmpty())assigned.add(BranchScope.assigned("boxes",h.boxId,branchId));
            if(!assigned.isEmpty())m.put("branchId",assigned.size()==1?assigned.iterator().next():"_mixed");
        }
        m.put("items", itemMaps);
        return m;
    }

    private static int deliverDocuments(FirebaseFirestore fs, AppDatabase db,
                                        List<PendingWrite> writes, boolean voucher) throws Exception {
        int delivered=0;
        for(int start=0; start<writes.size(); start+=16) {
            List<PendingWrite> page=writes.subList(start,Math.min(start+16,writes.size()));
            List<String> revisions=new ArrayList<>();
            for(PendingWrite w:page) revisions.add(DocumentRevision.of(w.data));
            // Only the callable can create a new split. Re-read it below to handle lost replies.
            for(PendingWrite w:page) {
                if(!w.newSplit())continue;
                Map<String,Object> payload=new HashMap<>(w.data);
                payload.remove("serverUpdatedAt");
                Map<String,Object> input=new HashMap<>();
                input.put("companyId",w.ref.getParent().getParent().getId());
                input.put("voucher",payload);
                try {
                    Tasks.await(com.google.firebase.functions.FirebaseFunctions.getInstance()
                            .getHttpsCallable("settleVoucher").call(input),IO_TIMEOUT_SEC,TimeUnit.SECONDS);
                } catch(Exception e) {
                    if(e instanceof InterruptedException)throw e;
                    Log.w(TAG,"Checking settlement after missing confirmation");
                }
            }
            List<DocumentRevision.Decision> result=Tasks.await(fs.runTransaction(tx -> {
                List<DocumentRevision.Decision> decisions=new ArrayList<>();
                for(int i=0;i<page.size();i++) {
                    PendingWrite w=page.get(i);
                    String remote=DocumentRevision.of(tx.get(w.ref).getData());
                    decisions.add(w.newSplit() && remote==null ? DocumentRevision.Decision.CONFLICT :
                            DocumentRevision.decide(w.base, remote, revisions.get(i)));
                }
                for(int i=0;i<page.size();i++) {
                    PendingWrite w=page.get(i);
                    if(decisions.get(i)==DocumentRevision.Decision.WRITE)
                        tx.set(w.ref,w.data,SetOptions.merge());
                }
                return decisions;
            }),IO_TIMEOUT_SEC,TimeUnit.SECONDS);
            for(int i=0;i<page.size();i++) {
                PendingWrite w=page.get(i);
                boolean conflict=result.get(i)==DocumentRevision.Decision.CONFLICT;
                String revision=conflict?w.base:revisions.get(i);
                Long stamp=w.stamp;
                if(voucher) db.voucherDao().recordDelivery(w.ref.getId(),stamp,revision,conflict);
                else db.invoiceDao().recordDelivery(w.ref.getId(),stamp,revision,conflict);
                if(!conflict) delivered++;
            }
        }
        return delivered;
    }

    private static class PendingWrite {
        final DocumentReference ref;
        final Map<String, Object> data;
        boolean newSplit(){
            return base==null && data.get("debtSplit")!=null && !Boolean.TRUE.equals(data.get("isDeleted"));
        }
        String base;
        Long stamp;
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
            for (PendingWrite pw : writes) {
                try {
                    Tasks.await(pw.ref.set(pw.data), IO_TIMEOUT_SEC, TimeUnit.SECONDS);
                } catch (Exception singleEx) {
                    DocumentSnapshot existing = Tasks.await(pw.ref.get(), IO_TIMEOUT_SEC, TimeUnit.SECONDS);
                    if (existing == null || !existing.exists()) throw singleEx;
                    Object wantedStatus = pw.data.get("status");
                    String remoteStatus = existing.getString("status");
                    if ("POSTED".equals(wantedStatus) && "REVERSED".equals(remoteStatus)) continue;
                    if (wantedStatus != null && !String.valueOf(wantedStatus).equals(remoteStatus)) {
                        throw singleEx;
                    }
                }
            }
        }
    }

    private static List<DocumentSnapshot> fetchCollectionPaged(CollectionReference col,
                                                               long querySinceMs,
                                                               @Nullable String filterUserId,
                                                               long[] maxServerMs) throws Exception {
        String branch=BranchScope.limited();
        if(branch!=null&&("boxes".equals(col.getId())||"warehouses".equals(col.getId()))){
            List<DocumentSnapshot> scoped=new ArrayList<>();
            for(String id:BranchScope.allowed(col.getId())){
                var doc=Tasks.await(col.document(id).get(com.google.firebase.firestore.Source.SERVER),IO_TIMEOUT_SEC,TimeUnit.SECONDS);
                if(!doc.exists())continue;
                scoped.add(doc);
                Timestamp ts=doc.getTimestamp("serverUpdatedAt");
                if(ts!=null)maxServerMs[0]=Math.max(maxServerMs[0],ts.toDate().getTime());
            }
            return scoped;
        }
        boolean scoped=branch!=null&&BranchScope.scoped(col.getId());
        Query base = col;
        if(scoped)base=col.whereEqualTo("branchId",branch).limit(PAGE_SIZE);
        else {
        if (filterUserId != null && !filterUserId.trim().isEmpty()) {
            base = base.whereEqualTo("userId", filterUserId.trim());
        }
        if (querySinceMs > 0L) {
            base = base.whereGreaterThan("serverUpdatedAt", new Timestamp(new Date(querySinceMs)));
        }
        base = base.orderBy("serverUpdatedAt", Query.Direction.ASCENDING).limit(PAGE_SIZE);
        }

        List<DocumentSnapshot> allDocs = new ArrayList<>();
        DocumentSnapshot lastDoc = null;
        for (int page = 0; page < MAX_PAGES; page++) {
            Query pageQuery = (lastDoc != null) ? base.startAfter(lastDoc) : base;
            QuerySnapshot snap = Tasks.await(pageQuery.get(), IO_TIMEOUT_SEC, TimeUnit.SECONDS);
            List<DocumentSnapshot> docs = (snap != null) ? snap.getDocuments() : Collections.emptyList();
            if (docs.isEmpty()) break;
            for (DocumentSnapshot d : docs) {
                if(scoped&&filterUserId!=null&&!filterUserId.trim().isEmpty()&&!filterUserId.equals(d.getString("userId")))continue;
                allDocs.add(d);
                Timestamp ts = d.getTimestamp("serverUpdatedAt");
                if (ts != null) {
                    long ms = ts.toDate().getTime();
                    if (ms > maxServerMs[0]) maxServerMs[0] = ms;
                }
            }
            if (docs.size() < PAGE_SIZE) break;
            lastDoc = docs.get(docs.size() - 1);
        }
        return allDocs;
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
    private static String resolveCurrencyId(@Nullable String remoteId, @Nullable String code, Map<String, String> remap, AppDatabase roomDb) {
        if (remoteId != null && remap.containsKey(remoteId)) return remap.get(remoteId);
        if (remoteId != null && !remoteId.trim().isEmpty() && roomDb.currencyDao().getCurrencyByIdSync(remoteId) != null) return remoteId;
        if (code != null && !code.trim().isEmpty()) {
            Currency c = roomDb.currencyDao().getCurrencyByCodeSync(code.trim());
            if (c != null) return c.id;
        }
        Currency base = roomDb.currencyDao().getBaseCurrencySync();
        return base != null ? base.id : null;
    }

    @Nullable
    private static String resolveAccountId(@Nullable String remoteId, @Nullable String code, Map<String, String> remap, AppDatabase roomDb, @Nullable String fallbackCode) {
        if (remoteId != null && remap.containsKey(remoteId)) return remap.get(remoteId);
        if (remoteId != null && !remoteId.trim().isEmpty() && roomDb.accountDao().getAccountByIdSync(remoteId) != null) return remoteId;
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
        if (remoteId != null && !remoteId.trim().isEmpty() && roomDb.storeDao().getStoreByIdSync(remoteId) != null) return remoteId;
        List<Store> stores = roomDb.storeDao().getAllStoresSync();
        return (stores != null && !stores.isEmpty()) ? stores.get(0).id : null;
    }

    @Nullable
    private static String resolveValidBoxId(@Nullable String remoteId, Map<String, String> remap, AppDatabase roomDb) {
        if (remoteId != null && remap.containsKey(remoteId)) return remap.get(remoteId);
        if (remoteId != null && !remoteId.trim().isEmpty() && roomDb.boxDao().getBoxByIdSync(remoteId) != null) return remoteId;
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

    private static String safeStr(@Nullable String s) { return s != null ? s.trim() : ""; }
    private static long readLong(DocumentSnapshot doc, String key, long def) { Long v = doc.getLong(key); return v != null ? v : def; }
    private static double readDouble(DocumentSnapshot doc, String key, double def) { Double v = doc.getDouble(key); return v != null ? v : def; }
    private static String asStr(@Nullable Object o) { return o != null ? String.valueOf(o).trim() : ""; }
    private static double asDouble(@Nullable Object o, double def) {
        if (o instanceof Number) return ((Number) o).doubleValue();
        try { return o != null ? Double.parseDouble(String.valueOf(o)) : def; } catch (Exception e) { return def; }
    }
    private static long asLong(@Nullable Object o, long def) {
        if (o instanceof Number) return ((Number) o).longValue();
        try { return o != null ? Long.parseLong(String.valueOf(o)) : def; } catch (Exception e) { return def; }
    }
    private static double round4(double v) { return Math.round(v * 10000.0) / 10000.0; }
}
