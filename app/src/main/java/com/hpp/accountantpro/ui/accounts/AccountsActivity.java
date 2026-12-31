package com.hpp.accountantpro.ui.accounts;
import com.hpp.accountantpro.utils.AssetCategorySeeder;
import com.hpp.accountantpro.utils.NotificationHelper;
import com.hpp.accountantpro.utils.AppExecutors;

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
import com.hpp.accountantpro.utils.NumericInputHelper;

public class AccountsActivity extends BasicActivity {

    private ActivityAccountsBinding binding;
    private AccountsViewModel viewModel;
    private AccountsTreeAdapter adapter;
    private List<Account> allAccountsList = new ArrayList<>();
    private boolean balancesVisible = true;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        com.hpp.accountantpro.data.entities.User curUser =
                com.hpp.accountantpro.utils.SessionManager.getInstance(this).getCurrentUser();
        if (!com.hpp.accountantpro.utils.RoleManager.canAccessChartOfAccounts(curUser)) {
            Toast.makeText(this, R.string.err_no_chart_of_accounts_permission, Toast.LENGTH_LONG).show();
            finish();
            return;
        }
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
            if(curUser.isSuperAdmin || "ADMIN".equalsIgnoreCase(curUser.roleCode) || curUser.canManageAccounts)
                prepareAssets();
        });

        binding.fabAddAccount.setOnClickListener(v -> showAddAccountDialog());
    }

    private boolean prepared;
    private void prepareAssets(){
        if(prepared || allAccountsList.isEmpty())return;
        boolean assets=false,expenses=false;
        for(Account row:allAccountsList){
            if("12".equals(row.code))assets=true;
            if("52".equals(row.code))expenses=true;
        }
        // Never bootstrap an empty chart while an employee is restoring the company.
        if(!assets || !expenses)return;
        String company=NotificationHelper.company(this),uid=NotificationHelper.uid();
        prepared=true;
        AppExecutors.get().io().execute(()->{
            if(!NotificationHelper.active(this,company,uid))return;
            try{
                var db=com.hpp.accountantpro.data.AppDatabase.getDatabase(this);
                var result=AssetCategorySeeder.seedSync(this,db);
                if(!NotificationHelper.active(this,company,uid))return;
                if(result.inserted>0)com.hpp.accountantpro.sync.SyncManager.triggerSyncNow(this);
                if(!result.conflicts.isEmpty())notifyChart(company,uid,getString(R.string.fa167_conflict,
                        android.text.TextUtils.join(", ",result.conflicts)));
            }catch(RuntimeException failure){
                android.util.Log.e("AccountsActivity","Asset chart preparation failed",failure);
                notifyChart(company,uid,getString(R.string.fa167_failed));
            }
        });
    }

    private void notifyChart(String company,String uid,String message){
        runOnUiThread(()->{
            if(!isFinishing() && !isDestroyed() && NotificationHelper.active(this,company,uid))
                Toast.makeText(this,message,Toast.LENGTH_LONG).show();
        });
    }

    private void setupRecyclerView() {
        adapter = new AccountsTreeAdapter(this);
        adapter.setOnAccountClickListener(account -> {
            if (account != null && account.isLeaf) {
                com.hpp.accountantpro.ui.reports.executive.ExecutiveReportsLiveBinder.openStatement(AccountsActivity.this, null, account.id, account.code + " - " + adapter.label(account));
            }
        });
        adapter.setOnAccountLongClickListener(this::showAccountManageDialog);
        binding.rvAccounts.setLayoutManager(new LinearLayoutManager(this));
        binding.rvAccounts.setAdapter(adapter);
    }

    private void showAccountManageDialog(Account account) {
        if (account == null) return;
        if (com.hpp.accountantpro.utils.SapAccountGuard.isSystemAccount(account)) {
            Toast.makeText(this, R.string.err_system_account_protected, Toast.LENGTH_LONG).show();
            return;
        }
        if (com.hpp.accountantpro.utils.SapAccountGuard.isAssetLinkedAccount(
                com.hpp.accountantpro.data.AppDatabase.getDatabase(this), account.code)) {
            Toast.makeText(this, R.string.err_asset_account_protected, Toast.LENGTH_LONG).show();
            return;
        }

        List<String> labels = new ArrayList<>();
        List<Integer> actions = new ArrayList<>();
        if (account.isLeaf) {
            labels.add(getString(R.string.action_open_statement));
            actions.add(0);
        }
        labels.add(getString(R.string.action_edit_account_name));
        actions.add(1);
        labels.add(getString(R.string.action_delete_account));
        actions.add(2);

        new com.hpp.accountantpro.ui.base.ActionSheet(this).title(account.code + " - " + adapter.label(account))
                .setItems(labels.toArray(new String[0]), (d, which) -> {
                    int act = actions.get(which);
                    if (act == 0) {
                        com.hpp.accountantpro.ui.reports.executive.ExecutiveReportsLiveBinder.openStatement(AccountsActivity.this, null, account.id, account.code + " - " + adapter.label(account));
                    } else if (act == 1) {
                        showRenameAccountDialog(account);
                    } else if (act == 2) {
                        confirmDeleteAccount(account);
                    }
                })
                .show();
    }

    private void showRenameAccountDialog(Account account) {
        TextInputEditText etNewName = new TextInputEditText(this);
        etNewName.setText(account.name);
        etNewName.setHint(R.string.hint_new_account_name);
        etNewName.setSelection(etNewName.getText() != null ? etNewName.getText().length() : 0);
        int pad = Math.round(20 * getResources().getDisplayMetrics().density);
        android.widget.FrameLayout container = new android.widget.FrameLayout(this);
        container.setPadding(pad, pad / 2, pad, 0);
        container.addView(etNewName);

        new com.hpp.accountantpro.ui.base.ActionSheet(this).title(R.string.action_edit_account_name)
                .setView(container)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String newName = etNewName.getText() != null ? etNewName.getText().toString().trim() : "";
                    if (newName.isEmpty()) {
                        Toast.makeText(this, R.string.err_required, Toast.LENGTH_SHORT).show();
                        return;
                    }
                    viewModel.renameCustomAccount(
                            account.id,
                            newName,
                            () -> runOnUiThread(() -> Toast.makeText(this, R.string.msg_account_renamed, Toast.LENGTH_SHORT).show()),
                            err -> runOnUiThread(() -> Toast.makeText(this, err, Toast.LENGTH_LONG).show())
                    );
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void confirmDeleteAccount(Account account) {
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
                .setTitle(R.string.confirm_delete_account_title)
                .setMessage(getString(R.string.confirm_delete_account_msg, account.code + " - " + adapter.label(account)))
                .setPositiveButton(R.string.action_delete_account, (d, w) -> viewModel.deleteCustomAccount(
                        account.id,
                        () -> runOnUiThread(() -> Toast.makeText(this, R.string.msg_account_deleted, Toast.LENGTH_SHORT).show()),
                        err -> runOnUiThread(() -> Toast.makeText(this, err, Toast.LENGTH_LONG).show())
                ))
                .setNegativeButton(R.string.cancel, null)
                .show();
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
        var builder = new com.hpp.accountantpro.ui.base.ActionSheet(this);
        View view = getLayoutInflater().inflate(R.layout.dialog_add_account, null);
        builder.setView(view);
        var dialog = builder;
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

        List<Account> eligibleParents = com.hpp.accountantpro.utils.SapAccountGuard.filterEligibleParentAccounts(allAccountsList);
        actParent.setAdapter(new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, eligibleParents));


        actParent.addTextChangedListener(new android.text.TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(android.text.Editable s) {
                if (selectedParent[0] != null) {
                    String txt = s != null ? s.toString().trim() : "";
                    if (!txt.equals(selectedParent[0].toString().trim())) {
                        selectedParent[0] = null;
                        tilParent.setError(null);
                        btnSave.setEnabled(true);
                        btnSave.setAlpha(1.0f);
                    }
                }
            }
        });
        actParent.setOnItemClickListener((parent, v, position, id) -> {
            Account selected = (Account) parent.getItemAtPosition(position);
            selectedParent[0] = selected;

            java.util.Map<String, Account> selById = new java.util.HashMap<>();
            for (Account accItem : allAccountsList) {
                if (accItem != null && accItem.id != null) selById.put(accItem.id, accItem);
            }
            if (!com.hpp.accountantpro.utils.SapAccountGuard.isValidParentForManualAccount(selected, selById)) {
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
                viewModel.generateNextCode(selected, generatedCode -> {
                    if (selectedParent[0] == selected && dialog.isShowing()) {
                        etCode.setText(generatedCode);
                    }
                });
            }
        });

        btnSave.setOnClickListener(v -> {
            if (selectedParent[0] == null) {
                actParent.setError(getString(R.string.err_required));
                return;
            }
            java.util.Map<String, Account> saveById = new java.util.HashMap<>();
            for (Account accItem : allAccountsList) {
                if (accItem != null && accItem.id != null) saveById.put(accItem.id, accItem);
            }
            if (!com.hpp.accountantpro.utils.SapAccountGuard.isValidParentForManualAccount(selectedParent[0], saveById)) {
                Toast.makeText(this, getString(R.string.err_parent_must_be_group), Toast.LENGTH_LONG).show();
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
                try {
                    bal = NumericInputHelper.parseDouble(openBal);
                    etOpening.setError(null);
                } catch (NumberFormatException e) {
                    etOpening.setError(getString(R.string.err_invalid_amount));
                    return;
                }
            }
            newAccount.currentBalance = bal;

            btnSave.setEnabled(false);
            viewModel.addNewAccount(
                    newAccount,
                    () -> runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        if (dialog.isShowing()) dialog.dismiss();
                        Toast.makeText(this, getString(R.string.msg_added_successfully), Toast.LENGTH_SHORT).show();
                    }),
                    err -> runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        btnSave.setEnabled(true);
                        String msg = (err != null && !err.trim().isEmpty())
                                ? err : getString(R.string.err_generic, "Error");
                        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                    })
            );
        });

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        dialog.show();
    }

    private boolean isRestrictedParent(String code) {
        return AccountConstants.isRestrictedControlCode(code);
    }

    private void exportAccountsCsv() {
        List<Account> snapshot = new ArrayList<>(allAccountsList);
        if (snapshot.isEmpty()) {
            Toast.makeText(this, getString(R.string.msg_no_data_to_export), Toast.LENGTH_SHORT).show();
            return;
        }
        AppExecutors.get().io().execute(() -> {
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
                    String safeName = a.name != null ? adapter.label(a).replace(",", " ") : "";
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
        } else if (id == R.id.action_hide_zero) {
            item.setChecked(!item.isChecked());
            adapter.setHideZero(item.isChecked());
            return true;
        } else if (id == R.id.action_show_balances) {
            balancesVisible = !balancesVisible;
            adapter.setShowBalances(balancesVisible);
            return true;
        } else if (id == R.id.action_trial_balance) {
            Intent tbIntent = new Intent(this, com.hpp.accountantpro.ui.reports.FinancialReportsActivity.class);
            tbIntent.putExtra(com.hpp.accountantpro.ui.reports.FinancialReportsActivity.EXTRA_REPORT_INDEX,
                    com.hpp.accountantpro.ui.reports.FinancialReportsActivity.REPORT_TRIAL_BALANCE);
            startActivity(tbIntent);
            return true;
        } else if (id == R.id.action_export_accounts) {
            exportAccountsCsv();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }
}
