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
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) { checkBoxBalanceWarning(); }
        });

        observeBoxesAndExpenseAccounts();
        btnSaveExpense.setOnClickListener(v -> submitExpense());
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
        db.boxDao().getAllBoxes().observe(getViewLifecycleOwner(), boxes -> {
            boxesCache = boxes != null ? boxes : new ArrayList<>();
            List<String> names = new ArrayList<>();
            for (Box b : boxesCache) {
                names.add(b.name + " (" + UIHelper.formatCurrency(b.balance, prefs) + ")");
            }
            actExpenseBox.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, names));
            if (!boxesCache.isEmpty() && selectedBoxId == null) {
                Box preferred = resolvePreferredBox(boxesCache);
                selectedBoxId = preferred.id;
                selectedBoxBalance = preferred.balance;
                int idx = boxesCache.indexOf(preferred);
                actExpenseBox.setText(idx >= 0 ? names.get(idx) : preferred.name, false);
                checkBoxBalanceWarning();
            }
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
                for (Account a : allAccounts) {
                    if (a.isLeaf && AccountType.EXPENSE.name().equals(a.type)
                            && !AccountConstants.CODE_COGS.equals(a.code)) {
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

    private Box resolvePreferredBox(List<Box> list) {
        if (currentUser != null && currentUser.defaultBoxId != null) {
            for (Box b : list) {
                if (currentUser.defaultBoxId.equals(b.id)) return b;
            }
        }
        return list.get(0);
    }

    private void checkBoxBalanceWarning() {
        double amount = parseDoubleSafe(etExpenseAmount.getText() != null ? etExpenseAmount.getText().toString() : "");
        if (amount > 0 && amount > selectedBoxBalance) {
            tvExpenseBoxWarning.setVisibility(View.VISIBLE);
            tvExpenseBoxWarning.setText(getString(R.string.warn_exceeds_box_balance,
                    UIHelper.formatCurrency(selectedBoxBalance, prefs)));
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
            Toast.makeText(requireContext(), R.string.expense_select_account_hint, Toast.LENGTH_SHORT).show();
            return;
        }

        final String categoryLabel = getCategoryLabel(selectedCategoryCode);
        final String note = etExpenseNote.getText() != null ? etExpenseNote.getText().toString().trim() : "";
        final String finalDesc = note.isEmpty() ? categoryLabel : (categoryLabel + " — " + note);
        final String userId = currentUser != null ? currentUser.id : null;
        final String userName = currentUser != null ? currentUser.fullName : "System";

        btnSaveExpense.setEnabled(false);

        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                final String[] resolvedCategoryTitle = {categoryLabel};
                db.runInTransaction(() -> {
                    String expenseAccountId;
                    if (CODE_OTHER.equals(selectedCategoryCode)) {
                        expenseAccountId = selectedCustomAccountId;
                        Account acc = db.accountDao().getAccountByIdSync(expenseAccountId);
                        if (acc != null && acc.name != null) resolvedCategoryTitle[0] = acc.name;
                    } else {
                        expenseAccountId = ensureExpenseAccountSync(selectedCategoryCode, categoryLabel);
                    }

                    String baseSym = prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, "");
                    String boxSym = baseSym;
                    double exRate = 1.0;
                    com.hpp.accountantpro.data.entities.Box selectedBox = (selectedBoxId != null)
                            ? db.boxDao().getBoxByIdSync(selectedBoxId) : null;
                    if (selectedBox != null && selectedBox.currencyId != null && !selectedBox.currencyId.isEmpty()) {
                        com.hpp.accountantpro.data.entities.Currency cur = db.currencyDao().getCurrencyByIdSync(selectedBox.currencyId);
                        if (cur != null) {
                            if (cur.symbol != null && !cur.symbol.isEmpty()) boxSym = cur.symbol;
                            if (!cur.isBaseCurrency && cur.exchangeRate > 0.0) exRate = cur.exchangeRate;
                        }
                    }

                    Voucher voucher = new Voucher();
                    voucher.type = "PAYMENT";
                    voucher.currencyAmount = amount;
                    voucher.exchangeRate = exRate;
                    voucher.amount = amount * exRate;
                    voucher.currencySymbol = boxSym;
                    voucher.boxId = selectedBoxId;
                    voucher.accountId = expenseAccountId;
                    voucher.partnerId = null;
                    voucher.userId = userId;
                    voucher.description = finalDesc;
                    voucher.voucherNumber = null;

                    AccountingEngine engine = new AccountingEngine(requireContext(), db);
                    engine.postVoucherSync(voucher, userName);
                });

                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    Toast.makeText(requireContext(),
                            getString(R.string.msg_expense_posted_fmt, resolvedCategoryTitle[0]),
                            Toast.LENGTH_SHORT).show();
                    if (postedListener != null) postedListener.onExpensePosted();
                    dismiss();
                });
            } catch (Exception e) {
                if (!isAdded()) return;
                requireActivity().runOnUiThread(() -> {
                    btnSaveExpense.setEnabled(true);
                    Toast.makeText(requireContext(),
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
        if (existing != null) return existing.id;

        Account parent = dao.getAccountByCodeSync("52");
        if (parent == null) {
            parent = dao.getAccountByCodeSync(AccountConstants.CODE_EXPENSES);
        }
        Account created = new Account(
                name,
                code,
                AccountType.EXPENSE.name(),
                AccountNature.DEBIT.name(),
                parent != null ? parent.level + 1 : 3,
                true,
                parent != null ? parent.id : null
        );
        dao.insert(created);
        return created.id;
    }

    private String getCategoryLabel(String code) {
        switch (code) {
            case CODE_RENT: return getString(R.string.expense_cat_rent);
            case CODE_UTILITIES: return getString(R.string.expense_cat_utilities);
            case CODE_SALARIES: return getString(R.string.expense_cat_salaries);
            case CODE_TRANSPORT: return getString(R.string.expense_cat_transport);
            case CODE_MAINTENANCE: return getString(R.string.expense_cat_maintenance);
            default: return getString(R.string.expense_cat_other);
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
}
