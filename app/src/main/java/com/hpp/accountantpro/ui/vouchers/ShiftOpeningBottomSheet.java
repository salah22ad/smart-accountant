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

    private void loadBoxes() {
        AppExecutors.get().io().execute(() -> {
            List<Box> boxes = db.boxDao().getAllActiveBoxesSync();
            if (!isAdded() || getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                boxesCache = com.hpp.accountantpro.utils.DrawerPolicy.visible(currentUser, boxes);
                List<String> labels = new ArrayList<>();
                int defaultIdx = 0;
                String prefBoxId = currentUser != null && currentUser.defaultBoxId != null ? currentUser.defaultBoxId : "";
                for (int i = 0; i < boxesCache.size(); i++) {
                    Box b = boxesCache.get(i);
                    labels.add(b.name + " (" + UIHelper.formatCurrency(b.balance) + ")");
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
        String raw = etOpeningAmount.getText() != null ? etOpeningAmount.getText().toString().trim() : "";
        double openingAmt = NumericInputHelper.parseDouble(raw, -1.0);
        if (!Double.isFinite(openingAmt) || openingAmt < 0.0) {
            tilOpeningAmount.setError(getString(R.string.err_invalid_amount));
            return;
        }
        tilOpeningAmount.setError(null);

        final String notes = etOpeningNotes.getText() != null ? etOpeningNotes.getText().toString().trim() : "";
        final String uid = currentUser != null ? currentUser.id : "";
        final String uName = currentUser != null && currentUser.fullName != null ? currentUser.fullName : "Cashier";

        btnConfirmOpenShift.setEnabled(false);
        AppExecutors.get().io().execute(() -> {
            long now = System.currentTimeMillis();
            CashShift shift = new CashShift();
            shift.shiftNumber = "SHF-" + new SimpleDateFormat("yyMMdd-HHmm", Locale.US).format(new Date(now));
            shift.userId = uid;
            shift.userName = uName;
            shift.boxId = selectedBox.id;
            shift.openingBalance = openingAmt;
            shift.status = CashShift.STATUS_OPEN;
            shift.openedAt = now;
            shift.notes = notes.isEmpty() ? null : notes;
            shift.isSynced = false;
            shift.updatedAt = now;
            db.shiftDao().insert(shift);

            if (!isAdded() || getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                Toast.makeText(requireContext(), "تم فتح الوردية بنجاح: " + shift.shiftNumber, Toast.LENGTH_SHORT).show();
                if (listener != null) listener.onShiftOpened(shift);
                dismissAllowingStateLoss();
            });
        });
    }
}
