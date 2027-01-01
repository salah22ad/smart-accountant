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
import com.hpp.accountantpro.data.models.BarcodeMatch;
import com.hpp.accountantpro.data.models.ProductWithStock;
import com.hpp.accountantpro.utils.UnitConversionHelper;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.utils.PdfReportManager;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.ThermalPrinterManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

import androidx.annotation.Nullable;
public class SalesViewModel extends AndroidViewModel {

    private final AppRepository repository;
    private final AppDatabase db;
    public final User currentUser;
    private final PrefsManager prefs;
    private final BoxDao boxDao;
    private final PriceBook prices;
    @Override protected void onCleared(){
        prices.close();
        super.onCleared();
    }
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
        repository = AppRepository.getInstance(application);
        db = AppDatabase.getDatabase(application);
        currentUser = SessionManager.getInstance(application).getCurrentUser();
        prefs = PrefsManager.getInstance(application);
        boxDao = db.boxDao();
        prices=new PriceBook(application);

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

    boolean quotationMode;
    private boolean visibleDraft(InvoiceHeader h){
        boolean quote=h.invoiceNumber!=null && h.invoiceNumber.startsWith("TMP-SAL-Q-");
        return quotationMode==quote && (!quote || (currentUser!=null && java.util.Objects.equals(h.userId,currentUser.id)));
    }
    public LiveData<List<InvoiceHeader>> getOpenInvoicesList() {
        return androidx.lifecycle.Transformations.map(openInvoicesList,source->{
            List<InvoiceHeader> visible=new java.util.ArrayList<>();
            if(source!=null) for(InvoiceHeader h:source) if(visibleDraft(h))visible.add(h);
            return visible;
        });
    }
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
                int openCount=0;
                if(drafts!=null)for(InvoiceHeader h:drafts)if(visibleDraft(h))openCount++;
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
                // G1-01: بادئة مسودة صريحة حتى لا تُحفظ الفاتورة بالرقم المؤقت عند الترحيل
                header.invoiceNumber = String.format(Locale.US,
                        isPurchase ? "TMP-PUR-%04d" : quotationMode?"TMP-SAL-Q-%04d":"TMP-SAL-%04d",
                        System.currentTimeMillis() % 10000);
                header.date = System.currentTimeMillis();
                header.userId = resolveValidUserIdSync();
                if(quotationMode && header.userId==null){toastMessage.postValue(getApplication().getString(R.string.err_no_permission));return;}
                header.boxId = resolveDefaultBoxIdSync();
                // G1-09: تعبئة عملة الفاتورة (الأساس) وسعر الصرف منذ إنشاء المسودة
                com.hpp.accountantpro.data.entities.Currency base = db.currencyDao().getBaseCurrencySync();
                header.currencyId = base != null ? base.id : null;
                header.exchangeRate = 1.0;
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

    /** الصندوق الافتراضي الموحد (G1-20): صندوق الموظف ← تفضيلات الجهاز ← أول صندوق نشط */
    private String resolveDefaultBoxIdSync() {
        if (com.hpp.accountantpro.utils.DrawerPolicy.dedicated(currentUser)) {
            List<Box> mine = com.hpp.accountantpro.utils.DrawerPolicy.visible(currentUser, boxDao.getAllActiveBoxesSync());
            return mine.isEmpty() ? null : mine.get(0).id;
        }
        if (currentUser != null && currentUser.defaultBoxId != null && !currentUser.defaultBoxId.trim().isEmpty()) {
            Box b = boxDao.getBoxByIdSync(currentUser.defaultBoxId);
            if (b != null && !b.isDeleted) return b.id;
        }
        String prefBoxId = prefs.getString(PrefsManager.KEY_DEFAULT_BOX_ID, "");
        if (prefBoxId != null && !prefBoxId.trim().isEmpty()) {
            Box b = boxDao.getBoxByIdSync(prefBoxId);
            if (b != null && !b.isDeleted) return b.id;
        }
        return repository.getDefaultBoxIdSync();
    }

    private String resolveValidUserIdSync() {
        if (currentUser == null || currentUser.id == null) return null;
        User u = db.userDao().getUserByIdSync(currentUser.id);
        return u != null ? u.id : null;
    }

