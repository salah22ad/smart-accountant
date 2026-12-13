package com.hpp.accountantpro.ui.accounts;

import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.enums.AccountNature;
import com.hpp.accountantpro.data.enums.AccountType;
import com.hpp.accountantpro.databinding.ActivityAccountsBinding;
import com.hpp.accountantpro.utils.AccountConstants;
import com.hpp.accountantpro.utils.SessionManager;
import java.util.ArrayList;
import java.util.List;

public class AccountsActivity extends AppCompatActivity {

    private ActivityAccountsBinding binding;
    private AccountsViewModel viewModel;
    private AccountsTreeAdapter adapter;
    private List<Account> allAccountsList = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAccountsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(AccountsViewModel.class);

        setupToolbar();
        setupRecyclerView();

        // مراقبة البيانات
        viewModel.getAllAccounts().observe(this, accounts -> {
            allAccountsList = accounts;
            adapter.setAccounts(accounts);
        });

        // زر إضافة حساب جديد
        binding.fabAddAccount.setOnClickListener(v -> showAddAccountDialog());
    }

    private void setupToolbar() {
        setSupportActionBar(binding.toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setDisplayHomeAsUpEnabled(true);
            getSupportActionBar().setDisplayShowHomeEnabled(true);
        }
        binding.toolbar.setNavigationOnClickListener(v -> finish());
    }

    private void setupRecyclerView() {
        adapter = new AccountsTreeAdapter(this);
        binding.rvAccounts.setLayoutManager(new LinearLayoutManager(this));
        binding.rvAccounts.setAdapter(adapter);
    }

    private void showAddAccountDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = getLayoutInflater().inflate(R.layout.dialog_add_account, null);
        builder.setView(view);
        AlertDialog dialog = builder.create();
        if (dialog.getWindow() != null)
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));

        // المتغيرات
        final Account[] selectedParent = new Account[1];

        // ربط العناصر
        AutoCompleteTextView actParent = view.findViewById(R.id.act_parent_account);
        TextInputLayout tilParent = view.findViewById(R.id.til_parent_account); // تأكد من إضافة ID للـ Layout في XML

        AutoCompleteTextView actType = view.findViewById(R.id.act_account_type);
        AutoCompleteTextView actNature = view.findViewById(R.id.act_account_nature);
        TextInputEditText etName = view.findViewById(R.id.et_account_name);
        TextInputEditText etCode = view.findViewById(R.id.et_account_number);
        TextInputEditText etOpening = view.findViewById(R.id.et_opening_balance);
        Button btnSave = view.findViewById(R.id.btn_save);
        Button btnCancel = view.findViewById(R.id.btn_cancel);

        // تعبئة القوائم
        List<String> typeLabels = new ArrayList<>();
        for (AccountType t : AccountType.values()) typeLabels.add(t.getDisplayName(this));
        actType.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, typeLabels));
        List<String> natureLabels = new ArrayList<>();
        for (AccountNature n : AccountNature.values()) natureLabels.add(n.getDisplayName(this));
        actNature.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, natureLabels));
        actParent.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, allAccountsList));

        // منطق اختيار الأب (مع شرط المنع)
        actParent.setOnItemClickListener((parent, v, position, id) -> {
            Account selected = (Account) parent.getItemAtPosition(position);
            selectedParent[0] = selected;

            // --- شرط المنع الحاسم ---
            if (isRestrictedParent(selected.code)) {
                tilParent.setError(getString(R.string.err_restricted_parent_account));
                btnSave.setEnabled(false);
                btnSave.setAlpha(0.5f);

                // تصفير الحقول
                etCode.setText("");
                actType.setText("");
                actNature.setText("");
            } else {
                tilParent.setError(null);
                btnSave.setEnabled(true);
                btnSave.setAlpha(1.0f);

                // تعبئة البيانات تلقائياً
                try {
                    actType.setText(AccountType.valueOf(selected.type).getDisplayName(this), false);
                    actNature.setText(AccountNature.valueOf(selected.nature).getDisplayName(this), false);
                } catch (Exception e) { /* تجاهل */ }

                // توليد الكود
                viewModel.generateNextCode(selected, code -> etCode.setText(code));
            }
        });

        btnSave.setOnClickListener(v -> {
            if (selectedParent[0] == null) {
                actParent.setError(getString(R.string.err_required));
                return;
            }
            // إعادة التحقق من المنع (للأمان)
            if (isRestrictedParent(selectedParent[0].code)) {
                Toast.makeText(this, getString(R.string.err_operation_not_allowed_parent), Toast.LENGTH_SHORT).show();
                return;
            }

            String name = etName.getText().toString().trim();
            String code = etCode.getText().toString().trim();
            String openBal = etOpening.getText().toString().trim();

            if (name.isEmpty() || code.isEmpty()) {
                Toast.makeText(this, getString(R.string.err_name_and_code_required), Toast.LENGTH_SHORT).show();
                return;
            }

            Account newAccount = new Account();
            newAccount.name = name;
            newAccount.code = code;
            newAccount.parentId = selectedParent[0].id;
            newAccount.type = selectedParent[0].type;
            newAccount.nature = selectedParent[0].nature;
            newAccount.level = selectedParent[0].level + 1;
            newAccount.isLeaf = true;
            newAccount.isActive = true;
            newAccount.currentBalance = openBal.isEmpty() ? 0.0 : Double.parseDouble(openBal);

            viewModel.addNewAccount(newAccount);
            dialog.dismiss();
            Toast.makeText(this, getString(R.string.msg_added_successfully), Toast.LENGTH_SHORT).show();
        });

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    // دالة التحقق من الحسابات المحظورة
    private boolean isRestrictedParent(String code) {
        return code.equals(AccountConstants.CODE_CUSTOMERS) ||
                code.equals(AccountConstants.CODE_SUPPLIERS) ||
                code.equals(AccountConstants.CODE_CASH_BOXES) ||
                code.equals(AccountConstants.CODE_BANKS);
    }
}