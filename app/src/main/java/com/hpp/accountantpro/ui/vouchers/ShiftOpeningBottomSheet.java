package com.hpp.accountantpro.ui.vouchers;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.CashShift;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.AppExecutors;
import com.hpp.accountantpro.utils.AppFontHelper;
import com.hpp.accountantpro.utils.NumericInputHelper;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.UIHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ShiftOpeningBottomSheet extends ExpressiveBottomSheetDialogFragment {

    public interface OnShiftOpenedListener {
        void onShiftOpened(@NonNull CashShift shift);
    }

    private OnShiftOpenedListener listener;
    private AppDatabase db;
    private User currentUser;

    private AutoCompleteTextView actOpeningBox;
    private TextView tvCurrentBoxBookBalance;
    private TextInputLayout tilOpeningAmount;
    private TextInputEditText etOpeningAmount, etOpeningNotes;
    private MaterialButton btnConfirmOpenShift;

    private List<Box> boxesCache = new ArrayList<>();
    private Box selectedBox;

    public static ShiftOpeningBottomSheet newInstance() {
        return new ShiftOpeningBottomSheet();
    }

    public void setOnShiftOpenedListener(@Nullable OnShiftOpenedListener listener) {
        this.listener = listener;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_shift_opening;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        // الالتزام الكامل بالكلاسات العامة للخط والأرقام الإنجليزية وفواصل الآلاف
        AppFontHelper.applyFontToViewTree(requireContext(), view);
        NumericInputHelper.applyToViewTree(requireContext(), view);

        db = AppDatabase.getDatabase(requireContext());
        currentUser = SessionManager.getInstance(requireContext()).getCurrentUser();

        actOpeningBox = view.findViewById(R.id.actOpeningBox);
        tvCurrentBoxBookBalance = view.findViewById(R.id.tvCurrentBoxBookBalance);
        tilOpeningAmount = view.findViewById(R.id.tilOpeningAmount);
        etOpeningAmount = view.findViewById(R.id.etOpeningAmount);
        etOpeningNotes = view.findViewById(R.id.etOpeningNotes);
        btnConfirmOpenShift = view.findViewById(R.id.btnConfirmOpenShift);

        btnConfirmOpenShift.setOnClickListener(v -> confirmOpenShift());
        loadBoxes();
    }

    private final java.util.Map<com.hpp.accountantpro.data.entities.Currency, TextInputEditText> amounts = new java.util.LinkedHashMap<>();

    private void loadBoxes() {
        AppExecutors.get().io().execute(() -> {
            var currencies = db.currencyDao().getAllActiveCurrenciesSync();
            List<Box> boxes = db.boxDao().getAllActiveBoxesSync();
            if (!isAdded() || getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                boxesCache = com.hpp.accountantpro.utils.DrawerPolicy.visible(currentUser, boxes);
                if (boxesCache.isEmpty()) {
                    tvCurrentBoxBookBalance.setText("لم تتم مزامنة صندوق الموظف. راجع تعيين الصندوق لدى المدير.");
                    btnConfirmOpenShift.setEnabled(false);
                    return;
                }
                android.widget.LinearLayout group = (android.widget.LinearLayout) tilOpeningAmount.getParent();
                amounts.clear();
                for (var currency : currencies) {
                    if (currency.isBaseCurrency) {
                        tilOpeningAmount.setHint("العهدة · " + currency.code);
                        amounts.put(currency, etOpeningAmount);
                        continue;
                    }
                    TextInputLayout row = new TextInputLayout(requireContext(), null,
                            com.google.android.material.R.attr.textInputOutlinedStyle);
                    row.setHint("العهدة · " + currency.code);
                    TextInputEditText input = new TextInputEditText(row.getContext());
                    input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL);
                    input.setText("0");
                    row.addView(input, -1, -2);
                    group.addView(row, group.indexOfChild(tilOpeningAmount) + 1);
                    amounts.put(currency, input);
                }
                List<String> labels = new ArrayList<>();
                int defaultIdx = 0;
                String prefBoxId = currentUser != null && currentUser.defaultBoxId != null ? currentUser.defaultBoxId : "";
                for (int i = 0; i < boxesCache.size(); i++) {
                    Box b = boxesCache.get(i);
                    labels.add(b.name.replaceFirst(" · null$", "") + " (" + UIHelper.formatCurrency(b.balance) + ")");
                    if (b.id.equals(prefBoxId)) defaultIdx = i;
                }
                actOpeningBox.setAdapter(new ArrayAdapter<>(requireContext(),
                        android.R.layout.simple_dropdown_item_1line, labels));
                actOpeningBox.setOnItemClickListener((p, v, pos, id) -> {
                    if (pos >= 0 && pos < boxesCache.size()) selectBox(boxesCache.get(pos));
                });
                if (!boxesCache.isEmpty()) {
                    actOpeningBox.setText(labels.get(defaultIdx), false);
                    selectBox(boxesCache.get(defaultIdx));
                }
            });
        });
    }

    private void selectBox(@NonNull Box box) {
        selectedBox = box;
        tvCurrentBoxBookBalance.setText("الرصيد الدفتري الحالي: " + UIHelper.formatCurrency(box.balance));
        etOpeningAmount.setText(NumericInputHelper.formatTypingAmount(String.format(Locale.US, "%.2f", box.balance)));
    }

    private void confirmOpenShift() {
        if (selectedBox == null) {
            Toast.makeText(requireContext(), R.string.err_select_box, Toast.LENGTH_SHORT).show();
            return;
        }
        double total = 0;
        StringBuilder detail = new StringBuilder();
        if (amounts.isEmpty() || !amounts.containsValue(etOpeningAmount)) return;
        for (var item : amounts.entrySet()) {
            var currency = item.getKey();
            double value = NumericInputHelper.parseDouble(String.valueOf(item.getValue().getText()), -1);
            double rate = currency.isBaseCurrency ? 1 : currency.exchangeRate;
            if (!Double.isFinite(value) || value < 0 || (value > 0 && (!Double.isFinite(rate) || rate <= 0))) {
                item.getValue().setError(getString(R.string.err_invalid_amount));
                return;
            }
            if (value > 0) {
                total += value * rate;
                detail.append(currency.code).append(" ").append(value).append(" × ").append(rate).append("\n");
            }
        }
        if (!Double.isFinite(total) || total > Long.MAX_VALUE / 100.0) {
            tilOpeningAmount.setError(getString(R.string.err_invalid_amount));
            return;
        }
        final double openingAmt = Math.round(total * 100.0) / 100.0;
        final String notes = detail.toString() + etOpeningNotes.getText();
        final String drawerId = selectedBox.id;
        if (openingAmt > 0 && Math.abs(selectedBox.balance) < 0.005
                && com.hpp.accountantpro.utils.DrawerPolicy.dedicated(currentUser) && currentUser.requireShiftOpening) {
            new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.float_title)
                    .setMessage(getString(R.string.float_confirm, UIHelper.formatCurrency(openingAmt)))
                    .setNegativeButton(android.R.string.cancel,null)
                    .setPositiveButton(R.string.float_received, (dialog,which) ->
                            saveOpening(drawerId,openingAmt,notes,true))
                    .show();
            return;
        }
        saveOpening(drawerId,openingAmt,notes,false);
    }

    private void saveOpening(String drawerId, double openingAmt, String notes, boolean confirmed) {
        final String uid = currentUser != null ? currentUser.id : "";
        final String uName = currentUser != null && currentUser.fullName != null ? currentUser.fullName : "Cashier";

        btnConfirmOpenShift.setEnabled(false);
        AppExecutors.get().io().execute(() -> {
            long now = System.currentTimeMillis();
            CashShift shift = new CashShift();
            shift.shiftNumber = "SHF-" + new SimpleDateFormat("yyMMdd-HHmm", Locale.US).format(new Date(now));
            shift.userId = uid;
            shift.userName = uName;
            shift.boxId = drawerId;
            shift.openingBalance = openingAmt;
            shift.status = CashShift.STATUS_OPEN;
            shift.openedAt = now;
            shift.notes = notes.isEmpty() ? null : notes;
            shift.isSynced = false;
            shift.updatedAt = now;
            try {
                db.runInTransaction(() -> {
                    if (db.shiftDao().getOpenShiftForUserSync(uid) != null
                            || db.shiftDao().getOpenShiftForBoxSync(drawerId) != null)
                        throw new IllegalStateException("توجد وردية مفتوحة بالفعل");
                    com.hpp.accountantpro.accounting.ShiftAccountingHelper.receiveOpeningFloat(
                            db,shift,currentUser,confirmed);
                    db.shiftDao().insert(shift);
                });
            } catch (RuntimeException ex) {
                if (getActivity() != null) requireActivity().runOnUiThread(() -> {
                    if (!isAdded()) return;
                    btnConfirmOpenShift.setEnabled(true);
                    Toast.makeText(requireContext(), ex.getMessage(), Toast.LENGTH_LONG).show();
                });
                return;
            }

            if (!isAdded() || getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                Toast.makeText(requireContext(), "تم فتح الوردية بنجاح: " + shift.shiftNumber, Toast.LENGTH_SHORT).show();
                com.hpp.accountantpro.sync.SyncManager.triggerSync(requireContext());
                if (listener != null) listener.onShiftOpened(shift);
                dismissAllowingStateLoss();
            });
        });
    }
}
