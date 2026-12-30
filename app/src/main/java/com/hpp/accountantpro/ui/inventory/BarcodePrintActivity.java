package com.hpp.accountantpro.ui.inventory;

import android.content.Intent;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.data.entities.ProductUnit;
import com.hpp.accountantpro.data.enums.InvoiceType;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.databinding.ActivityBarcodePrintBinding;
import com.hpp.accountantpro.sync.SyncManager;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.AppFontHelper;
import com.hpp.accountantpro.utils.BarcodeGenerator;
import com.hpp.accountantpro.utils.BarcodeLabelManager;
import com.hpp.accountantpro.utils.CurrencySubunitHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.ThermalPrinterManager;
import com.hpp.accountantpro.utils.UIHelper;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * استوديو طباعة الباركود والملصقات (المرحلة F.6):
 * - معاينة حية للملصق (اسم الشركة أعلى، الصنف والوحدة، الباركود أو QR، السعر والعملة ﷼، الصلاحية، الضريبة).
 * - طباعة حرارية بلوتوث (50x30 / 40x25 / 58mm / 80mm) + تصدير شبكات A4 PDF (3x8 / 4x10 / 5x13).
 * - إضافة أصناف بوحداتها المتعددة + استيراد جماعي من فواتير المشتريات بكمياتها.
 */
public class BarcodePrintActivity extends BasicActivity {

    public static final String EXTRA_PRODUCT_ID = "EXTRA_PRODUCT_ID";

