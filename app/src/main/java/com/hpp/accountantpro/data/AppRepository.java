package com.hpp.accountantpro.data;

import android.app.Application;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.accounting.AccountingEngine;
import com.hpp.accountantpro.accounting.SaleApproval;
import com.hpp.accountantpro.data.dao.*;
import com.hpp.accountantpro.data.entities.*;
import com.hpp.accountantpro.data.enums.AccountNature;
import com.hpp.accountantpro.data.enums.AccountType;
import com.hpp.accountantpro.data.enums.InvoiceType;
import com.hpp.accountantpro.data.models.BarcodeMatch;
import com.hpp.accountantpro.data.models.LedgerLineItem;
import com.hpp.accountantpro.data.models.ProductWithStock;
import com.hpp.accountantpro.data.models.TrialBalanceRow;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.utils.AccountConstants;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.PartnerOpening;
import com.hpp.accountantpro.utils.PartnerWorkbook;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

import androidx.annotation.NonNull;
import com.hpp.accountantpro.ui.sales.PaymentLeg;
public class AppRepository {

    private final Application app;
    private final AppDatabase db;
    private final AccountingEngine accountingEngine;
    private final InvoiceDao invoiceDao;
    private final StockDao stockDao;
    private final VoucherDao voucherDao;
    private final ProductDao productDao;
    private final ProductUnitDao productUnitDao;
    private final AccountDao accountDao;
    private final BoxDao boxDao;
    private final CurrencyDao currencyDao;
    private final StoreDao storeDao;
    private final UserDao userDao;
    private final PartnerDao partnerDao;
    private final EmployeeDao employeeDao;
    private final JournalDao journalDao;
    private final StockMovementDao stockMovementDao;
    private final ExecutorService executor;
    private final LiveData<List<Account>> allAccounts;
    private final LiveData<List<InvoiceHeader>> draftInvoices;

    // P2-4: Singleton بخيوط مشتركة
    private static volatile AppRepository INSTANCE;
    public static AppRepository getInstance(Application app) {
        if (INSTANCE == null) {
            synchronized (AppRepository.class) {
                if (INSTANCE == null) INSTANCE = new AppRepository(app);
            }
        }
        return INSTANCE;
    }
    private AppRepository(Application app) {
        this.app = app;
        this.db = AppDatabase.getDatabase(app);
        this.accountingEngine = new AccountingEngine(app, db);
        this.invoiceDao = db.invoiceDao();
        this.stockDao = db.stockDao();
        this.voucherDao = db.voucherDao();
        this.productDao = db.productDao();
        this.productUnitDao = db.productUnitDao();
        this.accountDao = db.accountDao();
        this.userDao = db.userDao();
        this.partnerDao = db.partnerDao();
        this.employeeDao = db.employeeDao();
        this.currencyDao = db.currencyDao();
        this.boxDao = db.boxDao();
        this.storeDao = db.storeDao();
        this.journalDao = db.journalDao();
        this.stockMovementDao = db.stockMovementDao();
        this.executor = Executors.newFixedThreadPool(4);

        this.allAccounts = accountDao.getAllAccounts();
        this.draftInvoices = invoiceDao.getDraftInvoices();
    }

    public AccountingEngine getAccountingEngine() {
        return accountingEngine;
    }

    private String getCurrentUserName() {
        User u = SessionManager.getInstance(app).getCurrentUser();
        return u != null ? u.fullName : "System";
    }

    // --- Currencies & Boxes ---
    public LiveData<List<Currency>> getAllCurrencies() { return currencyDao.getAllCurrencies(); }
    public LiveData<List<Box>> getAllBoxes() { return boxDao.getAllBoxes(); }
    public LiveData<List<Box>> getBoxesByCurrency(String currencyId) { return boxDao.getBoxesByCurrency(currencyId); }

    @Nullable
    public String getDefaultBoxIdSync() {
        List<Box> boxes = boxDao.getAllActiveBoxesSync();
        if (boxes == null || boxes.isEmpty()) return null;
        Currency base = currencyDao.getBaseCurrencySync();
        if (base != null && base.id != null) {
            for (Box b : boxes) {
                if (b != null && base.id.equals(b.currencyId)) {
                    return b.id;
                }
            }
        }
        return boxes.get(0).id;
    }

    // --- Invoices ---
    public LiveData<List<InvoiceDetailItem>> getInvoiceDetails(String invoiceId) {
        return invoiceDao.getInvoiceDetails(invoiceId);
    }

    public void getInvoiceDetails(String invoiceId, Consumer<List<InvoiceDetailItem>> callback) {
        executor.execute(() -> {
            List<InvoiceDetailItem> details = invoiceDao.getInvoiceDetailsSync(invoiceId);
            if (callback != null) callback.accept(details);
        });
    }

    public void insertInvoiceHeader(InvoiceHeader header, Runnable onSuccess) {
        executor.execute(() -> {
            invoiceDao.insertHeader(header);
            if (onSuccess != null) onSuccess.run();
        });
    }

    public void addInvoiceItem(InvoiceDetail detail) {
        if (detail == null || detail.invoiceId == null) return;
        executor.execute(() -> db.runInTransaction(() -> {
            InvoiceHeader h = invoiceDao.getInvoiceHeaderByIdSync(detail.invoiceId);
            if (h == null || "POSTED".equals(h.status)) return;
            invoiceDao.insertDetail(detail);
            invoiceDao.updateInvoiceTotal(detail.invoiceId);
        }));
    }

    public LiveData<List<InvoiceHeader>> getDraftInvoicesByType(String type) {
        return invoiceDao.getDraftInvoicesByType(type);
    }

