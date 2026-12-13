package com.hpp.accountantpro.ui.partners;

import com.hpp.accountantpro.ui.base.BasicActivity;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.databinding.ActivityAddPartnerBinding;

public class AddPartnerActivity extends BasicActivity {

    private ActivityAddPartnerBinding binding;
    private PartnersViewModel viewModel;
    private boolean isEditMode = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAddPartnerBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(PartnersViewModel.class);

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.title_add_partner), R.drawable.ic_back_arrow, null);

        setupTypeSpinner();

        binding.btnSave.setOnClickListener(v -> savePartner());
    }

    private void setupTypeSpinner() {
        String[] types = {getString(R.string.partner_option_customer), getString(R.string.partner_option_supplier)};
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
        String type = typeSelection.equals(getString(R.string.partner_option_customer)) ? "CUSTOMER" : "SUPPLIER";

        if (name.isEmpty()) {
            binding.etName.setError(getString(R.string.err_required));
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

        Toast.makeText(this, getString(R.string.msg_saved_successfully), Toast.LENGTH_SHORT).show();
        finish();
    }
}