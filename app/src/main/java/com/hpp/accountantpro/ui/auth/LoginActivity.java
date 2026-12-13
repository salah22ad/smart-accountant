package com.hpp.accountantpro.ui.auth;

import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.R;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import com.hpp.accountantpro.databinding.ActivityLoginBinding;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.main.MainActivity;
import com.hpp.accountantpro.utils.SecurityHelper;
import com.hpp.accountantpro.utils.SessionManager;

public class LoginActivity extends BasicActivity {

    private ActivityLoginBinding binding;
    private AuthViewModel viewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        setupEdgeToEdge(binding.getRoot(), null, null);

        // التحقق: إذا كان المستخدم مسجل دخول مسبقاً، انتقل للرئيسية
        if (SessionManager.getInstance(this).isLoggedIn()) {
            goToMain();
            return;
        }

        viewModel = new ViewModelProvider(this).get(AuthViewModel.class);

        binding.btnLogin.setOnClickListener(v -> attemptLogin());
    }

    private void attemptLogin() {
        String username = binding.etUsername.getText().toString().trim();
        String password = binding.etPassword.getText().toString().trim();

        if (username.isEmpty() || password.isEmpty()) {
            binding.etUsername.setError(getString(R.string.err_required));
            return;
        }

        binding.progressBar.setVisibility(View.VISIBLE);
        binding.btnLogin.setEnabled(false);

        // 1. تشفير كلمة المرور للمقارنة
        String passwordHash = SecurityHelper.hashPassword(password);

        // 2. طلب الدخول من قاعدة البيانات
        androidx.lifecycle.LiveData<User> loginLive = viewModel.login(username, passwordHash);
        loginLive.removeObservers(this);
        loginLive.observe(this, user -> {
            binding.progressBar.setVisibility(View.GONE);
            binding.btnLogin.setEnabled(true);

            if (user != null) {
                if (!user.isActive) {
                    Toast.makeText(this, getString(R.string.err_account_disabled), Toast.LENGTH_LONG).show();
                    return;
                }

                // 3. نجاح الدخول -> حفظ الجلسة
                SessionManager.getInstance(this).loginUser(user);
                
                // 4. الانتقال للرئيسية
                goToMain();
            } else {
                Toast.makeText(this, getString(R.string.err_invalid_credentials), Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void goToMain() {
        Intent intent = new Intent(this, MainActivity.class);
        startActivity(intent);
        finish(); // إغلاق شاشة الدخول حتى لا يعود لها بالزر الخلفي
    }
}