package com.hpp.accountantpro.ui.settings;

import com.hpp.accountantpro.R;
import android.content.Intent;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.hpp.accountantpro.databinding.ActivitySettingsBinding;

public class SettingsActivity extends AppCompatActivity {
    private ActivitySettingsBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.toolbar.setNavigationOnClickListener(v -> finish());
        binding.toolbar.setTitle(getString(R.string.general_settings));

        // التوجيه للشاشات الفرعية (تم تفعيلها)
        binding.btnShopProfile.getRoot().setOnClickListener(v -> startActivity(new Intent(this, ShopProfileActivity.class)));
        binding.btnInvoiceSettings.getRoot().setOnClickListener(v -> startActivity(new Intent(this, InvoiceSettingsActivity.class)));
        binding.btnPrintSettings.getRoot().setOnClickListener(v -> startActivity(new Intent(this, PrintSettingsActivity.class)));

        // يمكن إضافة المزيد مستقبلاً
        // binding.btnUsers.setOnClickListener(v -> startActivity(new Intent(this, UsersActivity.class)));
    }
}