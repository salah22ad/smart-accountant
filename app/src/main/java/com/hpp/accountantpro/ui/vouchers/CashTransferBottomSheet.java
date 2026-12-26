package com.hpp.accountantpro.ui.vouchers;
import com.hpp.accountantpro.utils.AppExecutors;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.accounting.AccountingEngine;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.Currency;
import com.hpp.accountantpro.data.entities.JournalEntry;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.enums.AccountNature;
import com.hpp.accountantpro.data.enums.AccountType;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.AccountConstants;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.UIHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;

/**
 * شيت التحويل بين الصناديق والبنوك (Sheet-First — Android 17 Material 3 Expressive).
 * يدعم إنشاء صندوق أو بنك جديد فورياً وربطه بدليل الحسابات (1101/1102)، وترحيل قيد التحويل المتوازن.
 */
public class CashTransferBottomSheet extends ExpressiveBottomSheetDialogFragment {

    public interface OnTransferCompletedListener {
        void onTransferCompleted();
    }

    private OnTransferCompletedListener listener;
    private AppDatabase db;
    private PrefsManager prefs;
    private User currentUser;

    private final List<Box> boxesCache = new ArrayList<>();
    private final List<com.hpp.accountantpro.data.entities.Currency> currenciesCache = new ArrayList<>();
    private final java.util.Map<String, com.hpp.accountantpro.data.entities.Currency> currencyMap = new java.util.HashMap<>();
    private String selectedNewBoxCurrencyId = null;
    private android.content.Context appContext;
    private String fromBoxId = null;
    private String toBoxId = null;
    private double fromBoxBalance = 0.0;

    private AutoCompleteTextView actFromBox, actToBox, actNewBoxCurrency;
    private MaterialCardView cardNewBoxForm;
    private MaterialButtonToggleGroup toggleNewBoxType;
    private TextInputEditText etNewBoxName, etTransferAmount, etTransferNote;
    private TextInputLayout tilTransferAmount;
    private TextView tvTransferWarning;
    private MaterialButton btnExecuteTransfer, btnCreateBoxNow;

    public static CashTransferBottomSheet newInstance() {
        return new CashTransferBottomSheet();
    }

