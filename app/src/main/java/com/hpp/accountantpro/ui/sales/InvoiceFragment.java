package com.hpp.accountantpro.ui.sales;

import android.media.MediaPlayer;
import com.hpp.accountantpro.utils.CreditReview;
import com.hpp.accountantpro.utils.UIHelper;
import com.hpp.accountantpro.utils.AppExecutors;
import com.hpp.accountantpro.sync.SyncScopeHelper;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.sync.PeriodLock;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.enums.InvoiceType;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.databinding.FragmentInvoiceBinding;
import com.hpp.accountantpro.ui.purchases.PurchasesActivity;
import com.hpp.accountantpro.ui.sales.adapter.InvoiceItemsAdapter;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import java.util.ArrayList;
public class InvoiceFragment extends Fragment {

    private FragmentInvoiceBinding binding;
    private SalesViewModel viewModel;
    private String invoiceId;
    private final SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

    private InvoiceHeader displayedHeader;
    private int currentItemCount = 0;
    private double currentSubTotal = 0.0;
    private double currentDiscount = 0.0;
    private double currentInvoiceNet = 0.0;
    private double currentTax = 0.0;
    private double customerPreviousBalance = 0.0;
    private boolean isPosted = false;
    private boolean isCashPayment = true;
    private double postedPaidAmount = 0.0;
    private boolean isPurchaseInvoice = false;
    private double lastAutoFilledNet = -1.0;
    private boolean lastIsCashPayment = true;
    private CreditReview review;
    private int reviewVersion;
    private String observedPartnerId = null;
    private String observedPartnerType = null;
    private LiveData<Partner> partnerLiveData = null;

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
        if (invoiceId != null && !invoiceId.trim().isEmpty()) {
            getParentFragmentManager().setFragmentResultListener(
                    "REQ_MULTI_PAYMENT_" + invoiceId,
                    getViewLifecycleOwner(),
                    (requestKey, bundle) -> {
                        if (binding == null || !isAdded() || getActivity() == null) return;
                        String targetInvId = bundle.getString("invoice_id", invoiceId);
                        if (targetInvId == null || !targetInvId.equals(invoiceId)) return;
                        Object rawObj = bundle.getSerializable("legs");
                        ArrayList<PaymentLeg> legs = new ArrayList<>();
                        if (rawObj instanceof ArrayList<?>) {
                            for (Object obj : (ArrayList<?>) rawObj) {
                                if (obj instanceof PaymentLeg) {
                                    legs.add((PaymentLeg) obj);
                                }
                            }
                        }
                        String note = bundle.getString("note", "");
                        boolean returnChangeInCash = bundle.getBoolean("return_change_in_cash", true);
                        try { com.hpp.accountantpro.utils.UsageLimitGuard.checkOperationLimit(requireContext()); viewModel.setActiveInvoice(invoiceId); viewModel.confirmPostingMulti(invoiceId, legs, note, returnChangeInCash); }
                        catch (com.hpp.accountantpro.utils.UsageLimitExceededException __e) { com.hpp.accountantpro.utils.UsageLimitGuard.showLimitDialog(requireActivity(), __e); }
                    }
            );
        }

        viewModel = new ViewModelProvider(requireActivity()).get(SalesViewModel.class);
        try {
            mpBeep = MediaPlayer.create(getContext(), R.raw.beep_success);
        } catch (Exception ignored) {}

