package com.hpp.accountantpro.ui.reports;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.core.graphics.Insets;
import androidx.core.util.Pair;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.ReportsDao;
import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.data.entities.StockMovement;
import com.hpp.accountantpro.data.entities.Store;
import com.hpp.accountantpro.data.models.ProductStoreFlow;
import com.hpp.accountantpro.data.models.ProductStoreNetQty;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.AppExecutors;
import com.hpp.accountantpro.utils.PdfReportManager;
import com.hpp.accountantpro.utils.PdfReportDesign;
import com.hpp.accountantpro.utils.UnitConversionHelper;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Executive rebuild of the stock card: defaults to ALL products (no auto first item),
 * store filter (all / specific), live search, progressive loading (first 10 then rest
 * in background), expandable per-product movement cards (journal-style) + per-product PDF.
 * Fixes duplicate opening row: the brought-forward row is emitted only when non-zero.
 */
public class StockCardActivity extends BasicActivity {

    private AppDatabase db;
    private RecyclerView rv;
    private ProductAdapter adapter;
    private LinearLayout llStoreChips;
    private TextView tvSubtitle, tvPeriod, tvFrom, tvTo, tvEmpty, tvLoadingMore;
    private TextView tvKpiItems, tvKpiIn, tvKpiOut, tvKpiNet;
    private ProgressBar pb;
    private EditText etSearch;
    private TextView chipToday, chipWeek, chipMonth, chipYear;

    private final List<Store> stores = new ArrayList<>();
    private final List<Product> allProducts = new ArrayList<>();
    private final List<Product> shown = new ArrayList<>();
    private final Set<String> expandedIds = new HashSet<>();
    private final Map<String, Double> netPS = new HashMap<>();
    private final Map<String, Double> netP = new HashMap<>();
    private final Map<String, double[]> flowPS = new HashMap<>();
    private final Map<String, double[]> flowP = new HashMap<>();
    private final AtomicInteger loadGen = new AtomicInteger(0);

    private int periodField = Calendar.MONTH;
    private long fromDate, toDate;
    @Nullable private String selectedStoreId = null;
    private String searchQuery = "";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        setContentView(R.layout.activity_stock_card);
        db = AppDatabase.getDatabase(getApplicationContext());

