package com.hpp.accountantpro.ui.sales;

import android.content.Context;
import com.hpp.accountantpro.utils.DocumentPreviewHelper;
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
import android.widget.TextView;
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
import com.hpp.accountantpro.databinding.ActivitySalesBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.ui.sales.adapter.ProductSearchAdapter;
import com.hpp.accountantpro.ui.sales.adapter.SalesPagerAdapter;
import com.hpp.accountantpro.utils.ExportHelper;
import com.hpp.accountantpro.utils.PdfReportManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class SalesActivity extends BasicActivity {

    private ActivitySalesBinding binding;
    private SalesViewModel viewModel;
    private SalesPagerAdapter pagerAdapter;
    private GmsBarcodeScanner scanner;
    private boolean selectNewestTabOnNextUpdate = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // P1-9: حراسة صلاحية فتح نقطة البيع
        com.hpp.accountantpro.data.entities.User __u = com.hpp.accountantpro.utils.SessionManager.getInstance(this).getCurrentUser();
        if (__u != null && !__u.isSuperAdmin && !__u.canOpenPOS) {
            android.widget.Toast.makeText(this, R.string.err_no_permission, android.widget.Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        binding = ActivitySalesBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(SalesViewModel.class);
        if (com.hpp.accountantpro.utils.GmsHelper.isGmsAvailable(this)) {
            try {
                scanner = GmsBarcodeScanning.getClient(this);
            } catch (Throwable ignored) {
                scanner = null;
            }
        }

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.sales), R.drawable.ic_back_arrow, null);

        setupViewPager();
        setupFab();
        observeMessages();
    }

    private void setupViewPager() {
        pagerAdapter = new SalesPagerAdapter(this);
        binding.viewPager.setAdapter(pagerAdapter);

        new TabLayoutMediator(binding.tabLayout, binding.viewPager, (tab, position) -> {
            View tabView = getLayoutInflater().inflate(R.layout.item_invoice_tab, null);
            TextView tvTitle = tabView.findViewById(R.id.tvTabTitle);
            ImageButton btnClose = tabView.findViewById(R.id.btnCloseTab);
            tvTitle.setText(pagerAdapter.getPageTitle(position));
            tvTitle.setTextColor(androidx.core.content.ContextCompat.getColor(this, R.color.primary_color));
            InvoiceHeader targetHeader = pagerAdapter.getInvoiceAt(position);
            btnClose.setOnClickListener(v -> {
                if (targetHeader != null) handleCloseTab(targetHeader);
            });
            tab.setCustomView(tabView);
        }).attach();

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

        viewModel.getOpenInvoicesList().observe(this, invoices -> {
            if (invoices == null || invoices.isEmpty()) {
                viewModel.ensureAtLeastOneDraft();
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

    private void handleCloseTab(InvoiceHeader header) {
        viewModel.requestCloseDraftTab(header.id, new SalesViewModel.OnTabCloseDecisionListener() {
            @Override
            public void onClosedImmediately() {
                runOnUiThread(() -> Toast.makeText(SalesActivity.this, R.string.msg_tab_closed, Toast.LENGTH_SHORT).show());
            }

            @Override
            public void onCannotCloseOnlyEmptyTab() {
                runOnUiThread(() -> Toast.makeText(SalesActivity.this, R.string.msg_cannot_close_only_empty_tab, Toast.LENGTH_SHORT).show());
            }

            @Override
            public void onConfirmDeleteWithItems(String invoiceId, String invoiceNumber, int itemCount) {
                runOnUiThread(() -> {
                    com.hpp.accountantpro.ui.common.ConfirmActionBottomSheet sheet =
                            com.hpp.accountantpro.ui.common.ConfirmActionBottomSheet.newInstance(
                                    getString(R.string.confirm_close_tab_title),
                                    getString(R.string.confirm_close_tab_msg_fmt, invoiceNumber, itemCount),
                                    getString(R.string.btn_delete_tab),
                                    R.drawable.ic_delete,
                                    true
                            );
                    sheet.setOnConfirmListener(() -> viewModel.deleteDraftTabConfirmed(invoiceId));
                    sheet.show(getSupportFragmentManager(), "sheet_confirm_close_sales_tab");
                });
            }
        });
    }

    private void setupFab() {
        binding.fabNewInvoice.setOnClickListener(v -> {
            selectNewestTabOnNextUpdate = true;
            viewModel.createNewInvoiceTab();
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
        showProductSearchDialog(false);
    }

    public void showProductSearchDialog(boolean startInGridMode) {
        ProductPickerBottomSheet.newInstance(false, startInGridMode)
                .show(getSupportFragmentManager(), "sheet_product_picker");
    }

    public void showInvoiceSettingsDialog() {
        InvoiceHeaderBottomSheet.newInstance(false)
                .show(getSupportFragmentManager(), "sheet_invoice_header");
    }

    private void exportPdf() {
        InvoiceHeader header = viewModel.getActiveInvoiceHeader().getValue();
        List<InvoiceDetailItem> details = viewModel.getActiveInvoiceDetails().getValue();
        if (header != null && details != null && !details.isEmpty()) {
            if (header.id != null && !header.id.trim().isEmpty()) {
                DocumentPreviewHelper.showInvoicePreview(this, header.id, viewModel.currentUser);
            } else {
                new PdfReportManager(this).printInvoice(header, details, viewModel.currentUser);
            }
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
        getMenuInflater().inflate(R.menu.menu_sales, menu);
        tintMenuIcon(menu, R.id.action_search, R.color.icon_sales);
        tintMenuIcon(menu, R.id.action_sales_return, R.color.icon_purchases);
        tintMenuIcon(menu, R.id.action_invoice_settings, R.color.icon_accounts);
        return true;
    }

    private void tintMenuIcon(Menu menu, int itemId, int colorRes) {
        MenuItem item = menu.findItem(itemId);
        if (item != null) {
            androidx.core.view.MenuItemCompat.setIconTintList(item,
                    android.content.res.ColorStateList.valueOf(
                            androidx.core.content.ContextCompat.getColor(this, colorRes)));
        }
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_invoice_settings) {
            showInvoiceSettingsDialog();
            return true;
        } else if (id == R.id.action_sales_return) {
            if (viewModel.currentUser != null && !viewModel.currentUser.isSuperAdmin && !viewModel.currentUser.canDoReturn) {
                Toast.makeText(this, R.string.err_no_return_permission, Toast.LENGTH_SHORT).show();
                return true;
            }
            InvoiceReturnBottomSheet.newForType(com.hpp.accountantpro.data.enums.InvoiceType.SALES.name())
                    .show(getSupportFragmentManager(), "sheet_sales_return");
            return true;
        } else if (id == R.id.action_search) {
            showProductSearchDialog();
            return true;
        } else if (id == R.id.action_shift_closing) {
            if (viewModel.currentUser != null && !viewModel.currentUser.isSuperAdmin && !viewModel.currentUser.canCloseShift) {
                Toast.makeText(this, R.string.err_no_close_shift_permission, Toast.LENGTH_SHORT).show();
                return true;
            }
            com.hpp.accountantpro.ui.vouchers.ShiftClosingBottomSheet.newInstance()
                    .show(getSupportFragmentManager(), "sheet_shift_closing");
            return true;
        } else if (id == R.id.action_export_pdf) {
            exportPdf();
            return true;
        } else if (id == R.id.action_export_excel) {
            exportExcel();
            return true;
        }
        if (id == R.id.action_scan_barcode) { openCenteredScanner(); return true; }
        return super.onOptionsItemSelected(item);
    }
    private void openCenteredScanner(){
        com.hpp.accountantpro.ui.common.BarcodeScannerDialogFragment dlg = new com.hpp.accountantpro.ui.common.BarcodeScannerDialogFragment();
        dlg.setOnScanListener(this::handleScannedBarcode);
        dlg.show(getSupportFragmentManager(), "centered_scanner");
    }
    private void handleScannedBarcode(String code){
        com.hpp.accountantpro.utils.AppExecutors.get().io().execute(() -> {
            com.hpp.accountantpro.data.entities.Product pr =
                    com.hpp.accountantpro.data.AppDatabase.getDatabase(getApplicationContext()).productDao().getProductByBarcodeSync(code);
            runOnUiThread(() -> {
                if (isFinishing()) return;
                if (pr != null) {
                    viewModel.addProductToInvoice(pr, 1.0);
                } else {
                    new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                        .setTitle(R.string.msg_product_not_found_title)
                        .setMessage(getString(R.string.msg_product_not_found, code))
                        .setPositiveButton(R.string.action_add_new_product, (d,w) ->
                            startActivity(new android.content.Intent(this, com.hpp.accountantpro.ui.inventory.AddProductActivity.class)))
                        .setNegativeButton(R.string.cancel, null)
                        .show();
                }
            });
        });
    }
}
