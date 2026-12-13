package com.hpp.accountantpro.ui.purchases;

import android.view.MenuItem;
import android.view.Menu;
import com.hpp.accountantpro.ui.base.BasicActivity;
import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayoutMediator;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.databinding.ActivityPurchasesBinding; // نعيد استخدام نفس التصميم
import com.hpp.accountantpro.ui.sales.adapter.SalesPagerAdapter;
import com.hpp.accountantpro.utils.ExportHelper;
import com.hpp.accountantpro.utils.PdfReportManager;
import com.hpp.accountantpro.utils.SessionManager;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class PurchasesActivity extends BasicActivity {

    private ActivityPurchasesBinding binding;
    private PurchasesViewModel viewModel;
    private SalesPagerAdapter pagerAdapter;
    private List<InvoiceHeader> currentList = new ArrayList<>();

    // متغيرات الفلتر
    private long fromDate = 0;
    private long toDate = System.currentTimeMillis();
    private String selectedSupplierId = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityPurchasesBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // 1. التحقق من الصلاحيات
        if (!SessionManager.getInstance(this).getCurrentUser().canAccessPurchases) {
            Toast.makeText(this, getString(R.string.err_no_purchases_section_permission), Toast.LENGTH_SHORT).show();
            finish();
            return;
        }

        setupToolbar();
        setupViewModel();
        setupViewPager();

        binding.fabAddPurchase.setOnClickListener(v -> viewModel.createNewInvoice());
    }

    private void setupToolbar() {
        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.title_purchase_invoices), R.drawable.ic_back_arrow, null);
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_purchases, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_filter_date) {
            showDateFilter();
            return true;
        } else if (id == R.id.action_filter_supplier) {
            showSupplierFilter();
            return true;
        } else if (id == R.id.action_show_all) {
            resetFilters();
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

    private void setupViewModel() {
        viewModel = new ViewModelProvider(this).get(PurchasesViewModel.class);

        // مراقبة القائمة (تتأثر بالفلاتر)
        viewModel.getInvoices().observe(this, invoices -> {
            currentList = invoices;
            pagerAdapter.setInvoices(invoices);
            if (invoices.isEmpty()) {
                // إذا القائمة فارغة ولم نكن في وضع الفلتر، ننشئ فاتورة جديدة
                if (fromDate == 0 && selectedSupplierId == null) {
                    viewModel.createNewInvoice();
                } else {
                    Toast.makeText(this, getString(R.string.msg_no_matching_invoices), Toast.LENGTH_SHORT).show();
                }
            }
        });

        viewModel.getToastMessage().observe(this, msg ->
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show());
    }

    private void setupViewPager() {
        pagerAdapter = new SalesPagerAdapter(this);
        binding.viewPager.setAdapter(pagerAdapter);

        new TabLayoutMediator(binding.tabLayout, binding.viewPager, (tab, position) -> {
            InvoiceHeader header = pagerAdapter.getInvoiceAt(position);
            if (header != null) {
                String num = header.invoiceNumber.length() > 4 ?
                        header.invoiceNumber.substring(header.invoiceNumber.length() - 4) : header.invoiceNumber;
                tab.setText("#" + num);
            }
        }).attach();
    }

    // --- الفلاتر ---

    private void showDateFilter() {
        MaterialDatePicker<androidx.core.util.Pair<Long, Long>> picker =
                MaterialDatePicker.Builder.dateRangePicker().setTitleText(getString(R.string.title_select_period)).build();

        picker.addOnPositiveButtonClickListener(selection -> {
            fromDate = selection.first;
            toDate = selection.second;
            viewModel.applyFilters(fromDate, toDate, selectedSupplierId);
        });
        picker.show(getSupportFragmentManager(), "DATE_PICKER");
    }

    private void showSupplierFilter() {
        // نحتاج قائمة الموردين من ViewModel
//        viewModel.getSuppliers().observe(this, suppliers -> {
//            ArrayAdapter<Partner> adapter = new ArrayAdapter<>(this, android.R.layout.select_dialog_singlechoice, suppliers);
//
//            new MaterialAlertDialogBuilder(this)
//                    .setTitle("اختر المورد")
//                    .setAdapter(adapter, (dialog, which) -> {
//                        Partner p = adapter.getItem(which);
//                        selectedSupplierId = p.id;
//                        viewModel.applyFilters(fromDate, toDate, selectedSupplierId);
//                    })
//                    .show();
//        });
    }

    private void resetFilters() {
        fromDate = 0;
        selectedSupplierId = null;
        viewModel.applyFilters(0, 0, null); // إعادة تعيين
        Toast.makeText(this, getString(R.string.msg_showing_all), Toast.LENGTH_SHORT).show();
    }

    // --- التصدير ---

    private void exportPdf() {
        if (currentList.isEmpty()) {
            Toast.makeText(this, getString(R.string.msg_no_data_to_export), Toast.LENGTH_SHORT).show();
            return;
        }
        // تحويل InvoiceHeader إلى ReportRow للطباعة باستخدام PdfReportManager الموجود
        // أو إنشاء دالة مخصصة لقائمة الفواتير
        PdfReportManager reportManager = new PdfReportManager(this);
        // ... استدعاء دالة الطباعة (تحتاج لتجهيز البيانات) ...
        Toast.makeText(this, getString(R.string.msg_exporting_pdf), Toast.LENGTH_SHORT).show();
    }

    private void exportExcel() {
        if (checkPermission()) {
            if (currentList.isEmpty()) return;

            File file = ExportHelper.exportInvoicesToCSV(this, currentList, "Purchase_Report");
            if (file != null) {
                openFile(file);
            }
        } else {
            requestPermission();
        }
    }

    // --- أدوات مساعدة ---
    private boolean checkPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) return true;
        return ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED;
    }

    private void requestPermission() {
        ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 100);
    }

    private void openFile(File file) {
        Intent intent = new Intent(Intent.ACTION_VIEW);
        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
        intent.setDataAndType(uri, "text/csv");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(intent, getString(R.string.title_open_report)));
    }
}