        View root = findViewById(R.id.scRoot);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            v.setPadding(bars.left, bars.top, bars.right, 0);
            return insets;
        });

        findViewById(R.id.btnScBack).setOnClickListener(v -> finish());
        tvSubtitle = findViewById(R.id.tvScSubtitle);
        tvPeriod = findViewById(R.id.tvScPeriod);
        tvFrom = findViewById(R.id.tvScFrom);
        tvTo = findViewById(R.id.tvScTo);
        tvEmpty = findViewById(R.id.tvScEmpty);
        tvLoadingMore = findViewById(R.id.tvScLoadingMore);
        tvKpiItems = findViewById(R.id.tvScKpiItems);
        tvKpiIn = findViewById(R.id.tvScKpiIn);
        tvKpiOut = findViewById(R.id.tvScKpiOut);
        tvKpiNet = findViewById(R.id.tvScKpiNet);
        pb = findViewById(R.id.pbScLoading);
        etSearch = findViewById(R.id.etScSearch);
        llStoreChips = findViewById(R.id.llScStoreChips);
        chipToday = findViewById(R.id.chip_today);
        chipWeek = findViewById(R.id.chip_week);
        chipMonth = findViewById(R.id.chip_month);
        chipYear = findViewById(R.id.chip_year);

        chipToday.setOnClickListener(v -> applyPeriod(Calendar.DAY_OF_MONTH));
        chipWeek.setOnClickListener(v -> applyPeriod(Calendar.WEEK_OF_YEAR));
        chipMonth.setOnClickListener(v -> applyPeriod(Calendar.MONTH));
        chipYear.setOnClickListener(v -> applyPeriod(Calendar.YEAR));
        View.OnClickListener rangeClick = v -> pickRange();
        tvFrom.setOnClickListener(rangeClick);
        tvTo.setOnClickListener(rangeClick);

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                applyFilter();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        adapter = new ProductAdapter();
        rv = findViewById(R.id.rvScProducts);
        rv.setLayoutManager(new LinearLayoutManager(this));
        rv.setAdapter(adapter);

        applyPeriod(Calendar.MONTH);
        loadInitial();
    }

    private void styleChip(TextView tv, boolean active) {
        tv.setBackgroundResource(active ? R.drawable.bg_exec_chip_active : R.drawable.bg_exec_chip_inactive);
        tv.setTextColor(ContextCompat.getColor(this, active ? R.color.exec_rep_on_primary : R.color.exec_rep_text_primary));
    }

    private void applyPeriod(int field) {
        periodField = field;
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 23); cal.set(Calendar.MINUTE, 59); cal.set(Calendar.SECOND, 59); cal.set(Calendar.MILLISECOND, 999);
        toDate = cal.getTimeInMillis();
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0); cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0);
        if (field == Calendar.DAY_OF_MONTH) fromDate = cal.getTimeInMillis();
        else if (field == Calendar.WEEK_OF_YEAR) {
            int first = cal.getFirstDayOfWeek(); int guard = 0;
            while (cal.get(Calendar.DAY_OF_WEEK) != first && guard < 7) { cal.add(Calendar.DAY_OF_YEAR, -1); guard++; }
            fromDate = cal.getTimeInMillis();
        } else if (field == Calendar.YEAR) { cal.set(Calendar.DAY_OF_YEAR, 1); fromDate = cal.getTimeInMillis(); }
        else { cal.set(Calendar.DAY_OF_MONTH, 1); fromDate = cal.getTimeInMillis(); }
        styleChip(chipToday, field == Calendar.DAY_OF_MONTH);
        styleChip(chipWeek, field == Calendar.WEEK_OF_YEAR);
        styleChip(chipMonth, field == Calendar.MONTH);
        styleChip(chipYear, field == Calendar.YEAR);
        updatePeriodText();
        expandedIds.clear();
        reloadAggregates();
    }

    private void pickRange() {
        MaterialDatePicker<Pair<Long, Long>> picker = MaterialDatePicker.Builder.dateRangePicker()
                .setTitleText(R.string.title_select_report_period)
                .setSelection(new Pair<>(fromDate, toDate)).build();
        picker.addOnPositiveButtonClickListener(sel -> {
            if (sel == null || sel.first == null || sel.second == null) return;
            fromDate = utcToLocal(sel.first, false);
            toDate = utcToLocal(sel.second, true);
            updatePeriodText();
            expandedIds.clear();
            reloadAggregates();
        });
        picker.show(getSupportFragmentManager(), "SC_DATE_PICKER");
    }

    private long utcToLocal(long utc, boolean endOfDay) {
        Calendar u = Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")); u.setTimeInMillis(utc);
        Calendar l = Calendar.getInstance();
        l.set(u.get(Calendar.YEAR), u.get(Calendar.MONTH), u.get(Calendar.DAY_OF_MONTH),
                endOfDay ? 23 : 0, endOfDay ? 59 : 0, endOfDay ? 59 : 0);
        l.set(Calendar.MILLISECOND, endOfDay ? 999 : 0);
        return l.getTimeInMillis();
    }

    private void updatePeriodText() {
        String f = fmtDate(fromDate), t = fmtDate(toDate);
        tvFrom.setText(f); tvTo.setText(t);
        tvPeriod.setText(getString(R.string.sc_period, f, t));
    }

    private void loadInitial() {
        final int token = loadGen.incrementAndGet();
        pb.setVisibility(View.VISIBLE);
        tvLoadingMore.setVisibility(View.VISIBLE);
        AppExecutors.get().io().execute(() -> {
            List<Store> st = db.storeDao().getAllStoresSync();
            List<Product> page1 = db.productDao().getProductsPageSync(10, 0);
            runOnUiThread(() -> {
                if (token != loadGen.get() || isFinishing()) return;
                stores.clear(); if (st != null) stores.addAll(st);
                buildStoreChips();
                allProducts.clear(); if (page1 != null) allProducts.addAll(page1);
                applyFilter();
            });
            reloadAggregatesSync(token);
            List<Product> full = db.productDao().getAllProductsSync();
            runOnUiThread(() -> {
                if (token != loadGen.get() || isFinishing()) return;
                allProducts.clear(); if (full != null) allProducts.addAll(full);
                pb.setVisibility(View.GONE);
                tvLoadingMore.setVisibility(View.GONE);
                applyFilter();
            });
        });
    }

    private void reloadAggregates() {
        final int token = loadGen.incrementAndGet();
        AppExecutors.get().io().execute(() -> reloadAggregatesSync(token));
    }

    private void reloadAggregatesSync(int token) {
        List<ProductStoreNetQty> nets = db.stockMovementDao().getNetQtyByProductStoreSync(toDate);
        List<ProductStoreFlow> flows = db.stockMovementDao().getFlowByProductStoreSync(fromDate, toDate);
        runOnUiThread(() -> {
            if (token != loadGen.get() || isFinishing()) return;
            netPS.clear(); netP.clear(); flowPS.clear(); flowP.clear();
            if (nets != null) for (ProductStoreNetQty n : nets) {
                netPS.put(n.productId + "|" + n.storeId, n.netQty);
                Double cur = netP.get(n.productId); netP.put(n.productId, (cur == null ? 0 : cur) + n.netQty);
            }
            if (flows != null) for (ProductStoreFlow f : flows) {
                flowPS.put(f.productId + "|" + f.storeId, new double[]{f.totalIn, f.totalOut});
                double[] cur = flowP.get(f.productId);
                if (cur == null) flowP.put(f.productId, new double[]{f.totalIn, f.totalOut});
                else { cur[0] += f.totalIn; cur[1] += f.totalOut; }
            }
            pb.setVisibility(View.GONE);
            applyFilter();
        });
    }

    private void buildStoreChips() {
        llStoreChips.removeAllViews();
        addStoreChip(null, getString(R.string.sc_filter_all_stores));
        for (Store s : stores) addStoreChip(s.id, s.name != null ? s.name : "-");
    }

    private void addStoreChip(@Nullable String id, String label) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(12f);
        int pH = dp(14), pV = dp(8);
        tv.setPadding(pH, pV, pH, pV);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.setMarginEnd(dp(8));
        tv.setLayoutParams(lp);
        boolean active = (id == null && selectedStoreId == null) || (id != null && id.equals(selectedStoreId));
        tv.setBackgroundResource(active ? R.drawable.bg_exec_chip_active : R.drawable.bg_exec_chip_inactive);
        tv.setTextColor(ContextCompat.getColor(this, active ? R.color.exec_rep_on_primary : R.color.exec_rep_text_primary));
        tv.setOnClickListener(v -> {
            selectedStoreId = id;
            expandedIds.clear();
            buildStoreChips();
            applyFilter();
        });
        llStoreChips.addView(tv);
    }

    private boolean belongsToStore(Product pr) {
        if (selectedStoreId == null) return true;
        String key = pr.id + "|" + selectedStoreId;
        if (netPS.containsKey(key) || flowPS.containsKey(key)) return true;
        return selectedStoreId.equals(pr.defaultStoreId);
    }

    private void applyFilter() {
        shown.clear();
        for (Product pr : allProducts) {
            if (pr == null) continue;
            if (!belongsToStore(pr)) continue;
            if (!searchQuery.isEmpty()) {
                String nm = pr.name != null ? pr.name.toLowerCase(Locale.ROOT) : "";
                String bc = pr.barcode != null ? pr.barcode.toLowerCase(Locale.ROOT) : "";
                if (!nm.contains(searchQuery) && !bc.contains(searchQuery)) continue;
            }
            shown.add(pr);
        }
        adapter.notifyDataSetChanged();
        tvEmpty.setVisibility(shown.isEmpty() ? View.VISIBLE : View.GONE);
        updateKpis();
        updateSubtitle();
    }

    private double netFor(String pid) {
        if (selectedStoreId == null) { Double d = netP.get(pid); return d == null ? 0 : d; }
        Double d = netPS.get(pid + "|" + selectedStoreId); return d == null ? 0 : d;
    }

    private double[] flowFor(String pid) {
        if (selectedStoreId == null) { double[] d = flowP.get(pid); return d == null ? new double[]{0, 0} : d; }
        double[] d = flowPS.get(pid + "|" + selectedStoreId); return d == null ? new double[]{0, 0} : d;
    }

    private void updateKpis() {
        double in = 0, out = 0, net = 0;
        for (Product pr : shown) { double[] f = flowFor(pr.id); in += f[0]; out += f[1]; net += netFor(pr.id); }
        tvKpiItems.setText(String.valueOf(shown.size()));
        tvKpiIn.setText(UnitConversionHelper.formatQty(in));
        tvKpiOut.setText(UnitConversionHelper.formatQty(out));
        tvKpiNet.setText(UnitConversionHelper.formatQty(net));
    }

    private void updateSubtitle() {
        String storeName = getString(R.string.sc_filter_all_stores);
        if (selectedStoreId != null) for (Store s : stores) if (s.id.equals(selectedStoreId)) storeName = s.name;
        tvSubtitle.setText(getString(R.string.sc_subtitle_fmt, fmtDate(toDate), shown.size(), storeName));
    }

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    private String fmtDate(long ts) { return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(ts)); }

    private String movementLabel(String type) {
        String t = type == null ? "" : type;
        if ("OPENING".equals(t)) return getString(R.string.stock_move_opening);
        if ("SALE".equals(t)) return getString(R.string.sc_move_sale);
        if ("PURCHASE".equals(t)) return getString(R.string.sc_move_purchase);
        if ("SALES_RETURN".equals(t)) return getString(R.string.sc_move_sales_return);
        if ("PURCHASE_RETURN".equals(t)) return getString(R.string.sc_move_purchase_return);
        if ("ADJUSTMENT_IN".equals(t)) return getString(R.string.sc_move_adjust_in);
        if ("ADJUSTMENT_OUT".equals(t)) return getString(R.string.sc_move_adjust_out);
        if ("TRANSFER_IN".equals(t)) return getString(R.string.sc_move_transfer_in);
        if ("TRANSFER_OUT".equals(t)) return getString(R.string.sc_move_transfer_out);
        return getString(R.string.sc_move_other);
    }

    private class ProductAdapter extends RecyclerView.Adapter<ProductAdapter.VH> {
        @NonNull @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int vt) {
            return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_stock_card_product, parent, false));
        }
        @Override public void onBindViewHolder(@NonNull VH h, int pos) {
            Product pr = shown.get(pos);
            h.name.setText(pr.name != null ? pr.name : "");
            String meta = pr.unitName != null ? pr.unitName : "";
            if (pr.barcode != null && !pr.barcode.trim().isEmpty()) meta += (meta.isEmpty() ? "" : " | ") + pr.barcode;
            h.meta.setText(meta);
            h.qty.setText(getString(R.string.sc_current_qty_fmt, UnitConversionHelper.formatQty(netFor(pr.id)), pr.unitName != null ? pr.unitName : ""));
            boolean exp = expandedIds.contains(pr.id);
            h.chevron.setRotation(exp ? 90f : 0f);
            h.header.setBackgroundResource(exp ? R.drawable.bg_exec_group_header : R.drawable.bg_exec_group_header_closed);
            h.body.setVisibility(exp ? View.VISIBLE : View.GONE);
            h.header.setOnClickListener(v -> {
                boolean now = !expandedIds.contains(pr.id);
                if (now) expandedIds.add(pr.id); else expandedIds.remove(pr.id);
                notifyItemChanged(h.getAdapterPosition());
                if (now) loadBody(h, pr);
            });
            if (exp) loadBody(h, pr);
        }
        @Override public int getItemCount() { return shown.size(); }
        class VH extends RecyclerView.ViewHolder {
            LinearLayout header, body, rows; TextView name, meta, qty, totals, bodyEmpty; ImageView chevron; MaterialButton pdf;
            VH(View v) {
                super(v);
                header = v.findViewById(R.id.llScProductHeader);
                body = v.findViewById(R.id.llScProductBody);
                rows = v.findViewById(R.id.llScMovementRows);
                name = v.findViewById(R.id.tvScProductName);
                meta = v.findViewById(R.id.tvScProductMeta);
                qty = v.findViewById(R.id.tvScProductQty);
                totals = v.findViewById(R.id.tvScProductTotals);
                bodyEmpty = v.findViewById(R.id.tvScBodyEmpty);
                chevron = v.findViewById(R.id.ivScProductChevron);
                pdf = v.findViewById(R.id.btnScProductPdf);
            }
        }
    }

    private void loadBody(ProductAdapter.VH h, Product pr) {
        final String pid = pr.id; final String sid = selectedStoreId; final long from = fromDate, to = toDate;
        AppExecutors.get().io().execute(() -> {
            List<StockMovement> moves = (sid == null)
                    ? db.stockMovementDao().getMovementsByProductInRangeAscSync(pid, from, to)
                    : db.stockMovementDao().getMovementsByProductStoreInRangeSync(pid, sid, from, to);
            double opening = (sid == null)
                    ? db.stockMovementDao().getNetQtyBeforeSync(pid, from)
                    : db.stockMovementDao().getNetQtyBeforeByStoreSync(pid, sid, from);
            runOnUiThread(() -> {
                if (isFinishing()) return;
                h.rows.removeAllViews();
                double running = opening, tIn = 0, tOut = 0;
                boolean any = false;
                if (Math.abs(opening) > 0.0005) {
                    h.rows.addView(movementRow(getString(R.string.sc_opening_bf), "", 0, 0, running));
                    any = true;
                }
                if (moves != null) for (StockMovement mv : moves) {
                    tIn += mv.quantityIn; tOut += mv.quantityOut;
                    running += mv.quantityIn - mv.quantityOut;
                    String lbl = movementLabel(mv.movementType);
                    String sub = "";
                    if (mv.notes != null && !mv.notes.trim().isEmpty() && !mv.notes.trim().equals(lbl)) sub = mv.notes.trim();
                    h.rows.addView(movementRow(lbl, sub, mv.quantityIn, mv.quantityOut, running));
                    any = true;
                }
                h.bodyEmpty.setVisibility(any ? View.GONE : View.VISIBLE);
                h.totals.setText(getString(R.string.sc_product_total_fmt,
                        UnitConversionHelper.formatQty(tIn), UnitConversionHelper.formatQty(tOut), UnitConversionHelper.formatQty(running)));
                final List<StockMovement> fm = moves; final double fo = opening;
                h.pdf.setOnClickListener(v -> exportPdf(pr, fm, fo));
            });
        });
    }

    private View movementRow(String label, String sub, double in, double out, double bal) {
        View v = LayoutInflater.from(this).inflate(R.layout.item_stock_card_movement, null, false);
        ((TextView) v.findViewById(R.id.tvScMvLabel)).setText(label);
        TextView subTv = v.findViewById(R.id.tvScMvSub);
        if (sub != null && !sub.trim().isEmpty()) { subTv.setText(sub.trim()); subTv.setVisibility(View.VISIBLE); }
        else subTv.setVisibility(View.GONE);
        ((TextView) v.findViewById(R.id.tvScMvIn)).setText(in > 0.0005 ? UnitConversionHelper.formatQty(in) : "-");
        ((TextView) v.findViewById(R.id.tvScMvOut)).setText(out > 0.0005 ? UnitConversionHelper.formatQty(out) : "-");
        ((TextView) v.findViewById(R.id.tvScMvBal)).setText(UnitConversionHelper.formatQty(bal));
        return v;
    }

    private void exportPdf(Product pr, List<StockMovement> moves, double opening) {
        AppExecutors.get().io().execute(() -> {
            PdfReportManager.PaperSize ps = "A5".equalsIgnoreCase(com.hpp.accountantpro.utils.PrefsManager.getInstance(getApplicationContext()).getPdfPaperSize()) ? PdfReportManager.PaperSize.A5 : PdfReportManager.PaperSize.A4;
            List<ReportsDao.ReportRow> rows = new ArrayList<>();
            double running = opening, tIn = 0, tOut = 0;
            if (Math.abs(opening) > 0.0005) {
                ReportsDao.ReportRow r = new ReportsDao.ReportRow();
                r.name = getString(R.string.sc_opening_bf) + " | " + getString(R.string.sc_col_balance) + ": " + UnitConversionHelper.formatQty(running);
                r.count = 0; r.total = 0; rows.add(r);
            }
            if (moves != null) for (StockMovement mv : moves) {
                tIn += mv.quantityIn; tOut += mv.quantityOut; running += mv.quantityIn - mv.quantityOut;
                ReportsDao.ReportRow r = new ReportsDao.ReportRow();
                String lbl = movementLabel(mv.movementType);
                if (mv.notes != null && !mv.notes.trim().isEmpty()) lbl += " - " + mv.notes.trim();
                r.name = fmtDate(mv.movementDate) + " | " + lbl + " | " + getString(R.string.sc_col_balance) + ": " + UnitConversionHelper.formatQty(running);
                r.count = mv.quantityIn; r.total = mv.quantityOut; rows.add(r);
            }
            ReportsDao.ReportRow tot = new ReportsDao.ReportRow();
            tot.name = getString(R.string.exec_rep_total_line); tot.count = tIn; tot.total = tOut; rows.add(tot);
            String[] headers = { getString(R.string.sc_pdf_col_desc), getString(R.string.sc_col_in), getString(R.string.sc_col_out) };
            String title = (pr.name != null ? pr.name : "") + " - " + getString(R.string.fr_report_sc_title);
            File pdf = PdfReportManager.isNewDesignEnabled(getApplicationContext())
                    ? PdfReportDesign.renderStockCard(getApplicationContext(), pr.name, pr.unitName, moves, opening, fromDate, toDate, ps)
                    : new PdfReportManager(getApplicationContext()).createReportPdfFile(title, headers, rows, ps);
            runOnUiThread(() -> {
                if (pdf == null || !pdf.exists()) { Toast.makeText(this, R.string.exec_rep_export_failed, Toast.LENGTH_SHORT).show(); return; }
                try {
                    Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", pdf);
                    Intent i = new Intent(Intent.ACTION_VIEW);
                    i.setDataAndType(uri, "application/pdf");
                    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    startActivity(Intent.createChooser(i, getString(R.string.title_open_report)));
                } catch (Exception e) {
                    Toast.makeText(this, getString(R.string.exec_rep_export_failed, e.getMessage()), Toast.LENGTH_LONG).show();
                }
            });
        });
    }
}
