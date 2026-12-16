package com.hpp.accountantpro.ui.inventory;

import com.hpp.accountantpro.ui.base.BasicActivity;
import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.widget.ArrayAdapter;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.lifecycle.ViewModelProvider;
import com.bumptech.glide.Glide; // مكتبة لعرض الصور (تأكد من إضافتها في gradle) أو استخدم setImageURI
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanner;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.data.entities.Store;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.enums.ProductType;
import com.hpp.accountantpro.databinding.ActivityAddProductBinding;
import com.hpp.accountantpro.utils.SessionManager;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class AddProductActivity extends BasicActivity {

    private ActivityAddProductBinding binding;
    private ProductViewModel viewModel;
    private GmsBarcodeScanner scanner;
    private String selectedImagePath = null;
    private Long selectedExpiryDate = null;
    private boolean isEditMode = false;
    private Product currentProduct;
    private String selectedStoreId = null;
    private String selectedSupplierId = null;
    private Uri photoURI; // لحفظ مسار الصورة الملتقطة بالكاميرا

    // نتيجة التقاط صورة بالكاميرا
    private final ActivityResultLauncher<Uri> takePictureLauncher = registerForActivityResult(
            new ActivityResultContracts.TakePicture(),
            success -> {
                if (success) {
                    binding.ivProductImage.setImageURI(photoURI);
                    selectedImagePath = photoURI != null ? photoURI.toString() : null;
                }
            }
    );

    // نتيجة اختيار صورة من المعرض
    private final ActivityResultLauncher<String> pickImageLauncher = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri != null) {
                    binding.ivProductImage.setImageURI(uri);
                    photoURI = uri;
                    selectedImagePath = uri.toString();
                }
            }
    );

    // صلاحية الكاميرا
    private final ActivityResultLauncher<String> requestPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            isGranted -> {
                if (isGranted) openCamera();
                else Toast.makeText(this, getString(R.string.err_camera_permission_required), Toast.LENGTH_SHORT).show();
            }
    );
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAddProductBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // 1. التحقق من الصلاحيات
        User user = SessionManager.getInstance(this).getCurrentUser();
        if (user != null && !user.canAccessInventory && !user.isSuperAdmin) {
            Toast.makeText(this, getString(R.string.err_no_inventory_permission), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        viewModel = new ViewModelProvider(this).get(ProductViewModel.class);
        if (com.hpp.accountantpro.utils.GmsHelper.isGmsAvailable(this)) {
            try { scanner = GmsBarcodeScanning.getClient(this); } catch (Throwable t) { scanner = null; }
        }
        if (getIntent().hasExtra("PRODUCT_ID")) {
            isEditMode = true;
            String prodId = getIntent().getStringExtra("PRODUCT_ID");
            binding.topBar.toolbar.setTitle(getString(R.string.title_edit_product)); // تأكد من وجود ID للعنوان
            binding.etOpeningStock.setEnabled(false); // لا يمكن تعديل الرصيد من هنا
            loadProductData(prodId);
        }
        setupUI();
        setupListeners();
        observeViewModel();
    }
    private void loadProductData(String id) {
        AppDatabase.getDatabase(this).productDao().getProductById(id).observe(this, product -> {
            if (product != null) {
                currentProduct = product;
                binding.etName.setText(product.name != null ? product.name : "");
                binding.etBarcode.setText(product.barcode != null ? product.barcode : "");
                binding.etSellPrice.setText(String.valueOf(product.sellPriceRetail));
                binding.etCostPrice.setText(String.valueOf(product.costPrice));
                binding.etWholesalePrice.setText(String.valueOf(product.sellPriceWholesale));
                binding.etMinStock.setText(String.valueOf(product.minStockAlert));
                if (product.unitName != null && !product.unitName.isEmpty()) {
                    binding.actUnit.setText(product.unitName, false);
                }
                if (product.categoryName != null && !product.categoryName.isEmpty()) {
                    binding.actCategory.setText(product.categoryName, false);
                }
                if (product.expiryDate != null && product.expiryDate > 0) {
                    selectedExpiryDate = product.expiryDate;
                    SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                    binding.etExpiryDate.setText(sdf.format(new Date(product.expiryDate)));
                }
                if (product.imagePath != null && !product.imagePath.isEmpty()) {
                    selectedImagePath = product.imagePath;
                    try { binding.ivProductImage.setImageURI(Uri.parse(product.imagePath)); } catch (Exception ignored) {}
                }
                if (product.defaultStoreId != null && !product.defaultStoreId.isEmpty()) {
                    selectedStoreId = product.defaultStoreId;
                }
                if (product.defaultSupplierId != null && !product.defaultSupplierId.isEmpty()) {
                    selectedSupplierId = product.defaultSupplierId;
                }
            }
        });
    }
    private void setupUI() {
        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                isEditMode ? getString(R.string.title_edit_product) : getString(R.string.add_new_item),
                R.drawable.ic_back_arrow, null);

        // تعبئة القوائم المنسدلة (بيانات تجريبية، يمكن جلبها من DB لاحقاً)
        String[] units = {getString(R.string.piece), getString(R.string.unit_box), getString(R.string.unit_carton), getString(R.string.unit_kg), getString(R.string.unit_meter)};
        String[] categories = {getString(R.string.cat_food), getString(R.string.cat_electronics), getString(R.string.cat_clothing), getString(R.string.cat_other)};

        binding.actUnit.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, units));
        binding.actCategory.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, categories));
    }

    private void setupListeners() {
        // زر الباركود
        if (binding.tilBarcode != null) binding.tilBarcode.setEndIconOnClickListener(v -> startScan());

        // زر الصورة
//        binding.btnAddImage.setOnClickListener(v -> pickImage());
        binding.btnAddImage.setOnClickListener(v -> showImageSourceDialog());
        // حقل التاريخ
        binding.etExpiryDate.setOnClickListener(v -> showDatePicker());

        // زر الحفظ
        binding.btnSave.setOnClickListener(v -> saveProduct());
        setupSpinners();
    }
    /*


     */
    private void setupSpinners() {
        // أ. المخازن
        viewModel.getAllStores().observe(this, stores -> {
            List<String> names = new ArrayList<>();
            for (Store s : stores) names.add(s.name);

            ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, names);
            binding.actStore.setAdapter(adapter);
            if (!stores.isEmpty()) {
                if (selectedStoreId == null) {
                    selectedStoreId = stores.get(0).id;
                    binding.actStore.setText(stores.get(0).name, false);
                } else {
                    for (Store s : stores) {
                        if (selectedStoreId.equals(s.id)) {
                            binding.actStore.setText(s.name, false);
                            break;
                        }
                    }
                }
            }
            binding.actStore.setOnItemClickListener((parent, v, pos, id) -> selectedStoreId = stores.get(pos).id);
        });

        // ب. الموردين
        viewModel.getAllSuppliers().observe(this, suppliers -> {
            List<String> names = new ArrayList<>();
            for (Partner p : suppliers) names.add(p.name);

            ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, names);
            binding.actSupplier.setAdapter(adapter);
            if (selectedSupplierId != null) {
                for (Partner p : suppliers) {
                    if (selectedSupplierId.equals(p.id)) {
                        binding.actSupplier.setText(p.name, false);
                        break;
                    }
                }
            }
            binding.actSupplier.setOnItemClickListener((parent, v, pos, id) -> selectedSupplierId = suppliers.get(pos).id);
        });
    }

    // 2. ديالوج اختيار مصدر الصورة
    private void showImageSourceDialog() {
        String[] options = {getString(R.string.option_take_photo), getString(R.string.option_choose_gallery)};
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.product_image))
                .setItems(options, (dialog, which) -> {
                    if (which == 0) {
                        checkCameraPermission();
                    } else {
                        pickImageLauncher.launch("image/*");
                    }
                })
                .show();
    }

    private void checkCameraPermission() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            openCamera();
        } else {
            requestPermissionLauncher.launch(Manifest.permission.CAMERA);
        }
    }

    private void openCamera() {
        try {
            // إنشاء ملف مؤقت للصورة
            File photoFile = new File(getExternalCacheDir(), "product_" + System.currentTimeMillis() + ".jpg");

            // استخدام FileProvider (هام جداً في Android 7+)
            photoURI = FileProvider.getUriForFile(this, getPackageName() + ".provider", photoFile);

            takePictureLauncher.launch(photoURI);
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.err_open_camera, e.getMessage()), Toast.LENGTH_SHORT).show();
        }
    }
    private void startScan() {
        if (scanner == null) {
            Toast.makeText(this, getString(R.string.msg_barcode_scanner_under_dev), Toast.LENGTH_SHORT).show();
            return;
        }
        scanner.startScan()
                .addOnSuccessListener(barcode -> binding.etBarcode.setText(barcode.getRawValue()))
                .addOnFailureListener(e -> Toast.makeText(this, getString(R.string.err_scan_failed, e.getMessage()), Toast.LENGTH_SHORT).show());
    }

    // --- اختيار صورة ---
    private void pickImage() {
        Intent intent = new Intent(Intent.ACTION_PICK, MediaStore.Images.Media.EXTERNAL_CONTENT_URI);
        imagePickerLauncher.launch(intent);
    }

    private final ActivityResultLauncher<Intent> imagePickerLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    Uri selectedImage = result.getData().getData();
                    selectedImagePath = selectedImage.toString();
                    // عرض الصورة
                    binding.ivProductImage.setImageURI(selectedImage);
                }
            }
    );

    // --- اختيار التاريخ ---
    private void showDatePicker() {
        MaterialDatePicker<Long> datePicker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(getString(R.string.expiry_date))
                .setSelection(MaterialDatePicker.todayInUtcMilliseconds())
                .build();

        datePicker.addOnPositiveButtonClickListener(selection -> {
            selectedExpiryDate = selection;
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            binding.etExpiryDate.setText(sdf.format(new Date(selection)));
        });

        datePicker.show(getSupportFragmentManager(), "EXPIRY_DATE");
    }

    // --- الحفظ ---
        private String normalizeNullableId(String rawId) {
        if (rawId == null) return null;
        String trimmed = rawId.trim();
        if (trimmed.isEmpty() || "DEFAULT".equals(trimmed) || "DEFAULT_STORE_ID".equals(trimmed) || "MAIN_STORE_UUID".equals(trimmed)) {
            return null;
        }
        return trimmed;
    }

    private double parseDoubleSafe(String raw, double defVal) {
        if (raw == null) return defVal;
        String cleaned = raw.trim().replace(",", ".");
        if (cleaned.isEmpty()) return defVal;
        try {
            return Double.parseDouble(cleaned);
        } catch (NumberFormatException e) {
            return defVal;
        }
    }

    private void saveProduct() {
        String name = binding.etName.getText() != null ? binding.etName.getText().toString().trim() : "";
        String barcode = binding.etBarcode.getText() != null ? binding.etBarcode.getText().toString().trim() : "";
        String priceStr = binding.etSellPrice.getText() != null ? binding.etSellPrice.getText().toString().trim() : "";
        String costStr = binding.etCostPrice.getText() != null ? binding.etCostPrice.getText().toString().trim() : "";
        String wholesaleStr = binding.etWholesalePrice.getText() != null ? binding.etWholesalePrice.getText().toString().trim() : "";
        String stockStr = binding.etOpeningStock.getText() != null ? binding.etOpeningStock.getText().toString().trim() : "";
        String minStockStr = binding.etMinStock.getText() != null ? binding.etMinStock.getText().toString().trim() : "";

        if (name.isEmpty() || priceStr.isEmpty()) {
            Toast.makeText(this, getString(R.string.err_name_and_price_required), Toast.LENGTH_SHORT).show();
            return;
        }
        if (currentProduct == null) currentProduct = new Product();

        currentProduct.name = name;
        // مهم جداً: الباركود الفارغ يُحفظ كـ null حتى لا يتعارض مع فهرس UNIQUE في SQLite
        currentProduct.barcode = barcode.isEmpty() ? null : barcode;

        double sellPrice = parseDoubleSafe(priceStr, -1);
        if (sellPrice < 0) {
            binding.etSellPrice.setError(getString(R.string.err_invalid_amount));
            return;
        }
        currentProduct.sellPriceRetail = sellPrice;
        currentProduct.costPrice = parseDoubleSafe(costStr, 0.0);
        currentProduct.sellPriceWholesale = wholesaleStr.isEmpty() ? sellPrice : parseDoubleSafe(wholesaleStr, sellPrice);

        currentProduct.unitName = binding.actUnit.getText() != null ? binding.actUnit.getText().toString().trim() : "";
        currentProduct.categoryName = binding.actCategory.getText() != null ? binding.actCategory.getText().toString().trim() : "";
        currentProduct.type = ProductType.GOODS.name();
        currentProduct.imagePath = selectedImagePath;
        currentProduct.expiryDate = selectedExpiryDate;
        currentProduct.minStockAlert = parseDoubleSafe(minStockStr, 0.0);
        currentProduct.defaultStoreId = normalizeNullableId(selectedStoreId);
        currentProduct.defaultSupplierId = normalizeNullableId(selectedSupplierId);

        double openingStock = parseDoubleSafe(stockStr, 0.0);
        viewModel.saveOrUpdateProduct(currentProduct, openingStock,
                selectedStoreId != null ? selectedStoreId : "DEFAULT_STORE_ID", isEditMode);
    }

    private void observeViewModel() {
        viewModel.getStatusMessage().observe(this, msg -> {
            if ("SUCCESS".equals(msg) || "ADDED".equals(msg) || "UPDATED".equals(msg)) {
                Toast.makeText(this, getString(R.string.msg_product_saved), Toast.LENGTH_SHORT).show();
                finish();
            } else {
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
            }
        });
    }
}