    public LiveData<List<InvoiceHeader>> getFilteredInvoices(String partnerId, long from, long to) {
        return invoiceDao.getFilteredInvoices(partnerId, from, to);
    }

    public LiveData<InvoiceHeader> getInvoiceHeaderById(String id) {
        return invoiceDao.getInvoiceHeaderById(id);
    }

    public void deleteInvoiceDetail(String detailId, String invoiceId) {
        if (detailId == null || invoiceId == null) return;
        executor.execute(() -> db.runInTransaction(() -> {
            InvoiceHeader h = invoiceDao.getInvoiceHeaderByIdSync(invoiceId);
            if (h == null || "POSTED".equals(h.status)) return;
            invoiceDao.deleteDetailById(detailId);
            invoiceDao.updateInvoiceTotal(invoiceId);
        }));
    }

    public void updateInvoiceHeader(InvoiceHeader header) {
        if (header == null) return;
        executor.execute(() -> invoiceDao.updateHeader(header));
    }

    public LiveData<List<InvoiceHeader>> getDraftInvoices() {
        return draftInvoices;
    }

    public InvoiceDetail getInvoiceDetailByProductSync(String invoiceId, String productId) {
        return invoiceDao.getDetailByProductSync(invoiceId, productId);
    }

    public InvoiceDetail getInvoiceDetailByProductAndUnitSync(String invoiceId, String productId, @Nullable String unitId) {
        return invoiceDao.getDetailByProductAndUnitSync(invoiceId, productId, unitId);
    }

    public void updateInvoiceDetail(InvoiceDetail detail) {
        if (detail == null || detail.invoiceId == null) return;
        executor.execute(() -> db.runInTransaction(() -> {
            InvoiceHeader h = invoiceDao.getInvoiceHeaderByIdSync(detail.invoiceId);
            if (h == null || "POSTED".equals(h.status)) return;
            invoiceDao.updateDetail(detail);
            invoiceDao.updateInvoiceTotal(detail.invoiceId);
        }));
    }

    public void updateDetailQuantity(String detailId, double newQty) {
        if (detailId == null || !Double.isFinite(newQty) || newQty <= 0.0) return;
        executor.execute(() -> db.runInTransaction(() -> {
            InvoiceDetail d = invoiceDao.getDetailByIdSync(detailId);
            if (d == null || d.invoiceId == null) return;
            InvoiceHeader h = invoiceDao.getInvoiceHeaderByIdSync(d.invoiceId);
            if (h == null || "POSTED".equals(h.status)) return;
            d.quantity = newQty;
            d.total = Math.round(d.quantity * d.price * 100.0) / 100.0;
            invoiceDao.updateDetail(d);
            invoiceDao.updateInvoiceTotal(d.invoiceId);
        }));
    }

    public InvoiceHeader getInvoiceHeaderByIdSync(String id) {
        return invoiceDao.getInvoiceHeaderByIdSync(id);
    }

    public List<InvoiceDetailItem> getInvoiceDetailsSync(String id) {
        return invoiceDao.getInvoiceDetailsSync(id);
    }

    public double calculateInvoiceTotalSync(String invoiceId) {
        return invoiceDao.calculateTotalSync(invoiceId);
    }

    // --- Accounting Engine Posting Methods ---

    public void postInvoice(InvoiceHeader header) {
        if (header == null || header.id == null) return;
        final String invoiceId = header.id;
        executor.execute(() -> {
            try {
                db.runInTransaction(() -> {
                    InvoiceHeader fresh = invoiceDao.getInvoiceHeaderByIdSync(invoiceId);
                    if (fresh == null || "POSTED".equals(fresh.status)) return;
                    List<InvoiceDetailItem> items = invoiceDao.getInvoiceDetailsSync(fresh.id);
                    String userName = getCurrentUserName();
                    boolean isCash = "CASH".equals(fresh.paymentType);
                    if (InvoiceType.PURCHASE.name().equals(fresh.type)) {
                        accountingEngine.postPurchaseInvoiceSync(
                                fresh, items, fresh.paidAmount, fresh.boxId,
                                fresh.receivedAmount, fresh.exchangeRate, null, fresh.notes, userName);
                    } else if ("PURCHASE_RETURN".equals(fresh.type)) {
                        accountingEngine.postPurchaseReturnSync(
                                fresh, items, isCash, fresh.boxId, userName);
                    } else if ("SALES_RETURN".equals(fresh.type)) {
                        accountingEngine.postSalesReturnSync(
                                fresh, items, isCash, fresh.boxId, userName);
                    } else {
                        accountingEngine.postSalesInvoiceSync(
                                fresh, items, fresh.paidAmount, fresh.boxId,
                                fresh.receivedAmount, fresh.exchangeRate, null, fresh.notes, userName);
                    }
                });
            } catch (Exception e) {
                android.util.Log.e("AppRepository", "postInvoice failed", e);
            }
        });
    }

    public void processInvoicePosting(InvoiceHeader header, List<InvoiceDetailItem> items,
                                      boolean isCash, double paidAmountLocal,
                                      String boxId, double foreignAmount,
                                      double exchangeRate, String currencySymbol, String note) {
        processInvoicePosting(header, items, isCash, paidAmountLocal, boxId, foreignAmount, exchangeRate, currencySymbol, note, null, null);
    }

