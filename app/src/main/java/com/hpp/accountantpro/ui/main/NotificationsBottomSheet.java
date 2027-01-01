package com.hpp.accountantpro.ui.main;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.card.MaterialCardView;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.utils.NotificationHelper;
import com.google.firebase.firestore.*;
import com.hpp.accountantpro.data.entities.AppNotification;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.AppFontHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * شيت الإشعارات والتنبيهات التعبيري (Android 17 Material 3 Expressive)
 * يطابق openNotificationsSheet في صفحة الرؤية.
 */
public class NotificationsBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private ListenerRegistration listener;
    @Override public void onDestroyView() {
        if (listener!=null) listener.remove();
        listener=null;
        super.onDestroyView();
    }
    private int label(String key) {
        switch (key) {
            case "review": case "reviewResult": return R.string.ap_review;
            case "sales": return R.string.bell_sales;
            case "purchases": return R.string.bell_purchases;
            case "returns": return R.string.bell_returns;
            case "vouchers": return R.string.bell_vouchers;
            case "shifts": return R.string.bell_shifts;
            case "inventory": return R.string.bell_inventory;
            case "access": return R.string.bell_access;
            case "credit": return R.string.bell_credit;
            case "login": return R.string.bell_login;
            case "announcement": return R.string.bell_announcement;
            default: return R.string.bell_group;
        }
    }

    public static NotificationsBottomSheet newInstance() {
        return new NotificationsBottomSheet();
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_notifications;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View contentView, @Nullable Bundle savedInstanceState) {
        RecyclerView rv = contentView.findViewById(R.id.rvNotifications);
        View emptyCard = contentView.findViewById(R.id.cardEmptyNotifications);

        if(requireActivity() instanceof MainActivity) {
            MainActivity home=(MainActivity)requireActivity();
            var user=com.hpp.accountantpro.utils.SessionManager.getInstance(home).getCurrentUser();
            if(user!=null && (user.isSuperAdmin || user.canEditStock || user.canAccessInventory)) {
                View card=contentView.findViewById(R.id.cardExpiryAlertBanner);
                card.setOnClickListener(v->{
                    var notice=new androidx.lifecycle.ViewModelProvider(home).get(MainViewModel.class).expiryNotice.getValue();
                    if(notice==null || notice.count==0)return;
                    notice.read(home);
                    home.showExpiryBadge(notice);
                    dismiss();
                    home.openStockAuditSheet(true);
                });
                new androidx.lifecycle.ViewModelProvider(home).get(MainViewModel.class)
                    .getExpiringProductsCount().observe(getViewLifecycleOwner(),count->{
                        boolean visible=count!=null && count>0;
                        card.setVisibility(visible?View.VISIBLE:View.GONE);
                        if(visible){
                            ((android.widget.TextView)contentView.findViewById(R.id.tvExpiryAlertDesc))
                                    .setText(getString(R.string.expiry_alert_desc_fmt,count));
                            emptyCard.setVisibility(View.GONE);
                        }
                    });
            }
        }
        String company=NotificationHelper.company(requireContext()), uid=NotificationHelper.uid();
        if (!NotificationHelper.active(requireContext(),company,uid)) {
            emptyCard.setVisibility(View.VISIBLE);
            return;
        }
        var silent=(com.google.android.material.materialswitch.MaterialSwitch)
                contentView.findViewById(R.id.announcementSilent);
        var settings=NotificationHelper.prefs(requireContext());
        String key=NotificationHelper.silentKey(company,uid);
        silent.setVisibility(View.VISIBLE);
        silent.setChecked(settings.getBoolean(key,false));
        silent.setOnCheckedChangeListener((v,checked)->settings.edit().putBoolean(key,checked).apply());
        CollectionReference inbox=NotificationHelper.inbox(company,uid);
        NotificationsAdapter adapter = new NotificationsAdapter(inbox);
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        rv.setAdapter(adapter);

        View broadcast=contentView.findViewById(R.id.btnBroadcast);
        NotificationHelper.member(company,uid).get(Source.SERVER).addOnSuccessListener(member -> {
            if (isAdded() && NotificationHelper.manager(member) && NotificationHelper.active(requireContext(),company,uid)) {
                broadcast.setVisibility(View.VISIBLE);
                broadcast.setOnClickListener(v -> BroadcastSheet.create(company,uid).show(getParentFragmentManager(),"broadcast"));
            }
        });
        subscribe(contentView,company,uid,inbox,adapter,emptyCard,rv);
    }

    private void subscribe(View root,String company,String uid,CollectionReference inbox,
                           NotificationsAdapter adapter,View emptyCard,RecyclerView rv) {
        if (listener!=null) listener.remove();
        TextView status=root.findViewById(R.id.inboxStatus);
        TextView hint=root.findViewById(R.id.inboxHint);
        emptyCard.setOnClickListener(null);
        emptyCard.setVisibility(View.GONE);
        listener=inbox.orderBy("createdAt",Query.Direction.DESCENDING).addSnapshotListener((docs,error)->{
            if (!isAdded() || getView()==null || !NotificationHelper.active(requireContext(),company,uid)) return;
            List<AppNotification> list=new ArrayList<>();
            if (error!=null) {
                NotificationHelper.inboxCall(company,"list",null).addOnCompleteListener(task->{
                    if (!isAdded() || !root.isAttachedToWindow() || !NotificationHelper.active(requireContext(),company,uid)) return;
                    if (task.isSuccessful() && task.getResult().get("items") instanceof List) {
                        for (Object value:(List<?>)task.getResult().get("items")) {
                            Map<?,?> row=(Map<?,?>)value;
                            String category=(String)row.get("category");
                            if (category==null) continue;
                            String title="device".equals(category)?getString(R.string.device87_title):"announcement".equals(category)?(String)row.get("title"):getString(label(category));
                            String date=java.text.DateFormat.getDateTimeInstance(3,3).format(new java.util.Date(((Number)row.get("time")).longValue()));
                            AppNotification item=new AppNotification(title,row.get("message")+"  "+date,uid,
                                    "inventory".equals(category)?"ALERT":"INFO");
                            item.isRead=Boolean.TRUE.equals(row.get("read"));
                            item.id=(String)row.get("id");
                            list.add(item);
                        }
                        adapter.serverMode=true;
                        adapter.setItems(list);
                        emptyCard.setVisibility(list.isEmpty() && root.findViewById(R.id.cardExpiryAlertBanner).getVisibility()!=View.VISIBLE?View.VISIBLE:View.GONE);
                        rv.setVisibility(list.isEmpty()?View.GONE:View.VISIBLE);
                        return;
                    }
                    rv.setVisibility(View.GONE);
                    emptyCard.setVisibility(View.VISIBLE);
                    status.setText(error.getCode()==FirebaseFirestoreException.Code.PERMISSION_DENIED
                            ? R.string.bell_denied : R.string.bell_error);
                    hint.setText(getString(R.string.bell_again)+" · "+error.getCode().name());
                    emptyCard.setOnClickListener(v->subscribe(root,company,uid,inbox,adapter,emptyCard,rv));
                });
                return;
            }
            status.setText(R.string.no_notifications);
            hint.setText(R.string.notifications_empty_desc);
            if (docs!=null) for (DocumentSnapshot doc:docs) {
                String category=doc.getString("category");
                if (category==null) continue;
                String title="device".equals(category)?getString(R.string.device87_title):"announcement".equals(category)?doc.getString("title"):getString(label(category));
                String body=doc.getString("message");
                java.util.Date date=doc.getDate("createdAt");
                if (date!=null) body=(body==null?"":body)+"  "+java.text.DateFormat.getDateTimeInstance(3,3).format(date);
                AppNotification item=new AppNotification(title,body,uid,"inventory".equals(category)?"ALERT":"INFO");
                item.isRead=Boolean.TRUE.equals(doc.getBoolean("read"));
                item.id=doc.getId();
                list.add(item);
            }
            adapter.setItems(list);
            emptyCard.setVisibility(list.isEmpty() && root.findViewById(R.id.cardExpiryAlertBanner).getVisibility()!=View.VISIBLE?View.VISIBLE:View.GONE);
            rv.setVisibility(list.isEmpty()?View.GONE:View.VISIBLE);
        });
    }

    private class NotificationsAdapter extends RecyclerView.Adapter<NotificationsAdapter.VH> {
        boolean serverMode;
        final CollectionReference inbox;
        NotificationsAdapter(CollectionReference inbox) { this.inbox=inbox; }
        private final List<AppNotification> items = new ArrayList<>();

        private void decide(AppNotification n,String company,boolean approve){
            if(!isAdded() || !NotificationHelper.active(requireContext(),company,n.targetUserId)) return;
            Map<String,Object> payload=new java.util.HashMap<>();
            payload.put("companyId",company);
            payload.put("id",n.id);
            payload.put("approve",approve);
            com.google.firebase.functions.FirebaseFunctions.getInstance().getHttpsCallable("decideDeviceRequest")
                    .call(payload).addOnCompleteListener(task->{
                        if(!isAdded() || !NotificationHelper.active(requireContext(),company,n.targetUserId)) return;
                        int message=R.string.device87_error;
                        if(task.isSuccessful()){
                            Object status=((Map<?,?>)task.getResult().getData()).get("status");
                            message="REMOVED".equals(status)?R.string.device87_removed:
                                    "DENIED".equals(status)?R.string.device87_denied:R.string.device87_closed;
                            items.removeIf(item->n.id.equals(item.id));
                            notifyDataSetChanged();
                            if(serverMode && requireActivity().findViewById(R.id.viewNotifDot)!=null) NotificationHelper.refreshUnread(requireActivity(),requireActivity().findViewById(R.id.viewNotifDot),company,n.targetUserId);
                        }
                        android.widget.Toast.makeText(requireContext(),message,android.widget.Toast.LENGTH_LONG).show();
                    });
        }

        void setItems(List<AppNotification> list) {
            items.clear();
            if (list != null) {
                items.addAll(list);
            }
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_notification_card, parent, false);
            AppFontHelper.applyFontToViewTree(parent.getContext(), v);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            AppNotification n = items.get(position);
            h.tvTitle.setText((n.isRead?"":"● ")+(n.title != null ? n.title : ""));
            h.itemView.setOnClickListener(v -> {
                String company=inbox.getParent().getParent().getParent().getId();
                if(n.id!=null && n.id.startsWith("review_")){
                    com.hpp.accountantpro.ui.reports.ApprovalCenter.decide(requireActivity(),company,n.targetUserId,n.id,n.message);
                    return;
                }
                if(n.id!=null && n.id.startsWith("device_") && NotificationHelper.active(v.getContext(),company,n.targetUserId)){
                    new com.hpp.accountantpro.ui.base.ActionSheet(requireContext()).title(R.string.device87_title)
                        .setMessage(n.message)
                        .setPositiveButton(R.string.device87_approve,(d,w)->decide(n,company,true))
                        .setNeutralButton(R.string.device87_reject,(d,w)->decide(n,company,false))
                        .setNegativeButton(R.string.cancel,null).show();
                    return;
                }
                if (n.isRead || !NotificationHelper.active(v.getContext(),company,n.targetUserId)) return;
                if (!serverMode) {
                    inbox.document(n.id).update("read",true);
                    return;
                }
                NotificationHelper.inboxCall(company,"read",n.id).addOnSuccessListener(result->{
                    if (!isAdded() || !NotificationHelper.active(requireContext(),company,n.targetUserId)) return;
                    n.isRead=true;
                    notifyDataSetChanged();
                    TextView badge=requireActivity().findViewById(R.id.viewNotifDot);
                    if (badge!=null) NotificationHelper.refreshUnread(requireActivity(),badge,company,n.targetUserId);
                });
            });
            h.tvMessage.setText(n.message != null ? n.message : "");

            int bgColorRes = R.color.pastel_emerald_bg;
            int tintColorRes = R.color.primary_color;
            int iconRes = R.drawable.ic_notifications;

            if ("ALERT".equalsIgnoreCase(n.type)) {
                bgColorRes = R.color.pastel_amber_bg;
                tintColorRes = R.color.icon_warning;
                iconRes = R.drawable.ic_warning;
            } else if ("TRANSACTION".equalsIgnoreCase(n.type)) {
                bgColorRes = R.color.pastel_indigo_bg;
                tintColorRes = R.color.icon_accounts;
                iconRes = R.drawable.ic_receipt;
            }

            h.cardIcon.setCardBackgroundColor(ContextCompat.getColor(h.itemView.getContext(), bgColorRes));
            h.ivIcon.setImageResource(iconRes);
            h.ivIcon.setColorFilter(ContextCompat.getColor(h.itemView.getContext(), tintColorRes));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final MaterialCardView cardIcon;
            final ImageView ivIcon;
            final TextView tvTitle;
            final TextView tvMessage;

            VH(@NonNull View itemView) {
                super(itemView);
                cardIcon = itemView.findViewById(R.id.cardNotifIcon);
                ivIcon = itemView.findViewById(R.id.ivNotifIcon);
                tvTitle = itemView.findViewById(R.id.tvNotifTitle);
                tvMessage = itemView.findViewById(R.id.tvNotifMessage);
            }
        }
    }
}
