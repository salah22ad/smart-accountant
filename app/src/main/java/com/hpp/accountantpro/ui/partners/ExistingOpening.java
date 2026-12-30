package com.hpp.accountantpro.ui.partners;

import android.view.View;
import android.widget.Toast;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.*;
import com.hpp.accountantpro.data.entities.*;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.util.Objects;

final class ExistingOpening {
    private final AddPartnerActivity host;
    private final String actor,company,partner;
    private final View button;
    private final AppDatabase db;
    private boolean busy;
    private long deadline;
    private final Runnable expire;

    ExistingOpening(AddPartnerActivity host,String partner,View button,User user){
        this.host=host;
        this.partner=partner;
        this.button=button;
        expire=()->button.setVisibility(View.GONE);
        host.getLifecycle().addObserver(new androidx.lifecycle.DefaultLifecycleObserver(){
            @Override public void onDestroy(androidx.lifecycle.LifecycleOwner owner){
                button.removeCallbacks(expire);
            }
        });
        actor=user.id;
        company=NotificationHelper.company(host);
        db=AppDatabase.getDatabase(host.getApplicationContext());
        checkWindow(time->button.setVisibility(View.VISIBLE),false);
        button.setOnClickListener(v->checkWindow(time->run(null,0,time),true));
    }

    private boolean valid(){
        User user=SessionManager.getInstance(host).getCurrentUser();
        return PartnerOpening.allowed(user) && actor.equals(user.id)
                && Objects.equals(company,NotificationHelper.company(host));
    }

    private void checkWindow(java.util.function.LongConsumer next,boolean notify){
        if(!valid() || busy || company.isEmpty())return;
        button.setEnabled(false);
        long requested=android.os.SystemClock.elapsedRealtime();
        com.google.firebase.functions.FirebaseFunctions.getInstance().getHttpsCallable("partnerOpeningWindow")
                .call(java.util.Collections.singletonMap("companyId",company))
                .addOnCompleteListener(task->{
                    if(host.isDestroyed() || host.isFinishing() || !valid())return;
                    button.setEnabled(true);
                    Object data=task.isSuccessful()?task.getResult().getData():null;
                    if(data instanceof java.util.Map){
                        var result=(java.util.Map<?,?>)data;
                        if(Boolean.TRUE.equals(result.get("allowed")) && result.get("now") instanceof Number
                                && result.get("end") instanceof Number){
                            long now=((Number)result.get("now")).longValue();
                            deadline=requested+(((Number)result.get("end")).longValue()-now);
                            long remaining=deadline-android.os.SystemClock.elapsedRealtime();
                            if(remaining>0){
                                button.removeCallbacks(expire);
                                button.postDelayed(expire,remaining);
                                next.accept(now);
                                return;
                            }
                        }
                        button.setVisibility(View.GONE);
                    }
                    if(notify)Toast.makeText(host,R.string.failed128,Toast.LENGTH_LONG).show();
                });
    }

    private void run(Partner preview,double amount,long time){
        if(busy || !valid())return;
        busy=true;
        button.setEnabled(false);
        AppExecutors.get().io().execute(()->{
            try{
                Partner p=db.runInTransaction(()->{
                    Partner current=db.partnerDao().getPartnerByIdSync(partner);
                    if(!valid() || current==null || current.isDeleted || current.accountId==null)
                        throw new IllegalStateException();
                    Account account=db.accountDao().getAccountByIdSync(current.accountId);
                    if(account==null || !account.isActive || account.isDeleted || !account.isLeaf ||
                            db.accountDao().countPartnersForAccountSync(account.id)!=1 ||
                            Math.abs(current.currentBalance-account.currentBalance)>0.005 ||
                            !("SUPPLIER".equals(current.type)?"CREDIT":"DEBIT").equals(account.nature))
                        throw new IllegalStateException();
                    if(db.journalDao().hasPostedOpening(account.id))return null;
                    if(preview!=null){
                        if(!account.id.equals(preview.accountId) || current.currentBalance!=preview.currentBalance ||
                                !Objects.equals(current.name,preview.name) || !Objects.equals(current.type,preview.type))
                            throw new IllegalStateException();
                        AppRepository.getInstance(host.getApplication()).getAccountingEngine()
                                .postAccountOpeningBalanceSync(account,PartnerOpening.forAccount(amount,account.nature),actor,current.id,time);
                        if(!valid() || android.os.SystemClock.elapsedRealtime()>=deadline)throw new IllegalStateException();
                    }
                    return current;
                });
                if(p!=null && preview!=null){
                    try { com.hpp.accountantpro.sync.SyncManager.triggerSync(host.getApplicationContext()); }
                    catch(RuntimeException pending){android.util.Log.w("Opening","Pending periodic sync");}
                }
                host.runOnUiThread(()->{
                    if(!ready())return;
                    if(p==null){
                        button.setVisibility(View.GONE);
                        Toast.makeText(host,R.string.already128,Toast.LENGTH_LONG).show();
                    }else if(preview==null) edit(p);
                    else{
                        button.setVisibility(View.GONE);
                        Toast.makeText(host,R.string.msg_saved_successfully,Toast.LENGTH_SHORT).show();
                    }
                });
            }catch(RuntimeException failure){
                host.runOnUiThread(()->{
                    if(ready())Toast.makeText(host,R.string.failed128,Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private boolean ready(){
        if(host.isDestroyed() || host.isFinishing() || !valid())return false;
        busy=false;
        button.setEnabled(true);
        return true;
    }

    private String balance(double value){
        return (Math.abs(value)<0.005?"":host.getString(value>0?R.string.debit126:R.string.credit126)+" ")+
                UIHelper.formatSmartAmount(Math.abs(value));
    }

    private void edit(Partner p){
        boolean supplier="SUPPLIER".equals(p.type);
        double before=supplier?-p.currentBalance:p.currentBalance;
        View form=host.getLayoutInflater().inflate(R.layout.partner_opening,null);
        OpeningField input=new OpeningField(form,true,supplier);
        ActionSheet sheet=new ActionSheet(host).title(R.string.add128)
                .setMessage(host.getString(R.string.before128,p.name,balance(before)))
                .setView(form).setNegativeButton(R.string.cancel,null).setPositiveButton(R.string.review128,null);
        sheet.show();
        sheet.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            Double amount=input.read();
            if(amount==null)return;
            if(amount==0){Toast.makeText(host,R.string.err_required,Toast.LENGTH_SHORT).show();return;}
            sheet.dismiss();
            new ActionSheet(host).title(p.name).setMessage(host.getString(R.string.preview128,
                    balance(before),balance(amount),balance(before+amount)))
                    .setNegativeButton(R.string.cancel,null)
                    .setPositiveButton(R.string.save_data,(d,w)->checkWindow(time->run(p,amount,time),true)).show();
        });
    }
}