    public void processInvoicePosting(InvoiceHeader header, List<InvoiceDetailItem> items,
                                      boolean isCash, double paidAmountLocal,
                                      String boxId, double foreignAmount,
                                      double exchangeRate, String currencySymbol, String note,
                                      @Nullable Runnable onSuccess, @Nullable Consumer<String> onError) {
        executor.execute(() -> {
            try {
                SaleApproval.post(app,db,() -> {
                    InvoiceHeader draft=invoiceDao.getInvoiceHeaderByIdSync(header.id);
                    if(draft==null)throw new IllegalStateException(app.getString(R.string.err_invoice_not_found));
                    accountingEngine.postSalesInvoiceSync(draft,invoiceDao.getInvoiceDetailsSync(draft.id),
                            paidAmountLocal,boxId,foreignAmount,exchangeRate,currencySymbol,note,getCurrentUserName());
                });
                if (onSuccess != null) onSuccess.run();
            } catch (Exception e) {
                e.printStackTrace();
                if (onError != null) onError.accept(e.getMessage() != null ? e.getMessage() : "Error");
            }
        });
    }

    public void processPurchasePosting(String invoiceId, String boxId, boolean isCash,
                                       double paidAmountLocal, double foreignAmount,
                                       double exchangeRate, String currencySymbol, String note,
                                       @Nullable Runnable onSuccess, @Nullable Consumer<String> onError) {
        executor.execute(() -> {
            try {
                db.runInTransaction(() -> {
                    InvoiceHeader header = invoiceDao.getInvoiceHeaderByIdSync(invoiceId);
                    if (header == null) {
                        throw new IllegalStateException(app.getString(R.string.err_invoice_not_found));
                    }
                    if (!Double.isFinite(paidAmountLocal) || paidAmountLocal < 0.0) {
                        throw new IllegalArgumentException(app.getString(R.string.err_invalid_amount));
                    }
                    List<InvoiceDetailItem> items = invoiceDao.getInvoiceDetailsSync(invoiceId);
                    double effectivePaid = paidAmountLocal;
                    if (isCash && effectivePaid <= 0.0) {
                        double total = invoiceDao.calculateTotalSync(invoiceId);
                        double clampedDiscount = Math.min(Math.max(0.0, header.discountAmount), total);
                        double cleanTax = Math.max(0.0, header.taxAmount);
                        effectivePaid = Math.round(Math.max(0.0, total - clampedDiscount + cleanTax) * 100.0) / 100.0;
                    }
                    accountingEngine.postPurchaseInvoiceSync(
                            header, items, effectivePaid, boxId, foreignAmount,
                            exchangeRate, currencySymbol, note, getCurrentUserName());
                });
                if (onSuccess != null) onSuccess.run();
            } catch (Exception e) {
                e.printStackTrace();
                if (onError != null) onError.accept(e.getMessage() != null ? e.getMessage() : "Error");
            }
        });
    }

    public void processSalesReturn(InvoiceHeader header, List<InvoiceDetailItem> items,
                                   boolean isCashRefund, String boxId,
                                   @Nullable Runnable onSuccess, @Nullable Consumer<String> onError) {
        executor.execute(() -> {
            try {
                db.runInTransaction(() -> accountingEngine.postSalesReturnSync(
                        header, items, isCashRefund, boxId, getCurrentUserName()));
                if (onSuccess != null) onSuccess.run();
            } catch (Exception e) {
                e.printStackTrace();
                if (onError != null) onError.accept(e.getMessage() != null ? e.getMessage() : "Error");
            }
        });
    }

    public void processPurchaseReturn(InvoiceHeader header, List<InvoiceDetailItem> items,
                                      boolean isCashRefund, String boxId,
                                      @Nullable Runnable onSuccess, @Nullable Consumer<String> onError) {
        executor.execute(() -> {
            try {
                db.runInTransaction(() -> accountingEngine.postPurchaseReturnSync(
                        header, items, isCashRefund, boxId, getCurrentUserName()));
                if (onSuccess != null) onSuccess.run();
            } catch (Exception e) {
                e.printStackTrace();
                if (onError != null) onError.accept(e.getMessage() != null ? e.getMessage() : "Error");
            }
        });
    }

    public void processInvoicePayment(String invoiceId, String boxId, double foreignAmount,
                                      double exchangeRate, String currencySymbol, String note) {
        if (invoiceId == null || invoiceId.trim().isEmpty()) return;
        executor.execute(() -> {
            try {
                db.runInTransaction(() -> {
                    if (!Double.isFinite(foreignAmount) || foreignAmount <= 0.0
                            || !Double.isFinite(exchangeRate) || exchangeRate <= 0.0) {
                        throw new IllegalArgumentException(app.getString(R.string.err_invalid_amount));
                    }
                    InvoiceHeader header = invoiceDao.getInvoiceHeaderByIdSync(invoiceId);
                    if (header == null) {
                        throw new IllegalStateException(app.getString(R.string.err_invoice_not_found));
                    }
                    if (!"POSTED".equals(header.status)) {
                        throw new IllegalStateException("Cannot apply payment to non-posted invoice: " + header.status);
                    }
                    double localEquivalent = Math.round(foreignAmount * exchangeRate * 100.0) / 100.0;
                    header.paidAmount = Math.round((header.paidAmount + localEquivalent) * 100.0) / 100.0;
                    double rem = Math.round((header.netAmount - header.paidAmount) * 100.0) / 100.0;
                    header.remainingAmount = rem <= 0.0 ? 0.0 : rem;
                    header.isSynced = false;
                    header.updatedAt = System.currentTimeMillis();
                    invoiceDao.updateHeader(header);

                    boolean isOutflow = InvoiceType.PURCHASE.name().equals(header.type)
                            || "SALES_RETURN".equals(header.type);
                    User curUser = SessionManager.getInstance(app).getCurrentUser();

                    Voucher voucher = new Voucher();
                    voucher.date = System.currentTimeMillis();
                    voucher.type = isOutflow ? "PAYMENT" : "RECEIPT";
                    voucher.amount = localEquivalent;
                    voucher.currencyAmount = foreignAmount;
                    voucher.currencySymbol = currencySymbol;
                    voucher.exchangeRate = exchangeRate;
                    voucher.description = app.getString(R.string.voucher_desc_invoice_payment,
                            (header.invoiceNumber != null ? header.invoiceNumber : ""), note != null ? note : "");
                    voucher.partnerId = header.partnerId;
                    voucher.boxId = boxId;
                    voucher.invoiceId = invoiceId;
                    voucher.userId = (curUser != null && curUser.id != null) ? curUser.id : header.userId;

                    accountingEngine.postVoucherSync(voucher, getCurrentUserName());
                });
            } catch (Exception e) {
                android.util.Log.e("AppRepository", "processInvoicePayment failed", e);
            }
        });
    }