    private String resolveValidStoreIdSync(String candidateStoreId) {
        List<Store> stores = db.storeDao().getAllStoresSync();
        if (candidateStoreId != null && !candidateStoreId.trim().isEmpty()
                && !"DEFAULT".equals(candidateStoreId)
                && !"DEFAULT_STORE_ID".equals(candidateStoreId)
                && !"MAIN_STORE_UUID".equals(candidateStoreId)
                && stores != null) {
            for (Store s : stores) {
                if (s != null && candidateStoreId.equals(s.id)) {
                    return candidateStoreId;
                }
            }
        }
        if (stores != null && !stores.isEmpty()) {
            return stores.get(0).id;
        }
        Store mainStore = new Store();
        mainStore.name = getApplication().getString(R.string.seed_main_store_name);
        mainStore.location = getApplication().getString(R.string.seed_main_store_location);
        db.storeDao().insert(mainStore);
        return mainStore.id;
    }

    public void setDueDate(String id, Long ms) {
        com.hpp.accountantpro.utils.AppExecutors.get().io().execute(() -> db.invoiceDao().updateDueDateSync(id, ms));
    }

    public void setInvoiceDate(String headerId, long ms){
        com.hpp.accountantpro.utils.AppExecutors.get().io().execute(() -> db.invoiceDao().updateDateSync(headerId, ms));
    }

    private SellingPrice suggestedPrice(InvoiceHeader h, Product product, ProductUnit unit, double fallback) {
        if (h == null || !InvoiceType.SALES.name().equals(h.type)) return SellingPrice.retail(fallback);
        String unitId=unit==null?null:unit.id;
        double factor=unit==null || unit.conversionFactor<=0?1:unit.conversionFactor;
        boolean hasCustomer=h.partnerId!=null && !h.partnerId.trim().isEmpty();
        var customer=hasCustomer?db.partnerDao().getPartnerByIdSync(h.partnerId):null;
        double wholesale=0;
        if(customer!=null && !customer.isDeleted && customer.wholesale && !"SUPPLIER".equals(customer.type)){
            wholesale=unit==null?product.sellPriceWholesale:unit.sellPriceWholesale;
        }
        double[] special=customer==null || customer.isDeleted || "SUPPLIER".equals(customer.type)?new double[2]:
                prices.lookup(h.partnerId,PriceBook.item(product.id,unitId,factor,h.currencyId));
        return SellingPrice.choose(fallback,wholesale,special,PriceSettings.priority(prefs),
                ()->hasCustomer && prefs.getBoolean(PrefsManager.LAST_CUSTOMER_PRICE,false)
                        ?db.invoiceDao().lastSalePrice(product.id,unitId,h.currencyId,h.id,h.partnerId,factor):null,
                ()->prefs.getBoolean(PrefsManager.LAST_PRODUCT_PRICE,false)
                        ?db.invoiceDao().lastSalePrice(product.id,unitId,h.currencyId,h.id,null,factor):null);
    }

