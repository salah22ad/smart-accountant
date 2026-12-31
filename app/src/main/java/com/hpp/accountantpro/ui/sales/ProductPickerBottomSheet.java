package com.hpp.accountantpro.ui.sales;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Product;
import com.hpp.accountantpro.data.entities.ProductUnit;
import com.hpp.accountantpro.data.models.ProductWithStock;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.PosGuardHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.UIHelper;
import com.hpp.accountantpro.utils.UnitConversionHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * شيت اختيار الأصناف لنقطة البيع والمشتريات (Sheet-First — Android 17 M3 Expressive).
 * يدعم وحدات التعبئة المتعددة (حبة / شدة / كرتون)، العرض الذكي للمخزون،
 * الشبكة السريعة (Quick Grid)، وضوابط التكلفة والمخزون السالب.
 */
public class ProductPickerBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private static final String ARG_IS_PURCHASE = "arg_is_purchase";
    private static final String ARG_START_GRID = "arg_start_grid";

    private SalesViewModel viewModel;
    private PrefsManager prefs;
    private boolean isPurchase = false;
    private boolean isGridMode = false;

    private ProductWithStock editingItem = null;
    private Map<String, List<ProductUnit>> unitsMap = new HashMap<>();
    private final List<ProductUnit> activeEditorUnits = new ArrayList<>(); // index 0 = null (base), 1..N = ProductUnit
    private ProductUnit selectedEditorUnit = null;

    private MaterialButton btnToggleLayout, btnConfirmAdd;
    private MaterialCardView cardCustomQtyEditor;
    private TextView tvEditingProductName, tvPickerEmpty;
    private TextInputEditText etPickerSearch, etPickerQty, etPickerPrice;
    private TextInputLayout tilPickerPrice, tilPickerUnit;
    private TextView tvPickerPriceSource;
    private AutoCompleteTextView actPickerUnit;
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
        lotEdit=view.findViewById(R.id.lotEdit);
        lotEdit.setOnClickListener(v->LotSheet.edit(requireContext(),lotCode,lotExpiry,(code,expiry)->{
            lotCode=code;
            lotExpiry=expiry;
            lotEdit.setText(code==null?getString(R.string.lot_edit):code+" · "+expiry);
        }));
        btnConfirmAdd = view.findViewById(R.id.btnConfirmAddProduct);
        cardCustomQtyEditor = view.findViewById(R.id.cardCustomQtyEditor);
        tvPickerPriceSource = new TextView(requireContext());
        tvPickerPriceSource.setTextSize(12);
        tvPickerPriceSource.setTextColor(ContextCompat.getColor(requireContext(), R.color.exec_rep_text_secondary));
        tvPickerPriceSource.setVisibility(View.GONE);
        int srcPad = Math.round(8 * getResources().getDisplayMetrics().density);
        tvPickerPriceSource.setPadding(srcPad, srcPad, srcPad, 0);
        android.view.ViewGroup srcParent = cardCustomQtyEditor.getChildAt(0) instanceof android.view.ViewGroup
                ? (android.view.ViewGroup) cardCustomQtyEditor.getChildAt(0) : cardCustomQtyEditor;
        android.view.ViewGroup.LayoutParams srcLp = srcParent instanceof android.widget.LinearLayout
                ? new android.widget.LinearLayout.LayoutParams(-1, -2)
                : new android.widget.FrameLayout.LayoutParams(-1, -2);
        srcParent.addView(tvPickerPriceSource, srcLp);
        tvEditingProductName = view.findViewById(R.id.tvEditingProductName);
        tvPickerEmpty = view.findViewById(R.id.tvPickerEmpty);
        etPickerSearch = view.findViewById(R.id.etPickerSearch);
        etPickerQty = view.findViewById(R.id.etPickerQty);
        etPickerPrice = view.findViewById(R.id.etPickerPrice);
        tilPickerPrice = view.findViewById(R.id.tilPickerPrice);
        tilPickerUnit = view.findViewById(R.id.tilPickerUnit);
        actPickerUnit = view.findViewById(R.id.actPickerUnit);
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

        viewModel.loadAllProductUnitsMapAsync(map -> {
            if (!isAdded() || getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                unitsMap = map != null ? map : new HashMap<>();
                adapter.notifyDataSetChanged();
            });
        });

        viewModel.searchProducts("").observe(getViewLifecycleOwner(), list -> {
            adapter.setItems(list != null ? list : new ArrayList<>());
            String q = etPickerSearch.getText() != null ? etPickerSearch.getText().toString() : "";
            if (!q.trim().isEmpty()) adapter.filter(q);
            updateEmptyState();
        });
    }

    private void applyLayoutMode() {
        if (isGridMode) {
            rvPickerProducts.setLayoutManager(com.hpp.accountantpro.ui.base.WindowGrid.manager(rvPickerProducts, 155, 5));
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

    private double resolveUnitDefaultPrice(Product p, @Nullable ProductUnit u) {
        if (u == null) {
            return isPurchase ? (p.costPrice > 0.0 ? p.costPrice : p.sellPriceRetail) : p.sellPriceRetail;
        }
        if (isPurchase) {
            return u.costPrice > 0.0 ? u.costPrice
                    : (p.costPrice > 0.0 ? Math.round(p.costPrice * u.conversionFactor * 100.0) / 100.0 : u.sellPriceRetail);
        }
        return u.sellPriceRetail > 0.0 ? u.sellPriceRetail
                : UnitConversionHelper.suggestUnitPrice(p.sellPriceRetail, u.conversionFactor);
    }

    private void handleQuickAdd(ProductWithStock item) {
        if (item == null || item.product == null) return;
        Product p = item.product;

        if (!isPurchase) {
            boolean allowNeg = prefs.getBoolean(PrefsManager.KEY_ALLOW_NEGATIVE_STOCK, false);
            if (!PosGuardHelper.isStockSufficient(allowNeg, p.type, 1.0, item.totalQuantity)) {
                Toast.makeText(requireContext(),
                        getString(R.string.err_insufficient_stock_balance, UnitConversionHelper.formatQty(item.totalQuantity)),
                        Toast.LENGTH_SHORT).show();
                return;
            }

        }
        // في المشتريات يختار SalesViewModel وحدة الشراء الافتراضية تلقائياً، وفي المبيعات يضيف الوحدة الأساسية
        if(isPurchase) LotSheet.quick(requireContext(),viewModel,p);
        else viewModel.addProductToInvoice(p, 1.0);
    }

    private void openInlineEditor(ProductWithStock item) {
        if (item == null || item.product == null) return;
        editingItem = item;
        Product p = item.product;
        lotCode=null;
        lotExpiry=null;
        lotEdit.setText(R.string.lot_edit);
        lotEdit.setVisibility(isPurchase && prefs.getBoolean(PrefsManager.PURCHASE_EXPIRY,true) && !"SERVICE".equals(p.type)?View.VISIBLE:View.GONE);
        tvEditingProductName.setText(p.name);
        etPickerQty.setText("1");

        List<ProductUnit> extras = unitsMap.get(p.id);
        activeEditorUnits.clear();
        activeEditorUnits.add(null); // index 0 = base unit
        selectedEditorUnit = null;

        if (extras != null && !extras.isEmpty() && tilPickerUnit != null && actPickerUnit != null) {
            String baseLabel = (p.unitName != null && !p.unitName.trim().isEmpty())
                    ? p.unitName.trim() : getString(R.string.piece);
            List<String> labels = new ArrayList<>();
            labels.add(baseLabel);
            int defaultIdx = 0;
            for (int i = 0; i < extras.size(); i++) {
                ProductUnit pu = extras.get(i);
                activeEditorUnits.add(pu);
                labels.add(pu.unitName + " (" + UnitConversionHelper.formatQty(pu.conversionFactor) + " " + baseLabel + ")");
                if (isPurchase && (pu.isDefaultPurchase || defaultIdx == 0)) {
                    defaultIdx = i + 1;
                }
            }
            selectedEditorUnit = activeEditorUnits.get(defaultIdx);
            tilPickerUnit.setVisibility(View.VISIBLE);
            actPickerUnit.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, labels));
            actPickerUnit.setText(labels.get(defaultIdx), false);
            actPickerUnit.setOnItemClickListener((parent, v, pos, id) -> {
                if (pos >= 0 && pos < activeEditorUnits.size()) {
                    selectedEditorUnit = activeEditorUnits.get(pos);
                    displayPrice(p);
                }
            });
        } else if (tilPickerUnit != null) {
            tilPickerUnit.setVisibility(View.GONE);
        }

        displayPrice(p);
        cardCustomQtyEditor.setVisibility(View.VISIBLE);
        etPickerQty.requestFocus();
        etPickerQty.selectAll();
    }

    private String lotCode,lotExpiry;
    private MaterialButton lotEdit;
    private int priceRequest;

    private void displayPrice(Product product) {
        int request = ++priceRequest;
        double fallback = resolveUnitDefaultPrice(product, selectedEditorUnit);
        if (tvPickerPriceSource != null) { tvPickerPriceSource.setText(""); tvPickerPriceSource.setVisibility(View.GONE); }
        if (isPurchase) {
            etPickerPrice.setText(String.format(Locale.US, "%.2f", fallback));
            return;
        }
        btnConfirmAdd.setEnabled(false);
        etPickerPrice.setEnabled(false);
        etPickerPrice.setText("");
        viewModel.previewPrice(product, selectedEditorUnit, fallback, price -> {
            if (getView() == null || request != priceRequest) return;
            etPickerPrice.setText(String.format(Locale.US, "%.2f", price.amount));
            if (tvPickerPriceSource != null) {
                tvPickerPriceSource.setText(getString(R.string.source117, getString(price.source)));
                tvPickerPriceSource.setVisibility(View.VISIBLE);
            }
            etPickerPrice.setEnabled(viewModel.canChangePrice());
            btnConfirmAdd.setEnabled(true);
        });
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

        double factor = (selectedEditorUnit != null && selectedEditorUnit.conversionFactor > 0.0)
                ? selectedEditorUnit.conversionFactor : 1.0;

        if (!isPurchase) {
            boolean allowNeg = prefs.getBoolean(PrefsManager.KEY_ALLOW_NEGATIVE_STOCK, false);
            double requiredBaseQty = UnitConversionHelper.toBaseQuantity(qty, factor);
            if (!PosGuardHelper.isStockSufficient(allowNeg, original.type, requiredBaseQty, editingItem.totalQuantity)) {
                Toast.makeText(requireContext(),
                        getString(R.string.err_insufficient_stock_balance, UnitConversionHelper.formatQty(editingItem.totalQuantity)),
                        Toast.LENGTH_SHORT).show();
                return;
            }
            double finalSellPrice = enteredPrice;
            double unitCost = Math.round(original.costPrice * factor * 10000.0) / 10000.0;
            boolean preventBelowCost = prefs.getBoolean(PrefsManager.KEY_PREVENT_SELL_BELOW_COST, false);
            if (PosGuardHelper.isSellingBelowCostBlocked(preventBelowCost, finalSellPrice, unitCost)) {
                Toast.makeText(requireContext(),
                        getString(R.string.err_sell_below_cost_fmt, UIHelper.formatCurrency(unitCost, prefs)),
                        Toast.LENGTH_LONG).show();
                return;
            }
            viewModel.addProductToInvoiceWithUnit(original, qty, selectedEditorUnit, viewModel.canChangePrice() ? finalSellPrice : -1.0);
        } else {
            viewModel.addWithLot(original,qty,selectedEditorUnit,enteredPrice,false,lotCode,lotExpiry);
        }

        cardCustomQtyEditor.setVisibility(View.GONE);
        editingItem = null;
        if (!isGridMode) dismiss();
    }

    private List<UnitConversionHelper.UnitSpec> toSpecs(@Nullable List<ProductUnit> list) {
        if (list == null || list.isEmpty()) return null;
        List<UnitConversionHelper.UnitSpec> out = new ArrayList<>();
        for (ProductUnit u : list) {
            out.add(new UnitConversionHelper.UnitSpec(u.unitName, u.conversionFactor));
        }
        return out;
    }

    private double parseDoubleSafe(String raw) {
        if (raw == null || raw.trim().isEmpty()) return 0.0;
        try {
            return com.hpp.accountantpro.utils.NumericInputHelper.parseDouble(raw.trim(), 0.0);
        } catch (NumberFormatException e) {
            return 0.0;
        }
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
                    boolean unitBcMatch = false;
                    List<ProductUnit> extras = unitsMap.get(it.product.id);
                    if (extras != null) {
                        for (ProductUnit u : extras) {
                            if (u.barcode != null && u.barcode.toLowerCase(Locale.ROOT).contains(q)) {
                                unitBcMatch = true;
                                break;
                            }
                        }
                    }
                    if (name.contains(q) || bc.contains(q) || pr.contains(q) || unitBcMatch) {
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

            List<ProductUnit> extras = unitsMap.get(p.id);
            h.tvName.setText(p.name != null ? p.name : "");
            double priceToShow = isPurchase ? (p.costPrice > 0 ? p.costPrice : p.sellPriceRetail) : p.sellPriceRetail;
            h.tvPrice.setText(UIHelper.formatCurrency(priceToShow, prefs));
            if (!isPurchase) {
                Object request = new Object();
                h.tvPrice.setTag(request);
                h.tvPrice.setText("…");
                viewModel.previewPrice(p, null, priceToShow, price -> {
                    if (getView() != null && h.tvPrice.getTag() == request)
                        h.tvPrice.setText(UIHelper.formatCurrency(price.amount, prefs));
                });
            }

            String smartStock = UnitConversionHelper.formatSmartStockBreakdown(item.totalQuantity, p.unitName, toSpecs(extras));
            android.widget.LinearLayout row=(android.widget.LinearLayout)h.tvPrice.getParent();
            row.setOrientation(isGridMode?android.widget.LinearLayout.VERTICAL:android.widget.LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL | android.view.Gravity.START);
            h.tvPrice.setLayoutParams(new android.widget.LinearLayout.LayoutParams(isGridMode?-1:0,-2,isGridMode?0:2));
            var stockParams=new android.widget.LinearLayout.LayoutParams(isGridMode?-2:0,-2,isGridMode?0:3);
            stockParams.gravity=android.view.Gravity.END | android.view.Gravity.CENTER_VERTICAL;
            h.tvStock.setLayoutParams(stockParams);
            h.tvStock.setGravity(android.view.Gravity.CENTER);
            h.tvStock.setText(getString(R.string.stock_badge_fmt, smartStock));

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