    public com.hpp.accountantpro.utils.DebtAging openDebts(Voucher voucher){
        Partner p=partnerDao.getPartnerByIdSync(voucher.partnerId);
        if(p==null || p.isDeleted || "SUPPLIER".equals(p.type)!="PAYMENT".equals(voucher.type))
            throw new IllegalStateException(app.getString(R.string.split_changed));
        return new com.hpp.accountantpro.utils.DebtAging(partnerDao.customerMovements(p.id),p.currentBalance,System.currentTimeMillis());
    }

    public void createVoucher(Voucher voucher) {
        createVoucher(voucher, null, null);
    }

    public void createVoucher(Voucher voucher, @Nullable Runnable onSuccess, @Nullable Consumer<String> onError) {
        if (voucher == null) return;
        executor.execute(() -> {
            try {
                db.runInTransaction(() -> {
                    if(voucher.debtSplit!=null){
                        var open=openDebts(voucher).openInvoices();
                        var split=com.hpp.accountantpro.utils.DebtAging.decode(voucher.debtSplit,Math.round(voucher.amount*100));
                        if(split.isEmpty() || split.entrySet().stream().anyMatch(e->e.getValue()>open.getOrDefault(e.getKey(),0L)))
                            throw new IllegalStateException(app.getString(R.string.split_changed));
                    }
                    accountingEngine.postVoucherSync(voucher, getCurrentUserName());
                });
                if (onSuccess != null) onSuccess.run();
            } catch (Exception e) {
                e.printStackTrace();
                if (onError != null) onError.accept(e.getMessage() != null ? e.getMessage() : "Error");
            }
        });
    }

    public void reverseJournalEntry(String entryId, String userId, String userName, String reason,
                                    @Nullable Runnable onSuccess, @Nullable Consumer<String> onError) {
        executor.execute(() -> {
            try {
                com.hpp.accountantpro.accounting.PayrollSourceGuard.check(app,journalDao.getEntryByIdSync(entryId));
                final JournalEntry[] revHolder = new JournalEntry[1];
                db.runInTransaction(() -> {
                    revHolder[0] = accountingEngine.reverseJournalEntrySync(entryId, userId, userName, reason);
                });
                JournalEntry rev = revHolder[0];
                com.hpp.accountantpro.utils.PrefsManager prefs = com.hpp.accountantpro.utils.PrefsManager.getInstance(app);
                String authType = prefs.getString(com.hpp.accountantpro.utils.PrefsManager.KEY_AUTH_TYPE, "GUEST");
                String companyId = prefs.getString(com.hpp.accountantpro.utils.PrefsManager.KEY_ACTIVE_COMPANY_ID, "");
                if (rev != null && !"GUEST".equals(authType) && companyId != null && !companyId.trim().isEmpty()) {
                    java.util.Map<String, Object> revMap = new java.util.HashMap<>();
                    revMap.put("id", rev.id);
                    revMap.put("entryNumber", rev.entryNumber != null ? rev.entryNumber : "");
                    revMap.put("entryDate", rev.entryDate);
                    revMap.put("description", rev.description != null ? rev.description : "");
                    revMap.put("totalDebit", rev.totalDebit);
                    revMap.put("totalCredit", rev.totalCredit);
                    revMap.put("fiscalYear", rev.fiscalYear);
                    revMap.put("referenceType", rev.referenceType != null ? rev.referenceType : "REVERSAL");
                    revMap.put("referenceId", rev.referenceId != null ? rev.referenceId : entryId);
                    revMap.put("userId", rev.userId != null ? rev.userId : (userId != null ? userId : ""));
                    com.hpp.accountantpro.data.cloud.CloudFunctionsClient.reverseJournalEntry(
                            companyId,
                            entryId,
                            revMap,
                            reason,
                            new com.hpp.accountantpro.data.cloud.CloudFunctionsClient.Callback<java.util.Map<String, Object>>() {
                                @Override
                                public void onSuccess(@NonNull java.util.Map<String, Object> result) {
                                    android.util.Log.i("AppRepository", "Cloud journal reversal synced: " + entryId);
                                }
                                @Override
                                public void onError(@NonNull String errorMessage, @Nullable String errorCode) {
                                    android.util.Log.w("AppRepository", "Cloud journal reversal pending [" + errorCode + "]: " + errorMessage);
                                }
                            }
                    );
                }
                if (onSuccess != null) onSuccess.run();
            } catch (Exception e) {
                e.printStackTrace();
                if (onError != null) onError.accept(e.getMessage() != null ? e.getMessage() : "Error");
            }
        });
    }

    // --- Journals, Ledger, Trial Balance & Stock Card ---
    public LiveData<List<JournalEntry>> getAllJournalEntries() { return journalDao.getAllEntries(); }
    public LiveData<List<JournalEntryLine>> getJournalLines(String entryId) { return journalDao.getLinesByEntryId(entryId); }
    public LiveData<List<StockMovement>> getProductStockMovements(String productId) { return stockMovementDao.getMovementsByProduct(productId); }

