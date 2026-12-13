package com.hpp.accountantpro.ui.settings;

import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.R;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import com.bumptech.glide.Glide; // يفضل استخدام Glide لعرض الصور
import com.hpp.accountantpro.databinding.ActivityShopProfileBinding;
import com.hpp.accountantpro.utils.PrefsManager;

public class ShopProfileActivity extends BasicActivity {

    private ActivityShopProfileBinding binding;
    private PrefsManager prefs;
    private String currentImageType = "";

    private final ActivityResultLauncher<String> imagePicker = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri != null) {
                    saveImageUri(uri);
                }
            }
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityShopProfileBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        prefs = PrefsManager.getInstance(this);

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.personal_and_business_info), R.drawable.ic_back_arrow, null);

        loadData();

        binding.btnPickLogo.setOnClickListener(v -> pickImage("logo"));
        binding.btnPickStamp.setOnClickListener(v -> pickImage("stamp"));
        binding.btnPickSignature.setOnClickListener(v -> pickImage("signature"));

        binding.btnSaveProfile.setOnClickListener(v -> saveData());
    }

    private void pickImage(String type) {
        currentImageType = type;
        imagePicker.launch("image/*");
    }

    private void saveImageUri(Uri uri) {
        // ملاحظة: الأفضل نسخ الصورة لمجلد التطبيق، هنا نحفظ المسار فقط للتبسيط
        String path = uri.toString();
        if (currentImageType.equals("logo")) {
            prefs.saveString(PrefsManager.KEY_LOGO_PATH, path);
            binding.ivLogoPreview.setImageURI(uri);
        } else if (currentImageType.equals("stamp")) {
            prefs.saveString(PrefsManager.KEY_STAMP_PATH, path);
            binding.ivStampPreview.setImageURI(uri);
        } else if (currentImageType.equals("signature")) {
            prefs.saveString(PrefsManager.KEY_SIGNATURE_PATH, path);
            binding.ivSignaturePreview.setImageURI(uri);
        }
    }

    private void saveData() {
        prefs.saveString(PrefsManager.KEY_SHOP_NAME_AR, binding.etNameAr.getText().toString());
        prefs.saveString(PrefsManager.KEY_SHOP_NAME_EN, binding.etNameEn.getText().toString());
        prefs.saveString(PrefsManager.KEY_ADDRESS, binding.etAddress.getText().toString());
        prefs.saveString(PrefsManager.KEY_PHONE, binding.etPhone.getText().toString());
        prefs.saveString(PrefsManager.KEY_TAX_NUMBER, binding.etTaxNumber.getText().toString());
        prefs.saveString(PrefsManager.KEY_CR_NUMBER, binding.etCrNumber.getText().toString());

        Toast.makeText(this, getString(R.string.msg_saved_successfully), Toast.LENGTH_SHORT).show();
        finish();
    }

    private void loadData() {
        binding.etNameAr.setText(prefs.getString(PrefsManager.KEY_SHOP_NAME_AR, ""));
        binding.etNameEn.setText(prefs.getString(PrefsManager.KEY_SHOP_NAME_EN, ""));
        binding.etAddress.setText(prefs.getString(PrefsManager.KEY_ADDRESS, ""));
        binding.etPhone.setText(prefs.getString(PrefsManager.KEY_PHONE, ""));
        binding.etTaxNumber.setText(prefs.getString(PrefsManager.KEY_TAX_NUMBER, ""));
        binding.etCrNumber.setText(prefs.getString(PrefsManager.KEY_CR_NUMBER, ""));

        // تحميل الصور (استخدمنا try-catch لتجنب الأخطاء في المسارات)
        try {
            String logo = prefs.getString(PrefsManager.KEY_LOGO_PATH, "");
            if (!logo.isEmpty()) binding.ivLogoPreview.setImageURI(Uri.parse(logo));

            String stamp = prefs.getString(PrefsManager.KEY_STAMP_PATH, "");
            if (!stamp.isEmpty()) binding.ivStampPreview.setImageURI(Uri.parse(stamp));

            String sig = prefs.getString(PrefsManager.KEY_SIGNATURE_PATH, "");
            if (!sig.isEmpty()) binding.ivSignaturePreview.setImageURI(Uri.parse(sig));
        } catch (Exception e) { e.printStackTrace(); }
    }
}