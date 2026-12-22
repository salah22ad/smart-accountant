package com.hpp.accountantpro.ui.reports.executive;

import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textfield.TextInputEditText;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.ui.reports.executive.ExecutiveReportsLiveBinder.PickerItem;
import com.hpp.accountantpro.utils.AppExecutors;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * شيت اختيار الحساب لكشف الحساب التفصيلي (Sheet-First — M3 Expressive).
 * بطاقات أنيقة مطابقة لشاشة دليل الحسابات: شارة الكود + الاسم + الرصيد + السهم.
 * يعرض الحسابات من الرتبة الثالثة فما فوق (level >= 3) مع بحث فوري بالاسم أو الكود.
 */
public class AccountPickerBottomSheet extends ExpressiveBottomSheetDialogFragment {

    public interface OnAccountPickListener {
        void onAccountPicked(@NonNull String accountId);
    }

    private OnAccountPickListener listener;
    private PickerAdapter adapter;
    private TextView tvEmpty;
    private ProgressBar progressBar;
    private RecyclerView rv;
    private String currencySymbol = "";

    public static AccountPickerBottomSheet newInstance() {
        return new AccountPickerBottomSheet();
    }

    public AccountPickerBottomSheet setOnAccountPickListener(@Nullable OnAccountPickListener l) {
        this.listener = l;
        return this;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_account_picker;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        tvEmpty = view.findViewById(R.id.tvAccountPickerEmpty);
        progressBar = view.findViewById(R.id.pbAccountPicker);
        rv = view.findViewById(R.id.rvAccountPicker);
        TextInputEditText etSearch = view.findViewById(R.id.etAccountPickerSearch);
        ImageButton btnClose = view.findViewById(R.id.btnCloseAccountPicker);

        btnClose.setOnClickListener(v -> dismiss());

        adapter = new PickerAdapter();
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        rv.setAdapter(adapter);

        etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int st, int c, int a) {}
            @Override public void onTextChanged(CharSequence s, int st, int b, int c) {
                adapter.filter(s != null ? s.toString() : "");
                updateEmptyState();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        loadAccounts();
    }

    private void loadAccounts() {
        progressBar.setVisibility(View.VISIBLE);
        tvEmpty.setVisibility(View.GONE);
        rv.setVisibility(View.GONE);

        final Context appCtx = requireContext().getApplicationContext();
        final FragmentActivity act = getActivity();
        if (act == null) return;

        AppExecutors.get().io().execute(() -> {
            final String cur = ExecutiveReportsLiveBinder.resolveCurrencySymbol(appCtx);
            final List<PickerItem> items =
                    ExecutiveReportsLiveBinder.loadPickerAccountsSync(appCtx);
            act.runOnUiThread(() -> {
                if (!isAdded()) return;
                currencySymbol = cur;
                progressBar.setVisibility(View.GONE);
                adapter.setItems(items);
                updateEmptyState();
            });
        });
    }

    private void updateEmptyState() {
        boolean empty = adapter.getItemCount() == 0;
        tvEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
        rv.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    private class PickerAdapter extends RecyclerView.Adapter<PickerAdapter.VH> {
        private final List<PickerItem> full = new ArrayList<>();
        private final List<PickerItem> shown = new ArrayList<>();

        void setItems(List<PickerItem> list) {
            full.clear();
            shown.clear();
            if (list != null) {
                full.addAll(list);
                shown.addAll(list);
            }
            notifyDataSetChanged();
        }

        void filter(String query) {
            String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
            shown.clear();
            if (q.isEmpty()) {
                shown.addAll(full);
            } else {
                for (PickerItem it : full) {
                    String name = it.displayName != null ? it.displayName.toLowerCase(Locale.ROOT) : "";
                    String code = it.code != null ? it.code.toLowerCase(Locale.ROOT) : "";
                    if (name.contains(q) || code.contains(q)) shown.add(it);
                }
            }
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_account_picker_row, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            final PickerItem item = shown.get(position);
            h.tvName.setText(item.displayName != null ? item.displayName : "");
            h.tvCode.setText(item.code != null && !item.code.isEmpty() ? item.code : "—");

            String nature = "CREDIT".equalsIgnoreCase(item.nature)
                    ? getString(R.string.exec_rep_badge_credit)
                    : getString(R.string.exec_rep_badge_debit);
            String kind = item.isLeaf
                    ? getString(R.string.exec_rep_account_leaf)
                    : getString(R.string.exec_rep_account_group);
            h.tvMeta.setText(getString(R.string.exec_rep_account_picker_meta, item.level, kind, nature));

            double bal = Math.abs(item.balance);
            h.tvBalance.setText(ExecutiveReportModels.formatCurrency(bal, currencySymbol));
            int colorRes;
            if (bal < 0.005) colorRes = R.color.secondary_text_color;
            else if ("CREDIT".equalsIgnoreCase(item.nature)) colorRes = R.color.credit_color;
            else colorRes = R.color.debit_color;
            h.tvBalance.setTextColor(ContextCompat.getColor(requireContext(), colorRes));

            h.itemView.setOnClickListener(v -> {
                if (listener != null && item.accountId != null) {
                    listener.onAccountPicked(item.accountId);
                }
                dismiss();
            });
        }

        @Override
        public int getItemCount() { return shown.size(); }

        class VH extends RecyclerView.ViewHolder {
            final TextView tvCode, tvName, tvMeta, tvBalance;
            final ImageView ivChevron;
            VH(View v) {
                super(v);
                tvCode = v.findViewById(R.id.tvAccountRowCode);
                tvName = v.findViewById(R.id.tvAccountRowName);
                tvMeta = v.findViewById(R.id.tvAccountRowMeta);
                tvBalance = v.findViewById(R.id.tvAccountRowBalance);
                ivChevron = v.findViewById(R.id.ivAccountRowChevron);
            }
        }
    }
}
