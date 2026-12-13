package com.hpp.accountantpro.ui.vouchers;

import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.tabs.TabLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.databinding.ActivityVoucherBinding;

public class VoucherActivity extends AppCompatActivity {

    private ActivityVoucherBinding binding;
    private VoucherViewModel viewModel;
    private String selectedPartnerId = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityVoucherBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(VoucherViewModel.class);

        binding.toolbar.setNavigationOnClickListener(v -> finish());

        // إعداد التابات (قبض / صرف)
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

        // تحميل العملاء
        viewModel.getAllPartners().observe(this, partners -> {
            ArrayAdapter<Partner> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, partners);
            binding.actBeneficiary.setAdapter(adapter);
            binding.actBeneficiary.setOnItemClickListener((parent, view, position, id) -> {
                Partner p = adapter.getItem(position);
                if (p != null) selectedPartnerId = p.id; // UUID String
            });
        });

        // مراقبة الرسائل
        viewModel.getToastMessage().observe(this, msg -> {
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            if (getString(R.string.msg_saved_successfully).equals(msg)) finish();
        });

        binding.btnSave.setOnClickListener(v -> save());
    }

    private void save() {
        String amountStr = binding.etAmount.getText().toString();
        if (amountStr.isEmpty()) {
            binding.etAmount.setError(getString(R.string.err_required));
            return;
        }

        // ملاحظة: نحتاج ID الصندوق، هنا نفترض صندوق افتراضي أو يتم اختياره من قائمة
        String boxId = null; // يجب جلبه من Spinner الصناديق

        viewModel.saveVoucher(
                Double.parseDouble(amountStr),
                boxId,
                selectedPartnerId,
                null, // AccountID (للمصاريف العامة)
                binding.etDescription.getText().toString()
        );
    }
}