        setupRecyclerView();
        setupObservers();
        setupListeners();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        reviewVersion++;
        observedPartnerId=null;
        partnerLiveData=null;
        review=null;
        if (mpBeep != null) {
            try { mpBeep.release(); } catch (Exception ignored) {}
            mpBeep = null;
        }
        binding = null;
    }

    private void setupRecyclerView() {
        InvoiceItemsAdapter adapter = new InvoiceItemsAdapter(new InvoiceItemsAdapter.OnItemActionListener() {
            @Override public void onIncrease(InvoiceDetailItem item) { if (!isPosted) viewModel.updateItemQuantity(item, 1); }
            @Override public void onDecrease(InvoiceDetailItem item) { if (!isPosted) viewModel.updateItemQuantity(item, -1); }
            @Override public void onUnitClick(InvoiceDetailItem item) { if (!isPosted) showUnitSwitchSheet(item); }
        });

        viewModel.loadAllProductUnitsMapAsync(map -> {
            if (isAdded() && getActivity() != null) {
                getActivity().runOnUiThread(() -> adapter.setUnitsMap(map));
            }
        });

        binding.rvInvoiceItems.setLayoutManager(new LinearLayoutManager(getContext()));
        binding.rvInvoiceItems.setAdapter(adapter);

        new ItemTouchHelper(new ItemTouchHelper.SimpleCallback(0, ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT) {
            @Override public boolean onMove(@NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder v, @NonNull RecyclerView.ViewHolder t) { return false; }
            @Override public void onSwiped(@NonNull RecyclerView.ViewHolder viewHolder, int direction) {
                int pos = viewHolder.getBindingAdapterPosition();
                if (pos == RecyclerView.NO_POSITION) return;
                if (isPosted) {
                    adapter.notifyItemChanged(pos);
                    return;
                }
                viewModel.deleteItem(adapter.getItemAt(pos));
            }
        }).attachToRecyclerView(binding.rvInvoiceItems);

        viewModel.getInvoiceDetailsLive(invoiceId).observe(getViewLifecycleOwner(), items -> {
            if (binding == null) return;
            if (items == null || items.isEmpty()) {
                binding.rvInvoiceItems.setVisibility(View.GONE);
                binding.layoutEmptyState.setVisibility(View.VISIBLE);
                currentItemCount = 0;
                currentSubTotal = 0.0;
            } else {
                binding.rvInvoiceItems.setVisibility(View.VISIBLE);
                binding.layoutEmptyState.setVisibility(View.GONE);
                adapter.setItems(items);

                currentItemCount = items.size();
                currentSubTotal = 0.0;
                for (InvoiceDetailItem i : items) currentSubTotal += i.total;
                currentSubTotal = round2(currentSubTotal);
            }
            currentInvoiceNet = round2(Math.max(0.0, currentSubTotal - currentDiscount + currentTax));
            if (!isPosted && isCashPayment && !binding.etPaidAmount.hasFocus()
                    && Math.abs(currentInvoiceNet - lastAutoFilledNet) > 0.001) {
                binding.etPaidAmount.setText(com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(currentInvoiceNet));
                lastAutoFilledNet = currentInvoiceNet;
            }
            updateCalculations();
        });
    }

    private boolean canEstimate() {
        var user=com.hpp.accountantpro.utils.SessionManager.getInstance(requireContext()).getCurrentUser();
        return user!=null && (user.isSuperAdmin || ("ACCOUNTANT".equals(user.roleCode) && user.canViewCostPrice));
    }

    private void showEstimate(com.hpp.accountantpro.data.dao.InvoiceDao.Estimate row) {
        if(binding==null) return;
        var card=binding.draftProfit;
        card.setVisibility(View.GONE);
        card.setOnClickListener(null);
        if(row==null || !canEstimate()) return;
        double discount=round2(Math.min(row.sales,Math.max(0,row.discount)));
        double net=round2(row.sales-discount);
        double profit=round2(net-row.cost);
        String margin=net>0?String.format(java.util.Locale.getDefault(),"%.2f%%",100*profit/net):"—";
        String summary=getString(R.string.estimate82_summary,
                com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(profit),margin);
        card.setText(summary);
        card.setVisibility(View.VISIBLE);
        card.setOnClickListener(v->{
            if(!canEstimate() || isPosted || isPurchaseInvoice) return;
            new com.hpp.accountantpro.ui.base.ActionSheet(requireContext()).title(summary)
                    .setMessage(getString(R.string.estimate82_detail,
                        com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(row.sales),
                        com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(discount),
                        com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(net),
                        com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(row.cost)))
                    .setNegativeButton(R.string.close,null).show();
        });
    }

    private void setupObservers() {
        if(canEstimate()) com.hpp.accountantpro.data.AppDatabase.getDatabase(requireContext()).invoiceDao()
                .draftEstimate(invoiceId).observe(getViewLifecycleOwner(),this::showEstimate);
        viewModel.getInvoiceHeaderLive(invoiceId).observe(getViewLifecycleOwner(), header -> {
            if (header != null && binding != null && isAdded()) {
                updateHeaderUI(header);
            }
        });

        viewModel.getEventMessage().observe(getViewLifecycleOwner(), event -> {
            if ("BEEP".equals(event) && isResumed() && mpBeep != null) {
                try { mpBeep.start(); } catch (Exception ignored) {}
            } else if ("OPEN_HEADER_SHEET".equals(event) && isResumed()) {
                openHeaderSheet();
            }
        });
    }

    private void updateHeaderUI(InvoiceHeader header) {
        displayedHeader=header;
        binding.tvInvoiceNumber.setText(header.invoiceNumber != null ? header.invoiceNumber : "#");
        long dateVal = (header.date != null) ? header.date : System.currentTimeMillis();
        binding.tvInvoiceDate.setText(dateFormat.format(new Date(dateVal)));
        binding.tvInvoiceDate.setOnClickListener(v -> openInvoiceDatePicker(header, false));
        binding.tvDueDate.setVisibility("CASH".equals(header.paymentType) || header.paymentType == null ? View.GONE : View.VISIBLE);
        binding.tvDueDate.setText(getString(R.string.due_date) + " · " +
                (header.dueDate == null ? getString(R.string.title_invoice_date) : dateFormat.format(new Date(header.dueDate))));
        binding.tvDueDate.setEnabled("DRAFT".equals(header.status));
        binding.tvDueDate.setOnClickListener(v -> {
            if(header.installmentCount>0 && binding.installments.getVisibility()!=View.VISIBLE
                    && "SALES".equals(header.type) && !quotation()){
                new com.hpp.accountantpro.ui.base.ActionSheet(requireContext())
                        .title(R.string.due_date)
                        .setMessage(getString(R.string.plan101_count,header.installmentCount))
                        .setPositiveButton(R.string.due_date,(d,i)->openInvoiceDatePicker(header,true))
                        .setNeutralButton(R.string.plan101_title,(d,i)->binding.installments.performClick())
                        .setNegativeButton(R.string.cancel,null).show();
            }else openInvoiceDatePicker(header,true);
        });
        binding.tvDueDate.setOnLongClickListener(v -> {
            if (!isPosted) viewModel.setDueDate(header.id, null);
            return true;
        });

        isPosted = "POSTED".equals(header.status);
        isPurchaseInvoice = InvoiceType.PURCHASE.name().equals(header.type);
        binding.quoteActions.setVisibility(quotation()?View.VISIBLE:View.GONE);
        binding.quoteActions.setText(R.string.q99_title);
        binding.quoteActions.setOnClickListener(v->com.hpp.accountantpro.ui.reports.OperationalDetailActivity.launch(requireActivity(),"QUOTES",0,0));
        if(quotation()){
            ((View)binding.etPaidAmount.getParent()).setVisibility(View.GONE);
            ((View)binding.tvFinalBalance.getParent()).setVisibility(View.GONE);
        }
        binding.installments.setText(header.installmentCount>0?getString(R.string.plan101_count,header.installmentCount):getString(R.string.plan101_title));
        binding.installments.setOnClickListener(v->{
            double paid=com.hpp.accountantpro.utils.NumericInputHelper.parseDouble(binding.etPaidAmount.getText().toString(),0);
            InstallmentSheet.open(requireActivity(),header,currentInvoiceNet-Math.max(0,paid));
        });
        currentDiscount = Math.max(0.0, header.discountAmount);
        currentTax = Math.max(0.0, header.taxAmount);
        postedPaidAmount = header.paidAmount;
        isCashPayment = "CASH".equals(header.paymentType) || header.paymentType == null;
        boolean paymentTypeChanged = (isCashPayment != lastIsCashPayment);
        lastIsCashPayment = isCashPayment;
        currentInvoiceNet = round2(Math.max(0.0, currentSubTotal - currentDiscount + currentTax));
        binding.rowInvoiceDiscount.setVisibility(currentDiscount > 0.001 ? View.VISIBLE : View.GONE);
        binding.tvInvoiceDiscount.setText("-" + com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(currentDiscount));

        updateMainButton();

        if (isPurchaseInvoice) {
            binding.ivPartnerIcon.setImageResource(R.drawable.ic_local_shipping);
        } else {
            binding.ivPartnerIcon.setImageResource(R.drawable.ic_person);
        }

        boolean showPrevBalanceSetting = com.hpp.accountantpro.utils.PrefsManager
                .getInstance(requireContext())
                .getBoolean(com.hpp.accountantpro.utils.PrefsManager.KEY_SHOW_CURRENT_BALANCE, true);

        if (header.partnerId != null && !header.partnerId.isEmpty()) {
            if (!header.partnerId.equals(observedPartnerId)) {
                if (partnerLiveData != null) {
                    partnerLiveData.removeObservers(getViewLifecycleOwner());
                }
                review=null;
                reviewVersion++;
                observedPartnerId = header.partnerId;
                partnerLiveData = viewModel.getPartnerById(header.partnerId);
                partnerLiveData.observe(getViewLifecycleOwner(), partner -> {
                    if (binding == null || !isAdded()) return;
                    if (partner != null && (partner.id == null || partner.id.equals(observedPartnerId))) {
                        binding.tvCustomerName.setText(partner.name);
                        observedPartnerType = partner.type;
                        customerPreviousBalance = partner.currentBalance;
                        loadReview(partner.id,partner.currentBalance,partner.creditLimit);
                        boolean showBal = com.hpp.accountantpro.utils.PrefsManager
                                .getInstance(requireContext())
                                .getBoolean(com.hpp.accountantpro.utils.PrefsManager.KEY_SHOW_CURRENT_BALANCE, true);
                        binding.rowPreviousBalance.setVisibility(showBal ? View.VISIBLE : View.GONE);
                        binding.tvPreviousBalance.setText(com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(customerPreviousBalance));
                    }
                    updateCalculations();
                });
            } else {
                binding.rowPreviousBalance.setVisibility(showPrevBalanceSetting ? View.VISIBLE : View.GONE);
            }
        } else {
            if (partnerLiveData != null) {
                partnerLiveData.removeObservers(getViewLifecycleOwner());
                partnerLiveData = null;
            }
            review=null;
            reviewVersion++;
            observedPartnerId = null;
            observedPartnerType = null;
            binding.tvCustomerName.setText(getString(isPurchaseInvoice ? R.string.cash_supplier : R.string.cash_customer));
            customerPreviousBalance = 0.0;
            binding.rowPreviousBalance.setVisibility(View.GONE);
            updateCalculations();
        }

        if (isCashPayment) {
            binding.tvPaymentType.setText(getString(R.string.cash));
            binding.tvPaymentType.setTextColor(ContextCompat.getColor(requireContext(), R.color.credit_color));
            binding.btnAddVoucher.setVisibility(isPosted ? View.GONE : View.VISIBLE);
            binding.etPaidAmount.setEnabled(!isPosted);
            if (!isPosted) {
                if (!binding.etPaidAmount.hasFocus()
                        && (paymentTypeChanged || Math.abs(currentInvoiceNet - lastAutoFilledNet) > 0.001)) {
                    binding.etPaidAmount.setText(com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(currentInvoiceNet));
                    lastAutoFilledNet = currentInvoiceNet;
                }
            } else {
                // G1-18: الفاتورة النقدية المرحّلة تعرض المدفوع الفعلي
                binding.etPaidAmount.setText(com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(header.paidAmount));
            }
        } else {
            lastAutoFilledNet = -1.0;
            binding.tvPaymentType.setText(getString(R.string.credit_short));
            binding.tvPaymentType.setTextColor(ContextCompat.getColor(requireContext(), R.color.debit_color));
            binding.btnAddVoucher.setVisibility(isPosted ? View.GONE : View.VISIBLE);
            binding.etPaidAmount.setEnabled(false);
            binding.etPaidAmount.setText(com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(header.paidAmount));
        }
        updateCalculations();
    }

    private void loadReview(String partner,double balance,double limit){
        int version=++reviewVersion;
        review=null;
        if(isPurchaseInvoice || isPosted || !SyncScopeHelper.resolve(viewModel.currentUser,null).isFullLedger) return;
        var context=requireContext().getApplicationContext();
        AppExecutors.get().io().execute(()->{
            try{
                var db=com.hpp.accountantpro.data.AppDatabase.getDatabase(context);
                CreditReview result=db.runInTransaction(()->{
                    var dao=db.partnerDao();
                    long now=System.currentTimeMillis();
                    var history=new CreditReview.History();
                    history.first=dao.firstCustomerSale(partner,now);
                    for(var item:dao.paymentHistory(partner,now-365L*86400000L,now))
                        history.receipt(item.invoice,item.issued,item.paid,item.due,item.amount);
                    return new CreditReview(dao.customerMovements(partner),balance,limit,now,history);
                });
                new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
                    if(binding==null || version!=reviewVersion || !partner.equals(observedPartnerId)) return;
                    review=result;
                    updateCalculations();
                });
            }catch(RuntimeException ignored){
                // Never present missing ledger data as a clean payment history.
            }
        });
    }

    private void showReview(double projected){
        var label=binding.creditReview;
        label.setVisibility(View.GONE);
        var header=displayedHeader;
        boolean overdue=review!=null && review.hasOverdueBalance() && observedPartnerId!=null
                && header!=null && observedPartnerId.equals(header.partnerId)
                && "DRAFT".equals(header.status) && "SALES".equals(header.type)
                && "CREDIT".equals(header.paymentType) && !quotation();
        binding.installments.setVisibility(overdue?View.VISIBLE:View.GONE);
        if(!overdue ||
                !com.hpp.accountantpro.utils.PrefsManager.getInstance(requireContext())
                .getBoolean(com.hpp.accountantpro.utils.PrefsManager.KEY_SHOW_CURRENT_BALANCE,true)) return;
        int level=review.level(projected);
        int title=level==2?R.string.c100_high:level==1?R.string.c100_watch:R.string.c100_clear;
        String reason=getString(R.string.c100_balance,UIHelper.formatSmartAmount(projected));
        if(review.limit>0) reason+="\n"+getString(R.string.c100_limit,UIHelper.formatSmartAmount(review.limit));
        if(review.unknown) reason+="\n"+getString(R.string.c100_unknown);
        if(review.overdue>0) reason+="\n"+getString(R.string.c100_late,UIHelper.formatSmartAmount(review.overdue/100.0),review.oldest);
        var history=review.history;
        if(history.first!=null)reason+="\n"+getString(R.string.c148_since,
                java.text.DateFormat.getDateInstance().format(new java.util.Date(history.first)));
        if(history.days()!=null)reason+="\n"+getString(R.string.c148_avg,UIHelper.formatSmartAmount(Math.round(history.days()*100)/100d));
        if(history.dated()>0)reason+="\n"+getString(R.string.c148_late,history.late(),history.dated());
        if(history.repeatDelay())reason+="\n"+getString(R.string.c148_watch);
        String message=reason+"\n"+getString(R.string.c100_note);
        label.setVisibility(View.VISIBLE);
        label.setText(getString(title)+"  •  "+getString(R.string.c100_detail));
        label.setTextColor(ContextCompat.getColor(requireContext(),level==2?R.color.debit_color:level==1?R.color.icon_purchases:R.color.primary_color));
        label.setOnClickListener(v->new com.hpp.accountantpro.ui.base.ActionSheet(requireContext()).title(title)
                .setMessage(message).setNegativeButton(R.string.close,null).show());
    }

    private void updateCalculations() {
        if (binding == null) return;
        binding.tvTotalAmount.setText(com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(currentInvoiceNet));

        String paidStr = binding.etPaidAmount.getText() != null ? binding.etPaidAmount.getText().toString().trim() : "0";
        double paidAmount = 0.0;
        try { paidAmount = com.hpp.accountantpro.utils.NumericInputHelper.parseDouble(paidStr, 0.0); } catch (Exception ignored) {}

        // G1-18: بعد الترحيل لا يُضاف أثر الفاتورة مرة أخرى (رصيد الشريك يتضمنها بالفعل)
        double finalBalance;
        if (isPosted) {
            finalBalance = (observedPartnerId != null)
                    ? round2(customerPreviousBalance)
                    : Math.max(0.0, round2(currentInvoiceNet - postedPaidAmount));
        } else if (observedPartnerId == null) {
            finalBalance = Math.max(0.0, round2(currentInvoiceNet - paidAmount));
        } else {
            // شريك BOTH في فاتورة شراء تحت 1103 (طبيعة مدينة): الفاتورة تُطرح بدلاً من أن تُضاف
            double sign = (isPurchaseInvoice && "BOTH".equals(observedPartnerType)) ? -1.0 : 1.0;
            finalBalance = round2(customerPreviousBalance + sign * currentInvoiceNet - sign * paidAmount);
        }
        binding.tvFinalBalance.setText(com.hpp.accountantpro.utils.UIHelper.formatSmartAmount(finalBalance));

        showReview(customerPreviousBalance+Math.max(0,round2(currentInvoiceNet-paidAmount)));
        if (finalBalance > 0.01) {
            binding.tvFinalBalance.setTextColor(ContextCompat.getColor(requireContext(), R.color.debit_color));
        } else {
            binding.tvFinalBalance.setTextColor(ContextCompat.getColor(requireContext(), R.color.credit_color));
        }
    }

    private void updateMainButton() {
        if (binding == null) return;
        if (pendingQuote != null) {
            binding.btnMainAction.setText(R.string.quote_checking);
        } else if (isPosted) {
            binding.btnMainAction.setText(getString(R.string.print_invoice));
            binding.btnMainAction.setIconResource(R.drawable.ic_print);
            binding.btnMainAction.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(), R.color.credit_color)));
        } else {
            binding.btnMainAction.setText(getString(quotation()?R.string.invoice_type_quotation:R.string.save_and_post));
            binding.btnMainAction.setIconResource(R.drawable.ic_save);
            binding.btnMainAction.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                    ContextCompat.getColor(requireContext(),
                            isPurchaseInvoice ? R.color.icon_purchases : R.color.primary_color)));
        }
    }

    private void openHeaderSheet() {
        if (isPosted) {
            Toast.makeText(getContext(), getString(R.string.msg_already_posted_readonly), Toast.LENGTH_SHORT).show();
            return;
        }
        viewModel.setActiveInvoice(invoiceId);
        if (getActivity() instanceof SalesActivity) {
            ((SalesActivity) getActivity()).showInvoiceSettingsDialog();
        } else if (getActivity() instanceof PurchasesActivity) {
            ((PurchasesActivity) getActivity()).showInvoiceSettingsDialog();
        }
    }

    private void setupListeners() {
        binding.etPaidAmount.addTextChangedListener(new TextWatcher() {
            @Override public void afterTextChanged(Editable s) { updateCalculations(); }
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
        });

        binding.btnMainAction.setOnClickListener(v -> {
            if(quotation()){openQuote(false);return;}
            if(isPosted)viewModel.printInvoice(invoiceId);
            else confirmSale();
        });

        binding.btnPrintInvoice.setOnClickListener(v -> {
            if(quotation()){openQuote(true);return;}
            if (isPosted) { viewModel.printInvoice(invoiceId); return; }
            String raw=binding.etPaidAmount.getText().toString().trim();
            double paid=raw.isEmpty()?0:com.hpp.accountantpro.utils.NumericInputHelper.parseDouble(raw,Double.NaN);
            if (!Double.isFinite(paid) || paid<0) {
                binding.etPaidAmount.setError(getString(R.string.err_invalid_amount));
                return;
            }
            viewModel.printInvoice(invoiceId,round2(paid));
        });

        binding.layoutCustomer.setOnClickListener(v -> openHeaderSheet());
        binding.btnEditInvoice.setOnClickListener(v -> openHeaderSheet());

        // تبديل فوري (نقدي ↔ آجل) بنقرة واحدة من رأس الفاتورة
        binding.layoutPayment.setOnClickListener(v -> {
            if (isPosted) {
                Toast.makeText(getContext(), getString(R.string.msg_already_posted_readonly), Toast.LENGTH_SHORT).show();
                return;
            }
            viewModel.setActiveInvoice(invoiceId);
            viewModel.toggleQuickPaymentType(invoiceId);
        });

        binding.btnAddProductQuick.setOnClickListener(v -> {
            if (isPosted) return;
            viewModel.setActiveInvoice(invoiceId);
            if (getActivity() instanceof SalesActivity) {
                ((SalesActivity) getActivity()).showProductSearchDialog(false);
            } else if (getActivity() instanceof PurchasesActivity) {
                ((PurchasesActivity) getActivity()).showProductSearchDialog(false);
            }
        });

        binding.btnQuickGrid.setOnClickListener(v -> {
            if (isPosted) return;
            viewModel.setActiveInvoice(invoiceId);
            if (getActivity() instanceof SalesActivity) {
                ((SalesActivity) getActivity()).showProductSearchDialog(true);
            } else if (getActivity() instanceof PurchasesActivity) {
                ((PurchasesActivity) getActivity()).showProductSearchDialog(true);
            }
        });

        binding.btnScanBarcodeQuick.setOnClickListener(v -> {
            if (isPosted) return;
            viewModel.setActiveInvoice(invoiceId);
            if (getActivity() instanceof SalesActivity) {
                ((SalesActivity) getActivity()).startBarcodeScan();
            } else if (getActivity() instanceof PurchasesActivity) {
                ((PurchasesActivity) getActivity()).startBarcodeScan();
            }
        });

        binding.btnAddVoucher.setOnClickListener(v -> {
            if (currentItemCount <= 0) {
                Toast.makeText(getContext(), getString(R.string.err_empty_invoice_items), Toast.LENGTH_SHORT).show();
                return;
            }
            viewModel.setActiveInvoice(invoiceId);
            com.hpp.accountantpro.utils.ShiftGuard.ensureOpenShift(requireActivity(), this::showPaymentBottomSheet);
        });
    }

    private void showUnitSwitchSheet(InvoiceDetailItem item) {
        if (item == null || item.productId == null) return;
        viewModel.loadProductAndUnitsAsync(item.productId, (product, units) -> {
            if (!isAdded() || getActivity() == null || product == null || units == null || units.isEmpty()) return;
            getActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                com.hpp.accountantpro.utils.PrefsManager pm = com.hpp.accountantpro.utils.PrefsManager.getInstance(requireContext());
                String baseName = (product.unitName != null && !product.unitName.trim().isEmpty())
                        ? product.unitName.trim() : getString(R.string.piece);
                double basePrice = isPurchaseInvoice
                        ? (product.costPrice > 0.0 ? product.costPrice : product.sellPriceRetail)
                        : product.sellPriceRetail;

                java.util.ArrayList<com.hpp.accountantpro.ui.common.OptionPickerBottomSheet.OptionItem> options = new java.util.ArrayList<>();
                options.add(new com.hpp.accountantpro.ui.common.OptionPickerBottomSheet.OptionItem(
                        "BASE",
                        baseName,
                        getString(R.string.base_unit_option_subtitle_fmt,
                                com.hpp.accountantpro.utils.UIHelper.formatCurrency(basePrice, pm)),
                        R.drawable.ic_inventory,
                        R.color.pastel_emerald_bg,
                        R.color.primary_color
                ));

                int selectedIdx = 0;
                for (int i = 0; i < units.size(); i++) {
                    com.hpp.accountantpro.data.entities.ProductUnit pu = units.get(i);
                    double pPrice = isPurchaseInvoice
                            ? (pu.costPrice > 0.0 ? pu.costPrice : Math.round(product.costPrice * pu.conversionFactor * 100.0) / 100.0)
                            : (pu.sellPriceRetail > 0.0 ? pu.sellPriceRetail
                                : com.hpp.accountantpro.utils.UnitConversionHelper.suggestUnitPrice(product.sellPriceRetail, pu.conversionFactor));
                    options.add(new com.hpp.accountantpro.ui.common.OptionPickerBottomSheet.OptionItem(
                            pu.id,
                            pu.unitName,
                            getString(R.string.unit_option_subtitle_fmt,
                                    pu.unitName,
                                    com.hpp.accountantpro.utils.UnitConversionHelper.formatQty(pu.conversionFactor),
                                    baseName,
                                    com.hpp.accountantpro.utils.UIHelper.formatCurrency(pPrice, pm)),
                            R.drawable.ic_shopping_bag,
                            R.color.pastel_teal_bg,
                            R.color.icon_inventory
                    ));
                    if (item.unitId != null && item.unitId.equals(pu.id)) {
                        selectedIdx = i + 1;
                    }
                }

                com.hpp.accountantpro.ui.common.OptionPickerBottomSheet sheet =
                        com.hpp.accountantpro.ui.common.OptionPickerBottomSheet.newInstance(
                                getString(R.string.select_sale_unit_title),
                                getString(R.string.select_sale_unit_subtitle),
                                R.drawable.ic_swap_horiz,
                                options,
                                selectedIdx
                        );
                sheet.setOnOptionSelectedListener((index, key) -> {
                    if (index == 0) {
                        viewModel.switchInvoiceItemUnit(item, null);
                    } else if (index > 0 && index - 1 < units.size()) {
                        viewModel.switchInvoiceItemUnit(item, units.get(index - 1));
                    }
                });
                sheet.show(getParentFragmentManager(), "sheet_switch_invoice_unit");
            });
        });
    }

    private boolean reviewClosedDate(){
        InvoiceHeader draft=displayedHeader;
        if(isPosted || draft==null || draft.date==null || draft.date<=0)return false;
        long boundary=PeriodLock.until(requireContext());
        if(draft.date>=boundary)return false;
        long now=System.currentTimeMillis();
        var sheet=new com.hpp.accountantpro.ui.base.ActionSheet(requireContext())
                .title(R.string.title_invoice_date)
                .setMessage(PeriodLock.reason(requireContext(),draft.date,boundary)+"\n"+getString(R.string.lock_help189))
                .setNegativeButton(R.string.cancel,null)
                .setNeutralButton(R.string.title_invoice_date,(d,i)->openInvoiceDatePicker(draft,false));
        if(now>=boundary)sheet.setPositiveButton(R.string.lock_today189,(d,i)->{
            if(isAdded() && !isPosted && binding!=null)viewModel.setInvoiceDate(draft.id,System.currentTimeMillis());
        });
        sheet.show();
        return true;
    }

    private void showPaymentBottomSheet() {
        if(reviewClosedDate())return;
        boolean hasPartner = observedPartnerId != null && !observedPartnerId.trim().isEmpty();
        String partnerName = (binding != null && binding.tvCustomerName.getText() != null)
                ? binding.tvCustomerName.getText().toString() : "";

        MultiPaymentBottomSheetFragment sheet = MultiPaymentBottomSheetFragment.newInstance(
                invoiceId,
                currentInvoiceNet,
                isPurchaseInvoice,
                hasPartner,
                partnerName,
                observedPartnerType,
                customerPreviousBalance
        );
        sheet.show(getParentFragmentManager(), "MULTI_PAYMENT_" + invoiceId);
    }

    private void openInvoiceDatePicker(com.hpp.accountantpro.data.entities.InvoiceHeader header, boolean due){
        if (isPosted) {
            Toast.makeText(getContext(), getString(R.string.msg_already_posted_readonly), Toast.LENGTH_SHORT).show();
            return;
        }
        long cur = due && header.dueDate != null ? header.dueDate : (header.date != null) ? header.date : System.currentTimeMillis();
        com.google.android.material.datepicker.MaterialDatePicker<Long> picker =
                com.google.android.material.datepicker.MaterialDatePicker.Builder.datePicker()
                        .setTitleText(due ? R.string.due_date : R.string.title_invoice_date)
                        .setSelection(cur)
                        .build();
        picker.addOnPositiveButtonClickListener(sel -> {
            if (sel != null && !isPosted) {
                java.util.Calendar utc = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC"));
                utc.setTimeInMillis(sel);
                java.util.Calendar local = java.util.Calendar.getInstance();
                local.set(utc.get(java.util.Calendar.YEAR), utc.get(java.util.Calendar.MONTH), utc.get(java.util.Calendar.DAY_OF_MONTH), 12, 0, 0);
                local.set(java.util.Calendar.MILLISECOND, 0);
                long selected = local.getTimeInMillis();
                if(!due && selected<PeriodLock.until(requireContext())){
                    Toast.makeText(requireContext(),PeriodLock.reason(requireContext(),selected,PeriodLock.until(requireContext())),Toast.LENGTH_LONG).show();
                    return;
                }
                if (!due) viewModel.setInvoiceDate(header.id, selected);
                else if (header.date == null || selected >= header.date) viewModel.setDueDate(header.id, selected);
                else if (dateFormat.format(new Date(selected)).equals(dateFormat.format(new Date(header.date))))
                    viewModel.setDueDate(header.id, header.date);
                else Toast.makeText(getContext(), R.string.invalid_due, Toast.LENGTH_SHORT).show();
            }
        });
        picker.show(getParentFragmentManager(), "invoice_date");
    }

    private static double round2(double v) {
        return Math.round(v * 100.0) / 100.0;
    }

    private boolean quotation(){
        return getActivity() instanceof SalesActivity && ((SalesActivity)getActivity()).quotation();
    }

    private QuoteSheet pendingQuote;

    private void setPendingQuote(QuoteSheet request) {
        pendingQuote = request;
        if (binding == null) return;
        binding.btnMainAction.setEnabled(request == null);
        binding.btnPrintInvoice.setEnabled(request == null);
        updateMainButton();
    }

    @Override public void onPause() {
        if (pendingQuote != null) setPendingQuote(null);
        super.onPause();
    }

    private void openQuote(boolean thermal) {
        if (pendingQuote != null || !isResumed() || isPosted || !QuoteSheet.allowed(requireContext())) return;
        if (currentItemCount <= 0) {
            Toast.makeText(getContext(), R.string.err_empty_invoice_items, Toast.LENGTH_SHORT).show();
            return;
        }
        QuoteSheet request = new QuoteSheet(requireActivity(), invoiceId, () -> {
            if (binding != null && isAdded() && !isPosted && invoiceId.equals(viewModel.getActiveInvoiceId().getValue()))
                confirmSale();
        });
        setPendingQuote(request);
        try {
            request.open(thermal, () -> {
                if (pendingQuote != request) return false;
                setPendingQuote(null);
                return binding != null && isResumed() && !isPosted && currentItemCount > 0
                        && invoiceId.equals(viewModel.getActiveInvoiceId().getValue());
            });
        } catch (RuntimeException failure) {
            setPendingQuote(null);
            Toast.makeText(requireContext(), R.string.q98_error, Toast.LENGTH_SHORT).show();
        }
    }

    private void confirmSale(){
        if(reviewClosedDate())return;
        if(currentItemCount<=0){Toast.makeText(getContext(),R.string.err_empty_invoice_items,Toast.LENGTH_SHORT).show();return;}
        com.hpp.accountantpro.ui.common.ConfirmActionBottomSheet confirm =
                com.hpp.accountantpro.ui.common.ConfirmActionBottomSheet.newInstance(
                        getString(R.string.confirm_posting),
                        getString(isPurchaseInvoice ? R.string.confirm_post_purchase_msg : R.string.msg_confirm_post_invoice)
                                +(quotation()?"\n"+binding.tvPaymentType.getText()+" • "+getString(R.string.paid_amount)+" "+binding.etPaidAmount.getText():""),
                        getString(R.string.action_post),
                        R.drawable.ic_save,
                        false
                );
        confirm.setOnConfirmListener(() -> com.hpp.accountantpro.utils.ShiftGuard.ensureOpenShift(requireActivity(), () -> {
            if (binding == null || !isAdded() || getActivity() == null) return;
            String p = binding.etPaidAmount.getText() != null ? binding.etPaidAmount.getText().toString().trim() : "";
            double paid = 0.0;
            if (!p.isEmpty()) {
                paid = com.hpp.accountantpro.utils.NumericInputHelper.parseDouble(p, Double.NaN);
                if (!Double.isFinite(paid) || paid < 0.0) {
                    Toast.makeText(getContext(), getString(R.string.err_invalid_amount), Toast.LENGTH_SHORT).show();
                    return;
                }
            }
            try { com.hpp.accountantpro.utils.UsageLimitGuard.checkOperationLimit(requireContext()); viewModel.setActiveInvoice(invoiceId); viewModel.postCurrentInvoice(round2(paid)); }
            catch (com.hpp.accountantpro.utils.UsageLimitExceededException __e) { com.hpp.accountantpro.utils.UsageLimitGuard.showLimitDialog(requireActivity(), __e); }
        }));
        confirm.show(getParentFragmentManager(), "sheet_confirm_post_invoice");
    }
}
