package com.hpp.accountantpro.ui.sales;

import android.content.Context;
import android.graphics.Color;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Vibrator;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.databinding.FragmentInvoiceBinding;
import com.hpp.accountantpro.ui.sales.adapter.InvoiceItemsAdapter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class InvoiceFragment extends Fragment {

    private FragmentInvoiceBinding binding;
    private SalesViewModel viewModel;
    private String invoiceId; // هذا هو معرف الفاتورة الخاص بهذه الصفحة
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    private double currentInvoiceNet = 0;
    private double customerPreviousBalance = 0;
    private boolean isPosted = false;

    private MediaPlayer mpBeep;

    public static InvoiceFragment newInstance(String invoiceId) {
        InvoiceFragment fragment = new InvoiceFragment();
        Bundle args = new Bundle();
        args.putString("INVOICE_ID", invoiceId);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) invoiceId = getArguments().getString("INVOICE_ID");
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle saved) {
        binding = FragmentInvoiceBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, Bundle saved) {
        viewModel = new ViewModelProvider(requireActivity()).get(SalesViewModel.class);
        mpBeep = MediaPlayer.create(getContext(), R.raw.beep_success);

        setupRecyclerView();
        setupObservers(); // هنا الإصلاح الرئيسي
        setupListeners();
    }

    private void setupRecyclerView() {
        InvoiceItemsAdapter adapter = new InvoiceItemsAdapter(new InvoiceItemsAdapter.OnItemActionListener() {
            @Override public void onIncrease(InvoiceDetailItem item) { if(!isPosted) viewModel.updateItemQuantity(item, 1); }
            @Override public void onDecrease(InvoiceDetailItem item) { if(!isPosted) viewModel.updateItemQuantity(item, -1); }
        });

        binding.rvInvoiceItems.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvInvoiceItems.setAdapter(adapter);

        // السحب للحذف
        new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT) {
            @Override public boolean onMove(@NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder v, @NonNull RecyclerView.ViewHolder t) { return false; }
            @Override public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                if (isPosted) {
                    adapter.notifyItemChanged(viewHolder.getAdapterPosition());
                    return;
                }
                viewModel.deleteItem(adapter.getItemAt(viewHolder.getAdapterPosition()));
            }
        }).attachToRecyclerView(binding.rvInvoiceItems);

        // --- مراقبة الأصناف الخاصة بهذه الفاتورة فقط ---
        // استخدمنا getInvoiceDetailsLive(invoiceId) بدلاً من Active
        viewModel.getInvoiceDetailsLive(invoiceId).observe(getViewLifecycleOwner(), items -> {
            if (items == null || items.isEmpty()) {
                // القائمة فارغة
                binding.rvInvoiceItems.setVisibility(View.GONE);
                binding.layoutEmptyState.setVisibility(View.VISIBLE);
                currentInvoiceNet = 0;
            } else {
                // يوجد أصناف
                binding.rvInvoiceItems.setVisibility(View.VISIBLE);
                binding.layoutEmptyState.setVisibility(View.GONE);
                adapter.setItems(items);

                // حساب الإجمالي
                currentInvoiceNet = 0;
                for (InvoiceDetailItem i : items) currentInvoiceNet += i.total;
            }
            updateCalculations();
        });
    }

    private void setupObservers() {
        // --- مراقبة رأس الفاتورة الخاصة بهذه الصفحة فقط ---
        viewModel.getInvoiceHeaderLive(invoiceId).observe(getViewLifecycleOwner(), header -> {
            if (header != null) {
                updateHeaderUI(header);
            }
        });

        // الأحداث الصوتية
        viewModel.getEventMessage().observe(getViewLifecycleOwner(), event -> {
            // نتحقق أن الفاتورة الحالية هي النشطة قبل إصدار الصوت
            if ("BEEP".equals(event) && isResumed()) {
                if (mpBeep != null) mpBeep.start();
            }
        });
    }

    private void updateHeaderUI(InvoiceHeader header) {
        binding.tvInvoiceNumber.setText(header.invoiceNumber);
        long dateVal = (header.date != null) ? header.date : System.currentTimeMillis();
        binding.tvInvoiceDate.setText(dateFormat.format(new Date(dateVal)));

        isPosted = "POSTED".equals(header.status);
        updateMainButton();

        // تحديث بيانات العميل
        if (header.partnerId != null) {
            viewModel.getPartnerById(header.partnerId).observe(getViewLifecycleOwner(), partner -> {
                if (partner != null) {
                    binding.tvCustomerName.setText(partner.name);
                    customerPreviousBalance = partner.currentBalance;
                    binding.rowPreviousBalance.setVisibility(View.VISIBLE);
                    binding.tvPreviousBalance.setText(String.format("%,.2f", customerPreviousBalance));
                }
                updateCalculations();
            });
        } else {
            binding.tvCustomerName.setText(getString(R.string.cash_customer));
            customerPreviousBalance = 0;
            binding.rowPreviousBalance.setVisibility(View.GONE);
            updateCalculations();
        }

        // نوع الدفع
        if ("CASH".equals(header.paymentType)) {
            binding.tvPaymentType.setText(getString(R.string.cash));
            binding.btnAddVoucher.setVisibility(View.GONE);
            binding.etPaidAmount.setEnabled(!isPosted);
            if (!isPosted && binding.etPaidAmount.getText().toString().equals("0")) {
                // افتراضياً في النقدي يدفع كامل المبلغ
                binding.etPaidAmount.setText(String.valueOf(currentInvoiceNet));
            }
        } else {
            binding.tvPaymentType.setText(getString(R.string.credit_short));
            binding.btnAddVoucher.setVisibility(isPosted ? View.GONE : View.VISIBLE);
            binding.etPaidAmount.setEnabled(false);
            binding.etPaidAmount.setText(String.valueOf(header.paidAmount));
        }
    }

    private void updateCalculations() {
        binding.tvTotalAmount.setText(String.format("%,.2f", currentInvoiceNet));

        String paidStr = binding.etPaidAmount.getText().toString();
        if (paidStr.isEmpty()) paidStr = "0";
        double paidAmount = 0;
        try { paidAmount = Double.parseDouble(paidStr); } catch (Exception e){}

        double finalBalance = (customerPreviousBalance + currentInvoiceNet) - paidAmount;
        binding.tvFinalBalance.setText(String.format("%,.2f", finalBalance));

        if (finalBalance > 0) binding.tvFinalBalance.setTextColor(Color.RED);
        else binding.tvFinalBalance.setTextColor(Color.parseColor("#4CAF50")); // الأخضر
    }

    private void updateMainButton() {
        if (isPosted) {
            binding.btnMainAction.setText(getString(R.string.print_invoice));
            binding.btnMainAction.setIconResource(R.drawable.ic_print);
            binding.btnMainAction.setBackgroundColor(Color.parseColor("#4CAF50"));
        } else {
            binding.btnMainAction.setText(getString(R.string.save_and_post));
            binding.btnMainAction.setIconResource(R.drawable.ic_save);
            binding.btnMainAction.setBackgroundColor(getResources().getColor(R.color.primary_color));
        }
    }

    private void setupListeners() {
        binding.etPaidAmount.addTextChangedListener(new TextWatcher() {
            @Override public void afterTextChanged(Editable s) { updateCalculations(); }
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
        });

        binding.btnMainAction.setOnClickListener(v -> {
            if (isPosted) viewModel.printInvoice(invoiceId);
            else {
                new AlertDialog.Builder(requireContext())
                        .setTitle(getString(R.string.confirm_posting))
                        .setMessage(getString(R.string.msg_confirm_post_invoice))
                        .setPositiveButton(getString(R.string.action_post), (d, w) -> {
                            String p = binding.etPaidAmount.getText().toString();
                            viewModel.postCurrentInvoice(p.isEmpty() ? 0 : Double.parseDouble(p));
                        })
                        .setNegativeButton(getString(R.string.cancel), null).show();
            }
        });

        View.OnClickListener settingsClick = v -> {
            if(!isPosted && getActivity() instanceof SalesActivity) {
                ((SalesActivity) getActivity()).showInvoiceSettingsDialog();
            }
        };
        binding.layoutCustomer.setOnClickListener(settingsClick);
        binding.layoutPayment.setOnClickListener(settingsClick);

        binding.btnAddVoucher.setOnClickListener(v -> showPaymentBottomSheet());
    }

    private void showPaymentBottomSheet() {
        PaymentBottomSheetFragment sheet = PaymentBottomSheetFragment.newInstance(currentInvoiceNet,
                (boxId, foreign, rate, symbol, note) -> viewModel.confirmPosting(boxId, foreign, rate, symbol, note));
        viewModel.getBoxes().observe(getViewLifecycleOwner(), sheet::setBoxes);
        viewModel.getCurrencies().observe(getViewLifecycleOwner(), sheet::setCurrencies);
        sheet.show(getParentFragmentManager(), "PAYMENT");
    }
}