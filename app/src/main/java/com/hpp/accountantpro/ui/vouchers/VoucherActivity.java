package com.hpp.accountantpro.ui.vouchers;

import com.hpp.accountantpro.ui.base.BasicActivity;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.tabs.TabLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.databinding.ActivityVoucherBinding;
import java.util.ArrayList;
import java.util.List;
import com.hpp.accountantpro.utils.NumericInputHelper;

public class VoucherActivity extends BasicActivity {

    private ActivityVoucherBinding binding;
    private VoucherViewModel viewModel;

    private String selectedBoxId = null;
    private String selectedPartnerId = null;
    private String selectedAccountId = null;
    private boolean isPartnerMode = true;

    private List<Box> boxesCache = new ArrayList<>();
    private List<Partner> partnersCache = new ArrayList<>();
    private List<Account> accountsCache = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityVoucherBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(VoucherViewModel.class);

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.vouchers), R.drawable.ic_back_arrow, null);
        binding.btnCancel.setOnClickListener(v -> finish());

        binding.tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                if (tab.getPosition() == 0) {
                    viewModel.setVoucherType("RECEIPT");
                    binding.btnSave.setBackgroundColor(getColor(R.color.green_accounting));
                    binding.btnSave.setText(getString(R.string.btn_save_receipt_voucher));
                } else {
                    viewModel.setVoucherType("PAYMENT");
                    binding.btnSave.setBackgroundColor(getColor(R.color.red_accounting));
                    binding.btnSave.setText(getString(R.string.btn_save_payment_voucher));
                }
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });

        viewModel.getAllBoxes().observe(this, boxes -> {
            boxesCache = boxes != null ? boxes : new ArrayList<>();
            List<String> names = new ArrayList<>();
            for (Box b : boxesCache) names.add(b.name);
            binding.actBox.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, names));
            if (!boxesCache.isEmpty() && selectedBoxId == null) {
                selectedBoxId = boxesCache.get(0).id;
                binding.actBox.setText(boxesCache.get(0).name, false);
                if (!isPartnerMode) bindAccountsDropdown();
            }
            binding.actBox.setOnItemClickListener((parent, view, position, id) -> {
                selectedBoxId = boxesCache.get(position).id;
                if (!isPartnerMode) bindAccountsDropdown();
            });
        });

        viewModel.getAllPartners().observe(this, partners -> {
            partnersCache = partners != null ? partners : new ArrayList<>();
            if (isPartnerMode) bindPartnersDropdown();
        });

        viewModel.getAllAccounts().observe(this, accounts -> {
            accountsCache = accounts != null ? accounts : new ArrayList<>();
            if (!isPartnerMode) bindAccountsDropdown();
        });

        binding.toggleBeneficiary.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            selectedPartnerId = null;
            selectedAccountId = null;
            binding.actBeneficiary.setText("", false);
            if (checkedId == R.id.btnSelectPartner) {
                isPartnerMode = true;
                binding.tilBeneficiary.setHint(getString(R.string.select_customer_supplier));
                bindPartnersDropdown();
            } else {
                isPartnerMode = false;
                binding.tilBeneficiary.setHint(getString(R.string.select_account));
                bindAccountsDropdown();
            }
        });

        viewModel.getToastMessage().observe(this, msg -> {
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            if (getString(R.string.msg_saved_successfully).equals(msg)) finish();
        });

        binding.btnSave.setOnClickListener(v -> save());
    }

    private void bindPartnersDropdown() {
        ArrayAdapter<Partner> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, partnersCache);
        binding.actBeneficiary.setAdapter(adapter);
        binding.actBeneficiary.setOnItemClickListener((parent, view, position, id) -> {
            Partner p = adapter.getItem(position);
            if (p != null) {
                selectedPartnerId = p.id;
                selectedAccountId = null;
            }
        });
    }

    private String getSelectedBoxAccountId() {
        if (selectedBoxId == null) return null;
        for (Box b : boxesCache) {
            if (selectedBoxId.equals(b.id)) return b.accountId;
        }
        return null;
    }

    private void bindAccountsDropdown() {
        List<Account> filteredAccounts = com.hpp.accountantpro.utils.SapAccountGuard
                .filterVoucherGeneralAccounts(accountsCache, getSelectedBoxAccountId());
        ArrayAdapter<Account> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, filteredAccounts);
        binding.actBeneficiary.setAdapter(adapter);
        binding.actBeneficiary.setOnItemClickListener((parent, view, position, id) -> {
            Account a = adapter.getItem(position);
            if (a != null) {
                selectedAccountId = a.id;
                selectedPartnerId = null;
            }
        });
    }

    private void save() {
        String amountStr = binding.etAmount.getText() != null ? binding.etAmount.getText().toString().trim() : "";
        if (amountStr.isEmpty()) {
            binding.etAmount.setError(getString(R.string.err_required));
            return;
        }
        double amount;
        try {
            amount = NumericInputHelper.parseDouble(amountStr);
        } catch (NumberFormatException e) {
            binding.etAmount.setError(getString(R.string.err_invalid_amount));
            return;
        }
        if (amount <= 0) {
            binding.etAmount.setError(getString(R.string.err_invalid_amount));
            return;
        }
        if (selectedBoxId == null) {
            Toast.makeText(this, getString(R.string.err_select_box), Toast.LENGTH_SHORT).show();
            return;
        }

        String desc = binding.etDescription.getText() != null ? binding.etDescription.getText().toString().trim() : "";
        viewModel.saveVoucher(amount, selectedBoxId, selectedPartnerId, selectedAccountId, desc);
    }
}
