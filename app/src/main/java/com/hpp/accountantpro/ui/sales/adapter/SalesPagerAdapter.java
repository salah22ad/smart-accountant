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

    @Override
    public long getItemId(int position) {
        // مهم جداً لكي لا يعيد ViewPager إنشاء الفراجمينت عند التحديث
        return invoices.get(position).id.hashCode();
    }

    @Override
    public boolean containsItem(long itemId) {
        for (InvoiceHeader header : invoices) {
            if (header.id.hashCode() == itemId) return true;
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