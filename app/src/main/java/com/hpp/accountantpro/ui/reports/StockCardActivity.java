package com.hpp.accountantpro.ui.reports;

import android.graphics.Typeface;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.util.Pair;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.data.entities.StockMovement;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.ui.common.ListPickerBottomSheet;
import com.hpp.accountantpro.utils.UnitConversionHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * P3-5: stock card - item movements with a running balance over a date range.
 * Direction follows the app language; every label comes from resources.
 */
public class StockCardActivity extends BasicActivity {

    private AppDatabase db;
    private LinearLayout containerRows;
    private TextView tvProduct;
    private TextView tvPeriod;
    private TextView tvSummary;
    private TextView tvFrom;
    private TextView tvTo;

    private final List<Product> products = new ArrayList<>();
    private String productId;
    private long fromDate;
    private long toDate;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_stock_card);

        View root = findViewById(R.id.scRoot);
        View topBar = findViewById(R.id.topBar);
        MaterialToolbar toolbar = topBar != null ? topBar.findViewById(R.id.toolbar) : null;
        if (root != null && topBar != null && toolbar != null) {
            initFloatingToolbar(root, topBar, toolbar,
                    getString(R.string.fr_report_sc_title), R.drawable.ic_back_arrow, null);
            root.setLayoutDirection(getResources().getConfiguration().getLayoutDirection());
        }

        db = AppDatabase.getDatabase(getApplicationContext());
        containerRows = findViewById(R.id.scContainerRows);
        tvProduct = findViewById(R.id.tvScProduct);
        tvPeriod = findViewById(R.id.tvScPeriod);
        tvSummary = findViewById(R.id.tvScSummary);
        tvFrom = findViewById(R.id.tvScFrom);
        tvTo = findViewById(R.id.tvScTo);

        findViewById(R.id.btnScPickProduct).setOnClickListener(v -> pickProduct());
        tvFrom.setOnClickListener(v -> pickRange());
        tvTo.setOnClickListener(v -> pickRange());

        com.google.android.material.chip.ChipGroup chips = findViewById(R.id.chipGroupStockCard);
        if (chips != null) {
            chips.setOnCheckedStateChangeListener((group, checkedIds) -> {
                if (checkedIds == null || checkedIds.isEmpty()) return;
                int id = checkedIds.get(0);
                if (id == R.id.chip_today) applyPeriod(Calendar.DAY_OF_MONTH);
                else if (id == R.id.chip_week) applyPeriod(Calendar.WEEK_OF_YEAR);
                else if (id == R.id.chip_year) applyPeriod(Calendar.YEAR);
                else applyPeriod(Calendar.MONTH);
            });
        }

        applyPeriod(Calendar.MONTH);
        loadProducts();
    }

    private void applyPeriod(int field) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 23);
        cal.set(Calendar.MINUTE, 59);
        cal.set(Calendar.SECOND, 59);
        cal.set(Calendar.MILLISECOND, 999);
        toDate = cal.getTimeInMillis();
        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (field == Calendar.DAY_OF_MONTH) {
            fromDate = cal.getTimeInMillis();
        } else if (field == Calendar.WEEK_OF_YEAR) {
            int firstDay = cal.getFirstDayOfWeek();
            int guard = 0;
            while (cal.get(Calendar.DAY_OF_WEEK) != firstDay && guard < 7) {
                cal.add(Calendar.DAY_OF_YEAR, -1);
                guard++;
            }
            fromDate = cal.getTimeInMillis();
        } else if (field == Calendar.YEAR) {
            cal.set(Calendar.DAY_OF_YEAR, 1);
            fromDate = cal.getTimeInMillis();
        } else {
            cal.set(Calendar.DAY_OF_MONTH, 1);
            fromDate = cal.getTimeInMillis();
        }
        updatePeriodText();
        if (productId != null) refresh();
    }

    private void loadProducts() {
        new Thread(() -> {
            List<Product> list = db.productDao().getAllProductsSync();
            runOnUiThread(() -> {
                products.clear();
                if (list != null) products.addAll(list);
                if (products.isEmpty()) {
                    tvSummary.setText(R.string.sc_no_items);
                    return;
                }
                if (productId == null) {
                    Product p = products.get(0);
                    productId = p.id;
                    tvProduct.setText(p.name != null ? p.name : "");
                    refresh();
                }
            });
        }).start();
    }

    private void pickProduct() {
        if (products.isEmpty()) {
            Toast.makeText(this, R.string.sc_no_items, Toast.LENGTH_SHORT).show();
            return;
        }
        final String[] names = new String[products.size()];
        for (int i = 0; i < products.size(); i++) {
            Product p = products.get(i);
            names[i] = p.name != null ? p.name : "";
        }
        ListPickerBottomSheet sheet =
                ListPickerBottomSheet.newInstance(getString(R.string.sc_pick_item), names);
        sheet.setOnPickListener((index, label) -> {
            if (index < 0 || index >= products.size()) return;
            productId = products.get(index).id;
            tvProduct.setText(label);
            refresh();
        });
        sheet.show(getSupportFragmentManager(), "SC_PICK_ITEM");
    }

    private void pickRange() {
        MaterialDatePicker<Pair<Long, Long>> picker = MaterialDatePicker.Builder.dateRangePicker()
                .setTitleText(R.string.title_select_report_period)
                .setSelection(new Pair<>(fromDate, toDate))
                .build();
        picker.addOnPositiveButtonClickListener(sel -> {
            if (sel != null && sel.first != null && sel.second != null) {
                java.util.Calendar utc1 = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
                utc1.setTimeInMillis(sel.first);
                java.util.Calendar loc1 = java.util.Calendar.getInstance();
                loc1.set(utc1.get(java.util.Calendar.YEAR), utc1.get(java.util.Calendar.MONTH), utc1.get(java.util.Calendar.DAY_OF_MONTH), 0, 0, 0);
                loc1.set(java.util.Calendar.MILLISECOND, 0);
                fromDate = loc1.getTimeInMillis();
                java.util.Calendar utc2 = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
                utc2.setTimeInMillis(sel.second);
                java.util.Calendar loc2 = java.util.Calendar.getInstance();
                loc2.set(utc2.get(java.util.Calendar.YEAR), utc2.get(java.util.Calendar.MONTH), utc2.get(java.util.Calendar.DAY_OF_MONTH), 23, 59, 59);
                loc2.set(java.util.Calendar.MILLISECOND, 999);
                toDate = loc2.getTimeInMillis();
                updatePeriodText();
                refresh();
            }
        });
        picker.show(getSupportFragmentManager(), "SC_DATE_PICKER");
    }

    private void updatePeriodText() {
        String f = formatDate(fromDate);
        String t = formatDate(toDate);
        tvFrom.setText(f);
        tvTo.setText(t);
        tvPeriod.setText(getString(R.string.sc_period, f, t));
    }

    private void refresh() {
        final String pid = productId;
        final long from = fromDate;
        final long to = toDate;
        if (pid == null) return;
        new Thread(() -> {
            List<StockMovement> moves = db.stockMovementDao().getMovementsByProductInRangeSync(pid, from, to);
            double opening = db.stockMovementDao().getNetQtyBeforeSync(pid, from);
            runOnUiThread(() -> render(moves, opening));
        }).start();
    }

    private void render(List<StockMovement> moves, double opening) {
        containerRows.removeAllViews();
        double running = opening;
        double totalIn = 0;
        double totalOut = 0;

        containerRows.addView(buildLine(getString(R.string.sc_opening),
                getString(R.string.sc_row_flow, UnitConversionHelper.formatQty(0.0),
                        UnitConversionHelper.formatQty(0.0),
                        UnitConversionHelper.formatQty(opening)), true));

        if (moves != null) {
            for (StockMovement mv : moves) {
                totalIn += mv.quantityIn;
                totalOut += mv.quantityOut;
                running += mv.quantityIn - mv.quantityOut;
                String head = formatDate(mv.movementDate) + "  " + movementLabel(mv.movementType);
                if (mv.notes != null && !mv.notes.trim().isEmpty()) {
                    head = head + "  " + mv.notes.trim();
                }
                containerRows.addView(buildLine(head, getString(R.string.sc_row_flow,
                        UnitConversionHelper.formatQty(mv.quantityIn),
                        UnitConversionHelper.formatQty(mv.quantityOut),
                        UnitConversionHelper.formatQty(running)), false));
            }
        }

        if (moves == null || moves.isEmpty()) {
            tvSummary.setText(R.string.sc_no_movements);
        } else {
            tvSummary.setText(getString(R.string.sc_summary,
                    UnitConversionHelper.formatQty(totalIn),
                    UnitConversionHelper.formatQty(totalOut),
                    UnitConversionHelper.formatQty(running)));
        }
    }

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

    /** title + one detail line (the detail is already localized by the caller). */
    private View buildLine(String title, String detail, boolean bold) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPaddingRelative(0, dp(8), 0, dp(8));

        TextView t1 = new TextView(this);
        t1.setText(title);
        t1.setTextSize(13);
        if (bold) t1.setTypeface(t1.getTypeface(), Typeface.BOLD);
        box.addView(t1);

        TextView t2 = new TextView(this);
        t2.setText(detail);
        t2.setTextSize(12);
        box.addView(t2);
        return box;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }

    private String formatDate(long ts) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(ts));
    }
}
