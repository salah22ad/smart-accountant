package com.hpp.accountantpro.ui.sales;

import android.content.Context;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Menu;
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
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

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
import com.hpp.accountantpro.utils.ExportHelper;
import com.hpp.accountantpro.utils.PdfReportManager;

import java.util.ArrayList;
import java.util.List;

public class SalesActivity extends AppCompatActivity {

    private ActivitySalesBinding binding;
    private SalesViewModel viewModel;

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

        viewModel.loadAllProductsEnhanced();
    }

    private void setupToolbar() {
        setSupportActionBar(binding.toolbar);
        binding.toolbar.setNavigationOnClickListener(v -> finish());
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(getString(R.string.point_of_sale));
        }
    }

    private void setupEnhancedPOS() {
        setupProductGrid();
        setupCart();
        setupSearch();
        setupCartButtons();
    }

    private void setupProductGrid() {
        RecyclerView rvProducts = binding.content.rvProducts;
        if (rvProducts == null) return;

        productGridAdapter = new ProductGridAdapter((product, availableQuantity) -> showQuantityDialog(product));
        rvProducts.setLayoutManager(new GridLayoutManager(this, 3));
        rvProducts.setAdapter(productGridAdapter);
    }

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
                Toast.makeText(SalesActivity.this, getString(R.string.label_edit_item, item.productName), Toast.LENGTH_SHORT).show();
            }
        });

        rvCartItems.setLayoutManager(new LinearLayoutManager(this));
        rvCartItems.setAdapter(cartAdapter);
    }

    private void setupSearch() {
        EditText etSearch = binding.content.etSearch;
        if (etSearch == null) return;

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override
            public void afterTextChanged(Editable s) {
                etSearch.removeCallbacks(searchRunnable);
                etSearch.postDelayed(searchRunnable, 300);
            }
        });

        etSearch.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                performSearch(v.getText().toString());
                hideKeyboard(v);
                return true;
            }
            return false;
        });

        ImageButton btnScanBarcode = binding.content.btnScanBarcode;
        if (btnScanBarcode != null) {
            btnScanBarcode.setOnClickListener(v ->
                    Toast.makeText(this, getString(R.string.msg_barcode_scanner_under_dev), Toast.LENGTH_SHORT).show()
            );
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

    private void setupCartButtons() {
        Button btnClearCart = binding.content.btnClearCart;
        if (btnClearCart != null) {
            btnClearCart.setOnClickListener(v -> {
                Boolean empty = viewModel.getIsEmptyCart().getValue();
                if (empty != null && !empty) {
                    showClearCartConfirmation();
                }
            });
        }

        Button btnCheckout = binding.content.btnCheckout;
        if (btnCheckout != null) {
            btnCheckout.setOnClickListener(v -> {
                Boolean empty = viewModel.getIsEmptyCart().getValue();
                if (empty != null && !empty) {
                    showPaymentSheet();
                } else {
                    Toast.makeText(this, getString(R.string.empty_cart), Toast.LENGTH_SHORT).show();
                }
            });
        }
    }

    private void showPaymentSheet() {
        Double total = viewModel.getCartTotal().getValue();
        double amount = total != null ? total : 0.0;
        PaymentBottomSheetFragment sheet = PaymentBottomSheetFragment.newInstance(amount,
                (boxId, foreign, rate, symbol, note) -> {
                    viewModel.confirmPosting(boxId, foreign, rate, symbol, note);
                    viewModel.createNewInvoiceTab();
                });
        viewModel.getBoxes().observe(this, sheet::setBoxes);
        viewModel.getCurrencies().observe(this, sheet::setCurrencies);
        sheet.show(getSupportFragmentManager(), "PAYMENT");
    }

    private void showClearCartConfirmation() {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.title_clear_cart))
                .setMessage(getString(R.string.msg_confirm_clear_cart))
                .setPositiveButton(getString(R.string.clear), (d, w) -> viewModel.clearCart())
                .setNegativeButton(getString(R.string.cancel), null)
                .show();
    }

    private void observeViewModel() {
        viewModel.getActiveInvoiceId().observe(this, id -> {
            if (id != null) {
                viewModel.onInvoiceChangedEnhanced(id);
            }
        });

        viewModel.getFilteredProducts().observe(this, products -> {
            if (products != null) {
                productGridAdapter.setProducts(products);
                View layoutEmpty = binding.content.layoutEmpty;
                if (layoutEmpty != null) {
                    layoutEmpty.setVisibility(products.isEmpty() ? View.VISIBLE : View.GONE);
                }
            }
        });

        viewModel.getIsLoading().observe(this, isLoading -> {
            ProgressBar progressBar = binding.content.progressBar;
            if (progressBar != null) {
                progressBar.setVisibility(isLoading != null && isLoading ? View.VISIBLE : View.GONE);
            }
        });

        viewModel.getCartItems().observe(this, items -> {
            if (items != null) {
                cartAdapter.setItems(items);
            }
        });

        viewModel.getCartTotal().observe(this, total -> {
            TextView tvTotalAmount = binding.content.tvTotalAmount;
            if (tvTotalAmount != null && total != null) {
                tvTotalAmount.setText(viewModel.getFormattedCartTotalEnhanced());
            }
        });

        viewModel.getIsEmptyCart().observe(this, isEmpty -> {
            Button btnCheckout = binding.content.btnCheckout;
            if (btnCheckout != null) {
                btnCheckout.setEnabled(isEmpty == null || !isEmpty);
            }
        });

        viewModel.getToastMessage().observe(this, msg -> {
            if (msg != null) {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            }
        });

        viewModel.getEventMessage().observe(this, event -> {
            if (event != null) {
                handleEventMessage(event);
            }
        });
    }

    private void handleEventMessage(String event) {
        switch (event) {
            case "BEEP":
                playSoundIfExists(R.raw.beep_success);
                break;
            case "STOCK_ERROR":
                playSoundIfExists(R.raw.beep_error);
                break;
            case "CLICK":
                playSoundIfExists(R.raw.click);
                break;
        }
    }

    private void playSoundIfExists(int soundResId) {
        try {
            MediaPlayer mp = MediaPlayer.create(this, soundResId);
            if (mp != null) {
                mp.setOnCompletionListener(MediaPlayer::release);
                mp.start();
            }
        } catch (Exception ignored) {
        }
    }

    private void setupFab() {
        binding.fabNewInvoice.setOnClickListener(v -> showProductSearchDialog());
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
            showQuantityDialog(item);
            dialog.dismiss();
        });
        rv.setAdapter(adapter);

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void afterTextChanged(Editable s) {
                viewModel.searchProducts(s.toString()).observe(SalesActivity.this, adapter::setProducts);
            }
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
        });

        if (btnClose != null) {
            btnClose.setOnClickListener(v -> dialog.dismiss());
        }

        viewModel.searchProducts("").observe(this, adapter::setProducts);
        dialog.show();
    }

    private void showQuantityDialog(ProductWithStock item) {
        if (item != null && item.product != null) {
            showQuantityDialog(item.product);
        }
    }

    private void showQuantityDialog(Product product) {
        if (product == null) return;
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
            String qtyStr = etQuantity.getText().toString().trim();
            if (qtyStr.isEmpty()) return;

            double quantity;
            try {
                quantity = Double.parseDouble(qtyStr);
            } catch (NumberFormatException e) {
                return;
            }
            if (quantity <= 0) return;

            if (viewModel.canChangePrice() && !etPrice.getText().toString().trim().isEmpty()) {
                try {
                    product.sellPriceRetail = Double.parseDouble(etPrice.getText().toString().trim());
                } catch (NumberFormatException ignored) {
                }
            }

            viewModel.addToCartEnhanced(product, quantity);
        });

        builder.setNegativeButton(getString(R.string.cancel), (d, which) -> d.dismiss());

        AlertDialog qtyDialog = builder.create();
        qtyDialog.setOnShowListener(dialogInterface -> {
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
            List<Partner> partners = viewModel.getAllPartners().getValue();
            if (partners != null) {
                for (Partner p : partners) {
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
            String name = etName.getText().toString().trim();
            String phone = etPhone.getText().toString().trim();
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
        List<InvoiceDetailItem> details = viewModel.getCartItems().getValue();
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
            for (int i = 0; i < partners.size(); i++) names[i] = partners.get(i).name;
            new AlertDialog.Builder(this)
                    .setTitle(getString(R.string.select_customer))
                    .setItems(names, (d, which) -> viewModel.setCustomerFilter(partners.get(which).id))
                    .show();
        });
    }

    private void exportExcel() {
        InvoiceHeader header = viewModel.getActiveInvoiceHeader().getValue();
        List<InvoiceDetailItem> details = viewModel.getCartItems().getValue();
        if (header != null && details != null && !details.isEmpty()) {
            ExportHelper.exportInvoiceToExcel(this, header, details);
        } else {
            Toast.makeText(this, getString(R.string.msg_wait_or_empty_invoice), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_sales, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_add_invoice) {
            viewModel.createNewInvoiceTab();
            return true;
        } else if (id == R.id.action_invoice_settings) {
            showInvoiceSettingsDialog();
            return true;
        } else if (id == R.id.action_search) {
            showProductSearchDialog();
            return true;
        } else if (id == R.id.action_filter_customer) {
            showCustomerFilter();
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
