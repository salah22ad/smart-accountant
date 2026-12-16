package com.hpp.accountantpro.ui.purchases;

import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.google.android.material.tabs.TabLayoutMediator;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanner;
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.data.models.ProductWithStock;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.databinding.ActivityPurchasesBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.ui.sales.SalesViewModel;
import com.hpp.accountantpro.ui.sales.adapter.ProductSearchAdapter;
import com.hpp.accountantpro.ui.sales.adapter.SalesPagerAdapter;
import com.hpp.accountantpro.utils.ExportHelper;
import com.hpp.accountantpro.utils.PdfReportManager;
import com.hpp.accountantpro.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PurchasesActivity extends BasicActivity {

    private ActivityPurchasesBinding binding;
    private SalesViewModel viewModel;
    private SalesPagerAdapter pagerAdapter;
    private GmsBarcodeScanner scanner;
    private boolean selectNewestTabOnNextUpdate = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityPurchasesBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        if (SessionManager.getInstance(this).getCurrentUser() != null
                && !SessionManager.getInstance(this).getCurrentUser().canAccessPurchases
                && !SessionManager.getInstance(this).getCurrentUser().isSuperAdmin) {
            Toast.makeText(this, getString(R.string.err_no_purchases_section_permission), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        viewModel = new ViewModelProvider(this).get(SalesViewModel.class);
        try {
            scanner = GmsBarcodeScanning.getClient(this);
        } catch (Throwable ignored) {
            scanner = null;
        }

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.title_purchase_invoices), R.drawable.ic_back_arrow, null);

        setupViewPager();
        setupFab();
        observeMessages();
    }

    private void setupViewPager() {
        pagerAdapter = new SalesPagerAdapter(this);
        binding.viewPager.setAdapter(pagerAdapter);

        new TabLayoutMediator(binding.tabLayout, binding.viewPager, (tab, position) ->
                tab.setText(pagerAdapter.getPageTitle(position))
        ).attach();

        binding.viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                super.onPageSelected(position);
                InvoiceHeader h = pagerAdapter.getInvoiceAt(position);
                if (h != null) {
                    viewModel.setActiveInvoice(h.id);
                }
            }
        });

        viewModel.getOpenPurchaseInvoicesList().observe(this, invoices -> {
            if (invoices == null || invoices.isEmpty()) {
                viewModel.ensureAtLeastOnePurchaseDraft();
                return;
            }
            pagerAdapter.setInvoices(invoices);

            if (selectNewestTabOnNextUpdate) {
                selectNewestTabOnNextUpdate = false;
                binding.viewPager.setCurrentItem(0, true);
                viewModel.setActiveInvoice(invoices.get(0).id);
            } else {
                int currentPos = binding.viewPager.getCurrentItem();
                if (currentPos < 0 || currentPos >= invoices.size()) {
                    currentPos = 0;
                    binding.viewPager.setCurrentItem(0, false);
                }
                viewModel.setActiveInvoice(invoices.get(currentPos).id);
            }
        });
    }

    private void setupFab() {
        binding.fabAddPurchase.setOnClickListener(v -> {
            selectNewestTabOnNextUpdate = true;
            viewModel.createNewPurchaseTab();
        });
    }

    private void observeMessages() {
        viewModel.getToastMessage().observe(this, msg -> {
            if (msg != null) Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        });
    }

    public void startBarcodeScan() {
        if (scanner == null) {
            Toast.makeText(this, getString(R.string.msg_barcode_scanner_under_dev), Toast.LENGTH_SHORT).show();
            return;
        }
        scanner.startScan()
                .addOnSuccessListener(barcode -> {
                    String raw = barcode.getRawValue();
                    if (raw != null && !raw.trim().isEmpty()) {
                        viewModel.addProductByBarcode(raw.trim());
                    }
                })
                .addOnFailureListener(e ->
                        Toast.makeText(this, getString(R.string.err_scan_failed, e.getMessage()), Toast.LENGTH_SHORT).show());
    }

    public void showProductSearchDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = getLayoutInflater().inflate(R.layout.dialog_product_search, null);
        builder.setView(view);
        AlertDialog dialog = builder.create();

        AutoCompleteTextView etSearch = view.findViewById(R.id.etSearchQuery);
        RecyclerView rv = view.findViewById(R.id.rvProductSearch);
        Button btnClose = view.findViewById(R.id.btnClose);
        rv.setLayoutManager(new LinearLayoutManager(this));

        ProductSearchAdapter adapter = new ProductSearchAdapter(item -> {
            dialog.dismiss();
            showPurchaseQuantityDialog(item);
        });
        rv.setAdapter(adapter);

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void afterTextChanged(Editable s) {
                adapter.filter(s != null ? s.toString() : "");
            }
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
        });

        if (btnClose != null) btnClose.setOnClickListener(v -> dialog.dismiss());
        viewModel.searchProducts("").observe(this, adapter::setProducts);
        dialog.show();
    }

    private void showPurchaseQuantityDialog(ProductWithStock item) {
        if (item == null || item.product == null) return;
        Product product = item.product;

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(product.name);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(50, 40, 50, 10);

        final EditText etQuantity = new EditText(this);
        etQuantity.setHint(getString(R.string.quantity));
        etQuantity.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etQuantity.setText("1");
        layout.addView(etQuantity);

        final EditText etCost = new EditText(this);
        etCost.setHint(getString(R.string.purchase_unit_cost));
        etCost.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etCost.setText(String.format(Locale.US, "%.2f", product.costPrice > 0 ? product.costPrice : product.sellPriceRetail));
        layout.addView(etCost);

        builder.setView(layout);
        builder.setPositiveButton(getString(R.string.action_add), (d, which) -> {
            String qtyStr = etQuantity.getText().toString().trim();
            if (qtyStr.isEmpty()) return;
            try {
                double quantity = Double.parseDouble(qtyStr.replace(",", "."));
                if (quantity <= 0) return;
                if (!etCost.getText().toString().trim().isEmpty()) {
                    product.costPrice = Double.parseDouble(etCost.getText().toString().trim().replace(",", "."));
                }
                viewModel.addProductToInvoice(product, quantity);
            } catch (NumberFormatException ignored) {}
        });
        builder.setNegativeButton(getString(R.string.cancel), null);

        AlertDialog qtyDialog = builder.create();
        qtyDialog.setOnShowListener(di -> {
            etQuantity.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(etQuantity, InputMethodManager.SHOW_IMPLICIT);
        });
        qtyDialog.show();
    }

    public void showInvoiceSettingsDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = getLayoutInflater().inflate(R.layout.dialog_invoice_settings, null);
        builder.setView(view);
        AlertDialog dialog = builder.create();

        AutoCompleteTextView actSupplier = view.findViewById(R.id.actCustomer);
        RadioGroup rgPayment = view.findViewById(R.id.rgPaymentType);
        ImageButton btnAddSupplier = view.findViewById(R.id.btnAddNewCustomer);
        Button btnSave = view.findViewById(R.id.btnSaveSettings);

        actSupplier.setHint(getString(R.string.select_supplier));

        viewModel.getAllSuppliers().observe(this, suppliers -> {
            List<String> names = new ArrayList<>();
            if (suppliers != null) {
                for (Partner p : suppliers) names.add(p.name);
            }
            actSupplier.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, names));
        });

        if (btnAddSupplier != null) {
            btnAddSupplier.setOnClickListener(v -> showAddSupplierDialog());
        }

        btnSave.setOnClickListener(v -> {
            String supplierName = actSupplier.getText().toString().trim();
            String partnerId = null;
            List<Partner> suppliers = viewModel.getAllSuppliers().getValue();
            if (suppliers != null) {
                for (Partner p : suppliers) {
                    if (p.name != null && p.name.equals(supplierName)) {
                        partnerId = p.id;
                        break;
                    }
                }
            }
            String type = (rgPayment.getCheckedRadioButtonId() == R.id.rbCash) ? "CASH" : "CREDIT";
            viewModel.updateInvoiceHeaderInfo(partnerId, type);
            dialog.dismiss();
        });

        dialog.show();
    }

    private void showAddSupplierDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(getString(R.string.add_partner));

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 16, 32, 16);

        EditText etName = new EditText(this);
        etName.setHint(getString(R.string.full_name));
        layout.addView(etName);

        EditText etPhone = new EditText(this);
        etPhone.setHint(getString(R.string.phone_number));
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        layout.addView(etPhone);

        builder.setView(layout);
        builder.setPositiveButton(getString(R.string.save), (d, w) -> {
            String name = etName.getText().toString().trim();
            String phone = etPhone.getText().toString().trim();
            if (!name.isEmpty()) {
                viewModel.quickAddSupplier(name, phone);
                Toast.makeText(this, getString(R.string.msg_saved_successfully), Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton(getString(R.string.cancel), null);
        builder.show();
    }

    private void exportPdf() {
        InvoiceHeader header = viewModel.getActiveInvoiceHeader().getValue();
        List<InvoiceDetailItem> details = viewModel.getActiveInvoiceDetails().getValue();
        if (header != null && details != null && !details.isEmpty()) {
            new PdfReportManager(this).printInvoice(header, details, viewModel.currentUser);
        } else {
            Toast.makeText(this, getString(R.string.msg_wait_or_empty_invoice), Toast.LENGTH_SHORT).show();
        }
    }

    private void exportExcel() {
        InvoiceHeader header = viewModel.getActiveInvoiceHeader().getValue();
        List<InvoiceDetailItem> details = viewModel.getActiveInvoiceDetails().getValue();
        if (header != null && details != null && !details.isEmpty()) {
            ExportHelper.exportInvoiceToExcel(this, header, details);
        } else {
            Toast.makeText(this, getString(R.string.msg_wait_or_empty_invoice), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_purchases, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_add_product_to_invoice) {
            showProductSearchDialog();
            return true;
        } else if (id == R.id.action_purchase_return) {
            if (viewModel.currentUser != null && !viewModel.currentUser.isSuperAdmin && !viewModel.currentUser.canDoPurchaseReturn) {
                Toast.makeText(this, R.string.err_no_return_permission, Toast.LENGTH_SHORT).show();
                return true;
            }
            com.hpp.accountantpro.ui.sales.InvoiceReturnBottomSheet
                    .newForType(com.hpp.accountantpro.data.enums.InvoiceType.PURCHASE.name())
                    .show(getSupportFragmentManager(), "sheet_purchase_return");
            return true;
        } else if (id == R.id.action_export_pdf) {
            exportPdf();
            return true;
        } else if (id == R.id.action_export_excel) {
            exportExcel();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
