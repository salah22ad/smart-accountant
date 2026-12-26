package com.hpp.accountantpro.ui.vouchers;
import com.hpp.accountantpro.utils.AppExecutors;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.accounting.AccountingEngine;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.Currency;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.enums.AccountNature;
import com.hpp.accountantpro.data.enums.AccountType;
import com.hpp.accountantpro.sync.SyncManager;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.AccountConstants;
import com.hpp.accountantpro.utils.NumericInputHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.UIHelper;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class BoxesBanksBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private AppDatabase db;
    private PrefsManager prefs;
    private User currentUser;
    private Context appContext;

    private MaterialButtonToggleGroup toggleBoxType;
    private TextInputLayout tilBoxName, tilBoxOpening;
    private TextInputEditText etBoxName, etBoxOpening;
    private AutoCompleteTextView actBoxCurrency;
    private MaterialButton btnCreateBox;
    private BoxesAdapter adapter;

    private List<Box> boxesCache = new ArrayList<>();
    private List<Currency> currenciesCache = new ArrayList<>();
    private final Map<String, Currency> currencyMap = new HashMap<>();
    private final Map<String, Account> accountMap = new HashMap<>();
    private String selectedCurrencyId = null;

    public static BoxesBanksBottomSheet newInstance() {
        return new BoxesBanksBottomSheet();
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_boxes_banks;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        appContext = requireContext().getApplicationContext();
        db = AppDatabase.getDatabase(appContext);
        prefs = PrefsManager.getInstance(requireContext());
        currentUser = SessionManager.getInstance(requireContext()).getCurrentUser();

        toggleBoxType = view.findViewById(R.id.toggleBoxType);
        tilBoxName = view.findViewById(R.id.tilBoxName);
        tilBoxOpening = view.findViewById(R.id.tilBoxOpening);
        etBoxName = view.findViewById(R.id.etBoxName);
        etBoxOpening = view.findViewById(R.id.etBoxOpening);
        actBoxCurrency = view.findViewById(R.id.actBoxCurrency);
        btnCreateBox = view.findViewById(R.id.btnCreateBox);
        ImageButton btnClose = view.findViewById(R.id.btnCloseBoxesSheet);
        RecyclerView rv = view.findViewById(R.id.rvBoxesBanks);

        btnClose.setOnClickListener(v -> dismiss());
        btnCreateBox.setOnClickListener(v -> createBoxOrBank());

        adapter = new BoxesAdapter(this::showPostOpeningDialog);
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        rv.setAdapter(adapter);

        observeData();
    }

    private void observeData() {
        db.accountDao().getAllAccounts().observe(getViewLifecycleOwner(), accounts -> {
            accountMap.clear();
            if (accounts != null) {
                for (Account a : accounts) {
                    if (a != null && a.id != null) accountMap.put(a.id, a);
                }
            }
            adapter.submit(boxesCache);
        });

        db.boxDao().getAllBoxes().observe(getViewLifecycleOwner(), boxes -> {
            boxesCache = com.hpp.accountantpro.utils.DrawerPolicy.visible(currentUser, boxes);
            adapter.submit(boxesCache);
        });

        AppExecutors.get().io().execute(() -> {
            List<Currency> curs = db.currencyDao().getAllActiveCurrenciesSync();
            if (!isAdded() || getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (!isAdded() || getContext() == null) return;
                currenciesCache = curs != null ? curs : new ArrayList<>();
                currencyMap.clear();
                List<String> labels = new ArrayList<>();
                int baseIdx = 0;
                for (int i = 0; i < currenciesCache.size(); i++) {
                    Currency c = currenciesCache.get(i);
                    currencyMap.put(c.id, c);
                    String sym = (c.symbol != null && !c.symbol.isEmpty()) ? c.symbol : (c.code != null ? c.code : "");
                    labels.add(c.name + (sym.isEmpty() ? "" : " (" + sym + ")"));
                    if (c.isBaseCurrency) baseIdx = i;
                }
                actBoxCurrency.setAdapter(new ArrayAdapter<>(getContext(),
                        android.R.layout.simple_dropdown_item_1line, labels));
                if (!currenciesCache.isEmpty() && selectedCurrencyId == null) {
                    selectedCurrencyId = currenciesCache.get(baseIdx).id;
                    actBoxCurrency.setText(labels.get(baseIdx), false);
                }
                actBoxCurrency.setOnItemClickListener((p, v, pos, id) -> {
                    if (pos >= 0 && pos < currenciesCache.size()) {
                        selectedCurrencyId = currenciesCache.get(pos).id;
                    }
                });
                adapter.submit(boxesCache);
            });
        });
    }

    private String currencySymbol(Box box) {
        Currency c = (box != null && box.currencyId != null) ? currencyMap.get(box.currencyId) : null;
        if (c != null) {
            return (c.symbol != null && !c.symbol.isEmpty()) ? c.symbol : (c.code != null ? c.code : "");
        }
        return prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");
    }

    private void createBoxOrBank() {
        String name = etBoxName.getText() != null ? etBoxName.getText().toString().trim() : "";
        if (name.isEmpty()) {
            tilBoxName.setError(getString(R.string.err_required));
            return;
        }
        tilBoxName.setError(null);

        String openingRaw = etBoxOpening.getText() != null ? etBoxOpening.getText().toString().trim() : "";
        double openingInBoxCur = 0.0;
        if (!openingRaw.isEmpty()) {
            openingInBoxCur = NumericInputHelper.parseDouble(openingRaw, -1.0);
            if (!Double.isFinite(openingInBoxCur) || openingInBoxCur < 0.0) {
                tilBoxOpening.setError(getString(R.string.err_invalid_amount));
                return;
            }
        }
        tilBoxOpening.setError(null);

        final boolean isBank = toggleBoxType.getCheckedButtonId() == R.id.btnTypeBank;
        final double finalOpening = openingInBoxCur;
        final String chosenCurId = selectedCurrencyId;
        final String userId = currentUser != null ? currentUser.id : null;

        btnCreateBox.setEnabled(false);
        AppExecutors.get().io().execute(() -> {
            try {
                db.runInTransaction(() -> {
                    List<Box> existing = db.boxDao().getAllActiveBoxesSync();
                    if (existing != null) {
                        for (Box b : existing) {
                            if (b != null && b.name != null && b.name.trim().equalsIgnoreCase(name)) {
                                throw new IllegalStateException(appContext.getString(R.string.err_box_name_duplicate));
                            }
                        }
                    }

                    AppDatabase.ensureRank4HierarchyAndReconcile(db);
                    String parentCode = isBank ? AccountConstants.CODE_BANKS : AccountConstants.CODE_CASH_BOXES;
                    Account parent = db.accountDao().getAccountByCodeSync(parentCode);
                    if (parent == null) {
                        throw new IllegalStateException(appContext.getString(R.string.err_missing_system_account, parentCode));
                    }
                    if (parent.isLeaf) {
                        parent.isLeaf = false;
                        parent.isSynced = false;
                        parent.updatedAt = System.currentTimeMillis();
                        db.accountDao().update(parent);
                    }

                    String nextCode = AppDatabase.nextRank4Code(db.accountDao(), parent.code, parentCode);
                    Account boxAcc = new Account(
                            name,
                            nextCode,
                            AccountType.ASSET.name(),
                            AccountNature.DEBIT.name(),
                            Math.max(4, parent.level + 1),
                            true,
                            parent.id
                    );
                    boxAcc.isSystem = false;
                    boxAcc.isSynced = false;
                    boxAcc.updatedAt = System.currentTimeMillis();
                    db.accountDao().insert(boxAcc);

                    Currency cur = (chosenCurId != null) ? db.currencyDao().getCurrencyByIdSync(chosenCurId) : null;
                    if (cur == null) cur = db.currencyDao().getBaseCurrencySync();

                    Box box = new Box();
                    box.name = name;
                    box.currencyId = cur != null ? cur.id : null;
                    box.accountId = boxAcc.id;
                    box.balance = 0.0;
                    box.isSynced = false;
                    box.isDeleted = false;
                    box.updatedAt = System.currentTimeMillis();
                    db.boxDao().insert(box);

                    if (finalOpening >= 0.01) {
                        double boxRate = 1.0;
                        if (cur != null && !cur.isBaseCurrency) {
                            if (!Double.isFinite(cur.exchangeRate) || cur.exchangeRate <= 0.0) {
                                throw new IllegalStateException(appContext.getString(R.string.err_invalid_amount)
                                        + (cur.code != null && !cur.code.isEmpty() ? " (" + cur.code + ")" : ""));
                            }
                            boxRate = cur.exchangeRate;
                        }
                        double openingLocal = Math.round(finalOpening * boxRate * 100.0) / 100.0;
                        new AccountingEngine(appContext, db).postAccountOpeningBalanceSync(boxAcc, openingLocal, userId);
                    }
                });

                SyncManager.triggerSync(appContext);
                if (!isAdded() || getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    if (!isAdded()) return;
                    btnCreateBox.setEnabled(true);
                    etBoxName.setText("");
                    etBoxOpening.setText("");
                    Toast.makeText(appContext, R.string.msg_box_created, Toast.LENGTH_SHORT).show();
                });
            } catch (Exception e) {
                if (!isAdded() || getActivity() == null) return;
                getActivity().runOnUiThread(() -> {
                    if (!isAdded()) return;
                    btnCreateBox.setEnabled(true);
                    Toast.makeText(appContext, e.getMessage() != null ? e.getMessage() : "Error", Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void showPostOpeningDialog(Box box) {
        if (box == null || getContext() == null) return;
        String sym = currencySymbol(box);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        TextInputEditText etAmt = new TextInputEditText(requireContext());
        etAmt.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
        etAmt.setHint(getString(R.string.opening_balance));
        FrameLayout container = new FrameLayout(requireContext());
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(etAmt);

        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.box_set_opening_title)
                .setMessage(getString(R.string.box_set_opening_msg, box.name, sym))
                .setView(container)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String raw = etAmt.getText() != null ? etAmt.getText().toString().trim() : "";
                    double amount = NumericInputHelper.parseDouble(raw, 0.0);
                    if (!Double.isFinite(amount) || amount < 0.01) {
                        Toast.makeText(appContext, R.string.err_invalid_amount, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    postOpeningForExistingBox(box.id, amount);
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void postOpeningForExistingBox(String boxId, double openingInBoxCur) {
        final String userId = currentUser != null ? currentUser.id : null;
        AppExecutors.get().io().execute(() -> {
            try {
                db.runInTransaction(() -> {
                    Box box = db.boxDao().getBoxByIdSync(boxId);
                    if (box == null || box.isDeleted) {
                        throw new IllegalStateException(appContext.getString(R.string.err_select_box));
                    }
                    Account acc = box.accountId != null ? db.accountDao().getAccountByIdSync(box.accountId) : null;
                    if (acc == null || !acc.isLeaf) {
                        AppDatabase.ensureRank4HierarchyAndReconcile(db);
                        box = db.boxDao().getBoxByIdSync(boxId);
                        acc = (box != null && box.accountId != null)
                                ? db.accountDao().getAccountByIdSync(box.accountId) : null;
                    }
                    if (acc == null) {
                        throw new IllegalStateException(appContext.getString(R.string.err_missing_system_account, AccountConstants.CODE_CASH_BOXES));
                    }
                    Currency cur = box.currencyId != null ? db.currencyDao().getCurrencyByIdSync(box.currencyId) : null;
                    double boxRate = 1.0;
                    if (cur != null && !cur.isBaseCurrency) {
                        if (!Double.isFinite(cur.exchangeRate) || cur.exchangeRate <= 0.0) {
                            throw new IllegalStateException(appContext.getString(R.string.err_invalid_amount)
                                    + (cur.code != null && !cur.code.isEmpty() ? " (" + cur.code + ")" : ""));
                        }
                        boxRate = cur.exchangeRate;
                    }
                    double openingLocal = Math.round(openingInBoxCur * boxRate * 100.0) / 100.0;
                    new AccountingEngine(appContext, db).postAccountOpeningBalanceSync(acc, openingLocal, userId);
                });
                SyncManager.triggerSync(appContext);
                if (!isAdded() || getActivity() == null) return;
                getActivity().runOnUiThread(() ->
                        Toast.makeText(appContext, R.string.msg_box_opening_posted, Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                if (!isAdded() || getActivity() == null) return;
                getActivity().runOnUiThread(() ->
                        Toast.makeText(appContext, e.getMessage() != null ? e.getMessage() : "Error", Toast.LENGTH_LONG).show());
            }
        });
    }

    interface OnBoxClickListener {
        void onClick(Box box);
    }

    private class BoxesAdapter extends RecyclerView.Adapter<BoxesAdapter.VH> {
        private final OnBoxClickListener listener;
        private List<Box> items = new ArrayList<>();

        BoxesAdapter(OnBoxClickListener listener) {
            this.listener = listener;
        }

        void submit(List<Box> list) {
            this.items = list != null ? new ArrayList<>(list) : new ArrayList<>();
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_box_bank_row, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            Box b = items.get(position);
            Account acc = b.accountId != null ? accountMap.get(b.accountId) : null;
            String code = (acc != null && acc.code != null) ? acc.code : "-";
            boolean isBank = code.startsWith(AccountConstants.CODE_BANKS);
            String typeLabel = h.itemView.getContext().getString(isBank ? R.string.box_type_bank_badge : R.string.box_type_cash_badge);
            String sym = currencySymbol(b);

            h.tvName.setText(b.name);
            h.tvMeta.setText(typeLabel + " • " + code);
            h.tvBalance.setText(UIHelper.formatCurrency(b.balance) + (sym.isEmpty() ? "" : " " + sym));
            int bgRes = isBank ? R.color.pastel_rose_bg : R.color.pastel_emerald_bg;
            int tintRes = isBank ? R.color.icon_finance : R.color.primary_color;
            h.cardIcon.setCardBackgroundColor(ContextCompat.getColor(h.itemView.getContext(), bgRes));
            h.ivIcon.setColorFilter(ContextCompat.getColor(h.itemView.getContext(), tintRes));
            h.itemView.setOnClickListener(v -> listener.onClick(b));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final MaterialCardView cardIcon;
            final android.widget.ImageView ivIcon;
            final TextView tvName, tvMeta, tvBalance;

            VH(@NonNull View itemView) {
                super(itemView);
                cardIcon = itemView.findViewById(R.id.cardRowIcon);
                ivIcon = itemView.findViewById(R.id.ivRowIcon);
                tvName = itemView.findViewById(R.id.tvBoxName);
                tvMeta = itemView.findViewById(R.id.tvBoxMeta);
                tvBalance = itemView.findViewById(R.id.tvBoxBalance);
            }
        }
    }
}
