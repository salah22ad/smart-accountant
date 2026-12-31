package com.hpp.accountantpro.ui.partners;
import com.hpp.accountantpro.utils.AppExecutors;

import com.hpp.accountantpro.utils.DebtAging;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.textfield.TextInputEditText;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.dao.PartnerDao;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.ui.reports.AccountStatementActivity;
import com.hpp.accountantpro.ui.vouchers.QuickVoucherBottomSheet;
import com.hpp.accountantpro.utils.DebtCollectionHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import com.hpp.accountantpro.utils.UIHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;

/**
 * شيت متابعة الديون وأعمار الذمم وتذكير واتساب (Sheet-First — Android 17 M3 Expressive).
 * يعرض العملاء والموردين ذوي الأرصدة القائمة مرتّبين تنازلياً مع تصنيف أعمار الذمم (0-30 / 31-60 / +60 يوماً)،
 * ويتيح إرسال تذكير جاهز عبر واتساب أو تحصيل/سداد فوري عبر QuickVoucherBottomSheet أو فتح كشف الحساب.
 */
public class DebtCollectionBottomSheet extends ExpressiveBottomSheetDialogFragment {

    public interface OnDebtUpdatedListener {
        void onDebtUpdated();
    }

    private OnDebtUpdatedListener listener;
    private AppDatabase db;
    private PrefsManager prefs;
    private User currentUser;

    private TextView tabDebtCustomers, tabDebtSuppliers;
    private TextView tvDebtTotalLabel, tvDebtTotalAmount, tvDebtEmpty;
    private TextView pillAgingAll, pillAging0_30, pillAging31_60, pillAging61Plus, future, unknown, today;
    private TextInputEditText etDebtSearch;
    private RecyclerView rvDebts;

    private List<PartnerDao.PartnerDebtRow> allDebts = new ArrayList<>();
    private boolean showSuppliers = false;
    private int activeBucket = DebtCollectionHelper.BUCKET_ALL;
    private String searchQuery = "";
    private DebtAdapter adapter;

    public static DebtCollectionBottomSheet newInstance() {
        return new DebtCollectionBottomSheet();
    }

