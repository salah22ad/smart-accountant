package com.hpp.accountantpro.ui.inventory;

import com.hpp.accountantpro.R;
import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.dao.ProductDao;
import com.hpp.accountantpro.data.dao.StockDao;
import com.hpp.accountantpro.data.dao.StoreDao;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.data.entities.StockBalance;
import com.hpp.accountantpro.data.entities.Store;
import com.hpp.accountantpro.data.models.ProductWithStock;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class ProductViewModel extends AndroidViewModel {

    private final ProductDao productDao;
    private final StockDao stockDao;

    private final StoreDao storeDao;
    private final com.hpp.accountantpro.data.dao.PartnerDao partnerDao;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final MutableLiveData<String> statusMessage = new MutableLiveData<>();
    private final AppRepository repository;
    public ProductViewModel(@NonNull Application application) {
        super(application);
        AppDatabase db = AppDatabase.getDatabase(application);
        productDao = db.productDao();
        stockDao = db.stockDao();
        storeDao = db.storeDao();
        partnerDao = db.partnerDao();
        repository = new AppRepository(application);
    }

    public LiveData<String> getStatusMessage() { return statusMessage; }

    public void saveProduct(Product product, double openingStock, String storeId) {
        executor.execute(() -> {
            // 1. التحقق من تكرار الباركود (إذا لم يكن فارغاً)
            if (product.barcode != null && !product.barcode.isEmpty()) {
                if (productDao.checkBarcodeExists(product.barcode) > 0) {
                    statusMessage.postValue(getApplication().getString(R.string.err_barcode_exists_other));
                    return;
                }
            }

            // 2. حفظ الصنف
            normalizeProductForeignKeys(product);
                    productDao.insert(product);

            // 3. حفظ الرصيد الافتتاحي (إذا وجد)
            if (openingStock > 0 && storeId != null) {
                StockBalance balance = new StockBalance();
                balance.productId = product.id;
                balance.storeId = storeId; // المخزن الافتراضي
                balance.quantity = openingStock;
                balance.lastUpdated = System.currentTimeMillis();

                stockDao.insert(balance);
            }

            statusMessage.postValue("SUCCESS");
        });
    }
    // البحث المتقدم للمبيعات
    public LiveData<List<ProductWithStock>> searchProducts(String query) {
        return productDao.searchProductsWithStock(query);
    }
    public void saveOrUpdateProduct2(Product product, double openingStock, String storeId, boolean isEditMode) {
        executor.execute(() -> {
            if (!isEditMode) {
                if (product.barcode != null && !product.barcode.isEmpty()) {
                    if (productDao.checkBarcodeExists(product.barcode) > 0) {
                        statusMessage.postValue(getApplication().getString(R.string.err_barcode_exists));
                        return;
                    }
                }
                normalizeProductForeignKeys(product);
                    productDao.insert(product);

                if (openingStock > 0) {
                    // إذا لم يحدد مخزن، نضع مخزن افتراضي (يجب أن يكون لديك مخزن ID حقيقي في DB)
                    // يمكن استخدام storeId = "1" إذا كنت قد أنشأته في AppDatabase Seeding
                    String finalStoreId = (storeId != null) ? storeId : "DEFAULT_STORE";

                    StockBalance balance = new StockBalance(product.id, finalStoreId, openingStock);
                    stockDao.insert(balance);
                }
                statusMessage.postValue("ADDED");
            } else {
                normalizeProductForeignKeys(product);
                    productDao.update(product);
                statusMessage.postValue("UPDATED");
            }
        });
    }
    public void saveOrUpdateProduct(Product product, double openingStock, String storeId, boolean isEditMode) {
        executor.execute(() -> {
            try {
                if (!isEditMode) {
                    // التحقق من الباركود
                    if (product.barcode != null && !product.barcode.isEmpty()) {
                        if (productDao.checkBarcodeExists(product.barcode) > 0) {
                            statusMessage.postValue(getApplication().getString(R.string.err_barcode_exists));
                            return;
                        }
                    }
                    normalizeProductForeignKeys(product);
                    productDao.insert(product);

                    // إضافة الرصيد الافتتاحي (فقط إذا وجد رصيد)
                    if (openingStock > 0) {
                        String targetStoreId = storeId;

                        // 1. إذا كان الـ ID المرسل وهمياً أو فارغاً، نجلب مخزناً حقيقياً
                        if (targetStoreId == null || targetStoreId.equals("DEFAULT_STORE_ID") || targetStoreId.equals("MAIN_STORE_UUID")) {
                            List<Store> stores = storeDao.getAllStoresSync(); // نحتاج دالة Sync في StoreDao
                            if (!stores.isEmpty()) {
                                targetStoreId = stores.get(0).id;
                            } else {
                                // لا يوجد مخازن! ننشئ واحداً للطوارئ
                                Store newStore = new Store();
                                newStore.name = getApplication().getString(R.string.seed_main_store_name);
                                newStore.location = getApplication().getString(R.string.seed_main_store_location);
                                storeDao.insert(newStore);
                                targetStoreId = newStore.id;
                            }
                        }

                        // الآن targetStoreId حقيقي 100%
                        StockBalance balance = new StockBalance(product.id, targetStoreId, openingStock);
                        stockDao.insert(balance);
                        repository.getAccountingEngine().recordOpeningStockSync(product.id, targetStoreId, openingStock, product.costPrice, null);
                    }
                    statusMessage.postValue("ADDED");
                } else {
                    normalizeProductForeignKeys(product);
                    productDao.update(product);
                    statusMessage.postValue("UPDATED");
                }
            } catch (Exception e) {
                e.printStackTrace();
                statusMessage.postValue("ERROR: " + e.getMessage());
            }
        });
    }
    // --- الدوال التي كانت مفقودة وتسبب خطأ في شاشة إضافة صنف ---
    public LiveData<List<Store>> getAllStores() {
        return repository.getAllStores();
    }

    public LiveData<List<Partner>> getAllSuppliers() {
        return repository.getAllSuppliers();
    }
    // دالة حفظ ذكية (إضافة أو تعديل)
    public void saveOrUpdateProduct1(Product product, double openingStock, String storeId, boolean isEditMode) {
        executor.execute(() -> {
            if (!isEditMode) {
                // وضع الإضافة: التحقق من الباركود
                if (product.barcode != null && !product.barcode.isEmpty()) {
                    if (productDao.checkBarcodeExists(product.barcode) > 0) {
                        statusMessage.postValue(getApplication().getString(R.string.err_barcode_exists));
                        return;
                    }
                }
                normalizeProductForeignKeys(product);
                    productDao.insert(product);

                // إضافة رصيد افتتاحي فقط عند الإنشاء الجديد
                if (openingStock > 0 && storeId != null) {
                    StockBalance balance = new StockBalance(product.id, storeId, openingStock);
                    stockDao.insert(balance);
                }
                statusMessage.postValue("ADDED");
            } else {
                // وضع التعديل
                normalizeProductForeignKeys(product);
                    productDao.update(product);
                // لا نعدل الرصيد من هنا، الرصيد يعدل عبر فواتير أو تسوية جردية
                statusMessage.postValue("UPDATED");
            }
        });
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
