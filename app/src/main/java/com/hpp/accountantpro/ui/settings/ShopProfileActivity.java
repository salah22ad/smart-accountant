package com.hpp.accountantpro.ui.settings;
import com.hpp.accountantpro.utils.AppExecutors;

import android.net.Uri;
import android.os.Bundle;
import android.widget.ImageView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;

import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ActivityShopProfileBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.ImageMediaManager;
import com.hpp.accountantpro.utils.PrefsManager;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executors;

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
        final String type = currentImageType;
        if (type == null || type.isEmpty()) return;
        final String mediaId = ImageMediaManager.buildCompanyMediaId(type);

        AppExecutors.get().io().execute(() -> {
            ImageMediaManager.MediaResult res = ImageMediaManager.persistCompressedImageFromUri(this, uri, mediaId);
            if (res == null) {
                runOnUiThread(() -> Toast.makeText(this, R.string.err_image_process_failed, Toast.LENGTH_SHORT).show());
                return;
            }

            if ("logo".equals(type)) {
                prefs.saveString(PrefsManager.KEY_LOGO_PATH, res.localPath);
                prefs.saveString(PrefsManager.KEY_LOGO_HASH, res.hash);
            } else if ("stamp".equals(type)) {
                prefs.saveString(PrefsManager.KEY_STAMP_PATH, res.localPath);
                prefs.saveString(PrefsManager.KEY_STAMP_HASH, res.hash);
            } else if ("signature".equals(type)) {
                prefs.saveString(PrefsManager.KEY_SIGNATURE_PATH, res.localPath);
                prefs.saveString(PrefsManager.KEY_SIGNATURE_HASH, res.hash);
            }

            ImageMediaManager.uploadMediaAsync(this, res.mediaId, "COMPANY_BRAND", res.localPath, res.hash);
            syncBrandMetadataToCloud();

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                ImageView target = "logo".equals(type) ? binding.ivLogoPreview
                        : ("stamp".equals(type) ? binding.ivStampPreview : binding.ivSignaturePreview);
                ImageMediaManager.displayLocalFile(target, res.localPath, R.drawable.ic_image_placeholder, false);
                Toast.makeText(this, R.string.msg_image_saved_compressed, Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void saveData() {
        String nameAr = binding.etNameAr.getText() != null ? binding.etNameAr.getText().toString().trim() : "";
        String nameEn = binding.etNameEn.getText() != null ? binding.etNameEn.getText().toString().trim() : "";
        String address = binding.etAddress.getText() != null ? binding.etAddress.getText().toString().trim() : "";
        String phone = binding.etPhone.getText() != null ? binding.etPhone.getText().toString().trim() : "";
        String taxNum = binding.etTaxNumber.getText() != null ? binding.etTaxNumber.getText().toString().trim() : "";
        String crNum = binding.etCrNumber.getText() != null ? binding.etCrNumber.getText().toString().trim() : "";

        prefs.saveString(PrefsManager.KEY_SHOP_NAME_AR, nameAr);
        prefs.saveString(PrefsManager.KEY_SHOP_NAME_EN, nameEn);
        prefs.saveString(PrefsManager.KEY_ADDRESS, address);
        prefs.saveString(PrefsManager.KEY_PHONE, phone);
        prefs.saveString(PrefsManager.KEY_TAX_NUMBER, taxNum);
        prefs.saveString(PrefsManager.KEY_CR_NUMBER, crNum);

        com.hpp.accountantpro.utils.ButtonProgress progress=new com.hpp.accountantpro.utils.ButtonProgress(binding.btnSaveProfile);
        progress.busy(true);
        syncBrandMetadataToCloud().addOnCompleteListener(task -> {
            if (isDestroyed() || isFinishing()) return;
            progress.busy(false);
            if (!task.isSuccessful()) {
                Toast.makeText(this,getString(R.string.err_save_failed,task.getException().getLocalizedMessage()),Toast.LENGTH_LONG).show();
                return;
            }
            finishSaved();
        });
    }

    private void finishSaved() {
        Toast.makeText(this, getString(R.string.msg_saved_successfully), Toast.LENGTH_SHORT).show();
        finish();
    }

    private com.google.android.gms.tasks.Task<Void> syncBrandMetadataToCloud() {
        String authType = prefs.getString(PrefsManager.KEY_AUTH_TYPE, "GUEST");
        String companyId = prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID, "");
        if ("GUEST".equals(authType) || "EMPLOYEE".equals(authType) || companyId.trim().isEmpty()) return com.google.android.gms.tasks.Tasks.forResult(null);

        try {
            Map<String, Object> upd = new HashMap<>();
            upd.put("name", prefs.getString(PrefsManager.KEY_SHOP_NAME_AR, ""));
            upd.put("nameEn", prefs.getString(PrefsManager.KEY_SHOP_NAME_EN, ""));
            upd.put("address", prefs.getString(PrefsManager.KEY_ADDRESS, ""));
            upd.put("phone", prefs.getString(PrefsManager.KEY_PHONE, ""));
            upd.put("taxNumber", prefs.getString(PrefsManager.KEY_TAX_NUMBER, ""));
            upd.put("crNumber", prefs.getString(PrefsManager.KEY_CR_NUMBER, ""));
            upd.put("logoHash", prefs.getString(PrefsManager.KEY_LOGO_HASH, ""));
            upd.put("stampHash", prefs.getString(PrefsManager.KEY_STAMP_HASH, ""));
            upd.put("signatureHash", prefs.getString(PrefsManager.KEY_SIGNATURE_HASH, ""));
            upd.put("serverUpdatedAt", FieldValue.serverTimestamp());

            return FirebaseFirestore.getInstance()
                    .collection("companies")
                    .document(companyId)
                    .set(upd, SetOptions.merge());
        } catch (Exception error) {
            return com.google.android.gms.tasks.Tasks.forException(error);
        }
    }

    private void loadData() {
        binding.etNameAr.setText(prefs.getString(PrefsManager.KEY_SHOP_NAME_AR, ""));
        binding.etNameEn.setText(prefs.getString(PrefsManager.KEY_SHOP_NAME_EN, ""));
        binding.etAddress.setText(prefs.getString(PrefsManager.KEY_ADDRESS, ""));
        binding.etPhone.setText(prefs.getString(PrefsManager.KEY_PHONE, ""));
        binding.etTaxNumber.setText(prefs.getString(PrefsManager.KEY_TAX_NUMBER, ""));
        binding.etCrNumber.setText(prefs.getString(PrefsManager.KEY_CR_NUMBER, ""));

        ImageMediaManager.loadIntoImageView(
                this, binding.ivLogoPreview,
                prefs.getString(PrefsManager.KEY_LOGO_PATH, ""),
                ImageMediaManager.MEDIA_COMPANY_LOGO,
                prefs.getString(PrefsManager.KEY_LOGO_HASH, ""),
                R.drawable.ic_image_placeholder, false);

        ImageMediaManager.loadIntoImageView(
                this, binding.ivStampPreview,
                prefs.getString(PrefsManager.KEY_STAMP_PATH, ""),
                ImageMediaManager.MEDIA_COMPANY_STAMP,
                prefs.getString(PrefsManager.KEY_STAMP_HASH, ""),
                R.drawable.ic_image_placeholder, false);

        ImageMediaManager.loadIntoImageView(
                this, binding.ivSignaturePreview,
                prefs.getString(PrefsManager.KEY_SIGNATURE_PATH, ""),
                ImageMediaManager.MEDIA_COMPANY_SIGNATURE,
                prefs.getString(PrefsManager.KEY_SIGNATURE_HASH, ""),
                R.drawable.ic_image_placeholder, false);
    }
}