    public void setOnDebtUpdatedListener(@Nullable OnDebtUpdatedListener listener) {
        this.listener = listener;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_debt_collection;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        db = AppDatabase.getDatabase(requireContext());
        prefs = PrefsManager.getInstance(requireContext());
        currentUser = SessionManager.getInstance(requireContext()).getCurrentUser();

        tabDebtCustomers = view.findViewById(R.id.tabDebtCustomers);
        tabDebtSuppliers = view.findViewById(R.id.tabDebtSuppliers);
        tvDebtTotalLabel = view.findViewById(R.id.tvDebtTotalLabel);
        tvDebtTotalAmount = view.findViewById(R.id.tvDebtTotalAmount);
        tvDebtEmpty = view.findViewById(R.id.tvDebtEmpty);
        today=view.findViewById(R.id.pillAgingToday);
        today.setOnClickListener(v->selectAgingBucket(DebtAging.TODAY));
        future = view.findViewById(R.id.pillAgingFuture);
        unknown = view.findViewById(R.id.pillAgingUnknown);
        future.setOnClickListener(v -> selectAgingBucket(DebtAging.FUTURE));
        unknown.setOnClickListener(v -> selectAgingBucket(DebtAging.UNKNOWN));
        pillAgingAll = view.findViewById(R.id.pillAgingAll);
        pillAging0_30 = view.findViewById(R.id.pillAging0_30);
        pillAging31_60 = view.findViewById(R.id.pillAging31_60);
        pillAging61Plus = view.findViewById(R.id.pillAging61Plus);
        etDebtSearch = view.findViewById(R.id.etDebtSearch);
        rvDebts = view.findViewById(R.id.rvDebts);

        view.findViewById(R.id.btnCloseDebtSheet).setOnClickListener(v -> dismiss());

        adapter = new DebtAdapter();
        rvDebts.setLayoutManager(new LinearLayoutManager(requireContext()));
        rvDebts.setAdapter(adapter);

        tabDebtCustomers.setOnClickListener(v -> selectPartnerGroup(false));
        tabDebtSuppliers.setOnClickListener(v -> selectPartnerGroup(true));

        pillAgingAll.setOnClickListener(v -> selectAgingBucket(DebtCollectionHelper.BUCKET_ALL));
        pillAging0_30.setOnClickListener(v -> selectAgingBucket(DebtAging.LATE_1_30));
        pillAging31_60.setOnClickListener(v -> selectAgingBucket(DebtCollectionHelper.BUCKET_31_60));
        pillAging61Plus.setOnClickListener(v -> selectAgingBucket(DebtCollectionHelper.BUCKET_61_PLUS));

        etDebtSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s != null ? s.toString().trim().toLowerCase(Locale.ROOT) : "";
                applyFilterAndRefresh();
            }
            @Override public void afterTextChanged(Editable s) {}
        });

        loadDebts();
    }

    private void loadDebts() {
        AppExecutors.get().io().execute(() -> {
            List<PartnerDao.PartnerDebtRow> rows = db.runInTransaction(() -> {
                List<PartnerDao.PartnerDebtRow> result = db.partnerDao().getPartnersWithDebtSync();
                java.util.Map<String,List<DebtAging.Movement>> groups = new java.util.HashMap<>();
                for (DebtAging.Movement m : db.partnerDao().debtMovements())
                    groups.computeIfAbsent(m.partnerId, id -> new ArrayList<>()).add(m);
                long now = System.currentTimeMillis();
                for (PartnerDao.PartnerDebtRow row : result)
                    row.aging = new DebtAging(groups.getOrDefault(row.id, java.util.Collections.emptyList()), row.currentBalance, now);
                return result;
            });
            if (!isAdded()) return;
            requireActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                allDebts = rows != null ? rows : new ArrayList<>();
                applyFilterAndRefresh();
            });
        });
    }

    private void selectPartnerGroup(boolean suppliers) {
        showSuppliers = suppliers;
        int activeColor = ContextCompat.getColor(requireContext(), android.R.color.white);
        int mutedColor = ContextCompat.getColor(requireContext(), R.color.secondary_text_color);

        tabDebtCustomers.setBackgroundResource(!suppliers ? R.drawable.bg_currency_pill_selected : R.drawable.bg_currency_pill_normal);
        tabDebtCustomers.setTextColor(!suppliers ? activeColor : mutedColor);
        tabDebtSuppliers.setBackgroundResource(suppliers ? R.drawable.bg_currency_pill_selected : R.drawable.bg_currency_pill_normal);
        tabDebtSuppliers.setTextColor(suppliers ? activeColor : mutedColor);

        tvDebtTotalLabel.setText(suppliers ? R.string.debt_total_payables : R.string.debt_total_receivables);
        applyFilterAndRefresh();
    }

    private void selectAgingBucket(int bucket) {
        activeBucket = bucket;
        TextView[] pills = {pillAgingAll, pillAging0_30, pillAging31_60, pillAging61Plus, future, unknown, today};
        int[] values = {
                DebtCollectionHelper.BUCKET_ALL,
                DebtAging.LATE_1_30,
                DebtCollectionHelper.BUCKET_31_60,
                DebtCollectionHelper.BUCKET_61_PLUS, DebtAging.FUTURE, DebtAging.UNKNOWN, DebtAging.TODAY
        };
        int activeColor = ContextCompat.getColor(requireContext(), android.R.color.white);
        int mutedColor = ContextCompat.getColor(requireContext(), R.color.secondary_text_color);
        for (int i = 0; i < pills.length; i++) {
            boolean sel = (values[i] == bucket);
            pills[i].setBackgroundResource(sel ? R.drawable.bg_currency_pill_selected : R.drawable.bg_currency_pill_normal);
            pills[i].setTextColor(sel ? activeColor : mutedColor);
        }
        applyFilterAndRefresh();
    }

    private void applyFilterAndRefresh() {
        long now = System.currentTimeMillis();
        List<PartnerDao.PartnerDebtRow> filtered = new ArrayList<>();
        double total = 0.0;
        for (PartnerDao.PartnerDebtRow r : allDebts) {
            boolean isSup = "SUPPLIER".equals(r.type);
            boolean groupOk = showSuppliers ? (isSup || "BOTH".equals(r.type)) : (!isSup || "BOTH".equals(r.type));
            if (!groupOk) continue;

            if (activeBucket != DebtCollectionHelper.BUCKET_ALL) {
                if (r.aging.amount(activeBucket) == 0) continue;
            }
            if (!searchQuery.isEmpty()) {
                boolean nameHit = r.name != null && r.name.toLowerCase(Locale.ROOT).contains(searchQuery);
                boolean phoneHit = r.phone != null && r.phone.toLowerCase(Locale.ROOT).contains(searchQuery);
                if (!nameHit && !phoneHit) continue;
            }
            filtered.add(r);
            total += r.aging.amount(activeBucket);
        }

        tvDebtTotalAmount.setText(UIHelper.formatCurrency(total, prefs));
        tvDebtTotalAmount.setTextColor(ContextCompat.getColor(requireContext(),
                showSuppliers ? R.color.error_color : R.color.primary_color));

        adapter.setItems(filtered);
        boolean empty = filtered.isEmpty();
        rvDebts.setVisibility(empty ? View.GONE : View.VISIBLE);
        tvDebtEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
    }

    private void sendWhatsAppReminder(PartnerDao.PartnerDebtRow row) {
        boolean isArabic=DebtCollectionHelper.arabicReminder(
                com.hpp.accountantpro.ui.base.BasicActivity.getSavedLanguage(requireContext()),
                getResources().getConfiguration().getLocales().get(0));
        String shopName=DebtCollectionHelper.businessName(prefs.getString(PrefsManager.KEY_SHOP_NAME_AR,""),
                prefs.getString(PrefsManager.KEY_SHOP_NAME_EN,""),isArabic);
        String sym = prefs.getString(PrefsManager.KEY_CURRENCY_SYMBOL, getString(R.string.local_currency_symbol));
        String lastDate = row.lastActivityDate > 0
                ? new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(row.lastActivityDate))
                : "";
        long due=row.aging.reminderCents(activeBucket);
        if(showSuppliers || row.currentBalance<=0 || due<=0)return;
        int range=activeBucket==DebtAging.TODAY?R.string.i102_today:activeBucket==DebtAging.LATE_1_30?R.string.age_first:activeBucket==1?R.string.aging_31_60:
                activeBucket==2?R.string.aging_61_plus:R.string.debt170_scope;
        String message=DebtCollectionHelper.buildWhatsAppReminderMessage(
                shopName,row.name,due/100d,sym,lastDate,isArabic)
                +"\n"+getString(R.string.debt170_period,getString(range));
        new com.hpp.accountantpro.ui.base.ActionSheet(requireContext()).title(R.string.debt170_preview)
                .setMessage(message)
                .setPositiveButton(R.string.debt170_share,(dialog,which)->shareReminder(row,message))
                .setNeutralButton(R.string.debt170_copy,(dialog,which)->{
                    var clipboard=requireContext().getSystemService(android.content.ClipboardManager.class);
                    var clip=android.content.ClipData.newPlainText(getString(R.string.debt170_preview),message);
                    if(android.os.Build.VERSION.SDK_INT>=33){
                        var extras=new android.os.PersistableBundle();
                        extras.putBoolean(android.content.ClipDescription.EXTRA_IS_SENSITIVE,true);
                        clip.getDescription().setExtras(extras);
                    }
                    clipboard.setPrimaryClip(clip);
                    Toast.makeText(requireContext(),R.string.debt170_copied,Toast.LENGTH_SHORT).show();
                }).setNegativeButton(android.R.string.cancel,null).show();
    }

    private void shareReminder(PartnerDao.PartnerDebtRow row,String message){

        String normalized = DebtCollectionHelper.normalizePhoneForWhatsApp(row.phone);
        if (!normalized.isEmpty()) {
            try {
                String url = DebtCollectionHelper.buildWhatsAppUrl(normalized, message);
                Intent waIntent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
                startActivity(waIntent);
                return;
            } catch (Exception ignored) {
                // fallback to generic share
            }
        } else {
            Toast.makeText(requireContext(), R.string.msg_no_phone_fallback_share, Toast.LENGTH_SHORT).show();
        }

        Intent share = new Intent(Intent.ACTION_SEND);
        share.setType("text/plain");
        share.putExtra(Intent.EXTRA_TEXT, message);
        startActivity(Intent.createChooser(share, getString(R.string.btn_whatsapp_remind)));
    }

    private void openQuickCollectVoucher(PartnerDao.PartnerDebtRow row) {
        boolean isPay = showSuppliers;
        if (currentUser != null && !currentUser.isSuperAdmin) {
            if (!isPay && !currentUser.canCreateReceipt) {
                Toast.makeText(requireContext(), R.string.err_no_permission, Toast.LENGTH_SHORT).show();
                return;
            }
            if (isPay && !currentUser.canCreatePayment) {
                Toast.makeText(requireContext(), R.string.err_no_permission, Toast.LENGTH_SHORT).show();
                return;
            }
        }
        QuickVoucherBottomSheet sheet = QuickVoucherBottomSheet.newInstanceForPartner(
                isPay ? "PAYMENT" : "RECEIPT", row.id, Math.abs(row.aging.amount(activeBucket))); // P1-8: المبلغ المقترح بقيمة مطلقة
        sheet.setOnVoucherPostedListener(() -> {
            loadDebts();
            if (listener != null) listener.onDebtUpdated();
        });
        sheet.show(getParentFragmentManager(), "sheet_quick_voucher_debt");
    }

    private void openPartnerStatement(PartnerDao.PartnerDebtRow row) {
        Intent intent = new Intent(requireContext(), AccountStatementActivity.class);
        intent.putExtra(AccountStatementActivity.EXTRA_PARTNER_ID, row.id);
        intent.putExtra(AccountStatementActivity.EXTRA_ACCOUNT_ID, row.accountId);
        intent.putExtra(AccountStatementActivity.EXTRA_TITLE, row.name);
        startActivity(intent);
    }

    private class DebtAdapter extends RecyclerView.Adapter<DebtAdapter.VH> {
        private List<PartnerDao.PartnerDebtRow> items = new ArrayList<>();

        void setItems(List<PartnerDao.PartnerDebtRow> list) {
            this.items = list != null ? list : new ArrayList<>();
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_debt_partner_row, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            PartnerDao.PartnerDebtRow row = items.get(position);
            DebtAging.Part first = row.aging.parts.get(0);
            for (DebtAging.Part part : row.aging.parts)
                if (DebtAging.matches(part,activeBucket)) { first = part; break; }
            int bucket = first.bucket;
            int days = first.days;
            h.tvName.setText(row.name != null ? row.name : "-");
            h.tvPhone.setText((row.phone != null && !row.phone.trim().isEmpty())
                    ? row.phone.trim()
                    : getString(R.string.debt_no_phone));
            h.tvBalance.setText(UIHelper.formatCurrency(row.aging.amount(activeBucket), prefs));
            h.tvBalance.setTextColor(ContextCompat.getColor(requireContext(),
                    showSuppliers ? R.color.error_color : R.color.primary_color));

            h.tvAging.setText(bucket == DebtAging.UNKNOWN ? getString(R.string.unknown_debt)
                    : bucket == DebtAging.FUTURE ? getString(R.string.future_debt) : days==0?getString(R.string.i102_today):getString(R.string.oldest_due, days));
            h.tvAging.setOnClickListener(v -> {
                StringBuilder details = new StringBuilder();
                SimpleDateFormat date = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
                for (DebtAging.Part part : row.aging.parts) {
                    if (!DebtAging.matches(part,activeBucket)) continue;
                    details.append(part.due <= 0 ? getString(R.string.unknown_debt) : part.label + " · " + date.format(new Date(part.due)))
                            .append("\n").append(UIHelper.formatCurrency(part.cents / 100.0, prefs)).append("\n\n");
                }
                new com.hpp.accountantpro.ui.base.ActionSheet(requireContext()).title(R.string.debt_breakdown).setMessage(details).setPositiveButton(android.R.string.ok, null).show();
            });
            int badgeColor = (bucket == DebtCollectionHelper.BUCKET_61_PLUS)
                    ? R.color.error_color
                    : (bucket == DebtCollectionHelper.BUCKET_31_60 ? R.color.icon_purchases : R.color.primary_color);
            h.tvAging.setTextColor(ContextCompat.getColor(requireContext(), badgeColor));

            h.btnCollect.setText(showSuppliers ? R.string.btn_quick_pay : R.string.btn_quick_collect);
            h.btnWhatsApp.setVisibility(showSuppliers || row.currentBalance <= 0 || row.aging.reminderCents(activeBucket)==0 ? View.GONE : View.VISIBLE);

            h.btnWhatsApp.setOnClickListener(v -> sendWhatsAppReminder(row));
            h.btnCollect.setOnClickListener(v -> openQuickCollectVoucher(row));
            h.btnStatement.setOnClickListener(v -> openPartnerStatement(row));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class VH extends RecyclerView.ViewHolder {
            TextView tvName, tvPhone, tvAging, tvBalance;
            MaterialButton btnWhatsApp, btnCollect, btnStatement;

            VH(@NonNull View itemView) {
                super(itemView);
                tvName = itemView.findViewById(R.id.tvDebtPartnerName);
                tvPhone = itemView.findViewById(R.id.tvDebtPhone);
                tvAging = itemView.findViewById(R.id.tvDebtAgingBadge);
                tvBalance = itemView.findViewById(R.id.tvDebtBalance);
                btnWhatsApp = itemView.findViewById(R.id.btnDebtWhatsApp);
                btnCollect = itemView.findViewById(R.id.btnDebtQuickCollect);
                btnStatement = itemView.findViewById(R.id.btnDebtStatement);
            }
        }
    }
}
