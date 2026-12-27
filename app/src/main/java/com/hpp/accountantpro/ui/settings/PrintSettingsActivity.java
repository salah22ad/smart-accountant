package com.hpp.accountantpro.ui.settings;

import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.R;
import android.os.Bundle;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.hpp.accountantpro.databinding.ActivityPrintSettingsBinding;
import com.hpp.accountantpro.utils.PrefsManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.hpp.accountantpro.utils.PrinterSheet;
import com.hpp.accountantpro.ui.common.ListPickerBottomSheet;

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
        setupPdfDesignSection();
        binding.rgConnectionType.setOnCheckedChangeListener((group, id) -> refreshPrinter());
        refreshPrinter();
        binding.findPrinter.setOnClickListener(v -> PrinterSheet.open(this, selectedType(), () -> {
            int type = prefs.getInt(PrefsManager.KEY_PRINTER_TYPE, 0);
            binding.rgConnectionType.check(type == 0 ? R.id.rbBluetooth : type == 1 ? R.id.rbWifi : R.id.rbUsb);
            refreshPrinter();
        }, () -> {}));

        binding.btnSavePrintSettings.setOnClickListener(v -> saveSettings());
    }

    private int selectedType() {
        return binding.rbWifi.isChecked() ? 1 : binding.rbUsb.isChecked() ? 2 : 0;
    }

    private void refreshPrinter() {
        String label = PrinterSheet.label(prefs, selectedType());
        binding.currentPrinter.setVisibility(label.isEmpty() ? android.view.View.GONE : android.view.View.VISIBLE);
        binding.currentPrinter.setText(getString(R.string.printer_saved, label));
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
        binding.swThermalPreview.setChecked(prefs.getBoolean(PrefsManager.KEY_THERMAL_PREVIEW, false));
        binding.swPrintHeader.setChecked(prefs.getBoolean(PrefsManager.KEY_PRINT_HEADER, true));
        binding.swPrintLogo.setChecked(prefs.getBoolean(PrefsManager.KEY_PRINT_LOGO, true));

        // خيارات تفاصيل المنشأة
        binding.swPrintCompanyName.setChecked(prefs.getBoolean(PrefsManager.KEY_PRINT_COMPANY_NAME, true));
        binding.swPrintAddress.setChecked(prefs.getBoolean(PrefsManager.KEY_PRINT_ADDRESS, true));
        binding.swPrintPhone.setChecked(prefs.getBoolean(PrefsManager.KEY_PRINT_PHONE, true));
        binding.swPrintTaxNumber.setChecked(prefs.getBoolean(PrefsManager.KEY_PRINT_TAX_NUMBER, true));
        binding.swPrintCrNumber.setChecked(prefs.getBoolean(PrefsManager.KEY_PRINT_CR_NUMBER, false));

        // خيارات الفوتر
        binding.swPrintQr.setChecked(prefs.getBoolean(PrefsManager.KEY_PRINT_QR, true));
    }

    private void saveSettings() {
        // نوع الطابعة
        int type = selectedType();
        prefs.saveInt(PrefsManager.KEY_PRINTER_TYPE, type);

        // حجم الورق
        int size = binding.rb80mm.isChecked() ? 0 : 1;
        prefs.setPdfPaperSize(binding.rbPdfA5.isChecked() ? "A5" : "A4");
        prefs.saveInt(PrefsManager.KEY_PAPER_SIZE, size);

        // حفظ السويتشات
        prefs.saveBoolean(PrefsManager.KEY_THERMAL_PREVIEW, binding.swThermalPreview.isChecked());
        prefs.saveBoolean(PrefsManager.KEY_PRINT_HEADER, binding.swPrintHeader.isChecked());
        prefs.saveBoolean(PrefsManager.KEY_PRINT_LOGO, binding.swPrintLogo.isChecked());

        prefs.saveBoolean(PrefsManager.KEY_PRINT_COMPANY_NAME, binding.swPrintCompanyName.isChecked());
        prefs.saveBoolean(PrefsManager.KEY_PRINT_ADDRESS, binding.swPrintAddress.isChecked());
        prefs.saveBoolean(PrefsManager.KEY_PRINT_PHONE, binding.swPrintPhone.isChecked());
        prefs.saveBoolean(PrefsManager.KEY_PRINT_TAX_NUMBER, binding.swPrintTaxNumber.isChecked());
        prefs.saveBoolean(PrefsManager.KEY_PRINT_CR_NUMBER, binding.swPrintCrNumber.isChecked());

        prefs.saveBoolean(PrefsManager.KEY_PRINT_QR, binding.swPrintQr.isChecked());

        Toast.makeText(this, getString(R.string.msg_print_settings_saved), Toast.LENGTH_SHORT).show();
        finish();
    }


    private void setupPdfDesignSection(){
        View section = getLayoutInflater().inflate(R.layout.include_pdf_design_settings, null, false);
        android.view.View child = binding.swPrintQr;
        android.view.ViewGroup parent = (android.view.ViewGroup) child.getParent();
        while (parent != null && !(parent instanceof android.widget.LinearLayout)) { child = parent; parent = (android.view.ViewGroup) parent.getParent(); }
        if (parent == null) { parent = (android.view.ViewGroup) binding.getRoot(); }
        int idx = parent.indexOfChild(child);
        parent.addView(section, idx >= 0 ? idx + 1 : parent.getChildCount());
        SwitchMaterial sw = section.findViewById(R.id.swPdfNewDesign);
        sw.setVisibility(View.GONE);
        section.findViewById(R.id.tvPdfNewDesignSub).setVisibility(View.GONE);
        sw.setChecked(true);
        com.google.android.material.materialswitch.MaterialSwitch swStamp = section.findViewById(R.id.swPdfStamp);
        swStamp.setChecked(prefs.getBoolean(PrefsManager.KEY_SHOW_STAMP_ON_STATEMENT, true));
        swStamp.setOnCheckedChangeListener((b, ck) -> prefs.saveBoolean(PrefsManager.KEY_SHOW_STAMP_ON_STATEMENT, ck));
        sw.setOnCheckedChangeListener((b, checked) -> prefs.saveBoolean(PrefsManager.KEY_PDF_NEW_DESIGN, checked));
        final String[] hex = {"#006C50","#006B4F","#0F766E","#1D4ED8","#B45309","#111827"};
        final int[] names = {R.string.pdf2_color_emerald,R.string.pdf2_color_app,R.string.pdf2_color_teal,R.string.pdf2_color_blue,R.string.pdf2_color_amber,R.string.pdf2_color_charcoal};
        View dot = section.findViewById(R.id.viewPdfColorDot);
        TextView tv = section.findViewById(R.id.tvPdfIdentityColor);
        Runnable refresh = () -> {
            String cur = prefs.getString(PrefsManager.KEY_PDF_IDENTITY_COLOR, "#006C50");
            try { dot.setBackgroundColor(android.graphics.Color.parseColor(cur)); } catch (Exception e){ dot.setBackgroundColor(android.graphics.Color.parseColor("#006C50")); }
            tv.setText(getString(R.string.pdf2_color_label) + " " + cur);
        };
        refresh.run();
        section.findViewById(R.id.btnPdfIdentityColor).setOnClickListener(v -> {
            String[] labels = new String[names.length];
            for (int i=0;i<names.length;i++) labels[i]=getString(names[i]);
            ListPickerBottomSheet.newInstance(getString(R.string.pdf2_color_title), labels)
                .setOnPickListener((i, label) -> { prefs.saveString(PrefsManager.KEY_PDF_IDENTITY_COLOR, hex[i]); refresh.run(); })
                .show(getSupportFragmentManager(), "pdf_identity_color");
        });
    }
}