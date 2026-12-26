package com.hpp.accountantpro.ui.vouchers;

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
import androidx.core.content.ContextCompat;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.accounting.AccountingEngine;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.AccountDao;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.entities.Voucher;
import com.hpp.accountantpro.data.enums.AccountNature;
import com.hpp.accountantpro.data.enums.AccountType;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.AccountConstants;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.UIHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.Executors;

/**
 * شيت المصروف التشغيلي السريع (Sheet-First — Android 17 Material 3 Expressive).
 * يتيح تسجيل المصروفات اليومية (إيجار، كهرباء، رواتب، نقل، صيانة، أو أي حساب مصروف آخر)
 * بضغطة واحدة مع توليد قيد مزدوج متوازن (من حـ/ المصروف إلى حـ/ الصندوق) وتحديث الأرصدة لحظياً.
 */
public class QuickExpenseBottomSheet extends ExpressiveBottomSheetDialogFragment {

    public interface OnExpensePostedListener {
        void onExpensePosted();
    }

    private static final String CODE_SALARIES = "5201";
    private static final String CODE_RENT = "5202";
    private static final String CODE_UTILITIES = "5203";
    private static final String CODE_TRANSPORT = "5204";
    private static final String CODE_MAINTENANCE = "5205";
    private static final String CODE_OTHER = "OTHER";

    private OnExpensePostedListener postedListener;
    private AppDatabase db;
    private PrefsManager prefs;
    private User currentUser;

    private String selectedCategoryCode = CODE_RENT;
    private String selectedBoxId = null;
    private double selectedBoxBalance = 0.0;
    private String selectedCustomAccountId = null;

    private List<Box> boxesCache = new ArrayList<>();
    private List<Account> expenseAccountsCache = new ArrayList<>();
    private final java.util.Map<String, com.hpp.accountantpro.data.entities.Currency> currencyMap = new java.util.HashMap<>();
    private java.util.concurrent.ExecutorService executor;

    private java.util.concurrent.ExecutorService getExecutor() {
        if (executor == null || executor.isShutdown()) {
            executor = Executors.newSingleThreadExecutor();
        }
        return executor;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (executor != null) executor.shutdown();
    }

    private MaterialCardView cardExpRent, cardExpUtilities, cardExpSalaries, cardExpTransport, cardExpMaintenance, cardExpOther;
    private TextInputLayout tilCustomExpenseAccount, tilExpenseAmount;
    private AutoCompleteTextView actCustomExpenseAccount, actExpenseBox;
    private TextInputEditText etExpenseAmount, etExpenseNote;
    private TextView tvExpenseBoxWarning;
    private MaterialButton btnSaveExpense;

    public static QuickExpenseBottomSheet newInstance() {
        return new QuickExpenseBottomSheet();
    }

