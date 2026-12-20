package com.hpp.accountantpro.data;

import android.app.Application;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.accounting.AccountingEngine;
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
        return (boxes != null && !boxes.isEmpty()) ? boxes.get(0).id : null;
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
        executor.execute(() -> {
            invoiceDao.insertDetail(detail);
            invoiceDao.updateInvoiceTotal(detail.invoiceId);
        });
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
        executor.execute(() -> {
            invoiceDao.deleteDetailById(detailId);
            invoiceDao.updateInvoiceTotal(invoiceId);
        });
    }

    public void updateInvoiceHeader(InvoiceHeader header) {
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
        executor.execute(() -> {
            invoiceDao.updateDetail(detail);
            invoiceDao.updateInvoiceTotal(detail.invoiceId);
        });
    }

    public void updateDetailQuantity(String detailId, double newQty) {
        executor.execute(() -> {
            InvoiceDetail d = invoiceDao.getDetailByIdSync(detailId);
            if (d != null) {
                d.quantity = newQty;
                d.total = d.quantity * d.price;
                invoiceDao.updateDetail(d);
                invoiceDao.updateInvoiceTotal(d.invoiceId);
            }
        });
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
        if (header == null) return;
        executor.execute(() -> {
            try {
                db.runInTransaction(() -> {
                    List<InvoiceDetailItem> items = invoiceDao.getInvoiceDetailsSync(header.id);
                    if (InvoiceType.PURCHASE.name().equals(header.type)) {
                        accountingEngine.postPurchaseInvoiceSync(
                                header, items, header.paidAmount, header.boxId,
                                header.receivedAmount, header.exchangeRate, null, header.notes, getCurrentUserName());
                    } else {
                        accountingEngine.postSalesInvoiceSync(
                                header, items, header.paidAmount, header.boxId,
                                header.receivedAmount, header.exchangeRate, null, header.notes, getCurrentUserName());
                    }
                });
            } catch (Exception e) {
                e.printStackTrace();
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
                db.runInTransaction(() -> accountingEngine.postSalesInvoiceSync(
                        header, items, paidAmountLocal, boxId, foreignAmount,
                        exchangeRate, currencySymbol, note, getCurrentUserName()));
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
        executor.execute(() -> {
            try {
                db.runInTransaction(() -> {
                    double rate = exchangeRate > 0 ? exchangeRate : 1.0;
                    double localEquivalent = Math.round(foreignAmount * rate * 100.0) / 100.0;

                    InvoiceHeader header = invoiceDao.getInvoiceHeaderByIdSync(invoiceId);
                    if (header != null) {
                        header.paidAmount = Math.round((header.paidAmount + localEquivalent) * 100.0) / 100.0;
                        double rem = Math.round((header.netAmount - header.paidAmount) * 100.0) / 100.0;
                        header.remainingAmount = (rem == 0.0) ? 0.0 : rem;
                        header.isSynced = false;
                        header.updatedAt = System.currentTimeMillis();
                        invoiceDao.updateHeader(header);
                    }

                    Voucher voucher = new Voucher();
                    voucher.date = System.currentTimeMillis();
                    voucher.type = (header != null && InvoiceType.PURCHASE.name().equals(header.type)) ? "PAYMENT" : "RECEIPT";
                    voucher.amount = localEquivalent;
                    voucher.currencyAmount = foreignAmount;
                    voucher.currencySymbol = currencySymbol;
                    voucher.exchangeRate = rate;
                    voucher.description = app.getString(R.string.voucher_desc_invoice_payment,
                            (header != null ? header.invoiceNumber : ""), note != null ? note : "");
                    voucher.partnerId = header != null ? header.partnerId : null;
                    voucher.boxId = boxId;
                    voucher.invoiceId = invoiceId;
                    voucher.userId = header != null ? header.userId : null;

                    accountingEngine.postVoucherSync(voucher, getCurrentUserName());
                });
            } catch (Exception e) {
                e.printStackTrace();
            }
        });
    }

    public void createVoucher(Voucher voucher) {
        createVoucher(voucher, null, null);
    }

    public void createVoucher(Voucher voucher, @Nullable Runnable onSuccess, @Nullable Consumer<String> onError) {
        if (voucher == null) return;
        executor.execute(() -> {
            try {
                db.runInTransaction(() -> accountingEngine.postVoucherSync(voucher, getCurrentUserName()));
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
                db.runInTransaction(() -> accountingEngine.reverseJournalEntrySync(entryId, userId, userName, reason));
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
        if (baseProduct != null) {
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
            partner.isSynced = false;
            partner.updatedAt = System.currentTimeMillis();
            partnerDao.update(partner);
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
                    if (account.code == null || account.code.trim().isEmpty()) {
                        throw new IllegalStateException(app.getString(R.string.err_name_and_code_required));
                    }
                    if (accountDao.getAccountByCodeSync(account.code.trim()) != null) {
                        throw new IllegalStateException(app.getString(R.string.err_account_code_exists, account.code.trim()));
                    }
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
        if (partner == null) return;
        executor.execute(() -> db.runInTransaction(() -> {
            String parentCode = "SUPPLIER".equals(partner.type)
                    ? AccountConstants.CODE_SUPPLIERS
                    : AccountConstants.CODE_CUSTOMERS;
            Account parentAccount = accountDao.getAccountByCodeSync(parentCode);
            if (parentAccount != null) {
                String maxCode = accountDao.getMaxCodeInParent(parentAccount.id);
                String nextCode;
                try {
                    nextCode = (maxCode == null)
                            ? parentAccount.code + "001"
                            : String.valueOf(Long.parseLong(maxCode) + 1);
                } catch (NumberFormatException nfe) {
                    nextCode = parentAccount.code + "0" + (System.currentTimeMillis() % 100); // P1-11
                }
                // P1-11: فحص التصادم النهائي في دليل الحسابات
                int __guard = 0;
                while (accountDao.getAccountByCodeSync(nextCode) != null && __guard < 50) {
                    nextCode = nextCode + "1";
                    __guard++;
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
            }
            partner.isSynced = false;
            partner.updatedAt = System.currentTimeMillis();
            partnerDao.insert(partner);
            com.hpp.accountantpro.sync.SyncManager.triggerSync(app);
        }));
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
                String maxCode = accountDao.getMaxCodeInParent(parentAccount.id);
                String nextCode;
                if (maxCode == null) {
                    nextCode = parentAccount.code + "001";
                } else {
                    try {
                        nextCode = String.valueOf(Long.parseLong(maxCode) + 1L);
                    } catch (NumberFormatException e) {
                        nextCode = parentAccount.code + String.valueOf(now % 1000);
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
                    if (acc != null && !acc.isSystem && employee.fullName != null && !employee.fullName.equals(acc.name)) {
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
                db.runInTransaction(() -> {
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
