package com.hpp.accountantpro.ui.sales;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.data.models.ProductWithStock;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.PosGuardHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.UIHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * شيت اختيار الأصناف لنقطة البيع والمشتريات (Sheet-First — Android 17 M3 Expressive).
 * يدعم التبديل الفوري بين الشبكة السريعة (Quick Grid — نقرة واحدة لإضافة +1) والقائمة،
 * مع تطبيق قيود InvoiceSettings (منع البيع بأقل من التكلفة والمخزون السالب).
 */
public class ProductPickerBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private static final String ARG_IS_PURCHASE = "arg_is_purchase";
    private static final String ARG_START_GRID = "arg_start_grid";

    private SalesViewModel viewModel;
    private PrefsManager prefs;
    private boolean isPurchase = false;
    private boolean isGridMode = false;

    private ProductWithStock editingItem = null;

    private MaterialButton btnToggleLayout, btnConfirmAdd;
    private MaterialCardView cardCustomQtyEditor;
    private TextView tvEditingProductName, tvPickerEmpty;
    private TextInputEditText etPickerSearch, etPickerQty, etPickerPrice;
    private TextInputLayout tilPickerPrice;
    private RecyclerView rvPickerProducts;
    private PickerAdapter adapter;

    public static ProductPickerBottomSheet newInstance(boolean isPurchase, boolean startInGridMode) {
        ProductPickerBottomSheet sheet = new ProductPickerBottomSheet();
        Bundle args = new Bundle();
        args.putBoolean(ARG_IS_PURCHASE, isPurchase);
        args.putBoolean(ARG_START_GRID, startInGridMode);
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_product_picker;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        viewModel = new ViewModelProvider(requireActivity()).get(SalesViewModel.class);
        prefs = PrefsManager.getInstance(requireContext());

        if (getArguments() != null) {
            isPurchase = getArguments().getBoolean(ARG_IS_PURCHASE, false);
            isGridMode = getArguments().getBoolean(ARG_START_GRID, false);
        }

        btnToggleLayout = view.findViewById(R.id.btnTogglePickerLayout);
        btnConfirmAdd = view.findViewById(R.id.btnConfirmAddProduct);
        cardCustomQtyEditor = view.findViewById(R.id.cardCustomQtyEditor);
        tvEditingProductName = view.findViewById(R.id.tvEditingProductName);
        tvPickerEmpty = view.findViewById(R.id.tvPickerEmpty);
        etPickerSearch = view.findViewById(R.id.etPickerSearch);
        etPickerQty = view.findViewById(R.id.etPickerQty);
        etPickerPrice = view.findViewById(R.id.etPickerPrice);
        tilPickerPrice = view.findViewById(R.id.tilPickerPrice);
        rvPickerProducts = view.findViewById(R.id.rvPickerProducts);
        ImageButton btnClose = view.findViewById(R.id.btnClosePicker);

        btnClose.setOnClickListener(v -> dismiss());

        if (isPurchase) {
            tilPickerPrice.setHint(getString(R.string.purchase_unit_cost));
        } else {
            tilPickerPrice.setHint(getString(R.string.sell_price));
            etPickerPrice.setEnabled(viewModel.canChangePrice());
        }

        adapter = new PickerAdapter();
        applyLayoutMode();
        rvPickerProducts.setAdapter(adapter);

        btnToggleLayout.setOnClickListener(v -> {
            isGridMode = !isGridMode;
            applyLayoutMode();
        });

        etPickerSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                adapter.filter(s != null ? s.toString() : "");
                updateEmptyState();
            }
        });

        btnConfirmAdd.setOnClickListener(v -> confirmCustomAdd());

        viewModel.searchProducts("").observe(getViewLifecycleOwner(), list -> {
            adapter.setItems(list != null ? list : new ArrayList<>());
            String q = etPickerSearch.getText() != null ? etPickerSearch.getText().toString() : "";
            if (!q.trim().isEmpty()) adapter.filter(q);
            updateEmptyState();
        });
    }

    private void applyLayoutMode() {
        if (isGridMode) {
            rvPickerProducts.setLayoutManager(new GridLayoutManager(requireContext(), 2));
            btnToggleLayout.setText(R.string.list_mode);
        } else {
            rvPickerProducts.setLayoutManager(new LinearLayoutManager(requireContext()));
            btnToggleLayout.setText(R.string.quick_grid_mode);
        }
        adapter.notifyDataSetChanged();
    }

    private void updateEmptyState() {
        boolean empty = adapter.getItemCount() == 0;
        tvPickerEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        rvPickerProducts.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private void handleQuickAdd(ProductWithStock item) {
        if (item == null || item.product == null) return;
        Product p = item.product;

        if (!isPurchase) {
            boolean allowNeg = prefs.getBoolean(PrefsManager.KEY_ALLOW_NEGATIVE_STOCK, false);
            if (!PosGuardHelper.isStockSufficient(allowNeg, p.type, 1.0, item.totalQuantity)) {
                Toast.makeText(requireContext(),
                        getString(R.string.err_insufficient_stock_balance, formatQty(item.totalQuantity)),
                        Toast.LENGTH_SHORT).show();
                return;
            }
            boolean preventBelowCost = prefs.getBoolean(PrefsManager.KEY_PREVENT_SELL_BELOW_COST, false);
            if (PosGuardHelper.isSellingBelowCostBlocked(preventBelowCost, p.sellPriceRetail, p.costPrice)) {
                Toast.makeText(requireContext(),
                        getString(R.string.err_sell_below_cost_fmt, UIHelper.formatCurrency(p.costPrice, prefs)),
                        Toast.LENGTH_LONG).show();
                return;
            }
        }
        viewModel.addProductToInvoice(p, 1.0);
    }

    private void openInlineEditor(ProductWithStock item) {
        if (item == null || item.product == null) return;
        editingItem = item;
        Product p = item.product;
        tvEditingProductName.setText(p.name);
        etPickerQty.setText("1");
        double defaultPrice = isPurchase
                ? (p.costPrice > 0 ? p.costPrice : p.sellPriceRetail)
                : p.sellPriceRetail;
        etPickerPrice.setText(String.format(Locale.US, "%.2f", defaultPrice));
        cardCustomQtyEditor.setVisibility(View.VISIBLE);
        etPickerQty.requestFocus();
        etPickerQty.selectAll();
    }

    private void confirmCustomAdd() {
        if (editingItem == null || editingItem.product == null) return;
        Product original = editingItem.product;

        double qty = parseDoubleSafe(etPickerQty.getText() != null ? etPickerQty.getText().toString() : "");
        if (qty <= 0) {
            etPickerQty.setError(getString(R.string.err_invalid_amount));
            return;
        }
        double enteredPrice = parseDoubleSafe(etPickerPrice.getText() != null ? etPickerPrice.getText().toString() : "");
        if (enteredPrice < 0) {
            etPickerPrice.setError(getString(R.string.err_invalid_amount));
            return;
        }

        if (!isPurchase) {
            boolean allowNeg = prefs.getBoolean(PrefsManager.KEY_ALLOW_NEGATIVE_STOCK, false);
            if (!PosGuardHelper.isStockSufficient(allowNeg, original.type, qty, editingItem.totalQuantity)) {
                Toast.makeText(requireContext(),
                        getString(R.string.err_insufficient_stock_balance, formatQty(editingItem.totalQuantity)),
                        Toast.LENGTH_SHORT).show();
                return;
            }
            double finalSellPrice = viewModel.canChangePrice() ? enteredPrice : original.sellPriceRetail;
            boolean preventBelowCost = prefs.getBoolean(PrefsManager.KEY_PREVENT_SELL_BELOW_COST, false);
            if (PosGuardHelper.isSellingBelowCostBlocked(preventBelowCost, finalSellPrice, original.costPrice)) {
                Toast.makeText(requireContext(),
                        getString(R.string.err_sell_below_cost_fmt, UIHelper.formatCurrency(original.costPrice, prefs)),
                        Toast.LENGTH_LONG).show();
                return;
            }
            if (viewModel.canChangePrice()) {
                original.sellPriceRetail = finalSellPrice;
            }
        } else {
            if (enteredPrice > 0) original.costPrice = enteredPrice;
        }

        viewModel.addProductToInvoice(original, qty);
        cardCustomQtyEditor.setVisibility(View.GONE);
        editingItem = null;
        if (!isGridMode) dismiss();
    }

    private double parseDoubleSafe(String raw) {
        if (raw == null || raw.trim().isEmpty()) return 0.0;
        try {
            return Double.parseDouble(raw.trim().replace(",", "."));
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private String formatQty(double q) {
        if (q == Math.floor(q)) return String.format(Locale.US, "%.0f", q);
        return String.format(Locale.US, "%.2f", q);
    }

    private class PickerAdapter extends RecyclerView.Adapter<PickerAdapter.VH> {
        private final List<ProductWithStock> full = new ArrayList<>();
        private final List<ProductWithStock> shown = new ArrayList<>();

        void setItems(List<ProductWithStock> list) {
            full.clear();
            full.addAll(list);
            shown.clear();
            shown.addAll(list);
            notifyDataSetChanged();
        }

        void filter(String query) {
            String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
            shown.clear();
            if (q.isEmpty()) {
                shown.addAll(full);
            } else {
                for (ProductWithStock it : full) {
                    if (it.product == null) continue;
                    String name = it.product.name != null ? it.product.name.toLowerCase(Locale.ROOT) : "";
                    String bc = it.product.barcode != null ? it.product.barcode.toLowerCase(Locale.ROOT) : "";
                    String pr = String.valueOf((int) it.product.sellPriceRetail);
                    if (name.contains(q) || bc.contains(q) || pr.contains(q)) {
                        shown.add(it);
                    }
                }
            }
            notifyDataSetChanged();
        }

        @NonNull @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_picker_product_card, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            ProductWithStock item = shown.get(position);
            Product p = item.product;
            boolean allowNeg = prefs.getBoolean(PrefsManager.KEY_ALLOW_NEGATIVE_STOCK, false);
            boolean outOfStock = !isPurchase && !PosGuardHelper.isStockSufficient(allowNeg, p.type, 1.0, item.totalQuantity);

            h.tvName.setText(p.name != null ? p.name : "");
            double priceToShow = isPurchase ? (p.costPrice > 0 ? p.costPrice : p.sellPriceRetail) : p.sellPriceRetail;
            h.tvPrice.setText(UIHelper.formatCurrency(priceToShow, prefs));
            h.tvStock.setText(getString(R.string.stock_badge_fmt, formatQty(item.totalQuantity)));

            if (outOfStock) {
                h.tvStock.setTextColor(ContextCompat.getColor(requireContext(), R.color.error_color));
                h.card.setAlpha(0.55f);
            } else {
                h.tvStock.setTextColor(ContextCompat.getColor(requireContext(), R.color.primary_color));
                h.card.setAlpha(1.0f);
            }

            h.card.setOnClickListener(v -> {
                if (isGridMode) {
                    handleQuickAdd(item);
                } else {
                    openInlineEditor(item);
                }
            });

            h.btnEdit.setOnClickListener(v -> openInlineEditor(item));
        }

        @Override public int getItemCount() { return shown.size(); }

        class VH extends RecyclerView.ViewHolder {
            MaterialCardView card;
            TextView tvName, tvPrice, tvStock;
            ImageButton btnEdit;
            VH(View v) {
                super(v);
                card = v.findViewById(R.id.cardPickerItem);
                tvName = v.findViewById(R.id.tvPickerItemName);
                tvPrice = v.findViewById(R.id.tvPickerItemPrice);
                tvStock = v.findViewById(R.id.tvPickerItemStock);
                btnEdit = v.findViewById(R.id.btnPickerItemEdit);
            }
        }
    }
}
