package com.hpp.accountantpro.ui.inventory;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.BasicActivity;
import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.hpp.accountantpro.databinding.ActivityProductListBinding;
import com.hpp.accountantpro.ui.inventory.adapter.ProductListAdapter;

public class ProductListActivity extends BasicActivity {

    private ActivityProductListBinding binding;
    private ProductViewModel viewModel;
    private ProductListAdapter adapter;
    private androidx.lifecycle.LiveData<java.util.List<com.hpp.accountantpro.data.models.ProductWithStock>> currentProductsLive;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityProductListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(ProductViewModel.class);

        setupToolbar();
        setupRecyclerView();

        // زر إضافة صنف جديد
        binding.fabAddProduct.setOnClickListener(v ->
                startActivity(new Intent(this, AddProductActivity.class))
        );

        // زر جرد وتسوية المخزون
        binding.btnOpenStockAudit.setOnClickListener(v -> {
            StockAuditBottomSheet sheet = StockAuditBottomSheet.newInstance(false);
            sheet.setOnStockAuditCompletedListener(() -> {
                String q = binding.etSearch.getText() != null ? binding.etSearch.getText().toString() : "";
                loadProducts(q);
            });
            sheet.show(getSupportFragmentManager(), "sheet_stock_audit");
        });

        // مراقبة حقل البحث
        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                loadProducts(s.toString());
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        // التحميل الأولي (كل الأصناف)
        loadProducts("");
    }

    private void setupToolbar() {
        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.manage_items), R.drawable.ic_back_arrow, null);
    }

    private void setupRecyclerView() {
        adapter = new ProductListAdapter(item -> {
            // عند النقر على صنف، نذهب للتعديل
            Intent intent = new Intent(this, AddProductActivity.class);
            intent.putExtra("PRODUCT_ID", item.product.id);
            startActivity(intent);
        });
        binding.rvProducts.setLayoutManager(new LinearLayoutManager(this));
        binding.rvProducts.setAdapter(adapter);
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
        // تحديث القائمة عند العودة من شاشة الإضافة/التعديل
        if (binding.etSearch.getText() != null) {
            loadProducts(binding.etSearch.getText().toString());
        }
    }
}