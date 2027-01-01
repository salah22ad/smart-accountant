package com.hpp.accountantpro.ui.inventory;
import com.hpp.accountantpro.utils.AppExecutors;

import android.Manifest;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.lifecycle.ViewModelProvider;

import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanner;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.data.entities.ProductUnit;
import com.hpp.accountantpro.data.entities.Store;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.enums.ProductType;
import com.hpp.accountantpro.databinding.ActivityAddProductBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.CatalogPrefsHelper;
import com.hpp.accountantpro.utils.GmsHelper;
import com.hpp.accountantpro.utils.ImageMediaManager;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.UnitConversionHelper;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class AddProductActivity extends BasicActivity {

    private ActivityAddProductBinding binding;
    private ProductViewModel viewModel;
    private GmsBarcodeScanner scanner;
    private PrefsManager prefs;

    private String selectedImagePath = null;
    private String selectedImageMediaId = null;
    private String selectedImageHash = null;
    private String draftProductId = null;
    private File tempCameraFile = null;
    private Long selectedExpiryDate = null;
    private boolean isEditMode = false;
    private boolean existingUnitsLoaded = false;
    private Product currentProduct;
    private boolean storeSheetOpen;
    private String selectedStoreId = null;
    private String selectedSupplierId = null;
    private Uri photoURI;

    private TextInputEditText pendingBarcodeTarget;

    // قائمة صفوف وحدات التعبئة الإضافية (يدعم 1..N وحدة)
    private final List<PackagingUnitRow> unitRows = new ArrayList<>();
    private final List<UnitOption> entryUnitOptions = new ArrayList<>();
    private int selectedCostUnitIndex = 0;
    private int selectedOpeningUnitIndex = 0;
    private int selectedMinStockUnitIndex = 0;
    private boolean minStockUnitManuallySelected = false;
    private boolean minStockEditInitialized = false;
    private boolean suppressExtraUnitsToggle = false;

    private static class UnitOption {
        final String unitId;
        final String shortName;
        final String label;
        final double factorToBase;
        final int unitRowIndex;
        UnitOption(String unitId, String shortName, String label, double factorToBase, int unitRowIndex) {
            this.unitId = unitId;
            this.shortName = shortName;
            this.label = label;
            this.factorToBase = factorToBase;
            this.unitRowIndex = unitRowIndex;
        }
    }

    private class PackagingUnitRow {
        View rootView;
        String existingId;
        TextInputLayout tilName, tilFactor, tilContainsOf, tilSellPrice, tilBarcode;
        AutoCompleteTextView actName, actContainsOf;
        TextInputEditText etFactor, etSellPrice, etBarcode;
        TextView tvPreview;
        CheckBox cbDefaultPurchase;
        ImageButton btnRemove;

        int containsParentIndex = 0; // 0 = Base Unit, k >= 1 = unitRows.get(k - 1)
        boolean priceManuallyEdited = false;
        boolean programmaticPriceUpdate = false;
    }

    private final ActivityResultLauncher<Uri> takePictureLauncher = registerForActivityResult(
            new ActivityResultContracts.TakePicture(),
            success -> {
                if (success && photoURI != null) {
                    processAndPersistProductImage(photoURI, true);
                }
            }
    );

    private final ActivityResultLauncher<String> pickImageLauncher = registerForActivityResult(
            new ActivityResultContracts.GetContent(),
            uri -> {
                if (uri != null) {
                    photoURI = uri;
                    processAndPersistProductImage(uri, false);
                }
            }
    );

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
        binding.etExpiryDays.setText(String.valueOf(com.hpp.accountantpro.utils.StockAuditHelper.warningDays(this)));
        setContentView(binding.getRoot());

        User user = SessionManager.getInstance(this).getCurrentUser();
        if (user != null && !user.canAccessInventory && !user.isSuperAdmin) {
            Toast.makeText(this, getString(R.string.err_no_inventory_permission), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        prefs = PrefsManager.getInstance(this);
        viewModel = new ViewModelProvider(this).get(ProductViewModel.class);
        if (GmsHelper.isGmsAvailable(this)) {
            try { scanner = GmsBarcodeScanning.getClient(this); } catch (Throwable t) { scanner = null; }
        }

        if (getIntent().hasExtra("PRODUCT_ID")) {
            isEditMode = true;
            String prodId = getIntent().getStringExtra("PRODUCT_ID");
            binding.etOpeningStock.setEnabled(false);
            loadProductData(prodId);
        }

        setupUI();
        setupListeners();
        observeViewModel();
    }

    private boolean productLoadedOnce = false; // P1-6: منع مسح تعديلات المستخدم أثناء المزامنة

    private void loadProductData(String id) {
        AppDatabase.getDatabase(this).productDao().getProductById(id).observe(this, product -> {
            if (product != null) {
                // P1-6: تجاهل تحديثات المزامنة اللاحقة حتى لا تُمسح ما يكتبه المستخدم
                if (productLoadedOnce) return;
                productLoadedOnce = true;
                currentProduct = product;
                binding.etName.setText(product.name != null ? product.name : "");
                binding.etBarcode.setText(product.barcode != null ? product.barcode : "");
                binding.etSellPrice.setText(com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(product.sellPriceRetail));
                binding.etCostPrice.setText(com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(product.costPrice));
                binding.etWholesalePrice.setText(com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(product.sellPriceWholesale));
                binding.etMinStock.setText(UnitConversionHelper.formatQty(product.minStockAlert));
                if (product.unitName != null && !product.unitName.isEmpty()) {
                    binding.actUnit.setText(product.unitName, false);
                }
                if (product.categoryName != null && !product.categoryName.isEmpty()) {
                    binding.actCategory.setText(product.categoryName, false);
                }
                binding.etExpiryDays.setText(String.valueOf(product.expiryWarningDays==null
                        ?com.hpp.accountantpro.utils.StockAuditHelper.warningDays(this):product.expiryWarningDays));
                if (product.expiryDate != null && product.expiryDate > 0) {
                    selectedExpiryDate = product.expiryDate;
                    SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                    binding.etExpiryDate.setText(sdf.format(new Date(product.expiryDate)));
                }
                selectedImagePath = product.imagePath;
                selectedImageMediaId = product.imageMediaId;
                selectedImageHash = product.imageHash;
                if ((selectedImagePath != null && !selectedImagePath.isEmpty())
                        || (selectedImageMediaId != null && !selectedImageMediaId.isEmpty())) {
                    ImageMediaManager.loadIntoImageView(
                            this,
                            binding.ivProductImage,
                            selectedImagePath,
                            selectedImageMediaId,
                            selectedImageHash,
                            R.drawable.ic_image_placeholder,
                            true
                    );
                }
                if (product.defaultStoreId != null && !product.defaultStoreId.isEmpty()) {
                    selectedStoreId = product.defaultStoreId;
                }
                if (product.defaultSupplierId != null && !product.defaultSupplierId.isEmpty()) {
                    selectedSupplierId = product.defaultSupplierId;
                }
                refreshAllUnitRowsUI();
            }
        });

        viewModel.getUnitsForProduct(id).observe(this, units -> {
            if (existingUnitsLoaded) return;
            existingUnitsLoaded = true;
            if (units != null && !units.isEmpty()) {
                suppressExtraUnitsToggle = true;
                binding.swHasExtraUnits.setChecked(true);
                suppressExtraUnitsToggle = false;
                binding.layoutExtraUnitsSection.setVisibility(View.VISIBLE);
                binding.containerPackagingUnits.removeAllViews();
                unitRows.clear();
                for (ProductUnit u : units) {
                    addPackagingUnitRow(u);
                }
                refreshAllUnitRowsUI();
            } else {
                minStockEditInitialized = true;
            }
        });
    }

    private void setupUI() {
        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                isEditMode ? getString(R.string.title_edit_product) : getString(R.string.add_new_item),
                R.drawable.ic_back_arrow, null);

        String sym = prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");
        if (sym.isEmpty()) sym = getString(R.string.default_currency_symbol);
        binding.tilCostPrice.setSuffixText(sym);
        binding.tilSellPrice.setSuffixText(sym);
        binding.tilWholesalePrice.setSuffixText(sym);

        refreshUnitsDropdown();
        refreshCategoriesDropdown();

        if (!isEditMode) {
            List<String> units = CatalogPrefsHelper.getAllUnits(this);
            if (!units.isEmpty()) {
                binding.actUnit.setText(units.get(0), false);
            }
            List<String> cats = CatalogPrefsHelper.getAllCategories(this);
            if (!cats.isEmpty()) {
                binding.actCategory.setText(cats.get(0), false);
            }
        }
    }

    private void refreshUnitsDropdown() {
        List<String> units = CatalogPrefsHelper.getAllUnits(this);
        binding.actUnit.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, units));
        for (PackagingUnitRow row : unitRows) {
            row.actName.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, units));
        }
    }

    private void refreshCategoriesDropdown() {
        List<String> categories = CatalogPrefsHelper.getAllCategories(this);
        binding.actCategory.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, categories));
    }

    private void setupListeners() {
        binding.tilBarcode.setEndIconOnClickListener(v -> openCenteredScanner(code -> binding.etBarcode.setText(code)));
        binding.btnGenerateBarcode.setOnClickListener(v -> generateUniqueBarcodeForField(binding.etBarcode));
        binding.btnPrintProductBarcode.setVisibility(isEditMode ? View.VISIBLE : View.GONE);
        binding.btnPrintProductBarcode.setOnClickListener(v -> {
            if (currentProduct != null && currentProduct.id != null) {
                android.content.Intent intent = new android.content.Intent(this, BarcodePrintActivity.class);
                intent.putExtra(BarcodePrintActivity.EXTRA_PRODUCT_ID, currentProduct.id);
                startActivity(intent);
            }
        });
        binding.btnAddImage.setOnClickListener(v -> showImageSourceDialog());
        binding.etExpiryDate.setOnClickListener(v -> showDatePicker());
        binding.btnSave.setOnClickListener(v -> saveProduct());

        binding.btnAddCustomUnit.setOnClickListener(v -> showAddCustomCatalogDialog(true));
        binding.btnAddCustomCategory.setOnClickListener(v -> showAddCustomCatalogDialog(false));

        binding.btnAddCustomStore.setOnClickListener(v -> showStoreSheet(null));
        binding.actUnit.setOnItemClickListener((p, v, pos, id) -> refreshAllUnitRowsUI());

        binding.etSellPrice.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                updateAutoSuggestedRowPrices();
            }
        });

        binding.etCostPrice.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                updateCalculatedBaseCostHint();
            }
        });

        binding.etMinStock.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                updateMinStockBaseHint();
            }
        });

        binding.swHasExtraUnits.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (suppressExtraUnitsToggle) return;
            binding.layoutExtraUnitsSection.setVisibility(isChecked ? View.VISIBLE : View.GONE);
            if (isChecked && unitRows.isEmpty()) {
                addPackagingUnitRow(null);
            }
            refreshAllUnitRowsUI();
        });

        binding.btnAddPackagingUnit.setOnClickListener(v -> {
            addPackagingUnitRow(null);
            refreshAllUnitRowsUI();
        });

        setupSpinners();
    }

    private void showAddCustomCatalogDialog(boolean isUnit) {
        TextInputLayout til = new TextInputLayout(this);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        til.setPadding(pad, pad / 2, pad, 0);
        til.setHint(getString(isUnit ? R.string.hint_custom_unit_name : R.string.hint_custom_category_name));
        TextInputEditText et = new TextInputEditText(til.getContext());
        et.setSingleLine(true);
        til.addView(et);

        new com.hpp.accountantpro.ui.base.ActionSheet(this).title(isUnit ? R.string.title_add_custom_unit : R.string.title_add_custom_category)
                .setView(til)
                .setPositiveButton(R.string.action_add, (d, w) -> {
                    String val = et.getText() != null ? et.getText().toString().trim() : "";
                    if (val.isEmpty()) {
                        Toast.makeText(this, R.string.err_required, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    boolean added = isUnit
                            ? CatalogPrefsHelper.addCustomUnit(this, val)
                            : CatalogPrefsHelper.addCustomCategory(this, val);
                    if (!added) {
                        Toast.makeText(this, R.string.err_custom_item_exists, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (isUnit) {
                        refreshUnitsDropdown();
                        if (!binding.swHasExtraUnits.isChecked()) {
                            binding.actUnit.setText(val, false);
                        }
                        refreshAllUnitRowsUI();
                        Toast.makeText(this, getString(R.string.msg_custom_unit_added, val), Toast.LENGTH_SHORT).show();
                    } else {
                        refreshCategoriesDropdown();
                        binding.actCategory.setText(val, false);
                        Toast.makeText(this, getString(R.string.msg_custom_category_added, val), Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private TextInputEditText storeField(android.widget.LinearLayout form,int label,String value,int limit,int type) {
        TextInputLayout field=new TextInputLayout(this);
        field.setHint(label);
        field.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        float r=14*getResources().getDisplayMetrics().density;
        field.setBoxCornerRadii(r,r,r,r);
        TextInputEditText input=new TextInputEditText(field.getContext());
        input.setInputType(type);
        input.setMaxLines(label==R.string.store_notes?4:1);
        input.setText(value);
        input.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(
                Math.max(limit,input.length()))});
        if(type==android.text.InputType.TYPE_CLASS_PHONE)input.setTextDirection(View.TEXT_DIRECTION_LTR);
        field.addView(input,new android.widget.LinearLayout.LayoutParams(-1,-2));
        var params=new android.widget.LinearLayout.LayoutParams(-1,-2);
        params.topMargin=(int)r;
        form.addView(field,params);
        return input;
    }

    private void showStoreSheet(Store original) {
        if(storeSheetOpen)return;
        var form=new android.widget.LinearLayout(this);
        form.setOrientation(android.widget.LinearLayout.VERTICAL);
        int text=android.text.InputType.TYPE_CLASS_TEXT;
        var name=storeField(form,R.string.hint_store_name,original==null?null:original.name,100,text);
        var location=storeField(form,R.string.hint_store_location,original==null?null:original.location,220,text);
        var keeper=storeField(form,R.string.store_keeper_hint,original==null?null:original.keeper,100,text);
        var phone=storeField(form,R.string.store_phone,original==null?null:original.contactPhone,32,android.text.InputType.TYPE_CLASS_PHONE);
        var notes=storeField(form,R.string.store_notes,original==null?null:original.notes,500,text|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        var dialog=new com.hpp.accountantpro.ui.base.ActionSheet(this)
                .title(original==null?R.string.title_add_store:R.string.store_edit)
                .setMessage(getString(R.string.store_explain)).setView(form)
                .setPositiveButton(R.string.save,null).setNegativeButton(R.string.cancel,null);
        dialog.setOnDismissListener(ignored->storeSheetOpen=false);
        storeSheetOpen=true;
        dialog.show();
        var positiveBtn=dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
        positiveBtn.setOnClickListener(v->{
            if(name.getText().toString().trim().isEmpty()){
                name.setError(getString(R.string.err_required));
                return;
            }
            positiveBtn.setEnabled(false);
            viewModel.saveStore(original,name.getText().toString(),location.getText().toString(),
                    keeper.getText().toString().trim(),phone.getText().toString().trim(),notes.getText().toString().trim(),
                    createdStore -> {
                        if (isFinishing() || isDestroyed()) return;
                        com.hpp.accountantpro.sync.SyncManager.triggerSyncNow(this);
                        selectedStoreId = createdStore.id;
                        binding.actStore.setText(createdStore.name, false);
                        Toast.makeText(this, original==null?getString(R.string.msg_store_added, createdStore.name):getString(R.string.store_saved), Toast.LENGTH_SHORT).show();
                        dialog.dismiss();
                    },
                    errMsg -> {
                        if (isFinishing() || isDestroyed()) return;
                        positiveBtn.setEnabled(true);
                        name.setError(errMsg);
                    });
        });
    }

    private void addPackagingUnitRow(ProductUnit existing) {
        View rowView = LayoutInflater.from(this).inflate(R.layout.item_product_unit_editor, binding.containerPackagingUnits, false);
        PackagingUnitRow row = new PackagingUnitRow();
        row.rootView = rowView;
        row.tilName = rowView.findViewById(R.id.tilUnitRowName);
        row.tilFactor = rowView.findViewById(R.id.tilUnitRowFactor);
        row.tilContainsOf = rowView.findViewById(R.id.tilUnitRowContainsOf);
        row.tilSellPrice = rowView.findViewById(R.id.tilUnitRowSellPrice);
        row.tilBarcode = rowView.findViewById(R.id.tilUnitRowBarcode);
        row.actName = rowView.findViewById(R.id.actUnitRowName);
        row.actContainsOf = rowView.findViewById(R.id.actUnitRowContainsOf);
        row.etFactor = rowView.findViewById(R.id.etUnitRowFactor);
        row.etSellPrice = rowView.findViewById(R.id.etUnitRowSellPrice);
        row.etBarcode = rowView.findViewById(R.id.etUnitRowBarcode);
        row.tvPreview = rowView.findViewById(R.id.tvUnitRowPreview);
        row.cbDefaultPurchase = rowView.findViewById(R.id.cbUnitRowDefaultPurchase);
        row.btnRemove = rowView.findViewById(R.id.btnRemoveUnitRow);

        List<String> allUnits = CatalogPrefsHelper.getAllUnits(this);
        row.actName.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, allUnits));

        if (existing != null) {
            row.existingId = existing.id;
            row.actName.setText(existing.unitName, false);
            row.etFactor.setText(UnitConversionHelper.formatQty(existing.conversionFactor));
            row.containsParentIndex = 0;
            row.priceManuallyEdited = true;
            row.programmaticPriceUpdate = true;
            row.etSellPrice.setText(String.format(Locale.US, "%.2f", existing.sellPriceRetail));
            row.programmaticPriceUpdate = false;
            if (existing.barcode != null) row.etBarcode.setText(existing.barcode);
            row.cbDefaultPurchase.setChecked(existing.isDefaultPurchase);
        } else {
            // اقتراح افتراضي ذكي لأول وحدة (كرتون) وتعيينها افتراضياً للشراء
            if (unitRows.isEmpty()) {
                String carton = getString(R.string.unit_carton);
                if (!carton.equalsIgnoreCase(getBaseUnitName())) {
                    row.actName.setText(carton, false);
                }
                row.cbDefaultPurchase.setChecked(true);
            }
        }

        row.tilBarcode.setEndIconOnClickListener(v -> openCenteredScanner(code -> row.etBarcode.setText(code)));
        View btnGenUnitBc = rowView.findViewById(R.id.btnGenerateUnitBarcode);
        if (btnGenUnitBc != null) {
            btnGenUnitBc.setOnClickListener(v -> generateUniqueBarcodeForField(row.etBarcode));
        }

        row.btnRemove.setOnClickListener(v -> {
            int remIdx = unitRows.indexOf(row);
            if (remIdx < 0) return;

            int costRowIdx = (selectedCostUnitIndex > 0 && selectedCostUnitIndex < entryUnitOptions.size())
                    ? entryUnitOptions.get(selectedCostUnitIndex).unitRowIndex : -1;
            int minRowIdx = (selectedMinStockUnitIndex > 0 && selectedMinStockUnitIndex < entryUnitOptions.size())
                    ? entryUnitOptions.get(selectedMinStockUnitIndex).unitRowIndex : -1;
            int openRowIdx = (selectedOpeningUnitIndex > 0 && selectedOpeningUnitIndex < entryUnitOptions.size())
                    ? entryUnitOptions.get(selectedOpeningUnitIndex).unitRowIndex : -1;

            if (costRowIdx == remIdx) {
                UnitOption curCostOpt = entryUnitOptions.get(selectedCostUnitIndex);
                double curCost = parseDoubleSafe(binding.etCostPrice.getText() != null ? binding.etCostPrice.getText().toString() : "", 0.0);
                double baseCostVal = curCostOpt.factorToBase > 1.0
                        ? UnitConversionHelper.calculateBaseUnitCost(curCost, curCostOpt.factorToBase) : curCost;
                binding.etCostPrice.setText(baseCostVal > 0.0 ? String.format(Locale.US, "%.2f", baseCostVal) : "");
                selectedCostUnitIndex = 0;
            }
            if (minRowIdx == remIdx) {
                UnitOption curMinOpt = entryUnitOptions.get(selectedMinStockUnitIndex);
                double curMin = parseDoubleSafe(binding.etMinStock.getText() != null ? binding.etMinStock.getText().toString() : "", 0.0);
                double baseMinVal = UnitConversionHelper.toBaseQuantity(curMin, curMinOpt.factorToBase);
                binding.etMinStock.setText(UnitConversionHelper.formatQty(baseMinVal));
                selectedMinStockUnitIndex = 0;
                minStockUnitManuallySelected = true;
            }
            if (openRowIdx == remIdx) {
                selectedOpeningUnitIndex = 0;
            }

            int newCostRowIdx = (costRowIdx > remIdx) ? (costRowIdx - 1) : ((costRowIdx == remIdx) ? -1 : costRowIdx);
            int newMinRowIdx = (minRowIdx > remIdx) ? (minRowIdx - 1) : ((minRowIdx == remIdx) ? -1 : minRowIdx);
            int newOpenRowIdx = (openRowIdx > remIdx) ? (openRowIdx - 1) : ((openRowIdx == remIdx) ? -1 : openRowIdx);

            binding.containerPackagingUnits.removeView(row.rootView);
            unitRows.remove(row);
            for (PackagingUnitRow other : unitRows) {
                if (other.containsParentIndex == remIdx + 1) {
                    other.containsParentIndex = 0;
                } else if (other.containsParentIndex > remIdx + 1) {
                    other.containsParentIndex -= 1;
                }
            }
            if (unitRows.isEmpty()) {
                suppressExtraUnitsToggle = true;
                binding.swHasExtraUnits.setChecked(false);
                binding.layoutExtraUnitsSection.setVisibility(View.GONE);
                suppressExtraUnitsToggle = false;
            }
            refreshAllUnitRowsUI();
            if (newCostRowIdx >= 0) selectedCostUnitIndex = findOptionIndexByRow(newCostRowIdx, 0);
            if (newMinRowIdx >= 0) selectedMinStockUnitIndex = findOptionIndexByRow(newMinRowIdx, selectedMinStockUnitIndex);
            if (newOpenRowIdx >= 0) selectedOpeningUnitIndex = findOptionIndexByRow(newOpenRowIdx, 0);
            if (newCostRowIdx >= 0 || newMinRowIdx >= 0 || newOpenRowIdx >= 0) {
                refreshCostAndOpeningUnitPickers();
            }
        });

        row.cbDefaultPurchase.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                for (PackagingUnitRow other : unitRows) {
                    if (other != row && other.cbDefaultPurchase.isChecked()) {
                        other.cbDefaultPurchase.setChecked(false);
                    }
                }
            }
        });

        TextWatcher rowWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                refreshAllUnitRowsUI();
            }
        };
        row.actName.addTextChangedListener(rowWatcher);
        row.etFactor.addTextChangedListener(rowWatcher);

        row.etSellPrice.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (!row.programmaticPriceUpdate) {
                    String txt = s != null ? s.toString().trim() : "";
                    row.priceManuallyEdited = !txt.isEmpty();
                }
            }
        });

        unitRows.add(row);
        binding.containerPackagingUnits.addView(rowView);
        com.hpp.accountantpro.utils.NumericInputHelper.applyToViewTree(this, rowView);
        com.hpp.accountantpro.utils.InputHintHelper.applyToViewTree(this, rowView);
    }

    private String getBaseUnitName() {
        String u = binding.actUnit.getText() != null ? binding.actUnit.getText().toString().trim() : "";
        return u.isEmpty() ? getString(R.string.piece) : u;
    }

    private double resolveTotalFactorToBase(int rowIndex) {
        if (rowIndex < 0 || rowIndex >= unitRows.size()) return 1.0;
        PackagingUnitRow row = unitRows.get(rowIndex);
        double direct = parseDoubleSafe(row.etFactor.getText() != null ? row.etFactor.getText().toString() : "", 0.0);
        if (direct <= 0.0) return 0.0;
        if (row.containsParentIndex <= 0 || row.containsParentIndex > rowIndex) {
            return direct;
        }
        double parentFactor = resolveTotalFactorToBase(row.containsParentIndex - 1);
        return UnitConversionHelper.resolveChainedFactor(direct, parentFactor > 0.0 ? parentFactor : 1.0);
    }

    private void refreshAllUnitRowsUI() {
        String baseUnit = getBaseUnitName();

        for (int i = 0; i < unitRows.size(); i++) {
            final int idx = i;
            PackagingUnitRow row = unitRows.get(i);

            // قائمة الوحدات التي يمكن لهذه الوحدة أن تحتوي عليها (الأساسية + الوحدات السابقة فقط لمنع الحلقات)
            List<String> parentNames = new ArrayList<>();
            parentNames.add(baseUnit);
            for (int prev = 0; prev < i; prev++) {
                String pName = unitRows.get(prev).actName.getText() != null
                        ? unitRows.get(prev).actName.getText().toString().trim() : "";
                parentNames.add(pName.isEmpty() ? ("#" + (prev + 1)) : pName);
            }
            if (row.containsParentIndex >= parentNames.size()) {
                row.containsParentIndex = 0;
            }
            row.actContainsOf.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, parentNames));
            row.actContainsOf.setText(parentNames.get(row.containsParentIndex), false);
            row.actContainsOf.setOnItemClickListener((parent, v, pos, id) -> {
                row.containsParentIndex = pos;
                refreshAllUnitRowsUI();
            });

            String unitName = row.actName.getText() != null ? row.actName.getText().toString().trim() : "";
            String factorStr = row.etFactor.getText() != null ? row.etFactor.getText().toString().trim() : "";
            double directFactor = parseDoubleSafe(factorStr, -1.0);
            String parentLabel = parentNames.get(row.containsParentIndex);

            if (!factorStr.isEmpty()) {
                if (!UnitConversionHelper.isValidDirectFactor(directFactor)) {
                    String errMsg = getString(R.string.err_unit_factor_must_exceed_one,
                            unitName.isEmpty() ? getString(R.string.unit) : unitName, parentLabel);
                    row.tilFactor.setError(getString(R.string.err_invalid_amount));
                    row.tvPreview.setVisibility(View.VISIBLE);
                    row.tvPreview.setText(errMsg);
                    row.tvPreview.setTextColor(ContextCompat.getColor(this, R.color.error_color));
                } else {
                    row.tilFactor.setError(null);
                    double totalToBase = resolveTotalFactorToBase(idx);
                    row.tvPreview.setVisibility(View.VISIBLE);
                    row.tvPreview.setTextColor(ContextCompat.getColor(this, R.color.primary_color));
                    String preview = getString(R.string.unit_conversion_preview_fmt,
                            unitName.isEmpty() ? "?" : unitName,
                            UnitConversionHelper.formatQty(directFactor),
                            parentLabel);
                    if (row.containsParentIndex > 0) {
                        preview += "  (= " + UnitConversionHelper.formatQty(totalToBase) + " " + baseUnit + ")";
                    }
                    row.tvPreview.setText(preview);
                }
            } else {
                row.tilFactor.setError(null);
                row.tvPreview.setVisibility(View.GONE);
            }
        }

        updateAutoSuggestedRowPrices();
        refreshCostAndOpeningUnitPickers();
    }

    private void updateAutoSuggestedRowPrices() {
        double baseSell = parseDoubleSafe(binding.etSellPrice.getText() != null ? binding.etSellPrice.getText().toString() : "", 0.0);
        if (baseSell <= 0.0) return;
        for (int i = 0; i < unitRows.size(); i++) {
            PackagingUnitRow row = unitRows.get(i);
            if (!row.priceManuallyEdited) {
                double totalFactor = resolveTotalFactorToBase(i);
                if (UnitConversionHelper.isValidDirectFactor(totalFactor)) {
                    double suggested = UnitConversionHelper.suggestUnitPrice(baseSell, totalFactor);
                    row.programmaticPriceUpdate = true;
                    row.etSellPrice.setText(String.format(Locale.US, "%.2f", suggested));
                    row.programmaticPriceUpdate = false;
                }
            }
        }
    }

    private int findOptionIndexByRow(int targetRowIndex, int fallbackIndex) {
        for (int i = 1; i < entryUnitOptions.size(); i++) {
            if (entryUnitOptions.get(i).unitRowIndex == targetRowIndex) {
                return i;
            }
        }
        return fallbackIndex;
    }

    private void refreshCostAndOpeningUnitPickers() {
        entryUnitOptions.clear();
        String baseUnit = getBaseUnitName();
        entryUnitOptions.add(new UnitOption(null, baseUnit, baseUnit, 1.0, -1));

        if (binding.swHasExtraUnits.isChecked()) {
            for (int i = 0; i < unitRows.size(); i++) {
                PackagingUnitRow row = unitRows.get(i);
                String name = row.actName.getText() != null ? row.actName.getText().toString().trim() : "";
                double direct = parseDoubleSafe(row.etFactor.getText() != null ? row.etFactor.getText().toString() : "", 0.0);
                double totalFactor = resolveTotalFactorToBase(i);
                if (!name.isEmpty() && UnitConversionHelper.isValidDirectFactor(direct) && totalFactor > 1.0) {
                    entryUnitOptions.add(new UnitOption(
                            row.existingId,
                            name,
                            name + " (" + UnitConversionHelper.formatQty(totalFactor) + " " + baseUnit + ")",
                            totalFactor,
                            i
                    ));
                }
            }
        }

        boolean showUnitPickers = entryUnitOptions.size() > 1;
        binding.tilCostEntryUnit.setVisibility(showUnitPickers ? View.VISIBLE : View.GONE);
        binding.tilOpeningStockUnit.setVisibility((showUnitPickers && !isEditMode) ? View.VISIBLE : View.GONE);
        binding.tilMinStockUnit.setVisibility(showUnitPickers ? View.VISIBLE : View.GONE);

        if (!showUnitPickers) {
            selectedCostUnitIndex = 0;
            selectedOpeningUnitIndex = 0;
            selectedMinStockUnitIndex = 0;
            binding.tvCalculatedBaseCost.setVisibility(View.GONE);
            binding.tvMinStockBaseHint.setVisibility(View.GONE);
            return;
        }

        // تحديد الوحدة الأكبر (أعلى معامل تحويل) لتكون الافتراضية لحد التنبيه
        int largestIdx = 0;
        for (int i = 1; i < entryUnitOptions.size(); i++) {
            if (entryUnitOptions.get(i).factorToBase > entryUnitOptions.get(largestIdx).factorToBase) {
                largestIdx = i;
            }
        }

        if (isEditMode && !minStockEditInitialized && currentProduct != null && existingUnitsLoaded) {
            minStockEditInitialized = true;
            double savedMinBase = currentProduct.minStockAlert;
            String savedUnitId = currentProduct.minStockAlertUnitId;
            int matchedSavedIdx = -1;
            if (savedUnitId != null && !savedUnitId.trim().isEmpty()) {
                for (int i = 1; i < entryUnitOptions.size(); i++) {
                    String optId = entryUnitOptions.get(i).unitId;
                    if (optId != null && savedUnitId.trim().equals(optId.trim())) {
                        matchedSavedIdx = i;
                        break;
                    }
                }
            }
            if (matchedSavedIdx >= 1) {
                selectedMinStockUnitIndex = matchedSavedIdx;
                minStockUnitManuallySelected = true;
                if (savedMinBase > 0.0) {
                    double f = entryUnitOptions.get(matchedSavedIdx).factorToBase;
                    binding.etMinStock.setText(UnitConversionHelper.formatQty(savedMinBase / f));
                }
            } else if (savedMinBase <= 0.0) {
                selectedMinStockUnitIndex = largestIdx;
            } else {
                int bestIdx = 0;
                double bestFactor = 1.0;
                for (int i = 1; i < entryUnitOptions.size(); i++) {
                    double f = entryUnitOptions.get(i).factorToBase;
                    double div = savedMinBase / f;
                    if (savedMinBase + 0.0001 >= f && Math.abs(div - Math.rint(div)) < 0.001 && f > bestFactor) {
                        bestIdx = i;
                        bestFactor = f;
                    }
                }
                selectedMinStockUnitIndex = bestIdx;
                if (bestIdx > 0) {
                    binding.etMinStock.setText(UnitConversionHelper.formatQty(savedMinBase / bestFactor));
                }
            }
        } else if (!isEditMode && !minStockUnitManuallySelected) {
            selectedMinStockUnitIndex = largestIdx;
        }

        if (selectedCostUnitIndex >= entryUnitOptions.size()) selectedCostUnitIndex = 0;
        if (selectedOpeningUnitIndex >= entryUnitOptions.size()) selectedOpeningUnitIndex = 0;
        if (selectedMinStockUnitIndex >= entryUnitOptions.size()) selectedMinStockUnitIndex = largestIdx;

        List<String> labels = new ArrayList<>();
        for (UnitOption o : entryUnitOptions) labels.add(o.label);

        binding.actCostEntryUnit.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, labels));
        binding.actCostEntryUnit.setText(labels.get(selectedCostUnitIndex), false);
        binding.actCostEntryUnit.setOnItemClickListener((p, v, pos, id) -> {
            selectedCostUnitIndex = pos;
            updateCalculatedBaseCostHint();
        });

        binding.actOpeningStockUnit.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, labels));
        binding.actOpeningStockUnit.setText(labels.get(selectedOpeningUnitIndex), false);
        binding.actOpeningStockUnit.setOnItemClickListener((p, v, pos, id) -> selectedOpeningUnitIndex = pos);

        binding.actMinStockUnit.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, labels));
        binding.actMinStockUnit.setText(labels.get(selectedMinStockUnitIndex), false);
        binding.actMinStockUnit.setOnItemClickListener((p, v, pos, id) -> {
            selectedMinStockUnitIndex = pos;
            minStockUnitManuallySelected = true;
            updateMinStockBaseHint();
        });

        updateCalculatedBaseCostHint();
        updateMinStockBaseHint();
    }

    private void updateMinStockBaseHint() {
        if (selectedMinStockUnitIndex <= 0 || selectedMinStockUnitIndex >= entryUnitOptions.size()) {
            binding.tvMinStockBaseHint.setVisibility(View.GONE);
            return;
        }
        double enteredMin = parseDoubleSafe(binding.etMinStock.getText() != null ? binding.etMinStock.getText().toString() : "", 0.0);
        UnitOption opt = entryUnitOptions.get(selectedMinStockUnitIndex);
        if (enteredMin > 0.0 && opt.factorToBase > 1.0) {
            double baseMin = UnitConversionHelper.toBaseQuantity(enteredMin, opt.factorToBase);
            binding.tvMinStockBaseHint.setVisibility(View.VISIBLE);
            binding.tvMinStockBaseHint.setText(getString(
                    R.string.min_stock_base_hint_fmt,
                    UnitConversionHelper.formatQty(enteredMin),
                    opt.shortName,
                    UnitConversionHelper.formatQty(baseMin),
                    getBaseUnitName()));
        } else {
            binding.tvMinStockBaseHint.setVisibility(View.GONE);
        }
    }

    private void updateCalculatedBaseCostHint() {
        if (selectedCostUnitIndex <= 0 || selectedCostUnitIndex >= entryUnitOptions.size()) {
            binding.tvCalculatedBaseCost.setVisibility(View.GONE);
            return;
        }
        double enteredCost = parseDoubleSafe(binding.etCostPrice.getText() != null ? binding.etCostPrice.getText().toString() : "", 0.0);
        double factor = entryUnitOptions.get(selectedCostUnitIndex).factorToBase;
        if (enteredCost > 0.0 && factor > 1.0) {
            double baseCost = UnitConversionHelper.calculateBaseUnitCost(enteredCost, factor);
            binding.tvCalculatedBaseCost.setVisibility(View.VISIBLE);
            binding.tvCalculatedBaseCost.setText(getString(
                    R.string.calculated_base_cost_hint_fmt,
                    String.format(Locale.US, "%,.2f", baseCost),
                    getBaseUnitName()));
        } else {
            binding.tvCalculatedBaseCost.setVisibility(View.GONE);
        }
    }

    private void setupSpinners() {
        viewModel.getAllStores().observe(this, stores -> {
            List<Store> storeSnapshot = (stores != null) ? new ArrayList<>(stores) : new ArrayList<>();
            List<String> names = new ArrayList<>();
            for (Store s : storeSnapshot) names.add(s.name);
            ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, names);
            binding.actStore.setAdapter(adapter);
            User actor=SessionManager.getInstance(this).getCurrentUser();
            binding.btnEditStore.setVisibility(!storeSnapshot.isEmpty() && actor!=null &&
                    (actor.isSuperAdmin || actor.canEditStock)?View.VISIBLE:View.GONE);
            binding.btnEditStore.setOnClickListener(v->{
                for(Store store:storeSnapshot)if(store.id.equals(selectedStoreId)){
                    showStoreSheet(store);
                    return;
                }
            });
            if (!storeSnapshot.isEmpty()) {
                if (selectedStoreId == null) {
                    selectedStoreId = storeSnapshot.get(0).id;
                    binding.actStore.setText(storeSnapshot.get(0).name, false);
                } else {
                    for (Store s : storeSnapshot) {
                        if (selectedStoreId.equals(s.id)) {
                            binding.actStore.setText(s.name, false);
                            break;
                        }
                    }
                }
            }
            binding.actStore.setOnItemClickListener((parent, v, pos, id) -> {
                if (pos >= 0 && pos < storeSnapshot.size()) {
                    selectedStoreId = storeSnapshot.get(pos).id;
                }
            });
        });

        viewModel.getAllSuppliers().observe(this, suppliers -> {
            List<Partner> supplierSnapshot = (suppliers != null) ? new ArrayList<>(suppliers) : new ArrayList<>();
            List<String> names = new ArrayList<>();
            for (Partner p : supplierSnapshot) names.add(p.name);
            ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, names);
            binding.actSupplier.setAdapter(adapter);
            if (selectedSupplierId != null) {
                for (Partner p : supplierSnapshot) {
                    if (selectedSupplierId.equals(p.id)) {
                        binding.actSupplier.setText(p.name, false);
                        break;
                    }
                }
            }
            binding.actSupplier.setOnItemClickListener((parent, v, pos, id) -> {
                if (pos >= 0 && pos < supplierSnapshot.size()) {
                    selectedSupplierId = supplierSnapshot.get(pos).id;
                }
            });
        });
    }

    private void showImageSourceDialog() {
        String[] options = {getString(R.string.option_take_photo), getString(R.string.option_choose_gallery)};
        new com.hpp.accountantpro.ui.base.ActionSheet(this).title(getString(R.string.product_image))
                .setItems(options, (dialog, which) -> {
                    if (which == 0) checkCameraPermission();
                    else pickImageLauncher.launch("image/*");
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

    private String ensureProductIdForMedia() {
        if (currentProduct != null && currentProduct.id != null && !currentProduct.id.trim().isEmpty()) {
            return currentProduct.id;
        }
        if (draftProductId == null || draftProductId.isEmpty()) {
            draftProductId = java.util.UUID.randomUUID().toString();
        }
        return draftProductId;
    }

    private void processAndPersistProductImage(Uri sourceUri, boolean deleteTempCameraAfter) {
        final String mediaId = ImageMediaManager.buildProductMediaId(ensureProductIdForMedia());
        AppExecutors.get().io().execute(() -> {
            ImageMediaManager.MediaResult res = ImageMediaManager.persistCompressedImageFromUri(this, sourceUri, mediaId);
            if (deleteTempCameraAfter && tempCameraFile != null && tempCameraFile.exists()) {
                try { tempCameraFile.delete(); } catch (Exception ignored) {}
                tempCameraFile = null;
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                if (res != null) {
                    selectedImagePath = res.localPath;
                    selectedImageMediaId = res.mediaId;
                    selectedImageHash = res.hash;
                    ImageMediaManager.displayLocalFile(binding.ivProductImage, res.localPath, R.drawable.ic_image_placeholder, true);
                    Toast.makeText(this, R.string.msg_image_saved_compressed, Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, R.string.err_image_process_failed, Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private void openCamera() {
        try {
            tempCameraFile = new File(getExternalCacheDir(), "product_" + System.currentTimeMillis() + ".jpg");
            photoURI = FileProvider.getUriForFile(this, getPackageName() + ".provider", tempCameraFile);
            takePictureLauncher.launch(photoURI);
        } catch (Exception e) {
            Toast.makeText(this, getString(R.string.err_open_camera, e.getMessage()), Toast.LENGTH_SHORT).show();
        }
    }

    private void openCenteredScanner(com.hpp.accountantpro.ui.common.BarcodeScannerDialogFragment.OnScan cb){
        com.hpp.accountantpro.ui.common.BarcodeScannerDialogFragment dlg = new com.hpp.accountantpro.ui.common.BarcodeScannerDialogFragment();
        dlg.setOnScanListener(cb);
        dlg.show(getSupportFragmentManager(), "centered_scanner");
    }
    private void generateUniqueBarcodeForField(TextInputEditText targetField) {
        if (targetField == null) return;
        final java.util.HashSet<String> inForm = new java.util.HashSet<>();
        String mainBc = binding.etBarcode.getText() != null ? binding.etBarcode.getText().toString().trim() : "";
        if (!mainBc.isEmpty()) inForm.add(mainBc);
        for (PackagingUnitRow r : unitRows) {
            String ubc = r.etBarcode.getText() != null ? r.etBarcode.getText().toString().trim() : "";
            if (!ubc.isEmpty()) inForm.add(ubc);
        }
        AppExecutors.get().io().execute(() -> {
            AppDatabase db = AppDatabase.getDatabase(getApplicationContext());
            String generated = com.hpp.accountantpro.utils.BarcodeGenerator.generateInternalEan13();
            for (int attempt = 0; attempt < 25; attempt++) {
                boolean dupLocal = inForm.contains(generated);
                boolean dupDb = db.productDao().checkBarcodeExists(generated) > 0
                        || db.productUnitDao().countBarcodeAnywhereSync(generated) > 0;
                if (!dupLocal && !dupDb) break;
                generated = com.hpp.accountantpro.utils.BarcodeGenerator.generateInternalEan13();
            }
            final String finalCode = generated;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                targetField.setText(finalCode);
                Toast.makeText(this, R.string.msg_barcode_generated, Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void startScan(TextInputEditText targetField) {
        if (scanner == null) {
            Toast.makeText(this, getString(R.string.msg_barcode_scanner_under_dev), Toast.LENGTH_SHORT).show();
            return;
        }
        pendingBarcodeTarget = targetField;
        scanner.startScan()
                .addOnSuccessListener(barcode -> {
                    if (pendingBarcodeTarget != null && barcode.getRawValue() != null) {
                        pendingBarcodeTarget.setText(barcode.getRawValue());
                    }
                })
                .addOnFailureListener(e -> Toast.makeText(this, getString(R.string.err_scan_failed, e.getMessage()), Toast.LENGTH_SHORT).show());
    }

    private void showDatePicker() {
        MaterialDatePicker<Long> datePicker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(getString(R.string.expiry_date))
                .setSelection(selectedExpiryDate != null ? selectedExpiryDate : MaterialDatePicker.todayInUtcMilliseconds())
                .build();

        datePicker.addOnPositiveButtonClickListener(selection -> {
            selectedExpiryDate = selection;
            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            binding.etExpiryDate.setText(sdf.format(new Date(selection)));
        });

        datePicker.show(getSupportFragmentManager(), "EXPIRY_DATE");
    }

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
        String cleaned = raw.trim().replace(",", "");
        if (cleaned.isEmpty()) return defVal;
        try {
            return com.hpp.accountantpro.utils.NumericInputHelper.parseDouble(cleaned, defVal);
        } catch (Exception e) {
            return defVal;
        }
    }

    private void saveProduct() {
        String rawDays=binding.etExpiryDays.getText().toString().trim();
        Integer days=null;
        if(!rawDays.isEmpty()){
            try{ days=Integer.valueOf(rawDays); }catch(NumberFormatException ignored){}
            if(days==null || days<1 || days>365){
                binding.etExpiryDays.setError(getString(R.string.expiry_range));
                binding.etExpiryDays.requestFocus();
                return;
            }
        }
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

        double sellPrice = parseDoubleSafe(priceStr, Double.NaN);
        if (!Double.isFinite(sellPrice) || sellPrice < 0.0) {
            binding.etSellPrice.setError(getString(R.string.err_invalid_amount));
            return;
        }
        if (!costStr.isEmpty()) {
            double chkCost = parseDoubleSafe(costStr, Double.NaN);
            if (!Double.isFinite(chkCost) || chkCost < 0.0) {
                binding.etCostPrice.setError(getString(R.string.err_invalid_amount));
                return;
            }
        }
        if (!wholesaleStr.isEmpty()) {
            double chkWs = parseDoubleSafe(wholesaleStr, Double.NaN);
            if (!Double.isFinite(chkWs) || chkWs < 0.0) {
                binding.etWholesalePrice.setError(getString(R.string.err_invalid_amount));
                return;
            }
        }
        if (!isEditMode && !stockStr.isEmpty()) {
            double chkStock = parseDoubleSafe(stockStr, Double.NaN);
            if (!Double.isFinite(chkStock) || chkStock < 0.0) {
                binding.etOpeningStock.setError(getString(R.string.err_invalid_amount));
                return;
            }
        }
        if (!minStockStr.isEmpty()) {
            double chkMin = parseDoubleSafe(minStockStr, Double.NaN);
            if (!Double.isFinite(chkMin) || chkMin < 0.0) {
                binding.etMinStock.setError(getString(R.string.err_invalid_amount));
                return;
            }
        }

        String baseUnit = getBaseUnitName();

        // 1. بناء والتحقق الصارم من وحدات التعبئة الإضافية
        List<UnitConversionHelper.UnitSpec> specs = new ArrayList<>();
        List<ProductUnit> entityUnits = new ArrayList<>();

        if (binding.swHasExtraUnits.isChecked() && !unitRows.isEmpty()) {
            for (int i = 0; i < unitRows.size(); i++) {
                PackagingUnitRow row = unitRows.get(i);
                String uName = row.actName.getText() != null ? row.actName.getText().toString().trim() : "";
                double directFactor = parseDoubleSafe(row.etFactor.getText() != null ? row.etFactor.getText().toString() : "", 0.0);
                double totalFactor = resolveTotalFactorToBase(i);

                if (!UnitConversionHelper.isValidDirectFactor(directFactor)) {
                    String parentLabel = row.actContainsOf.getText() != null ? row.actContainsOf.getText().toString() : baseUnit;
                    String msg = getString(R.string.err_unit_factor_must_exceed_one,
                            uName.isEmpty() ? getString(R.string.unit) : uName, parentLabel);
                    row.tilFactor.setError(getString(R.string.err_invalid_amount));
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                    row.etFactor.requestFocus();
                    return;
                }

                String uPriceStr = row.etSellPrice.getText() != null ? row.etSellPrice.getText().toString().trim() : "";
                double uSellPrice = uPriceStr.isEmpty()
                        ? UnitConversionHelper.suggestUnitPrice(sellPrice, totalFactor)
                        : parseDoubleSafe(uPriceStr, -1.0);
                if (!Double.isFinite(uSellPrice) || uSellPrice < 0.0) {
                    row.tilSellPrice.setError(getString(R.string.err_unit_invalid_price));
                    Toast.makeText(this, R.string.err_unit_invalid_price, Toast.LENGTH_SHORT).show();
                    row.etSellPrice.requestFocus();
                    return;
                }
                row.tilSellPrice.setError(null);

                String uBarcode = row.etBarcode.getText() != null ? row.etBarcode.getText().toString().trim() : "";

                specs.add(new UnitConversionHelper.UnitSpec(
                        uName, totalFactor, uBarcode, uSellPrice, uSellPrice, 0.0, row.cbDefaultPurchase.isChecked()
                ));

                ProductUnit pu = new ProductUnit();
                if (row.existingId != null && !row.existingId.isEmpty()) pu.id = row.existingId;
                pu.unitName = uName;
                pu.conversionFactor = totalFactor;
                pu.barcode = uBarcode.isEmpty() ? null : uBarcode;
                pu.sellPriceRetail = uSellPrice;
                pu.sellPriceWholesale = uSellPrice;
                pu.isDefaultPurchase = row.cbDefaultPurchase.isChecked();
                pu.sortOrder = i;
                entityUnits.add(pu);
            }

            UnitConversionHelper.ValidationResult check =
                    UnitConversionHelper.validatePackagingUnits(baseUnit, barcode, specs);
            if (!check.isValid()) {
                Toast.makeText(this, resolveValidationErrorMessage(check, baseUnit), Toast.LENGTH_LONG).show();
                return;
            }
        }

        // 2. حساب تكلفة الوحدة الأساسية بدقة (إذا أدخل التاجر التكلفة بالوحدة الكبرى)
        double enteredCost = parseDoubleSafe(costStr, 0.0);
        double costFactor = (selectedCostUnitIndex >= 0 && selectedCostUnitIndex < entryUnitOptions.size())
                ? entryUnitOptions.get(selectedCostUnitIndex).factorToBase : 1.0;
        double baseCost = (costFactor > 1.0)
                ? UnitConversionHelper.calculateBaseUnitCost(enteredCost, costFactor)
                : enteredCost;

        for (ProductUnit pu : entityUnits) {
            pu.costPrice = Math.round(baseCost * pu.conversionFactor * 100.0) / 100.0;
        }

        // 3. حساب الرصيد الافتتاحي بالوحدة الأساسية
        double enteredOpening = parseDoubleSafe(stockStr, 0.0);
        double openingFactor = (!isEditMode && selectedOpeningUnitIndex >= 0 && selectedOpeningUnitIndex < entryUnitOptions.size())
                ? entryUnitOptions.get(selectedOpeningUnitIndex).factorToBase : 1.0;
        double openingStockBase = UnitConversionHelper.toBaseQuantity(enteredOpening, openingFactor);

        if (currentProduct == null) {
            currentProduct = new Product();
            if (draftProductId != null && !draftProductId.isEmpty()) {
                currentProduct.id = draftProductId;
            }
        }
        currentProduct.name = name;
        currentProduct.barcode = barcode.isEmpty() ? null : barcode;
        currentProduct.sellPriceRetail = sellPrice;
        currentProduct.costPrice = baseCost;
        currentProduct.sellPriceWholesale = wholesaleStr.isEmpty() ? sellPrice : parseDoubleSafe(wholesaleStr, sellPrice);
        currentProduct.unitName = baseUnit;
        currentProduct.categoryName = binding.actCategory.getText() != null ? binding.actCategory.getText().toString().trim() : "";
        // P1-6: الحفاظ على نوع المنتج (SERVICE/GOODS) بدلاً من فرض GOODS عند الحفظ
        if (currentProduct.type == null || currentProduct.type.trim().isEmpty()) {
            currentProduct.type = ProductType.GOODS.name();
        }
        currentProduct.imagePath = selectedImagePath;
        currentProduct.imageMediaId = selectedImageMediaId;
        currentProduct.imageHash = selectedImageHash;
        currentProduct.expiryDate = selectedExpiryDate;
        currentProduct.expiryWarningDays=days;
        double enteredMinStock = parseDoubleSafe(minStockStr, 0.0);
        UnitOption minOpt = (selectedMinStockUnitIndex >= 0 && selectedMinStockUnitIndex < entryUnitOptions.size())
                ? entryUnitOptions.get(selectedMinStockUnitIndex) : null;
        double minStockFactor = (minOpt != null) ? minOpt.factorToBase : 1.0;
        currentProduct.minStockAlert = UnitConversionHelper.toBaseQuantity(enteredMinStock, minStockFactor);
        if (minOpt != null && minOpt.unitRowIndex >= 0 && minOpt.unitRowIndex < entityUnits.size()) {
            ProductUnit chosenUnit = entityUnits.get(minOpt.unitRowIndex);
            if (chosenUnit.id == null || chosenUnit.id.trim().isEmpty()) {
                chosenUnit.id = java.util.UUID.randomUUID().toString();
            }
            currentProduct.minStockAlertUnitId = chosenUnit.id;
        } else {
            currentProduct.minStockAlertUnitId = null;
        }
        currentProduct.defaultStoreId = normalizeNullableId(selectedStoreId);
        currentProduct.defaultSupplierId = normalizeNullableId(selectedSupplierId);

        viewModel.saveOrUpdateProductWithUnits(
                currentProduct,
                entityUnits,
                openingStockBase,
                selectedStoreId != null ? selectedStoreId : "DEFAULT_STORE_ID",
                isEditMode
        );
    }

    private String resolveValidationErrorMessage(UnitConversionHelper.ValidationResult check, String baseUnit) {
        switch (check.code) {
            case UnitConversionHelper.ERR_EMPTY_UNIT_NAME:
                return getString(R.string.err_unit_name_required);
            case UnitConversionHelper.ERR_FACTOR_NOT_GREATER_THAN_ONE:
                return getString(R.string.err_unit_factor_must_exceed_one, check.value, baseUnit);
            case UnitConversionHelper.ERR_SAME_AS_BASE_UNIT:
                return getString(R.string.err_unit_same_as_base, check.value);
            case UnitConversionHelper.ERR_DUPLICATE_UNIT_NAME:
                return getString(R.string.err_unit_duplicate_name, check.value);
            case UnitConversionHelper.ERR_DUPLICATE_BARCODE:
                return getString(R.string.err_unit_duplicate_barcode, check.value);
            case UnitConversionHelper.ERR_NEGATIVE_PRICE:
                return getString(R.string.err_unit_invalid_price);
            default:
                return getString(R.string.err_invalid_amount);
        }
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
