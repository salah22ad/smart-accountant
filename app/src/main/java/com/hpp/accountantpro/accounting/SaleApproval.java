package com.hpp.accountantpro.accounting;

import android.content.Context;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.functions.FirebaseFunctions;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.*;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.utils.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public final class SaleApproval {
    private SaleApproval() {}
    private static final ThreadLocal<String> granted=new ThreadLocal<>();

    private static final class Required extends RuntimeException {
        final Map<String,Object> request;
        final String uid;
        Required(Context c,Map<String,Object> request,String uid){
            super(c.getString(R.string.sale_wait200));
            this.request=request;
            this.uid=uid;
        }
    }

    static boolean overCredit(double balance,double remaining,double limit){
        return limit>0 && Math.round(remaining*100)>0 &&
                Math.round(balance*100)+Math.round(remaining*100)>Math.round(limit*100);
    }

    static void check(Context c, AppDatabase db, InvoiceHeader h, List<InvoiceDetailItem> items,
                      double subtotal,double discount,double net,double remaining,Object payment){
        User session=SessionManager.getInstance(c).getCurrentUser();
        if(session==null){
            if("GUEST".equals(PrefsManager.getInstance(c).getString(PrefsManager.KEY_AUTH_TYPE,"")))return;
            throw new IllegalStateException(c.getString(R.string.err_no_permission));
        }
        User actor=db.userDao().getUserByIdSync(session.id);
        if(actor==null)throw new IllegalStateException(c.getString(R.string.err_no_permission));
        if(!actor.isActive||actor.isDeleted)throw new IllegalStateException(c.getString(R.string.err_no_permission));
        if(actor.isSuperAdmin && session.isSuperAdmin)return;
        if(discount>0&&!actor.canApplyDiscount)
            throw new IllegalStateException(c.getString(R.string.err_no_discount_permission));
        Partner p=h.partnerId==null?null:db.partnerDao().getPartnerByIdSync(h.partnerId);
        if(remaining>0 && (p==null || p.isDeleted))
            throw new IllegalStateException(c.getString(R.string.err_credit_requires_partner));
        double balance=p==null?0:p.currentBalance,limit=p==null?0:p.creditLimit;
        if(PosGuardHelper.isDiscountAllowed(actor,subtotal,discount)&&!overCredit(balance,remaining,limit))return;
        String company=NotificationHelper.company(c),uid=NotificationHelper.uid();
        if(!NotificationHelper.active(c,company,uid))throw new IllegalStateException(c.getString(R.string.sale_error200));
        List<String> lines=new ArrayList<>();
        com.google.gson.Gson gson=new com.google.gson.Gson();
        for(InvoiceDetailItem item:items)lines.add(gson.toJson(item));
        Collections.sort(lines);
        String payload=gson.toJson(Arrays.asList(company,uid,actor.id,h.id,h.partnerId,h.date,h.dueDate,
                h.installmentCount,h.currencyId,subtotal,discount,net,remaining,balance,limit,lines,payment));
        String digest;
        try {
            digest=String.format(Locale.ROOT,"%064x",new java.math.BigInteger(1,
                java.security.MessageDigest.getInstance("SHA-256").digest(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8))));
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException(e);}
        if(digest.equals(granted.get())){granted.remove();return;}
        Map<String,Object> req=new HashMap<>();
        req.put("companyId",company);
        req.put("action","request");
        req.put("id",h.id);
        req.put("digest",digest);
        req.put("partner",p==null||p.name==null?"—":p.name);
        req.put("total",Math.round(net*100));
        req.put("discount",Math.round(discount*100));
        req.put("remaining",Math.round(remaining*100));
        req.put("balance",Math.round(balance*100));
        req.put("limit",Math.round(limit*100));
        throw new Required(c,req,uid);
    }

    // The first transaction rolls back before any network I/O. Re-read the draft on retry.
    public static void post(Context c,AppDatabase db,Runnable posting){
        try { db.runInTransaction(posting); }
        catch(Required pending){
            String company=(String)pending.request.get("companyId");
            Map<?,?> result;
            try {
                if(!NotificationHelper.active(c,company,pending.uid))throw new IllegalStateException();
                result=(Map<?,?>)Tasks.await(FirebaseFunctions.getInstance().getHttpsCallable("saleApproval")
                        .call(pending.request),25,TimeUnit.SECONDS).getData();
            }catch(Exception failure){
                throw new IllegalStateException(c.getString(R.string.sale_error200),failure);
            }
            if("PENDING".equals(result.get("status")))throw pending;
            if("REJECTED".equals(result.get("status")))throw new IllegalStateException(c.getString(R.string.sale_rejected200));
            if(!"GRANTED".equals(result.get("status"))||!pending.request.get("digest").equals(result.get("digest"))
                    ||!NotificationHelper.active(c,company,pending.uid))
                throw new IllegalStateException(c.getString(R.string.sale_error200));
            granted.set((String)result.get("digest"));
            try { db.runInTransaction(posting); }
            catch(Required changed){throw new IllegalStateException(c.getString(R.string.sale_changed200));}
            finally {granted.remove();}
        }
    }
}