    public void getTrialBalanceAsync(long fromDate, long toDate, Consumer<List<TrialBalanceRow>> callback) {
        executor.execute(() -> {
            List<TrialBalanceRow> rows = journalDao.getTrialBalanceSync(fromDate, toDate);
            if (callback != null) callback.accept(rows);
        });
    }

    public void getAccountLedgerAsync(String accountId, long fromDate, long toDate, Consumer<List<LedgerLineItem>> callback) {
        executor.execute(() -> {
            List<LedgerLineItem> rows = journalDao.getAccountLedgerSync(accountId, fromDate, toDate);
            if (callback != null) callback.accept(rows);
        });
    }

    // --- Users & Auth ---
    public LiveData<User> login(String username, String passwordHash) {
        return userDao.login(username, passwordHash);
    }

    // --- Products & Inventory ---
    public LiveData<List<Product>> getAllProducts() { return productDao.getAllProducts(); }
    public LiveData<List<ProductWithStock>> searchProductsWithStock(String query) { return productDao.searchProductsWithStock(query); }
    public List<Product> getAllProductsSync() { return productDao.getAllProductsSync(); }
    public List<Product> getProductsByCategorySync(String categoryId) { return productDao.getProductsByCategorySync(categoryId); }
    public List<Product> searchProductsSync(String query) { return productDao.searchProductsSync(query); }
    public List<Product> searchProductsByCategorySync(String query, String categoryId) { return productDao.searchProductsByCategorySync(query, categoryId); }
    public LiveData<List<Store>> getAllStores() { return storeDao.getAllStores(); }

    public LiveData<List<ProductUnit>> getUnitsForProduct(String productId) {
        return productUnitDao.getUnitsForProduct(productId);
    }

    public List<ProductUnit> getUnitsForProductSync(String productId) {
        return productUnitDao.getUnitsForProductSync(productId);
    }

    public List<ProductUnit> getAllActiveUnitsSync() {
        return productUnitDao.getAllActiveUnitsSync();
    }

    @Nullable
    public ProductUnit getDefaultPurchaseUnitSync(String productId) {
        List<ProductUnit> units = productUnitDao.getUnitsForProductSync(productId);
        if (units == null || units.isEmpty()) return null;
        ProductUnit largest = null;
        for (ProductUnit u : units) {
            if (u.isDefaultPurchase) return u;
            if (largest == null || u.conversionFactor > largest.conversionFactor) {
                largest = u;
            }
        }
        return largest;
    }

    /**
     * بحث موحد بالباركود: يتحقق أولاً من باركود وحدات التعبئة (كرتون/شدة/علبة)،
     * ثم من باركود الوحدة الأساسية للصنف.
     */
    @Nullable
    public BarcodeMatch findProductByBarcodeSync(@Nullable String rawBarcode) {
        if (rawBarcode == null) return null;
        String code = rawBarcode.trim();
        if (code.isEmpty()) return null;

        ProductUnit matchedUnit = productUnitDao.getUnitByBarcodeSync(code);
        if (matchedUnit != null) {
            Product product = productDao.getProductByIdSync(matchedUnit.productId);
            if (product != null && !product.isDeleted) {
                return new BarcodeMatch(product, matchedUnit);
            }
        }

        Product baseProduct = productDao.getProductByBarcodeSync(code);
        if (baseProduct != null && !baseProduct.isDeleted) {
            return new BarcodeMatch(baseProduct, null);
        }
        return null;
    }

    public double checkStockQuantity(String productId, String storeId) {
        // G1-14: عند تحديد مخزن صالح يُرجَع رصيده الفعلي فقط حتى لو كان 0.0 (لا رجوع لرصيد كل المخازن)
        if (storeId != null) {
            String cleanStoreId = storeId.trim();
            if (!cleanStoreId.isEmpty()
                    && !"DEFAULT".equals(cleanStoreId) && !"DEFAULT_STORE_ID".equals(cleanStoreId) && !"MAIN_STORE_UUID".equals(cleanStoreId)) {
                StockBalance sb = stockDao.getStockBalanceSync(productId, cleanStoreId);
                return sb != null ? sb.quantity : 0.0;
            }
        }
        return stockDao.getQuantity(productId);
    }

    // --- Accounts & Partners ---
    public LiveData<List<Account>> getAllAccounts() { return allAccounts; }
    public String getMaxCodeInParent(String id) { return accountDao.getMaxCodeInParent(id); }

    public LiveData<List<Partner>> getAllPartners() { return partnerDao.getAllPartners(); }
    public LiveData<List<Partner>> getAllCustomers() { return partnerDao.getAllCustomers(); }
    public LiveData<List<Partner>> getAllSuppliers() { return partnerDao.getAllSuppliers(); }
    public LiveData<Partner> getPartnerById(String partnerId) { return partnerDao.getPartnerById(partnerId); }
    public void insertPartner(Partner partner) {
        if (partner == null) return;
        executor.execute(() -> {
            partner.isSynced = false;
            partner.updatedAt = System.currentTimeMillis();
            partnerDao.insert(partner);
            com.hpp.accountantpro.sync.SyncManager.triggerSync(app);
        });
    }

    public void updatePartner(Partner partner) {
        if (partner == null) return;
        executor.execute(() -> {
            db.runInTransaction(()->{
                Partner current=partnerDao.getPartnerByIdSync(partner.id);
                if(current==null || current.isDeleted)return;
                current.name=partner.name;
                current.phone=partner.phone;
                current.address=partner.address;
                current.taxNumber=partner.taxNumber;
                User editor=SessionManager.getInstance(app).getCurrentUser();
                if(editor!=null && editor.isSuperAdmin && !"SUPPLIER".equals(current.type)
                        && Double.isFinite(partner.creditLimit) && partner.creditLimit>=0)
                    current.creditLimit=partner.creditLimit;
                current.wholesale=partner.wholesale;
                current.isSynced=false;
                current.updatedAt=System.currentTimeMillis();
                partnerDao.update(current);
            });
            com.hpp.accountantpro.sync.SyncManager.triggerSync(app);
        });
    }

