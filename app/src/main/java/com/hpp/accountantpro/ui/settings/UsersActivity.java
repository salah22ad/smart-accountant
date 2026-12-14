package com.hpp.accountantpro.ui.settings;

import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.databinding.ActivityUsersListBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;

public class UsersActivity extends BasicActivity {

    private ActivityUsersListBinding binding;
    private UsersAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityUsersListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.users_management), R.drawable.ic_back_arrow, null);

        User current = SessionManager.getInstance(this).getCurrentUser();
        boolean canManage = current == null || current.isSuperAdmin || current.canManageUsers;

        binding.fabAddUser.setVisibility(canManage ? View.VISIBLE : View.GONE);
        binding.fabAddUser.setOnClickListener(v -> {
            if (!canManage) {
                Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
                return;
            }
            startActivity(new Intent(this, AddUserActivity.class));
        });

        adapter = new UsersAdapter(user -> {
            if (!canManage) {
                Toast.makeText(this, getString(R.string.err_no_permission), Toast.LENGTH_SHORT).show();
                return;
            }
            Intent intent = new Intent(this, AddUserActivity.class);
            intent.putExtra(AddUserActivity.EXTRA_USER_ID, user.id);
            startActivity(intent);
        });
        binding.rvUsers.setLayoutManager(new LinearLayoutManager(this));
        binding.rvUsers.setAdapter(adapter);

        AppDatabase.getDatabase(this).userDao().getAllUsers().observe(this, users ->
                adapter.setUsers(users != null ? users : new ArrayList<>()));
    }

    static class UsersAdapter extends RecyclerView.Adapter<UsersAdapter.VH> {
        interface OnUserClick { void onClick(User user); }

        private List<User> list = new ArrayList<>();
        private final OnUserClick onClick;

        UsersAdapter(OnUserClick onClick) {
            this.onClick = onClick;
        }

        void setUsers(List<User> users) {
            this.list = users != null ? users : new ArrayList<>();
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_partner_card, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            User u = list.get(position);
            holder.tvName.setText(u.fullName != null && !u.fullName.isEmpty() ? u.fullName : u.username);
            String role = u.roleTitle != null && !u.roleTitle.isEmpty() ? u.roleTitle : "";
            String sub = (u.username != null ? "@" + u.username : "") + (!role.isEmpty() ? "  •  " + role : "");
            holder.tvPhone.setText(sub);
            holder.tvBalance.setText(holder.itemView.getContext().getString(
                    u.isActive ? R.string.active : R.string.inactive));
            holder.tvBalance.setTextColor(ContextCompat.getColor(holder.itemView.getContext(),
                    u.isActive ? R.color.credit_color : R.color.debit_color));

            holder.ivIcon.setImageResource(R.drawable.ic_person);
            ImageViewCompat.setImageTintList(holder.ivIcon,
                    ColorStateList.valueOf(ContextCompat.getColor(holder.itemView.getContext(), R.color.icon_users)));

            holder.itemView.setOnClickListener(v -> onClick.onClick(u));
            if (holder.btnEdit != null) {
                holder.btnEdit.setVisibility(View.VISIBLE);
                holder.btnEdit.setOnClickListener(v -> onClick.onClick(u));
            }
        }

        @Override
        public int getItemCount() { return list.size(); }

        static class VH extends RecyclerView.ViewHolder {
            final TextView tvName, tvPhone, tvBalance;
            final ImageView ivIcon;
            final View btnEdit;

            VH(View itemView) {
                super(itemView);
                tvName = itemView.findViewById(R.id.tvPartnerName);
                tvPhone = itemView.findViewById(R.id.tvPhone);
                tvBalance = itemView.findViewById(R.id.tvBalance);
                ivIcon = itemView.findViewById(R.id.ivTypeIcon);
                btnEdit = itemView.findViewById(R.id.btnEditPartner);
            }
        }
    }
}
