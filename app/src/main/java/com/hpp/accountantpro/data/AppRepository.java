package com.hpp.accountantpro.data;

import com.hpp.accountantpro.R;
import android.app.Application;
import androidx.lifecycle.LiveData;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.*;
import com.hpp.accountantpro.data.entities.*;
import com.hpp.accountantpro.data.enums.AccountNature;
import com.hpp.accountantpro.data.enums.AccountType;
import com.hpp.accountantpro.data.enums.InvoiceStatus;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.utils.AccountConstants;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import com.hpp.accountantpro.data.dao.*; // استيراد كل الـ DAOs
import com.hpp.accountantpro.data.entities.*; // استيراد كل الكيانات
import com.hpp.accountantpro.data.models.ProductWithStock;
public class AppRepository {

    /*
     */
    private final Application app;
    private final AppDatabase db;
    private final InvoiceDao invoiceDao;
    private final StockDao stockDao;
    private final VoucherDao voucherDao;
    private final ProductDao productDao;
    private final AccountDao accountDao;
    private final BoxDao boxDao;
    private  final CurrencyDao currencyDao;
    private final StoreDao storeDao;
    private final UserDao userDao;
    private final PartnerDao partnerDao;
    private final ExecutorService executor;
    private final LiveData<List<Account>> allAccounts;
    private final LiveData<List<InvoiceHeader>> draftInvoices;
    public AppRepository(Application app) {
//        this.boxDao = boxDao;
//        this.currencyDao = currencyDao;
         this.app = app;
        db = AppDatabase.getDatabase(app);
        invoiceDao = db.invoiceDao();
        stockDao = db.stockDao();
        voucherDao = db.voucherDao();
        productDao = db.productDao();
        accountDao = db.accountDao();
        userDao = db.userDao();
        partnerDao = db.partnerDao();
        executor = Executors.newFixedThreadPool(4);
        currencyDao = db.currencyDao();
        boxDao = db.boxDao();
        storeDao = db.storeDao();

        // تهيئة البيانات المراقبة
        allAccounts = accountDao.getAllAccounts();
        draftInvoices = invoiceDao.getDraftInvoices();
    }

    // --- Invoices ---
    public LiveData<List<Currency>> getAllCurrencies() { return currencyDao.getAllCurrencies(); }
    public LiveData<List<Box>> getAllBoxes() { return boxDao.getAllBoxes(); }

    public LiveData<List<InvoiceDetailItem>> getInvoiceDetails(String invoiceId) {
        return invoiceDao.getInvoiceDetails(invoiceId); // لاحظ: invoiceId أصبح String
    }

