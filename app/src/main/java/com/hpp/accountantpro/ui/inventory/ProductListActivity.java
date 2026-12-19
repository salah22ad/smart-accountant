package com.hpp.accountantpro.ui.inventory;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.models.ProductWithStock;
import com.hpp.accountantpro.databinding.ActivityProductListBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.ui.inventory.adapter.ProductListAdapter;

import java.util.List;

public class ProductListActivity extends BasicActivity {

    private ActivityProductListBinding binding;
    private ProductViewModel viewModel;
    private ProductListAdapter adapter;
    private LiveData<List<ProductWithStock>> currentProductsLive;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // P1-9: حراسة صلاحية المخزون
        com.hpp.accountantpro.data.entities.User __u = com.hpp.accountantpro.utils.SessionManager.getInstance(this).getCurrentUser();
        if (__u != null && !__u.isSuperAdmin && !__u.canAccessInventory) {
            android.widget.Toast.makeText(this, R.string.err_no_permission, android.widget.Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        binding = ActivityProductListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(ProductViewModel.class);

        setupToolbar();
        setupRecyclerView();

        binding.fabAddProduct.setOnClickListener(v ->
                startActivity(new Intent(this, AddProductActivity.class))
        );

        binding.btnOpenBarcodeStudio.setOnClickListener(v ->
                startActivity(new Intent(this, BarcodePrintActivity.class))
        );

        binding.btnOpenStockAudit.setOnClickListener(v -> {
            StockAuditBottomSheet sheet = StockAuditBottomSheet.newInstance(false);
            sheet.setOnStockAuditCompletedListener(() -> {
                String q = binding.etSearch.getText() != null ? binding.etSearch.getText().toString() : "";
                refreshUnitsAndProducts(q);
            });
            sheet.show(getSupportFragmentManager(), "sheet_stock_audit");
        });

        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                loadProducts(s != null ? s.toString() : "");
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        refreshUnitsAndProducts("");
    }

    private void setupToolbar() {
        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.manage_items), R.drawable.ic_back_arrow, null);
    }

    private void setupRecyclerView() {
        adapter = new ProductListAdapter(item -> {
            Intent intent = new Intent(this, AddProductActivity.class);
            intent.putExtra("PRODUCT_ID", item.product.id);
            startActivity(intent);
        });
        binding.rvProducts.setLayoutManager(new LinearLayoutManager(this));
        binding.rvProducts.setAdapter(adapter);
    }

    private void refreshUnitsAndProducts(String query) {
        viewModel.loadAllUnitsMapAsync(map -> runOnUiThread(() -> adapter.setUnitsMap(map)));
        loadProducts(query);
    }

    private void loadProducts(String query) {
        if (currentProductsLive != null) {
            currentProductsLive.removeObservers(this);
        }
        currentProductsLive = viewModel.searchProducts(query);
        currentProductsLive.observe(this, list -> adapter.setList(list));
    }

    @Override
    protected void onResume() {
        super.onResume();
        String q = binding.etSearch.getText() != null ? binding.etSearch.getText().toString() : "";
        refreshUnitsAndProducts(q);
    }
}
