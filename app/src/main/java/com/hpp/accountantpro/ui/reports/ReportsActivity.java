package com.hpp.accountantpro.ui.reports;

import com.hpp.accountantpro.ui.base.BasicActivity;
import android.os.Bundle;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.tabs.TabLayoutMediator;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ActivityReportsBinding;

public class ReportsActivity extends BasicActivity {
    // كود بسيط لربط الفراجمينت بالتابات
    private ActivityReportsBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityReportsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.title_comprehensive_reports), R.drawable.ic_back_arrow, null);

        // نستخدم Adapter داخلي بسيط للتابات
        binding.viewPager.setAdapter(new androidx.viewpager2.adapter.FragmentStateAdapter(this) {
            @Override
            public int getItemCount() { return 4; } // مالية، مبيعات، مشتريات، مخازن

            @Override
            public androidx.fragment.app.Fragment createFragment(int position) {
                return ReportListFragment.newInstance(position);
            }
        });
        binding.chipGroupFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);

            // إرسال الأمر للـ Fragments الموجودة في الـ ViewPager لتحديث البيانات
            // يمكن استخدام ViewModel مشترك (SharedViewModel) لهذا الغرض

            if (id == R.id.chip_today) {
                // فلتر اليوم
            } else if (id == R.id.chip_week) {
                // فلتر الأسبوع
            } else if (id == R.id.chip_month) {
                // فلتر الشهر
            }
        });
        new TabLayoutMediator(binding.tabLayout, binding.viewPager, (tab, position) -> {
            switch (position) {
                case 0: tab.setText(R.string.tab_financial); break;
                case 1: tab.setText(R.string.tab_sales); break;
                case 2: tab.setText(R.string.tab_purchases); break;
                case 3: tab.setText(R.string.tab_warehouses); break;
            }
        }).attach();
    }
}