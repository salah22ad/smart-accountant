package com.hpp.accountantpro.ui.settings;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.AuditLog;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.databinding.ActivityUsersListBinding;
import com.hpp.accountantpro.databinding.ItemUserCardBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.SecurityHelper;
import com.hpp.accountantpro.utils.SessionManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class UsersActivity extends BasicActivity {

    private ActivityUsersListBinding binding;
    private UsersAdapter adapter;
    private User currentUser;
    private boolean canManage = false;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);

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
        canManage = (currentUser == null || currentUser.isSuperAdmin || currentUser.canManageUsers);

        binding.fabAddUser.setVisibility(canManage ? View.VISIBLE : View.GONE);
        binding.fabAddUser.setOnClickListener(v -> {
            if (!canManage) {
                Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
                return;
            }
            startActivity(new Intent(this, AddUserActivity.class));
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
                if (!canManage) {
                    Toast.makeText(UsersActivity.this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
                    return;
                }
                Intent intent = new Intent(UsersActivity.this, AddUserActivity.class);
                intent.putExtra(AddUserActivity.EXTRA_USER_ID, user.id);
                startActivity(intent);
            }

            @Override
            public void onToggleActive(User user, boolean newActiveState) {
                if (!canManage) return;
                if (currentUser != null && user.id.equals(currentUser.id) && !newActiveState) {
                    Toast.makeText(UsersActivity.this, getString(R.string.err_cannot_disable_self), Toast.LENGTH_LONG).show();
                    applyFilter();
                    return;
                }
                executor.execute(() -> {
                    AppDatabase.getDatabase(UsersActivity.this).userDao()
                            .setUserActiveSync(user.id, newActiveState, System.currentTimeMillis());
                    runOnUiThread(() -> Toast.makeText(UsersActivity.this,
                            getString(newActiveState ? R.string.msg_user_status_active : R.string.msg_user_status_suspended),
                            Toast.LENGTH_SHORT).show());
                });
            }

            @Override
            public void onResetPassword(User user) {
                if (!canManage) return;
                showResetPasswordDialog(user);
            }

            @Override
            public void onViewAuditLog(User user) {
                showUserAuditDialog(user);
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
            if (checkedIds.isEmpty()) return;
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
                if (!matchName && !matchUser && !matchRole) continue;
            }
            filtered.add(u);
        }
        adapter.setUsers(filtered, currentUser != null ? currentUser.id : "", canManage);
        boolean empty = filtered.isEmpty();
        binding.rvUsers.setVisibility(empty ? View.GONE : View.VISIBLE);
        binding.layoutEmptyUsers.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    private void showResetPasswordDialog(User user) {
        EditText etNewPass = new EditText(this);
        etNewPass.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        etNewPass.setHint(R.string.new_password_hint);

        LinearLayout wrap = new LinearLayout(this);
        wrap.setOrientation(LinearLayout.VERTICAL);
        wrap.setPadding(48, 24, 48, 8);
        wrap.addView(etNewPass);

        new MaterialAlertDialogBuilder(this)
                .setTitle(getString(R.string.action_reset_password) + " - " + (user.fullName != null ? user.fullName : user.username))
                .setView(wrap)
                .setPositiveButton(R.string.save, (d, w) -> {
                    String raw = etNewPass.getText().toString().trim();
                    if (raw.length() < 6) {
                        Toast.makeText(this, getString(R.string.err_weak_password), Toast.LENGTH_SHORT).show();
                        return;
                    }
                    String hash = SecurityHelper.hashPassword(raw);
                    executor.execute(() -> {
                        AppDatabase.getDatabase(this).userDao()
                                .updatePasswordHashSync(user.id, hash, System.currentTimeMillis());
                        runOnUiThread(() -> Toast.makeText(this, getString(R.string.msg_password_reset_done), Toast.LENGTH_SHORT).show());
                    });
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void showUserAuditDialog(User user) {
        executor.execute(() -> {
            List<AuditLog> logs = AppDatabase.getDatabase(this).auditLogDao().getLogsByUserIdSync(user.id);
            StringBuilder sb = new StringBuilder();
            if (logs == null || logs.isEmpty()) {
                sb.append(getString(R.string.no_audit_logs_user));
            } else {
                for (AuditLog l : logs) {
                    long ts = l.createdAt != null ? l.createdAt : System.currentTimeMillis();
                    sb.append("• ").append(sdf.format(new Date(ts))).append("\n")
                            .append("  ").append(l.actionType != null ? l.actionType : "-")
                            .append(" — ").append(l.details != null ? l.details : "")
                            .append("\n\n");
                }
            }
            String displayName = (user.fullName != null && !user.fullName.isEmpty()) ? user.fullName : user.username;
            runOnUiThread(() -> new MaterialAlertDialogBuilder(this)
                    .setTitle(getString(R.string.audit_log_title, displayName))
                    .setMessage(sb.toString().trim())
                    .setPositiveButton(R.string.close, null)
                    .show());
        });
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
        private final UserActionListener listener;

        UsersAdapter(UserActionListener listener) {
            this.listener = listener;
        }

        void setUsers(List<User> users, String selfId, boolean canManage) {
            this.list = users != null ? users : new ArrayList<>();
            this.selfId = selfId != null ? selfId : "";
            this.canManage = canManage;
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ItemUserCardBinding b = ItemUserCardBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false);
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
            holder.b.tvUserRoleBadge.setText(role);

            String cap = String.format(Locale.US, "%.0f", u.maxDiscountPercent);
            holder.b.tvUserLimits.setText(holder.itemView.getContext().getString(R.string.discount_cap_badge, cap));

            boolean isSelf = u.id != null && u.id.equals(selfId);
            holder.b.swUserActive.setOnCheckedChangeListener(null);
            holder.b.swUserActive.setChecked(u.isActive);
            holder.b.swUserActive.setEnabled(canManage && !isSelf);
            holder.b.swUserActive.setOnCheckedChangeListener((btn, checked) -> listener.onToggleActive(u, checked));

            holder.b.btnEditUser.setVisibility(canManage ? View.VISIBLE : View.GONE);
            holder.b.btnResetPassword.setVisibility(canManage ? View.VISIBLE : View.GONE);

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