    public interface OnInsertListener {
        void onInsert(long id);
    }

    public void createCustomerWithAccount(String name, String phone) {
        createPartnerWithAccount(name, phone, "CUSTOMER");
    }

    public void insertAccount(Account account) {
        insertAccount(account, null, null);
    }

    public void insertAccount(Account account,
                              @Nullable Runnable onSuccess,
                              @Nullable Consumer<String> onError) {
        executor.execute(() -> {
            try {
                db.runInTransaction(() -> {
                    java.util.List<Account> all = accountDao.getAllAccountsFullSync();
                    java.util.Map<String, Account> byId = new java.util.HashMap<>();
                    if (all != null) {
                        for (Account a : all) {
                            if (a != null && a.id != null) byId.put(a.id, a);
                        }
                    }
                    Account parent = account.parentId != null ? accountDao.getAccountByIdSync(account.parentId) : null;
                    if (!com.hpp.accountantpro.utils.SapAccountGuard.isValidParentForManualAccount(parent, byId)) {
                        throw new IllegalStateException(app.getString(R.string.err_parent_must_be_group));
                    }
                    if (account.name == null || account.name.trim().isEmpty()
                            || account.code == null || account.code.trim().isEmpty()) {
                        throw new IllegalStateException(app.getString(R.string.err_name_and_code_required));
                    }
                    if (accountDao.getAccountByCodeSync(account.code.trim()) != null) {
                        throw new IllegalStateException(app.getString(R.string.err_account_code_exists, account.code.trim()));
                    }
                    account.name = account.name.trim();
                    account.code = account.code.trim();
                    double openingBal = account.currentBalance;
                    account.currentBalance = 0.0;
                    account.isSystem = false;
                    account.isSynced = false;
                    account.updatedAt = System.currentTimeMillis();
                    accountDao.insert(account);
                    if (Math.abs(openingBal) >= 0.01) {
                        User u = SessionManager.getInstance(app).getCurrentUser();
                        accountingEngine.postAccountOpeningBalanceSync(account, openingBal, u != null ? u.id : null);
                    }
                });
                com.hpp.accountantpro.sync.SyncManager.triggerSync(app);
                if (onSuccess != null) onSuccess.run();
            } catch (Exception e) {
                if (onError != null) {
                    onError.accept(e.getMessage() != null ? e.getMessage() : "Error");
                } else {
                    android.util.Log.e("AppRepository", "insertAccount failed", e);
                }
            }
        });
    }

    public void renameCustomAccount(String accountId, String newName,
                                    @Nullable Runnable onSuccess, @Nullable Consumer<String> onError) {
        executor.execute(() -> {
            try {
                Account acc = accountDao.getAccountByIdSync(accountId);
                if (acc == null) {
                    if (onError != null) onError.accept(app.getString(R.string.err_entry_not_found));
                    return;
                }
                if (com.hpp.accountantpro.utils.SapAccountGuard.isSystemAccount(acc)) {
                    if (onError != null) onError.accept(app.getString(R.string.err_system_account_protected));
                    return;
                }
                if (newName == null || newName.trim().isEmpty()) {
                    if (onError != null) onError.accept(app.getString(R.string.err_name_and_code_required));
                    return;
                }
                accountDao.renameCustomAccountSync(accountId, newName.trim(), System.currentTimeMillis());
                com.hpp.accountantpro.sync.SyncManager.triggerSync(app);
                if (onSuccess != null) onSuccess.run();
            } catch (Exception e) {
                if (onError != null) onError.accept(e.getMessage() != null ? e.getMessage() : "Error");
            }
        });
    }

    public void deleteCustomAccount(String accountId,
                                    @Nullable Runnable onSuccess, @Nullable Consumer<String> onError) {
        executor.execute(() -> {
            try {
                Account acc = accountDao.getAccountByIdSync(accountId);
                if (acc == null) {
                    if (onError != null) onError.accept(app.getString(R.string.err_entry_not_found));
                    return;
                }
                if (com.hpp.accountantpro.utils.SapAccountGuard.isSystemAccount(acc)) {
                    if (onError != null) onError.accept(app.getString(R.string.err_system_account_protected));
                    return;
                }
                boolean hasLinks = Math.abs(acc.currentBalance) >= 0.005
                        || accountDao.countActiveChildrenSync(accountId) > 0
                        || accountDao.countJournalLinesForAccountSync(accountId) > 0
                        || accountDao.countPartnersForAccountSync(accountId) > 0
                        || accountDao.countBoxesForAccountSync(accountId) > 0
                        || accountDao.countVouchersForAccountSync(accountId) > 0
                        || accountDao.countEmployeesForAccountSync(accountId) > 0;
                if (hasLinks) {
                    if (onError != null) onError.accept(app.getString(R.string.err_account_has_transactions));
                    return;
                }
                accountDao.softDeleteCustomAccountSync(accountId, System.currentTimeMillis());
                com.hpp.accountantpro.sync.SyncManager.triggerSync(app);
                if (onSuccess != null) onSuccess.run();
            } catch (Exception e) {
                if (onError != null) onError.accept(e.getMessage() != null ? e.getMessage() : "Error");
            }
        });
    }

