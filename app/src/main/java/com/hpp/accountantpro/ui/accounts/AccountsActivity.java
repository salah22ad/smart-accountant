package com.hpp.accountantpro.ui.accounts;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.Button;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.core.content.FileProvider;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Account;
import com.hpp.accountantpro.data.enums.AccountNature;
import com.hpp.accountantpro.data.enums.AccountType;
import com.hpp.accountantpro.databinding.ActivityAccountsBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.ui.reports.AccountStatementActivity;
import com.hpp.accountantpro.ui.reports.ReportsActivity;
import com.hpp.accountantpro.utils.AccountConstants;

import java.io.File;
import java.io.FileWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;

public class AccountsActivity extends BasicActivity {

    private ActivityAccountsBinding binding;
    private AccountsViewModel viewModel;
    private AccountsTreeAdapter adapter;
    private List<Account> allAccountsList = new ArrayList<>();
    private boolean balancesVisible = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAccountsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(AccountsViewModel.class);

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.accounts_chart), R.drawable.ic_back_arrow, null);

        setupRecyclerView();
        setupSearch();

        viewModel.getAllAccounts().observe(this, accounts -> {
            allAccountsList = accounts != null ? accounts : new ArrayList<>();
            adapter.setAccounts(allAccountsList);
        });

        binding.fabAddAccount.setOnClickListener(v -> showAddAccountDialog());
    }

    private void setupRecyclerView() {
        adapter = new AccountsTreeAdapter(this);
        adapter.setOnAccountClickListener(account -> {
            if (account != null && account.isLeaf) {
                Intent intent = new Intent(this, AccountStatementActivity.class);
                intent.putExtra(AccountStatementActivity.EXTRA_ACCOUNT_ID, account.id);
                intent.putExtra(AccountStatementActivity.EXTRA_TITLE, account.code + " - " + account.name);
                startActivity(intent);
            }
        });
        binding.rvAccounts.setLayoutManager(new LinearLayoutManager(this));
        binding.rvAccounts.setAdapter(adapter);
    }

    private void setupSearch() {
        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                adapter.filter(s != null ? s.toString() : "");
            }
            @Override public void afterTextChanged(Editable s) {}
        });
    }

    private void showAddAccountDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        View view = getLayoutInflater().inflate(R.layout.dialog_add_account, null);
        builder.setView(view);
        AlertDialog dialog = builder.create();
        if (dialog.getWindow() != null)
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));

        final Account[] selectedParent = new Account[1];

        AutoCompleteTextView actParent = view.findViewById(R.id.act_parent_account);
        TextInputLayout tilParent = view.findViewById(R.id.til_parent_account);
        AutoCompleteTextView actType = view.findViewById(R.id.act_account_type);
        AutoCompleteTextView actNature = view.findViewById(R.id.act_account_nature);
        TextInputEditText etName = view.findViewById(R.id.et_account_name);
        TextInputEditText etCode = view.findViewById(R.id.et_account_number);
        TextInputEditText etOpening = view.findViewById(R.id.et_opening_balance);
        Button btnSave = view.findViewById(R.id.btn_save);
        Button btnCancel = view.findViewById(R.id.btn_cancel);

        List<String> typeLabels = new ArrayList<>();
        for (AccountType t : AccountType.values()) typeLabels.add(t.getDisplayName(this));
        actType.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, typeLabels));

        List<String> natureLabels = new ArrayList<>();
        for (AccountNature n : AccountNature.values()) natureLabels.add(n.getDisplayName(this));
        actNature.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, natureLabels));

        actParent.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, allAccountsList));

        actParent.setOnItemClickListener((parent, v, position, id) -> {
            Account selected = (Account) parent.getItemAtPosition(position);
            selectedParent[0] = selected;

            if (isRestrictedParent(selected.code)) {
                tilParent.setError(getString(R.string.err_restricted_parent_account));
                btnSave.setEnabled(false);
                btnSave.setAlpha(0.5f);
                etCode.setText("");
                actType.setText("");
                actNature.setText("");
            } else {
                tilParent.setError(null);
                btnSave.setEnabled(true);
                btnSave.setAlpha(1.0f);
                try {
                    actType.setText(AccountType.valueOf(selected.type).getDisplayName(this), false);
                    actNature.setText(AccountNature.valueOf(selected.nature).getDisplayName(this), false);
                } catch (Exception ignored) {}
                viewModel.generateNextCode(selected, etCode::setText);
            }
        });

        btnSave.setOnClickListener(v -> {
            if (selectedParent[0] == null) {
                actParent.setError(getString(R.string.err_required));
                return;
            }
            if (isRestrictedParent(selectedParent[0].code)) {
                Toast.makeText(this, getString(R.string.err_operation_not_allowed_parent), Toast.LENGTH_SHORT).show();
                return;
            }

            String name = etName.getText() != null ? etName.getText().toString().trim() : "";
            String code = etCode.getText() != null ? etCode.getText().toString().trim() : "";
            String openBal = etOpening.getText() != null ? etOpening.getText().toString().trim() : "";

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
            double bal = 0.0;
            if (!openBal.isEmpty()) {
                try { bal = Double.parseDouble(openBal); } catch (Exception ignored) {}
            }
            newAccount.currentBalance = bal;

            viewModel.addNewAccount(newAccount);
            dialog.dismiss();
            Toast.makeText(this, getString(R.string.msg_added_successfully), Toast.LENGTH_SHORT).show();
        });

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private boolean isRestrictedParent(String code) {
        return AccountConstants.CODE_CUSTOMERS.equals(code)
                || AccountConstants.CODE_SUPPLIERS.equals(code)
                || AccountConstants.CODE_CASH_BOXES.equals(code)
                || AccountConstants.CODE_BANKS.equals(code);
    }

    private void exportAccountsCsv() {
        List<Account> snapshot = new ArrayList<>(allAccountsList);
        if (snapshot.isEmpty()) {
            Toast.makeText(this, getString(R.string.msg_no_data_to_export), Toast.LENGTH_SHORT).show();
            return;
        }
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                File baseDir = getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
                if (baseDir == null) baseDir = getCacheDir();
                File dir = new File(baseDir, "Exports");
                if (!dir.exists()) dir.mkdirs();
                File file = new File(dir, "ChartOfAccounts_" + System.currentTimeMillis() + ".csv");
                FileWriter writer = new FileWriter(file);
                writer.write("\ufeff");
                writer.append(getString(R.string.csv_header_accounts)).append("\n");
                for (Account a : snapshot) {
                    String safeName = a.name != null ? a.name.replace(",", " ") : "";
                    writer.append(a.code != null ? a.code : "").append(",");
                    writer.append(safeName).append(",");
                    writer.append(a.type != null ? a.type : "").append(",");
                    writer.append(a.nature != null ? a.nature : "").append(",");
                    writer.append(String.format(Locale.US, "%.2f", a.currentBalance)).append("\n");
                }
                writer.flush();
                writer.close();

                runOnUiThread(() -> {
                    Toast.makeText(this, getString(R.string.msg_accounts_exported, file.getName()), Toast.LENGTH_LONG).show();
                    try {
                        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".provider", file);
                        Intent share = new Intent(Intent.ACTION_SEND);
                        share.setType("text/csv");
                        share.putExtra(Intent.EXTRA_STREAM, uri);
                        share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(share, getString(R.string.export_accounts)));
                    } catch (Exception ignored) {}
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, getString(R.string.err_export_failed, e.getMessage()), Toast.LENGTH_SHORT).show());
            }
        });
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_accounts, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_add_account) {
            showAddAccountDialog();
            return true;
        } else if (id == R.id.action_search) {
            binding.etSearch.requestFocus();
            return true;
        } else if (id == R.id.action_show_balances) {
            balancesVisible = !balancesVisible;
            adapter.setShowBalances(balancesVisible);
            return true;
        } else if (id == R.id.action_trial_balance) {
            startActivity(new Intent(this, ReportsActivity.class));
            return true;
        } else if (id == R.id.action_export_accounts) {
            exportAccountsCsv();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
