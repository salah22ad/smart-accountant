package com.hpp.accountantpro.ui.partners;

import android.app.Application;
import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.entities.Partner;
import java.util.List;

public class PartnersViewModel extends AndroidViewModel {
    private final AppRepository repository;

    public PartnersViewModel(@NonNull Application application) {
        super(application);
        repository = AppRepository.getInstance(application);
    }

    public LiveData<List<Partner>> getAllPartners() {
        return repository.getAllPartners();
    }

    public LiveData<Partner> getPartnerById(String id) {
        return repository.getPartnerById(id);
    }

    public void updatePartner(Partner partner) {
        repository.updatePartner(partner);
    }

    public void createPartner(Partner partner,double debit,java.util.function.Consumer<Boolean> done) {
        repository.createPartnerWithAccount(partner,debit,done);
    }
}
