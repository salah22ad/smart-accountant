package com.hpp.accountantpro.ui.sales;

import com.hpp.accountantpro.R;
import android.app.Application;
import android.content.SharedPreferences;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.dao.BoxDao;
import com.hpp.accountantpro.data.entities.*;
import com.hpp.accountantpro.data.enums.InvoiceStatus;
import com.hpp.accountantpro.data.enums.InvoiceType;
import com.hpp.accountantpro.data.models.ProductWithStock;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.UIHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SalesViewModel extends AndroidViewModel {

    private final AppRepository repository;
    public final User currentUser;
    private final MutableLiveData<FilterParams> filterParams = new MutableLiveData<>();
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    public final MutableLiveData<String> toastMessage = new MutableLiveData<>();
    public LiveData<String> getToastMessage() { return toastMessage; }

    private final PrefsManager prefs;
    // --- إدارة التبويبات (Multi-Tabs) ---
    private final MutableLiveData<List<InvoiceHeader>> openInvoicesList = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<String> activeInvoiceId = new MutableLiveData<>();
    private final MutableLiveData<String> eventMessage = new MutableLiveData<>(); // SUCCESS, ERROR, STOCK_LOW

    // --- دعم واجهة نقطة البيع المحسنة (Enhanced POS UI) ---
    // LiveData for Product Grid
    private final MutableLiveData<List<Product>> filteredProducts = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<String> productSearchQuery = new MutableLiveData<>("");
    private final MutableLiveData<String> selectedCategoryId = new MutableLiveData<>(null);

    // LiveData for Cart
    private final MutableLiveData<List<InvoiceDetailItem>> cartItems = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Double> cartTotal = new MutableLiveData<>(0.0);
    private final MutableLiveData<Integer> cartItemCount = new MutableLiveData<>(0);

    // LiveData for UI States
    private final MutableLiveData<Boolean> isLoading = new MutableLiveData<>(false);
    private final MutableLiveData<Boolean> isEmptyCart = new MutableLiveData<>(true);

    // بيانات الفاتورة النشطة
    private LiveData<InvoiceHeader> activeHeader;
    private LiveData<List<InvoiceDetailItem>> activeDetails;
    private final BoxDao boxDao;
//    private final LiveData<InvoiceHeader> activeInvoiceHeader;
//    private final LiveData<List<InvoiceDetailItem>> activeInvoiceDetails;
    private final LiveData<List<InvoiceHeader>> invoiceList;
    public LiveData<String> getActiveInvoiceId() { return activeInvoiceId; }
    public LiveData<List<InvoiceHeader>> getInvoiceList() { return invoiceList; }

    // --- Getters for Enhanced UI ---
    public LiveData<List<Product>> getFilteredProducts() { return filteredProducts; }
    public LiveData<String> getProductSearchQuery() { return productSearchQuery; }
    public LiveData<String> getSelectedCategoryId() { return selectedCategoryId; }
    public LiveData<List<InvoiceDetailItem>> getCartItems() { return cartItems; }
    public LiveData<Double> getCartTotal() { return cartTotal; }
    public LiveData<Integer> getCartItemCount() { return cartItemCount; }
    public LiveData<Boolean> getIsLoading() { return isLoading; }
    public LiveData<Boolean> getIsEmptyCart() { return isEmptyCart; }

    public SalesViewModel(@NonNull Application application) {
        super(application);
        repository = new AppRepository(application);
        currentUser = SessionManager.getInstance(application).getCurrentUser();

        prefs = new PrefsManager(application);
        boxDao = AppDatabase.getDatabase(application).boxDao();
        // 1. إعداد الفلترة (مبدئياً نعرض المسودات)
        filterParams.setValue(new FilterParams(true, null, 0, 0));

        invoiceList = Transformations.switchMap(filterParams, params -> {
            if (params.showDraftsOnly) {
                return repository.getDraftInvoicesByType(InvoiceType.SALES.name());
            } else {
                return repository.getFilteredInvoices(params.partnerId, params.fromDate, params.toDate);
            }
        });
//
//        // 2. تفاصيل الفاتورة النشطة
//        activeInvoiceDetails = Transformations.switchMap(activeInvoiceId, id -> {
//            if (id == null) return new MutableLiveData<>();
//            return repository.getInvoiceDetails(id);
//        });
//
//        // 3. رأس الفاتورة النشطة (للإجماليات)
//        activeInvoiceHeader = Transformations.switchMap(activeInvoiceId, id -> {
//            if (id == null) return new MutableLiveData<>();
//            return repository.getInvoiceHeaderById(id);
//        });
        // عند البدء، نجلب الفواتير المفتوحة (المسودات)
        loadOpenInvoices();
    }
    public LiveData<List<Product>> getAllProducts() {
        return repository.getAllProducts(); // تأكد أن هذه الدالة موجودة في AppRepository وتستدعي productDao.getAllProducts()
    }
    private void loadOpenInvoices() {
        repository.getDraftInvoicesByType(InvoiceType.SALES.name()).observeForever(invoices -> {
            if (invoices == null || invoices.isEmpty()) {
                createNewInvoiceTab(); // إذا لا يوجد، نفتح واحدة جديدة تلقائياً
            } else {
                openInvoicesList.setValue(invoices);
                if (activeInvoiceId.getValue() == null) {
                    activeInvoiceId.setValue(invoices.get(0).id); // تفعيل الأولى
                }
            }
        });
    }

    public void createNewInvoiceTab() {
        InvoiceHeader header = new InvoiceHeader();
        header.type = InvoiceType.SALES.name();
        header.status = InvoiceStatus.DRAFT.name();
        header.invoiceNumber = String.format(java.util.Locale.US, "DRAFT-%04d", System.currentTimeMillis() % 10000);
        header.date = System.currentTimeMillis();
        header.userId = currentUser.id;

        repository.insertInvoiceHeader(header, () -> {
            // بعد الإنشاء، LiveData ستتحدث تلقائياً وتضيف الفاتورة للقائمة
            activeInvoiceId.postValue(header.id);
        });
    }

    public void setActiveInvoice(String invoiceId) {
        this.activeInvoiceId.setValue(invoiceId);
    }

    // دوال المراقبة للـ Fragment
    public LiveData<InvoiceHeader> getActiveInvoiceHeader() {
        if (activeHeader == null || !activeInvoiceId.getValue().equals(lastLoadedId)) {
            activeHeader = repository.getInvoiceHeaderById(activeInvoiceId.getValue());
            lastLoadedId = activeInvoiceId.getValue();
        }
        return activeHeader;
    }
    private String lastLoadedId = "";

    public LiveData<List<InvoiceDetailItem>> getActiveInvoiceDetails() {
        return repository.getInvoiceDetails(activeInvoiceId.getValue());
    }

    // --- تنفيذ الدفع (السند) ---
    public void processPayment(String boxId, double foreignAmount, double rate, String symbol, String note) {
        String invId = activeInvoiceId.getValue();
        if (invId != null) {
            repository.processInvoicePayment(invId, boxId, foreignAmount, rate, symbol, note);
        }
    }
    public void clearFilters() {
        filterParams.setValue(new FilterParams(true, null, 0, 0));
    }

    // --- دوال مساعدة ---
    public LiveData<List<Currency>> getAllCurrencies() { return repository.getAllCurrencies(); }
    public LiveData<List<Box>> getBoxes() { return repository.getAllBoxes(); }
    public LiveData<List<Partner>> getAllPartners() { return repository.getAllPartners(); }
    public LiveData<String> getEventMessage() { return eventMessage; }
    public void quickAddPartner(String name, String phone) {
        repository.createPartnerWithAccount(name, phone, "CUSTOMER");
    }
    public void setDateFilter(long from, long to) {
        FilterParams current = filterParams.getValue();
        if (current != null) {
            current.showDraftsOnly = false;
            current.fromDate = from;
            current.toDate = to;
            filterParams.setValue(current);
        }
    }

    public void setCustomerFilter(String partnerId) {
        FilterParams current = filterParams.getValue();
        if (current != null) {
            current.showDraftsOnly = false;
            current.partnerId = partnerId;
            // إذا لم يتم تحديد تاريخ، نضع تاريخ واسع
            if (current.fromDate == 0) {
                current.fromDate = System.currentTimeMillis() - 31536000000L; // سنة للوراء
                current.toDate = System.currentTimeMillis();
            }
            filterParams.setValue(current);
        }
    }

    public void addProductToInvoice(Product product, double quantity) {
        String invoiceId = activeInvoiceId.getValue();
        if (invoiceId == null) {
            toastMessage.setValue(getApplication().getString(R.string.err_open_invoice_first));
            return;
        }

        executor.execute(() -> {
            boolean allowNegative = prefs.getBoolean(PrefsManager.KEY_ALLOW_NEGATIVE_STOCK, false);
            double currentStock = repository.checkStockQuantity(product.id, product.defaultStoreId);

            if (!allowNegative && (currentStock - quantity < 0)) {
                toastMessage.postValue(getApplication().getString(R.string.err_insufficient_stock_balance, String.valueOf(currentStock)));
                return;
            }

            InvoiceDetail detail = new InvoiceDetail();
            detail.invoiceId = invoiceId;
            detail.productId = product.id;
            detail.storeId = product.defaultStoreId; // المخزن الافتراضي للصنف
            detail.quantity = quantity;
            detail.price = product.sellPriceRetail;
            detail.costPrice = product.costPrice;
            detail.total = quantity * detail.price;
            detail.unitName = product.unitName;

            repository.addInvoiceItem(detail);
            toastMessage.postValue(getApplication().getString(R.string.msg_item_added, product.name));
        });
    }
    public void addItem(Product product, double qtyToAdd) {
        String invId = activeInvoiceId.getValue();
        if (invId == null) return;

        executor.execute(() -> {
            // 1. فحص المخزون (Real-time check)
            double currentStock = repository.checkStockQuantity(product.id, product.defaultStoreId); // دالة في Repo

            // 2. هل الصنف موجود مسبقاً في الفاتورة؟ (Merge Logic)
            InvoiceDetail existingItem = repository.getInvoiceDetailByProductSync(invId, product.id); // دالة في Repo

            double newTotalQty = qtyToAdd;
            if (existingItem != null) {
                newTotalQty += existingItem.quantity;
            }

            // التحقق من تجاوز المخزون (إذا كان البيع بالسالب ممنوعاً)
            boolean allowNegative = prefs.getBoolean(PrefsManager.KEY_ALLOW_NEGATIVE_STOCK, false);
            if (!allowNegative && newTotalQty > currentStock) {
                eventMessage.postValue("STOCK_ERROR"); // لإصدار صوت خطأ
                return;
            }

            if (existingItem != null) {
                // تحديث الكمية (Merging)
                existingItem.quantity = newTotalQty;
                existingItem.total = existingItem.quantity * existingItem.price;
                repository.updateInvoiceDetail(existingItem);
            } else {
                // إضافة جديد
                InvoiceDetail detail = new InvoiceDetail();
                detail.invoiceId = invId;
                detail.productId = product.id;
                detail.storeId = resolveValidStoreIdSync(product.defaultStoreId);
                detail.quantity = qtyToAdd;
                detail.price = product.sellPriceRetail;
            detail.costPrice = product.costPrice;
                detail.total = qtyToAdd * detail.price;
                detail.unitName = product.unitName;
                repository.addInvoiceItem(detail);
            }

            eventMessage.postValue("BEEP"); // صوت نجاح
        });
    }

    // --- تعديل الكمية (+/-) ---
    public void updateItemQuantity(InvoiceDetailItem item, double change) {
        executor.execute(() -> {
            // فحص المخزون قبل الزيادة
            if (change > 0) {
                double stock = repository.checkStockQuantity(item.productId, resolveValidStoreIdSync(item.storeId));
                boolean allowNeg = prefs.getBoolean(PrefsManager.KEY_ALLOW_NEGATIVE_STOCK, false);
                if (!allowNeg && (item.quantity + change) > stock) {
                    eventMessage.postValue("STOCK_ERROR");
                    return;
                }
            }

            double newQty = item.quantity + change;
            if (newQty <= 0) {
                // لا نحذف، فقط نمنع النقصان عن 1 (الحذف بالسحب)
                return;
            }

            // تحديث مباشر في DB
            repository.updateDetailQuantity(item.id, newQty);
            eventMessage.postValue("CLICK"); // صوت خفيف
        });
    }

    public void updateInvoiceCustomer1(String partnerId, String paymentType) {
        String invId = activeInvoiceId.getValue();
        if (invId == null) return;
        executor.execute(() -> {
            InvoiceHeader header = repository.getInvoiceHeaderByIdSync(invId);
            if (header != null) {
                header.partnerId = partnerId;
                header.paymentType = paymentType;
                repository.updateInvoiceHeader(header);
            }
        });
    }

    public LiveData<List<InvoiceHeader>> getOpenInvoicesList() { return openInvoicesList; }


    // تحديث دالة الترحيل لتستقبل المبلغ المدفوع
    public void postCurrentInvoice(double paidAmount) {
        String invoiceId = activeInvoiceId.getValue();
        if (invoiceId == null) return;

        executor.execute(() -> {
            InvoiceHeader header = repository.getInvoiceHeaderByIdSync(invoiceId);
            List<InvoiceDetailItem> items = repository.getInvoiceDetailsSync(invoiceId);
            if (header == null) return;

            String targetBoxId = header.boxId != null ? header.boxId : repository.getDefaultBoxIdSync();
            boolean isCash = "CASH".equals(header.paymentType) || header.partnerId == null;

            repository.processInvoicePosting(
                    header,
                    items,
                    isCash,
                    paidAmount,
                    targetBoxId,
                    paidAmount,
                    1.0,
                    null,
                    "",
                    () -> toastMessage.postValue(getApplication().getString(R.string.msg_invoice_posted)),
                    err -> toastMessage.postValue(getApplication().getString(R.string.err_generic, err))
            );
        });
    }

    public void confirmPosting(String boxId, double foreignAmount, double exchangeRate, String symbol, String note) {
        String invId = activeInvoiceId.getValue();
        if (invId == null) return;

        executor.execute(() -> {
            InvoiceHeader header = repository.getInvoiceHeaderByIdSync(invId);
            List<InvoiceDetailItem> items = repository.getInvoiceDetailsSync(invId);
            if (header == null) return;

            double rate = exchangeRate > 0 ? exchangeRate : 1.0;
            double localPaid = foreignAmount * rate;

            repository.processInvoicePosting(
                    header,
                    items,
                    true,
                    localPaid,
                    boxId,
                    foreignAmount,
                    rate,
                    symbol,
                    note,
                    () -> toastMessage.postValue(getApplication().getString(R.string.msg_invoice_posted_with_voucher)),
                    err -> toastMessage.postValue(getApplication().getString(R.string.err_generic, err))
            );
        });
    }

    public void updateInvoiceHeaderInfo(String partnerId, String paymentType) {
        String invoiceId = activeInvoiceId.getValue();
        if (invoiceId == null) return;

        executor.execute(() -> {
            InvoiceHeader header = repository.getInvoiceHeaderByIdSync(invoiceId);
            if (header != null) {
                header.partnerId = partnerId; // يمكن أن يكون null للعميل النقدي
                header.paymentType = paymentType;

                if ("CASH".equals(paymentType)) {
                    // هنا المشكلة: يجب التأكد أن الصندوق موجود
                    String targetBoxId = prefs.getString(PrefsManager.KEY_DEFAULT_BOX_ID);

                    // تحقق هل الصندوق موجود فعلاً؟
                    if (targetBoxId == null || targetBoxId.isEmpty() || boxDao.getBoxByIdSync(targetBoxId) == null) {
                        // جلب أي صندوق متاح
                        List<Box> boxes = boxDao.getAllBoxesSync();
                        if (!boxes.isEmpty()) {
                            targetBoxId = boxes.get(0).id;
                            prefs.setString(PrefsManager.KEY_DEFAULT_BOX_ID, targetBoxId); // حفظه للمستقبل
                        } else {
                            // إنشاء صندوق للطوارئ
                            Box newBox = new Box();
                            newBox.name = getApplication().getString(R.string.default_auto_box_name);
                            boxDao.insert(newBox);
                            targetBoxId = newBox.id;
                        }
                    }
                    header.boxId = targetBoxId;
                } else {
                    header.boxId = null; // الآجل لا يرتبط بصندوق
                }

                repository.updateInvoiceHeader(header);
            }
        });
    }
    public LiveData<List<ProductWithStock>> searchProducts(String query) {
        return repository.searchProductsWithStock(query);
    }
    public boolean canChangePrice() {
        return currentUser.canChangePrice || currentUser.isSuperAdmin;
    }
    // --- Getters --
    public void printInvoice(String invoiceId) {
        String targetId = invoiceId != null ? invoiceId : activeInvoiceId.getValue();
        if (targetId == null) return;
        executor.execute(() -> {
            InvoiceHeader header = repository.getInvoiceHeaderByIdSync(targetId);
            List<InvoiceDetailItem> details = repository.getInvoiceDetailsSync(targetId);
            if (header == null || details == null || details.isEmpty()) {
                toastMessage.postValue(getApplication().getString(R.string.msg_wait_or_empty_invoice));
                return;
            }
            com.hpp.accountantpro.utils.ThermalPrinterManager thermal =
                    new com.hpp.accountantpro.utils.ThermalPrinterManager(getApplication());
            if (thermal.isThermalConfigured()) {
                thermal.printInvoiceReceipt(header, details, currentUser,
                        new com.hpp.accountantpro.utils.ThermalPrinterManager.PrintCallback() {
                            @Override
                            public void onSuccess(String message) {
                                toastMessage.postValue(message);
                            }

                            @Override
                            public void onError(String error) {
                                toastMessage.postValue(error);
                            }
                        });
            } else {
                new com.hpp.accountantpro.utils.PdfReportManager(getApplication())
                        .printInvoice(header, details, currentUser);
            }
        });
    }
    public LiveData<InvoiceHeader> getInvoiceHeaderLive(String invoiceId) {
        return repository.getInvoiceHeaderById(invoiceId);
    }

    public LiveData<List<InvoiceDetailItem>> getInvoiceDetailsLive(String invoiceId) {
        return repository.getInvoiceDetails(invoiceId);
    }

    // --- تحديث العميل ---
    public void updateInvoiceCustomer(String partnerId, String paymentType) {
        // نستخدم الفاتورة النشطة حالياً للتعديل
        String currentInvId = activeInvoiceId.getValue();
        if (currentInvId == null) return;

        executor.execute(() -> {
            InvoiceHeader header = repository.getInvoiceHeaderByIdSync(currentInvId);
            if (header != null) {
                header.partnerId = partnerId;
                header.paymentType = paymentType;
                repository.updateInvoiceHeader(header);
            }
        });
    }

    // --- إضافة صنف ---
    public void addItem1(Product product, double qty) {
        String currentInvId = activeInvoiceId.getValue();
        if (currentInvId == null) return;

        executor.execute(() -> {
            // التحقق والدمج
            InvoiceDetail existing = repository.getInvoiceDetailByProductSync(currentInvId, product.id);
            if (existing != null) {
                existing.quantity += qty;
                existing.total = existing.quantity * existing.price;
                repository.updateInvoiceDetail(existing);
            } else {
                InvoiceDetail detail = new InvoiceDetail();
                detail.invoiceId = currentInvId;
                detail.productId = product.id;
                detail.storeId = resolveValidStoreIdSync(product.defaultStoreId);
                detail.quantity = qty;
                detail.price = product.sellPriceRetail;
            detail.costPrice = product.costPrice;
                detail.total = qty * detail.price;
                detail.unitName = product.unitName;
                repository.addInvoiceItem(detail);
            }
            eventMessage.postValue("BEEP");
        });
    }
 public LiveData<List<Currency>> getCurrencies() { return repository.getAllCurrencies(); }
    public LiveData<Partner> getPartnerById(String id) { return repository.getPartnerById(id); }
    public void deleteItem(InvoiceDetailItem item) { repository.deleteInvoiceDetail(item.id, item.invoiceId); }

    // ============================================================
    // ==== Enhanced POS UI Methods (الواجهة المحسنة لنقطة البيع) ====
    // ============================================================

    /**
     * البحث عن المنتجات وتحديث قائمة المنتجات المعروضة
     */
    public void searchProductsEnhanced(String query) {
        productSearchQuery.setValue(query);
        isLoading.setValue(true);

        executor.execute(() -> {
            try {
                List<Product> results;
                String categoryId = selectedCategoryId.getValue();

                if (query == null || query.trim().isEmpty()) {
                    if (categoryId == null || categoryId.isEmpty()) {
                        results = repository.getAllProductsSync();
                    } else {
                        results = repository.getProductsByCategorySync(categoryId);
                    }
                } else {
                    if (categoryId == null || categoryId.isEmpty()) {
                        results = repository.searchProductsSync(query);
                    } else {
                        results = repository.searchProductsByCategorySync(query, categoryId);
                    }
                }

                if (results == null) results = new ArrayList<>();
                filteredProducts.postValue(results);
            } catch (Exception e) {
                filteredProducts.postValue(new ArrayList<>());
                toastMessage.postValue(getApplication().getString(R.string.err_search_failed, e.getMessage()));
            } finally {
                isLoading.postValue(false);
            }
        });
    }

    /**
     * تصفية المنتجات حسب الفئة
     */
    public void filterByCategoryEnhanced(String categoryId) {
        selectedCategoryId.setValue(categoryId);
        searchProductsEnhanced(productSearchQuery.getValue());
    }

    /**
     * تحميل جميع المنتجات
     */
    public void loadAllProductsEnhanced() {
        selectedCategoryId.setValue(null);
        productSearchQuery.setValue("");
        searchProductsEnhanced("");
    }

    /**
     * إضافة منتج إلى السلة مع التحقق من المخزون
     */
    public void addToCartEnhanced(Product product, double quantity) {
        if (product == null || quantity <= 0) return;

        executor.execute(() -> {
            try {
                String invoiceId = ensureActiveInvoiceIdSync();
                AppDatabase db = AppDatabase.getDatabase(getApplication());
                String validStoreId = resolveValidStoreIdSync(product.defaultStoreId);

                boolean allowNegative = prefs.getBoolean(PrefsManager.KEY_ALLOW_NEGATIVE_STOCK, false);
                double currentStock = repository.checkStockQuantity(product.id, validStoreId);

                InvoiceDetail existingItem = db.invoiceDao().getDetailByProductSync(invoiceId, product.id);
                double newQty = (existingItem != null) ? (existingItem.quantity + quantity) : quantity;

                if (!allowNegative && !"SERVICE".equals(product.type) && newQty > currentStock) {
                    toastMessage.postValue(getApplication().getString(R.string.err_insufficient_stock_balance, String.valueOf(currentStock)));
                    eventMessage.postValue("STOCK_ERROR");
                    return;
                }

                if (existingItem != null) {
                    existingItem.quantity = newQty;
                    existingItem.price = product.sellPriceRetail;
                    existingItem.costPrice = product.costPrice;
                    existingItem.total = existingItem.quantity * existingItem.price;
                    db.invoiceDao().updateDetail(existingItem);
                } else {
                    InvoiceDetail detail = new InvoiceDetail();
                    detail.invoiceId = invoiceId;
                    detail.productId = product.id;
                    detail.storeId = validStoreId;
                    detail.quantity = quantity;
                    detail.price = product.sellPriceRetail;
                    detail.costPrice = product.costPrice;
                    detail.total = quantity * detail.price;
                    detail.unitName = product.unitName;
                    db.invoiceDao().insertDetail(detail);
                }
                db.invoiceDao().updateInvoiceTotal(invoiceId);

                // تحديث فوري للسلة على نفس الخيط بعد اكتمال الحفظ
                List<InvoiceDetailItem> details = db.invoiceDao().getInvoiceDetailsSync(invoiceId);
                if (details == null) details = new ArrayList<>();
                double total = 0;
                for (InvoiceDetailItem it : details) total += it.total;
                cartItems.postValue(details);
                cartTotal.postValue(total);
                cartItemCount.postValue(details.size());
                isEmptyCart.postValue(details.isEmpty());

                eventMessage.postValue("BEEP");
                toastMessage.postValue(getApplication().getString(R.string.msg_item_added, product.name));
            } catch (Exception e) {
                e.printStackTrace();
                toastMessage.postValue(getApplication().getString(R.string.err_generic, e.getMessage()));
            }
        });
    }

    /**
     * حذف عنصر من السلة
     */
    public void removeFromCartEnhanced(InvoiceDetailItem item) {
        String invoiceId = activeInvoiceId.getValue();
        if (invoiceId == null) return;

        executor.execute(() -> {
            repository.deleteInvoiceDetail(item.id, invoiceId);
            refreshCartEnhanced();
            eventMessage.postValue("CLICK");
            toastMessage.postValue(getApplication().getString(R.string.msg_item_removed_from_cart));
        });
    }

    /**
     * تحديث كمية عنصر في السلة
     */
    public void updateCartItemQuantityEnhanced(InvoiceDetailItem item, double newQuantity) {
        String invoiceId = activeInvoiceId.getValue();
        if (invoiceId == null) return;

        executor.execute(() -> {
            // Check stock for new quantity
            boolean allowNegative = prefs.getBoolean(PrefsManager.KEY_ALLOW_NEGATIVE_STOCK, false);
            if (!allowNegative && newQuantity > 0) {
                double currentStock = repository.checkStockQuantity(
                    item.productId,
                    resolveValidStoreIdSync(item.storeId)
                );
                if (newQuantity > currentStock) {
                    toastMessage.postValue(getApplication().getString(R.string.err_requested_qty_unavailable));
                    eventMessage.postValue("STOCK_ERROR");
                    return;
                }
            }

            if (newQuantity <= 0) {
                repository.deleteInvoiceDetail(item.id, invoiceId);
            } else {
                repository.updateDetailQuantity(item.id, newQuantity);
            }

            refreshCartEnhanced();
            eventMessage.postValue("CLICK");
        });
    }

    /**
     * زيادة كمية عنصر في السلة (+1)
     */
    public void incrementCartItemEnhanced(InvoiceDetailItem item) {
        updateCartItemQuantityEnhanced(item, item.quantity + 1);
    }

    /**
     * إنقاص كمية عنصر في السلة (-1)
     */
    public void decrementCartItemEnhanced(InvoiceDetailItem item) {
        updateCartItemQuantityEnhanced(item, item.quantity - 1);
    }

    /**
     * تحديث بيانات السلة بالكامل
     */
    private void refreshCartEnhanced() {
        String invoiceId = activeInvoiceId.getValue();
        if (invoiceId == null) {
            cartItems.postValue(new ArrayList<>());
            cartTotal.postValue(0.0);
            cartItemCount.postValue(0);
            isEmptyCart.postValue(true);
            return;
        }

        repository.getInvoiceDetails(invoiceId, (List<InvoiceDetailItem> details) -> {
            if (details == null) details = new ArrayList<>();
            cartItems.postValue(details);

            // Calculate total
            double total = 0;
            for (InvoiceDetailItem item : details) {
                total += item.total;
            }
            cartTotal.postValue(total);
            cartItemCount.postValue(details.size());
            isEmptyCart.postValue(details.isEmpty());
        });
    }

    /**
     * مسح السلة بالكامل
     */
    public void clearCart() {
        String invoiceId = activeInvoiceId.getValue();
        if (invoiceId == null) return;

        executor.execute(() -> {
            List<InvoiceDetailItem> items = cartItems.getValue();
            if (items != null) {
                for (InvoiceDetailItem item : items) {
                    repository.deleteInvoiceDetail(item.id, invoiceId);
                }
            }
            refreshCartEnhanced();
            toastMessage.postValue(getApplication().getString(R.string.msg_cart_cleared));
        });
    }

    /**
     * الحصول على العدد الإجمالي للوحدات في السلة
     */
    public int getTotalCartUnits() {
        List<InvoiceDetailItem> items = cartItems.getValue();
        if (items == null) return 0;

        int total = 0;
        for (InvoiceDetailItem item : items) {
            total += item.quantity;
        }
        return total;
    }

    /**
     * تنسيق المجموع الكلي للعملة
     */
    public String getFormattedCartTotalEnhanced() {
        Double total = cartTotal.getValue();
        return UIHelper.formatCurrency(total != null ? total : 0.0, prefs);
    }

    /**
     * تحديث السلة عند تغيير الفاتورة النشطة
     */
    public void onInvoiceChangedEnhanced(String newInvoiceId) {
        activeInvoiceId.setValue(newInvoiceId);
        refreshCartEnhanced();
    }

    /**
     * الاستماع لتغييرات تفاصيل الفاتورة النشطة
     */
    public void observeActiveInvoiceDetails() {
        String invoiceId = activeInvoiceId.getValue();
        if (invoiceId != null) {
            repository.getInvoiceDetails(invoiceId).observeForever(details -> {
                if (details != null) {
                    cartItems.setValue(details);
                    double total = 0;
                    for (InvoiceDetailItem item : details) {
                        total += item.total;
                    }
                    cartTotal.setValue(total);
                    cartItemCount.setValue(details.size());
                    isEmptyCart.setValue(details.isEmpty());
                } else {
                    cartItems.setValue(new ArrayList<>());
                    cartTotal.setValue(0.0);
                    cartItemCount.setValue(0);
                    isEmptyCart.setValue(true);
                }
            });
        }
    }

    // ============================================================
    // ==== End Enhanced POS UI Methods =====
    // ============================================================

    
    private String resolveValidStoreIdSync(String candidateStoreId) {
        AppDatabase db = AppDatabase.getDatabase(getApplication());
        if (candidateStoreId != null && !candidateStoreId.trim().isEmpty()
                && !"DEFAULT".equals(candidateStoreId)
                && !"DEFAULT_STORE_ID".equals(candidateStoreId)
                && !"MAIN_STORE_UUID".equals(candidateStoreId)) {
            return candidateStoreId;
        }
        List<Store> stores = db.storeDao().getAllStoresSync();
        if (stores != null && !stores.isEmpty()) {
            return stores.get(0).id;
        }
        Store mainStore = new Store();
        mainStore.name = getApplication().getString(R.string.seed_main_store_name);
        mainStore.location = getApplication().getString(R.string.seed_main_store_location);
        db.storeDao().insert(mainStore);
        return mainStore.id;
    }

    private String ensureActiveInvoiceIdSync() {
        String id = activeInvoiceId.getValue();
        if (id != null && !id.trim().isEmpty()) {
            return id;
        }
        InvoiceHeader header = new InvoiceHeader();
        header.type = InvoiceType.SALES.name();
        header.status = InvoiceStatus.DRAFT.name();
        header.paymentType = "CASH";
        header.invoiceNumber = String.format(java.util.Locale.US, "DRAFT-%04d", System.currentTimeMillis() % 10000);
        header.date = System.currentTimeMillis();
        header.userId = currentUser != null ? currentUser.id : null;
        AppDatabase.getDatabase(getApplication()).invoiceDao().insertHeader(header);
        activeInvoiceId.postValue(header.id);
        return header.id;
    }

    static class FilterParams {
        boolean showDraftsOnly;
        String partnerId;
        long fromDate;
        long toDate;

        FilterParams(boolean drafts, String partner, long from, long to) {
            this.showDraftsOnly = drafts;
            this.partnerId = partner;
            this.fromDate = from;
            this.toDate = to;
        }
    }
}