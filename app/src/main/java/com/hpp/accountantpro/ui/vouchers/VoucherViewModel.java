package com.hpp.accountantpro.ui.vouchers;

import android.app.Application;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.entities.Voucher;
import com.hpp.accountantpro.utils.SessionManager;
import java.util.List;

public class VoucherViewModel extends AndroidViewModel {

    private final AppRepository repository;
    private final MutableLiveData<String> voucherType = new MutableLiveData<>("RECEIPT");
    private final MutableLiveData<String> toastMessage = new MutableLiveData<>();

    public VoucherViewModel(Application application) {
        super(application);
        repository = AppRepository.getInstance(application);
    }

    public void setVoucherType(String type) { voucherType.setValue(type); }
    public LiveData<String> getVoucherType() { return voucherType; }
    public LiveData<String> getToastMessage() { return toastMessage; }

    public LiveData<List<Box>> getAllBoxes() { return repository.getAllBoxes(); }
    public LiveData<List<Partner>> getAllPartners() { return repository.getAllPartners(); }
    public LiveData<List<Account>> getAllAccounts() { return repository.getAllAccounts(); }

    public void saveVoucher(double amount, String boxId, String partnerId, String accountId, String desc) {
        User user = SessionManager.getInstance(getApplication()).getCurrentUser();
        String type = voucherType.getValue();
        if (type == null) type = "RECEIPT";

        if ("RECEIPT".equals(type) && user != null && !user.canCreateReceipt && !user.isSuperAdmin) {
            toastMessage.setValue(getApplication().getString(R.string.err_no_receipt_permission));
            return;
        }
        if ("PAYMENT".equals(type) && user != null && !user.canCreatePayment && !user.isSuperAdmin) {
            toastMessage.setValue(getApplication().getString(R.string.err_no_payment_permission));
            return;
        }
        if ((partnerId == null || partnerId.trim().isEmpty()) && (accountId == null || accountId.trim().isEmpty())) {
            toastMessage.setValue(getApplication().getString(R.string.err_invalid_voucher_counterpart));
            return;
        }

        Voucher v = new Voucher();
        v.type = type;
        v.amount = amount;
        v.currencyAmount = amount;
        v.exchangeRate = 1.0;
        v.boxId = boxId;
        v.partnerId = partnerId;
        v.accountId = accountId;
        v.userId = user != null ? user.id : null;
        v.description = desc;
        // الترقيم التسلسلي الرسمي (RV-YYYY-0001 / PV-YYYY-0001) يُولَّد آلياً في AccountingEngine
        v.voucherNumber = null;

        repository.createVoucher(
                v,
                () -> toastMessage.postValue(getApplication().getString(R.string.msg_saved_successfully)),
                err -> toastMessage.postValue(getApplication().getString(R.string.err_generic, err))
        );
    }
}
