package com.hpp.accountantpro.ui.inventory;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModelProvider;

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
    private final android.os.Handler searchHandler = new android.os.Handler(android.os.Looper.getMainLooper());
    private Runnable pendingSearch;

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

        if(savedInstanceState==null && __u!=null && __u.id!=null && __u.id.equals(getIntent().getStringExtra("expiryActor"))
                && com.hpp.accountantpro.utils.NotificationHelper.company(this).equals(getIntent().getStringExtra("expiryCompany"))){
            com.hpp.accountantpro.utils.ExpiryNotice.mark(this,getIntent().getStringExtra("expiryNotice"));
            StockAuditBottomSheet.newInstance(true).show(getSupportFragmentManager(), "sheet_stock_audit");
        }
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
                final String q = s != null ? s.toString() : "";
                if (pendingSearch != null) searchHandler.removeCallbacks(pendingSearch);
                pendingSearch = () -> {
                    if (!isFinishing() && !isDestroyed()) loadProducts(q);
                };
                searchHandler.postDelayed(pendingSearch, 200L);
            }
            @Override public void afterTextChanged(Editable s) {}
        });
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
        com.hpp.accountantpro.ui.base.WindowGrid.install(binding.rvProducts, 380, 3);
        binding.rvProducts.setAdapter(adapter);
    }

    private void refreshUnitsAndProducts(String query) {
        viewModel.loadAllUnitsMapAsync(map -> runOnUiThread(() -> {
            if (!isFinishing() && !isDestroyed()) adapter.setUnitsMap(map);
        }));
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

    @Override
    protected void onDestroy() {
        if (pendingSearch != null) {
            searchHandler.removeCallbacks(pendingSearch);
            pendingSearch = null;
        }
        super.onDestroy();
    }
}
