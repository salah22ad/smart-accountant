package com.hpp.accountantpro.ui.settings;
import com.hpp.accountantpro.utils.AppExecutors;

import android.content.Context;
import android.os.Bundle;
import com.hpp.accountantpro.utils.NotificationHelper;
import com.google.firebase.firestore.Source;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.AutoCompleteTextView;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;

import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.UserDao;
import com.hpp.accountantpro.data.AppRepository;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.Employee;
import com.hpp.accountantpro.data.entities.Store;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.AppFontHelper;
import com.hpp.accountantpro.utils.RoleManager;
import com.hpp.accountantpro.data.cloud.CloudEmployeeRepository;
import com.hpp.accountantpro.utils.EmployeeAuthHelper;
import com.hpp.accountantpro.utils.SecurityHelper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;

import com.hpp.accountantpro.utils.EmployeeCodeHelper;
/**
 * شيت إضافة وتعديل الموظف وصلاحياته (Enterprise RBAC BottomSheet)
 * بديل عصري عن شاشة AddUserActivity المنفصلة.
 */
public class UserEditorBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private static final String ARG_USER_ID = "arg_user_id";

    private boolean bellReady;
    private static final String[] BELL_KEYS = {"sales","purchases","returns","vouchers","shifts","inventory","access","credit"};
    private User tempUser = new User();
    private boolean isEditMode = false;
    private String originalEmail = null;
    private String originalPhone = null;

    private String[] rolesDisplay;
    private final String[] rolesCodes = {
            RoleManager.ROLE_CASHIER,
            RoleManager.ROLE_SALES_REP,
            RoleManager.ROLE_PURCHASE_REP,
            RoleManager.ROLE_STORE_KEEPER,
            RoleManager.ROLE_ACCOUNTANT,
            RoleManager.ROLE_AUDITOR,
            RoleManager.ROLE_ADMIN
    };

    private List<Box> boxesList = new ArrayList<>();
    private List<Store> storesList = new ArrayList<>();
    private List<Employee> employeesList = new ArrayList<>();
    private String selectedBoxId = null;
    private String selectedStoreId = null;
    private String selectedEmployeeId = null;
    private boolean createNewEmployeeOnSave = true;

    private final Map<String, CheckBox> permissionBoxes = new LinkedHashMap<>();

    private TextView tvEditorTitle;
    private TextInputLayout tilPassword;
    private TextInputEditText etFullName, etUsername, etPassword, etPhone, etEmail, etMaxDiscount, etJobDescription;
    private MaterialSwitch swIsActive;
    private AutoCompleteTextView actRoleTemplate, actDefaultBox, actDefaultStore, actLinkedEmployee;
    private View cardEmployeeLink;
    private View btnSaveUser;
    private com.hpp.accountantpro.utils.ButtonProgress progress;

    public static UserEditorBottomSheet newInstance(@Nullable String editUserId) {
        UserEditorBottomSheet sheet = new UserEditorBottomSheet();
        Bundle args = new Bundle();
        if (editUserId != null && !editUserId.trim().isEmpty()) {
            args.putString(ARG_USER_ID, editUserId);
        }
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_user_editor;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View v, @Nullable Bundle savedInstanceState) {
        String editId = getArguments() != null ? getArguments().getString(ARG_USER_ID) : null;
        isEditMode = editId != null && !editId.trim().isEmpty();

        tvEditorTitle = v.findViewById(R.id.tvEditorTitle);
        tilPassword = v.findViewById(R.id.tilPassword);
        etFullName = v.findViewById(R.id.etFullName);
        etUsername = v.findViewById(R.id.etUsername);
        etPassword = v.findViewById(R.id.etPassword);
        etPhone = v.findViewById(R.id.etPhone);
        etEmail = v.findViewById(R.id.etEmail);
        etMaxDiscount = v.findViewById(R.id.etMaxDiscount);
        etJobDescription = v.findViewById(R.id.etJobDescription);
        swIsActive = v.findViewById(R.id.swIsActive);
        actRoleTemplate = v.findViewById(R.id.actRoleTemplate);
        actDefaultBox = v.findViewById(R.id.actDefaultBox);
        actDefaultStore = v.findViewById(R.id.actDefaultStore);
        actLinkedEmployee = v.findViewById(R.id.actLinkedEmployee);
        cardEmployeeLink = v.findViewById(R.id.cardEmployeeLink);
        btnSaveUser = v.findViewById(R.id.btnSaveUser);
        progress=new com.hpp.accountantpro.utils.ButtonProgress(btnSaveUser);

        tvEditorTitle.setText(isEditMode ? R.string.title_edit_user : R.string.user_details);
        if (isEditMode) {
            tilPassword.setHelperText(getString(R.string.password_leave_blank_hint));
        }
        hideInputFieldContainer(etUsername);

        setupRoleDropdown();
        setupOperationalSpinners();
        setupEmployeeLinkDropdown();
        buildPermissionGroups(v);
        bellReady=false;
        View group=v.findViewById(R.id.groupBell);
        group.setVisibility(View.GONE);
        String company=NotificationHelper.company(requireContext()), uid=NotificationHelper.uid();
        if (NotificationHelper.active(requireContext(),company,uid)) {
            NotificationHelper.member(company,uid).get(Source.SERVER).addOnSuccessListener(manager -> {
                if (!isAdded() || !group.isAttachedToWindow() || !NotificationHelper.manager(manager)) return;
                populateGroup(group,R.string.bell_group,R.drawable.ic_notifications,new String[][]{
                    {"bell_sales",String.valueOf(R.string.bell_sales)},
                    {"bell_purchases",String.valueOf(R.string.bell_purchases)},
                    {"bell_returns",String.valueOf(R.string.bell_returns)},
                    {"bell_vouchers",String.valueOf(R.string.bell_vouchers)},
                    {"bell_shifts",String.valueOf(R.string.bell_shifts)},
                    {"bell_inventory",String.valueOf(R.string.bell_inventory)},
                    {"bell_access",String.valueOf(R.string.bell_access)},
                    {"bell_credit",String.valueOf(R.string.bell_credit)}
                });
                if (!isEditMode) {
                    bellReady=true;
                    group.setVisibility(View.VISIBLE);
                } else NotificationHelper.member(company,editId).get(Source.SERVER).addOnSuccessListener(member -> {
                    if (!group.isAttachedToWindow() || !member.exists()) return;
                    for (String key:BELL_KEYS) setBox("bell_"+key,Boolean.TRUE.equals(member.get("notificationPrefs."+key)));
                    bellReady=true;
                    group.setVisibility(View.VISIBLE);
                });
            });
        }

        v.findViewById(R.id.btnSelectAllPerms).setOnClickListener(btn -> {
            RoleManager.grantAllPermissions(tempUser);
            etMaxDiscount.setText("100");
            refreshCheckboxesState();
        });
        v.findViewById(R.id.btnClearAllPerms).setOnClickListener(btn -> {
            RoleManager.resetPermissions(tempUser);
            etMaxDiscount.setText("0");
            refreshCheckboxesState();
        });

        if (isEditMode) {
            loadExistingUser(editId);
        } else {
            RoleManager.applyTemplate(requireContext(), tempUser, RoleManager.ROLE_CASHIER);
            actRoleTemplate.setText(rolesDisplay[0], false);
            etMaxDiscount.setText(String.format(Locale.US, "%.0f", tempUser.maxDiscountPercent));
            refreshCheckboxesState();
        }

        btnSaveUser.setOnClickListener(btn -> saveUserToDb());
    }

    private void setupRoleDropdown() {
        rolesDisplay = new String[]{
                getString(R.string.role_cashier),
                getString(R.string.role_sales_rep),
                getString(R.string.role_purchase_rep),
                getString(R.string.role_store_keeper),
                getString(R.string.role_accountant),
                getString(R.string.role_auditor),
                getString(R.string.system_admin)
        };

        ArrayAdapter<String> adapter = new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, rolesDisplay);
        actRoleTemplate.setAdapter(adapter);
        actRoleTemplate.setOnItemClickListener((parent, view, position, id) -> {
            String roleCode = rolesCodes[position];
            RoleManager.applyTemplate(requireContext(), tempUser, roleCode);
            tempUser.roleTitle = rolesDisplay[position];
            etMaxDiscount.setText(String.format(Locale.US, "%.0f", tempUser.maxDiscountPercent));
            refreshCheckboxesState();
        });
    }

    private void setupEmployeeLinkDropdown() {
        if (actLinkedEmployee == null) return;
        AppDatabase.getDatabase(requireContext()).employeeDao().getAllEmployees()
                .observe(getViewLifecycleOwner(), emps -> {
                    employeesList = emps != null ? emps : new ArrayList<>();
                    List<String> labels = new ArrayList<>();
                    labels.add(getString(R.string.link_employee_create_new_option));
                    labels.add(getString(R.string.link_employee_none_option));
                    for (Employee e : employeesList) {
                        String label = e.fullName != null ? e.fullName : "";
                        if (e.jobDescription != null && !e.jobDescription.trim().isEmpty()) {
                            label = label + " — " + e.jobDescription.trim();
                        }
                        labels.add(label);
                    }
                    actLinkedEmployee.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, labels));
                    refreshEmployeeLinkSelection();
                    actLinkedEmployee.setOnItemClickListener((p, v, pos, id) -> {
                        if (pos == 0) {
                            selectedEmployeeId = null;
                            createNewEmployeeOnSave = true;
                        } else if (pos == 1) {
                            selectedEmployeeId = null;
                            createNewEmployeeOnSave = false;
                        } else if (pos - 2 < employeesList.size()) {
                            Employee chosen = employeesList.get(pos - 2);
                            selectedEmployeeId = chosen.id;
                            createNewEmployeeOnSave = false;
                            if (chosen.fullName != null && !chosen.fullName.trim().isEmpty()) etFullName.setText(chosen.fullName);
                            if (chosen.phone != null && !chosen.phone.trim().isEmpty()) etPhone.setText(chosen.phone);
                            if (chosen.email != null && !chosen.email.trim().isEmpty()) etEmail.setText(chosen.email);
                            if (etJobDescription != null && chosen.jobDescription != null && !chosen.jobDescription.trim().isEmpty()) {
                                etJobDescription.setText(chosen.jobDescription);
                            }
                        }
                    });
                });
    }

    private void refreshEmployeeLinkSelection() {
        if (actLinkedEmployee == null) return;
        if (selectedEmployeeId != null) {
            for (Employee e : employeesList) {
                if (selectedEmployeeId.equals(e.id)) {
                    String label = e.fullName != null ? e.fullName : "";
                    if (e.jobDescription != null && !e.jobDescription.trim().isEmpty()) {
                        label = label + " — " + e.jobDescription.trim();
                    }
                    actLinkedEmployee.setText(label, false);
                    return;
                }
            }
        }
        actLinkedEmployee.setText(getString(createNewEmployeeOnSave
                ? R.string.link_employee_create_new_option
                : R.string.link_employee_none_option), false);
    }

    private void setupOperationalSpinners() {
        AppDatabase db = AppDatabase.getDatabase(requireContext());

        db.boxDao().getAllBoxes().observe(getViewLifecycleOwner(), boxes -> {
            boxesList = boxes != null ? boxes : new ArrayList<>();
            List<String> names = new ArrayList<>();
            names.add(getString(R.string.not_assigned_option));
            int selectedIdx = 0;
            for (int i = 0; i < boxesList.size(); i++) {
                Box b = boxesList.get(i);
                names.add(b.name);
                if (selectedBoxId != null && selectedBoxId.equals(b.id)) {
                    selectedIdx = i + 1;
                }
            }
            if (selectedBoxId != null && selectedIdx == 0) selectedBoxId = null;
            actDefaultBox.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, names));
            actDefaultBox.setText(names.get(selectedIdx), false);
            actDefaultBox.setOnItemClickListener((p, v, pos, id) ->
                    selectedBoxId = (pos == 0) ? null : boxesList.get(pos - 1).id);
        });

        db.storeDao().getAllStores().observe(getViewLifecycleOwner(), stores -> {
            storesList = stores != null ? stores : new ArrayList<>();
            List<String> names = new ArrayList<>();
            names.add(getString(R.string.not_assigned_option));
            int selectedIdx = 0;
            for (int i = 0; i < storesList.size(); i++) {
                Store s = storesList.get(i);
                names.add(s.name);
                if (selectedStoreId != null && selectedStoreId.equals(s.id)) {
                    selectedIdx = i + 1;
                }
            }
            if (selectedStoreId != null && selectedIdx == 0) selectedStoreId = null;
            actDefaultStore.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_dropdown_item_1line, names));
            actDefaultStore.setText(names.get(selectedIdx), false);
            actDefaultStore.setOnItemClickListener((p, v, pos, id) ->
                    selectedStoreId = (pos == 0) ? null : storesList.get(pos - 1).id);
        });
    }

    private void loadExistingUser(String userId) {
        Context appCtx = requireContext().getApplicationContext();
        AppExecutors.get().io().execute(() -> {
            User found = AppDatabase.getDatabase(appCtx).userDao().getUserByIdSync(userId);
            if (found != null && isAdded() && getActivity() != null) {
                tempUser = found;
                originalEmail = found.email;
                originalPhone = found.phone;
                selectedBoxId = found.defaultBoxId;
                selectedStoreId = found.defaultStoreId;
                selectedEmployeeId = found.employeeId;
                createNewEmployeeOnSave = false;
                getActivity().runOnUiThread(() -> {
                    if (cardEmployeeLink != null) {
                        cardEmployeeLink.setVisibility(tempUser.isSuperAdmin ? View.GONE : View.VISIBLE);
                    }
                    etFullName.setText(tempUser.fullName);
                    etUsername.setText(tempUser.username);
                    etPhone.setText(tempUser.phone != null ? tempUser.phone : "");
                    etEmail.setText(tempUser.email != null ? tempUser.email : "");
                    if (etJobDescription != null) {
                        etJobDescription.setText(tempUser.jobDescription != null ? tempUser.jobDescription : "");
                    }
                    etMaxDiscount.setText(String.format(Locale.US, "%.0f", tempUser.maxDiscountPercent));
                    refreshEmployeeLinkSelection();
                    if (tempUser.roleTitle != null && !tempUser.roleTitle.isEmpty()) {
                        actRoleTemplate.setText(tempUser.roleTitle, false);
                    }
                    swIsActive.setChecked(tempUser.isActive);
                    refreshCheckboxesState();
                });
            }
        });
    }

    private void buildPermissionGroups(@NonNull View root) {
        populateGroup(root.findViewById(R.id.groupSales), R.string.perm_group_sales, R.drawable.ic_point_of_sale,
                new String[][]{
                        {"POS_OPEN", String.valueOf(R.string.can_open_pos)},
                        {"POS_DISCOUNT", String.valueOf(R.string.perm_pos_discount_label)},
                        {"POS_CHANGE_PRICE", String.valueOf(R.string.perm_pos_change_price_label)},
                        {"POS_DELETE_ITEM", String.valueOf(R.string.perm_pos_delete_item_label)},
                        {"POS_RETURN", String.valueOf(R.string.perm_pos_return_label)},
                        {"POS_VIEW_SALES", String.valueOf(R.string.perm_pos_view_sales_label)},
                        {"POS_VIEW_OTHERS", String.valueOf(R.string.perm_pos_view_others_label)}
                });

        populateGroup(root.findViewById(R.id.groupPurchases), R.string.perm_group_purchases, R.drawable.ic_shopping_cart,
                new String[][]{
                        {"PUR_ACCESS", String.valueOf(R.string.perm_pur_access_label)},
                        {"PUR_ADD", String.valueOf(R.string.perm_pur_add_label)},
                        {"PUR_RETURN", String.valueOf(R.string.perm_pur_return_label)},
                        {"VIEW_COST", String.valueOf(R.string.perm_view_cost_label)}
                });

        populateGroup(root.findViewById(R.id.groupInventory), R.string.perm_group_inventory, R.drawable.ic_inventory,
                new String[][]{
                        {"INV_ACCESS", String.valueOf(R.string.perm_inv_access_label)},
                        {"INV_EDIT_STOCK", String.valueOf(R.string.perm_inv_edit_stock_label)}
                });

        populateGroup(root.findViewById(R.id.groupFinance), R.string.perm_group_finance, R.drawable.ic_account_balance_wallet,
                new String[][]{
                        {"FIN_RECEIPT", String.valueOf(R.string.perm_fin_receipt_label)},
                        {"FIN_PAYMENT", String.valueOf(R.string.perm_fin_payment_label)},
                        {"FIN_EXPENSE", String.valueOf(R.string.perm_fin_expense_label)},
                        {"FIN_TRANSFER", String.valueOf(R.string.perm_fin_transfer_label)},
                        {"FIN_CLOSE_SHIFT", String.valueOf(R.string.perm_fin_close_shift_label)},
            {"FIN_REQUIRE_SHIFT_OPEN", String.valueOf(R.string.perm_fin_require_shift_open_label)},
            {"FIN_TRANSIT_SHIFT_CLOSE", String.valueOf(R.string.perm_fin_transit_shift_close_label)}
                });

        populateGroup(root.findViewById(R.id.groupAccounting), R.string.perm_group_accounting, R.drawable.ic_account_tree,
                new String[][]{
                        {"ACC_CHART", String.valueOf(R.string.perm_acc_chart_label)},
                        {"ACC_JOURNAL", String.valueOf(R.string.perm_acc_journal_label)},
                        {"VIEW_REPORTS", String.valueOf(R.string.perm_view_reports_label)},
                        {"FIN_CAPITAL", String.valueOf(R.string.perm_fin_capital_label)},
                        {"REP_EXPORT", String.valueOf(R.string.perm_rep_export_label)}
                });

        populateGroup(root.findViewById(R.id.groupAdmin), R.string.perm_group_admin, R.drawable.ic_security,
                new String[][]{
                        {"ADMIN_USERS", String.valueOf(R.string.perm_admin_users_label)},
                        {"ADMIN_SETTINGS", String.valueOf(R.string.perm_admin_settings_label)},
                        {"ADMIN_BACKUP", String.valueOf(R.string.perm_admin_backup_label)}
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

        listContainer.setVisibility(View.GONE);
        ivExpand.setRotation(0f);
        listContainer.removeAllViews();

        final CheckBox[] groupBoxes = new CheckBox[items.length];
        for (int i = 0; i < items.length; i++) {
            String key = items[i][0];
            int labelRes = Integer.parseInt(items[i][1]);

            CheckBox cb = new CheckBox(requireContext());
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
            if (willShow) {
                AppFontHelper.applyFontToViewTree(requireContext(), listContainer);
            }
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
        setBox("POS_VIEW_OTHERS", tempUser.canViewOthersSales);

        setBox("PUR_ACCESS", tempUser.canAccessPurchases);
        setBox("PUR_ADD", tempUser.canAddPurchaseInvoice);
        setBox("PUR_RETURN", tempUser.canDoPurchaseReturn);
        setBox("VIEW_COST", tempUser.canViewCostPrice);

        setBox("INV_ACCESS", tempUser.canAccessInventory);
        setBox("INV_EDIT_STOCK", tempUser.canEditStock);

        setBox("FIN_RECEIPT", tempUser.canCreateReceipt);
        setBox("FIN_PAYMENT", tempUser.canCreatePayment);
        setBox("FIN_EXPENSE", tempUser.canAddExpense);
        setBox("FIN_TRANSFER", tempUser.canTransferBoxes);
        setBox("FIN_CLOSE_SHIFT", tempUser.canCloseShift);
        setBox("FIN_REQUIRE_SHIFT_OPEN", tempUser.requireShiftOpening);
        setBox("FIN_TRANSIT_SHIFT_CLOSE", tempUser.useTransitAccountOnShiftClose);

        setBox("ACC_CHART", tempUser.canManageAccounts);
        setBox("ACC_JOURNAL", tempUser.canManageJournals);
        setBox("VIEW_REPORTS", tempUser.canViewReports);
        setBox("FIN_CAPITAL", tempUser.canViewCapital);
        setBox("REP_EXPORT", tempUser.canExportReports);

        setBox("ADMIN_USERS", tempUser.canManageUsers);
        setBox("ADMIN_SETTINGS", tempUser.canAccessSettings);
        setBox("ADMIN_BACKUP", tempUser.canManageBackup);
    }

    private void setBox(String key, boolean checked) {
        CheckBox cb = permissionBoxes.get(key);
        if (cb != null) cb.setChecked(checked);
    }

    private boolean isBoxChecked(String key) {
        CheckBox cb = permissionBoxes.get(key);
        return cb != null && cb.isChecked();
    }

    private void hideInputFieldContainer(@Nullable View field) {
        if (field == null) return;
        android.view.ViewParent parent = field.getParent();
        for (int i = 0; i < 3 && parent != null; i++) {
            if (parent instanceof TextInputLayout) {
                ((View) parent).setVisibility(View.GONE);
                return;
            }
            parent = parent.getParent();
        }
        field.setVisibility(View.GONE);
    }

    private void saveUserToDb() {
        String fullName = etFullName.getText() != null ? etFullName.getText().toString().trim() : "";
        String rawPass = etPassword.getText() != null ? etPassword.getText().toString().trim() : "";
        String rawPhone = etPhone.getText() != null ? etPhone.getText().toString().trim() : "";
        String rawEmail = etEmail.getText() != null ? etEmail.getText().toString().trim() : "";
        String maxDiscStr = etMaxDiscount.getText() != null ? etMaxDiscount.getText().toString().trim() : "0";

        if (fullName.isEmpty()) {
            etFullName.setError(getString(R.string.err_fullname_required));
            etFullName.requestFocus();
            return;
        }
        if (!EmployeeAuthHelper.isValidEmail(rawEmail)) {
            etEmail.setError(getString(R.string.err_valid_email_required));
            etEmail.requestFocus();
            return;
        }
        if (!EmployeeAuthHelper.isValidPhone(rawPhone)) {
            etPhone.setError(getString(R.string.err_valid_phone_required));
            etPhone.requestFocus();
            return;
        }
        if (!isEditMode && rawPass.length() < 6) {
            etPassword.setError(getString(R.string.err_weak_password));
            etPassword.requestFocus();
            return;
        }
        if (isEditMode && !rawPass.isEmpty() && rawPass.length() < 6) {
            etPassword.setError(getString(R.string.err_weak_password));
            etPassword.requestFocus();
            return;
        }

        double maxDiscount = 0.0;
        try {
            maxDiscount = com.hpp.accountantpro.utils.NumericInputHelper.parseDouble(maxDiscStr, 0.0);
        } catch (Exception ignored) {}
        if (maxDiscount < 0.0 || maxDiscount > 100.0) {
            etMaxDiscount.setError(getString(R.string.err_invalid_discount_range));
            return;
        }

        final String normEmail = EmployeeAuthHelper.normalizeEmail(rawEmail);
        final String normPhone = EmployeeAuthHelper.normalizePhone(rawPhone);

        String jobDesc = (etJobDescription != null && etJobDescription.getText() != null)
                ? etJobDescription.getText().toString().trim() : "";
        tempUser.fullName = fullName;
        tempUser.email = normEmail;
        tempUser.phone = normPhone;
        tempUser.username = normEmail;
        tempUser.jobDescription = jobDesc.isEmpty() ? null : jobDesc;
        tempUser.employeeId = selectedEmployeeId;
        tempUser.defaultBoxId = selectedBoxId;
        tempUser.defaultStoreId = selectedStoreId;
        tempUser.maxDiscountPercent = maxDiscount;
        if (!rawPass.isEmpty()) {
            tempUser.passwordHash = SecurityHelper.hashPassword(rawPass);
        }
        tempUser.isActive = swIsActive.isChecked();
        if (bellReady) {
            tempUser.notificationPrefs=new java.util.HashMap<>();
            for (String key:BELL_KEYS) tempUser.notificationPrefs.put(key,isBoxChecked("bell_"+key));
        }
        if (tempUser.maxDevices < 1) tempUser.maxDevices = 1;
        String roleInput = actRoleTemplate.getText() != null ? actRoleTemplate.getText().toString().trim() : "";
        if (!roleInput.isEmpty()) {
            tempUser.roleTitle = roleInput;
        }

        tempUser.canOpenPOS = isBoxChecked("POS_OPEN");
        tempUser.canApplyDiscount = isBoxChecked("POS_DISCOUNT");
        tempUser.canChangePrice = isBoxChecked("POS_CHANGE_PRICE");
        tempUser.canDeleteItem = isBoxChecked("POS_DELETE_ITEM");
        tempUser.canDoReturn = isBoxChecked("POS_RETURN");
        tempUser.canViewMySales = isBoxChecked("POS_VIEW_SALES");
        tempUser.canViewOthersSales = isBoxChecked("POS_VIEW_OTHERS");

        tempUser.canAccessPurchases = isBoxChecked("PUR_ACCESS");
        tempUser.canAddPurchaseInvoice = isBoxChecked("PUR_ADD");
        tempUser.canDoPurchaseReturn = isBoxChecked("PUR_RETURN");
        tempUser.canViewCostPrice = isBoxChecked("VIEW_COST");

        tempUser.canAccessInventory = isBoxChecked("INV_ACCESS");
        tempUser.canEditStock = isBoxChecked("INV_EDIT_STOCK");

        tempUser.canCreateReceipt = isBoxChecked("FIN_RECEIPT");
        tempUser.canCreatePayment = isBoxChecked("FIN_PAYMENT");
        tempUser.canAddExpense = isBoxChecked("FIN_EXPENSE");
        tempUser.canTransferBoxes = isBoxChecked("FIN_TRANSFER");
        tempUser.canCloseShift = isBoxChecked("FIN_CLOSE_SHIFT");
        tempUser.requireShiftOpening = isBoxChecked("FIN_REQUIRE_SHIFT_OPEN");
        tempUser.useTransitAccountOnShiftClose = isBoxChecked("FIN_TRANSIT_SHIFT_CLOSE");

        tempUser.canManageAccounts = isBoxChecked("ACC_CHART");
        tempUser.canManageJournals = isBoxChecked("ACC_JOURNAL");
        tempUser.canViewReports = isBoxChecked("VIEW_REPORTS");
        tempUser.canViewCapital = isBoxChecked("FIN_CAPITAL");
        tempUser.canExportReports = isBoxChecked("REP_EXPORT");

        tempUser.canManageUsers = isBoxChecked("ADMIN_USERS");
        tempUser.canAccessSettings = isBoxChecked("ADMIN_SETTINGS");
        tempUser.canManageBackup = isBoxChecked("ADMIN_BACKUP");
        tempUser.updatedAt = System.currentTimeMillis();

        if (!isEditMode && !tempUser.isSuperAdmin) {
            try {
                com.hpp.accountantpro.utils.UsageLimitGuard.checkEmployeeRoleLimit(requireContext(),
                        tempUser.roleCode != null ? tempUser.roleCode : com.hpp.accountantpro.utils.RoleManager.ROLE_CASHIER);
            } catch (com.hpp.accountantpro.utils.UsageLimitExceededException __e) {
                com.hpp.accountantpro.utils.UsageLimitGuard.showLimitDialog(requireActivity(), __e);
                return;
            }
        }
        progress.busy(true);
        final Context appCtx = requireContext().getApplicationContext();
        final android.app.Application appObj = requireActivity().getApplication();
        AppExecutors.get().io().execute(() -> {
            UserDao dao = AppDatabase.getDatabase(appCtx).userDao();
            if (dao.countByEmailExcluding(normEmail, tempUser.id) > 0) {
                postFieldError(etEmail, R.string.err_email_exists_employee);
                return;
            }
            if (dao.countByPhoneExcluding(normPhone, tempUser.id) > 0) {
                postFieldError(etPhone, R.string.err_phone_exists_employee);
                return;
            }

            try {
                com.hpp.accountantpro.utils.DrawerPolicy.provision(AppDatabase.getDatabase(appCtx), tempUser);
            } catch (RuntimeException error) {
                new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                    if (!isAdded()) return;
                    progress.busy(false);
                    android.widget.Toast.makeText(appCtx, error.getMessage(), android.widget.Toast.LENGTH_LONG).show();
                });
                return;
            }
            if (tempUser.isSuperAdmin) {
                if (isEditMode) dao.update(tempUser); else dao.insert(tempUser);
                finishSaveOnUi(appCtx, isEditMode ? R.string.msg_user_updated_successfully : R.string.msg_user_added_successfully, null);
                return;
            }

            // ربط أو إنشاء سجل موظف جديد تلقائياً في قسم الموظفين والأستاذ العام (2103)
            if ((createNewEmployeeOnSave || tempUser.requireShiftOpening || "CASHIER".equals(tempUser.roleCode)) && (tempUser.employeeId == null || tempUser.employeeId.trim().isEmpty())) {
                Employee newEmp = new Employee();
                newEmp.fullName = tempUser.fullName;
                newEmp.phone = tempUser.phone;
                newEmp.email = tempUser.email;
                newEmp.jobTitle = tempUser.roleTitle;
                newEmp.jobDescription = tempUser.jobDescription;
                newEmp.isActive = tempUser.isActive;
                Employee savedEmp = AppRepository.getInstance(appObj).createEmployeeWithAccountSync(newEmp);
                if (savedEmp != null) {
                    tempUser.employeeId = savedEmp.id;
                }
            } else if (tempUser.employeeId != null && !tempUser.employeeId.trim().isEmpty()) {
                Employee linked = AppDatabase.getDatabase(appCtx).employeeDao().getEmployeeByIdSync(tempUser.employeeId);
                if (linked != null) {
                    linked.fullName = tempUser.fullName;
                    linked.phone = tempUser.phone;
                    linked.email = tempUser.email;
                    if (tempUser.jobDescription != null) linked.jobDescription = tempUser.jobDescription;
                    linked.isSynced = false;
                    linked.updatedAt = System.currentTimeMillis();
                    AppDatabase.getDatabase(appCtx).employeeDao().update(linked);
                    com.hpp.accountantpro.sync.SyncManager.triggerSync(appCtx);
                }
            }

            // فحص ومزامنة الموظف سحابياً مع فهرس الدخول employee_login_index
            CloudEmployeeRepository.saveEmployeeToCloud(appCtx, tempUser, originalEmail, originalPhone, isEditMode, (code, errMsg) -> {
                if (code == CloudEmployeeRepository.SAVE_CONFLICT_EMAIL) {
                    postFieldError(etEmail, R.string.err_email_exists_employee);
                    return;
                }
                if (code == CloudEmployeeRepository.SAVE_CONFLICT_PHONE) {
                    postFieldError(etPhone, R.string.err_phone_exists_employee);
                    return;
                }

                boolean guest = "GUEST".equals(com.hpp.accountantpro.utils.PrefsManager.getInstance(appCtx)
                        .getString(com.hpp.accountantpro.utils.PrefsManager.KEY_AUTH_TYPE, "GUEST"));
                if (code != CloudEmployeeRepository.SAVE_OK && !guest) {
                    new android.os.Handler(android.os.Looper.getMainLooper()).post(() -> {
                        if (!isAdded()) return;
                        progress.busy(false);
                        Toast.makeText(appCtx, R.string.employee_not_registered, Toast.LENGTH_LONG).show();
                    });
                    return;
                }
                AppExecutors.get().io().execute(() -> {
                    if (isEditMode) {
                        dao.update(tempUser);
                    } else {
                        dao.insert(tempUser);
                        com.hpp.accountantpro.utils.UsageLimitGuard.recordEmployeeAdded(appCtx,
                                tempUser.roleCode != null ? tempUser.roleCode : com.hpp.accountantpro.utils.RoleManager.ROLE_CASHIER);
                    }
                    com.hpp.accountantpro.sync.SyncManager.triggerSync(appCtx);
                    if (code == CloudEmployeeRepository.SAVE_OK) {
                        finishSaveOnUi(appCtx, R.string.msg_employee_synced_cloud, null);
                    } else if (code == CloudEmployeeRepository.SAVE_ERROR && errMsg != null) {
                        finishSaveOnUi(appCtx, R.string.err_employee_cloud_sync_failed, errMsg);
                    } else {
                        finishSaveOnUi(appCtx, isEditMode ? R.string.msg_user_updated_successfully : R.string.msg_user_added_successfully, null);
                    }
                });
            });
        });
    }

    private void postFieldError(TextInputEditText field, @StringRes int msgRes) {
        if (!isAdded() || getActivity() == null) return;
        getActivity().runOnUiThread(() -> {
            if (!isAdded()) return;
            progress.busy(false);
            String msg = getString(msgRes);
            field.setError(msg);
            field.requestFocus();
            Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
        });
    }

    private void finishSaveOnUi(Context appCtx, @StringRes int msgRes, @Nullable String arg) {
        if (!isAdded() || getActivity() == null) return;
        getActivity().runOnUiThread(() -> {
            if (!isAdded()) return;
            String msg = arg != null ? appCtx.getString(msgRes, arg) : appCtx.getString(msgRes);
            Toast.makeText(appCtx, msg, Toast.LENGTH_LONG).show();
            dismissAllowingStateLoss();
        });
    }
}
