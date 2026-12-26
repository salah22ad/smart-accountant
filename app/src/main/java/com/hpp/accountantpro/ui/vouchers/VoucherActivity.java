package com.hpp.accountantpro.ui.vouchers;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.tabs.TabLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.databinding.ActivityVoucherBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.NumericInputHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SapAccountGuard;
import com.hpp.accountantpro.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;

public class VoucherActivity extends BasicActivity {

    private ActivityVoucherBinding binding;
    private VoucherViewModel viewModel;
    private PrefsManager prefs;
    private User currentUser;

    private String currentVoucherType = "RECEIPT";
    private String selectedBoxId = null;
    private String selectedPartnerId = null;
    private String selectedAccountId = null;
    private boolean isPartnerMode = true;
    private boolean suppressBeneficiaryReset = false;

    private List<Box> boxesCache = new ArrayList<>();
    private List<Partner> partnersCache = new ArrayList<>();
    private List<Account> accountsCache = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityVoucherBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // P1-5 (Sheet-First): VoucherActivity أصبحت غلافاً رقيقاً يفتح QuickVoucherBottomSheet
        // ثم تُغلق نفسها لمنع ازدواجية منطق السندات. المسار القديم أدناه محفوظ كمصدر مرجعي
        // لكنه لا يُنفَّذ (useSheetFirst غير ثابت فلا يُعد رمزاً لا يمكن الوصول إليه).
        boolean useSheetFirst = true;
        if (useSheetFirst) {
            if (getSupportFragmentManager().findFragmentByTag("quick_voucher") != null) return;
            String initialVoucherType = "RECEIPT";
            if (getIntent() != null && getIntent().getStringExtra("VOUCHER_TYPE") != null) {
                initialVoucherType = getIntent().getStringExtra("VOUCHER_TYPE");
            }
            QuickVoucherBottomSheet.newInstance(initialVoucherType)
                    .show(getSupportFragmentManager(), "quick_voucher");
            return;
        }

        prefs = PrefsManager.getInstance(this);
        currentUser = SessionManager.getInstance(this).getCurrentUser();
        if (currentUser != null && !currentUser.isSuperAdmin
                && !currentUser.canCreateReceipt && !currentUser.canCreatePayment) {
            Toast.makeText(this, R.string.err_no_voucher_permission, Toast.LENGTH_LONG).show();
            finish();
            return;
        }

