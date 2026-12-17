package com.hpp.accountantpro.ui.employees;

import android.annotation.SuppressLint;
import android.content.Intent;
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
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Employee;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.databinding.ActivityEmployeesListBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.ui.reports.AccountStatementActivity;
import com.hpp.accountantpro.utils.AppFontHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.UIHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class EmployeesActivity extends BasicActivity {

    private ActivityEmployeesListBinding binding;
    private EmployeesAdapter adapter;
    private PrefsManager prefs;
    private boolean canManage = false;

    private List<Employee> allEmployees = new ArrayList<>();
    private String searchQuery = "";
    private int statusFilter = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityEmployeesListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        prefs = PrefsManager.getInstance(this);
        User currentUser = SessionManager.getInstance(this).getCurrentUser();
        canManage = (currentUser == null || currentUser.isSuperAdmin || currentUser.canManageUsers || currentUser.canManageAccounts);

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.employees_title), R.drawable.ic_back_arrow, null);

        binding.fabAddEmployee.setVisibility(canManage ? View.VISIBLE : View.GONE);
        binding.fabAddEmployee.setOnClickListener(v ->
                EmployeeEditorBottomSheet.newInstance(null)
                        .show(getSupportFragmentManager(), "sheet_add_employee"));

        adapter = new EmployeesAdapter(
                emp -> {
                    if (emp.accountId != null && !emp.accountId.trim().isEmpty()) {
                        Intent intent = new Intent(this, AccountStatementActivity.class);
                        intent.putExtra(AccountStatementActivity.EXTRA_ACCOUNT_ID, emp.accountId);
                        intent.putExtra(AccountStatementActivity.EXTRA_TITLE, emp.fullName);
                        startActivity(intent);
                    } else {
                        Toast.makeText(this, R.string.no_employees_found, Toast.LENGTH_SHORT).show();
                    }
                },
                emp -> {
                    if (!canManage) return;
                    EmployeeEditorBottomSheet.newInstance(emp.id)
                            .show(getSupportFragmentManager(), "sheet_edit_employee");
                }
        );

        binding.rvEmployees.setLayoutManager(new LinearLayoutManager(this));
        binding.rvEmployees.setAdapter(adapter);

        setupSearchAndFilter();

        AppDatabase.getDatabase(this).employeeDao().getAllEmployees().observe(this, list -> {
            allEmployees = list != null ? list : new ArrayList<>();
            updateSummaryKpis();
            applyFilter();
        });
    }

    private void setupSearchAndFilter() {
        binding.etSearchEmployee.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                applyFilter();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        binding.chipGroupEmployeeStatus.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chipEmpActive) statusFilter = 1;
            else if (id == R.id.chipEmpInactive) statusFilter = 2;
            else statusFilter = 0;
            applyFilter();
        });
    }

    private void updateSummaryKpis() {
        int total = allEmployees.size();
        int active = 0;
        double sumBal = 0.0;
        for (Employee e : allEmployees) {
            if (e.isActive) active++;
            sumBal += e.currentBalance;
        }
        binding.tvTotalEmployees.setText(String.format(Locale.US, "%d", total));
        binding.tvActiveEmployees.setText(String.format(Locale.US, "%d", active));
        binding.tvTotalEmployeesBalance.setText(UIHelper.formatCurrency(sumBal, prefs));
    }

    private void applyFilter() {
        List<Employee> filtered = new ArrayList<>();
        for (Employee e : allEmployees) {
            if (statusFilter == 1 && !e.isActive) continue;
            if (statusFilter == 2 && e.isActive) continue;
            if (!searchQuery.isEmpty()) {
                boolean mName = e.fullName != null && e.fullName.toLowerCase(Locale.ROOT).contains(searchQuery);
                boolean mPhone = e.phone != null && e.phone.toLowerCase(Locale.ROOT).contains(searchQuery);
                boolean mDesc = e.jobDescription != null && e.jobDescription.toLowerCase(Locale.ROOT).contains(searchQuery);
                boolean mTitle = e.jobTitle != null && e.jobTitle.toLowerCase(Locale.ROOT).contains(searchQuery);
                if (!mName && !mPhone && !mDesc && !mTitle) continue;
            }
            filtered.add(e);
        }
        adapter.setItems(filtered, canManage);
        boolean empty = filtered.isEmpty();
        binding.rvEmployees.setVisibility(empty ? View.GONE : View.VISIBLE);
        binding.layoutEmptyEmployees.setVisibility(empty ? View.VISIBLE : View.GONE);
    }
    interface OnClick { void onSelect(Employee e); }
    private class EmployeesAdapter extends RecyclerView.Adapter<EmployeesAdapter.VH> {
//        interface OnClick { void onSelect(Employee e); }
        private final OnClick onStatement;
        private final OnClick onEdit;
        private final List<Employee> items = new ArrayList<>();
        private boolean showEdit = false;

        EmployeesAdapter(OnClick onStatement, OnClick onEdit) {
            this.onStatement = onStatement;
            this.onEdit = onEdit;
        }

        @SuppressLint("NotifyDataSetChanged")
        void setItems(List<Employee> list, boolean showEdit) {
            this.items.clear();
            this.items.addAll(list);
            this.showEdit = showEdit;
            notifyDataSetChanged();
        }

        @NonNull @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_employee_card, parent, false);
            AppFontHelper.applyFontToViewTree(parent.getContext(), v);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            Employee e = items.get(position);
            h.tvName.setText(e.fullName != null ? e.fullName : "-");

            StringBuilder roleLine = new StringBuilder();
            if (e.jobTitle != null && !e.jobTitle.trim().isEmpty()) roleLine.append(e.jobTitle.trim());
            if (e.jobDescription != null && !e.jobDescription.trim().isEmpty()) {
                if (roleLine.length() > 0) roleLine.append(" • ");
                roleLine.append(e.jobDescription.trim());
            }
            h.tvRoleDesc.setVisibility(roleLine.length() > 0 ? View.VISIBLE : View.GONE);
            h.tvRoleDesc.setText(roleLine.toString());

            StringBuilder meta = new StringBuilder();
            if (e.phone != null && !e.phone.trim().isEmpty()) meta.append(e.phone.trim());
            if (e.baseSalary > 0.0) {
                if (meta.length() > 0) meta.append("  •  ");
                meta.append(getString(R.string.employee_salary_badge_fmt, UIHelper.formatCurrency(e.baseSalary, prefs)));
            }
            h.tvMeta.setText(meta.length() > 0 ? meta.toString() : "-");
            h.tvBalance.setText(UIHelper.formatCurrency(e.currentBalance, prefs));

            h.btnEdit.setVisibility(showEdit ? View.VISIBLE : View.GONE);
            h.btnEdit.setOnClickListener(v -> onEdit.onSelect(e));
            h.itemView.setOnClickListener(v -> onStatement.onSelect(e));
        }

        @Override public int getItemCount() { return items.size(); }

        class VH extends RecyclerView.ViewHolder {
            TextView tvName, tvRoleDesc, tvMeta, tvBalance;
            ImageButton btnEdit;
            VH(View v) {
                super(v);
                tvName = v.findViewById(R.id.tvEmpName);
                tvRoleDesc = v.findViewById(R.id.tvEmpRoleDesc);
                tvMeta = v.findViewById(R.id.tvEmpMeta);
                tvBalance = v.findViewById(R.id.tvEmpBalance);
                btnEdit = v.findViewById(R.id.btnEditEmployee);
            }
        }
    }
}
