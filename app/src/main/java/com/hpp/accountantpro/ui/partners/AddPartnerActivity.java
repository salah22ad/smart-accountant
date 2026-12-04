package com.hpp.accountantpro.ui.partners;

import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.databinding.ActivityAddPartnerBinding;

public class AddPartnerActivity extends AppCompatActivity {

    private ActivityAddPartnerBinding binding;
    private PartnersViewModel viewModel;
    private boolean isEditMode = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAddPartnerBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(PartnersViewModel.class);

        binding.toolbar.setNavigationOnClickListener(v -> finish());
        binding.toolbar.setTitle("إضافة عميل/مورد");

        setupTypeSpinner();

        binding.btnSave.setOnClickListener(v -> savePartner());
    }

    private void setupTypeSpinner() {
        String[] types = {"عميل (Customer)", "مورد (Supplier)"};
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, types);
        binding.actType.setAdapter(adapter);
        binding.actType.setText(types[0], false); // الافتراضي عميل
    }

    private void savePartner() {
        String name = binding.etName.getText().toString().trim();
        String phone = binding.etPhone.getText().toString().trim();
        String address = binding.etAddress.getText().toString().trim();
        String tax = binding.etTaxNumber.getText().toString().trim();

        String typeSelection = binding.actType.getText().toString();
        String type = typeSelection.contains("Customer") ? "CUSTOMER" : "SUPPLIER";

        if (name.isEmpty()) {
            binding.etName.setError("مطلوب");
            return;
        }

        Partner partner = new Partner();
        partner.name = name;
        partner.phone = phone;
        partner.address = address;
        partner.taxNumber = tax;
        partner.type = type;

        // استدعاء الدالة في ViewModel التي تستدعي Repository لإنشاء الحساب والشريك معاً
        viewModel.savePartner(partner, isEditMode);

        Toast.makeText(this, "تم الحفظ بنجاح", Toast.LENGTH_SHORT).show();
        finish();
    }
}