    public void createPartnerWithAccount(String name, String phone, String type) {
        Partner partner = new Partner();
        partner.name = name;
        partner.phone = phone;
        partner.type = type;
        createPartnerWithAccount(partner);
    }

    public void createPartnerWithAccount(Partner partner) {
        if (partner != null) createPartnerWithAccount(partner,0,ok -> {});
    }

    public void createPartnerWithAccount(Partner partner,double debit,Consumer<Boolean> done) {
        User actor=SessionManager.getInstance(app).getCurrentUser();
        executor.execute(() -> {
            try {
                if(partner.creditLimit!=0 && (actor==null || !actor.isSuperAdmin ||
                        !Double.isFinite(partner.creditLimit) || partner.creditLimit<0))throw new IllegalArgumentException();
                db.runInTransaction(() -> insertPartnerOpening(partner,debit,actor));
            } catch (RuntimeException error) {
                android.util.Log.e("Partner", "Creation failed: "+error.getClass().getSimpleName());
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> done.accept(false));
                return;
            }
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> done.accept(true));
            com.hpp.accountantpro.sync.SyncManager.triggerSync(app);
        });
    }

    public void importPartnersSync(List<PartnerWorkbook.Row> rows, String company, String actorId) {
        if(rows.isEmpty() || rows.size()>100) throw new IllegalArgumentException();
        db.runInTransaction(()->{
            User actor=checkImportSession(company,actorId);
            var index=new PartnerWorkbook.Index(partnerDao.includingArchivedForImport());
            for(var row:rows){
                if(!index.add(row.name,row.phone)) throw new IllegalStateException();
                insertPartnerOpening(row.create(),row.debit,actor);
            }
            checkImportSession(company,actorId);
        });
        // Room has committed. A scheduling failure must not suggest retrying the import.
        try {
            com.hpp.accountantpro.sync.SyncManager.triggerSync(app);
        } catch (RuntimeException scheduling) {
            android.util.Log.w("Partner", "Pending periodic sync");
        }
    }

    private User checkImportSession(String company,String actorId){
        User user=SessionManager.getInstance(app).getCurrentUser();
        if(!PartnerOpening.allowed(user) || !user.isSuperAdmin || !user.id.equals(actorId) ||
                !java.util.Objects.equals(company,com.hpp.accountantpro.utils.NotificationHelper.company(app)))
            throw new SecurityException();
        return user;
    }

    private void insertPartnerOpening(Partner partner,double debit,User actor) {
        if (partnerDao.getPartnerByIdSync(partner.id)!=null) throw new IllegalStateException();
        User current=SessionManager.getInstance(app).getCurrentUser();
        if (debit!=0 && (!PartnerOpening.allowed(actor) || !PartnerOpening.allowed(current) ||
                !actor.id.equals(current.id))) throw new SecurityException();
        String parentCode = "SUPPLIER".equals(partner.type)
            ? AccountConstants.CODE_SUPPLIERS
            : AccountConstants.CODE_CUSTOMERS;
        Account parentAccount = accountDao.getAccountByCodeSync(parentCode);
        if (parentAccount == null) throw new IllegalStateException();
        if (parentAccount.isLeaf) {
            parentAccount.isLeaf = false;
            parentAccount.isSynced = false;
            parentAccount.updatedAt = System.currentTimeMillis();
            accountDao.update(parentAccount);
        }
        String maxCode = accountDao.getMaxCodeInParent(parentAccount.id);
        String nextCode;
        try {
            long candidate = (maxCode == null || maxCode.trim().isEmpty())
                    ? Long.parseLong(parentAccount.code.trim() + "001")
                    : (Long.parseLong(maxCode.trim()) + 1L);
            int guard = 0;
            while (accountDao.getAccountByCodeSync(String.valueOf(candidate)) != null && guard < 1000) {
                candidate++;
                guard++;
            }
            nextCode = String.valueOf(candidate);
        } catch (NumberFormatException nfe) {
            nextCode = parentAccount.code.trim() + String.format(java.util.Locale.US, "%03d", (System.currentTimeMillis() % 1000L));
            int guard = 0;
            while (accountDao.getAccountByCodeSync(nextCode) != null && guard < 50) {
                nextCode = parentAccount.code.trim() + (System.currentTimeMillis() % 10000L) + guard;
                guard++;
            }
        }

        Account newAccount = new Account();
        newAccount.name = partner.name;
        newAccount.code = nextCode;
        newAccount.parentId = parentAccount.id;
        newAccount.type = parentAccount.type;
        newAccount.nature = parentAccount.nature;
        newAccount.level = parentAccount.level + 1;
        newAccount.isLeaf = true;
        newAccount.isActive = true;
        newAccount.isSystem = false;
        newAccount.isSynced = false;
        newAccount.updatedAt = System.currentTimeMillis();
        newAccount.currentBalance = 0.0;
        accountDao.insert(newAccount);
        partner.accountId = newAccount.id;
        partner.currentBalance = 0;
        partner.isSynced = false;
        partner.updatedAt = System.currentTimeMillis();
        partnerDao.insert(partner);
        if (debit!=0) accountingEngine.postAccountOpeningBalanceSync(newAccount,
                PartnerOpening.forAccount(debit,newAccount.nature),actor.id,partner.id);
    }

    // --- Employees & General Ledger (2103) ---
    public LiveData<List<Employee>> getAllEmployees() {
        return employeeDao.getAllEmployees();
    }

    public List<Employee> getAllEmployeesSync() {
        return employeeDao.getAllEmployeesSync();
    }

    /**
     * ينشئ موظفاً جديداً ويربطه تلقائياً بحساب فرعي تحت 2103 (ذمم ومستحقات الموظفين) داخل معاملة ذرّية.
     */
    public Employee createEmployeeWithAccountSync(Employee employee) {
        if (employee == null) return null;
        final Employee[] created = new Employee[1];
        db.runInTransaction(() -> {
            long now = System.currentTimeMillis();
            if (employee.accountId == null || employee.accountId.trim().isEmpty()) {
                Account parentAccount = accountDao.getAccountByCodeSync(AccountConstants.CODE_EMPLOYEES);
                if (parentAccount == null) {
                    Account currentLiab = accountDao.getAccountByCodeSync("21");
                    String pid = currentLiab != null ? currentLiab.id : null;
                    int lvl = currentLiab != null ? (currentLiab.level + 1) : 3;
                    parentAccount = new Account(
                            app.getString(R.string.seed_acc_employees),
                            AccountConstants.CODE_EMPLOYEES,
                            AccountType.LIABILITY.name(),
                            AccountNature.CREDIT.name(),
                            lvl, false, pid);
                    parentAccount.isSystem = true;
                    parentAccount.isSynced = false;
                    accountDao.insert(parentAccount);
                }
                if (parentAccount.isLeaf) {
                    parentAccount.isLeaf = false;
                    parentAccount.isSynced = false;
                    parentAccount.updatedAt = now;
                    accountDao.update(parentAccount);
                }
                String maxCode = accountDao.getMaxCodeInParent(parentAccount.id);
                String nextCode;
                try {
                    long candidate = (maxCode == null || maxCode.trim().isEmpty())
                            ? Long.parseLong(parentAccount.code.trim() + "001")
                            : (Long.parseLong(maxCode.trim()) + 1L);
                    int guard = 0;
                    while (accountDao.getAccountByCodeSync(String.valueOf(candidate)) != null && guard < 1000) {
                        candidate++;
                        guard++;
                    }
                    nextCode = String.valueOf(candidate);
                } catch (NumberFormatException e) {
                    nextCode = parentAccount.code.trim() + String.format(java.util.Locale.US, "%03d", (now % 1000L));
                    int guard = 0;
                    while (accountDao.getAccountByCodeSync(nextCode) != null && guard < 50) {
                        nextCode = parentAccount.code.trim() + (now % 10000L) + guard;
                        guard++;
                    }
                }
                Account empAcc = new Account();
                empAcc.name = employee.fullName;
                empAcc.code = nextCode;
                empAcc.parentId = parentAccount.id;
                empAcc.type = parentAccount.type;
                empAcc.nature = parentAccount.nature;
                empAcc.level = parentAccount.level + 1;
                empAcc.isLeaf = true;
                empAcc.isActive = true;
                empAcc.isSystem = false;
                empAcc.isSynced = false;
                empAcc.updatedAt = now;
                empAcc.currentBalance = 0.0;
                accountDao.insert(empAcc);
                employee.accountId = empAcc.id;
            }
            employee.isSynced = false;
            employee.isDeleted = false;
            employee.updatedAt = now;
            employeeDao.insert(employee);
            created[0] = employee;
        });
        com.hpp.accountantpro.sync.SyncManager.triggerSync(app);
        return created[0];
    }

    public void saveEmployee(Employee employee, boolean isEditMode, @Nullable Runnable onDone) {
        if (employee == null) return;
        executor.execute(() -> {
            if (isEditMode) {
                employee.isSynced = false;
                employee.updatedAt = System.currentTimeMillis();
                employeeDao.update(employee);
                if (employee.accountId != null && !employee.accountId.trim().isEmpty()) {
                    Account acc = accountDao.getAccountByIdSync(employee.accountId);
                    if (acc != null && !acc.isSystem && employee.fullName != null
                            && !employee.fullName.trim().isEmpty()
                            && !employee.fullName.trim().equals(acc.name)) {
                        accountDao.renameCustomAccountSync(acc.id, employee.fullName.trim(), employee.updatedAt);
                    }
                }
                com.hpp.accountantpro.sync.SyncManager.triggerSync(app);
            } else {
                createEmployeeWithAccountSync(employee);
            }
            if (onDone != null) onDone.run();
        });
    }

    public void processInvoicePostingMulti(@NonNull String invoiceId,
                                           @Nullable List<PaymentLeg> legs,
                                           @Nullable String note,
                                           @Nullable Runnable onSuccess,
                                           @Nullable Consumer<String> onError) {
        processInvoicePostingMulti(invoiceId, legs, note, true, onSuccess, onError);
    }

    public void processInvoicePostingMulti(@NonNull String invoiceId,
                                           @Nullable List<PaymentLeg> legs,
                                           @Nullable String note,
                                           boolean returnChangeInCash,
                                           @Nullable Runnable onSuccess,
                                           @Nullable Consumer<String> onError) {
        executor.execute(() -> {
            try {
                SaleApproval.post(app,db,() -> {
                    InvoiceHeader header = invoiceDao.getInvoiceHeaderByIdSync(invoiceId);
                    if (header == null) {
                        throw new IllegalStateException(app.getString(R.string.err_invoice_not_found));
                    }
                    List<InvoiceDetailItem> items = invoiceDao.getInvoiceDetailsSync(invoiceId);
                    if (InvoiceType.PURCHASE.name().equals(header.type)) {
                        accountingEngine.postPurchaseInvoiceMultiSync(header, items, legs, note, getCurrentUserName(), returnChangeInCash);
                    } else {
                        accountingEngine.postSalesInvoiceMultiSync(header, items, legs, note, getCurrentUserName(), returnChangeInCash);
                    }
                });
                if (onSuccess != null) onSuccess.run();
            } catch (Exception e) {
                e.printStackTrace();
                if (onError != null) onError.accept(e.getMessage() != null ? e.getMessage() : "Error");
            }
        });
    }
}
