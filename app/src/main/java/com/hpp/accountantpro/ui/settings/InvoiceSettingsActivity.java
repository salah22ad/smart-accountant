package com.hpp.accountantpro.ui.settings;

import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.materialswitch.MaterialSwitch; // تأكد من استخدام هذا الكلاس
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ActivityInvoiceSettingsBinding;
import com.hpp.accountantpro.utils.PrefsManager;

public class InvoiceSettingsActivity extends AppCompatActivity {

    private ActivityInvoiceSettingsBinding binding;
    private PrefsManager prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityInvoiceSettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        prefs = PrefsManager.getInstance(this);
        binding.toolbar.setNavigationOnClickListener(v -> finish());

        // 1. إظهار الرصيد الحالي
        setupSwitch(binding.swShowBalance.getRoot(), PrefsManager.KEY_SHOW_CURRENT_BALANCE,
                getString(R.string.show_current_balance), getString(R.string.setting_show_balance_desc), R.drawable.ic_account_balance_wallet);

        // 2. منع البيع أقل من التكلفة
        setupSwitch(binding.swPreventLowCost.getRoot(), PrefsManager.KEY_PREVENT_SELL_BELOW_COST,
                getString(R.string.setting_prevent_loss_title), getString(R.string.setting_prevent_loss_desc), R.drawable.ic_warning);

        // 3. السماح بالسالب
        setupSwitch(binding.swNegativeStock.getRoot(), PrefsManager.KEY_ALLOW_NEGATIVE_STOCK,
                getString(R.string.setting_negative_stock_title), getString(R.string.setting_negative_stock_desc), R.drawable.ic_layers_clear);

        // 4. الإرجاع بدون فاتورة
        setupSwitch(binding.swReturnNoInvoice.getRoot(), PrefsManager.KEY_ALLOW_RETURN_NO_INVOICE,
                getString(R.string.setting_free_return_title), getString(R.string.setting_free_return_desc), R.drawable.ic_assignment_return);
    }
    /* */
    private void setupSwitch(View rootView, String key, String title, String desc, int iconRes) {
        // البحث عن العناصر داخل الـ Layout المضمن (item_setting_switch.xml)
        MaterialSwitch sw = rootView.findViewById(R.id.switchSetting);
        TextView tvTitle = rootView.findViewById(R.id.tvSwitchTitle);
        TextView tvDesc = rootView.findViewById(R.id.tvSwitchDescription);
        ImageView ivIcon = rootView.findViewById(R.id.ivSwitchIcon);

        if (sw != null) {
            tvTitle.setText(title);
            tvDesc.setText(desc);
            ivIcon.setImageResource(iconRes);

            // تحميل الحالة المحفوظة
            sw.setChecked(prefs.getBoolean(key, false));

            // حفظ الحالة عند التغيير
            sw.setOnCheckedChangeListener((buttonView, isChecked) -> {
                prefs.saveBoolean(key, isChecked);
            });
        }
    }
}