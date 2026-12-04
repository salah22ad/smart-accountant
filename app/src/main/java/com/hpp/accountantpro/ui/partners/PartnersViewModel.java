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
        repository = new AppRepository(application);
    }

    public LiveData<List<Partner>> getAllPartners() {
        return repository.getAllPartners();
    }

    // دالة الحفظ الذكية (تستخدم Transaction في Repository)
    public void savePartner(Partner partner, boolean isEditMode) {
        if (isEditMode) {
            // في حالة التعديل، نحدث فقط بيانات الشريك
            // (تحديث الحساب المرتبط يتطلب منطقاً أعقد، نكتفي بتحديث بيانات الاتصال حالياً)
            // repository.updatePartner(partner); // تحتاج لإضافة updatePartner في Repo
        } else {
            // إضافة جديد -> إنشاء شريك + حساب آلياً
            repository.createPartnerWithAccount(partner.name, partner.phone, partner.type);
        }
    }
}