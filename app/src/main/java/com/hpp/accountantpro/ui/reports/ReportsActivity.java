package com.hpp.accountantpro.ui.reports;

import android.os.Bundle;
import androidx.lifecycle.ViewModelProvider;
import com.google.android.material.tabs.TabLayoutMediator;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ActivityReportsBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import java.util.Calendar;

public class ReportsActivity extends BasicActivity {
    private ActivityReportsBinding binding;
    private ReportsViewModel sharedViewModel;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityReportsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        var user = com.hpp.accountantpro.utils.SessionManager.getInstance(this).getCurrentUser();
        if (!com.hpp.accountantpro.utils.StaffReports.allowed(user)) {
            finish();
            return;
        }
        int personal = com.hpp.accountantpro.utils.StaffReports.category(user);
        sharedViewModel = new ViewModelProvider(this).get(ReportsViewModel.class);

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(personal == 0 && !isAdvancedMode(this) ? R.string.merchant_reports : R.string.title_comprehensive_reports), R.drawable.ic_back_arrow, null);

        binding.viewPager.setAdapter(new androidx.viewpager2.adapter.FragmentStateAdapter(this) {
            @Override
            public int getItemCount() { return personal == 0 ? 5 : 1; }

            @Override
            public androidx.fragment.app.Fragment createFragment(int position) {
                return ReportListFragment.newInstance(personal == 0 ? position : personal);
            }
        });

        binding.chipGroupFilter.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            applyPeriodChip(checkedIds.get(0));
        });

        new TabLayoutMediator(binding.tabLayout, binding.viewPager, (tab, position) -> {
            switch (personal == 0 ? position : personal) {
                case 0: tab.setText(R.string.tab_financial); break;
                case 1: tab.setText(R.string.tab_sales); break;
                case 2: tab.setText(R.string.tab_purchases); break;
                case 4: tab.setText(R.string.tab_other107); break;
                case 3: tab.setText(R.string.tab_warehouses); break;
            }
        }).attach();

        // تطبيق الفترة الافتراضية (الشهر الحالي)
        if (personal != 0 && savedInstanceState == null) binding.chipGroupFilter.check(R.id.chip_today);
        applyPeriodChip(binding.chipGroupFilter.getCheckedChipId());
    }

    private void applyPeriodChip(int chipId) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 23);
        cal.set(Calendar.MINUTE, 59);
        cal.set(Calendar.SECOND, 59);
        cal.set(Calendar.MILLISECOND, 999);
        long to = cal.getTimeInMillis();

        cal.set(Calendar.HOUR_OF_DAY, 0);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);

        if (chipId == R.id.chip_week) {
            int firstDay = cal.getFirstDayOfWeek();
            int guard = 0;
            while (cal.get(Calendar.DAY_OF_WEEK) != firstDay && guard < 7) {
                cal.add(Calendar.DAY_OF_YEAR, -1);
                guard++;
            }
        } else if (chipId == R.id.chip_month) {
            cal.set(Calendar.DAY_OF_MONTH, 1);
        } else if (chipId == R.id.chip_year) {
            cal.set(Calendar.DAY_OF_YEAR, 1);
        }
        long from = cal.getTimeInMillis();
        sharedViewModel.setSharedDateRange(from, to);
    }
}
