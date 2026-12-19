package com.hpp.accountantpro.ui.partners;

import android.content.Intent;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;

import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.databinding.ActivityPartnersListBinding;
import com.hpp.accountantpro.ui.base.BasicActivity;
import com.hpp.accountantpro.ui.reports.AccountStatementActivity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class PartnersListActivity extends BasicActivity {

    private ActivityPartnersListBinding binding;
    private PartnersViewModel viewModel;
    private PartnersAdapter adapter;

    private List<Partner> allPartners = new ArrayList<>();
    private String currentQuery = "";
    private String activeTypeFilter = "ALL"; // ALL, CUSTOMER, SUPPLIER

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityPartnersListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        viewModel = new ViewModelProvider(this).get(PartnersViewModel.class);

        initFloatingToolbar(binding.getRoot(), binding.topBar.getRoot(), binding.topBar.toolbar,
                getString(R.string.partners_list_title), R.drawable.ic_back_arrow, null);

        setupRecyclerView();
        setupSearchAndFilters();

        binding.fabAddPartner.setOnClickListener(v ->
                startActivity(new Intent(this, AddPartnerActivity.class)));

        binding.btnOpenDebtCollection.setOnClickListener(v ->
                DebtCollectionBottomSheet.newInstance()
                        .show(getSupportFragmentManager(), "sheet_debt_collection"));

        viewModel.getAllPartners().observe(this, partners -> {
            allPartners = partners != null ? partners : new ArrayList<>();
            updateSummaryTotals();
            applyFilter();
        });
    }

    private void setupRecyclerView() {
        adapter = new PartnersAdapter(
                partner -> {
                    Intent intent = new Intent(this, AccountStatementActivity.class);
                    intent.putExtra(AccountStatementActivity.EXTRA_PARTNER_ID, partner.id);
                    intent.putExtra(AccountStatementActivity.EXTRA_ACCOUNT_ID, partner.accountId);
                    intent.putExtra(AccountStatementActivity.EXTRA_TITLE, partner.name);
                    startActivity(intent);
                },
                partner -> {
                    Intent intent = new Intent(this, AddPartnerActivity.class);
                    intent.putExtra(AddPartnerActivity.EXTRA_PARTNER_ID, partner.id);
                    startActivity(intent);
                }
        );
        binding.rvPartners.setLayoutManager(new LinearLayoutManager(this));
        binding.rvPartners.setAdapter(adapter);
    }

    private void setupSearchAndFilters() {
        binding.etSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                applyFilter();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        binding.chipGroupType.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            if (id == R.id.chipCustomers) activeTypeFilter = "CUSTOMER";
            else if (id == R.id.chipSuppliers) activeTypeFilter = "SUPPLIER";
            else activeTypeFilter = "ALL";
            applyFilter();
        });
    }

    private void updateSummaryTotals() {
        double receivables = 0.0;
        double payables = 0.0;
        for (Partner p : allPartners) {
            if ("SUPPLIER".equals(p.type)) {
                if (p.currentBalance > 0) payables += p.currentBalance;
                else if (p.currentBalance < 0) receivables += -p.currentBalance; // P1-8: مورد دفعنا له مقدماً
            } else {
                if (p.currentBalance > 0) receivables += p.currentBalance;
                else if (p.currentBalance < 0) payables += -p.currentBalance; // P1-8: عميل/BOTH علينا فيه
            }
        }
        binding.tvTotalReceivables.setText(String.format(Locale.US, "%,.2f", receivables));
        binding.tvTotalPayables.setText(String.format(Locale.US, "%,.2f", payables));
    }

    private void applyFilter() {
        List<Partner> filtered = new ArrayList<>();
        for (Partner p : allPartners) {
            boolean typeOk = "ALL".equals(activeTypeFilter)
                    || activeTypeFilter.equals(p.type)
                    || "BOTH".equals(p.type);
            if (!typeOk) continue;

            if (!currentQuery.isEmpty()) {
                boolean nameMatch = p.name != null && p.name.toLowerCase(Locale.ROOT).contains(currentQuery);
                boolean phoneMatch = p.phone != null && p.phone.toLowerCase(Locale.ROOT).contains(currentQuery);
                if (!nameMatch && !phoneMatch) continue;
            }
            filtered.add(p);
        }

        // ترتيب حسب أعلى رصيد ثم الاسم
        Collections.sort(filtered, (a, b) -> {
            int cmp = Double.compare(Math.abs(b.currentBalance), Math.abs(a.currentBalance));
            if (cmp != 0) return cmp;
            String na = a.name != null ? a.name : "";
            String nb = b.name != null ? b.name : "";
            return na.compareToIgnoreCase(nb);
        });

        adapter.setList(filtered);
        boolean empty = filtered.isEmpty();
        binding.rvPartners.setVisibility(empty ? View.GONE : View.VISIBLE);
        binding.layoutEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
    }
}