        viewModel = new ViewModelProvider(this).get(VoucherViewModel.class);

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.vouchers), R.drawable.ic_back_arrow, null);
        binding.btnCancel.setOnClickListener(v -> finish());

        binding.tabLayout.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                if (tab.getPosition() == 0) {
                    if (currentUser != null && !currentUser.isSuperAdmin && !currentUser.canCreateReceipt) {
                        Toast.makeText(VoucherActivity.this, R.string.err_no_receipt_permission, Toast.LENGTH_SHORT).show();
                        TabLayout.Tab payTab = binding.tabLayout.getTabAt(1);
                        if (payTab != null) payTab.select();
                        return;
                    }
                    currentVoucherType = "RECEIPT";
                    viewModel.setVoucherType("RECEIPT");
                    binding.btnSave.setBackgroundColor(getColor(R.color.green_accounting));
                    binding.btnSave.setText(getString(R.string.btn_save_receipt_voucher));
                } else {
                    if (currentUser != null && !currentUser.isSuperAdmin && !currentUser.canCreatePayment) {
                        Toast.makeText(VoucherActivity.this, R.string.err_no_payment_permission, Toast.LENGTH_SHORT).show();
                        TabLayout.Tab recTab = binding.tabLayout.getTabAt(0);
                        if (recTab != null) recTab.select();
                        return;
                    }
                    currentVoucherType = "PAYMENT";
                    viewModel.setVoucherType("PAYMENT");
                    binding.btnSave.setBackgroundColor(getColor(R.color.red_accounting));
                    binding.btnSave.setText(getString(R.string.btn_save_payment_voucher));
                }
            }
            @Override public void onTabUnselected(TabLayout.Tab tab) {}
            @Override public void onTabReselected(TabLayout.Tab tab) {}
        });

        if (currentUser != null && !currentUser.isSuperAdmin
                && !currentUser.canCreateReceipt && currentUser.canCreatePayment) {
            TabLayout.Tab payTab = binding.tabLayout.getTabAt(1);
            if (payTab != null) payTab.select();
        }

        binding.actBox.setOnItemClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < boxesCache.size()) {
                Box b = boxesCache.get(position);
                selectedBoxId = b.id;
                if (!isPartnerMode) {
                    if (selectedAccountId != null && selectedAccountId.equals(b.accountId)) {
                        selectedAccountId = null;
                        setBeneficiaryTextSafely("");
                    }
                    bindAccountsDropdown();
                }
            }
        });

        viewModel.getAllBoxes().observe(this, boxes -> {
            boxesCache = com.hpp.accountantpro.utils.DrawerPolicy.visible(currentUser, boxes);
            List<String> names = new ArrayList<>();
            for (Box b : boxesCache) names.add(b.name);
            binding.actBox.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, names));

            Box current = findBoxById(selectedBoxId);
            if (selectedBoxId != null && current == null) {
                selectedBoxId = null;
                binding.actBox.setText("", false);
            }
            if (!boxesCache.isEmpty() && selectedBoxId == null) {
                Box preferred = resolvePreferredBox(boxesCache);
                selectedBoxId = preferred.id;
                binding.actBox.setText(preferred.name, false);
                if (!isPartnerMode) bindAccountsDropdown();
            } else if (current != null) {
                binding.actBox.setText(current.name, false);
            }
        });

        viewModel.getAllPartners().observe(this, partners -> {
            partnersCache = partners != null ? partners : new ArrayList<>();
            if (isPartnerMode) bindPartnersDropdown();
        });

        viewModel.getAllAccounts().observe(this, accounts -> {
            accountsCache = accounts != null ? accounts : new ArrayList<>();
            if (!isPartnerMode) bindAccountsDropdown();
        });

        binding.actBeneficiary.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (suppressBeneficiaryReset) return;
                selectedPartnerId = null;
                selectedAccountId = null;
            }
        });

        binding.toggleBeneficiary.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            selectedPartnerId = null;
            selectedAccountId = null;
            setBeneficiaryTextSafely("");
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
            if (getString(R.string.msg_saved_successfully).equals(msg)) {
                finish();
            } else {
                binding.btnSave.setEnabled(true);
            }
        });

        binding.btnSave.setOnClickListener(v -> com.hpp.accountantpro.utils.ShiftGuard.ensureOpenShift(this, this::save));
    }

    private Box findBoxById(String id) {
        if (id == null) return null;
        for (Box b : boxesCache) {
            if (b != null && id.equals(b.id)) return b;
        }
        return null;
    }

    private Box resolvePreferredBox(List<Box> list) {
        if (currentUser != null && currentUser.defaultBoxId != null && !currentUser.defaultBoxId.trim().isEmpty()) {
            for (Box b : list) {
                if (currentUser.defaultBoxId.equals(b.id)) return b;
            }
        }
        String prefBoxId = prefs.getString(PrefsManager.KEY_DEFAULT_BOX_ID, "");
        if (prefBoxId != null && !prefBoxId.trim().isEmpty()) {
            for (Box b : list) {
                if (prefBoxId.equals(b.id)) return b;
            }
        }
        return list.get(0);
    }

    private void setBeneficiaryTextSafely(String text) {
        suppressBeneficiaryReset = true;
        binding.actBeneficiary.setText(text, false);
        suppressBeneficiaryReset = false;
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
        Box b = findBoxById(selectedBoxId);
        return b != null ? b.accountId : null;
    }

    private void bindAccountsDropdown() {
        List<Account> filteredAccounts = SapAccountGuard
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

    private void resolveTypedBeneficiaryIfNeeded() {
        if (selectedPartnerId != null || selectedAccountId != null) return;
        String typed = binding.actBeneficiary.getText() != null ? binding.actBeneficiary.getText().toString().trim() : "";
        if (typed.isEmpty()) return;
        if (isPartnerMode) {
            for (Partner p : partnersCache) {
                if (typed.equalsIgnoreCase(p.name) || typed.equalsIgnoreCase(p.toString())) {
                    selectedPartnerId = p.id;
                    return;
                }
            }
        } else {
            List<Account> eligible = SapAccountGuard
                    .filterVoucherGeneralAccounts(accountsCache, getSelectedBoxAccountId());
            for (Account a : eligible) {
                if (typed.equalsIgnoreCase(a.name) || typed.equalsIgnoreCase(a.toString())) {
                    selectedAccountId = a.id;
                    return;
                }
            }
        }
    }

    private void save() {
        if (currentUser != null && !currentUser.isSuperAdmin) {
            if ("RECEIPT".equals(currentVoucherType) && !currentUser.canCreateReceipt) {
                Toast.makeText(this, R.string.err_no_receipt_permission, Toast.LENGTH_SHORT).show();
                return;
            }
            if ("PAYMENT".equals(currentVoucherType) && !currentUser.canCreatePayment) {
                Toast.makeText(this, R.string.err_no_payment_permission, Toast.LENGTH_SHORT).show();
                return;
            }
        }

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

        resolveTypedBeneficiaryIfNeeded();
        if ((selectedPartnerId == null || selectedPartnerId.trim().isEmpty())
                && (selectedAccountId == null || selectedAccountId.trim().isEmpty())) {
            Toast.makeText(this, R.string.err_invalid_voucher_counterpart, Toast.LENGTH_SHORT).show();
            return;
        }
        if (!isPartnerMode && !SapAccountGuard.isEligibleVoucherGeneralAccount(
                accountsCache, selectedAccountId, getSelectedBoxAccountId())) {
            Toast.makeText(this, R.string.err_invalid_voucher_counterpart, Toast.LENGTH_SHORT).show();
            return;
        }

        String desc = binding.etDescription.getText() != null ? binding.etDescription.getText().toString().trim() : "";
        binding.btnSave.setEnabled(false);
        viewModel.saveVoucher(amount, selectedBoxId, selectedPartnerId, selectedAccountId, desc);
    }
}
