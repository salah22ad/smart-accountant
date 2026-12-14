package com.hpp.accountantpro.ui.settings;

import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.StringRes;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.UserDao;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.databinding.ActivityAddUserBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.RoleManager;
import com.hpp.accountantpro.utils.SecurityHelper;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;

public class AddUserActivity extends BasicActivity {

    public static final String EXTRA_USER_ID = "USER_ID";

    private ActivityAddUserBinding binding;
    private User tempUser = new User();
    private boolean isEditMode = false;
    private String[] rolesDisplay;
    private final String[] rolesCodes = {"CASHIER", "STORE_KEEPER", "ACCOUNTANT", "ADMIN"};
    private final Map<String, CheckBox> permissionBoxes = new LinkedHashMap<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAddUserBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        String editId = getIntent().getStringExtra(EXTRA_USER_ID);
        isEditMode = editId != null && !editId.trim().isEmpty();

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(isEditMode ? R.string.title_edit_user : R.string.user_details),
                R.drawable.ic_back_arrow, null);

        rolesDisplay = new String[]{
                getString(R.string.role_cashier),
                getString(R.string.role_store_keeper),
                getString(R.string.role_accountant),
                getString(R.string.system_admin)
        };

        ArrayAdapter<String> adapter = new ArrayAdapter<>(this, android.R.layout.simple_dropdown_item_1line, rolesDisplay);
        binding.actRoleTemplate.setAdapter(adapter);
        binding.actRoleTemplate.setOnItemClickListener((parent, view, position, id) -> {
            String roleCode = rolesCodes[position];
            tempUser.roleTitle = rolesDisplay[position];
            RoleManager.applyTemplate(this, tempUser, roleCode);
            refreshCheckboxesState();
        });

        buildPermissionGroups();

        if (isEditMode) {
            loadExistingUser(editId);
        } else {
            refreshCheckboxesState();
        }

        binding.btnSaveUser.setOnClickListener(v -> saveUserToDb());
    }

    private void loadExistingUser(String userId) {
        Executors.newSingleThreadExecutor().execute(() -> {
            User found = AppDatabase.getDatabase(this).userDao().getUserByIdSync(userId);
            if (found != null) {
                tempUser = found;
                runOnUiThread(() -> {
                    binding.etFullName.setText(tempUser.fullName);
                    binding.etUsername.setText(tempUser.username);
                    if (tempUser.roleTitle != null && !tempUser.roleTitle.isEmpty()) {
                        binding.actRoleTemplate.setText(tempUser.roleTitle, false);
                    }
                    binding.swIsActive.setChecked(tempUser.isActive);
                    refreshCheckboxesState();
                });
            }
        });
    }

    private void buildPermissionGroups() {
        populateGroup(binding.groupSales.getRoot(), R.string.perm_group_sales, R.drawable.ic_point_of_sale,
                new String[][]{
                        {"POS_OPEN", String.valueOf(R.string.can_open_pos)},
                        {"POS_DISCOUNT", String.valueOf(R.string.perm_pos_discount_label)},
                        {"POS_CHANGE_PRICE", String.valueOf(R.string.perm_pos_change_price_label)},
                        {"POS_DELETE_ITEM", String.valueOf(R.string.perm_pos_delete_item_label)},
                        {"POS_RETURN", String.valueOf(R.string.perm_pos_return_label)},
                        {"POS_VIEW_SALES", String.valueOf(R.string.perm_pos_view_sales_label)}
                });

        populateGroup(binding.groupPurchases.getRoot(), R.string.perm_group_purchases_inv, R.drawable.ic_inventory,
                new String[][]{
                        {"PUR_ACCESS", String.valueOf(R.string.perm_pur_access_label)},
                        {"PUR_ADD", String.valueOf(R.string.perm_pur_add_label)},
                        {"VIEW_COST", String.valueOf(R.string.perm_view_cost_label)},
                        {"INV_ACCESS", String.valueOf(R.string.perm_inv_access_label)},
                        {"INV_EDIT_STOCK", String.valueOf(R.string.perm_inv_edit_stock_label)}
                });

        populateGroup(binding.groupFinance.getRoot(), R.string.perm_group_finance, R.drawable.ic_account_balance_wallet,
                new String[][]{
                        {"FIN_CAPITAL", String.valueOf(R.string.perm_fin_capital_label)},
                        {"VIEW_REPORTS", String.valueOf(R.string.perm_view_reports_label)},
                        {"FIN_EXPENSE", String.valueOf(R.string.perm_fin_expense_label)},
                        {"FIN_RECEIPT", String.valueOf(R.string.perm_fin_receipt_label)},
                        {"FIN_PAYMENT", String.valueOf(R.string.perm_fin_payment_label)}
                });

        populateGroup(binding.groupAdmin.getRoot(), R.string.perm_group_admin, R.drawable.ic_security,
                new String[][]{
                        {"ADMIN_USERS", String.valueOf(R.string.perm_admin_users_label)},
                        {"ADMIN_SETTINGS", String.valueOf(R.string.perm_admin_settings_label)}
                });
    }

    private void populateGroup(View groupRoot, @StringRes int groupTitleRes, int iconRes, String[][] items) {
        TextView tvTitle = groupRoot.findViewById(R.id.tvPermissionGroupTitle);
        ImageView ivIcon = groupRoot.findViewById(R.id.ivPermissionIcon);
        ImageView ivExpand = groupRoot.findViewById(R.id.ivExpandIcon);
        View header = groupRoot.findViewById(R.id.layoutPermissionHeader);
        LinearLayout listContainer = groupRoot.findViewById(R.id.layoutPermissionsList);
        TextView tvCount = groupRoot.findViewById(R.id.tvSelectedCount);

        tvTitle.setText(groupTitleRes);
        ivIcon.setImageResource(iconRes);

        // فتح مجموعات الصلاحيات افتراضياً ليكون التعديل ظاهراً ومباشراً
        listContainer.setVisibility(View.VISIBLE);
        ivExpand.setRotation(180f);
        listContainer.removeAllViews();

        final CheckBox[] groupBoxes = new CheckBox[items.length];
        for (int i = 0; i < items.length; i++) {
            String key = items[i][0];
            int labelRes = Integer.parseInt(items[i][1]);

            CheckBox cb = new CheckBox(this);
            cb.setText(getString(labelRes));
            cb.setTag(key);
            cb.setOnCheckedChangeListener((btn, checked) -> updateGroupCount(tvCount, groupBoxes));
            listContainer.addView(cb);

            groupBoxes[i] = cb;
            permissionBoxes.put(key, cb);
        }

        header.setOnClickListener(v -> {
            boolean willShow = listContainer.getVisibility() != View.VISIBLE;
            listContainer.setVisibility(willShow ? View.VISIBLE : View.GONE);
            ivExpand.setRotation(willShow ? 180f : 0f);
        });

        updateGroupCount(tvCount, groupBoxes);
    }

    private void updateGroupCount(TextView tvCount, CheckBox[] boxes) {
        if (tvCount == null || boxes == null) return;
        int checkedCount = 0;
        for (CheckBox cb : boxes) {
            if (cb.isChecked()) checkedCount++;
        }
        tvCount.setText(String.format(Locale.US, "%d/%d", checkedCount, boxes.length));
    }

    private void refreshCheckboxesState() {
        setBox("POS_OPEN", tempUser.canOpenPOS);
        setBox("POS_DISCOUNT", tempUser.canApplyDiscount);
        setBox("POS_CHANGE_PRICE", tempUser.canChangePrice);
        setBox("POS_DELETE_ITEM", tempUser.canDeleteItem);
        setBox("POS_RETURN", tempUser.canDoReturn);
        setBox("POS_VIEW_SALES", tempUser.canViewMySales);

        setBox("PUR_ACCESS", tempUser.canAccessPurchases);
        setBox("PUR_ADD", tempUser.canAddPurchaseInvoice);
        setBox("VIEW_COST", tempUser.canViewCostPrice);
        setBox("INV_ACCESS", tempUser.canAccessInventory);
        setBox("INV_EDIT_STOCK", tempUser.canEditStock);

        setBox("FIN_CAPITAL", tempUser.canViewCapital);
        setBox("VIEW_REPORTS", tempUser.canViewReports);
        setBox("FIN_EXPENSE", tempUser.canAddExpense);
        setBox("FIN_RECEIPT", tempUser.canCreateReceipt);
        setBox("FIN_PAYMENT", tempUser.canCreatePayment);

        setBox("ADMIN_USERS", tempUser.canManageUsers);
        setBox("ADMIN_SETTINGS", tempUser.canAccessSettings);
    }

    private void setBox(String key, boolean checked) {
        CheckBox cb = permissionBoxes.get(key);
        if (cb != null) cb.setChecked(checked);
    }

    private boolean isBoxChecked(String key) {
        CheckBox cb = permissionBoxes.get(key);
        return cb != null && cb.isChecked();
    }

    private void saveUserToDb() {
        String fullName = binding.etFullName.getText() != null ? binding.etFullName.getText().toString().trim() : "";
        String username = binding.etUsername.getText() != null ? binding.etUsername.getText().toString().trim() : "";
        String rawPass = binding.etPassword.getText() != null ? binding.etPassword.getText().toString().trim() : "";

        if (username.isEmpty()) {
            binding.etUsername.setError(getString(R.string.err_username_required));
            return;
        }
        if (!isEditMode && rawPass.isEmpty()) {
            binding.etPassword.setError(getString(R.string.err_password_required));
            return;
        }

        tempUser.fullName = fullName.isEmpty() ? username : fullName;
        tempUser.username = username;
        if (!rawPass.isEmpty()) {
            tempUser.passwordHash = SecurityHelper.hashPassword(rawPass);
        }
        tempUser.isActive = binding.swIsActive.isChecked();
        String roleInput = binding.actRoleTemplate.getText() != null ? binding.actRoleTemplate.getText().toString().trim() : "";
        if (!roleInput.isEmpty()) {
            tempUser.roleTitle = roleInput;
        }

        tempUser.canOpenPOS = isBoxChecked("POS_OPEN");
        tempUser.canApplyDiscount = isBoxChecked("POS_DISCOUNT");
        tempUser.canChangePrice = isBoxChecked("POS_CHANGE_PRICE");
        tempUser.canDeleteItem = isBoxChecked("POS_DELETE_ITEM");
        tempUser.canDoReturn = isBoxChecked("POS_RETURN");
        tempUser.canViewMySales = isBoxChecked("POS_VIEW_SALES");

        tempUser.canAccessPurchases = isBoxChecked("PUR_ACCESS");
        tempUser.canAddPurchaseInvoice = isBoxChecked("PUR_ADD");
        tempUser.canViewCostPrice = isBoxChecked("VIEW_COST");
        tempUser.canAccessInventory = isBoxChecked("INV_ACCESS");
        tempUser.canEditStock = isBoxChecked("INV_EDIT_STOCK");

        tempUser.canViewCapital = isBoxChecked("FIN_CAPITAL");
        tempUser.canViewReports = isBoxChecked("VIEW_REPORTS");
        tempUser.canAddExpense = isBoxChecked("FIN_EXPENSE");
        tempUser.canCreateReceipt = isBoxChecked("FIN_RECEIPT");
        tempUser.canCreatePayment = isBoxChecked("FIN_PAYMENT");

        tempUser.canManageUsers = isBoxChecked("ADMIN_USERS");
        tempUser.canAccessSettings = isBoxChecked("ADMIN_SETTINGS");
        tempUser.updatedAt = System.currentTimeMillis();

        Executors.newSingleThreadExecutor().execute(() -> {
            UserDao dao = AppDatabase.getDatabase(this).userDao();
            if (dao.countByUsername(username, tempUser.id) > 0) {
                runOnUiThread(() -> {
                    binding.etUsername.setError(getString(R.string.err_username_exists));
                    Toast.makeText(this, getString(R.string.err_username_exists), Toast.LENGTH_SHORT).show();
                });
                return;
            }
            if (isEditMode) {
                dao.update(tempUser);
            } else {
                dao.insert(tempUser);
            }
            runOnUiThread(() -> {
                Toast.makeText(this, getString(isEditMode ? R.string.msg_user_updated_successfully : R.string.msg_user_added_successfully), Toast.LENGTH_SHORT).show();
                finish();
            });
        });
    }
}
