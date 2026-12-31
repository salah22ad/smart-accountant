package com.hpp.accountantpro.ui.inventory;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.dao.PartnerDao;
import com.hpp.accountantpro.data.dao.ProductDao;
import com.hpp.accountantpro.data.dao.ProductUnitDao;
import com.hpp.accountantpro.data.dao.StockDao;
import com.hpp.accountantpro.data.dao.StoreDao;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.data.entities.ProductUnit;
import com.hpp.accountantpro.data.entities.StockBalance;
import com.hpp.accountantpro.data.entities.Store;
import com.hpp.accountantpro.data.models.ProductWithStock;
import com.hpp.accountantpro.utils.UnitConversionHelper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public class ProductViewModel extends AndroidViewModel {

    private final AppDatabase db;
    private final ProductDao productDao;
    private final ProductUnitDao productUnitDao;
    private final StockDao stockDao;
    private final StoreDao storeDao;
    private final PartnerDao partnerDao;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final MutableLiveData<String> statusMessage = new MutableLiveData<>();
    private final AppRepository repository;

    public ProductViewModel(@NonNull Application application) {
        super(application);
        db = AppDatabase.getDatabase(application);
        productDao = db.productDao();
        productUnitDao = db.productUnitDao();
        stockDao = db.stockDao();
        storeDao = db.storeDao();
        partnerDao = db.partnerDao();
        repository = AppRepository.getInstance(application);
    }

    public LiveData<String> getStatusMessage() { return statusMessage; }
    public LiveData<List<ProductWithStock>> searchProducts(String query) { return productDao.searchProductsWithStock(query); }
    public LiveData<List<Store>> getAllStores() { return repository.getAllStores(); }

    public void saveStore(Store original, String name, String location, String keeper, String phone, String notes, Consumer<Store> onSuccess, Consumer<String> onError) {
        executor.execute(() -> {
            android.os.Handler mainHandler = new android.os.Handler(android.os.Looper.getMainLooper());
            String cleanName = name != null ? name.trim() : "";
            String cleanLocation = location != null ? location.trim() : "";
            if (cleanName.isEmpty()) {
                String err = getApplication().getString(R.string.err_required);
                mainHandler.post(() -> { if (onError != null) onError.accept(err); });
                return;
            }
            try {
                Store saved = db.runInTransaction(() -> {
                    Store store=original==null?new Store():storeDao.getStoreByIdSync(original.id);
                    if (store==null || store.isDeleted || (original!=null &&
                            !java.util.Objects.equals(store.updatedAt,original.updatedAt)))
                        throw new IllegalStateException(getApplication().getString(R.string.store_changed));
                    for(Store other:storeDao.getAllStoresSync()){
                        if(!store.id.equals(other.id) && other.name!=null && other.name.trim().equalsIgnoreCase(cleanName))
                            throw new IllegalStateException(getApplication().getString(R.string.err_store_name_exists));
                    }
                    store.name=cleanName;
                    store.location=cleanLocation;
                    store.keeper=keeper;
                    store.contactPhone=phone;
                    store.notes=notes;
                    store.updatedAt=System.currentTimeMillis();
                    store.isSynced=false;
                    if(original==null)storeDao.insert(store);
                    else storeDao.update(store);
                    return store;
                });
                mainHandler.post(() -> { if (onSuccess != null) onSuccess.accept(saved); });
            } catch (Exception e) {
                String err = e.getMessage() != null ? e.getMessage() : getApplication().getString(R.string.err_required);
                mainHandler.post(() -> { if (onError != null) onError.accept(err); });
            }
        });
    }
    public LiveData<List<Partner>> getAllSuppliers() { return repository.getAllSuppliers(); }
    public LiveData<List<ProductUnit>> getUnitsForProduct(String productId) { return productUnitDao.getUnitsForProduct(productId); }

    public void loadAllUnitsMapAsync(Consumer<Map<String, List<UnitConversionHelper.UnitSpec>>> callback) {
        if (callback == null) return;
        executor.execute(() -> {
            List<ProductUnit> all = productUnitDao.getAllActiveUnitsSync();
            Map<String, List<UnitConversionHelper.UnitSpec>> map = new HashMap<>();
            if (all != null) {
                for (ProductUnit u : all) {
                    List<UnitConversionHelper.UnitSpec> list = map.get(u.productId);
                    if (list == null) {
                        list = new ArrayList<>();
                        map.put(u.productId, list);
                    }
                    list.add(new UnitConversionHelper.UnitSpec(
                            u.unitName, u.conversionFactor, u.barcode,
                            u.sellPriceRetail, u.sellPriceWholesale, u.costPrice, u.isDefaultPurchase
                    ));
                }
            }
            callback.accept(map);
        });
    }

    public void saveOrUpdateProduct(Product product, double openingStockBase, String storeId, boolean isEditMode) {
        saveOrUpdateProductWithUnits(product, Collections.emptyList(), openingStockBase, storeId, isEditMode);
    }

    public void saveOrUpdateProductWithUnits(Product product,
                                             List<ProductUnit> packagingUnits,
                                             double openingStockBase,
                                             String storeId,
                                             boolean isEditMode) {
        executor.execute(() -> {
            try {
                normalizeProductForeignKeys(product);
                List<ProductUnit> cleanUnits = prepareCleanUnits(product, packagingUnits);

                // 1. فحص تعارض الباركود الأساسي في جدول products وجدول product_units
                if (product.barcode != null && !product.barcode.isEmpty()) {
                    int prodClash = isEditMode
                            ? productDao.checkBarcodeExistsExcluding(product.barcode, product.id)
                            : productDao.checkBarcodeExists(product.barcode);
                    int unitClash = isEditMode
                            ? productUnitDao.countBarcodeInOtherProductsSync(product.barcode, product.id)
                            : productUnitDao.countBarcodeAnywhereSync(product.barcode);
                    if (prodClash > 0 || unitClash > 0) {
                        statusMessage.postValue(getApplication().getString(R.string.err_barcode_exists_other));
                        return;
                    }
                }

                // 2. فحص تعارض باركود كل وحدة تعبئة إضافية مع باقي الأصناف والوحدات
                for (ProductUnit u : cleanUnits) {
                    if (u.barcode != null && !u.barcode.isEmpty()) {
                        int prodClash = isEditMode
                                ? productDao.checkBarcodeExistsExcluding(u.barcode, product.id)
                                : productDao.checkBarcodeExists(u.barcode);
                        int unitClash = isEditMode
                                ? productUnitDao.countBarcodeInOtherProductsSync(u.barcode, product.id)
                                : productUnitDao.countBarcodeAnywhereSync(u.barcode);
                        if (prodClash > 0 || unitClash > 0) {
                            statusMessage.postValue(getApplication().getString(R.string.err_unit_duplicate_barcode, u.barcode));
                            return;
                        }
                    }
                }

                // 3. حفظ ذرّي للصنف + وحدات التعبئة + الرصيد الافتتاحي بالوحدة الأساسية
                db.runInTransaction(() -> {
                    long now = System.currentTimeMillis();
                    product.updatedAt = now;
                    product.isSynced = false;

                    if (!isEditMode) {
                        productDao.insert(product);
                    } else {
                        productDao.update(product);
                    }

                    productUnitDao.deleteByProductId(product.id);
                    if (!cleanUnits.isEmpty()) {
                        productUnitDao.insertAll(cleanUnits);
                    }

                    if (!isEditMode && openingStockBase > 0.0) {
                        String targetStoreId = resolveValidStoreIdSync(storeId);
                        StockBalance balance = new StockBalance(product.id, targetStoreId, openingStockBase);
                        stockDao.insert(balance);
                        repository.getAccountingEngine().recordOpeningStockSync(
                                product.id, targetStoreId, openingStockBase, product.costPrice, null);
                    }
                });

                if (product.imagePath != null && !product.imagePath.trim().isEmpty()
                        && product.imageMediaId != null && !product.imageMediaId.trim().isEmpty()) {
                    com.hpp.accountantpro.utils.ImageMediaManager.uploadMediaAsync(
                            getApplication(), product.imageMediaId, "PRODUCT", product.imagePath, product.imageHash);
                }
                com.hpp.accountantpro.sync.SyncManager.triggerSync(getApplication());
                statusMessage.postValue(isEditMode ? "UPDATED" : "ADDED");
            } catch (Exception e) {
                e.printStackTrace();
                statusMessage.postValue("ERROR: " + e.getMessage());
            }
        });
    }

    private List<ProductUnit> prepareCleanUnits(Product product, List<ProductUnit> raw) {
        List<ProductUnit> out = new ArrayList<>();
        if (raw == null) return out;
        long now = System.currentTimeMillis();
        int order = 0;
        for (ProductUnit u : raw) {
            if (u == null) continue;
            u.productId = product.id;
            u.unitName = u.unitName != null ? u.unitName.trim() : "";
            if (u.barcode != null && u.barcode.trim().isEmpty()) {
                u.barcode = null;
            } else if (u.barcode != null) {
                u.barcode = u.barcode.trim();
            }
            u.sortOrder = order++;
            u.updatedAt = now;
            u.isDeleted = false;
            out.add(u);
        }
        return out;
    }

    private String resolveValidStoreIdSync(String storeId) {
        String targetStoreId = storeId;
        if (targetStoreId == null || targetStoreId.trim().isEmpty()
                || "DEFAULT".equals(targetStoreId)
                || "DEFAULT_STORE_ID".equals(targetStoreId)
                || "MAIN_STORE_UUID".equals(targetStoreId)) {
            List<Store> stores = storeDao.getAllStoresSync();
            if (stores != null && !stores.isEmpty()) {
                return stores.get(0).id;
            }
            Store newStore = new Store();
            newStore.name = getApplication().getString(R.string.seed_main_store_name);
            newStore.location = getApplication().getString(R.string.seed_main_store_location);
            storeDao.insert(newStore);
            return newStore.id;
        }
        return targetStoreId;
    }

    private void normalizeProductForeignKeys(Product product) {
        if (product == null) return;
        if (product.barcode != null && product.barcode.trim().isEmpty()) {
            product.barcode = null;
        }
        if (product.defaultStoreId != null) {
            String sid = product.defaultStoreId.trim();
            if (sid.isEmpty() || "DEFAULT".equals(sid) || "DEFAULT_STORE_ID".equals(sid) || "MAIN_STORE_UUID".equals(sid)) {
                product.defaultStoreId = null;
            }
        }
        if (product.defaultSupplierId != null) {
            String supId = product.defaultSupplierId.trim();
            if (supId.isEmpty() || partnerDao.getPartnerByIdSync(supId) == null) {
                product.defaultSupplierId = null;
            }
        }
    }
}
