package com.hpp.accountantpro.ui.vouchers;

import com.hpp.accountantpro.R;
import android.app.Application;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.entities.Account;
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
        repository = new AppRepository(application);
    }

    public void setVoucherType(String type) { voucherType.setValue(type); }
    public LiveData<String> getVoucherType() { return voucherType; }
    public LiveData<String> getToastMessage() { return toastMessage; }

    public LiveData<List<Partner>> getAllPartners() { return repository.getAllPartners(); }
    public LiveData<List<Account>> getAllAccounts() { return repository.getAllAccounts(); }

    public void saveVoucher(double amount, String boxId, String partnerId, String accountId, String desc) {
        User user = SessionManager.getInstance(getApplication()).getCurrentUser();
        String type = voucherType.getValue();

        // 1. التحقق من الصلاحيات
        if (type.equals("RECEIPT") && !user.canCreateReceipt && !user.isSuperAdmin) {
            toastMessage.setValue(getApplication().getString(R.string.err_no_receipt_permission));
            return;
        }
        if (type.equals("PAYMENT") && !user.canCreatePayment && !user.isSuperAdmin) {
            toastMessage.setValue(getApplication().getString(R.string.err_no_payment_permission));
            return;
        }

        // 2. إنشاء السند (UUID يتم توليده تلقائياً في Constructor)
        Voucher v = new Voucher();
        v.type = type;
        v.amount = amount;
        v.boxId = boxId;
        v.partnerId = partnerId;
        v.accountId = accountId;
        v.userId = user.id; // ربط السند بالموظف
        v.description = desc;
        v.voucherNumber = String.valueOf(System.currentTimeMillis());

//        repository.createVoucher(v);
        toastMessage.setValue(getApplication().getString(R.string.msg_saved_successfully));
    }
}