    public void getInvoiceDetails(String invoiceId, java.util.function.Consumer<java.util.List<com.hpp.accountantpro.data.relations.InvoiceDetailItem>> callback) {
        executor.execute(() -> {
            java.util.List<com.hpp.accountantpro.data.relations.InvoiceDetailItem> details = 
                invoiceDao.getInvoiceDetailsSync(invoiceId);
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

    // --- Inventory ---


    // --- Users & Auth ---
    public LiveData<User> login(String username, String passwordHash) {
        return userDao.login(username, passwordHash);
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
            invoiceDao.updateInvoiceTotal(invoiceId); // إعادة حساب الإجمالي
        });
    }

    // ترحيل الفاتورة (تحويلها من DRAFT لـ POSTED)
    public void postInvoice(InvoiceHeader header) {
        executor.execute(() -> {
            header.status = "POSTED";
            invoiceDao.updateHeader(header);
            // هنا يمكن إضافة منطق خصم الكميات من المخزون وتوليد قيد محاسبي
        });
    }


    public LiveData<List<Product>> getAllProducts() {
        return productDao.getAllProducts();
    }
    public LiveData<List<Account>> getAllAccounts() {
        return accountDao.getAllAccounts();
    }
    public String getMaxCodeInParent(String id) {
        return accountDao.getMaxCodeInParent(id);
    }


//    public void insertAccount(Account account) {
//        executor.execute(() -> accountDao.insert(account));
//    }

    public void updateAccountBalance(String accountId, double amount) {
        executor.execute(() -> accountDao.updateAccountBalance(accountId, amount));
    }
    // 1. جلب الفواتير المفتوحة (لعمل التابات)
    public LiveData<List<InvoiceHeader>> getDraftInvoices() {
        return draftInvoices;
    }







    // ==========================================
    // قسم المخزون (Inventory)
    // ==========================================

    // التحقق من توفر الكمية (هذه الدالة blocking يجب استدعاؤها بحذر داخل Thread)
    public double checkStockQuantity(String productId, String storeId) {
        // تنبيه: في الـ ViewModel سنقوم بتشغيل هذه الدالة داخل Thread
//        return stockDao.getQuantity(productId, storeId);
        return stockDao.getQuantity(productId);
    }
    public LiveData<List<Store>> getAllStores() {
        return storeDao.getAllStores();
    }

    public void updateInvoiceHeader(InvoiceHeader header) {
        executor.execute(() -> invoiceDao.updateHeader(header));
    }
    public LiveData<List<Partner>> getAllPartners() {
        return partnerDao.getAllPartners();
    }

    // هذه الدالة تم تصحيحها لتجلب SUPPLIER أو BOTH
    public LiveData<List<Partner>> getAllSuppliers() {
        return partnerDao.getAllSuppliers();
    }
    public void insertPartner(Partner partner) {
        executor.execute(() -> partnerDao.insert(partner));
    }

    public LiveData<Partner> getPartnerById(String partnerId) {
        return partnerDao.getPartnerById(partnerId);
    }

    // ==========================================
    // واجهات مساعدة (Interfaces)
    // ==========================================
    public interface OnInsertListener {
        void onInsert(long id);
    }
    public void createCustomerWithAccount(String name, String phone) {
        executor.execute(() -> {
            db.runInTransaction(() -> {
                // 1. البحث عن الحساب الرئيسي للعملاء (كوده 1103)
                // نفترض أن 1103 هو كود "العملاء" في الدليل
                Account rootCustomers = accountDao.getAccountByCodeSync("1103");

                if (rootCustomers == null) return; // فشل (يجب أن يكون الدليل مزروعاً)

                // 2. توليد كود جديد (مثلاً 1103001)
                String maxCode = accountDao.getMaxCodeInParent(rootCustomers.id);
                String nextCode;
                if (maxCode == null) {
                    nextCode = rootCustomers.code + "001";
                } else {
                    long current = Long.parseLong(maxCode);
                    nextCode = String.valueOf(current + 1);
                }

                // 3. إنشاء الحساب
                Account newAccount = new Account();
                newAccount.name = name;
                newAccount.code = nextCode;
                newAccount.parentId = rootCustomers.id;
                newAccount.type = AccountType.ASSET.name();
                newAccount.nature = AccountNature.DEBIT.name();
                newAccount.level = rootCustomers.level + 1;
                newAccount.isLeaf = true;
                newAccount.isActive = true;
                newAccount.currentBalance = 0.0;

                // الحفظ والحصول على الـ ID (يتم توليد UUID في الكونستركتور، لذا نحفظه)
                accountDao.insert(newAccount);

                // 4. إنشاء الشريك وربطه بالحساب
                Partner partner = new Partner();
                partner.name = name;
                partner.phone = phone;
                partner.type = "CUSTOMER";
                partner.accountId = newAccount.id; // الربط هنا!

                partnerDao.insert(partner);
            });
        });
    }

    // دالة إنشاء حساب عادي (من دليل الحسابات)
    public void insertAccount(Account account) {
        executor.execute(() -> {
            db.runInTransaction(() -> {
                accountDao.insert(account);

                // فحص: هل الحساب الجديد يندرج تحت "العملاء" (1103) أو "الموردين" (2101)؟
                // نحتاج لجلب الأب للتأكد
                Account parent = accountDao.getAccountByIdSync(account.parentId);
                if (parent != null) {
                    if ("1103".equals(parent.code)) {
                        // هذا عميل جديد -> ننشئ له Partner
                        Partner p = new Partner();
                        p.name = account.name;
                        p.type = "CUSTOMER";
                        p.accountId = account.id;
                        partnerDao.insert(p);
                    } else if ("2101".equals(parent.code)) {
                        // هذا مورد جديد -> ننشئ له Partner
                        Partner p = new Partner();
                        p.name = account.name;
                        p.type = "SUPPLIER";
                        p.accountId = account.id;
                        partnerDao.insert(p);
                    }
                }
            });
        });
    }
    public void createPartnerWithAccount(String name, String phone, String type) {
        executor.execute(() -> {
            db.runInTransaction(() -> {
                // 1. تحديد الحساب الأب بناءً على النوع
                String parentCode = "CUSTOMER".equals(type) ? "1103" : "2101"; // 1103 عملاء، 2101 موردين
                Account parentAccount = accountDao.getAccountByCodeSync(parentCode);

                if (parentAccount != null) {
                    // 2. توليد كود جديد
                    String maxCode = accountDao.getMaxCodeInParent(parentAccount.id);
                    String nextCode = (maxCode == null) ? parentAccount.code + "001" : String.valueOf(Long.parseLong(maxCode) + 1);

                    // 3. إنشاء الحساب
                    Account newAccount = new Account();
                    newAccount.name = name;
                    newAccount.code = nextCode;
                    newAccount.parentId = parentAccount.id;
                    newAccount.type = parentAccount.type;
                    newAccount.nature = parentAccount.nature;
                    newAccount.level = parentAccount.level + 1;
                    newAccount.isLeaf = true;
                    newAccount.isActive = true;
                    accountDao.insert(newAccount); // سيتم توليد UUID هنا

                    // 4. إنشاء الشريك وربطه بالحساب
                    Partner partner = new Partner();
                    partner.name = name;
                    partner.phone = phone;
                    partner.type = type;
                    partner.accountId = newAccount.id; // الربط الحاسم
                    partnerDao.insert(partner);
                } else {
                    // في حال عدم وجود شجرة حسابات، ننشئ الشريك بدون حساب (أقل ضرراً من الانهيار)
                    Partner partner = new Partner();
                    partner.name = name;
                    partner.phone = phone;
                    partner.type = type;
                    partnerDao.insert(partner);
                }
            });
        });
    }
    public void processInvoicePayment(String invoiceId, String boxId, double foreignAmount, double exchangeRate, String currencySymbol, String note) {
        executor.execute(() -> {
            db.runInTransaction(() -> {
                // 1. حساب المعادل المحلي
                double localEquivalent = foreignAmount * exchangeRate;

                // 2. تحديث الفاتورة (بالمحلي)
                InvoiceHeader header = invoiceDao.getInvoiceHeaderByIdSync(invoiceId);
                if (header != null) {
                    header.paidAmount += localEquivalent;
                    header.remainingAmount = header.netAmount - header.paidAmount;

                    // إذا تم سداد كامل المبلغ، نغير الحالة
                    if (header.remainingAmount <= 0.1) {
                        header.status = "POSTED";
                    }
                    invoiceDao.updateHeader(header);
                }

                // 3. تحديث الصندوق (بالعملة الأجنبية/المستلمة فعلياً)
                // ملاحظة: يجب أن يدعم جدول Box العملة، أو نقوم بالتحويل إذا كان الصندوق محلياً
                // سنفترض هنا أن الصندوق يقبل العملة المحددة أو يتم التحويل داخلياً
                boxDao.updateBoxBalance(boxId, foreignAmount);

                // 4. تحديث حساب العميل (إذا كان آجلاً أو عميل مسجل)
                if (header != null && header.partnerId != null) {
                    Partner partner = partnerDao.getPartnerByIdSync(header.partnerId);
                    if (partner != null) {
                        // العميل ينقص دينه (دائن) بالمبلغ المحلي
                        partner.currentBalance -= localEquivalent;
                        partnerDao.update(partner);
                    }
                }

                // 5. إنشاء سند قبض (Voucher) للتوثيق في كشف الحساب
                Voucher voucher = new Voucher();
                voucher.date = System.currentTimeMillis();
                voucher.type = "RECEIPT"; // سند قبض
                voucher.amount = localEquivalent; // المبلغ في النظام (المحلي)
                voucher.currencyAmount = foreignAmount; // المبلغ الأصلي (للمرجعية)
                voucher.currencySymbol = currencySymbol;
                voucher.exchangeRate = exchangeRate;
                voucher.description = app.getString(R.string.voucher_desc_invoice_payment, (header != null ? header.invoiceNumber : ""), note);
                voucher.partnerId = (header != null) ? header.partnerId : null;
                voucher.boxId = boxId;
                voucher.invoiceId = invoiceId;

                voucherDao.insert(voucher);
            });
        });
    }
    public void addPaymentToBox(String boxId, double amount, String desc) {
        executor.execute(() -> {
            db.runInTransaction(() -> {
                boxDao.updateBoxBalance(boxId, amount);
                // يمكن إضافة voucher هنا أيضاً لتوثيق الدفعة البسيطة
            });
        });
    }
      public LiveData<List<Box>> getBoxesByCurrency(String currencyId) { return boxDao.getBoxesByCurrency(currencyId); } // تحتاج إضافة في BoxDao
    public InvoiceDetail getInvoiceDetailByProductSync(String invoiceId, String productId) {
        return invoiceDao.getDetailByProductSync(invoiceId, productId);
    }

    // تحديث تفصيل كامل (لزيادة الكمية)
    public void updateInvoiceDetail(InvoiceDetail detail) {
        executor.execute(() -> {
            invoiceDao.updateDetail(detail);
            invoiceDao.updateInvoiceTotal(detail.invoiceId);
        });
    }

    // تحديث الكمية فقط (للأزرار السريعة)
    public void updateDetailQuantity(String detailId, double newQty) {
        executor.execute(() -> {
            // نحتاج أولاً لجلب السعر لحساب الإجمالي الجديد
            // (اختصاراً: سنفترض وجود استعلام مباشر أو نجلب الكائن)
            InvoiceDetail d = invoiceDao.getDetailByIdSync(detailId);
            if(d != null) {
                d.quantity = newQty;
                d.total = d.quantity * d.price;
                invoiceDao.updateDetail(d);
                invoiceDao.updateInvoiceTotal(d.invoiceId);
            }
        });
    }
    public LiveData<List<ProductWithStock>> searchProductsWithStock(String query) {
        return productDao.searchProductsWithStock(query);
    }

    // ==========================================
    // دوال متزامنة (Sync) للـ Enhanced POS UI
    // ==========================================

    // جلب جميع المنتجات بشكل متزامن
    public List<Product> getAllProductsSync() {
        return productDao.getAllProductsSync();
    }

    // جلب المنتجات حسب الفئة
    public List<Product> getProductsByCategorySync(String categoryId) {
        return productDao.getProductsByCategorySync(categoryId);
    }

    // البحث عن المنتجات بشكل متزامن
    public List<Product> searchProductsSync(String query) {
        return productDao.searchProductsSync(query);
    }

    // البحث عن المنتجات حسب الفئة
    public List<Product> searchProductsByCategorySync(String query, String categoryId) {
        return productDao.searchProductsByCategorySync(query, categoryId);
    }

    public void processInvoicePosting(InvoiceHeader header, List<InvoiceDetailItem> items,
                                      boolean isCash, double paidAmountLocal,
                                      String boxId, double foreignAmount,
                                      double exchangeRate, String currencySymbol, String note) {
        executor.execute(() -> {
            db.runInTransaction(() -> {
                // 1. تحديث حالة الفاتورة وأرقامها
                header.status = InvoiceStatus.POSTED.name();
                header.paidAmount = paidAmountLocal;
                header.remainingAmount = header.netAmount - paidAmountLocal;
                invoiceDao.updateHeader(header);

                // 2. خصم المخزون (تحديث أرصدة الأصناف)
                for (InvoiceDetailItem item : items) {
                    // نقص الكمية من المخزن المحدد في السطر
//                    stockDao.decreaseStock(item.productId, item.storeId, item.quantity);
                    stockDao.decreaseStock(item.productId, item.quantity);
                }

                // 3. التعامل المالي (إذا وجد مبلغ مدفوع)
                if (paidAmountLocal > 0) {
                    // أ. إنشاء سند قبض (Voucher)
                    Voucher voucher = new Voucher();
                    voucher.date = System.currentTimeMillis();
                    voucher.type = "RECEIPT"; // سند قبض
                    voucher.amount = paidAmountLocal; // بالمحلي (للميزانية)
                    voucher.currencyAmount = foreignAmount; // بالأجنبي (للصندوق)
                    voucher.currencySymbol = currencySymbol;
                    voucher.exchangeRate = exchangeRate;
                    voucher.boxId = boxId;
                    voucher.partnerId = header.partnerId;
                    voucher.invoiceId = header.id;
                    voucher.description = app.getString(R.string.voucher_desc_sales_payment, header.invoiceNumber) + (note.isEmpty() ? "" : " - " + note);
                    voucherDao.insert(voucher);

                    // ب. تحديث رصيد الصندوق (بالمبلغ الفعلي المستلم - الأجنبي)
                    if (boxId != null) {
                        boxDao.updateBoxBalance(boxId, foreignAmount);
                    }

                    // ج. تحديث رصيد العميل (بالمبلغ المحلي)
                    if (header.partnerId != null) {
                        // العميل سدد، يعني دينه نقص (Credit Logic)
                        partnerDao.decreaseBalance(header.partnerId, paidAmountLocal); // دالة جديدة في Dao
                        // وأيضاً نزيد دينه بقيمة الفاتورة كاملة (صافي الفاتورة)
                        partnerDao.increaseBalance(header.partnerId, header.netAmount);
                    }
                } else {
                    // فاتورة آجلة بالكامل (بدون دفعة أولى)
                    if (header.partnerId != null) {
                        partnerDao.increaseBalance(header.partnerId, header.netAmount);
                    }
                }
            });
        });
    }
    // --- Invoices Methods (الدوال المفقودة) ---
    public InvoiceHeader getInvoiceHeaderByIdSync(String id) {
        return invoiceDao.getInvoiceHeaderByIdSync(id);
    }

    public List<InvoiceDetailItem> getInvoiceDetailsSync(String id) {
        return invoiceDao.getInvoiceDetailsSync(id);
    }

    public double calculateInvoiceTotalSync(String invoiceId) {
        return invoiceDao.calculateTotalSync(invoiceId);
    }


    public void updatePartner(Partner partner) {
        if (partner == null) return;
        executor.execute(() -> partnerDao.update(partner));
    }

    public void createPartnerWithAccount(Partner partner) {
        if (partner == null) return;
        executor.execute(() -> {
            db.runInTransaction(() -> {
                String parentCode = "SUPPLIER".equals(partner.type)
                        ? AccountConstants.CODE_SUPPLIERS
                        : AccountConstants.CODE_CUSTOMERS;
                Account parentAccount = accountDao.getAccountByCodeSync(parentCode);
                if (parentAccount != null) {
                    String maxCode = accountDao.getMaxCodeInParent(parentAccount.id);
                    String nextCode = (maxCode == null)
                            ? parentAccount.code + "001"
                            : String.valueOf(Long.parseLong(maxCode) + 1);
                    Account newAccount = new Account();
                    newAccount.name = partner.name;
                    newAccount.code = nextCode;
                    newAccount.parentId = parentAccount.id;
                    newAccount.type = parentAccount.type;
                    newAccount.nature = parentAccount.nature;
                    newAccount.level = parentAccount.level + 1;
                    newAccount.isLeaf = true;
                    newAccount.isActive = true;
                    accountDao.insert(newAccount);
                    partner.accountId = newAccount.id;
                }
                partnerDao.insert(partner);
            });
        });
    }

    public void createVoucher(Voucher voucher) {
        if (voucher == null) return;
        executor.execute(() -> {
            db.runInTransaction(() -> {
                voucherDao.insert(voucher);

                double boxFactor = "RECEIPT".equals(voucher.type) ? 1.0 : -1.0;
                double otherSideFactor = -boxFactor;

                if (voucher.boxId != null && !voucher.boxId.isEmpty()) {
                    boxDao.updateBoxBalance(voucher.boxId, voucher.amount * boxFactor);
                    String boxAccountId = boxDao.getAccountIdByBoxId(voucher.boxId);
                    if (boxAccountId != null && !boxAccountId.isEmpty()) {
                        accountDao.updateAccountBalance(boxAccountId, voucher.amount * boxFactor);
                    }
                }

                if (voucher.partnerId != null && !voucher.partnerId.isEmpty()) {
                    if (otherSideFactor < 0) {
                        partnerDao.decreaseBalance(voucher.partnerId, voucher.amount);
                    } else {
                        partnerDao.increaseBalance(voucher.partnerId, voucher.amount);
                    }
                    String partnerAccountId = partnerDao.getAccountId(voucher.partnerId);
                    if (partnerAccountId != null && !partnerAccountId.isEmpty()) {
                        accountDao.updateAccountBalance(partnerAccountId, voucher.amount * otherSideFactor);
                    }
                } else if (voucher.accountId != null && !voucher.accountId.isEmpty()) {
                    accountDao.updateAccountBalance(voucher.accountId, voucher.amount * otherSideFactor);
                }
            });
        });
    }
}
