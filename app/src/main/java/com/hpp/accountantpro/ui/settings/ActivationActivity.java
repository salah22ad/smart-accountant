package com.hpp.accountantpro.ui.settings;

import android.os.Bundle;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.hpp.accountantpro.databinding.ActivitySubscriptionBinding;
import com.hpp.accountantpro.utils.SessionManager;

public class ActivationActivity extends AppCompatActivity {

    private ActivitySubscriptionBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySubscriptionBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnSubscribe.setOnClickListener(v -> {
            // محاكاة عملية الدفع الناجحة
            Toast.makeText(this, "جاري معالجة الاشتراك...", Toast.LENGTH_SHORT).show();

            // تفعيل النسخة
            SessionManager.getInstance(this).activateProVersion();
            Toast.makeText(this, "مبروك! تم تفعيل النسخة الاحترافية", Toast.LENGTH_LONG).show();
            finish();
        });
    }
}