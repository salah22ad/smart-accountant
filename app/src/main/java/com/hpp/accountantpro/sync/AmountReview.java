package com.hpp.accountantpro.sync;

import android.content.Context;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.*;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.utils.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public final class AmountReview {
    public String number;
    public double local,remote,ledger;
    private String before,after,journal;
    private static void require(boolean valid){
        if(!valid)throw new IllegalStateException("Unverified revision");
    }
    private static long cents(Object n){
        require(n instanceof Number);
        return new java.math.BigDecimal(n.toString()).movePointRight(2).longValueExact();
    }

    static boolean repairable(Map<String,Object> local,Map<String,Object> remote,String field,long expected){
        if(expected<=0 || (cents(local.get(field))==expected)==(cents(remote.get(field))==expected))return false;
        Map<String,Object> copy=new HashMap<>(local);
        copy.put(field,remote.get(field));
        return DocumentRevision.of(copy).equals(DocumentRevision.of(remote));
    }

    public static AmountReview run(Context context,String company,String uid,String id,boolean voucher,
                                   AmountReview prior) throws Exception {
        require(NotificationHelper.active(context,company,uid));
        var actor=SessionManager.getInstance(context).getCurrentUser();
        require(actor!=null && actor.isSuperAdmin);
        var db=AppDatabase.getDatabase(context);
        var v=voucher?db.voucherDao().getVoucherByIdSync(id):null;
        var h=voucher?null:db.invoiceDao().getInvoiceHeaderByIdSync(id);
        String type=voucher?v.type:h.type;
        require(voucher?v.cloudConflict&&!v.isSynced&&!v.isDeleted&&v.debtSplit==null:
                h.cloudConflict&&!h.isSynced&&!h.isDeleted&&"POSTED".equals(h.status));
        require(voucher?Arrays.asList("RECEIPT","PAYMENT").contains(type):
                Arrays.asList("SALES","PURCHASE").contains(type));
        String table=voucher?"vouchers":"SALES".equals(type)?"sales":"purchases";
        String field=voucher?"amount":"netAmount";
        String branch=DeviceInfoHelper.getOrCreateDefaultBranchId(context);
        Map<String,Object> data=voucher?CloudSyncEngine.encodeVoucher(db,v,"","",v.userId,branch,
                v.accountId==null?null:db.accountDao().getAccountByIdSync(v.accountId)):
                CloudSyncEngine.encodeInvoiceHeader(db,h,"","",h.userId,branch);
        var entries=db.journalDao().getEntriesByReferenceSync(id);
        entries.removeIf(e->!type.equals(e.referenceType));
        require(entries.size()==1);
        var entry=entries.get(0);
        require("POSTED".equals(entry.status)&&entry.isSynced);
        var lines=db.journalDao().getLinesByEntryIdSync(entry.id);
        long expected=cents(entry.totalDebit);
        require(expected==cents(entry.totalCredit));
        if(!voucher){
            if("SALES".equals(type))expected-=cents(h.discountAmount);
            require(expected==cents(h.totalAmount)-cents(h.discountAmount)+cents(h.taxAmount));
        }
        long amount=expected;
        var fs=FirebaseFirestore.getInstance();
        var c=fs.collection("companies").document(company);
        var ref=c.collection(table).document(id);
        AmountReview r=Tasks.await(fs.runTransaction(tx->{
            require(NotificationHelper.active(context,company,uid)&&uid.equals(tx.get(c).getString("ownerUid")));
            var doc=tx.get(ref);
            var je=tx.get(c.collection("journal_entries").document(entry.id));
            var lock=tx.get(c.collection("periods").document("current")).getLong("until");
            require(lock==null||doc.getLong("date")>=lock);
            require(id.equals(je.getString("referenceId"))&&type.equals(je.getString("referenceType"))
                    &&"POSTED".equals(je.getString("status"))&&!Boolean.TRUE.equals(je.getBoolean("isDeleted")));
            List<?> rows=(List<?>)je.get("lines");
            require(rows.size()==lines.size());
            long debit=0,credit=0;
            Set<String> seen=new HashSet<>();
            for(Object row:rows){
                Map<?,?> m=(Map<?,?>)row;
                String key=(String)m.get("id");
                require(seen.add(key));
                long d=cents(m.get("debit")),cr=cents(m.get("credit"));
                require(lines.stream().anyMatch(l->!l.isDeleted&&l.id.equals(key)&&l.accountId.equals(m.get("accountId"))
                        && cents(l.debit)==d&&cents(l.credit)==cr));
                debit=Math.addExact(debit,d);
                credit=Math.addExact(credit,cr);
            }
            require(debit==credit&&debit==cents(entry.totalDebit)&&debit==cents(je.get("totalDebit"))
                    &&credit==cents(je.get("totalCredit")));
            require(repairable(data,doc.getData(),field,amount));
            AmountReview x=new AmountReview();
            x.local=cents(data.get(field))/100.0;
            x.remote=cents(doc.get(field))/100.0;
            x.ledger=amount/100.0;
            x.number=voucher?v.voucherNumber:h.invoiceNumber;
            x.before=DocumentRevision.of(data);
            x.after=DocumentRevision.of(doc.getData());
            x.journal=entry.id;
            if(prior!=null){
                require(x.before.equals(prior.before)&&x.after.equals(prior.after)&&x.journal.equals(prior.journal)
                        &&x.ledger==prior.ledger);
                if(x.remote!=x.ledger)tx.update(ref,field,x.ledger,"serverUpdatedAt",FieldValue.serverTimestamp());
            }
            return x;
        }),20,TimeUnit.SECONDS);
        if(prior!=null&&r.local!=r.ledger){
            require(NotificationHelper.active(context,company,uid));
            db.runInTransaction((Runnable)()->{
                if(voucher){
                    var fresh=db.voucherDao().getVoucherByIdSync(id);
                    require(fresh.cloudConflict&&!fresh.isSynced&&Objects.equals(v.updatedAt,fresh.updatedAt)&&fresh.amount==v.amount);
                    fresh.amount=r.ledger;
                    db.voucherDao().update(fresh);
                }else{
                    var fresh=db.invoiceDao().getInvoiceHeaderByIdSync(id);
                    require(fresh.cloudConflict&&!fresh.isSynced&&Objects.equals(h.updatedAt,fresh.updatedAt)&&fresh.netAmount==h.netAmount);
                    fresh.netAmount=r.ledger;
                    db.invoiceDao().updateHeader(fresh);
                }
            });
        }
        return r;
    }
}
