package com.hpp.accountantpro.ui.partners;

import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Toast;
import androidx.lifecycle.ViewModelProvider;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.databinding.ActivityAddPartnerBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;

public class AddPartnerActivity extends BasicActivity {

    public static final String EXTRA_PARTNER_ID = "PARTNER_ID";

    private ActivityAddPartnerBinding binding;
    private OpeningField opening;
    private PartnersViewModel viewModel;
    private boolean isEditMode = false;
    private Partner editingPartner = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAddPartnerBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(PartnersViewModel.class);

        String partnerId = getIntent().getStringExtra(EXTRA_PARTNER_ID);
        isEditMode = partnerId != null && !partnerId.trim().isEmpty();

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(isEditMode ? R.string.title_edit_partner : R.string.title_add_partner),
                R.drawable.ic_back_arrow, null);

        setupTypeSpinner();
        var actor=com.hpp.accountantpro.utils.SessionManager.getInstance(this).getCurrentUser();
        opening=new OpeningField(binding.getRoot(),!isEditMode &&
                com.hpp.accountantpro.utils.PartnerOpening.allowed(actor),false);
        binding.creditLimitBox.setVisibility(actor!=null && actor.isSuperAdmin && !isEditMode
                ?android.view.View.VISIBLE:android.view.View.GONE);
        binding.wholesale.setEnabled(actor!=null && (actor.isSuperAdmin || actor.canChangePrice));
        binding.actType.setOnItemClickListener((parent,view,index,id)->{
            opening.defaultSide(index==1);
            binding.creditLimitBox.setVisibility(actor!=null && actor.isSuperAdmin && index!=1
                    ?android.view.View.VISIBLE:android.view.View.GONE);
            binding.wholesale.setVisibility(index==1?android.view.View.GONE:android.view.View.VISIBLE);
        });
        binding.btnSave.setEnabled(!isEditMode);

        if (isEditMode) {
            if(com.hpp.accountantpro.utils.PartnerOpening.allowed(actor))
                new ExistingOpening(this,partnerId,binding.btnLegacyOpening,actor);
            loadPartnerForEdit(partnerId);
        }

        binding.btnSave.setOnClickListener(v -> savePartner());
    }

    private void setupTypeSpinner() {
        String[] types = {
                getString(R.string.partner_option_customer),
                getString(R.string.partner_option_supplier),
                getString(R.string.partner_option_both)
        };
        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, types);
        binding.actType.setAdapter(adapter);
        binding.actType.setText(types[0], false);
    }

    private void loadPartnerForEdit(String partnerId) {
        viewModel.getPartnerById(partnerId).observe(this, partner -> {
            if (partner != null) {
                editingPartner = partner;
                binding.btnSave.setEnabled(true);
                var viewer=com.hpp.accountantpro.utils.SessionManager.getInstance(this).getCurrentUser();
                if(viewer!=null && viewer.isSuperAdmin && !"SUPPLIER".equals(partner.type)){
                    binding.creditLimitBox.setVisibility(android.view.View.VISIBLE);
                    binding.etCreditLimit.setText(java.math.BigDecimal.valueOf(partner.creditLimit).stripTrailingZeros().toPlainString());
                }
                binding.wholesale.setChecked(partner.wholesale);
                binding.wholesale.setVisibility("SUPPLIER".equals(partner.type)?android.view.View.GONE:android.view.View.VISIBLE);
                binding.etName.setText(partner.name);
                binding.etPhone.setText(partner.phone);
                binding.etAddress.setText(partner.address);
                binding.etTaxNumber.setText(partner.taxNumber);
                String typeLabel = "BOTH".equals(partner.type)
                        ? getString(R.string.partner_option_both)
                        : ("SUPPLIER".equals(partner.type)
                            ? getString(R.string.partner_option_supplier)
                            : getString(R.string.partner_option_customer));
                binding.actType.setText(typeLabel, false);
                binding.actType.setEnabled(false);
            }
        });
    }

    private void savePartner() {
        String name = binding.etName.getText() != null ? binding.etName.getText().toString().trim() : "";
        String phone = binding.etPhone.getText() != null ? binding.etPhone.getText().toString().trim() : "";
        String address = binding.etAddress.getText() != null ? binding.etAddress.getText().toString().trim() : "";
        String tax = binding.etTaxNumber.getText() != null ? binding.etTaxNumber.getText().toString().trim() : "";

        if (name.isEmpty()) {
            binding.etName.setError(getString(R.string.err_required));
            return;
        }

        Partner partner = (isEditMode && editingPartner != null) ? editingPartner : new Partner();
        partner.name = name;
        partner.phone = phone;
        partner.address = address;
        partner.taxNumber = tax;
        if (!isEditMode) {
            String typeSelection = binding.actType.getText().toString();
            if (typeSelection.equals(getString(R.string.partner_option_both))) {
                partner.type = "BOTH";
            } else if (typeSelection.equals(getString(R.string.partner_option_supplier))) {
                partner.type = "SUPPLIER";
            } else {
                partner.type = "CUSTOMER";
            }
        }
        if(binding.creditLimitBox.getVisibility()==android.view.View.VISIBLE){
            String raw=String.valueOf(binding.etCreditLimit.getText()).trim();
            double limit=raw.isEmpty()?0:com.hpp.accountantpro.utils.NumericInputHelper.parseDouble(raw,Double.NaN);
            if(!Double.isFinite(limit)||limit<0||limit>9000000000000L|| (limit>0 && limit<0.01)){
                binding.etCreditLimit.setError(getString(R.string.credit_limit200));
                return;
            }
            partner.creditLimit=Math.round(limit*100)/100.0;
        }
        if(binding.wholesale.isEnabled())
            partner.wholesale=!"SUPPLIER".equals(partner.type) && binding.wholesale.isChecked();
        partner.updatedAt = System.currentTimeMillis();

        if (!isEditMode) {
            Double debit=opening.read();
            if(debit==null) return;
            binding.btnSave.setEnabled(false);
            viewModel.createPartner(partner,debit,ok->{
                if(isDestroyed() || isFinishing()) return;
                binding.btnSave.setEnabled(!ok);
                Toast.makeText(this,ok?R.string.msg_saved_successfully:R.string.failed126,Toast.LENGTH_LONG).show();
                if(ok) finish();
            });
            return;
        }
        viewModel.updatePartner(partner);
        Toast.makeText(this, getString(R.string.msg_saved_successfully), Toast.LENGTH_SHORT).show();
        finish();
    }
}
