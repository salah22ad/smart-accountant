package com.hpp.accountantpro.ui.inventory;
import com.hpp.accountantpro.utils.AppExecutors;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.accounting.AccountingEngine;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Store;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.models.ProductWithStock;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.ui.common.ConfirmActionBottomSheet;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.StockAuditHelper;
import com.hpp.accountantpro.utils.UIHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import com.hpp.accountantpro.utils.NumericInputHelper;

/**
 * شيت جرد وتسوية المخزون وتنبيهات الصلاحية (Sheet-First — Android 17 Material 3 Expressive).
 * يقارن الكميات الفعلية بالدفترية لكل صنف، يعرض تنبيهات قرب انتهاء الصلاحية،
 * ويرحّل حركات التسوية (ADJUSTMENT_IN / ADJUSTMENT_OUT) وقيد فروق الجرد (1104 ↔ 5102) آلياً.
 */
public class StockAuditBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private static final String ARG_START_EXPIRING = "arg_start_expiring";
    private static final int FILTER_ALL = 0;
    private static final int FILTER_CHANGED = 1;
    private static final int FILTER_EXPIRING = 2;

    public interface OnStockAuditCompletedListener {
        void onStockAuditCompleted();
    }

    private OnStockAuditCompletedListener listener;
    private AppDatabase db;
    private PrefsManager prefs;
    private User currentUser;

    private TextInputLayout tilAuditStore;
    private AutoCompleteTextView actAuditStore;
    private TextView tabAuditAll, tabAuditChanged, tabAuditExpiring;
    private TextInputEditText etAuditSearch, etAuditNotes;
    private RecyclerView rvStockAudit;
    private TextView tvAuditEmpty, tvAuditSummaryCount, tvAuditNetValue;
    private MaterialButton btnPostStockAudit;

    private List<Store> storesCache = new ArrayList<>();
    private Map<String,Long> nearestExpiry=new HashMap<>();
    private int warningDays;
    private int loadVersion;
    private boolean posting;
    private String selectedStoreId = null;
    private List<ProductWithStock> allGoods = new ArrayList<>();
    private final Map<String, Double> actualQtyMap = new HashMap<>();
    private Map<String, List<com.hpp.accountantpro.utils.UnitConversionHelper.UnitSpec>> unitsBreakdownMap = new HashMap<>();

    private int activeFilter = FILTER_ALL;
    private String searchQuery = "";
    private AuditAdapter adapter;

    public static StockAuditBottomSheet newInstance(boolean startOnExpiringTab) {
        StockAuditBottomSheet sheet = new StockAuditBottomSheet();
        Bundle args = new Bundle();
        args.putBoolean(ARG_START_EXPIRING, startOnExpiringTab);
        sheet.setArguments(args);
        return sheet;
    }

    public void setOnStockAuditCompletedListener(@Nullable OnStockAuditCompletedListener listener) {
        this.listener = listener;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_stock_audit;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        db = AppDatabase.getDatabase(requireContext());
        prefs = PrefsManager.getInstance(requireContext());
        currentUser = SessionManager.getInstance(requireContext()).getCurrentUser();

        if (getArguments() != null && getArguments().getBoolean(ARG_START_EXPIRING, false)) {
            activeFilter = FILTER_EXPIRING;
        }

        tilAuditStore = view.findViewById(R.id.tilAuditStore);
        actAuditStore = view.findViewById(R.id.actAuditStore);
        tabAuditAll = view.findViewById(R.id.tabAuditAll);
        tabAuditChanged = view.findViewById(R.id.tabAuditChanged);
        tabAuditExpiring = view.findViewById(R.id.tabAuditExpiring);
        etAuditSearch = view.findViewById(R.id.etAuditSearch);
        etAuditNotes = view.findViewById(R.id.etAuditNotes);
        rvStockAudit = view.findViewById(R.id.rvStockAudit);
        tvAuditEmpty = view.findViewById(R.id.tvAuditEmpty);
        tvAuditSummaryCount = view.findViewById(R.id.tvAuditSummaryCount);
        tvAuditNetValue = view.findViewById(R.id.tvAuditNetValue);
        btnPostStockAudit = view.findViewById(R.id.btnPostStockAudit);

        view.findViewById(R.id.btnCloseAuditSheet).setOnClickListener(v -> dismiss());

        adapter = new AuditAdapter();
        rvStockAudit.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvStockAudit.setAdapter(adapter);

        tabAuditAll.setOnClickListener(v -> setFilter(FILTER_ALL));
        tabAuditChanged.setOnClickListener(v -> setFilter(FILTER_CHANGED));
        tabAuditExpiring.setOnClickListener(v -> setFilter(FILTER_EXPIRING));

        etAuditSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                applyFilterAndRefresh();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        btnPostStockAudit.setOnClickListener(v -> confirmAndPostAudit());

        view.findViewById(R.id.teamCount).setOnClickListener(v->sharedCount("read",null));
        loadStoresAndProducts();
    }

    private void loadStoresAndProducts() {
        btnPostStockAudit.setEnabled(false);
        boolean chooseExpiring=activeFilter==FILTER_EXPIRING;
        int fallback=StockAuditHelper.warningDays(requireContext());
        AppExecutors.get().io().execute(() -> {
            List<Store> stores = new ArrayList<>(db.storeDao().getAllStoresFullSync());
            if(chooseExpiring){
                Map<String,Long> firstByStore=new HashMap<>();
                for(var row:db.dashboardDao().expiryRows(StockAuditHelper.scope(currentUser)))
                    if(row.expiry<=StockAuditHelper.expiryThresholdMillis(System.currentTimeMillis(),row.warningDays==null?fallback:row.warningDays))
                        firstByStore.merge(row.storeId,row.expiry,Math::min);
                stores.sort(java.util.Comparator.comparingLong(store->firstByStore.getOrDefault(store.id,Long.MAX_VALUE)));
            }
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                storesCache = stores != null ? stores : new ArrayList<>();
                if (com.hpp.accountantpro.utils.StaffReports.category(currentUser)==3) {
                    storesCache = new ArrayList<>(storesCache);
                    storesCache.removeIf(store -> !store.id.equals(currentUser.defaultStoreId));
                }
                if (storesCache.isEmpty()) {
                    Toast.makeText(requireContext(),R.string.err_no_stock_edit_permission,Toast.LENGTH_LONG).show();
                    dismiss();
                    return;
                }
                if (storesCache.size() > 1) {
                    actAuditStore.setKeyListener(null);
                    actAuditStore.setOnClickListener(v -> actAuditStore.showDropDown());
                    tilAuditStore.setVisibility(View.VISIBLE);
                    List<String> names = new ArrayList<>();
                    for (Store s : storesCache) names.add(s.name);
                    actAuditStore.setAdapter(new ArrayAdapter<>(requireContext(),
                            android.R.layout.simple_dropdown_item_1line, names));
                    selectedStoreId = storesCache.get(0).id;
                    actAuditStore.setText(storesCache.get(0).name, false);
                    actAuditStore.setOnItemClickListener((p, v, pos, id) -> {
                        if (pos >= 0 && pos < storesCache.size()) {
                            selectedStoreId = storesCache.get(pos).id;
                            loadGoodsForStore(selectedStoreId);
                        }
                    });
                } else if (storesCache.size() == 1) {
                    selectedStoreId = storesCache.get(0).id;
                }
                loadGoodsForStore(selectedStoreId);
            });
        });
    }

    private void loadGoodsForStore(@Nullable String storeId) {
        warningDays=StockAuditHelper.warningDays(requireContext());
        int version = ++loadVersion;
        btnPostStockAudit.setEnabled(false);
        AppExecutors.get().io().execute(() -> {
            List<ProductWithStock> items = (storeId != null && !storeId.isEmpty())
                    ? db.productDao().getGoodsWithStockInStoreSync(storeId)
                    : db.productDao().getAllGoodsWithStockSync();
            List<com.hpp.accountantpro.data.entities.ProductUnit> allUnits = db.productUnitDao().getAllActiveUnitsSync();
            Map<String,Long> dates=new HashMap<>();
            for(var row:db.dashboardDao().expiryRows(storeId))dates.put(row.productId,row.expiry);
            Map<String, List<com.hpp.accountantpro.utils.UnitConversionHelper.UnitSpec>> uMap = new HashMap<>();
            if (allUnits != null) {
                for (com.hpp.accountantpro.data.entities.ProductUnit u : allUnits) {
                    List<com.hpp.accountantpro.utils.UnitConversionHelper.UnitSpec> l = uMap.get(u.productId);
                    if (l == null) {
                        l = new ArrayList<>();
                        uMap.put(u.productId, l);
                    }
                    l.add(new com.hpp.accountantpro.utils.UnitConversionHelper.UnitSpec(u.unitName, u.conversionFactor));
                }
            }
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (!isAdded() || getView()==null || version!=loadVersion) return;
                nearestExpiry=dates;
                unitsBreakdownMap = uMap;
                btnPostStockAudit.setEnabled(!posting && storeId!=null && !storeId.isEmpty());
                allGoods = items != null ? items : new ArrayList<>();
                actualQtyMap.clear();
                for (ProductWithStock item : allGoods) {
                    actualQtyMap.put(item.product.id, item.totalQuantity);
                }
                updateFilterTabBadges();
                setFilter(activeFilter);
                recalculateSummary();
            });
        });
    }

    private void updateFilterTabBadges() {
        long now = System.currentTimeMillis();
        int expCount = 0;
        for (ProductWithStock item : allGoods) {
            int cls = StockAuditHelper.classifyExpiry(nearestExpiry.get(item.product.id), now, item.product.expiryWarningDays==null?warningDays:item.product.expiryWarningDays);
            if (cls == StockAuditHelper.EXPIRY_EXPIRED || cls == StockAuditHelper.EXPIRY_SOON) {
                expCount++;
            }
        }
        String label = getString(R.string.audit_filter_expiring);
        tabAuditExpiring.setText(expCount > 0 ? (label + " (" + expCount + ")") : label);
    }

    private void setFilter(int filter) {
        activeFilter = filter;
        TextView[] tabs = {tabAuditAll, tabAuditChanged, tabAuditExpiring};
        int activeColor = ContextCompat.getColor(requireContext(), android.R.color.white);
        int mutedColor = ContextCompat.getColor(requireContext(), R.color.secondary_text_color);
        for (int i = 0; i < tabs.length; i++) {
            boolean sel = (i == filter);
            tabs[i].setBackgroundResource(sel ? R.drawable.bg_currency_pill_selected : R.drawable.bg_currency_pill_normal);
            tabs[i].setTextColor(sel ? activeColor : mutedColor);
        }
        applyFilterAndRefresh();
    }

    private void applyFilterAndRefresh() {
        long now = System.currentTimeMillis();
        List<ProductWithStock> filtered = new ArrayList<>();
        for (ProductWithStock item : allGoods) {
            if (!searchQuery.isEmpty()) {
                boolean nameHit = item.product.name != null && item.product.name.toLowerCase(Locale.ROOT).contains(searchQuery);
                boolean codeHit = item.product.barcode != null && item.product.barcode.toLowerCase(Locale.ROOT).contains(searchQuery);
                if (!nameHit && !codeHit) continue;
            }
            if (activeFilter == FILTER_CHANGED) {
                double actual = getActualQty(item);
                if (Math.abs(StockAuditHelper.calculateVarianceQty(item.totalQuantity, actual)) < 0.005) {
                    continue;
                }
            } else if (activeFilter == FILTER_EXPIRING) {
                int cls = StockAuditHelper.classifyExpiry(nearestExpiry.get(item.product.id), now, item.product.expiryWarningDays==null?warningDays:item.product.expiryWarningDays);
                if (cls != StockAuditHelper.EXPIRY_EXPIRED && cls != StockAuditHelper.EXPIRY_SOON) {
                    continue;
                }
            }
            filtered.add(item);
        }
        adapter.setItems(filtered);
        boolean empty = filtered.isEmpty();
        rvStockAudit.setVisibility(empty ? View.GONE : View.VISIBLE);
        tvAuditEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    private double getActualQty(ProductWithStock item) {
        Double val = actualQtyMap.get(item.product.id);
        return val != null ? val : item.totalQuantity;
    }

    private void recalculateSummary() {
        int changedCount = 0;
        double netValue = 0.0;
        for (ProductWithStock item : allGoods) {
            double actual = getActualQty(item);
            double varQty = StockAuditHelper.calculateVarianceQty(item.totalQuantity, actual);
            if (Math.abs(varQty) >= 0.005) {
                changedCount++;
                netValue += StockAuditHelper.calculateVarianceValue(varQty, item.product.costPrice);
            }
        }
        tvAuditSummaryCount.setText(getString(R.string.audit_summary_count_fmt, changedCount));
        String sign = netValue > 0 ? "+" : "";
        tvAuditNetValue.setText(sign + UIHelper.formatCurrency(netValue, prefs));
        int valColor = ContextCompat.getColor(requireContext(),
                netValue < -0.005 ? R.color.error_color
                        : (netValue > 0.005 ? R.color.credit_color : R.color.primary_color));
        tvAuditNetValue.setTextColor(valColor);
    }

    private boolean sharedBusy;

    private void sharedCount(String action, Map<?,?> state) {
        if(posting || sharedBusy || selectedStoreId==null || !isAdded() || getView()==null)return;
        var host=requireActivity();
        String company=com.hpp.accountantpro.utils.NotificationHelper.company(host);
        String uid=com.hpp.accountantpro.utils.NotificationHelper.uid();
        if(!com.hpp.accountantpro.utils.NotificationHelper.active(host,company,uid))return;
        int version=loadVersion;
        var data=new HashMap<String,Object>();
        data.put("companyId",company);
        data.put("store",selectedStoreId);
        data.put("action",action);
        if(state!=null){
            data.put("id",state.get("id"));
            data.put("version",state.get("version"));
        }
        if("submit".equals(action)){
            var rows=new ArrayList<Map<String,Object>>();
            for(var item:allGoods){
                double actual=getActualQty(item);
                if(Math.abs(actual-item.totalQuantity)<0.00005)continue;
                var row=new HashMap<String,Object>();
                row.put("productId",item.product.id);
                row.put("book",item.totalQuantity);
                row.put("actual",actual);
                rows.add(row);
            }
            if(rows.isEmpty()){
                Toast.makeText(host,R.string.err_no_stock_changes,Toast.LENGTH_LONG).show();
                return;
            }
            data.put("rows",rows);
        }
        sharedBusy=true;
        btnPostStockAudit.setEnabled(false);
        MaterialButton button=getView().findViewById(R.id.teamCount);
        button.setText(R.string.team_wait);
        actAuditStore.setEnabled(false);
        com.google.firebase.functions.FirebaseFunctions.getInstance().getHttpsCallable("teamCount").call(data)
                .addOnCompleteListener(task->{
                    sharedBusy=false;
                    if(!isAdded() || getView()==null || version!=loadVersion ||
                            !com.hpp.accountantpro.utils.NotificationHelper.active(host,company,uid))return;
                    button.setText(R.string.team_title);
                    actAuditStore.setEnabled(true);
                    if(!task.isSuccessful()){
                        Toast.makeText(host,R.string.team_error,Toast.LENGTH_LONG).show();
                        return;
                    }
                    Map<?,?> result=(Map<?,?>)task.getResult().getData();
                    boolean manager=Boolean.TRUE.equals(result.get("manager"));
                    if(result.containsKey("status") || action.equals("submit")){
                        com.hpp.accountantpro.sync.SyncManager.triggerSyncNow(host);
                        Toast.makeText(host,action.equals("submit")?R.string.team_sent:
                                action.equals("cancel")?R.string.team_closed:R.string.team_posted,Toast.LENGTH_LONG).show();
                        if(listener!=null)listener.onStockAuditCompleted();
                        dismissAllowingStateLoss();
                        return;
                    }
                    var sheet=new com.hpp.accountantpro.ui.base.ActionSheet(host).title(R.string.team_title)
                            .setNegativeButton(R.string.cancel,null);
                    if(!result.containsKey("id")){
                        btnPostStockAudit.setEnabled(true);
                        sheet.setMessage(getString(R.string.team_empty));
                        if(manager)sheet.setPositiveButton(R.string.team_start,(d,i)->sharedCount("start",null));
                    }else{
                        List<?> rows=(List<?>)result.get("rows");
                        long deadline=((Number)result.get("expires")).longValue();
                        var summary=new StringBuilder(getString(R.string.team_help))
                                .append("\n").append(getString(R.string.deadline188,
                                        java.text.DateFormat.getDateTimeInstance(3,3).format(new java.util.Date(deadline))))
                                .append("\n").append(getString(R.string.count_lines188,rows.size()));
                        if(deadline<=System.currentTimeMillis())summary.append(" • ").append(getString(R.string.lock_expired));
                        double total=0;
                        for(Object entry:rows){
                            Map<?,?> row=(Map<?,?>)entry;
                            double book=((Number)row.get("book")).doubleValue();
                            double actual=((Number)row.get("actual")).doubleValue();
                            if(manager)total+=(actual-book)*((Number)row.get("cost")).doubleValue();
                            summary.append("\n\n").append(row.get("name")).append(" • ").append(row.get("author"))
                                .append("\n").append(getString(R.string.team_row,
                                        com.hpp.accountantpro.utils.UnitConversionHelper.formatQty(book),
                                        com.hpp.accountantpro.utils.UnitConversionHelper.formatQty(actual)));
                        }
                        if(manager)summary.append("\n").append(getString(R.string.team_total,
                                com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(total)));
                        sheet.setMessage(summary.toString());
                        if(deadline>System.currentTimeMillis()){
                            sheet.setPositiveButton(R.string.team_submit,(d,i)->sharedCount("submit",result));
                            if(manager && !rows.isEmpty())sheet.setNeutralButton(R.string.team_approve,
                                (d,i)->new com.hpp.accountantpro.ui.base.ActionSheet(host).title(R.string.team_approve)
                                .setMessage(summary.toString()).setNegativeButton(R.string.cancel,null)
                                .setPositiveButton(R.string.team_approve,(a,b)->sharedCount("approve",result)).show());
                        }
                        if(manager)sheet.setNegativeButton(R.string.team_cancel,(d,i)->
                                new com.hpp.accountantpro.ui.base.ActionSheet(host).title(R.string.team_cancel)
                                .setMessage(getString(R.string.team_cancel_note)).setNegativeButton(R.string.cancel,null)
                                .setPositiveButton(R.string.team_cancel,(a,b)->sharedCount("cancel",result)).show());
                    }
                    sheet.show();
                });
    }

    private void confirmAndPostAudit() {
        if (currentUser == null || (!currentUser.canEditStock && !currentUser.isSuperAdmin)) {
            Toast.makeText(requireContext(), R.string.err_no_stock_edit_permission, Toast.LENGTH_SHORT).show();
            return;
        }
        List<AccountingEngine.StockAuditLine> lines = new ArrayList<>();
        double netVal = 0.0;
        for (ProductWithStock item : allGoods) {
            double actual = getActualQty(item);
            double varQty = StockAuditHelper.calculateVarianceQty(item.totalQuantity, actual);
            if (Math.abs(varQty) >= 0.005) {
                AccountingEngine.StockAuditLine line = new AccountingEngine.StockAuditLine();
                line.productId = item.product.id;
                line.storeId = selectedStoreId;
                line.bookQty = item.totalQuantity;
                line.actualQty = actual;
                line.unitCost = item.product.costPrice;
                lines.add(line);
                netVal += StockAuditHelper.calculateVarianceValue(varQty, item.product.costPrice);
            }
        }
        if (lines.isEmpty()) {
            Toast.makeText(requireContext(), R.string.err_no_stock_changes, Toast.LENGTH_SHORT).show();
            return;
        }

        String formattedVal = (netVal > 0 ? "+" : "") + UIHelper.formatCurrency(netVal, prefs);
        ConfirmActionBottomSheet confirm = ConfirmActionBottomSheet.newInstance(
                getString(R.string.confirm_stock_audit_title),
                getString(R.string.confirm_stock_audit_msg_fmt, lines.size(), formattedVal),
                getString(R.string.btn_post_stock_audit),
                R.drawable.ic_inventory,
                netVal < 0
        );
        int version = loadVersion;
        confirm.setOnConfirmListener(() -> {
            if (!posting && version==loadVersion && getView()!=null) executePostAudit(lines);
        });
        confirm.show(getChildFragmentManager(), "confirm_stock_audit");
    }

    private void executePostAudit(List<AccountingEngine.StockAuditLine> lines) {
        String notes = etAuditNotes.getText() != null ? etAuditNotes.getText().toString().trim() : "";
        String uid = currentUser != null ? currentUser.id : null;
        String uName = currentUser != null
                ? (currentUser.fullName != null && !currentUser.fullName.isEmpty() ? currentUser.fullName : currentUser.username)
                : "Admin";

        posting = true;
        btnPostStockAudit.setEnabled(false);
        AppExecutors.get().io().execute(() -> {
            try {
                AccountingEngine engine = new AccountingEngine(requireContext(), db);
                AccountingEngine.StockAuditResult res = db.runInTransaction(() ->
                        engine.postStockAuditSync(lines, notes, uid, uName));
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    if (!isAdded()) return;
                    Toast.makeText(requireContext(),
                            getString(R.string.msg_stock_audit_posted_fmt, res.auditNumber, res.adjustedItemsCount),
                            Toast.LENGTH_LONG).show();
                    if (listener != null) listener.onStockAuditCompleted();
                    dismiss();
                });
            } catch (Exception e) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    if (!isAdded()) return;
                    posting = false;
                    btnPostStockAudit.setEnabled(true);
                    Toast.makeText(requireContext(), e.getMessage(), Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private class AuditAdapter extends RecyclerView.Adapter<AuditAdapter.VH> {
        private List<ProductWithStock> items = new ArrayList<>();
        private final SimpleDateFormat dateFmt = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

        void setItems(List<ProductWithStock> list) {
            this.items = list != null ? list : new ArrayList<>();
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_stock_audit_row, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            ProductWithStock item = items.get(position);
            h.tvName.setText(item.product.name != null ? item.product.name : "-");
            String unit = (item.product.unitName != null && !item.product.unitName.isEmpty())
                    ? (" " + item.product.unitName) : "";
            List<com.hpp.accountantpro.utils.UnitConversionHelper.UnitSpec> extras = unitsBreakdownMap.get(item.product.id);
            String bookLabel = formatQty(item.totalQuantity) + unit;
            if (extras != null && !extras.isEmpty()) {
                String smart = com.hpp.accountantpro.utils.UnitConversionHelper.formatSmartStockBreakdown(
                        item.totalQuantity, item.product.unitName, extras);
                bookLabel = bookLabel + " (" + smart + ")";
            }
            h.tvBookQty.setText(getString(R.string.audit_book_qty_fmt, bookLabel));

            // شارة الصلاحية
            long now = System.currentTimeMillis();
            int expClass = StockAuditHelper.classifyExpiry(nearestExpiry.get(item.product.id), now, item.product.expiryWarningDays==null?warningDays:item.product.expiryWarningDays);
            if (expClass == StockAuditHelper.EXPIRY_EXPIRED) {
                h.tvExpiryBadge.setVisibility(View.VISIBLE);
                h.tvExpiryBadge.setText(getString(R.string.expiry_badge_expired,
                        dateFmt.format(new Date(nearestExpiry.get(item.product.id)))));
                h.tvExpiryBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.error_color));
            } else if (expClass == StockAuditHelper.EXPIRY_SOON) {
                int days = StockAuditHelper.daysUntilExpiry(nearestExpiry.get(item.product.id), now);
                h.tvExpiryBadge.setVisibility(View.VISIBLE);
                h.tvExpiryBadge.setText(getString(R.string.expiry_badge_soon_fmt, days));
                h.tvExpiryBadge.setTextColor(ContextCompat.getColor(requireContext(), R.color.icon_purchases));
            } else {
                h.tvExpiryBadge.setVisibility(View.GONE);
            }

            if (h.watcher != null) h.etActual.removeTextChangedListener(h.watcher);
            double actual = getActualQty(item);
            h.etActual.setText(formatQty(actual));
            bindVarianceBadge(h, item.totalQuantity, actual);

            h.watcher = new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    double parsed = item.totalQuantity;
                    try {
                        String t = s != null ? s.toString().trim() : "";
                        if (!t.isEmpty()) parsed = Math.max(0.0, NumericInputHelper.parseDouble(t));
                    } catch (NumberFormatException ignored) {}
                    actualQtyMap.put(item.product.id, parsed);
                    bindVarianceBadge(h, item.totalQuantity, parsed);
                    recalculateSummary();
                }
                @Override public void afterTextChanged(Editable s) {}
            };
            h.etActual.addTextChangedListener(h.watcher);

            h.btnMinus.setOnClickListener(v -> {
                double next = Math.max(0.0, getActualQty(item) - 1.0);
                actualQtyMap.put(item.product.id, next);
                h.etActual.setText(formatQty(next));
            });
            h.btnPlus.setOnClickListener(v -> {
                double next = getActualQty(item) + 1.0;
                actualQtyMap.put(item.product.id, next);
                h.etActual.setText(formatQty(next));
            });
        }

        private void bindVarianceBadge(VH h, double bookQty, double actualQty) {
            double var = StockAuditHelper.calculateVarianceQty(bookQty, actualQty);
            if (Math.abs(var) < 0.005) {
                h.tvVariance.setText("0");
                h.tvVariance.setTextColor(ContextCompat.getColor(requireContext(), R.color.secondary_text_color));
                h.cardRow.setStrokeColor(ContextCompat.getColor(requireContext(), R.color.card_stroke_color));
            } else if (var > 0) {
                h.tvVariance.setText("+" + formatQty(var));
                h.tvVariance.setTextColor(ContextCompat.getColor(requireContext(), R.color.credit_color));
                h.cardRow.setStrokeColor(ContextCompat.getColor(requireContext(), R.color.credit_color));
            } else {
                h.tvVariance.setText(formatQty(var));
                h.tvVariance.setTextColor(ContextCompat.getColor(requireContext(), R.color.error_color));
                h.cardRow.setStrokeColor(ContextCompat.getColor(requireContext(), R.color.error_color));
            }
        }

        private String formatQty(double q) {
            return (Math.abs(q - Math.rint(q)) < 0.001)
                    ? String.format(Locale.US, "%d", Math.round(q))
                    : String.format(Locale.US, "%.2f", q);
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class VH extends RecyclerView.ViewHolder {
            MaterialCardView cardRow;
            TextView tvName, tvBookQty, tvExpiryBadge, tvVariance;
            EditText etActual;
            ImageButton btnMinus, btnPlus;
            TextWatcher watcher;

            VH(@NonNull View itemView) {
                super(itemView);
                cardRow = itemView.findViewById(R.id.cardAuditRow);
                tvName = itemView.findViewById(R.id.tvAuditProductName);
                tvBookQty = itemView.findViewById(R.id.tvAuditBookQty);
                tvExpiryBadge = itemView.findViewById(R.id.tvAuditExpiryBadge);
                tvVariance = itemView.findViewById(R.id.tvAuditVariance);
                etActual = itemView.findViewById(R.id.etAuditActualQty);
                btnMinus = itemView.findViewById(R.id.btnAuditMinus);
                btnPlus = itemView.findViewById(R.id.btnAuditPlus);
            }
        }
    }
}