    private ActivityBarcodePrintBinding binding;
    private PrefsManager prefs;
    private AppDatabase db;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private final BarcodeLabelManager.LabelConfig config = new BarcodeLabelManager.LabelConfig();
    private final List<BarcodeLabelManager.LabelItem> queue = new ArrayList<>();
    private QueueAdapter queueAdapter;
    private Bitmap latestPreviewBitmap = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityBarcodePrintBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        prefs = PrefsManager.getInstance(this);
        db = AppDatabase.getDatabase(this);

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.layoutBarcodeActionsBar,
                binding.topBar.toolbar, getString(R.string.barcode_studio_title), R.drawable.ic_back_arrow, null);

        String shopName = prefs.getString(PrefsManager.KEY_SHOP_NAME_AR, "").trim();
        config.companyName = !shopName.isEmpty() ? shopName : getString(R.string.app_name);
        String sym = prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");
        String curCode = prefs.getString(PrefsManager.KEY_CURRENCY_CODE, "");
        config.currencySymbol = sym.isEmpty()
                ? CurrencySubunitHelper.RIAL_UNICODE_SYMBOL
                : CurrencySubunitHelper.normalizeSymbol(curCode, sym);

        setupControls();
        setupQueueRecycler();

        String preselectId = getIntent().getStringExtra(EXTRA_PRODUCT_ID);
        if (preselectId != null && !preselectId.trim().isEmpty()) {
            addProductByIdAsync(preselectId.trim(), 1);
        } else {
            refreshPreviewAndTotals();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (latestPreviewBitmap != null && !latestPreviewBitmap.isRecycled()) {
            latestPreviewBitmap.recycle();
            latestPreviewBitmap = null;
        }
    }

    private void setupControls() {
        binding.swShowCompanyName.setOnCheckedChangeListener((b, c) -> { config.showCompanyName = c; refreshPreviewAndTotals(); });
        binding.swShowPrice.setOnCheckedChangeListener((b, c) -> { config.showPrice = c; refreshPreviewAndTotals(); });
        binding.swShowExpiry.setOnCheckedChangeListener((b, c) -> { config.showExpiry = c; refreshPreviewAndTotals(); });
        binding.swShowTaxBadge.setOnCheckedChangeListener((b, c) -> { config.showTaxIncluded = c; refreshPreviewAndTotals(); });

        String[] formats = new String[]{
                getString(R.string.code_format_barcode_1d),
                getString(R.string.code_format_qr_2d)
        };
        binding.actCodeFormat.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, formats));
        binding.actCodeFormat.setText(formats[0], false);
        binding.actCodeFormat.setOnItemClickListener((p, v, pos, id) -> {
            config.useQrCode = (pos == 1);
            refreshPreviewAndTotals();
        });

        String[] thermalSizes = new String[]{
                getString(R.string.label_size_50x30),
                getString(R.string.label_size_40x25),
                getString(R.string.label_size_58mm),
                getString(R.string.label_size_80mm)
        };
        binding.actThermalSize.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, thermalSizes));
        binding.actThermalSize.setText(thermalSizes[0], false);
        binding.actThermalSize.setOnItemClickListener((p, v, pos, id) -> {
            config.thermalSizePreset = pos;
            refreshPreviewAndTotals();
        });

        String[] a4Grids = new String[]{
                getString(R.string.a4_grid_3x8),
                getString(R.string.a4_grid_4x10),
                getString(R.string.a4_grid_5x13)
        };
        binding.actA4Grid.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, a4Grids));
        binding.actA4Grid.setText(a4Grids[0], false);
        binding.actA4Grid.setOnItemClickListener((p, v, pos, id) -> config.a4GridPreset = pos);

        binding.btnAddProductToQueue.setOnClickListener(v -> showProductPickerDialog());
        binding.btnImportPurchaseQueue.setOnClickListener(v -> showPurchaseInvoicePickerDialog());
        binding.btnPrintThermalLabels.setOnClickListener(v -> printThermalLabels());
        binding.btnExportA4Pdf.setOnClickListener(v -> exportA4Pdf());
    }

    private void setupQueueRecycler() {
        queueAdapter = new QueueAdapter();
        binding.rvLabelQueue.setLayoutManager(new LinearLayoutManager(this));
        binding.rvLabelQueue.setAdapter(queueAdapter);
    }

    private void addProductByIdAsync(String productId, int copies) {
        executor.execute(() -> {
            Product p = db.productDao().getProductByIdSync(productId);
            if (p == null) return;
            String bc = ensureProductBarcodeSync(p);
            BarcodeLabelManager.LabelItem item = new BarcodeLabelManager.LabelItem(
                    p.id, p.name != null ? p.name : "-", p.unitName, bc, p.sellPriceRetail, p.expiryDate, copies);
            runOnUiThread(() -> {
                enqueueOrIncrement(item);
                refreshPreviewAndTotals();
            });
        });
    }

    private String ensureProductBarcodeSync(Product p) {
        if (p.barcode != null && !p.barcode.trim().isEmpty()) {
            return p.barcode.trim();
        }
        String gen = generateUnusedEan13Sync();
        p.barcode = gen;
        p.isSynced = false;
        p.updatedAt = System.currentTimeMillis();
        db.productDao().update(p);
        SyncManager.triggerSync(this);
        runOnUiThread(() -> Toast.makeText(this, R.string.barcode_auto_assigned_note, Toast.LENGTH_SHORT).show());
        return gen;
    }

    private String generateUnusedEan13Sync() {
        String code = BarcodeGenerator.generateInternalEan13();
        for (int i = 0; i < 20; i++) {
            if (db.productDao().checkBarcodeExists(code) == 0
                    && db.productUnitDao().countBarcodeAnywhereSync(code) == 0) {
                return code;
            }
            code = BarcodeGenerator.generateInternalEan13();
        }
        return code;
    }

    private void showProductPickerDialog() {
        executor.execute(() -> {
            List<Product> products = db.productDao().getAllProductsSync();
            List<Product> active = new ArrayList<>();
            if (products != null) {
                for (Product p : products) {
                    if (!p.isDeleted) active.add(p);
                }
            }
            runOnUiThread(() -> {
                if (active.isEmpty()) {
                    Toast.makeText(this, R.string.no_products_found, Toast.LENGTH_SHORT).show();
                    return;
                }
                String[] labels = new String[active.size()];
                for (int i = 0; i < active.size(); i++) {
                    Product p = active.get(i);
                    String bcHint = (p.barcode != null && !p.barcode.trim().isEmpty()) ? (" [" + p.barcode + "]") : "";
                    labels[i] = p.name + " — " + UIHelper.formatSmartAmount(p.sellPriceRetail) + " " + config.currencySymbol + bcHint;
                }
                new com.hpp.accountantpro.ui.base.ActionSheet(this).title(R.string.pick_product_for_label_title)
                        .setItems(labels, (d, which) -> promptUnitOrEnqueue(active.get(which)))
                        .show();
            });
        });
    }

    private void promptUnitOrEnqueue(Product product) {
        executor.execute(() -> {
            List<ProductUnit> units = db.productUnitDao().getUnitsForProductSync(product.id);
            if (units == null || units.isEmpty()) {
                String bc = ensureProductBarcodeSync(product);
                BarcodeLabelManager.LabelItem item = new BarcodeLabelManager.LabelItem(
                        product.id, product.name, product.unitName, bc, product.sellPriceRetail, product.expiryDate, 1);
                runOnUiThread(() -> {
                    enqueueOrIncrement(item);
                    refreshPreviewAndTotals();
                });
                return;
            }

            runOnUiThread(() -> {
                String baseName = (product.unitName != null && !product.unitName.trim().isEmpty())
                        ? product.unitName.trim() : getString(R.string.piece);
                String[] opts = new String[units.size() + 1];
                opts[0] = baseName + " — " + UIHelper.formatSmartAmount(product.sellPriceRetail) + " " + config.currencySymbol;
                for (int i = 0; i < units.size(); i++) {
                    ProductUnit u = units.get(i);
                    opts[i + 1] = u.unitName + " — " + UIHelper.formatSmartAmount(u.sellPriceRetail) + " " + config.currencySymbol;
                }
                new com.hpp.accountantpro.ui.base.ActionSheet(this).title(R.string.pick_unit_for_label_title)
                        .setItems(opts, (d, which) -> executor.execute(() -> {
                            if (which == 0) {
                                String bc = ensureProductBarcodeSync(product);
                                BarcodeLabelManager.LabelItem it = new BarcodeLabelManager.LabelItem(
                                        product.id, product.name, baseName, bc, product.sellPriceRetail, product.expiryDate, 1);
                                runOnUiThread(() -> { enqueueOrIncrement(it); refreshPreviewAndTotals(); });
                            } else {
                                ProductUnit u = units.get(which - 1);
                                String bc = (u.barcode != null && !u.barcode.trim().isEmpty())
                                        ? u.barcode.trim() : ensureProductBarcodeSync(product);
                                BarcodeLabelManager.LabelItem it = new BarcodeLabelManager.LabelItem(
                                        product.id, product.name, u.unitName, bc, u.sellPriceRetail, product.expiryDate, 1);
                                runOnUiThread(() -> { enqueueOrIncrement(it); refreshPreviewAndTotals(); });
                            }
                        }))
                        .show();
            });
        });
    }

    private void showPurchaseInvoicePickerDialog() {
        executor.execute(() -> {
            List<InvoiceHeader> invoices = db.invoiceDao().getPostedInvoicesByTypeSync(InvoiceType.PURCHASE.name(), 20);
            runOnUiThread(() -> {
                if (invoices == null || invoices.isEmpty()) {
                    Toast.makeText(this, R.string.err_no_purchase_invoices, Toast.LENGTH_LONG).show();
                    return;
                }
                SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                String[] labels = new String[invoices.size()];
                for (int i = 0; i < invoices.size(); i++) {
                    InvoiceHeader h = invoices.get(i);
                    String dt = h.date != null ? sdf.format(new Date(h.date)) : "-";
                    labels[i] = (h.invoiceNumber != null ? h.invoiceNumber : "#")
                            + "  (" + dt + ")  •  " + UIHelper.formatSmartAmount(h.netAmount) + " " + config.currencySymbol;
                }
                new com.hpp.accountantpro.ui.base.ActionSheet(this).title(R.string.pick_purchase_invoice_title)
                        .setItems(labels, (d, which) -> importPurchaseInvoiceAsync(invoices.get(which).id))
                        .show();
            });
        });
    }

    private void importPurchaseInvoiceAsync(String invoiceId) {
        executor.execute(() -> {
            List<InvoiceDetailItem> details = db.invoiceDao().getInvoiceDetailsSync(invoiceId);
            if (details == null || details.isEmpty()) return;
            List<BarcodeLabelManager.LabelItem> imported = new ArrayList<>();
            for (InvoiceDetailItem d : details) {
                Product p = db.productDao().getProductByIdSync(d.productId);
                if (p == null) continue;
                String bc = ensureProductBarcodeSync(p);
                double sellPrice = p.sellPriceRetail;
                if (d.unitId != null && !d.unitId.trim().isEmpty()) {
                    ProductUnit pu = db.productUnitDao().getUnitByIdSync(d.unitId);
                    if (pu != null) {
                        if (pu.barcode != null && !pu.barcode.trim().isEmpty()) bc = pu.barcode.trim();
                        if (pu.sellPriceRetail > 0.0) sellPrice = pu.sellPriceRetail;
                    }
                }
                int qty = Math.max(1, (int) Math.round(d.quantity));
                Long expiry=null;
                if(d.lotExpiry!=null){
                    try{
                        expiry=java.time.LocalDate.parse(d.lotExpiry).atStartOfDay(java.time.ZoneId.systemDefault())
                                .toInstant().toEpochMilli();
                    } catch(java.time.DateTimeException invalid){ /* Do not substitute another batch date. */ }
                }
                imported.add(new BarcodeLabelManager.LabelItem(
                        p.id, p.name, d.unitName, bc, sellPrice, expiry, qty));
            }
            runOnUiThread(() -> {
                for (BarcodeLabelManager.LabelItem it : imported) {
                    enqueueOrIncrement(it);
                }
                refreshPreviewAndTotals();
                Toast.makeText(this, getString(R.string.msg_imported_from_purchase_fmt, imported.size()), Toast.LENGTH_LONG).show();
            });
        });
    }

    private void enqueueOrIncrement(BarcodeLabelManager.LabelItem newItem) {
        for (BarcodeLabelManager.LabelItem existing : queue) {
            if (existing.barcode.equals(newItem.barcode) && existing.productId.equals(newItem.productId)
                    && java.util.Objects.equals(existing.expiryDate,newItem.expiryDate)) {
                existing.copies += newItem.copies;
                return;
            }
        }
        queue.add(newItem);
    }

    private void refreshPreviewAndTotals() {
        int totalLabels = 0;
        for (BarcodeLabelManager.LabelItem it : queue) totalLabels += Math.max(1, it.copies);
        binding.tvTotalLabelsBadge.setText(getString(R.string.label_total_copies_fmt, totalLabels));

        boolean empty = queue.isEmpty();
        binding.tvQueueEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.rvLabelQueue.setVisibility(empty ? View.GONE : View.VISIBLE);
        queueAdapter.notifyDataSetChanged();

        BarcodeLabelManager.LabelItem sample = empty
                ? new BarcodeLabelManager.LabelItem("sample", getString(R.string.ph_product_name).replace("مثال: ", "").replace("e.g. ", ""),
                getString(R.string.piece), "2001234567890", 5000.5, System.currentTimeMillis() + 86400000L * 180L, 1)
                : queue.get(0);

        int[] px = BarcodeLabelManager.resolveThermalPixelSize(config.thermalSizePreset);
        Bitmap preview = BarcodeLabelManager.renderLabelBitmap(this, sample, config, px[0], px[1]);
        if (latestPreviewBitmap != null && !latestPreviewBitmap.isRecycled()) {
            latestPreviewBitmap.recycle();
        }
        latestPreviewBitmap = preview;
        binding.ivLabelPreview.setImageBitmap(preview);
    }

    private void printThermalLabels() {
        if (queue.isEmpty()) {
            Toast.makeText(this, R.string.err_barcode_queue_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        binding.btnPrintThermalLabels.setEnabled(false);
        final List<BarcodeLabelManager.LabelItem> snapshot = new ArrayList<>(queue);
        executor.execute(() -> {
            int[] px = BarcodeLabelManager.resolveThermalPixelSize(config.thermalSizePreset);
            List<Bitmap> bitmaps = new ArrayList<>();
            for (BarcodeLabelManager.LabelItem item : snapshot) {
                Bitmap bmp = BarcodeLabelManager.renderLabelBitmap(this, item, config, px[0], px[1]);
                for (int c = 0; c < Math.max(1, item.copies); c++) {
                    bitmaps.add(bmp);
                }
            }
            new ThermalPrinterManager(this).printBitmapLabels(bitmaps, new ThermalPrinterManager.PrintCallback() {
                @Override public void onSuccess(String message) {
                    runOnUiThread(() -> {
                        binding.btnPrintThermalLabels.setEnabled(true);
                        Toast.makeText(BarcodePrintActivity.this, message, Toast.LENGTH_LONG).show();
                    });
                }
                @Override public void onError(String error) {
                    runOnUiThread(() -> {
                        binding.btnPrintThermalLabels.setEnabled(true);
                        Toast.makeText(BarcodePrintActivity.this, error, Toast.LENGTH_LONG).show();
                    });
                }
            });
        });
    }

    private void exportA4Pdf() {
        if (queue.isEmpty()) {
            Toast.makeText(this, R.string.err_barcode_queue_empty, Toast.LENGTH_SHORT).show();
            return;
        }
        binding.btnExportA4Pdf.setEnabled(false);
        final List<BarcodeLabelManager.LabelItem> snapshot = new ArrayList<>(queue);
        executor.execute(() -> {
            File pdfFile = BarcodeLabelManager.exportA4LabelsPdf(this, snapshot, config);
            runOnUiThread(() -> {
                binding.btnExportA4Pdf.setEnabled(true);
                if (pdfFile == null) {
                    Toast.makeText(this, getString(R.string.err_save_failed, "PDF"), Toast.LENGTH_SHORT).show();
                    return;
                }
                Toast.makeText(this, getString(R.string.msg_labels_pdf_saved, pdfFile.getName()), Toast.LENGTH_LONG).show();
                try {
                    Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", pdfFile);
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType("application/pdf");
                    share.putExtra(Intent.EXTRA_STREAM, uri);
                    share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(share, getString(R.string.btn_export_a4_labels_pdf)));
                } catch (Exception ignored) {}
            });
        });
    }

    private class QueueAdapter extends RecyclerView.Adapter<QueueAdapter.VH> {
        @NonNull @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_barcode_queue_row, parent, false);
            AppFontHelper.applyFontToViewTree(parent.getContext(), v);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            BarcodeLabelManager.LabelItem item = queue.get(position);
            String title = item.productName;
            if (item.unitName != null && !item.unitName.trim().isEmpty()) {
                title += " (" + item.unitName.trim() + ")";
            }
            h.tvName.setText(title);
            h.tvSub.setText(item.barcode + "  •  " + UIHelper.formatSmartAmount(item.price) + " " + config.currencySymbol);
            h.tvCopies.setText(String.format(Locale.US, "%d", item.copies));

            h.btnMinus.setOnClickListener(v -> {
                if (item.copies > 1) {
                    item.copies--;
                    refreshPreviewAndTotals();
                }
            });
            h.btnPlus.setOnClickListener(v -> {
                if (item.copies < 500) {
                    item.copies++;
                    refreshPreviewAndTotals();
                }
            });
            h.btnRemove.setOnClickListener(v -> {
                int idx = h.getBindingAdapterPosition();
                if (idx >= 0 && idx < queue.size()) {
                    queue.remove(idx);
                    refreshPreviewAndTotals();
                }
            });
            h.itemView.setOnClickListener(v -> {
                int idx = h.getBindingAdapterPosition();
                if (idx > 0 && idx < queue.size()) {
                    BarcodeLabelManager.LabelItem picked = queue.remove(idx);
                    queue.add(0, picked);
                    refreshPreviewAndTotals();
                }
            });
        }

        @Override public int getItemCount() { return queue.size(); }

        class VH extends RecyclerView.ViewHolder {
            TextView tvName, tvSub, tvCopies;
            View btnMinus, btnPlus;
            ImageButton btnRemove;
            VH(View v) {
                super(v);
                tvName = v.findViewById(R.id.tvQueueProdName);
                tvSub = v.findViewById(R.id.tvQueueBarcodePrice);
                tvCopies = v.findViewById(R.id.tvQueueCopies);
                btnMinus = v.findViewById(R.id.btnQueueMinus);
                btnPlus = v.findViewById(R.id.btnQueuePlus);
                btnRemove = v.findViewById(R.id.btnQueueRemove);
            }
        }
    }
    @Override
    public boolean onCreateOptionsMenu(android.view.Menu menu) {
        menu.add(android.view.Menu.NONE, R.id.action_scan_barcode, 0, R.string.scan_barcode)
            .setIcon(R.drawable.ic_qr_code_scanner)
            .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS);
        return true;
    }
    @Override
    public boolean onOptionsItemSelected(@NonNull android.view.MenuItem item) {
        if (item.getItemId() == R.id.action_scan_barcode) {
            com.hpp.accountantpro.ui.common.BarcodeScannerDialogFragment dlg = new com.hpp.accountantpro.ui.common.BarcodeScannerDialogFragment();
            dlg.setOnScanListener(code -> com.hpp.accountantpro.utils.AppExecutors.get().io().execute(() -> {
                com.hpp.accountantpro.data.entities.Product pr =
                        com.hpp.accountantpro.data.AppDatabase.getDatabase(getApplicationContext()).productDao().getProductByBarcodeSync(code);
                runOnUiThread(() -> {
                    if (pr != null) {
                        android.content.Intent i = new android.content.Intent(this, BarcodePrintActivity.class);
                        i.putExtra(BarcodePrintActivity.EXTRA_PRODUCT_ID, pr.id);
                        startActivity(i);
                    } else {
                        android.widget.Toast.makeText(this, getString(R.string.msg_product_not_found, code), android.widget.Toast.LENGTH_LONG).show();
                    }
                });
            }));
            dlg.show(getSupportFragmentManager(), "centered_scanner");
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
