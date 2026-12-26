package com.hpp.accountantpro.ui.main;

import androidx.appcompat.widget.SearchView;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.databinding.ActivityAllMovementsBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.StaffReports;
import java.util.*;

public class AllMovementsActivity extends BasicActivity implements SearchView.OnQueryTextListener {
    private ActivityAllMovementsBinding binding;
    private ActivityAdapter adapter;
    private boolean privacy;
    private List<MainViewModel.ActivityItem> history = Collections.emptyList();

    @Override protected void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        var session = SessionManager.getInstance(this);
        var user = session.getCurrentUser();
        if (!session.isLoggedIn() || user == null || (StaffReports.category(user)!=0
                && (!StaffReports.allowed(user) || (StaffReports.category(user)!=3 && !"CASHIER".equals(user.roleCode))))) {
            finish();
            return;
        }
        binding = ActivityAllMovementsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                "جميع النشاطات", R.drawable.ic_back_arrow, null);
        adapter = MainActivity.movementAdapter(this, user);
        privacy = PrefsManager.getInstance(this).getBoolean(PrefsManager.KEY_PRIVACY_MODE, false);
        adapter.setPrivacyMode(privacy);
        binding.list.setLayoutManager(new LinearLayoutManager(this));
        binding.list.setAdapter(adapter);
        if (StaffReports.category(user)==3) binding.categories.setVisibility(android.view.View.GONE);
        if ("CASHIER".equals(user.roleCode)) binding.purchases.setVisibility(android.view.View.GONE);
        binding.search.setOnQueryTextListener(this);
        binding.categories.setOnCheckedStateChangeListener((group, ids) ->
                onQueryTextChange(binding.search.getQuery().toString()));
        new ViewModelProvider(this).get(MainViewModel.class).loadHistory(rows -> {
            if (isFinishing() || isDestroyed()) return;
            history = rows;
            onQueryTextChange(binding.search.getQuery().toString());
        });
    }

    @Override public boolean onQueryTextSubmit(String text) { return onQueryTextChange(text); }

    @Override public boolean onQueryTextChange(String text) {
        String query = text.trim().toLowerCase(Locale.ROOT);
        var result = new ArrayList<MainViewModel.ActivityItem>();
        int selected = binding.categories.getCheckedChipId();
        ActivityFilter filter = selected == R.id.sales ? ActivityFilter.SALES
                : selected == R.id.purchases ? ActivityFilter.PURCHASES
                : selected == R.id.vouchers ? ActivityFilter.VOUCHERS
                : selected == R.id.returns ? ActivityFilter.RETURNS : ActivityFilter.ALL;
        for (var row : history) {
            if (filter.matches(row,query,privacy)) result.add(row);
        }
        binding.count.setText(result.isEmpty() ? "لا توجد نشاطات مطابقة" : "عدد النشاطات  "+result.size());
        adapter.setActivities(result);
        binding.list.scrollToPosition(0);
        return true;
    }
}
