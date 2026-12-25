package com.hpp.accountantpro.ui.settings;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.cloud.CloudEmployeeRepository;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.databinding.ActivityUsersListBinding;
import com.hpp.accountantpro.databinding.ItemUserCardBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.AppExecutors;
import com.hpp.accountantpro.utils.AppFontHelper;
import com.hpp.accountantpro.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class UsersActivity extends BasicActivity {

    private ActivityUsersListBinding binding;
    private UsersAdapter adapter;
    private User currentUser;
    private boolean canManage = false;
    private boolean isViewerSuperAdmin = false;

    private List<User> allUsers = new ArrayList<>();
    private String searchQuery = "";
    private int statusFilter = 0; // 0=All, 1=Active, 2=Suspended

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityUsersListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.users_management), R.drawable.ic_back_arrow, null);

        currentUser = SessionManager.getInstance(this).getCurrentUser();
        isViewerSuperAdmin = (currentUser != null && currentUser.isSuperAdmin);
        canManage = (currentUser != null && (currentUser.isSuperAdmin || currentUser.canManageUsers));

        binding.fabAddUser.setVisibility(canManage ? View.VISIBLE : View.GONE);
        binding.fabAddUser.setOnClickListener(v -> {
            if (!canManage) {
                Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
                return;
            }
            UserEditorBottomSheet.newInstance(null)
                    .show(getSupportFragmentManager(), "sheet_add_user");
        });

        setupRecyclerView();
        setupSearchAndFilters();

        AppDatabase.getDatabase(this).userDao().getAllUsers().observe(this, users -> {
            allUsers = users != null ? users : new ArrayList<>();
            updateSummaryKpis();
            applyFilter();
        });
    }

    private void setupRecyclerView() {
        adapter = new UsersAdapter(new UsersAdapter.UserActionListener() {
            @Override
            public void onEdit(User user) {
                if (!canManage || (user.isSuperAdmin && !isViewerSuperAdmin)) {
                    Toast.makeText(UsersActivity.this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
                    return;
                }
                UserEditorBottomSheet.newInstance(user.id)
                        .show(getSupportFragmentManager(), "sheet_edit_user");
            }

            @Override
            public void onToggleActive(User user, boolean newActiveState) {
                if (!canManage || (user.isSuperAdmin && !isViewerSuperAdmin)) {
                    Toast.makeText(UsersActivity.this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
                    applyFilter();
                    return;
                }
                if (currentUser != null && user.id != null && user.id.equals(currentUser.id) && !newActiveState) {
                    Toast.makeText(UsersActivity.this, getString(R.string.err_cannot_disable_self), Toast.LENGTH_LONG).show();
                    applyFilter();
                    return;
                }
                final long now = System.currentTimeMillis();
                AppExecutors.get().io().execute(() -> {
                    AppDatabase.getDatabase(getApplicationContext()).userDao()
                            .setUserActiveSync(user.id, newActiveState, now);
                    user.isActive = newActiveState;
                    user.updatedAt = now;
                    if (!user.isSuperAdmin) {
                        CloudEmployeeRepository.saveEmployeeToCloud(
                                getApplicationContext(), user, user.email, user.phone, true,
                                (statusCode, errorMsg) -> runOnUiThread(() -> {
                                    if (isFinishing() || isDestroyed()) return;
                                    if (statusCode == CloudEmployeeRepository.SAVE_OK
                                            || statusCode == CloudEmployeeRepository.SAVE_SKIPPED_OFFLINE_OR_GUEST) {
                                        Toast.makeText(UsersActivity.this,
                                                getString(newActiveState ? R.string.msg_user_status_active : R.string.msg_user_status_suspended),
                                                Toast.LENGTH_SHORT).show();
                                    } else {
                                        Toast.makeText(UsersActivity.this,
                                                errorMsg != null && !errorMsg.isEmpty() ? errorMsg : getString(R.string.err_no_permission),
                                                Toast.LENGTH_LONG).show();
                                    }
                                }));
                    } else {
                        runOnUiThread(() -> {
                            if (isFinishing() || isDestroyed()) return;
                            Toast.makeText(UsersActivity.this,
                                    getString(newActiveState ? R.string.msg_user_status_active : R.string.msg_user_status_suspended),
                                    Toast.LENGTH_SHORT).show();
                        });
                    }
                });
            }

            @Override
            public void onResetPassword(User user) {
                if (!canManage || (user.isSuperAdmin && !isViewerSuperAdmin)) {
                    Toast.makeText(UsersActivity.this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
                    return;
                }
                String displayName = (user.fullName != null && !user.fullName.isEmpty()) ? user.fullName : user.username;
                ResetPasswordBottomSheet.newInstance(user.id, displayName)
                        .show(getSupportFragmentManager(), "sheet_reset_password");
            }

            @Override
            public void onViewAuditLog(User user) {
                boolean isSelf = currentUser != null && user.id != null && user.id.equals(currentUser.id);
                if (!canManage && !isSelf) {
                    Toast.makeText(UsersActivity.this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
                    return;
                }
                String displayName = (user.fullName != null && !user.fullName.isEmpty()) ? user.fullName : user.username;
                UserAuditLogBottomSheet.newInstance(user.id, displayName)
                        .show(getSupportFragmentManager(), "sheet_user_audit_log");
            }
        });

        binding.rvUsers.setLayoutManager(new LinearLayoutManager(this));
        binding.rvUsers.setAdapter(adapter);
    }

    private void setupSearchAndFilters() {
        binding.etSearchUser.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                applyFilter();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        binding.chipGroupRoles.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) {
                statusFilter = 0;
                applyFilter();
                return;
            }
            int id = checkedIds.get(0);
            if (id == R.id.chipUsersActive) statusFilter = 1;
            else if (id == R.id.chipUsersSuspended) statusFilter = 2;
            else statusFilter = 0;
            applyFilter();
        });
    }

    private void updateSummaryKpis() {
        int total = allUsers.size();
        int active = 0;
        for (User u : allUsers) {
            if (u.isActive) active++;
        }
        int suspended = total - active;
        binding.tvTotalUsers.setText(String.format(Locale.US, "%d", total));
        binding.tvActiveUsers.setText(String.format(Locale.US, "%d", active));
        binding.tvInactiveUsers.setText(String.format(Locale.US, "%d", suspended));
    }

    private void applyFilter() {
        List<User> filtered = new ArrayList<>();
        for (User u : allUsers) {
            if (statusFilter == 1 && !u.isActive) continue;
            if (statusFilter == 2 && u.isActive) continue;

            if (!searchQuery.isEmpty()) {
                boolean matchName = u.fullName != null && u.fullName.toLowerCase(Locale.ROOT).contains(searchQuery);
                boolean matchUser = u.username != null && u.username.toLowerCase(Locale.ROOT).contains(searchQuery);
                boolean matchRole = u.roleTitle != null && u.roleTitle.toLowerCase(Locale.ROOT).contains(searchQuery);
                boolean matchDesc = u.jobDescription != null && u.jobDescription.toLowerCase(Locale.ROOT).contains(searchQuery);
                if (!matchName && !matchUser && !matchRole && !matchDesc) continue;
            }
            filtered.add(u);
        }
        adapter.setUsers(filtered, currentUser != null ? currentUser.id : "", canManage, isViewerSuperAdmin);
        boolean empty = filtered.isEmpty();
        binding.rvUsers.setVisibility(empty ? View.GONE : View.VISIBLE);
        binding.layoutEmptyUsers.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    static class UsersAdapter extends RecyclerView.Adapter<UsersAdapter.VH> {
        interface UserActionListener {
            void onEdit(User user);
            void onToggleActive(User user, boolean newActiveState);
            void onResetPassword(User user);
            void onViewAuditLog(User user);
        }

        private List<User> list = new ArrayList<>();
        private String selfId = "";
        private boolean canManage = false;
        private boolean viewerIsSuperAdmin = false;
        private final UserActionListener listener;

        UsersAdapter(UserActionListener listener) {
            this.listener = listener;
        }

        void setUsers(List<User> users, String selfId, boolean canManage, boolean viewerIsSuperAdmin) {
            this.list = users != null ? users : new ArrayList<>();
            this.selfId = selfId != null ? selfId : "";
            this.canManage = canManage;
            this.viewerIsSuperAdmin = viewerIsSuperAdmin;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ItemUserCardBinding b = ItemUserCardBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false);
            AppFontHelper.applyFontToViewTree(parent.getContext(), b.getRoot());
            return new VH(b);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            User u = list.get(position);
            holder.b.tvUserFullName.setText(u.fullName != null && !u.fullName.isEmpty() ? u.fullName : u.username);

            String meta = (u.username != null ? "@" + u.username : "")
                    + (u.phone != null && !u.phone.isEmpty() ? "  •  " + u.phone : "");
            holder.b.tvUserMeta.setText(meta);

            String role = (u.roleTitle != null && !u.roleTitle.isEmpty())
                    ? u.roleTitle : holder.itemView.getContext().getString(R.string.role_cashier);
            if (u.jobDescription != null && !u.jobDescription.trim().isEmpty()) {
                role = role + " • " + u.jobDescription.trim();
            }
            holder.b.tvUserRoleBadge.setText(role);
        if (u.employeeCode != null && !u.employeeCode.trim().isEmpty()) {
            holder.b.tvUserRoleBadge.append(" · " + u.employeeCode.trim());
        }

            String cap = (Math.abs(u.maxDiscountPercent - Math.rint(u.maxDiscountPercent)) < 0.001)
                    ? String.format(Locale.US, "%.0f", u.maxDiscountPercent)
                    : String.format(Locale.US, "%.1f", u.maxDiscountPercent);
            holder.b.tvUserLimits.setText(holder.itemView.getContext().getString(R.string.discount_cap_badge, cap));

            boolean isSelf = u.id != null && u.id.equals(selfId);
            boolean canModifyTarget = canManage && (!u.isSuperAdmin || viewerIsSuperAdmin);
            holder.b.swUserActive.setOnCheckedChangeListener(null);
            holder.b.swUserActive.setChecked(u.isActive);
            holder.b.swUserActive.setEnabled(canModifyTarget && !isSelf);
            holder.b.swUserActive.setOnCheckedChangeListener((btn, checked) -> listener.onToggleActive(u, checked));

            holder.b.btnEditUser.setVisibility(canModifyTarget ? View.VISIBLE : View.GONE);
            holder.b.btnResetPassword.setVisibility(canModifyTarget ? View.VISIBLE : View.GONE);
            holder.b.btnAuditLog.setVisibility((canManage || isSelf) ? View.VISIBLE : View.GONE);

            holder.b.getRoot().setOnClickListener(v -> listener.onEdit(u));
            holder.b.btnEditUser.setOnClickListener(v -> listener.onEdit(u));
            holder.b.btnResetPassword.setOnClickListener(v -> listener.onResetPassword(u));
            holder.b.btnAuditLog.setOnClickListener(v -> listener.onViewAuditLog(u));
        }

        @Override
        public int getItemCount() { return list.size(); }

        static class VH extends RecyclerView.ViewHolder {
            final ItemUserCardBinding b;
            VH(ItemUserCardBinding b) {
                super(b.getRoot());
                this.b = b;
            }
        }
    }
}