    public void setOnTransferCompletedListener(@Nullable OnTransferCompletedListener listener) {
        this.listener = listener;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_cash_transfer;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        db = AppDatabase.getDatabase(requireContext());
        prefs = PrefsManager.getInstance(requireContext());
        currentUser = SessionManager.getInstance(requireContext()).getCurrentUser();

        actFromBox = view.findViewById(R.id.actFromBox);
        actToBox = view.findViewById(R.id.actToBox);
        actNewBoxCurrency = view.findViewById(R.id.actNewBoxCurrency);
        cardNewBoxForm = view.findViewById(R.id.cardNewBoxForm);
        toggleNewBoxType = view.findViewById(R.id.toggleNewBoxType);
        etNewBoxName = view.findViewById(R.id.etNewBoxName);
        etTransferAmount = view.findViewById(R.id.etTransferAmount);
        etTransferNote = view.findViewById(R.id.etTransferNote);
        tilTransferAmount = view.findViewById(R.id.tilTransferAmount);
        tvTransferWarning = view.findViewById(R.id.tvTransferWarning);
        btnExecuteTransfer = view.findViewById(R.id.btnExecuteTransfer);
        btnCreateBoxNow = view.findViewById(R.id.btnCreateBoxNow);
        MaterialButton btnToggleNewBox = view.findViewById(R.id.btnToggleNewBox);
        ImageButton btnClose = view.findViewById(R.id.btnCloseTransferSheet);

        btnClose.setOnClickListener(v -> dismiss());

        btnToggleNewBox.setOnClickListener(v -> {
            boolean show = cardNewBoxForm.getVisibility() != View.VISIBLE;
            cardNewBoxForm.setVisibility(show ? View.VISIBLE : View.GONE);
            if (show) etNewBoxName.requestFocus();
        });

        btnCreateBoxNow.setOnClickListener(v -> createNewBoxInline());

        etTransferAmount.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { updateBalanceWarning(); }
        });

        appContext = requireContext().getApplicationContext();
        observeBoxes();
        observeCurrencies();
        btnExecuteTransfer.setOnClickListener(v -> executeTransfer());
    }

    private void observeCurrencies() {
        db.currencyDao().getAllCurrencies().observe(getViewLifecycleOwner(), currencies -> {
            if (!isAdded() || getContext() == null) return;
            currenciesCache.clear();
            currencyMap.clear();
            if (currencies != null) {
                currenciesCache.addAll(currencies);
                for (com.hpp.accountantpro.data.entities.Currency c : currenciesCache) currencyMap.put(c.id, c);
            }
            List<String> labels = new ArrayList<>();
            int baseIdx = 0;
            for (int i = 0; i < currenciesCache.size(); i++) {
                com.hpp.accountantpro.data.entities.Currency c = currenciesCache.get(i);
                String sym = (c.symbol != null && !c.symbol.isEmpty()) ? c.symbol : (c.code != null ? c.code : "");
                labels.add(c.name + " (" + sym + ")");
                if (c.isBaseCurrency) baseIdx = i;
            }
            actNewBoxCurrency.setAdapter(new ArrayAdapter<>(getContext(), android.R.layout.simple_dropdown_item_1line, labels));
            if (!currenciesCache.isEmpty() && selectedNewBoxCurrencyId == null) {
                com.hpp.accountantpro.data.entities.Currency def = currenciesCache.get(baseIdx);
                selectedNewBoxCurrencyId = def.id;
                actNewBoxCurrency.setText(labels.get(baseIdx), false);
            }
            actNewBoxCurrency.setOnItemClickListener((parent, v, pos, id) -> {
                if (pos >= 0 && pos < currenciesCache.size()) {
                    selectedNewBoxCurrencyId = currenciesCache.get(pos).id;
                }
            });
            // إعادة بناء قوائم الصناديق بالرموز الفعلية إذا وصلت الصناديق قبل العملات
            if (!boxesCache.isEmpty()) {
                refreshBoxDropdowns();
            }
        });
    }

    private String boxCurrencySymbol(Box box) {
        com.hpp.accountantpro.data.entities.Currency c = (box != null && box.currencyId != null) ? currencyMap.get(box.currencyId) : null;
        if (c != null) {
            return (c.symbol != null && !c.symbol.isEmpty()) ? c.symbol : (c.code != null ? c.code : "");
        }
        return prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");
    }

    /** تحديث قوائم الصناديق وأرصدتها والنص الظاهر ليتوافق دائماً مع fromBoxId / toBoxId */
    private void refreshBoxDropdowns() {
        if (!isAdded() || getContext() == null) return;
        List<String> labels = new ArrayList<>();
        for (Box b : boxesCache) {
            String sym = boxCurrencySymbol(b);
            labels.add(b.name + " (" + UIHelper.formatCurrency(b.balance) + (sym.isEmpty() ? "" : " " + sym) + ")");
        }

        actFromBox.setAdapter(new ArrayAdapter<>(getContext(), android.R.layout.simple_dropdown_item_1line, labels));
        actToBox.setAdapter(new ArrayAdapter<>(getContext(), android.R.layout.simple_dropdown_item_1line, labels));

        if (!boxesCache.isEmpty()) {
            if (fromBoxId == null) {
                Box b0 = boxesCache.get(0);
                fromBoxId = b0.id;
                fromBoxBalance = b0.balance;
                actFromBox.setText(labels.get(0), false);
            } else {
                for (int i = 0; i < boxesCache.size(); i++) {
                    Box b = boxesCache.get(i);
                    if (b != null && fromBoxId.equals(b.id)) {
                        fromBoxBalance = b.balance;
                        actFromBox.setText(labels.get(i), false);
                        break;
                    }
                }
            }

            if (boxesCache.size() >= 2 && (toBoxId == null || toBoxId.equals(fromBoxId))) {
                int targetIdx = fromBoxId.equals(boxesCache.get(0).id) ? 1 : 0;
                toBoxId = boxesCache.get(targetIdx).id;
                actToBox.setText(labels.get(targetIdx), false);
            } else if (toBoxId != null) {
                for (int i = 0; i < boxesCache.size(); i++) {
                    Box b = boxesCache.get(i);
                    if (b != null && toBoxId.equals(b.id)) {
                        actToBox.setText(labels.get(i), false);
                        break;
                    }
                }
            }
        }

        updateBalanceWarning();
    }

    private void observeBoxes() {
        db.boxDao().getAllBoxes().observe(getViewLifecycleOwner(), boxes -> {
            boxesCache.clear();
            if (boxes != null) boxesCache.addAll(com.hpp.accountantpro.utils.DrawerPolicy.visible(currentUser, boxes));

            refreshBoxDropdowns();

            // إذا كان هناك صندوق واحد فقط، نفتح بطاقة إنشاء صندوق/بنك تلقائياً للتسهيل
            if (boxesCache.size() < 2) {
                cardNewBoxForm.setVisibility(View.VISIBLE);
            }

            actFromBox.setOnItemClickListener((parent, v, pos, id) -> {
                if (pos >= 0 && pos < boxesCache.size()) {
                    Box b = boxesCache.get(pos);
                    fromBoxId = b.id;
                    fromBoxBalance = b.balance;
                    updateBalanceWarning();
                }
            });

            actToBox.setOnItemClickListener((parent, v, pos, id) -> {
                if (pos >= 0 && pos < boxesCache.size()) {
                    toBoxId = boxesCache.get(pos).id;
                }
            });
        });
    }

    private void createNewBoxInline() {
        String name = etNewBoxName.getText() != null ? etNewBoxName.getText().toString().trim() : "";
        if (name.isEmpty()) {
            etNewBoxName.setError(getString(R.string.err_required));
            return;
        }
        boolean isBank = toggleNewBoxType.getCheckedButtonId() == R.id.btnNewBoxBank;

        // P1-11: منع تكرار اسم الصندوق
        for (com.hpp.accountantpro.data.entities.Box b0 : boxesCache) {
            if (b0 != null && b0.name != null && b0.name.trim().equalsIgnoreCase(name)) {
                etNewBoxName.setError(getString(R.string.err_box_name_duplicate));
                return;
            }
        }
        btnCreateBoxNow.setEnabled(false);

        AppExecutors.get().io().execute(() -> {
            try {
                final String[] createdBoxId = {null};
                db.runInTransaction(() -> {
                    String parentCode = isBank ? AccountConstants.CODE_BANKS : AccountConstants.CODE_CASH_BOXES;
                    Account parent = db.accountDao().getAccountByCodeSync(parentCode);
                    String linkedAccountId = parent != null ? parent.id : null;

                    if (parent != null) {
                        // إنشاء حساب فرعي مستقل للصندوق/البنك الجديد حتى يظهر رصيده منفصلاً بدقة في القيود
                        if (parent.isLeaf) {
                            parent.isLeaf = false;
                            parent.isSynced = false;
                            parent.updatedAt = System.currentTimeMillis();
                            db.accountDao().update(parent);
                        }
                        // P1-11: توليد الرمز عبر nextRank4Code لمنع التصادم
                        String nextCode = com.hpp.accountantpro.data.AppDatabase.nextRank4Code(
                                db.accountDao(), parent.code, parent.code);
                        Account boxAcc = new Account(
                                name,
                                nextCode,
                                AccountType.ASSET.name(),
                                AccountNature.DEBIT.name(),
                                parent.level + 1,
                                true,
                                parent.id
                        );
                        db.accountDao().insert(boxAcc);
                        linkedAccountId = boxAcc.id;
                    }

                    // G1-11: عملة الصندوق الجديد من القائمة (افتراضياً العملة الأساسية)
                    com.hpp.accountantpro.data.entities.Currency base = db.currencyDao().getBaseCurrencySync();
                    String chosenCurrencyId = selectedNewBoxCurrencyId;
                    if (chosenCurrencyId == null || db.currencyDao().getCurrencyByIdSync(chosenCurrencyId) == null) {
                        chosenCurrencyId = base != null ? base.id : null;
                    }
                    Box box = new Box();
                    box.name = name;
                    box.currencyId = chosenCurrencyId;
                    box.accountId = linkedAccountId;
                    box.balance = 0.0;
                    box.isSynced = false;
                    box.updatedAt = System.currentTimeMillis();
                    db.boxDao().insert(box);
                    createdBoxId[0] = box.id;
                });

                // G1-17: مزامنة سحابية فورية باستخدام appContext الملتقط على خيط الواجهة (آمن حتى لو أُغلقت الشاشة)
                if (appContext != null) {
                    com.hpp.accountantpro.sync.SyncManager.triggerSync(appContext);
                }

                if (!isAdded()) return;
                androidx.fragment.app.FragmentActivity activity = getActivity();
                if (activity == null) return;
                activity.runOnUiThread(() -> {
                    if (!isAdded()) return;
                    btnCreateBoxNow.setEnabled(true);
                    etNewBoxName.setText("");
                    cardNewBoxForm.setVisibility(View.GONE);
                    if (createdBoxId[0] != null) {
                        toBoxId = createdBoxId[0];
                        refreshBoxDropdowns();
                    }
                    android.content.Context toastCtx = appContext != null ? appContext : getContext();
                    if (toastCtx != null) {
                        Toast.makeText(toastCtx, R.string.msg_box_created, Toast.LENGTH_SHORT).show();
                    }
                });
            } catch (Exception e) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    btnCreateBoxNow.setEnabled(true);
                    Toast.makeText(requireContext(),
                            getString(R.string.err_generic, e.getMessage() != null ? e.getMessage() : "Error"),
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void updateBalanceWarning() {
        double amount = parseDoubleSafe(etTransferAmount.getText() != null ? etTransferAmount.getText().toString() : "");
        if (amount > 0 && amount > fromBoxBalance) {
            Box fromBox = null;
            if (fromBoxId != null) {
                for (Box b : boxesCache) {
                    if (b != null && fromBoxId.equals(b.id)) { fromBox = b; break; }
                }
            }
            String sym = boxCurrencySymbol(fromBox);
            tvTransferWarning.setVisibility(View.VISIBLE);
            tvTransferWarning.setText(getString(R.string.warn_exceeds_box_balance,
                    UIHelper.formatCurrency(fromBoxBalance) + (sym.isEmpty() ? "" : " " + sym)));
        } else {
            tvTransferWarning.setVisibility(View.GONE);
        }
    }

    private void executeTransfer() {
        if (currentUser != null && !currentUser.isSuperAdmin && !currentUser.canTransferBoxes) {
            Toast.makeText(requireContext(), R.string.err_no_transfer_permission, Toast.LENGTH_SHORT).show();
            return;
        }
        if (boxesCache.size() < 2) {
            Toast.makeText(requireContext(), R.string.err_need_two_boxes, Toast.LENGTH_SHORT).show();
            cardNewBoxForm.setVisibility(View.VISIBLE);
            return;
        }
        if (fromBoxId == null || toBoxId == null) {
            Toast.makeText(requireContext(), R.string.err_select_box, Toast.LENGTH_SHORT).show();
            return;
        }
        if (fromBoxId.equals(toBoxId)) {
            Toast.makeText(requireContext(), R.string.err_same_box_transfer, Toast.LENGTH_SHORT).show();
            return;
        }

        double amount = parseDoubleSafe(etTransferAmount.getText() != null ? etTransferAmount.getText().toString() : "");
        if (amount <= 0) {
            tilTransferAmount.setError(getString(R.string.err_invalid_amount));
            return;
        }
        tilTransferAmount.setError(null);

        final String note = etTransferNote.getText() != null ? etTransferNote.getText().toString().trim() : "";
        final String userId = currentUser != null ? currentUser.id : null;
        final String userName = currentUser != null ? currentUser.fullName : "System";

        btnExecuteTransfer.setEnabled(false);

        AppExecutors.get().io().execute(() -> {
            try {
                final String[] entryNum = {""};
                db.runInTransaction(() -> {
                    AccountingEngine engine = new AccountingEngine(appContext, db);
                    JournalEntry je = engine.postBoxTransferSync(fromBoxId, toBoxId, amount, note, userId, userName);
                    entryNum[0] = je.entryNumber != null ? je.entryNumber : "";
                });

                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    Toast.makeText(requireContext(),
                            getString(R.string.msg_transfer_posted_fmt, entryNum[0]),
                            Toast.LENGTH_LONG).show();
                    if (listener != null) listener.onTransferCompleted();
                    dismiss();
                });
            } catch (Exception e) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    btnExecuteTransfer.setEnabled(true);
                    Toast.makeText(requireContext(),
                            getString(R.string.err_generic, e.getMessage() != null ? e.getMessage() : "Error"),
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private double parseDoubleSafe(String raw) {
        if (raw == null || raw.trim().isEmpty()) return 0.0;
        try {
            return com.hpp.accountantpro.utils.NumericInputHelper.parseDouble(raw.trim(), 0.0);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }
}
