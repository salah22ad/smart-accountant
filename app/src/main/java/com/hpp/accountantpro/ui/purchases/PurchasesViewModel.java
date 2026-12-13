package com.hpp.accountantpro.ui.purchases;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Transformations;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.enums.InvoiceStatus;
import com.hpp.accountantpro.data.enums.InvoiceType;
import com.hpp.accountantpro.utils.SessionManager;

import java.util.List;
import java.util.Locale;

public class PurchasesViewModel extends AndroidViewModel {

    private final AppRepository repository;
    private final User currentUser;
    private final MutableLiveData<String> toastMessage = new MutableLiveData<>();
    private final MutableLiveData<FilterParams> filterParams = new MutableLiveData<>();
    private final LiveData<List<InvoiceHeader>> invoicesList;

    public PurchasesViewModel(@NonNull Application application) {
        super(application);
        repository = new AppRepository(application);
        currentUser = SessionManager.getInstance(application).getCurrentUser();

        filterParams.setValue(new FilterParams(0, 0, null));

        invoicesList = Transformations.switchMap(filterParams, params ->
                repository.getDraftInvoicesByType(InvoiceType.PURCHASE.name())
        );
    }

    public LiveData<List<InvoiceHeader>> getInvoices() { return invoicesList; }
    public LiveData<String> getToastMessage() { return toastMessage; }
    public LiveData<List<Partner>> getSuppliers() { return repository.getAllSuppliers(); }

    public void applyFilters(long from, long to, String supplierId) {
        filterParams.setValue(new FilterParams(from, to, supplierId));
    }

    public void createNewInvoice() {
        if (currentUser != null && !currentUser.canAddPurchaseInvoice && !currentUser.isSuperAdmin) {
            toastMessage.setValue(getApplication().getString(R.string.err_no_create_purchase_permission));
            return;
        }

        InvoiceHeader header = new InvoiceHeader();
        header.type = InvoiceType.PURCHASE.name();
        header.status = InvoiceStatus.DRAFT.name();
        header.paymentType = "CASH";
        header.invoiceNumber = String.format(Locale.US, "DRAFT-P%04d", System.currentTimeMillis() % 10000);
        header.userId = currentUser != null ? currentUser.id : null;
        header.date = System.currentTimeMillis();

        repository.insertInvoiceHeader(header, null);
    }

    public void postInvoice(String invoiceId, String boxId, boolean isCash) {
        postInvoice(invoiceId, boxId, isCash, 0.0, 0.0, 1.0, null, "");
    }

    public void postInvoice(String invoiceId, String boxId, boolean isCash,
                            double paidAmountLocal, double foreignAmount,
                            double exchangeRate, String currencySymbol, String note) {
        repository.processPurchasePosting(
                invoiceId,
                boxId,
                isCash,
                paidAmountLocal,
                foreignAmount,
                exchangeRate,
                currencySymbol,
                note,
                () -> toastMessage.postValue(getApplication().getString(R.string.msg_purchase_posted)),
                err -> toastMessage.postValue(getApplication().getString(R.string.err_generic, err))
        );
    }

    static class FilterParams {
        long from, to;
        String supplierId;
        FilterParams(long f, long t, String s) { from = f; to = t; supplierId = s; }
    }
}
