package com.hpp.accountantpro.ui.settings;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ActivitySettingsBinding;
import com.hpp.accountantpro.databinding.ItemSettingsCardBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;

public class SettingsActivity extends BasicActivity {
    private ActivitySettingsBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.general_settings), R.drawable.ic_back_arrow, null);

        setupCard(binding.btnShopProfile, R.drawable.ic_business, R.color.icon_partners,
                R.string.personal_and_business_info, R.string.shop_info,
                () -> startActivity(new Intent(this, ShopProfileActivity.class)));

        setupCard(binding.btnAccountDeletion, R.drawable.ic_delete, R.color.icon_partners,
                R.string.account_deletion_title, R.string.account_deletion_detail, () -> {
                    String lang = getResources().getConfiguration().locale.getLanguage();
                    android.net.Uri link = android.net.Uri.parse("https://safi-hpp.web.app/help/delete-account.html")
                            .buildUpon().appendQueryParameter("lang", lang).build();
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, link));
                    } catch (android.content.ActivityNotFoundException e) {
                        new android.app.AlertDialog.Builder(this).setMessage(link.toString())
                                .setPositiveButton(android.R.string.ok, null).show();
                    }
                });

        var actor=com.hpp.accountantpro.utils.SessionManager.getInstance(this).getCurrentUser();
        if(actor!=null && actor.isSuperAdmin){
            setupCard(binding.btnImports,R.drawable.ic_inventory,R.color.icon_sales,
                    R.string.import128,R.string.importDesc128,()->{
                var links=getLayoutInflater().inflate(R.layout.import_links,null);
                com.hpp.accountantpro.utils.ImportTemplates.link(links.findViewById(R.id.downloadProducts),false);
                com.hpp.accountantpro.utils.ImportTemplates.link(links.findViewById(R.id.downloadPartners),true);
                new com.hpp.accountantpro.ui.base.ActionSheet(this).title(R.string.import128)
                        .setMessage(getString(R.string.instructions128)).setView(links)
                        .setItems(new String[]{getString(R.string.imp_title),getString(R.string.pi_title),getString(R.string.ac155_title)},
                            (dialog,index)->com.hpp.accountantpro.ui.reports.OperationalDetailActivity.launch(
                                this,index==0?"IMPORT":index==1?"PARTNER_IMPORT":"ACCOUNT_IMPORT",0,0)).show();
            });
        }else binding.btnImports.getRoot().setVisibility(android.view.View.GONE);

        setupCard(binding.btnCurrencies, R.drawable.ic_monetization_on, R.color.icon_sales,
                R.string.menu_currencies_rates, R.string.currencies_settings_desc,
                () -> CurrencyManagerBottomSheet.newInstance()
                        .show(getSupportFragmentManager(), "sheet_currency_manager"));

        setupCard(binding.btnBoxesBanks, R.drawable.ic_account_balance_wallet, R.color.icon_finance,
                R.string.boxes_banks_title, R.string.boxes_banks_desc,
                () -> com.hpp.accountantpro.ui.vouchers.BoxesBanksBottomSheet.newInstance()
                        .show(getSupportFragmentManager(), "sheet_boxes_banks"));

        setupCard(binding.btnInvoiceSettings, R.drawable.ic_receipt, R.color.icon_sales,
                R.string.invoice_settings, R.string.invoice_settings_desc,
                () -> startActivity(new Intent(this, InvoiceSettingsActivity.class)));

        setupCard(binding.btnPrintSettings, R.drawable.ic_print, R.color.icon_print,
                R.string.print_settings, R.string.print_settings_desc,
                () -> startActivity(new Intent(this, PrintSettingsActivity.class)));

        setupCard(binding.btnExperienceMode, R.drawable.ic_account_tree, R.color.icon_accounts,
                R.string.experience_mode_title, R.string.experience_mode_desc,
                this::showExperienceModeDialog);

        setupCard(binding.btnLanguage, R.drawable.ic_language, R.color.icon_language,
                R.string.app_language, R.string.app_language_desc,
                this::showLanguagePickerDialog);

        setupCard(binding.btnTheme, R.drawable.ic_theme, R.color.icon_theme,
                R.string.app_theme, R.string.app_theme_desc,
                this::showThemePickerDialog);

        setupCard(binding.btnUsers, R.drawable.ic_group, R.color.icon_users,
                R.string.users_management, R.string.users_management_desc,
                () -> startActivity(new Intent(this, UsersActivity.class)));

        setupCard(binding.btnOtherSettings, R.drawable.ic_verified_user, R.color.icon_success,
                R.string.subscription_plans, R.string.subscription_plans_desc,
                () -> startActivity(new Intent(this, ActivationActivity.class)));
    }

    private void setupCard(ItemSettingsCardBinding card,
                           @DrawableRes int iconRes,
                           @ColorRes int tintRes,
                           @StringRes int titleRes,
                           @StringRes int descRes,
                           Runnable action) {
        card.ivSettingsIcon.setImageResource(iconRes);
        ImageViewCompat.setImageTintList(card.ivSettingsIcon,
                ColorStateList.valueOf(ContextCompat.getColor(this, tintRes)));
        card.tvSettingsTitle.setText(titleRes);
        card.tvSettingsDescription.setText(descRes);
        card.getRoot().setOnClickListener(v -> action.run());
    }
}
