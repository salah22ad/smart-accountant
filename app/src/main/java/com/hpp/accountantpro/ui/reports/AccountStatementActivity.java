package com.hpp.accountantpro.ui.reports;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.BasicActivity;
import android.os.Bundle;
import android.widget.ArrayAdapter;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.databinding.ActivityAccountStatementBinding;
import java.util.ArrayList;

public class AccountStatementActivity extends BasicActivity {
    // هذا النشاط يحتاج لمنطق خاص لجلب الحركات (فواتير + سندات) ودمجها
    // سيتم استخدام ReportsViewModel لذلك
    private ActivityAccountStatementBinding binding;
    private ReportsViewModel viewModel;
    private String selectedPartnerId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAccountStatementBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.account_statement), R.drawable.ic_back_arrow, null);

        viewModel = new ViewModelProvider(this).get(ReportsViewModel.class);

        // ... كود تحميل الشركاء في AutoComplete ...
        // ... كود زر البحث ...

//        binding.btnShowReport.setOnClickListener(v -> {
//            if(selectedPartnerId != null) {
//                // viewModel.getAccountStatement(selectedPartnerId...);
//            }
//        });
    }
}