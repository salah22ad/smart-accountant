package com.hpp.accountantpro.ui.sales;

import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.MenuItem;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.viewpager2.widget.ViewPager2;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.tabs.TabLayoutMediator;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.data.models.ProductWithStock;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.databinding.ActivitySalesBinding;
import com.hpp.accountantpro.ui.adapters.CartAdapter;
import com.hpp.accountantpro.ui.adapters.ProductGridAdapter;
import com.hpp.accountantpro.ui.sales.adapter.ProductSearchAdapter;
import com.hpp.accountantpro.ui.sales.adapter.SalesPagerAdapter;
import com.hpp.accountantpro.utils.ExportHelper;
import com.hpp.accountantpro.utils.PdfReportManager;

import java.util.ArrayList;
import java.util.List;

public class SalesActivity extends AppCompatActivity {

    private ActivitySalesBinding binding;
    private SalesViewModel viewModel;
    private SalesPagerAdapter pagerAdapter;

    // Adapters for enhanced UI
    private ProductGridAdapter productGridAdapter;
    private CartAdapter cartAdapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySalesBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(SalesViewModel.class);

        setupToolbar();
        setupEnhancedPOS();
        setupFab();
        observeViewModel();

        // التحقق من وجود ViewPager2 قبل إعداده
        try {
            if (binding.getRoot().findViewById(com.hpp.accountantpro.R.id.viewPager) != null && 
                binding.getRoot().findViewById(com.hpp.accountantpro.R.id.tabLayout) != null) {
                setupViewPager();
            }
        } catch (Exception e) {
            // ViewPager/TabLayout غير موجودين في هذا التخطيط
        }
    }

    private void setupToolbar() {
        setSupportActionBar(binding.toolbar);
        binding.toolbar.setNavigationOnClickListener(v -> finish());
        getSupportActionBar().setTitle(getString(R.string.point_of_sale));
    }

    /**
     * إعداد واجهة نقطة البيع المحسّنة
     */
    private void setupEnhancedPOS() {
        // إعداد شبكة المنتجات
        setupProductGrid();

        // إعداد السلة
        setupCart();

        // إعداد البحث
        setupSearch();

        // إعداد أزرار السلة
        setupCartButtons();
    }

    /**
     * إعداد شبكة المنتجات
     */
    private void setupProductGrid() {
        RecyclerView rvProducts = binding.content.rvProducts;
        if (rvProducts == null) return;

        productGridAdapter = new ProductGridAdapter(product -> {
            // عند النقر على منتج، عرض ديالوج الكمية
            showQuantityDialog(product);
        });

        rvProducts.setLayoutManager(new GridLayoutManager(this, 3));
        rvProducts.setAdapter(productGridAdapter);
    }

    /**
     * إعداد السلة
     */
    private void setupCart() {
        RecyclerView rvCartItems = binding.content.rvCartItems;
        if (rvCartItems == null) return;

        cartAdapter = new CartAdapter(new CartAdapter.CartItemListener() {
            @Override
            public void onIncrement(InvoiceDetailItem item) {
                viewModel.incrementCartItemEnhanced(item);
            }

            @Override
            public void onDecrement(InvoiceDetailItem item) {
                viewModel.decrementCartItemEnhanced(item);
            }

            @Override
            public void onRemove(InvoiceDetailItem item) {
                viewModel.removeFromCartEnhanced(item);
            }

            @Override
            public void onItemClick(InvoiceDetailItem item) {
                // عرض تفاصيل العنصر أو تعديله
                Toast.makeText(SalesActivity.this, getString(R.string.label_edit_item, item.productName), Toast.LENGTH_SHORT).show();
            }
        });

        rvCartItems.setLayoutManager(new LinearLayoutManager(this));
        rvCartItems.setAdapter(cartAdapter);
    }

    /**
     * إعداد البحث عن المنتجات
     */
    private void setupSearch() {
        EditText etSearch = binding.content.etSearch;
        if (etSearch == null) return;

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                // البحث مع تأخير 300 مللي ثانية
                etSearch.removeCallbacks(searchRunnable);
                etSearch.postDelayed(searchRunnable, 300);
            }
        });

        // البحث عند الضغط على زر البحث في لوحة المفاتيح
        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                performSearch(v.getText().toString());
                hideKeyboard(v);
                return true;
            }
            return false;
        });

        // زر مسح البحث
        ImageButton btnScanBarcode = binding.content.btnScanBarcode;
        if (btnScanBarcode != null) {
            btnScanBarcode.setOnClickListener(v -> {
                // فتح الماسح الضوئي للباركود
                Toast.makeText(this, getString(R.string.msg_barcode_scanner_under_dev), Toast.LENGTH_SHORT).show();
            });
        }
    }

    private final Runnable searchRunnable = () -> {
        EditText etSearch = binding.content.etSearch;
        if (etSearch != null) {
            performSearch(etSearch.getText().toString());
        }
    };

    private void performSearch(String query) {
        if (query.trim().isEmpty()) {
            viewModel.loadAllProductsEnhanced();
        } else {
            viewModel.searchProductsEnhanced(query);
        }
    }

    private void hideKeyboard(View view) {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(view.getWindowToken(), 0);
        }
    }

    /**
     * إعداد أزرار السلة
     */
    private void setupCartButtons() {
        // زر مسح السلة
        Button btnClearCart = binding.content.btnClearCart;
        if (btnClearCart != null) {
            btnClearCart.setOnClickListener(v -> {
                if (viewModel.getIsEmptyCart().getValue() != null &&
                    !viewModel.getIsEmptyCart().getValue()) {
                    showClearCartConfirmation();
                }
            });
        }

        // زر الدفع
        Button btnCheckout = binding.content.btnCheckout;
        if (btnCheckout != null) {
            btnCheckout.setOnClickListener(v -> {
                if (viewModel.getIsEmptyCart().getValue() != null &&
                    !viewModel.getIsEmptyCart().getValue()) {
                    // الانتقال لشاشة الدفع أو عرض ديالوج الدفع
                    Toast.makeText(this, getString(R.string.msg_preparing_checkout), Toast.LENGTH_SHORT).show();
                    showInvoiceSettingsDialog();
                } else {
                    Toast.makeText(this, getString(R.string.empty_cart), Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    /**
     * تأكيد مسح السلة
     */
    private void showClearCartConfirmation() {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.title_clear_cart))
                .setMessage(getString(R.string.msg_confirm_clear_cart))
                .setPositiveButton(getString(R.string.clear), (d, w) -> viewModel.clearCart())
                .setNegativeButton(getString(R.string.cancel), null)
                .show();
    }

    /**
     * مراقبة البيانات من ViewModel
     */
    private void observeViewModel() {
        // مراقبة المنتجات المفلترة
        viewModel.getFilteredProducts().observe(this, products -> {
            if (products != null) {
                productGridAdapter.setProducts(products);

                // إظهار/إخفاء رسالة عدم وجود منتجات
                View layoutEmpty = binding.content.layoutEmpty;
                if (layoutEmpty != null) {
                    layoutEmpty.setVisibility(products.isEmpty() ? View.VISIBLE : View.GONE);
                }
            }
        });

        // مراقبة حالة التحميل
        viewModel.getIsLoading().observe(this, isLoading -> {
            ProgressBar progressBar = binding.content.progressBar;
            if (progressBar != null) {
                progressBar.setVisibility(isLoading != null && isLoading ? View.VISIBLE : View.GONE);
            }
        });

        // مراقبة عناصر السلة
        viewModel.getCartItems().observe(this, items -> {
            if (items != null) {
                cartAdapter.setItems(items);
            }
        });

        // مراقبة المجموع الكلي
        viewModel.getCartTotal().observe(this, total -> {
            TextView tvTotalAmount = binding.content.tvTotalAmount;
            if (tvTotalAmount != null && total != null) {
                tvTotalAmount.setText(viewModel.getFormattedCartTotalEnhanced());
            }
        });

        // مراقبة حالة السلة الفارغة
        viewModel.getIsEmptyCart().observe(this, isEmpty -> {
            Button btnCheckout = binding.content.btnCheckout;
            if (btnCheckout != null) {
                btnCheckout.setEnabled(isEmpty == null || !isEmpty);
            }
        });

        // مراقبة الرسائل
        viewModel.getToastMessage().observe(this, msg -> {
            if (msg != null) {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            }
        });

        // مراقبة أحداث الحالة (أصوات، أخطاء)
        viewModel.getEventMessage().observe(this, event -> {
            if (event != null) {
                handleEventMessage(event);
            }
        });
    }

    /**
     * معالجة رسائل الأحداث
     */
    private void handleEventMessage(String event) {
        // التحقق من وجود ملفات الصوت قبل تشغيلها
        switch (event) {
            case "BEEP":
                // صوت نجاح
                playSoundIfExists(R.raw.beep);
                break;
            case "STOCK_ERROR":
                // صوت خطأ المخزون
                playSoundIfExists(R.raw.error);
                break;
            case "CLICK":
                // صوت نقرة
                playSoundIfExists(R.raw.click);
                break;
        }
    }

    /**
     * تشغيل الصوت إذا كان الملف موجوداً
     */
    private void playSoundIfExists(int soundResId) {
        try {
            // التحقق من وجود المورد
            if (getResources().getIdentifier("beep", "raw", getPackageName()) == 0 &&
                soundResId == R.raw.beep) {
                return; // ملف الصوت غير موجود
            }
            android.media.MediaPlayer.create(this, soundResId).start();
        } catch (Exception e) {
            // تجاهل الأخطاء إذا كان الملف غير موجود
        }
    }

    private void setupViewPager() {
        // التحقق من وجود المكونات
        android.view.View rootView = binding.getRoot();
        androidx.viewpager2.widget.ViewPager2 viewPager = rootView.findViewById(com.hpp.accountantpro.R.id.viewPager);
        com.google.android.material.tabs.TabLayout tabLayout = rootView.findViewById(com.hpp.accountantpro.R.id.tabLayout);
        
        if (viewPager == null || tabLayout == null) return;
        
        pagerAdapter = new SalesPagerAdapter(this);
        viewPager.setAdapter(pagerAdapter);

        // ربط العناوين
        new TabLayoutMediator(binding.tabLayout, binding.viewPager, (tab, position) -> {
            tab.setText(pagerAdapter.getPageTitle(position));
        }).attach();

        // تحديث الفاتورة النشطة عند التمرير
        binding.viewPager.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                super.onPageSelected(position);
                if (pagerAdapter.getItemCount() > 0) {
                    String id = pagerAdapter.getInvoiceAt(position).id;
                    viewModel.setActiveInvoice(id);
                    viewModel.onInvoiceChangedEnhanced(id);
                }
            }
        });

        // مراقبة القائمة لتحديث الصفحات
        viewModel.getOpenInvoicesList().observe(this, invoices -> {
            pagerAdapter.setInvoices(invoices);
        });

        viewModel.getToastMessage().observe(this, msg -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show());
    }

    private void setupFab() {
        binding.fabNewInvoice.setOnClickListener(v -> showProductSearchDialog());
    }

    // --- ديالوج البحث عن صنف ---
    private void showProductSearchDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = getLayoutInflater().inflate(R.layout.dialog_product_search, null);
        builder.setView(view);
        AlertDialog dialog = builder.create();

        AutoCompleteTextView etSearch = view.findViewById(R.id.etSearchQuery);
        androidx.recyclerview.widget.RecyclerView rv = view.findViewById(R.id.rvProductSearch);
        rv.setLayoutManager(new androidx.recyclerview.widget.LinearLayoutManager(this));

        ProductSearchAdapter adapter = new ProductSearchAdapter(item -> {
            showQuantityDialog(item);
            dialog.dismiss();
        });
        rv.setAdapter(adapter);

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void afterTextChanged(Editable s) { viewModel.searchProducts(s.toString()).observe(SalesActivity.this, adapter::setProducts); }
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
        });

        viewModel.searchProducts("").observe(this, adapter::setProducts);

        dialog.show();
    }

    // --- ديالوج الكمية ---
    private void showQuantityDialog(ProductWithStock item) {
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

        final EditText etPrice = new EditText(this);
        etPrice.setHint(getString(R.string.sell_price));
        etPrice.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etPrice.setText(String.valueOf(product.sellPriceRetail));

        if (viewModel.canChangePrice()) {
            layout.addView(etPrice);
        } else {
            TextView tvPrice = new TextView(this);
            tvPrice.setText(getString(R.string.label_price_value, String.valueOf(product.sellPriceRetail)));
            tvPrice.setPadding(0, 20, 0, 0);
            layout.addView(tvPrice);
        }

        builder.setView(layout);

        builder.setPositiveButton(getString(R.string.action_add), (d, which) -> {
            String qtyStr = etQuantity.getText().toString();
            if (qtyStr.isEmpty()) return;

            double quantity = Double.parseDouble(qtyStr);
            double finalPrice = product.sellPriceRetail;

            if (viewModel.canChangePrice() && !etPrice.getText().toString().isEmpty()) {
                finalPrice = Double.parseDouble(etPrice.getText().toString());
                product.sellPriceRetail = finalPrice;
            }

            viewModel.addProductToInvoice(product, quantity);
        });

        builder.setNegativeButton(getString(R.string.cancel), (d, which) -> d.dismiss());

        AlertDialog qtyDialog = builder.create();
        qtyDialog.setOnShowListener(dialogInterface -> {
            etQuantity.requestFocus();
            InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
            if(imm != null) imm.showSoftInput(etQuantity, InputMethodManager.SHOW_IMPLICIT);
        });

        qtyDialog.show();
    }

    public void showInvoiceSettingsDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = getLayoutInflater().inflate(R.layout.dialog_invoice_settings, null);
        builder.setView(view);
        AlertDialog dialog = builder.create();

        AutoCompleteTextView actCustomer = view.findViewById(R.id.actCustomer);
        RadioGroup rgPayment = view.findViewById(R.id.rgPaymentType);
        ImageButton btnAddCustomer = view.findViewById(R.id.btnAddNewCustomer);
        Button btnSave = view.findViewById(R.id.btnSaveSettings);

        viewModel.getAllPartners().observe(this, partners -> {
            List<String> names = new ArrayList<>();
            for (Partner p : partners) names.add(p.name);
            actCustomer.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, names));
        });

        if (btnAddCustomer != null) {
            btnAddCustomer.setOnClickListener(v -> showAddPartnerDialog());
        }

        btnSave.setOnClickListener(v -> {
            String customerName = actCustomer.getText().toString();
            String partnerId = null;

            if (viewModel.getAllPartners().getValue() != null) {
                for (Partner p : viewModel.getAllPartners().getValue()) {
                    if (p.name.equals(customerName)) {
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

    private void showAddPartnerDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(getString(R.string.title_new_customer));

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(32, 16, 32, 16);

        EditText etName = new EditText(this);
        etName.setHint(getString(R.string.customer_name));
        layout.addView(etName);

        EditText etPhone = new EditText(this);
        etPhone.setHint(getString(R.string.phone_number));
        etPhone.setInputType(InputType.TYPE_CLASS_PHONE);
        layout.addView(etPhone);

        builder.setView(layout);

        builder.setPositiveButton(getString(R.string.save), (d, w) -> {
            String name = etName.getText().toString();
            String phone = etPhone.getText().toString();
            if (!name.isEmpty()) {
                viewModel.quickAddPartner(name, phone);
                Toast.makeText(this, getString(R.string.msg_customer_added), Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton(getString(R.string.cancel), null);
        builder.show();
    }

    private void exportPdf() {
        InvoiceHeader header = viewModel.getActiveInvoiceHeader().getValue();
        List<InvoiceDetailItem> details = viewModel.getActiveInvoiceDetails().getValue();

        if (header != null && details != null && !details.isEmpty()) {
            PdfReportManager pdfManager = new PdfReportManager(this);
            pdfManager.printInvoice(header, details, viewModel.currentUser);
        } else {
            Toast.makeText(this, getString(R.string.msg_wait_or_empty_invoice), Toast.LENGTH_SHORT).show();
        }
    }

    private void showCustomerFilter() {
        viewModel.getAllPartners().observe(this, partners -> {
            String[] names = new String[partners.size()];
            for(int i=0; i<partners.size(); i++) names[i] = partners.get(i).name;

            new AlertDialog.Builder(this)
                    .setTitle(getString(R.string.select_customer))
                    .setItems(names, (d, which) -> viewModel.setCustomerFilter(partners.get(which).id))
                    .show();
        });
    }

    private void exportExcel() {
        InvoiceHeader header = viewModel.getActiveInvoiceHeader().getValue();
        List<InvoiceDetailItem> details = viewModel.getActiveInvoiceDetails().getValue();
        if (header != null && details != null) {
            ExportHelper.exportInvoiceToExcel(this, header, details);
        }
    }

    @Override
    public boolean onCreateOptionsMenu(android.view.Menu menu) {
        getMenuInflater().inflate(R.menu.menu_sales, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_add_invoice) {
            viewModel.createNewInvoiceTab();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}