package com.hpp.accountantpro.ui.reports;

import android.app.Activity;
import android.content.DialogInterface;
import android.widget.*;
import com.google.firebase.firestore.*;
import com.google.firebase.functions.FirebaseFunctions;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.sync.*;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.util.*;

public final class ApprovalCenter {
    private ApprovalCenter() {}

    static boolean allowed(User user) {
        return StaffReports.allowed(user) && (ShiftSync.supervisor(user) || user.canManageUsers);
    }

    static void open(OperationalDetailActivity host) {
        String company=NotificationHelper.company(host), uid=NotificationHelper.uid();
        if(!NotificationHelper.active(host,company,uid)){host.finish();return;}
        host.display(new ProgressBar(host));
        new Inbox(host,company,uid).start();
    }

    private static String deadlineText(Activity host,long end){
        return host.getString(R.string.deadline188,java.text.DateFormat.getDateTimeInstance(3,3).format(new Date(end)));
    }

    static boolean livePeriod(Long expires,long now){
        return expires!=null && expires>now;
    }

    private static final class Inbox implements androidx.lifecycle.DefaultLifecycleObserver {
        private final OperationalDetailActivity host;
        private final String company,uid;
        private final android.os.Handler handler=new android.os.Handler(android.os.Looper.getMainLooper());
        private final Runnable expiry=this::render;
        private QuerySnapshot snapshot;
        private DocumentSnapshot period;
        private boolean stopped,periodError;

        Inbox(OperationalDetailActivity host,String company,String uid){
            this.host=host;
            this.company=company;
            this.uid=uid;
        }

        private boolean active(){
            return !stopped && host.valid() && NotificationHelper.active(host,company,uid);
        }

        @Override public void onStop(androidx.lifecycle.LifecycleOwner owner){
            stopped=true;
            handler.removeCallbacks(expiry);
            owner.getLifecycle().removeObserver(this);
        }

        void start(){
            host.getLifecycle().addObserver(this);
            if(ShiftSync.supervisor(SessionManager.getInstance(host).getCurrentUser())){
                PeriodLock.state(company).getParent().document("review")
                        .addSnapshotListener(host,(doc,error)->{
                            if(!active())return;
                            periodError=error!=null;
                            period=doc;
                            render();
                        });
            }
            NotificationHelper.inbox(company,uid).whereIn("category",Arrays.asList("device","review"))
                    .addSnapshotListener(host,(docs,error)->{
                        if(!active())return;
                        snapshot=docs;
                        if(error!=null || docs==null){OperationalDetailActivity.failed(host,R.string.ap_error);return;}
                        render();
                    });
        }

        private void render(){
            handler.removeCallbacks(expiry);
            if(!active() || snapshot==null)return;
            int count=0;
            long now=System.currentTimeMillis(), deadline=Long.MAX_VALUE;
            List<String> labels=new ArrayList<>();
            List<Runnable> actions=new ArrayList<>();
            if(ShiftSync.supervisor(SessionManager.getInstance(host).getCurrentUser())){
                String detail=host.getString(periodError?R.string.period_error:R.string.period_desc);
                Long expires=period==null?null:period.getLong("pending.expires");
                if(livePeriod(expires,now)){
                    count++;
                    String action=period.getString("pending.action");
                    detail=host.getString(R.string.lock_pending)+" • "+
                            PeriodReview.pendingLabel(host,period)+"\n"+deadlineText(host,expires);
                    deadline=expires;
                }
                labels.add(host.getString(R.string.period_title)+"\n"+detail);
                actions.add(()->PeriodReview.open(host));
            }
            for(DocumentSnapshot doc:snapshot){
                boolean device="device".equals(doc.getString("category"));
                Long until=device?null:doc.getLong("expires");
                if(until!=null){
                    if(!livePeriod(until,now))continue;
                    deadline=Math.min(deadline,until);
                }
                count++;
                String message=doc.getString("message")+(until==null?"":"\n"+deadlineText(host,until));
                labels.add(host.getString(device?R.string.device87_title:doc.getId().startsWith("review_sale_")?R.string.sale_title200:R.string.ap_review)+"\n"+message);
                actions.add(()->decide(host,company,uid,doc.getId(),message));
            }
            if(deadline!=Long.MAX_VALUE)handler.postDelayed(expiry,Math.max(1L,deadline-System.currentTimeMillis()));
            host.rows(host.getString(R.string.ap_title)+" · "+count,labels,i->{
                if(NotificationHelper.active(host,company,uid))actions.get(i).run();
            });
        }
    }

