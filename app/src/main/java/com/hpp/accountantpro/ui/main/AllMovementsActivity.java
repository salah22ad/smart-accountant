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
    private List<MainViewModel.ActivityItem> history = Collections.emptyList();

    @Override protected void onCreate(android.os.Bundle state) {
        super.onCreate(state);
        var session = SessionManager.getInstance(this);
        var user = session.getCurrentUser();
        if (!session.isLoggedIn() || user == null || StaffReports.category(user) != 0) {
            finish();
            return;
        }
        binding = ActivityAllMovementsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                "جميع النشاطات", R.drawable.ic_back_arrow, null);
        adapter = MainActivity.movementAdapter(this, user);
        adapter.setPrivacyMode(PrefsManager.getInstance(this).getBoolean(PrefsManager.KEY_PRIVACY_MODE, false));
        binding.list.setLayoutManager(new LinearLayoutManager(this));
        binding.list.setAdapter(adapter);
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
        for (var row : history) {
            if (selected == R.id.sales && (row.isReturn || row.type != MainViewModel.ActivityItem.TYPE_INVOICE)) continue;
            if (selected == R.id.purchases && (row.isReturn || row.type != MainViewModel.ActivityItem.TYPE_PURCHASE)) continue;
            if (selected == R.id.vouchers && row.type != MainViewModel.ActivityItem.TYPE_PAYMENT
                    && row.type != MainViewModel.ActivityItem.TYPE_RECEIPT) continue;
            if (selected == R.id.returns && !row.isReturn) continue;
            if (query.isEmpty() || (row.title+" "+row.description+" "+row.amount).toLowerCase(Locale.ROOT).contains(query))
                result.add(row);
        }
        binding.count.setText(result.isEmpty() ? "لا توجد نشاطات مطابقة" : "عدد النشاطات  "+result.size());
        adapter.setActivities(result);
        binding.list.scrollToPosition(0);
        return true;
    }
}
