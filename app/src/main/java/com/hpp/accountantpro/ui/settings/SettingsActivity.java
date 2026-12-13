package com.hpp.accountantpro.ui.settings;

import android.content.Intent;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ActivitySettingsBinding;
import com.hpp.accountantpro.databinding.ItemSettingsCardBinding;

public class SettingsActivity extends AppCompatActivity {
    private ActivitySettingsBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.toolbar.setNavigationOnClickListener(v -> finish());
        binding.toolbar.setTitle(getString(R.string.general_settings));

        setupCard(binding.btnShopProfile, R.drawable.ic_business,
                R.string.personal_and_business_info, R.string.shop_info,
                () -> startActivity(new Intent(this, ShopProfileActivity.class)));

        setupCard(binding.btnInvoiceSettings, R.drawable.ic_receipt,
                R.string.invoice_settings, R.string.invoice_settings_desc,
                () -> startActivity(new Intent(this, InvoiceSettingsActivity.class)));

        setupCard(binding.btnPrintSettings, R.drawable.ic_print,
                R.string.print_settings, R.string.print_settings_desc,
                () -> startActivity(new Intent(this, PrintSettingsActivity.class)));

        setupCard(binding.btnOtherSettings, R.drawable.ic_verified_user,
                R.string.subscription_plans, R.string.subscription_plans_desc,
                () -> startActivity(new Intent(this, ActivationActivity.class)));

        setupCard(binding.btnUsers, R.drawable.ic_person,
                R.string.users_management, R.string.users_management_desc,
                () -> startActivity(new Intent(this, UsersActivity.class)));
    }

    private void setupCard(ItemSettingsCardBinding card, int iconRes, int titleRes, int descRes, Runnable action) {
        card.ivSettingsIcon.setImageResource(iconRes);
        card.tvSettingsTitle.setText(titleRes);
        card.tvSettingsDescription.setText(descRes);
        card.getRoot().setOnClickListener(v -> action.run());
    }
}
