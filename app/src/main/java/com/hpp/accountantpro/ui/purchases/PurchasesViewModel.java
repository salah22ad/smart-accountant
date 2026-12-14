package com.hpp.accountantpro.ui.purchases;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.entities.InvoiceDetail;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.data.entities.Store;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.enums.InvoiceStatus;
import com.hpp.accountantpro.data.enums.InvoiceType;
import com.hpp.accountantpro.data.models.ProductWithStock;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PurchasesViewModel extends AndroidViewModel {

    private final AppRepository repository;
    private final AppDatabase db;
    private final User currentUser;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private final MutableLiveData<String> toastMessage = new MutableLiveData<>();
    private final MutableLiveData<String> activeInvoiceId = new MutableLiveData<>();
    private final MutableLiveData<List<InvoiceDetailItem>> purchaseItems = new MutableLiveData<>(new ArrayList<>());
    private final MutableLiveData<Double> purchaseTotal = new MutableLiveData<>(0.0);
    private final MutableLiveData<Boolean> isEmpty = new MutableLiveData<>(true);

    public PurchasesViewModel(@NonNull Application application) {
        super(application);
        repository = new AppRepository(application);
        db = AppDatabase.getDatabase(application);
        currentUser = SessionManager.getInstance(application).getCurrentUser();
        initOrLoadDraftPurchase();
    }

    public LiveData<String> getToastMessage() { return toastMessage; }
    public LiveData<List<InvoiceDetailItem>> getPurchaseItems() { return purchaseItems; }
    public LiveData<Double> getPurchaseTotal() { return purchaseTotal; }
    public LiveData<Boolean> getIsEmpty() { return isEmpty; }
    public LiveData<List<Partner>> getSuppliers() { return repository.getAllSuppliers(); }
    public LiveData<List<ProductWithStock>> searchProducts(String query) { return repository.searchProductsWithStock(query); }

    private void initOrLoadDraftPurchase() {
        executor.execute(() -> {
            String id = ensureActiveDraftSync();
            refreshItemsSync(id);
        });
    }

    private String resolveValidUserIdSync() {
        if (currentUser == null || currentUser.id == null) return null;
        User u = db.userDao().getUserByIdSync(currentUser.id);
        return u != null ? u.id : null;
    }

    private String ensureActiveDraftSync() {
        String id = activeInvoiceId.getValue();
        if (id != null && !id.isEmpty()) {
            InvoiceHeader existing = db.invoiceDao().getInvoiceHeaderByIdSync(id);
            if (existing != null && InvoiceStatus.DRAFT.name().equals(existing.status)) {
                return id;
            }
        }
        InvoiceHeader header = new InvoiceHeader();
        header.type = InvoiceType.PURCHASE.name();
        header.status = InvoiceStatus.DRAFT.name();
        header.paymentType = "CASH";
        header.invoiceNumber = String.format(Locale.US, "DRAFT-P%04d", System.currentTimeMillis() % 10000);
        header.userId = resolveValidUserIdSync();
        header.date = System.currentTimeMillis();
        db.invoiceDao().insertHeader(header);
        activeInvoiceId.postValue(header.id);
        return header.id;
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

    private void refreshItemsSync(String invoiceId) {
        List<InvoiceDetailItem> details = db.invoiceDao().getInvoiceDetailsSync(invoiceId);
        if (details == null) details = new ArrayList<>();
        double total = 0.0;
        for (InvoiceDetailItem it : details) total += it.total;
        purchaseItems.postValue(details);
        purchaseTotal.postValue(total);
        isEmpty.postValue(details.isEmpty());
    }

    public void updateHeaderSupplierAndPayment(String supplierId, String paymentType) {
        executor.execute(() -> {
            String invId = ensureActiveDraftSync();
            InvoiceHeader h = db.invoiceDao().getInvoiceHeaderByIdSync(invId);
            if (h != null) {
                h.partnerId = supplierId;
                h.paymentType = paymentType;
                db.invoiceDao().updateHeader(h);
            }
        });
    }

    public void addProductToPurchase(Product product, double quantity, double unitCost) {
        if (product == null || quantity <= 0) return;
        executor.execute(() -> {
            try {
                String invId = ensureActiveDraftSync();
                String storeId = resolveValidStoreIdSync(product.defaultStoreId);
                InvoiceDetail existing = db.invoiceDao().getDetailByProductSync(invId, product.id);
                if (existing != null) {
                    existing.quantity += quantity;
                    existing.price = unitCost;
                    existing.costPrice = unitCost;
                    existing.total = existing.quantity * existing.price;
                    db.invoiceDao().updateDetail(existing);
                } else {
                    InvoiceDetail d = new InvoiceDetail();
                    d.invoiceId = invId;
                    d.productId = product.id;
                    d.storeId = storeId;
                    d.quantity = quantity;
                    d.price = unitCost;
                    d.costPrice = unitCost;
                    d.total = quantity * unitCost;
                    d.unitName = product.unitName;
                    db.invoiceDao().insertDetail(d);
                }
                db.invoiceDao().updateInvoiceTotal(invId);
                refreshItemsSync(invId);
                toastMessage.postValue(getApplication().getString(R.string.msg_item_added, product.name));
            } catch (Exception e) {
                e.printStackTrace();
                toastMessage.postValue(getApplication().getString(R.string.err_generic, e.getMessage()));
            }
        });
    }

    public void updateItemQty(InvoiceDetailItem item, double delta) {
        executor.execute(() -> {
            String invId = activeInvoiceId.getValue();
            if (invId == null) return;
            double newQty = item.quantity + delta;
            if (newQty <= 0) {
                db.invoiceDao().deleteDetailById(item.id);
            } else {
                InvoiceDetail d = db.invoiceDao().getDetailByIdSync(item.id);
                if (d != null) {
                    d.quantity = newQty;
                    d.total = d.quantity * d.price;
                    db.invoiceDao().updateDetail(d);
                }
            }
            db.invoiceDao().updateInvoiceTotal(invId);
            refreshItemsSync(invId);
        });
    }

    public void removeItem(InvoiceDetailItem item) {
        executor.execute(() -> {
            String invId = activeInvoiceId.getValue();
            if (invId == null) return;
            db.invoiceDao().deleteDetailById(item.id);
            db.invoiceDao().updateInvoiceTotal(invId);
            refreshItemsSync(invId);
        });
    }

    public void postCurrentPurchase(String supplierId, boolean isCash, double paidAmount) {
        executor.execute(() -> {
            String invId = activeInvoiceId.getValue();
            if (invId == null) return;

            InvoiceHeader h = db.invoiceDao().getInvoiceHeaderByIdSync(invId);
            if (h != null) {
                h.partnerId = supplierId;
                h.paymentType = isCash ? "CASH" : "CREDIT";
                db.invoiceDao().updateHeader(h);
            }
            String boxId = repository.getDefaultBoxIdSync();
            repository.processPurchasePosting(
                    invId,
                    boxId,
                    isCash,
                    paidAmount,
                    paidAmount,
                    1.0,
                    null,
                    "",
                    () -> {
                        toastMessage.postValue(getApplication().getString(R.string.msg_purchase_posted));
                        // فتح فاتورة شراء مسودة جديدة تلقائياً بعد الترحيل
                        activeInvoiceId.postValue(null);
                        initOrLoadDraftPurchase();
                    },
                    err -> toastMessage.postValue(getApplication().getString(R.string.err_generic, err))
            );
        });
    }
}