    static void request(OperationalDetailActivity host,String kind,String id,String number,double amount,
                        com.hpp.accountantpro.data.dao.ReportsDao.StockGap gap){
        String company=NotificationHelper.company(host),uid=NotificationHelper.uid();
        if(!host.valid() || !NotificationHelper.active(host,company,uid))return;
        EditText reason=new EditText(host);
        reason.setHint(R.string.ap_reason);
        reason.setMinLines(2);
        reason.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(180)});
        ActionSheet sheet=new ActionSheet(host).title(R.string.ap_request)
                .setMessage(number+" · "+UIHelper.formatSmartAmount(amount)+"\n"+
                        (gap==null?"":host.getString(R.string.stock140_row,UIHelper.formatSmartAmount(gap.recorded),
                                UIHelper.formatSmartAmount(gap.expected),UIHelper.formatSmartAmount(gap.difference))+"\n")+
                        host.getString(R.string.ap_note))
                .setView(reason).setPositiveButton(R.string.period_request,null).setNegativeButton(R.string.cancel,null);
        sheet.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            String text=reason.getText().toString().trim();
            if(text.length()<3){reason.setError(host.getString(R.string.ap_reason));return;}
            if(!host.valid() || !NotificationHelper.active(host,company,uid))return;
            Map<String,Object> data=new HashMap<>();
            if(gap!=null){
                data.put("movementCost",gap.recorded);
                data.put("ledgerImpact",gap.expected);
            }
            data.put("kind",gap==null?kind:"stock_"+kind); data.put("id",id); data.put("number",number);
            data.put("amount",amount); data.put("reason",text); data.put("action","request");
            sheet.dismiss();
            send(host,company,uid,data,false);
        });
        sheet.show();
    }

    public static void decide(Activity host,String company,String uid,String id,String message){
        if(!NotificationHelper.active(host,company,uid))return;
        boolean device=id.startsWith("device_");
        boolean sale=id.startsWith("review_sale_");
        if(!device && !id.startsWith("review_"))return;
        DialogInterface.OnClickListener choice=(d,w)->{
            boolean yes=w==DialogInterface.BUTTON_POSITIVE;
            Map<String,Object> data=new HashMap<>();
            data.put("id",id);
            if(device)data.put("approve",yes);
            else data.put("action",yes?"approve":"reject");
            send(host,company,uid,data,device);
        };
        new ActionSheet(host).title(device?R.string.device87_title:sale?R.string.sale_title200:R.string.ap_review)
                .setMessage(message+(device?"":"\n"+host.getString(sale?R.string.sale_note200:R.string.ap_note)))
                .setPositiveButton(device?R.string.device87_approve:R.string.period_approve,choice)
                .setNeutralButton(R.string.period_reject,choice)
                .setNegativeButton(R.string.cancel,null).show();
    }

    private static void send(Activity host,String company,String uid,Map<String,Object> data,boolean device){
        if(!NotificationHelper.active(host,company,uid))return;
        data.put("companyId",company);
        FirebaseFunctions.getInstance().getHttpsCallable(device?"decideDeviceRequest":String.valueOf(data.get("id")).startsWith("review_sale_")?"saleApproval":"ledgerReview")
            .call(data).addOnCompleteListener(host,task->{
                if(!NotificationHelper.active(host,company,uid))return;
                int message=R.string.ap_error;
                if(task.isSuccessful() && task.getResult().getData() instanceof Map){
                    switch(String.valueOf(((Map<?,?>)task.getResult().getData()).get("status"))){
                        case "PENDING": message=R.string.ap_pending;break;
                        case "SENT": message=R.string.ap_sent;break;
                        case "APPROVED": message=R.string.ap_yes;break;
                        case "REJECTED": message=R.string.ap_no;break;
                        case "REMOVED": message=R.string.device87_removed;break;
                        case "DENIED": message=R.string.device87_denied;break;
                        case "STALE": case "CLOSED": message=R.string.ap_closed;break;
                    }
                }
                if(data.containsKey("movementCost") && task.getException() instanceof com.google.firebase.functions.FirebaseFunctionsException
                        && ((com.google.firebase.functions.FirebaseFunctionsException)task.getException()).getCode()
                        ==com.google.firebase.functions.FirebaseFunctionsException.Code.FAILED_PRECONDITION)
                    message=R.string.stock143_refresh;
                Toast.makeText(host,message,Toast.LENGTH_LONG).show();
            });
    }
}
