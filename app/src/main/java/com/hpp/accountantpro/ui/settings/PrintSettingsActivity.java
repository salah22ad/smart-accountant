package com.hpp.accountantpro.ui.settings;

import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.R;
import android.os.Bundle;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.hpp.accountantpro.databinding.ActivityPrintSettingsBinding;
import com.hpp.accountantpro.utils.PrefsManager;

public class PrintSettingsActivity extends BasicActivity {

    private ActivityPrintSettingsBinding binding;
    private PrefsManager prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityPrintSettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        prefs = PrefsManager.getInstance(this);

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.print_settings), R.drawable.ic_back_arrow, null);

        loadSettings();

        binding.btnSavePrintSettings.setOnClickListener(v -> saveSettings());
    }

    private void loadSettings() {
        // نوع الطابعة (RadioGroup)
        int printerType = prefs.getInt(PrefsManager.KEY_PRINTER_TYPE, 0);
        if (printerType == 0) binding.rbBluetooth.setChecked(true);
        else if (printerType == 1) binding.rbWifi.setChecked(true);
        else binding.rbUsb.setChecked(true);

        // حجم الورق
        int paperSize = prefs.getInt(PrefsManager.KEY_PAPER_SIZE, 0); // 0=80mm, 1=58mm
        if (paperSize == 0) binding.rb80mm.setChecked(true);
        else binding.rb58mm.setChecked(true);

        String pdfSize = prefs.getPdfPaperSize();
        if ("A5".equalsIgnoreCase(pdfSize)) binding.rbPdfA5.setChecked(true);
        else binding.rbPdfA4.setChecked(true);

        // خيارات الرأس (Switches)
        binding.swPrintHeader.setChecked(prefs.getBoolean(PrefsManager.KEY_PRINT_HEADER, true));
        binding.swPrintLogo.setChecked(prefs.getBoolean(PrefsManager.KEY_PRINT_LOGO, true));

        // خيارات تفاصيل المنشأة
        binding.swPrintCompanyName.setChecked(prefs.getBoolean(PrefsManager.KEY_PRINT_COMPANY_NAME, true));
        binding.swPrintAddress.setChecked(prefs.getBoolean(PrefsManager.KEY_PRINT_ADDRESS, true));
        binding.swPrintPhone.setChecked(prefs.getBoolean(PrefsManager.KEY_PRINT_PHONE, true));
        binding.swPrintTaxNumber.setChecked(prefs.getBoolean(PrefsManager.KEY_PRINT_TAX_NUMBER, true));
        binding.swPrintCrNumber.setChecked(prefs.getBoolean(PrefsManager.KEY_PRINT_CR_NUMBER, false));

        // خيارات الفوتر
        binding.swPrintFooter.setChecked(prefs.getBoolean(PrefsManager.KEY_PRINT_FOOTER, true));
        binding.etFooterMsg.setText(prefs.getString(PrefsManager.KEY_INVOICE_FOOTER_MSG, ""));
        binding.swPrintQr.setChecked(prefs.getBoolean(PrefsManager.KEY_PRINT_QR, true));
    }

    private void saveSettings() {
        // نوع الطابعة
        int type = 0;
        if (binding.rbWifi.isChecked()) type = 1;
        else if (binding.rbUsb.isChecked()) type = 2;
        prefs.saveInt(PrefsManager.KEY_PRINTER_TYPE, type);

        // حجم الورق
        int size = binding.rb80mm.isChecked() ? 0 : 1;
        prefs.setPdfPaperSize(binding.rbPdfA5.isChecked() ? "A5" : "A4");
        prefs.saveInt(PrefsManager.KEY_PAPER_SIZE, size);

        // حفظ السويتشات
        prefs.saveBoolean(PrefsManager.KEY_PRINT_HEADER, binding.swPrintHeader.isChecked());
        prefs.saveBoolean(PrefsManager.KEY_PRINT_LOGO, binding.swPrintLogo.isChecked());

        prefs.saveBoolean(PrefsManager.KEY_PRINT_COMPANY_NAME, binding.swPrintCompanyName.isChecked());
        prefs.saveBoolean(PrefsManager.KEY_PRINT_ADDRESS, binding.swPrintAddress.isChecked());
        prefs.saveBoolean(PrefsManager.KEY_PRINT_PHONE, binding.swPrintPhone.isChecked());
        prefs.saveBoolean(PrefsManager.KEY_PRINT_TAX_NUMBER, binding.swPrintTaxNumber.isChecked());
        prefs.saveBoolean(PrefsManager.KEY_PRINT_CR_NUMBER, binding.swPrintCrNumber.isChecked());

        prefs.saveBoolean(PrefsManager.KEY_PRINT_FOOTER, binding.swPrintFooter.isChecked());
        prefs.saveString(PrefsManager.KEY_INVOICE_FOOTER_MSG, binding.etFooterMsg.getText().toString());
        prefs.saveBoolean(PrefsManager.KEY_PRINT_QR, binding.swPrintQr.isChecked());

        Toast.makeText(this, getString(R.string.msg_print_settings_saved), Toast.LENGTH_SHORT).show();
        finish();
    }

}