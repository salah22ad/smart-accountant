package com.hpp.accountantpro.ui.settings;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.BasicActivity;
import android.content.Intent;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.databinding.ActivityUsersListBinding;
import java.util.concurrent.Executors;

public class UsersActivity extends BasicActivity {

    private ActivityUsersListBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityUsersListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.users_management), R.drawable.ic_back_arrow, null);

        binding.fabAddUser.setOnClickListener(v -> startActivity(new Intent(this, AddUserActivity.class)));

        binding.rvUsers.setLayoutManager(new LinearLayoutManager(this));

        // تحميل المستخدمين
        AppDatabase.getDatabase(this).userDao().getAllUsers().observe(this, users -> {
            // هنا نستخدم UsersAdapter (بسيط يعرض الاسم والدور)
            // UsersAdapter adapter = new UsersAdapter(users);
            // binding.rvUsers.setAdapter(adapter);
        });
    }
}