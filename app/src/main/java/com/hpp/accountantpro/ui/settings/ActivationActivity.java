package com.hpp.accountantpro.ui.settings;

import com.hpp.accountantpro.R;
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
            Toast.makeText(this, getString(R.string.msg_processing_subscription), Toast.LENGTH_SHORT).show();

            // تفعيل النسخة
            SessionManager.getInstance(this).activateProVersion();
            Toast.makeText(this, getString(R.string.msg_pro_activated), Toast.LENGTH_LONG).show();
            finish();
        });
    }
}