    public void setOnExpensePostedListener(@Nullable OnExpensePostedListener listener) {
        this.postedListener = listener;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_quick_expense;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        db = AppDatabase.getDatabase(requireContext());
        prefs = PrefsManager.getInstance(requireContext());
        currentUser = SessionManager.getInstance(requireContext()).getCurrentUser();

        cardExpRent = view.findViewById(R.id.cardExpRent);
        cardExpUtilities = view.findViewById(R.id.cardExpUtilities);
        cardExpSalaries = view.findViewById(R.id.cardExpSalaries);
        cardExpTransport = view.findViewById(R.id.cardExpTransport);
        cardExpMaintenance = view.findViewById(R.id.cardExpMaintenance);
        cardExpOther = view.findViewById(R.id.cardExpOther);
        tilCustomExpenseAccount = view.findViewById(R.id.tilCustomExpenseAccount);
        tilExpenseAmount = view.findViewById(R.id.tilExpenseAmount);
        actCustomExpenseAccount = view.findViewById(R.id.actCustomExpenseAccount);
        actExpenseBox = view.findViewById(R.id.actExpenseBox);
        etExpenseAmount = view.findViewById(R.id.etExpenseAmount);
        etExpenseNote = view.findViewById(R.id.etExpenseNote);
        tvExpenseBoxWarning = view.findViewById(R.id.tvExpenseBoxWarning);
        btnSaveExpense = view.findViewById(R.id.btnSaveExpense);
        ImageButton btnClose = view.findViewById(R.id.btnCloseExpenseSheet);

        btnClose.setOnClickListener(v -> dismiss());

        cardExpRent.setOnClickListener(v -> selectCategory(CODE_RENT));
        cardExpUtilities.setOnClickListener(v -> selectCategory(CODE_UTILITIES));
        cardExpSalaries.setOnClickListener(v -> selectCategory(CODE_SALARIES));
        cardExpTransport.setOnClickListener(v -> selectCategory(CODE_TRANSPORT));
        cardExpMaintenance.setOnClickListener(v -> selectCategory(CODE_MAINTENANCE));
        cardExpOther.setOnClickListener(v -> selectCategory(CODE_OTHER));

        selectCategory(CODE_RENT);

        etExpenseAmount.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                checkBoxBalanceWarning();
            }
        });

        actCustomExpenseAccount.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                selectedCustomAccountId = null;
            }
        });
        observeBoxesAndExpenseAccounts();
        btnSaveExpense.setOnClickListener(v -> com.hpp.accountantpro.utils.ShiftGuard.ensureOpenShift(requireActivity(), this::submitExpense));
    }

    private void selectCategory(String code) {
        selectedCategoryCode = code;
        MaterialCardView[] cards = {
                cardExpRent, cardExpUtilities, cardExpSalaries,
                cardExpTransport, cardExpMaintenance, cardExpOther
        };
        String[] codes = {
                CODE_RENT, CODE_UTILITIES, CODE_SALARIES,
                CODE_TRANSPORT, CODE_MAINTENANCE, CODE_OTHER
        };

        int roseBg = ContextCompat.getColor(requireContext(), R.color.pastel_rose_bg);
        int coral = ContextCompat.getColor(requireContext(), R.color.error_color);
        int neutralBg = ContextCompat.getColor(requireContext(), R.color.colorSurfaceVariant);
        int strokeMuted = ContextCompat.getColor(requireContext(), R.color.card_stroke_color);

        for (int i = 0; i < cards.length; i++) {
            boolean sel = codes[i].equals(code);
            cards[i].setCardBackgroundColor(sel ? roseBg : neutralBg);
            cards[i].setStrokeColor(sel ? coral : strokeMuted);
            cards[i].setStrokeWidth(sel ? dp(1.5f) : dp(1f));
        }

        tilCustomExpenseAccount.setVisibility(CODE_OTHER.equals(code) ? View.VISIBLE : View.GONE);
    }

    private void observeBoxesAndExpenseAccounts() {
        com.hpp.accountantpro.data.AppRepository.getInstance(requireActivity().getApplication())
                .getAllCurrencies().observe(getViewLifecycleOwner(), currencies -> {
                    currencyMap.clear();
                    if (currencies != null) {
                        for (com.hpp.accountantpro.data.entities.Currency c : currencies) {
                            if (c != null && c.id != null) currencyMap.put(c.id, c);
                        }
                    }
                    if (!boxesCache.isEmpty()) refreshExpenseBoxesDropdown();
                });

        db.boxDao().getAllBoxes().observe(getViewLifecycleOwner(), boxes -> {
            boxesCache = com.hpp.accountantpro.utils.DrawerPolicy.visible(currentUser, boxes);
            refreshExpenseBoxesDropdown();
            actExpenseBox.setOnItemClickListener((parent, v, pos, id) -> {
                if (pos >= 0 && pos < boxesCache.size()) {
                    Box b = boxesCache.get(pos);
                    selectedBoxId = b.id;
                    selectedBoxBalance = b.balance;
                    checkBoxBalanceWarning();
                }
            });
        });

        db.accountDao().getAllAccounts().observe(getViewLifecycleOwner(), allAccounts -> {
            expenseAccountsCache.clear();
            if (allAccounts != null) {
                java.util.Map<String, Account> byId = new java.util.HashMap<>();
                for (Account a : allAccounts) {
                    if (a != null && a.id != null) byId.put(a.id, a);
                }
                for (Account a : allAccounts) {
                    if (a != null && !a.isDeleted && a.isActive && a.isLeaf
                            && AccountType.EXPENSE.name().equals(a.type)
                            && !com.hpp.accountantpro.utils.SapAccountGuard.isUnderControlGroup(a, byId, AccountConstants.CODE_COGS)) {
                        expenseAccountsCache.add(a);
                    }
                }
            }
            ArrayAdapter<Account> adapter = new ArrayAdapter<>(requireContext(),
                    android.R.layout.simple_dropdown_item_1line, expenseAccountsCache);
            actCustomExpenseAccount.setAdapter(adapter);
            actCustomExpenseAccount.setOnItemClickListener((parent, v, pos, id) -> {
                Account a = adapter.getItem(pos);
                if (a != null) selectedCustomAccountId = a.id;
            });
        });
    }

    private String boxCurrencySymbol(@androidx.annotation.Nullable Box box) {
        if (box != null && box.currencyId != null) {
            com.hpp.accountantpro.data.entities.Currency c = currencyMap.get(box.currencyId);
            if (c != null) {
                return (c.symbol != null && !c.symbol.isEmpty()) ? c.symbol : (c.code != null ? c.code : "");
            }
        }
        return prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");
    }

    private void refreshExpenseBoxesDropdown() {
        if (!isAdded() || getContext() == null) return;
        List<String> names = new ArrayList<>();
        for (Box b : boxesCache) {
            String sym = boxCurrencySymbol(b);
            names.add(b.name + " (" + UIHelper.formatCurrency(b.balance) + (sym.isEmpty() ? "" : " " + sym) + ")");
        }
        actExpenseBox.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, names));
        int matchedIdx = -1;
        if (selectedBoxId != null) {
            for (int i = 0; i < boxesCache.size(); i++) {
                if (selectedBoxId.equals(boxesCache.get(i).id)) {
                    matchedIdx = i;
                    break;
                }
            }
            if (matchedIdx == -1) selectedBoxId = null;
        }
        if (!boxesCache.isEmpty() && selectedBoxId == null) {
            Box preferred = resolvePreferredBox(boxesCache);
            selectedBoxId = preferred.id;
            selectedBoxBalance = preferred.balance;
            int idx = boxesCache.indexOf(preferred);
            actExpenseBox.setText(idx >= 0 ? names.get(idx) : preferred.name, false);
        } else if (matchedIdx >= 0) {
            selectedBoxBalance = boxesCache.get(matchedIdx).balance;
            actExpenseBox.setText(names.get(matchedIdx), false);
        }
        checkBoxBalanceWarning();
    }

    private Box resolvePreferredBox(List<Box> list) {
        if (currentUser != null && currentUser.defaultBoxId != null && !currentUser.defaultBoxId.trim().isEmpty()) {
            for (Box b : list) {
                if (currentUser.defaultBoxId.equals(b.id)) return b;
            }
        }
        String prefBoxId = prefs.getString(PrefsManager.KEY_DEFAULT_BOX_ID, "");
        if (prefBoxId != null && !prefBoxId.trim().isEmpty()) {
            for (Box b : list) {
                if (prefBoxId.equals(b.id)) return b;
            }
        }
        return list.get(0);
    }

    private void checkBoxBalanceWarning() {
        double amount = parseDoubleSafe(etExpenseAmount.getText() != null ? etExpenseAmount.getText().toString() : "");
        if (amount > 0 && amount > selectedBoxBalance) {
            tvExpenseBoxWarning.setVisibility(View.VISIBLE);
            Box currentBox = null;
            for (Box b : boxesCache) {
                if (selectedBoxId != null && selectedBoxId.equals(b.id)) {
                    currentBox = b;
                    break;
                }
            }
            String sym = boxCurrencySymbol(currentBox);
            tvExpenseBoxWarning.setText(getString(R.string.warn_exceeds_box_balance,
                    UIHelper.formatCurrency(selectedBoxBalance) + (sym.isEmpty() ? "" : " " + sym)));
        } else {
            tvExpenseBoxWarning.setVisibility(View.GONE);
        }
    }

    private void submitExpense() {
        if (currentUser != null && !currentUser.isSuperAdmin
                && !currentUser.canAddExpense && !currentUser.canCreatePayment) {
            Toast.makeText(requireContext(), R.string.err_no_expense_permission, Toast.LENGTH_SHORT).show();
            return;
        }

        double amount = parseDoubleSafe(etExpenseAmount.getText() != null ? etExpenseAmount.getText().toString() : "");
        if (amount <= 0) {
            tilExpenseAmount.setError(getString(R.string.err_invalid_amount));
            return;
        }
        tilExpenseAmount.setError(null);

        if (selectedBoxId == null) {
            Toast.makeText(requireContext(), R.string.err_select_box, Toast.LENGTH_SHORT).show();
            return;
        }

        if (CODE_OTHER.equals(selectedCategoryCode) && selectedCustomAccountId == null) {
            String typed = actCustomExpenseAccount.getText() != null ? actCustomExpenseAccount.getText().toString().trim() : "";
            if (!typed.isEmpty()) {
                for (Account a : expenseAccountsCache) {
                    if (a != null && (typed.equalsIgnoreCase(a.name) || typed.equalsIgnoreCase(a.toString()))) {
                        selectedCustomAccountId = a.id;
                        break;
                    }
                }
            }
        }
        if (CODE_OTHER.equals(selectedCategoryCode) && selectedCustomAccountId == null) {
            Toast.makeText(requireContext(), R.string.expense_select_account_hint, Toast.LENGTH_SHORT).show();
            return;
        }

        final String categoryLabel = getCategoryLabel(selectedCategoryCode);
        final String note = etExpenseNote.getText() != null ? etExpenseNote.getText().toString().trim() : "";
        final String finalDesc = note.isEmpty() ? categoryLabel : (categoryLabel + " — " + note);
        final String userId = currentUser != null ? currentUser.id : null;
        final String userName = currentUser != null ? currentUser.fullName : "System";

        final android.content.Context appCtx = requireContext().getApplicationContext();
        final android.app.Activity host = getActivity();
        btnSaveExpense.setEnabled(false);

        getExecutor().execute(() -> {
            try {
                final String[] resolvedCategoryTitle = {categoryLabel};
                db.runInTransaction(() -> {
                    String expenseAccountId;
                    if (CODE_OTHER.equals(selectedCategoryCode)) {
                        Account acc = db.accountDao().getAccountByIdSync(selectedCustomAccountId);
                        java.util.List<Account> allNow = db.accountDao().getAllAccountsFullSync();
                        java.util.Map<String, Account> byIdNow = new java.util.HashMap<>();
                        if (allNow != null) {
                            for (Account x : allNow) {
                                if (x != null && x.id != null) byIdNow.put(x.id, x);
                            }
                        }
                        if (acc == null || acc.isDeleted || !acc.isActive || !acc.isLeaf
                                || !AccountType.EXPENSE.name().equals(acc.type)
                                || com.hpp.accountantpro.utils.SapAccountGuard.isUnderControlGroup(acc, byIdNow, AccountConstants.CODE_COGS)) {
                            throw new IllegalStateException(appCtx.getString(R.string.expense_select_account_hint));
                        }
                        expenseAccountId = acc.id;
                        if (acc.name != null) resolvedCategoryTitle[0] = acc.name;
                    } else {
                        expenseAccountId = ensureExpenseAccountSync(selectedCategoryCode, categoryLabel);
                    }

                    String baseSym = prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");
                    String boxSym = baseSym;
                    double exRate = 1.0;
                    Box selectedBox = (selectedBoxId != null)
                            ? db.boxDao().getBoxByIdSync(selectedBoxId) : null;
                    if (selectedBox != null && selectedBox.currencyId != null && !selectedBox.currencyId.isEmpty()) {
                        com.hpp.accountantpro.data.entities.Currency cur = db.currencyDao().getCurrencyByIdSync(selectedBox.currencyId);
                        if (cur != null) {
                            if (cur.symbol != null && !cur.symbol.isEmpty()) boxSym = cur.symbol;
                            else if (cur.code != null && !cur.code.isEmpty()) boxSym = cur.code;
                            if (!cur.isBaseCurrency && cur.exchangeRate > 0.0)
                                exRate = cur.exchangeRate;
                        }
                    }

                    Voucher voucher = new Voucher();
                    voucher.type = "PAYMENT";
                    voucher.currencyAmount = amount;
                    voucher.exchangeRate = exRate;
                    voucher.amount = Math.round(amount * exRate * 100.0) / 100.0;
                    voucher.currencySymbol = boxSym;
                    voucher.boxId = selectedBoxId;
                    voucher.accountId = expenseAccountId;
                    voucher.partnerId = null;
                    voucher.userId = userId;
                    voucher.description = finalDesc;
                    voucher.voucherNumber = null;

                    AccountingEngine engine = new AccountingEngine(appCtx, db);
                    engine.postVoucherSync(voucher, userName);
                });

                if (host == null || host.isFinishing() || host.isDestroyed()) return;
                host.runOnUiThread(() -> {
                    if (!isAdded() || getContext() == null) return;
                    Toast.makeText(getContext(),
                            getString(R.string.msg_expense_posted_fmt, resolvedCategoryTitle[0]),
                            Toast.LENGTH_SHORT).show();
                    if (postedListener != null) postedListener.onExpensePosted();
                    dismissAllowingStateLoss();
                });
            } catch (IllegalStateException e) {
                if (e.getCause() instanceof com.hpp.accountantpro.utils.UsageLimitExceededException) {
                    showUsageLimitError(e);
                    return;
                }
                throw e;
            } catch (Exception e) {
                if (host == null || host.isFinishing() || host.isDestroyed()) return;
                host.runOnUiThread(() -> {
                    if (!isAdded() || getContext() == null) return;
                    btnSaveExpense.setEnabled(true);
                    Toast.makeText(getContext(),
                            getString(R.string.err_generic, e.getMessage() != null ? e.getMessage() : "Error"),
                            Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    /**
     * يضمن وجود حساب المصروف التشغيلي القياسي (مثل 5204 نقل أو 5205 صيانة) تحت بند المصروفات الإدارية (52).
     */
    private String ensureExpenseAccountSync(String code, String name) {
        AccountDao dao = db.accountDao();
        Account existing = dao.getAccountByCodeSync(code);
        if (existing != null && existing.isLeaf && existing.level == 4 && !existing.isDeleted)
            return existing.id;
        String leafCode = code.length() > 4 ? code : code + "01";
        Account category = existing;
        if (category != null && category.isLeaf) {
            if (dao.countJournalLinesForAccountSync(category.id) > 0) {
                throw new IllegalStateException("Expense account " + code + " has ledger history; rank-four conversion requires a clean development database.");
            }
            category.isLeaf = false;
            category.updatedAt = System.currentTimeMillis();
            category.isSynced = false;
            dao.update(category);
        }
        if (category == null) {
            Account parent = dao.getAccountByCodeSync("52");
            if (parent == null) parent = dao.getAccountByCodeSync(AccountConstants.CODE_EXPENSES);
            if (parent == null)
                throw new IllegalStateException("Missing expense parent account 52/5");
            category = new Account(name, code, AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 3, false, parent.id);
            dao.insert(category);
        }
        if (!category.isLeaf && category.level < 3) {
            throw new IllegalStateException("Expense category must be a level-three group: " + code);
        }
        Account leaf = dao.getAccountByCodeSync(leafCode);
        if (leaf != null) {
            if (leaf.isLeaf && leaf.level == 4 && !leaf.isDeleted) return leaf.id;
            throw new IllegalStateException("Expense posting account is not a rank-four leaf: " + leafCode);
        }
        Account created = new Account(name, leafCode, AccountType.EXPENSE.name(), AccountNature.DEBIT.name(), 4, true, category.id);
        dao.insert(created);
        return created.id;
    }

    private String getCategoryLabel(String code) {
        switch (code) {
            case CODE_RENT:
                return getString(R.string.expense_cat_rent);
            case CODE_UTILITIES:
                return getString(R.string.expense_cat_utilities);
            case CODE_SALARIES:
                return getString(R.string.expense_cat_salaries);
            case CODE_TRANSPORT:
                return getString(R.string.expense_cat_transport);
            case CODE_MAINTENANCE:
                return getString(R.string.expense_cat_maintenance);
            default:
                return getString(R.string.expense_cat_other);
        }
    }

    private double parseDoubleSafe(String raw) {
        if (raw == null || raw.trim().isEmpty()) return 0.0;
        try {
            return com.hpp.accountantpro.utils.NumericInputHelper.parseDouble(raw.trim(), 0.0);
        } catch (NumberFormatException e) {
            return 0.0;
        }
    }

    private int dp(float val) {
        return Math.round(val * getResources().getDisplayMetrics().density);
    }

    private void showUsageLimitError(Exception e) {
        String message = e.getMessage();
        if (message == null) message = "تم الوصول إلى حد الاستخدام";

        // new androidx.appcompat.app.AlertDialog.Builder(this)
        new androidx.appcompat.app.AlertDialog.Builder(requireContext())

                .setTitle(getString(R.string.caution))
                .setMessage(message)
                .setPositiveButton(getString(R.string.ok), (dialog, which) -> dialog.dismiss())
                .setCancelable(false)
                .show();
    }

}