    void previewPrice(Product product, ProductUnit unit, double fallback, java.util.function.Consumer<SellingPrice> show) {
        String invoice = activeInvoiceId.getValue();
        executor.execute(() -> {
            SellingPrice result = suggestedPrice(db.invoiceDao().getInvoiceHeaderByIdSync(invoice),product,unit,fallback);
            new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> show.accept(result));
        });
    }

    public void addProductToInvoice(Product product, double quantity) {
        addProductToInvoiceInternal(product, quantity, null, -1.0, true);
    }

    public void addProductToInvoiceWithUnit(Product product, double quantity,
                                            @androidx.annotation.Nullable ProductUnit chosenUnit,
                                            double customPriceOverride) {
        addProductToInvoiceInternal(product, quantity, chosenUnit, customPriceOverride, false);
    }

    private void addProductToInvoiceInternal(Product product, double quantity,
                                             @androidx.annotation.Nullable ProductUnit chosenUnit,
                                             double customPriceOverride,
                                             boolean autoPickDefaultPurchaseUnit) {
        addWithLot(product,quantity,chosenUnit,customPriceOverride,autoPickDefaultPurchaseUnit,null,null);
    }

    void addWithLot(Product product,double quantity,ProductUnit chosenUnit,double customPriceOverride,
                    boolean autoPickDefaultPurchaseUnit,String lotCode,String lotExpiry) {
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

                ProductUnit effectiveUnit = chosenUnit;
                if (effectiveUnit == null && isPurchase && autoPickDefaultPurchaseUnit) {
                    effectiveUnit = repository.getDefaultPurchaseUnitSync(product.id);
                }

                String unitId = effectiveUnit != null ? effectiveUnit.id : null;
                double factor = (effectiveUnit != null && effectiveUnit.conversionFactor > 0.0)
                        ? effectiveUnit.conversionFactor : 1.0;
                String unitName = (effectiveUnit != null && effectiveUnit.unitName != null && !effectiveUnit.unitName.trim().isEmpty())
                        ? effectiveUnit.unitName.trim()
                        : (product.unitName != null && !product.unitName.trim().isEmpty()
                            ? product.unitName.trim()
                            : getApplication().getString(R.string.piece));

                InvoiceDetail existing = db.invoiceDao().getDetailByProductAndUnitSync(invoiceId, product.id, unitId);
                if(lotCode!=null && (!isPurchase || "SERVICE".equals(product.type)))return;
                if(existing!=null && (!java.util.Objects.equals(existing.lotCode,lotCode)
                        || !java.util.Objects.equals(existing.lotExpiry,lotExpiry))){
                    toastMessage.postValue(getApplication().getString(R.string.lot_conflict));
                    return;
                }
                double newLineQty = (existing != null) ? (existing.quantity + quantity) : quantity;

                if (!isPurchase) {
                    boolean allowNegative = prefs.getBoolean(PrefsManager.KEY_ALLOW_NEGATIVE_STOCK, false);
                    double currentStockBase = repository.checkStockQuantity(product.id, validStoreId);
                    double alreadyInInvoiceBase = computeProductBaseQtyInInvoiceSync(invoiceId, product.id, null);
                    double requiredBase = alreadyInInvoiceBase + UnitConversionHelper.toBaseQuantity(quantity, factor);
                    if (!allowNegative && !"SERVICE".equals(product.type) && requiredBase > currentStockBase + 0.0001) {
                        toastMessage.postValue(getApplication().getString(R.string.err_insufficient_stock_balance,
                                UnitConversionHelper.formatQty(currentStockBase)));
                        eventMessage.postValue("STOCK_ERROR");
                        return;
                    }
                }

                double unitPrice;
                if (customPriceOverride >= 0.0) {
                    unitPrice = customPriceOverride;
                } else if (effectiveUnit != null) {
                    if (isPurchase) {
                        unitPrice = effectiveUnit.costPrice > 0.0
                                ? effectiveUnit.costPrice
                                : (product.costPrice > 0.0
                                    ? Math.round(product.costPrice * factor * 100.0) / 100.0
                                    : effectiveUnit.sellPriceRetail);
                    } else {
                        unitPrice = effectiveUnit.sellPriceRetail > 0.0
                                ? effectiveUnit.sellPriceRetail
                                : UnitConversionHelper.suggestUnitPrice(product.sellPriceRetail, factor);
                    }
                } else {
                    unitPrice = isPurchase
                            ? (product.costPrice > 0.0 ? product.costPrice : product.sellPriceRetail)
                            : product.sellPriceRetail;
                }

                if (!isPurchase && customPriceOverride < 0) {
                    unitPrice = suggestedPrice(header, product, effectiveUnit, unitPrice).amount;
                }

                double unitCostForLine = isPurchase ? unitPrice : (Math.round(product.costPrice * factor * 10000.0) / 10000.0);

                if (!isPurchase) {
                    boolean preventBelowCost = prefs.getBoolean(PrefsManager.KEY_PREVENT_SELL_BELOW_COST, false);
                    if (com.hpp.accountantpro.utils.PosGuardHelper.isSellingBelowCostBlocked(preventBelowCost, unitPrice, unitCostForLine)) {
                        toastMessage.postValue(getApplication().getString(R.string.err_sell_below_cost_fmt,
                                String.format(Locale.US, "%,.2f", unitCostForLine)));
                        eventMessage.postValue("STOCK_ERROR");
                        return;
                    }
                }

                if (existing != null) {
                    existing.quantity = newLineQty;
                    existing.price = unitPrice;
                    existing.costPrice = unitCostForLine;
                    existing.unitName = unitName;
                    existing.unitId = unitId;
                    existing.conversionFactor = factor;
                    existing.total = Math.round(existing.quantity * existing.price * 100.0) / 100.0;
                    db.invoiceDao().updateDetail(existing);
                } else {
                    InvoiceDetail detail = new InvoiceDetail();
                    detail.lotCode=lotCode;
                    detail.lotExpiry=lotExpiry;
                    detail.invoiceId = invoiceId;
                    detail.productId = product.id;
                    detail.storeId = validStoreId;
                    detail.quantity = quantity;
                    detail.price = unitPrice;
                    detail.costPrice = unitCostForLine;
                    detail.unitName = unitName;
                    detail.unitId = unitId;
                    detail.conversionFactor = factor;
                    detail.total = Math.round(quantity * detail.price * 100.0) / 100.0;
                    db.invoiceDao().insertDetail(detail);
                }
                db.invoiceDao().updateInvoiceTotal(invoiceId);
                eventMessage.postValue("BEEP");
                toastMessage.postValue(getApplication().getString(R.string.msg_item_added,
                        product.name + " (" + unitName + ")"));
            } catch (Exception e) {
                e.printStackTrace();
                toastMessage.postValue(getApplication().getString(R.string.err_generic, e.getMessage()));
            }
        });
    }

    private double computeProductBaseQtyInInvoiceSync(String invoiceId, String productId,
                                                      @androidx.annotation.Nullable String excludeDetailId) {
        List<InvoiceDetailItem> lines = db.invoiceDao().getInvoiceDetailsSync(invoiceId);
        double totalBase = 0.0;
        if (lines != null) {
            for (InvoiceDetailItem l : lines) {
                if (!productId.equals(l.productId)) continue;
                if (excludeDetailId != null && excludeDetailId.equals(l.id)) continue;
                double f = l.conversionFactor > 0.0 ? l.conversionFactor : 1.0;
                totalBase += UnitConversionHelper.toBaseQuantity(l.quantity, f);
            }
        }
        return totalBase;
    }

    public void addProductByBarcode(String rawBarcode) {
        if (rawBarcode == null || rawBarcode.trim().isEmpty()) return;
        executor.execute(() -> {
            String code = rawBarcode.trim();
            BarcodeMatch match = repository.findProductByBarcodeSync(code);
            if (match != null) {
                addProductToInvoiceWithUnit(match.product, 1.0, match.matchedUnit, -1.0);
                return;
            }
            List<Product> results = db.productDao().searchProductsSync(code);
            if (results != null && !results.isEmpty()) {
                addProductToInvoice(results.get(0), 1.0);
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
            double factor = item.conversionFactor > 0.0 ? item.conversionFactor : 1.0;

            if (!isPurchase && change > 0) {
                String validStoreId = resolveValidStoreIdSync(item.storeId);
                double stockBase = repository.checkStockQuantity(item.productId, validStoreId);
                double otherBase = computeProductBaseQtyInInvoiceSync(item.invoiceId, item.productId, item.id);
                double neededBase = otherBase + UnitConversionHelper.toBaseQuantity(newQty, factor);
                boolean allowNeg = prefs.getBoolean(PrefsManager.KEY_ALLOW_NEGATIVE_STOCK, false);
                Product p = db.productDao().getProductByIdSync(item.productId);
                if (!allowNeg && (p == null || !"SERVICE".equals(p.type)) && neededBase > stockBase + 0.0001) {
                    toastMessage.postValue(getApplication().getString(R.string.err_insufficient_stock_balance,
                            UnitConversionHelper.formatQty(stockBase)));
                    eventMessage.postValue("STOCK_ERROR");
                    return;
                }
            }
            repository.updateDetailQuantity(item.id, newQty);
            eventMessage.postValue("CLICK");
        });
    }

    public void switchInvoiceItemUnit(InvoiceDetailItem item, @androidx.annotation.Nullable ProductUnit targetUnit) {
        if (item == null) return;
        executor.execute(() -> {
            try {
                InvoiceHeader header = db.invoiceDao().getInvoiceHeaderByIdSync(item.invoiceId);
                if (header == null || InvoiceStatus.POSTED.name().equals(header.status)) return;
                InvoiceDetail detail = db.invoiceDao().getDetailByIdSync(item.id);
                Product product = db.productDao().getProductByIdSync(item.productId);
                if (detail == null || product == null) return;

                boolean isPurchase = InvoiceType.PURCHASE.name().equals(header.type);
                String newUnitId = targetUnit != null ? targetUnit.id : null;
                double newFactor = (targetUnit != null && targetUnit.conversionFactor > 0.0)
                        ? targetUnit.conversionFactor : 1.0;
                String newUnitName = (targetUnit != null && targetUnit.unitName != null && !targetUnit.unitName.trim().isEmpty())
                        ? targetUnit.unitName.trim()
                        : (product.unitName != null && !product.unitName.trim().isEmpty()
                            ? product.unitName.trim()
                            : getApplication().getString(R.string.piece));

                if (!isPurchase) {
                    boolean allowNeg = prefs.getBoolean(PrefsManager.KEY_ALLOW_NEGATIVE_STOCK, false);
                    String validStoreId = resolveValidStoreIdSync(detail.storeId);
                    double stockBase = repository.checkStockQuantity(product.id, validStoreId);
                    double otherBase = computeProductBaseQtyInInvoiceSync(item.invoiceId, product.id, detail.id);
                    double neededBase = otherBase + UnitConversionHelper.toBaseQuantity(detail.quantity, newFactor);
                    if (!allowNeg && !"SERVICE".equals(product.type) && neededBase > stockBase + 0.0001) {
                        toastMessage.postValue(getApplication().getString(R.string.err_insufficient_stock_balance,
                                UnitConversionHelper.formatQty(stockBase)));
                        eventMessage.postValue("STOCK_ERROR");
                        return;
                    }
                }

                double newPrice;
                if (targetUnit != null) {
                    if (isPurchase) {
                        newPrice = targetUnit.costPrice > 0.0
                                ? targetUnit.costPrice
                                : (product.costPrice > 0.0
                                    ? Math.round(product.costPrice * newFactor * 100.0) / 100.0
                                    : targetUnit.sellPriceRetail);
                    } else {
                        newPrice = targetUnit.sellPriceRetail > 0.0
                                ? targetUnit.sellPriceRetail
                                : UnitConversionHelper.suggestUnitPrice(product.sellPriceRetail, newFactor);
                    }
                } else {
                    newPrice = isPurchase
                            ? (product.costPrice > 0.0 ? product.costPrice : product.sellPriceRetail)
                            : product.sellPriceRetail;
                }

                if(!isPurchase) newPrice=suggestedPrice(header,product,targetUnit,newPrice).amount;
                double newCost = isPurchase ? newPrice : (Math.round(product.costPrice * newFactor * 10000.0) / 10000.0);
                if (!isPurchase) {
                    boolean preventBelowCost = prefs.getBoolean(PrefsManager.KEY_PREVENT_SELL_BELOW_COST, false);
                    if (com.hpp.accountantpro.utils.PosGuardHelper.isSellingBelowCostBlocked(preventBelowCost, newPrice, newCost)) {
                        toastMessage.postValue(getApplication().getString(R.string.err_sell_below_cost_fmt,
                                String.format(Locale.US, "%,.2f", newCost)));
                        eventMessage.postValue("STOCK_ERROR");
                        return;
                    }
                }

                InvoiceDetail sameUnitOther = db.invoiceDao().getDetailByProductAndUnitSync(item.invoiceId, product.id, newUnitId);
                if (sameUnitOther != null && !sameUnitOther.id.equals(detail.id)) {
                    if(!java.util.Objects.equals(sameUnitOther.lotCode,detail.lotCode)
                            || !java.util.Objects.equals(sameUnitOther.lotExpiry,detail.lotExpiry)){
                        toastMessage.postValue(getApplication().getString(R.string.lot_conflict));
                        return;
                    }
                    sameUnitOther.quantity += detail.quantity;
                    sameUnitOther.total = Math.round(sameUnitOther.quantity * sameUnitOther.price * 100.0) / 100.0;
                    db.invoiceDao().updateDetail(sameUnitOther);
                    db.invoiceDao().deleteDetailById(detail.id);
                } else {
                    detail.unitId = newUnitId;
                    detail.unitName = newUnitName;
                    detail.conversionFactor = newFactor;
                    detail.price = newPrice;
                    detail.costPrice = newCost;
                    detail.total = Math.round(detail.quantity * detail.price * 100.0) / 100.0;
                    db.invoiceDao().updateDetail(detail);
                }
                db.invoiceDao().updateInvoiceTotal(item.invoiceId);
                eventMessage.postValue("CLICK");
                toastMessage.postValue(getApplication().getString(R.string.msg_unit_switched_fmt, newUnitName));
            } catch (Exception e) {
                e.printStackTrace();
                toastMessage.postValue(getApplication().getString(R.string.err_generic, e.getMessage()));
            }
        });
    }

    public void loadAllProductUnitsMapAsync(Consumer<Map<String, List<ProductUnit>>> callback) {
        if (callback == null) return;
        executor.execute(() -> {
            List<ProductUnit> all = repository.getAllActiveUnitsSync();
            Map<String, List<ProductUnit>> map = new HashMap<>();
            if (all != null) {
                for (ProductUnit u : all) {
                    List<ProductUnit> list = map.get(u.productId);
                    if (list == null) {
                        list = new ArrayList<>();
                        map.put(u.productId, list);
                    }
                    list.add(u);
                }
            }
            callback.accept(map);
        });
    }

    public void loadProductAndUnitsAsync(String productId, java.util.function.BiConsumer<Product, List<ProductUnit>> callback) {
        if (callback == null || productId == null) return;
        executor.execute(() -> {
            Product p = db.productDao().getProductByIdSync(productId);
            List<ProductUnit> units = repository.getUnitsForProductSync(productId);
            callback.accept(p, units != null ? units : new ArrayList<>());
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
                            && (quotationMode || !InvoiceType.SALES.name().equals(header.type)
                                || currentUser==null || !currentUser.canApplyDiscount || discountAmount>subTotal)
                            && !com.hpp.accountantpro.utils.PosGuardHelper.isDiscountAllowed(currentUser, subTotal, discountAmount)) {
                        double maxPct = (currentUser == null || currentUser.isSuperAdmin) ? 100.0 : currentUser.maxDiscountPercent;
                        toastMessage.postValue(getApplication().getString(R.string.err_discount_exceeds_limit_fmt,
                                String.format(Locale.US, "%.0f", maxPct)));
                        return;
                    }
                    // G1-19: الحقل المرجعي الوحيد discountAmount مقيّداً بين 0 و subTotal
                    double safeSub = Math.max(0.0, subTotal);
                    header.discountAmount = Math.round(Math.max(0.0, Math.min(discountAmount, safeSub)) * 100.0) / 100.0;
                }
                if(!java.util.Objects.equals(header.partnerId,partnerId) || !"CREDIT".equals(paymentType))
                    header.installmentCount=0;
                header.partnerId = partnerId;
                header.paymentType = paymentType;
                header.totalAmount = subTotal;
                header.netAmount = Math.max(0.0, subTotal - header.discountAmount + header.taxAmount);
                if ("CASH".equals(paymentType)) {
                    header.boxId = resolveDefaultBoxIdSync();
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
                header.boxId = resolveDefaultBoxIdSync();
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

            String targetBoxId = header.boxId != null ? header.boxId : resolveDefaultBoxIdSync();
            boolean isCash = "CASH".equals(header.paymentType) || header.partnerId == null;

            // G1-09: حساب المعادل بعملة الصندوق وسعره الفعلي قبل استدعاء المحرك (لا يُمرَّر المبلغ المحلي خاماً)
            double boxRate = 1.0;
            String boxSymbol = null;
            if (targetBoxId != null) {
                Box box = boxDao.getBoxByIdSync(targetBoxId);
                if (box != null && box.currencyId != null && !box.currencyId.trim().isEmpty()) {
                    com.hpp.accountantpro.data.entities.Currency c = db.currencyDao().getCurrencyByIdSync(box.currencyId);
                    if (c != null) {
                        boxRate = (!c.isBaseCurrency && c.exchangeRate > 0.0) ? c.exchangeRate : 1.0;
                        boxSymbol = (c.symbol != null && !c.symbol.trim().isEmpty()) ? c.symbol : c.code;
                    }
                }
            }
            double foreignPaid = Math.round((paidAmount / boxRate) * 100.0) / 100.0;

            if (InvoiceType.PURCHASE.name().equals(header.type)) {
                repository.processPurchasePosting(
                        invoiceId, targetBoxId, isCash, paidAmount, foreignPaid, boxRate, boxSymbol, "",
                        () -> { toastMessage.postValue(getApplication().getString(R.string.msg_purchase_posted)); previewPosted(invoiceId); },
                        err -> toastMessage.postValue(getApplication().getString(R.string.err_generic, err))
                );
            } else {
                repository.processInvoicePosting(
                        header, items, isCash, paidAmount, targetBoxId, foreignPaid, boxRate, boxSymbol, "",
                        () -> { toastMessage.postValue(getApplication().getString(R.string.msg_invoice_posted)); previewPosted(invoiceId); },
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
            double localPaid = Math.round(foreignAmount * rate * 100.0) / 100.0;

            // G1-09 ب: التحقق من عملة الصندوق المختار دون المساس بسعر الصرف المخصّص إذا طابقت العملة
            double effectiveForeign = foreignAmount;
            String effectiveSymbol = symbol;
            Box box = boxId != null ? boxDao.getBoxByIdSync(boxId) : null;
            if (box != null && box.currencyId != null && !box.currencyId.trim().isEmpty()) {
                com.hpp.accountantpro.data.entities.Currency c = db.currencyDao().getCurrencyByIdSync(box.currencyId);
                if (c != null) {
                    double boxRate = (!c.isBaseCurrency && c.exchangeRate > 0.0) ? c.exchangeRate : 1.0;
                    String boxSym = (c.symbol != null && !c.symbol.trim().isEmpty())
                            ? c.symbol
                            : (c.code != null ? c.code : "");
                    boolean hasInputSymbol = effectiveSymbol != null && !effectiveSymbol.trim().isEmpty();
                    boolean sameCurrencyBySymbol = hasInputSymbol && (
                            (c.symbol != null && effectiveSymbol.trim().equalsIgnoreCase(c.symbol.trim()))
                                    || (c.code != null && effectiveSymbol.trim().equalsIgnoreCase(c.code.trim()))
                    );
                    if (hasInputSymbol ? !sameCurrencyBySymbol : Math.abs(rate - boxRate) > 0.0001) {
                        effectiveForeign = Math.round((localPaid / boxRate) * 100.0) / 100.0;
                        rate = boxRate;
                        effectiveSymbol = boxSym;
                    } else if (!hasInputSymbol) {
                        effectiveSymbol = boxSym;
                    }
                }
            }

            if (InvoiceType.PURCHASE.name().equals(header.type)) {
                repository.processPurchasePosting(
                        invId, boxId, true, localPaid, effectiveForeign, rate, effectiveSymbol, note,
                        () -> { toastMessage.postValue(getApplication().getString(R.string.msg_purchase_posted)); previewPosted(invId); },
                        err -> toastMessage.postValue(getApplication().getString(R.string.err_generic, err))
                );
            } else {
                repository.processInvoicePosting(
                        header, items, true, localPaid, boxId, effectiveForeign, rate, effectiveSymbol, note,
                        () -> { toastMessage.postValue(getApplication().getString(R.string.msg_invoice_posted_with_voucher)); previewPosted(invId); },
                        err -> toastMessage.postValue(getApplication().getString(R.string.err_generic, err))
                );
            }
        });
    }

    public void printInvoice(String invoiceId) {
        printInvoice(invoiceId,null);
    }

    private void previewPosted(String id) {
        renderReceipt(id,null,true);
    }

    public void printInvoice(String invoiceId,Double draftPaid) {
        renderReceipt(invoiceId,draftPaid,false);
    }

    private void renderReceipt(String invoiceId,Double draftPaid,boolean postedPreview) {
        String targetId = invoiceId != null ? invoiceId : activeInvoiceId.getValue();
        if (targetId == null) return;
        executor.execute(() -> {
            InvoiceHeader header = db.invoiceDao().getInvoiceHeaderByIdSync(targetId);
            if(postedPreview && (header==null || !"POSTED".equals(header.status) || header.isDeleted ||
                    !com.hpp.accountantpro.utils.EmployeeCodeHelper.matchesOfficialDocumentNumber(header.invoiceNumber,
                            "PURCHASE".equals(header.type)?"PUR":"SAL"))) return;
            List<InvoiceDetailItem> details = db.invoiceDao().getInvoiceDetailsSync(targetId);
            if (header == null || details == null || details.isEmpty()) {
                toastMessage.postValue(getApplication().getString(R.string.msg_wait_or_empty_invoice));
                return;
            }
            String partnerName = null;
            if (header.partnerId != null && !header.partnerId.trim().isEmpty()) {
                Partner partner = db.partnerDao().getPartnerByIdSync(header.partnerId);
                if (partner != null) partnerName = partner.name;
            }
            List<Voucher> vouchers = db.voucherDao().getVouchersByInvoiceIdSync(targetId);
            Map<String, String> boxNames = new HashMap<>();
            List<Box> allBoxes = db.boxDao().getAllBoxesSync();
            if (allBoxes != null) {
                for (Box b : allBoxes) {
                    if (b != null && b.id != null) {
                        boxNames.put(b.id, b.name != null ? b.name : "");
                    }
                }
            }
            ThermalPrinterManager thermal = new ThermalPrinterManager(getApplication());
            if (thermal.isThermalConfigured()) {
                if (draftPaid!=null && "DRAFT".equals(header.status) && (vouchers==null || vouchers.isEmpty())) {
                    header.paidAmount=draftPaid;
                    header.remainingAmount=Math.max(0,header.netAmount-draftPaid);
                }
                thermal.printInvoiceReceipt(header, details, currentUser, partnerName, vouchers, boxNames,postedPreview,
                        new ThermalPrinterManager.PrintCallback() {
                            @Override public void onSuccess(String message) { toastMessage.postValue(message); }
                            @Override public void onError(String error) { toastMessage.postValue(error); }
                        });
            } else if(!postedPreview) {
                new PdfReportManager(getApplication()).printInvoice(header, details, currentUser, partnerName, vouchers, boxNames);
            }
        });
    }


    public LiveData<List<ProductWithStock>> searchProducts(String query) { return repository.searchProductsWithStock(query); }
    public LiveData<List<Partner>> getAllPartners() { return repository.getAllPartners(); }
    public LiveData<List<Partner>> getAllCustomers() { return repository.getAllCustomers(); }
    public LiveData<List<Partner>> getAllSuppliers() { return repository.getAllSuppliers(); }
    public LiveData<Partner> getPartnerById(String id) { return repository.getPartnerById(id); }
    public LiveData<List<Box>> getBoxes() { return androidx.lifecycle.Transformations.map(repository.getAllBoxes(), boxes -> com.hpp.accountantpro.utils.DrawerPolicy.visible(currentUser, boxes)); }
    public LiveData<List<Currency>> getCurrencies() { return repository.getAllCurrencies(); }
    public void createPartner(Partner partner,double debit,java.util.function.Consumer<Boolean> done) {
        repository.createPartnerWithAccount(partner,debit,done);
    }
    public boolean canChangePrice() { return currentUser == null || currentUser.canChangePrice || currentUser.isSuperAdmin; }

    public void confirmPostingMulti(@Nullable List<PaymentLeg> legs, @Nullable String note) {
        confirmPostingMulti(null, legs, note);
    }

    public void confirmPostingMulti(@Nullable String targetInvoiceId,
                                    @Nullable List<PaymentLeg> legs,
                                    @Nullable String note) {
        confirmPostingMulti(targetInvoiceId, legs, note, true);
    }

    public void confirmPostingMulti(@Nullable String targetInvoiceId,
                                    @Nullable List<PaymentLeg> legs,
                                    @Nullable String note,
                                    boolean returnChangeInCash) {
        String invId = (targetInvoiceId != null && !targetInvoiceId.trim().isEmpty())
                ? targetInvoiceId.trim()
                : activeInvoiceId.getValue();
        if (invId == null || invId.isEmpty()) return;

        executor.execute(() -> {
            InvoiceHeader header = db.invoiceDao().getInvoiceHeaderByIdSync(invId);
            if (header == null) return;
            boolean isPurchase = InvoiceType.PURCHASE.name().equals(header.type);
            int legCount = legs != null ? legs.size() : 0;

            repository.processInvoicePostingMulti(
                    invId,
                    legs,
                    note != null ? note.trim() : "",
                    returnChangeInCash,
                    () -> {
                        previewPosted(invId);
                        if (legCount > 1) {
                            int fmt = isPurchase ? R.string.msg_purchase_multi_posted_fmt : R.string.msg_multi_payment_posted_fmt;
                            toastMessage.postValue(getApplication().getString(fmt, legCount));
                        } else if (isPurchase) {
                            toastMessage.postValue(getApplication().getString(R.string.msg_purchase_posted));
                        } else if (legCount == 1) {
                            toastMessage.postValue(getApplication().getString(R.string.msg_invoice_posted_with_voucher));
                        } else {
                            toastMessage.postValue(getApplication().getString(R.string.msg_invoice_posted));
                        }
                    },
                    err -> toastMessage.postValue(getApplication().getString(R.string.err_generic, err))
            );
        });
    }
}
