package com.hpp.accountantpro.ui.sales;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.dao.BoxDao;
import com.hpp.accountantpro.data.entities.*;
import com.hpp.accountantpro.data.enums.InvoiceStatus;
import com.hpp.accountantpro.data.enums.InvoiceType;
import com.hpp.accountantpro.data.models.ProductWithStock;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.utils.PdfReportManager;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.ThermalPrinterManager;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public class SalesViewModel extends AndroidViewModel {

    private final AppRepository repository;
    private final AppDatabase db;
    public final User currentUser;
    private final PrefsManager prefs;
    private final BoxDao boxDao;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final AtomicBoolean creatingSalesDraft = new AtomicBoolean(false);
    private final AtomicBoolean creatingPurchaseDraft = new AtomicBoolean(false);

    public final MutableLiveData<String> toastMessage = new MutableLiveData<>();
    private final MutableLiveData<String> eventMessage = new MutableLiveData<>();
    private final MutableLiveData<String> activeInvoiceId = new MutableLiveData<>();

    private final LiveData<List<InvoiceHeader>> openInvoicesList;
    private final LiveData<List<InvoiceHeader>> openPurchaseInvoicesList;
    private final LiveData<InvoiceHeader> activeInvoiceHeader;
    private final LiveData<List<InvoiceDetailItem>> activeInvoiceDetails;

    public SalesViewModel(@NonNull Application application) {
        super(application);
        repository = new AppRepository(application);
        db = AppDatabase.getDatabase(application);
        currentUser = SessionManager.getInstance(application).getCurrentUser();
        prefs = PrefsManager.getInstance(application);
        boxDao = db.boxDao();

        openInvoicesList = repository.getDraftInvoicesByType(InvoiceType.SALES.name());
        openPurchaseInvoicesList = repository.getDraftInvoicesByType(InvoiceType.PURCHASE.name());

        activeInvoiceHeader = Transformations.switchMap(activeInvoiceId, id -> {
            if (id == null || id.isEmpty()) return new MutableLiveData<>(null);
            return repository.getInvoiceHeaderById(id);
        });

        activeInvoiceDetails = Transformations.switchMap(activeInvoiceId, id -> {
            if (id == null || id.isEmpty()) return new MutableLiveData<>();
            return repository.getInvoiceDetails(id);
        });
    }

    public LiveData<List<InvoiceHeader>> getOpenInvoicesList() { return openInvoicesList; }
    public LiveData<List<InvoiceHeader>> getOpenPurchaseInvoicesList() { return openPurchaseInvoicesList; }
    public LiveData<String> getActiveInvoiceId() { return activeInvoiceId; }
    public LiveData<InvoiceHeader> getActiveInvoiceHeader() { return activeInvoiceHeader; }
    public LiveData<List<InvoiceDetailItem>> getActiveInvoiceDetails() { return activeInvoiceDetails; }
    public LiveData<String> getToastMessage() { return toastMessage; }
    public LiveData<String> getEventMessage() { return eventMessage; }

    public LiveData<InvoiceHeader> getInvoiceHeaderLive(String invoiceId) {
        return repository.getInvoiceHeaderById(invoiceId);
    }

    public LiveData<List<InvoiceDetailItem>> getInvoiceDetailsLive(String invoiceId) {
        return repository.getInvoiceDetails(invoiceId);
    }

    public void setActiveInvoice(String invoiceId) {
        if (invoiceId == null || invoiceId.isEmpty()) return;
        if (!invoiceId.equals(activeInvoiceId.getValue())) {
            activeInvoiceId.setValue(invoiceId);
        }
    }

    public void ensureAtLeastOneDraft() {
        if (creatingSalesDraft.compareAndSet(false, true)) {
            createNewTabForType(InvoiceType.SALES.name(), () -> creatingSalesDraft.set(false));
        }
    }

    public void ensureAtLeastOnePurchaseDraft() {
        if (creatingPurchaseDraft.compareAndSet(false, true)) {
            createNewTabForType(InvoiceType.PURCHASE.name(), () -> creatingPurchaseDraft.set(false));
        }
    }

    public void createNewInvoiceTab() {
        createNewTabForType(InvoiceType.SALES.name(), null);
    }

    public void createNewPurchaseTab() {
        createNewTabForType(InvoiceType.PURCHASE.name(), null);
    }

    public interface OnTabCloseDecisionListener {
        void onClosedImmediately();
        void onCannotCloseOnlyEmptyTab();
        void onConfirmDeleteWithItems(String invoiceId, String invoiceNumber, int itemCount);
    }

    public void requestCloseDraftTab(String invoiceId, OnTabCloseDecisionListener listener) {
        if (invoiceId == null || invoiceId.isEmpty() || listener == null) return;
        executor.execute(() -> {
            InvoiceHeader header = db.invoiceDao().getInvoiceHeaderByIdSync(invoiceId);
            if (header == null) return;
            List<InvoiceDetailItem> details = db.invoiceDao().getInvoiceDetailsSync(invoiceId);
            int itemCount = (details != null) ? details.size() : 0;

            if (itemCount > 0) {
                String num = header.invoiceNumber != null ? header.invoiceNumber : "#";
                listener.onConfirmDeleteWithItems(invoiceId, num, itemCount);
            } else {
                List<InvoiceHeader> drafts = db.invoiceDao().getDraftInvoicesByTypeSync(header.type);
                int openCount = (drafts != null) ? drafts.size() : 0;
                if (openCount <= 1) {
                    listener.onCannotCloseOnlyEmptyTab();
                } else {
                    db.invoiceDao().deleteHeaderById(invoiceId);
                    listener.onClosedImmediately();
                }
            }
        });
    }

    public void deleteDraftTabConfirmed(String invoiceId) {
        if (invoiceId == null || invoiceId.isEmpty()) return;
        executor.execute(() -> {
            db.invoiceDao().deleteHeaderById(invoiceId);
            toastMessage.postValue(getApplication().getString(R.string.msg_tab_closed));
        });
    }

    private void createNewTabForType(String invoiceType, Runnable onDone) {
        executor.execute(() -> {
            try {
                boolean isPurchase = InvoiceType.PURCHASE.name().equals(invoiceType);
                InvoiceHeader header = new InvoiceHeader();
                header.type = isPurchase ? InvoiceType.PURCHASE.name() : InvoiceType.SALES.name();
                header.status = InvoiceStatus.DRAFT.name();
                header.paymentType = "CASH";
                header.invoiceNumber = String.format(Locale.US,
                        isPurchase ? "PUR-%04d" : "SAL-%04d",
                        System.currentTimeMillis() % 10000);
                header.date = System.currentTimeMillis();
                header.userId = resolveValidUserIdSync();
                header.boxId = repository.getDefaultBoxIdSync();
                db.invoiceDao().insertHeader(header);
                activeInvoiceId.postValue(header.id);
            } catch (Exception e) {
                e.printStackTrace();
                toastMessage.postValue(getApplication().getString(R.string.err_generic, e.getMessage()));
            } finally {
                if (onDone != null) onDone.run();
            }
        });
    }

    private String resolveValidUserIdSync() {
        if (currentUser == null || currentUser.id == null) return null;
        User u = db.userDao().getUserByIdSync(currentUser.id);
        return u != null ? u.id : null;
    }

    private String resolveValidStoreIdSync(String candidateStoreId) {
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

    public void addProductToInvoice(Product product, double quantity) {
        if (product == null || quantity <= 0) return;
        String invoiceId = activeInvoiceId.getValue();
        if (invoiceId == null || invoiceId.isEmpty()) {
            toastMessage.setValue(getApplication().getString(R.string.err_open_invoice_first));
            return;
        }

        executor.execute(() -> {
            try {
                InvoiceHeader header = db.invoiceDao().getInvoiceHeaderByIdSync(invoiceId);
                boolean isPurchase = header != null && InvoiceType.PURCHASE.name().equals(header.type);
                String validStoreId = resolveValidStoreIdSync(product.defaultStoreId);

                InvoiceDetail existing = db.invoiceDao().getDetailByProductSync(invoiceId, product.id);
                double newTotalQty = (existing != null) ? (existing.quantity + quantity) : quantity;

                if (!isPurchase) {
                    boolean allowNegative = prefs.getBoolean(PrefsManager.KEY_ALLOW_NEGATIVE_STOCK, false);
                    double currentStock = repository.checkStockQuantity(product.id, validStoreId);
                    if (!allowNegative && !"SERVICE".equals(product.type) && newTotalQty > currentStock) {
                        toastMessage.postValue(getApplication().getString(R.string.err_insufficient_stock_balance, String.valueOf(currentStock)));
                        eventMessage.postValue("STOCK_ERROR");
                        return;
                    }
                }

                double unitPrice = isPurchase
                        ? (product.costPrice > 0 ? product.costPrice : product.sellPriceRetail)
                        : product.sellPriceRetail;

                if (!isPurchase) {
                    boolean preventBelowCost = prefs.getBoolean(PrefsManager.KEY_PREVENT_SELL_BELOW_COST, false);
                    if (com.hpp.accountantpro.utils.PosGuardHelper.isSellingBelowCostBlocked(preventBelowCost, unitPrice, product.costPrice)) {
                        toastMessage.postValue(getApplication().getString(R.string.err_sell_below_cost_fmt,
                                String.format(Locale.US, "%,.2f", product.costPrice)));
                        eventMessage.postValue("STOCK_ERROR");
                        return;
                    }
                }

                if (existing != null) {
                    existing.quantity = newTotalQty;
                    existing.price = unitPrice;
                    existing.costPrice = isPurchase ? unitPrice : product.costPrice;
                    existing.total = existing.quantity * existing.price;
                    db.invoiceDao().updateDetail(existing);
                } else {
                    InvoiceDetail detail = new InvoiceDetail();
                    detail.invoiceId = invoiceId;
                    detail.productId = product.id;
                    detail.storeId = validStoreId;
                    detail.quantity = quantity;
                    detail.price = unitPrice;
                    detail.costPrice = isPurchase ? unitPrice : product.costPrice;
                    detail.total = quantity * detail.price;
                    detail.unitName = product.unitName;
                    db.invoiceDao().insertDetail(detail);
                }
                db.invoiceDao().updateInvoiceTotal(invoiceId);
                eventMessage.postValue("BEEP");
                toastMessage.postValue(getApplication().getString(R.string.msg_item_added, product.name));
            } catch (Exception e) {
                e.printStackTrace();
                toastMessage.postValue(getApplication().getString(R.string.err_generic, e.getMessage()));
            }
        });
    }

    public void addProductByBarcode(String rawBarcode) {
        if (rawBarcode == null || rawBarcode.trim().isEmpty()) return;
        executor.execute(() -> {
            List<Product> results = db.productDao().searchProductsSync(rawBarcode.trim());
            Product matched = null;
            if (results != null) {
                for (Product p : results) {
                    if (rawBarcode.trim().equals(p.barcode)) {
                        matched = p;
                        break;
                    }
                }
                if (matched == null && !results.isEmpty()) {
                    matched = results.get(0);
                }
            }
            if (matched != null) {
                addProductToInvoice(matched, 1.0);
            } else {
                toastMessage.postValue(getApplication().getString(R.string.no_products_found));
                eventMessage.postValue("STOCK_ERROR");
            }
        });
    }

    public void updateItemQuantity(InvoiceDetailItem item, double change) {
        if (item == null) return;
        executor.execute(() -> {
            double newQty = item.quantity + change;
            if (newQty <= 0) return;

            InvoiceHeader header = db.invoiceDao().getInvoiceHeaderByIdSync(item.invoiceId);
            boolean isPurchase = header != null && InvoiceType.PURCHASE.name().equals(header.type);

            if (!isPurchase && change > 0) {
                String validStoreId = resolveValidStoreIdSync(item.storeId);
                double stock = repository.checkStockQuantity(item.productId, validStoreId);
                boolean allowNeg = prefs.getBoolean(PrefsManager.KEY_ALLOW_NEGATIVE_STOCK, false);
                if (!allowNeg && newQty > stock) {
                    toastMessage.postValue(getApplication().getString(R.string.err_insufficient_stock_balance, String.valueOf(stock)));
                    eventMessage.postValue("STOCK_ERROR");
                    return;
                }
            }
            repository.updateDetailQuantity(item.id, newQty);
            eventMessage.postValue("CLICK");
        });
    }

    public void deleteItem(InvoiceDetailItem item) {
        if (item != null) {
            repository.deleteInvoiceDetail(item.id, item.invoiceId);
        }
    }

    public void updateInvoiceHeaderInfo(String partnerId, String paymentType) {
        updateInvoiceHeaderFull(partnerId, paymentType, -1.0);
    }

    public void updateInvoiceHeaderFull(String partnerId, String paymentType, double discountAmount) {
        String invoiceId = activeInvoiceId.getValue();
        if (invoiceId == null || invoiceId.isEmpty()) return;

        executor.execute(() -> {
            InvoiceHeader header = db.invoiceDao().getInvoiceHeaderByIdSync(invoiceId);
            if (header != null) {
                double subTotal = db.invoiceDao().calculateTotalSync(invoiceId);
                if (discountAmount >= 0.0) {
                    if (discountAmount > 0.0 && subTotal > 0.0
                            && !com.hpp.accountantpro.utils.PosGuardHelper.isDiscountAllowed(currentUser, subTotal, discountAmount)) {
                        double maxPct = (currentUser == null || currentUser.isSuperAdmin) ? 100.0 : currentUser.maxDiscountPercent;
                        toastMessage.postValue(getApplication().getString(R.string.err_discount_exceeds_limit_fmt,
                                String.format(Locale.US, "%.0f", maxPct)));
                        return;
                    }
                    header.discountAmount = Math.round(discountAmount * 100.0) / 100.0;
                    header.totalDiscount = header.discountAmount;
                }
                header.partnerId = partnerId;
                header.paymentType = paymentType;
                header.totalAmount = subTotal;
                header.netAmount = Math.max(0.0, subTotal - header.discountAmount + header.taxAmount);
                if ("CASH".equals(paymentType)) {
                    String targetBoxId = prefs.getString(PrefsManager.KEY_DEFAULT_BOX_ID, "");
                    if (targetBoxId.isEmpty() || boxDao.getBoxByIdSync(targetBoxId) == null) {
                        targetBoxId = repository.getDefaultBoxIdSync();
                        if (targetBoxId != null) {
                            prefs.saveString(PrefsManager.KEY_DEFAULT_BOX_ID, targetBoxId);
                        }
                    }
                    header.boxId = targetBoxId;
                } else {
                    header.boxId = null;
                }
                db.invoiceDao().updateHeader(header);
            }
        });
    }

    public void toggleQuickPaymentType(String invoiceId) {
        if (invoiceId == null || invoiceId.isEmpty()) return;
        executor.execute(() -> {
            InvoiceHeader header = db.invoiceDao().getInvoiceHeaderByIdSync(invoiceId);
            if (header == null || InvoiceStatus.POSTED.name().equals(header.status)) return;
            boolean currentlyCash = "CASH".equals(header.paymentType) || header.paymentType == null;
            if (currentlyCash) {
                if (header.partnerId == null || header.partnerId.trim().isEmpty()) {
                    toastMessage.postValue(getApplication().getString(R.string.err_credit_requires_partner));
                    eventMessage.postValue("OPEN_HEADER_SHEET");
                    return;
                }
                header.paymentType = "CREDIT";
                header.boxId = null;
                db.invoiceDao().updateHeader(header);
                toastMessage.postValue(getApplication().getString(R.string.msg_payment_switched_credit));
            } else {
                header.paymentType = "CASH";
                header.boxId = repository.getDefaultBoxIdSync();
                db.invoiceDao().updateHeader(header);
                toastMessage.postValue(getApplication().getString(R.string.msg_payment_switched_cash));
            }
        });
    }

    public void postCurrentInvoice(double paidAmount) {
        String invoiceId = activeInvoiceId.getValue();
        if (invoiceId == null || invoiceId.isEmpty()) return;

        executor.execute(() -> {
            InvoiceHeader header = db.invoiceDao().getInvoiceHeaderByIdSync(invoiceId);
            List<InvoiceDetailItem> items = db.invoiceDao().getInvoiceDetailsSync(invoiceId);
            if (header == null) return;

            String targetBoxId = header.boxId != null ? header.boxId : repository.getDefaultBoxIdSync();
            boolean isCash = "CASH".equals(header.paymentType) || header.partnerId == null;

            if (InvoiceType.PURCHASE.name().equals(header.type)) {
                repository.processPurchasePosting(
                        invoiceId, targetBoxId, isCash, paidAmount, paidAmount, 1.0, null, "",
                        () -> toastMessage.postValue(getApplication().getString(R.string.msg_purchase_posted)),
                        err -> toastMessage.postValue(getApplication().getString(R.string.err_generic, err))
                );
            } else {
                repository.processInvoicePosting(
                        header, items, isCash, paidAmount, targetBoxId, paidAmount, 1.0, null, "",
                        () -> toastMessage.postValue(getApplication().getString(R.string.msg_invoice_posted)),
                        err -> toastMessage.postValue(getApplication().getString(R.string.err_generic, err))
                );
            }
        });
    }

    public void confirmPosting(String boxId, double foreignAmount, double exchangeRate, String symbol, String note) {
        String invId = activeInvoiceId.getValue();
        if (invId == null || invId.isEmpty()) return;

        executor.execute(() -> {
            InvoiceHeader header = db.invoiceDao().getInvoiceHeaderByIdSync(invId);
            List<InvoiceDetailItem> items = db.invoiceDao().getInvoiceDetailsSync(invId);
            if (header == null) return;

            double rate = exchangeRate > 0 ? exchangeRate : 1.0;
            double localPaid = foreignAmount * rate;

            if (InvoiceType.PURCHASE.name().equals(header.type)) {
                repository.processPurchasePosting(
                        invId, boxId, true, localPaid, foreignAmount, rate, symbol, note,
                        () -> toastMessage.postValue(getApplication().getString(R.string.msg_purchase_posted)),
                        err -> toastMessage.postValue(getApplication().getString(R.string.err_generic, err))
                );
            } else {
                repository.processInvoicePosting(
                        header, items, true, localPaid, boxId, foreignAmount, rate, symbol, note,
                        () -> toastMessage.postValue(getApplication().getString(R.string.msg_invoice_posted_with_voucher)),
                        err -> toastMessage.postValue(getApplication().getString(R.string.err_generic, err))
                );
            }
        });
    }

    public void printInvoice(String invoiceId) {
        String targetId = invoiceId != null ? invoiceId : activeInvoiceId.getValue();
        if (targetId == null) return;
        executor.execute(() -> {
            InvoiceHeader header = db.invoiceDao().getInvoiceHeaderByIdSync(targetId);
            List<InvoiceDetailItem> details = db.invoiceDao().getInvoiceDetailsSync(targetId);
            if (header == null || details == null || details.isEmpty()) {
                toastMessage.postValue(getApplication().getString(R.string.msg_wait_or_empty_invoice));
                return;
            }
            ThermalPrinterManager thermal = new ThermalPrinterManager(getApplication());
            if (thermal.isThermalConfigured()) {
                thermal.printInvoiceReceipt(header, details, currentUser,
                        new ThermalPrinterManager.PrintCallback() {
                            @Override public void onSuccess(String message) { toastMessage.postValue(message); }
                            @Override public void onError(String error) { toastMessage.postValue(error); }
                        });
            } else {
                new PdfReportManager(getApplication()).printInvoice(header, details, currentUser);
            }
        });
    }

    public LiveData<List<ProductWithStock>> searchProducts(String query) { return repository.searchProductsWithStock(query); }
    public LiveData<List<Partner>> getAllPartners() { return repository.getAllPartners(); }
    public LiveData<List<Partner>> getAllSuppliers() { return repository.getAllSuppliers(); }
    public LiveData<Partner> getPartnerById(String id) { return repository.getPartnerById(id); }
    public LiveData<List<Box>> getBoxes() { return repository.getAllBoxes(); }
    public LiveData<List<Currency>> getCurrencies() { return repository.getAllCurrencies(); }
    public void quickAddPartner(String name, String phone) { repository.createPartnerWithAccount(name, phone, "CUSTOMER"); }
    public void quickAddSupplier(String name, String phone) { repository.createPartnerWithAccount(name, phone, "SUPPLIER"); }
    public boolean canChangePrice() { return currentUser == null || currentUser.canChangePrice || currentUser.isSuperAdmin; }
}
