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
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.data.models.ProductWithStock;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.databinding.ActivityPurchasesBinding;
import com.hpp.accountantpro.ui.adapters.CartAdapter;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.ui.sales.adapter.ProductSearchAdapter;
import com.hpp.accountantpro.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class PurchasesActivity extends BasicActivity {

    private ActivityPurchasesBinding binding;
    private PurchasesViewModel viewModel;
    private CartAdapter cartAdapter;

    private List<Partner> suppliersList = new ArrayList<>();
    private String selectedSupplierId = null;
    private double currentTotal = 0.0;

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

        viewModel = new ViewModelProvider(this).get(PurchasesViewModel.class);

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.title_purchase_invoices), R.drawable.ic_back_arrow, null);

        setupRecyclerView();
        setupListeners();
        observeViewModel();
    }

    private void setupRecyclerView() {
        cartAdapter = new CartAdapter(new CartAdapter.CartItemListener() {
            @Override public void onIncrement(InvoiceDetailItem item) { viewModel.updateItemQty(item, 1); }
            @Override public void onDecrement(InvoiceDetailItem item) { viewModel.updateItemQty(item, -1); }
            @Override public void onRemove(InvoiceDetailItem item) { viewModel.removeItem(item); }
            @Override public void onItemClick(InvoiceDetailItem item) {
                viewModel.updateItemQty(item, 1);
            }
        });
        binding.rvPurchaseItems.setLayoutManager(new LinearLayoutManager(this));
        binding.rvPurchaseItems.setAdapter(cartAdapter);
    }

    private void setupListeners() {
        binding.fabAddPurchase.setOnClickListener(v -> showProductSearchDialog());

        binding.rgPaymentType.setOnCheckedChangeListener((group, checkedId) -> {
            boolean isCash = (checkedId == R.id.rbCash);
            viewModel.updateHeaderSupplierAndPayment(selectedSupplierId, isCash ? "CASH" : "CREDIT");
            if (isCash) {
                binding.etPaidAmount.setText(String.format(Locale.US, "%.2f", currentTotal));
            } else {
                binding.etPaidAmount.setText("0");
            }
        });

        binding.btnPostPurchase.setOnClickListener(v -> confirmPostPurchase());
    }

    private void observeViewModel() {
        viewModel.getSuppliers().observe(this, suppliers -> {
            suppliersList = suppliers != null ? suppliers : new ArrayList<>();
            List<String> names = new ArrayList<>();
            names.add(getString(R.string.cash_supplier));
            for (Partner p : suppliersList) names.add(p.name);

            binding.actSupplier.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, names));
            if (binding.actSupplier.getText().toString().isEmpty()) {
                binding.actSupplier.setText(names.get(0), false);
            }
            binding.actSupplier.setOnItemClickListener((parent, view, position, id) -> {
                selectedSupplierId = (position == 0) ? null : suppliersList.get(position - 1).id;
                boolean isCash = binding.rbCash.isChecked();
                viewModel.updateHeaderSupplierAndPayment(selectedSupplierId, isCash ? "CASH" : "CREDIT");
            });
        });

        viewModel.getPurchaseItems().observe(this, items -> cartAdapter.setItems(items));

        viewModel.getPurchaseTotal().observe(this, total -> {
            currentTotal = total != null ? total : 0.0;
            binding.tvTotalAmount.setText(String.format(Locale.US, "%,.2f", currentTotal));
            if (binding.rbCash.isChecked()) {
                binding.etPaidAmount.setText(String.format(Locale.US, "%.2f", currentTotal));
            }
        });

        viewModel.getIsEmpty().observe(this, empty -> {
            boolean isEmpty = empty == null || empty;
            binding.rvPurchaseItems.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
            binding.tvEmptyPurchase.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
            binding.btnPostPurchase.setEnabled(!isEmpty);
        });

        viewModel.getToastMessage().observe(this, msg -> {
            if (msg != null) Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
        });
    }

    private void showProductSearchDialog() {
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
                viewModel.searchProducts(s.toString()).observe(PurchasesActivity.this, adapter::setProducts);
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

        EditText etQuantity = new EditText(this);
        etQuantity.setHint(getString(R.string.quantity));
        etQuantity.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etQuantity.setText("1");
        layout.addView(etQuantity);

        EditText etCost = new EditText(this);
        etCost.setHint(getString(R.string.purchase_unit_cost));
        etCost.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etCost.setText(String.format(Locale.US, "%.2f", product.costPrice > 0 ? product.costPrice : product.sellPriceRetail));
        layout.addView(etCost);

        builder.setView(layout);
        builder.setPositiveButton(getString(R.string.action_add), (d, which) -> {
            String qtyStr = etQuantity.getText().toString().trim();
            String costStr = etCost.getText().toString().trim();
            if (qtyStr.isEmpty()) return;
            try {
                double qty = Double.parseDouble(qtyStr);
                double cost = costStr.isEmpty() ? product.costPrice : Double.parseDouble(costStr);
                if (qty > 0 && cost >= 0) {
                    viewModel.addProductToPurchase(product, qty, cost);
                }
            } catch (NumberFormatException ignored) {}
        });
        builder.setNegativeButton(getString(R.string.cancel), null);

        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(di -> {
            etQuantity.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(etQuantity, InputMethodManager.SHOW_IMPLICIT);
        });
        dialog.show();
    }

    private void confirmPostPurchase() {
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.confirm_posting)
                .setMessage(R.string.confirm_post_purchase_msg)
                .setPositiveButton(R.string.action_post, (d, w) -> {
                    boolean isCash = binding.rbCash.isChecked();
                    String paidStr = binding.etPaidAmount.getText() != null ? binding.etPaidAmount.getText().toString().trim() : "0";
                    double paid = 0.0;
                    try { paid = Double.parseDouble(paidStr); } catch (Exception ignored) {}
                    viewModel.postCurrentPurchase(selectedSupplierId, isCash, paid);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_purchases, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_add_product_to_invoice) {
            showProductSearchDialog();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
