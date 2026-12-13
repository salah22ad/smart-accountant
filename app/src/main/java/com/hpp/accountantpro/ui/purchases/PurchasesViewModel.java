package com.hpp.accountantpro.ui.purchases;

import com.hpp.accountantpro.R;
import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.enums.InvoiceStatus;
import com.hpp.accountantpro.data.enums.InvoiceType;
import com.hpp.accountantpro.data.enums.PartnerType;
import com.hpp.accountantpro.utils.SessionManager;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PurchasesViewModel extends AndroidViewModel {

    private final AppRepository repository;
    private final User currentUser;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final MutableLiveData<String> toastMessage = new MutableLiveData<>();

    // الفلاتر
    private final MutableLiveData<FilterParams> filterParams = new MutableLiveData<>();
    private final LiveData<List<InvoiceHeader>> invoicesList;

    public PurchasesViewModel(@NonNull Application application) {
        super(application);
        repository = new AppRepository(application);
        currentUser = SessionManager.getInstance(application).getCurrentUser();

        // التهيئة الافتراضية للفلاتر (عرض الكل)
        filterParams.setValue(new FilterParams(0, 0, null));

        // ربط القائمة بالفلاتر
        invoicesList = Transformations.switchMap(filterParams, params -> {
            if (params.from == 0 && params.supplierId == null) {
                // عرض المسودات فقط افتراضياً أو الكل حسب الحاجة
                return repository.getDraftInvoicesByType(InvoiceType.PURCHASE.name());
            } else {
                return repository.getDraftInvoicesByType(InvoiceType.PURCHASE.name());
//            return repository.getInvoicesByFilter(InvoiceType.PURCHASE.name(), params.from, params.to, params.supplierId);
            }
        });
    }

    public LiveData<List<InvoiceHeader>> getInvoices() { return invoicesList; }
    public LiveData<String> getToastMessage() { return toastMessage; }

//    public LiveData<List<Partner>> getSuppliers() {
//        return repository.getPartnersByType(PartnerType.SUPPLIER.name());
//    }

    // --- العمليات ---

    public void applyFilters(long from, long to, String supplierId) {
        filterParams.setValue(new FilterParams(from, to, supplierId));
    }

    public void createNewInvoice() {
        if (!currentUser.canAddPurchaseInvoice && !currentUser.isSuperAdmin) {
            toastMessage.setValue(getApplication().getString(R.string.err_no_create_purchase_permission));
            return;
        }

        InvoiceHeader header = new InvoiceHeader();
        header.type = InvoiceType.PURCHASE.name();
        header.status = InvoiceStatus.DRAFT.name();
        header.invoiceNumber = "PUR-" + System.currentTimeMillis(); // يفضل استبداله بـ Sequence من DB
        header.userId = currentUser.id;
        header.date = System.currentTimeMillis();

        repository.insertInvoiceHeader(header, null);
    }

    // ترحيل الفاتورة (أخطر عملية)
    public void postInvoice(String invoiceId, String boxId, boolean isCash) {
        executor.execute(() -> {
            // 1. جلب تفاصيل الفاتورة
            // List<InvoiceDetail> items = invoiceDao.getDetailsSync(invoiceId);

            // 2. تحديث المخزون (زيادة) + تحديث متوسط التكلفة
            // for (item : items) {
            //    stockDao.increaseStock(item.productId, item.storeId, item.quantity);
            //    // معادلة متوسط التكلفة: ((OldQty * OldCost) + (NewQty * NewCost)) / (OldQty + NewQty)
            //    productDao.updateCostPrice(...)
            // }

            // 3. التأثير المالي
            if (isCash) {
                // خصم من الصندوق (Box)
                // boxDao.withdraw(boxId, totalAmount);
            } else {
                // إضافة دين على المورد (Partner Balance)
                // partnerDao.updateBalance(partnerId, totalAmount);
            }

            // 4. تغيير الحالة
            // invoiceDao.updateStatus(invoiceId, InvoiceStatus.POSTED.name());

            toastMessage.postValue(getApplication().getString(R.string.msg_purchase_posted));
        });
    }

    // كلاس مساعد للفلاتر
    static class FilterParams {
        long from, to;
        String supplierId;
        FilterParams(long f, long t, String s) { from = f; to = t; supplierId = s; }
    }
}