package com.hpp.accountantpro.ui.settings;

import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ActivityInvoiceSettingsBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.PrefsManager;

public class InvoiceSettingsActivity extends BasicActivity {

    private ActivityInvoiceSettingsBinding binding;
    private PrefsManager prefs;
    private final androidx.activity.result.ActivityResultLauncher<String[]> priceFile =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
                    uri->{if(uri!=null)new com.hpp.accountantpro.ui.sales.PriceImport(this,uri);});

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityInvoiceSettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        prefs = PrefsManager.getInstance(this);
        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.invoice_settings), R.drawable.ic_back_arrow, null);

        setupSwitch(binding.swShowBalance.getRoot(), PrefsManager.KEY_SHOW_CURRENT_BALANCE,
                getString(R.string.show_current_balance), getString(R.string.setting_show_balance_desc),
                R.drawable.ic_account_balance_wallet, R.color.icon_finance, true);

        setupSwitch(binding.swPreventLowCost.getRoot(), PrefsManager.KEY_PREVENT_SELL_BELOW_COST,
                getString(R.string.setting_prevent_loss_title), getString(R.string.setting_prevent_loss_desc),
                R.drawable.ic_warning, R.color.icon_warning, false);

        setupSwitch(binding.swNegativeStock.getRoot(), PrefsManager.KEY_ALLOW_NEGATIVE_STOCK,
                getString(R.string.setting_negative_stock_title), getString(R.string.setting_negative_stock_desc),
                R.drawable.ic_layers_clear, R.color.icon_danger, false);

        setupSwitch(binding.swLastProduct.getRoot(), PrefsManager.LAST_PRODUCT_PRICE,
                getString(R.string.last_product), getString(R.string.last_product_desc),
                R.drawable.ic_account_balance_wallet, R.color.icon_sales, false);
        setupSwitch(binding.swLastCustomer.getRoot(), PrefsManager.LAST_CUSTOMER_PRICE,
                getString(R.string.last_customer), getString(R.string.last_customer_desc),
                R.drawable.ic_account_balance_wallet, R.color.icon_sales, false);
        if(com.hpp.accountantpro.ui.sales.PriceSettings.manager(this)){
            binding.importPrices.setVisibility(View.VISIBLE);
            binding.importPrices.setOnClickListener(v->new com.hpp.accountantpro.ui.base.ActionSheet(this)
                    .title(R.string.price151_import).setMessage(getString(R.string.price151_help))
                    .setItems(new String[]{getString(R.string.price151_template),getString(R.string.price151_file)},(d,i)->{
                        if(i==1){
                            priceFile.launch(new String[]{"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"});
                            return;
                        }
                        String language="ar".equals(getResources().getConfiguration().getLocales().get(0).getLanguage())?"ar":"en";
                        var url=android.net.Uri.parse("https://safi-hpp.web.app/templates/prices-"+language+".xlsx");
                        try{startActivity(new android.content.Intent(android.content.Intent.ACTION_VIEW,url));}
                        catch(android.content.ActivityNotFoundException e){
                            android.widget.Toast.makeText(this,url.toString(),android.widget.Toast.LENGTH_LONG).show();
                        }
                    }).show());
            binding.priceBook.setVisibility(View.VISIBLE);
            binding.priceBook.setOnClickListener(v->com.hpp.accountantpro.ui.sales.PriceSettings.open(this));
        }
        setupExpiryWindow();
        setupSwitch(binding.swExpiry.getRoot(), PrefsManager.PURCHASE_EXPIRY,
                getString(R.string.expiry134),getString(R.string.expiry_desc134),
                android.R.drawable.ic_menu_my_calendar,R.color.icon_purchases,true);
        setupSwitch(binding.swReturnNoInvoice.getRoot(), PrefsManager.KEY_ALLOW_RETURN_NO_INVOICE,
                getString(R.string.setting_free_return_title), getString(R.string.setting_free_return_desc),
                R.drawable.ic_assignment_return, R.color.icon_purchases, false);
    }

    private void setupSwitch(View rootView, String key, String title, String desc,
                             @DrawableRes int iconRes, @ColorRes int tintRes, boolean defaultValue) {
        MaterialSwitch sw = rootView.findViewById(R.id.switchSetting);
        TextView tvTitle = rootView.findViewById(R.id.tvSwitchTitle);
        TextView tvDesc = rootView.findViewById(R.id.tvSwitchDescription);
        ImageView ivIcon = rootView.findViewById(R.id.ivSwitchIcon);

        if (sw != null) {
            tvTitle.setText(title);
            tvDesc.setText(desc);
            ivIcon.setImageResource(iconRes);
            ImageViewCompat.setImageTintList(ivIcon,
                    ColorStateList.valueOf(ContextCompat.getColor(this, tintRes)));
            sw.setChecked(prefs.getBoolean(key, defaultValue));
            sw.setOnCheckedChangeListener((buttonView, isChecked) -> prefs.saveBoolean(key, isChecked));
        }
    }

    private void setupExpiryWindow(){
        var button=binding.expiryWindow;
        button.setText(getString(R.string.expiry_window,com.hpp.accountantpro.utils.StockAuditHelper.warningDays(this)));
        button.setOnClickListener(v->{
            var field=new com.google.android.material.textfield.TextInputLayout(this);
            field.setBoxBackgroundMode(com.google.android.material.textfield.TextInputLayout.BOX_BACKGROUND_OUTLINE);
            field.setHint(R.string.expiry_range);
            var input=new com.google.android.material.textfield.TextInputEditText(field.getContext());
            input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
            input.setText(String.valueOf(com.hpp.accountantpro.utils.StockAuditHelper.warningDays(this)));
            input.setSelectAllOnFocus(true);
            field.addView(input);
            var sheet=new com.hpp.accountantpro.ui.base.ActionSheet(this).title(R.string.expiry_alert_title)
                .setMessage(getString(R.string.expiry_window_help)).setView(field)
                .setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.save,null);
            sheet.show();
            sheet.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(save->{
                String raw=com.hpp.accountantpro.utils.NumericInputHelper.toAsciiDigits(input.getText().toString()).trim();
                int days=raw.matches("[0-9]{1,3}")?Integer.parseInt(raw):0;
                if(days<1 || days>365){field.setError(getString(R.string.expiry_range));return;}
                com.hpp.accountantpro.utils.StockAuditHelper.setWarningDays(this,days);
                button.setText(getString(R.string.expiry_window,days));
                sheet.dismiss();
            });
        });
    }
}
