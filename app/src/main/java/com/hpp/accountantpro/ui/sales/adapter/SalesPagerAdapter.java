package com.hpp.accountantpro.ui.sales.adapter;

import com.hpp.accountantpro.R;
import android.content.Context;
import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewpager2.adapter.FragmentStateAdapter;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.ui.sales.InvoiceFragment;
import java.util.ArrayList;
import java.util.List;

public class SalesPagerAdapter extends FragmentStateAdapter {

    private final Context context;
    private List<InvoiceHeader> invoices = new ArrayList<>();

    public SalesPagerAdapter(@NonNull FragmentActivity fragmentActivity) {
        super(fragmentActivity);
        this.context = fragmentActivity.getApplicationContext();
    }

    public void setInvoices(List<InvoiceHeader> newInvoices) {
        // نستخدم DiffUtil أو تحديث بسيط للقائمة
        this.invoices = newInvoices;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Fragment createFragment(int position) {
        return InvoiceFragment.newInstance(invoices.get(position).id);
    }

    @Override
    public int getItemCount() {
        return invoices.size();
    }

    // P1-12: معرّفات ثابتة 64-بت لتفادي تصادم hashCode()
    private final java.util.Map<String, Long> stableIdMap = new java.util.HashMap<>();

    private long stableIdOf(String id) {
        if (id == null) return 0L;
        return stableIdMap.computeIfAbsent(id, k -> {
            long h = 1125899906842597L;
            for (int i = 0; i < k.length(); i++) h = 31 * h + k.charAt(i);
            return h;
        });
    }

    @Override
    public long getItemId(int position) {
        // مهم جداً لكي لا يعيد ViewPager إنشاء الفراجمينت عند التحديث
        return stableIdOf(invoices.get(position).id);
    }

    @Override
    public boolean containsItem(long itemId) {
        for (InvoiceHeader header : invoices) {
            if (stableIdOf(header.id) == itemId) return true; // P1-12
        }
        return false;
    }
    public InvoiceHeader getInvoiceAt(int position) {
        if (position >= 0 && position < invoices.size()) return invoices.get(position);
        return null;
    }

    // للحصول على العنوان (رقم الفاتورة) للتاب
    public String getPageTitle(int position) {
        if (position < invoices.size()) {
            String num = invoices.get(position).invoiceNumber;
            return num != null ? "#" + num : context.getString(R.string.label_new);
        }
        return "";
    }
}