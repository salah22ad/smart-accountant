package com.hpp.accountantpro.ui.sales;

import android.app.Activity;
import com.hpp.accountantpro.ui.reports.OperationalDetailActivity;
import android.content.Context;
import android.content.DialogInterface;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.*;
import com.google.firebase.firestore.*;
import com.google.gson.Gson;
import com.google.gson.annotations.SerializedName;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;
import com.hpp.accountantpro.ui.base.ActionSheet;
import com.hpp.accountantpro.utils.*;
import java.util.*;

public final class QuoteSheet {
    private final Activity host;
    private final String id,company,uid;
    private final Runnable convert;
    private final DocumentReference ref;
    private final Gson gson=new Gson();

    public static boolean allowed(Context context){
        var user=SessionManager.getInstance(context).getCurrentUser();
        return user!=null && (user.isSuperAdmin || user.canOpenPOS)
                && NotificationHelper.active(context,NotificationHelper.company(context),NotificationHelper.uid());
    }

    QuoteSheet(Activity activity,String draft,Runnable action){
        host=activity;
        id=draft;
        convert=action;
        company=NotificationHelper.company(host);
        uid=NotificationHelper.uid();
        ref=FirebaseFirestore.getInstance().collection("companies").document(company).collection("quotations").document(id);
    }

    private boolean active(){
        return !host.isFinishing() && !host.isDestroyed() && NotificationHelper.active(host,company,uid) && allowed(host);
    }

    private void error(int message){
        host.runOnUiThread(()->{if(active()) Toast.makeText(host,message,Toast.LENGTH_LONG).show();});
    }

    private boolean thermal;
    void open(){open(false, () -> true);}
    void open(boolean print, java.util.function.BooleanSupplier consume){
        thermal=print;
        if(!active()){consume.getAsBoolean();return;}
        // The server decides whether to issue or review. Consume this request once on the UI thread.
        ref.get(Source.SERVER).addOnCompleteListener(host,t->{
            if(!consume.getAsBoolean() || !active()) return;
            if(!t.isSuccessful()){error(R.string.q98_error);return;}
            if(!t.getResult().exists()){if(convert!=null) form(true);else error(R.string.q98_error);}
            else if(thermal && !"REJECTED".equals(t.getResult().getString("state")) &&
                    t.getResult().getDate("expires").after(new Date())) share(t.getResult());
            else {thermal=false;review(t.getResult());}
        });
    }

    private static final class Offer {
        @SerializedName("customer") String customer;
        @SerializedName("partner") String partner;
        @SerializedName("currency") String currency;
        @SerializedName("installments") Integer installments;
        @SerializedName("firstDue") Long firstDue;
        @SerializedName("items") InvoiceDetailItem[] items;
        @SerializedName("discount") double discount;
        @SerializedName("tax") double tax;
        @SerializedName("total") double total;
        @SerializedName("net") double net;
    }

    private String snapshot(){
        AppDatabase db=AppDatabase.getDatabase(host.getApplicationContext());
        return db.runInTransaction((java.util.concurrent.Callable<String>)()->{
            InvoiceHeader h=db.invoiceDao().getInvoiceHeaderByIdSync(id);
            if(h==null || h.isDeleted || !"SALES".equals(h.type) || !"DRAFT".equals(h.status)) return null;
            var lines=db.invoiceDao().getInvoiceDetailsSync(id);
            if(lines.isEmpty()) return null;
            lines.sort(Comparator.comparing(l->l.id));
            Offer o=new Offer();
            o.items=lines.toArray(new InvoiceDetailItem[0]);
            o.partner=h.partnerId;
            o.currency=h.currencyId;
            if(h.installmentCount>0){
                if(h.dueDate==null) return null;
                o.installments=h.installmentCount;
                o.firstDue=h.dueDate;
            }
            if(h.partnerId!=null){
                var partner=db.partnerDao().getPartnerByIdSync(h.partnerId);
                if(partner==null || partner.isDeleted) return null;
                o.customer=partner.name;
            }
            for(var line:lines){
                if(line.quantity<=0 || line.price<0 || line.total<0) return null;
                o.total+=line.total;
            }
            o.discount=h.discountAmount;
            o.tax=h.taxAmount;
            o.net=Math.round((o.total-o.discount+o.tax)*100)/100.0;
            if(o.discount<0 || o.discount>o.total || o.net<0 || Math.abs(o.net-h.netAmount)>0.005) return null;
            return gson.toJson(o);
        });
    }

    private void form(boolean issue){
        LinearLayout fields=new LinearLayout(host);
        fields.setOrientation(LinearLayout.VERTICAL);
        EditText days=new EditText(host);
        if(issue){
            TextView label=new TextView(host);
            label.setText(R.string.q98_days);
            fields.addView(label);
            days.setInputType(InputType.TYPE_CLASS_NUMBER);
            days.setText("7");
            fields.addView(days);
        }
        EditText note=new EditText(host);
        TextView description=new TextView(host);
        description.setText(issue?R.string.q98_terms:R.string.q98_reason);
        note.setId(android.view.View.generateViewId());
        description.setLabelFor(note.getId());
        fields.addView(description);
        note.setMinLines(2);
        note.setGravity(android.view.Gravity.START|android.view.Gravity.TOP);
        note.setFilters(new InputFilter[]{new InputFilter.LengthFilter(issue?120:160)});
        fields.addView(note);
        var sheet=new ActionSheet(host).title(R.string.invoice_type_quotation).setView(fields)
                .setPositiveButton(issue?(thermal?R.string.issue_thermal108:R.string.q98_issue):R.string.q98_no,null)
                .setNegativeButton(android.R.string.cancel,null);
        if(issue) sheet.setMessage(host.getString(R.string.q98_note));
        sheet.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            String text=note.getText().toString().trim().replace('\n',' ');
            if(text.isEmpty()){note.setError(host.getString(R.string.q98_invalid));return;}
            if(!issue){sheet.dismiss();decide(text);return;}
            String n=NumericInputHelper.toAsciiDigits(days.getText().toString()).trim();
            if(!n.matches("[0-9]{1,3}") || Integer.parseInt(n)<1 || Integer.parseInt(n)>365){
                days.setError(host.getString(R.string.q98_invalid));return;
            }
            sheet.dismiss();
            save(text,Integer.parseInt(n));
        });
        sheet.show();
    }

    private void save(String terms,int days){
        AppExecutors.get().io().execute(()->{
            try{
                String payload=snapshot();
                if(payload==null){error(R.string.q98_changed);return;}
                Map<String,Object> data=new HashMap<>();
                data.put("author",uid);
                data.put("state","SENT");
                data.put("issued",FieldValue.serverTimestamp());
                data.put("expires",new Date(System.currentTimeMillis()+86400000L*days));
                data.put("terms",terms);
                data.put("payload",payload);
                if(!active()) return;
                FirebaseFirestore.getInstance().runTransaction(tx->{
                    if(tx.get(ref).exists()) throw new IllegalStateException();
                    tx.set(ref,data);
                    return true;
                }).addOnSuccessListener(host,ok->ref.get(Source.SERVER)
                        .addOnSuccessListener(host,this::share).addOnFailureListener(host,e->error(R.string.q98_error)))
                        .addOnFailureListener(host,e->error(R.string.q98_error));
            }catch(RuntimeException e){error(R.string.q98_error);}
        });
    }

    private void decide(String reason){
        if(!active()) return;
        Map<String,Object> update=new HashMap<>();
        update.put("state",reason==null?"ACCEPTED":"REJECTED");
        update.put("decided",FieldValue.serverTimestamp());
        if(reason!=null) update.put("reason",reason);
        ref.update(update).addOnSuccessListener(host,v->{
            if(convert==null && active()) register((OperationalDetailActivity)host);
            else open();
        }).addOnFailureListener(host,e->error(R.string.q98_error));
    }

    private void review(DocumentSnapshot doc){
        try{
            Offer offer=gson.fromJson(doc.getString("payload"),Offer.class);
            Date expiry=Objects.requireNonNull(doc.getDate("expires"));
            boolean expired=!expiry.after(new Date());
            boolean accepted="ACCEPTED".equals(doc.getString("state"));
            boolean rejected="REJECTED".equals(doc.getString("state"));
            int state=rejected?R.string.q98_rejected:expired?R.string.q98_expired:accepted?R.string.q98_accepted:R.string.q98_sent;
            String message=Objects.toString(offer.customer,host.getString(R.string.q98_customer))+" • "+
                    UIHelper.formatSmartAmount(offer.net)+"\n"+host.getString(R.string.q98_until)+" "+
                    java.text.DateFormat.getDateTimeInstance().format(expiry)+"\n"+doc.getString("terms");
            if(rejected) message+="\n"+doc.getString("reason");
            var sheet=new ActionSheet(host).title(state).setMessage(message).setNegativeButton(R.string.close,null);
            if(!expired && !rejected){
                sheet.setNeutralButton(R.string.btn_print_thermal,(d,w)->{thermal=true;share(doc);});
                sheet.setNeutralButton(R.string.q98_share,(d,w)->share(doc));
                if(accepted && convert!=null) sheet.setPositiveButton(R.string.q98_convert,(d,w)->verify(doc));
                else if(!accepted){
                    sheet.setPositiveButton(R.string.q98_yes,(d,w)->decide(null));
                    sheet.setNegativeButton(R.string.q98_no,(d,w)->form(false));
                }
            }
            if(convert==null && (expired || rejected)) sheet.setNeutralButton(R.string.q99_view,(d,w)->details(offer));
            sheet.show();
        }catch(RuntimeException e){error(R.string.q98_error);}
    }

    private void verify(DocumentSnapshot doc){
        AppExecutors.get().io().execute(()->{
            try{
                String current=snapshot();
                if(current==null || !com.google.gson.JsonParser.parseString(current).equals(com.google.gson.JsonParser.parseString(doc.getString("payload"))) || !doc.getDate("expires").after(new Date())){
                    error(R.string.q98_changed);return;
                }
                host.runOnUiThread(()->{if(active()) convert.run();});
            }catch(RuntimeException e){error(R.string.q98_error);}
        });
    }

    private void share(DocumentSnapshot doc){
        if(!active()) return;
        var user=SessionManager.getInstance(host).getCurrentUser();
        AppExecutors.get().io().execute(()->{
            try{
                Offer o=gson.fromJson(doc.getString("payload"),Offer.class);
                var h=new InvoiceHeader();
                h.type="QUOTATION";
                h.currencyId=o.currency;
                h.invoiceNumber="Q-"+id.substring(0,Math.min(12,id.length()));
                h.date=doc.getDate("issued").getTime();
                h.dueDate=doc.getDate("expires").getTime();
                h.notes=doc.getString("terms");
                if(o.installments!=null) h.notes+=" • "+host.getString(R.string.plan101_count,o.installments)
                        +" • "+host.getString(R.string.due_date)+" "+java.text.DateFormat.getDateInstance().format(new Date(o.firstDue));
                h.totalAmount=o.total;
                h.discountAmount=o.discount;
                h.taxAmount=o.tax;
                h.netAmount=o.net;
                if(!active())return;
                if(thermal){
                    new ThermalPrinterManager(host).printInvoiceReceipt(h,Arrays.asList(o.items),user,o.customer,null,null,
                        new ThermalPrinterManager.PrintCallback(){
                            public void onSuccess(String message){notifyResult(message);}
                            public void onError(String message){notifyResult(message);}
                            private void notifyResult(String message){
                                host.runOnUiThread(()->{if(active())Toast.makeText(host,message,Toast.LENGTH_LONG).show();});
                            }
                        });
                }else new PdfReportManager(host).shareQuote(host,h,Arrays.asList(o.items),user,o.customer);
            }catch(RuntimeException e){error(R.string.q98_error);}
        });
    }

    private void details(Offer offer){
        if(!(host instanceof OperationalDetailActivity)) return;
        List<String> labels=new ArrayList<>();
        for(var item:offer.items) labels.add(item.productName+"  "+Objects.toString(item.unitName,"")+"\n"
                +UnitConversionHelper.formatQty(item.quantity)+" × "+UIHelper.formatSmartAmount(item.price)
                +" = "+UIHelper.formatSmartAmount(item.total));
        OperationalDetailActivity.results(host,UIHelper.formatSmartAmount(offer.net),labels,null);

    }

    public static void register(OperationalDetailActivity host){
        String company=NotificationHelper.company(host),uid=NotificationHelper.uid();
        if(!allowed(host)){host.finish();return;}
        var query=FirebaseFirestore.getInstance().collection("companies").document(company)
                .collection("quotations").whereEqualTo("author",uid);
        loadPage(host,company,uid,query,null,new ArrayList<>());
    }

    private static void loadPage(OperationalDetailActivity host,String company,String uid,Query query,
                                 DocumentSnapshot after,List<DocumentSnapshot> previous){
        if(!NotificationHelper.active(host,company,uid) || !allowed(host)) return;
        Query page=after==null?query:query.startAfter(after);
        page.limit(31).get(Source.SERVER).addOnCompleteListener(host,t->{
            if(!NotificationHelper.active(host,company,uid) || !allowed(host)) return;
            if(!t.isSuccessful()){OperationalDetailActivity.failed(host,R.string.q98_error);return;}
            List<DocumentSnapshot> docs=t.getResult().getDocuments();
            List<String> labels=new ArrayList<>();
            List<Runnable> actions=new ArrayList<>();
            if(!previous.isEmpty()){
                labels.add(host.getString(R.string.q99_prev));
                actions.add(()->{
                    var stack=new ArrayList<>(previous);
                    loadPage(host,company,uid,query,stack.remove(stack.size()-1),stack);
                });
            }
            Map<Integer,Integer> counts=new LinkedHashMap<>();
            Gson parser=new Gson();
            for(var doc:docs.subList(0,Math.min(30,docs.size()))){
                try{
                    Offer offer=parser.fromJson(doc.getString("payload"),Offer.class);
                    boolean expired=!doc.getDate("expires").after(new Date());
                    int state="REJECTED".equals(doc.getString("state"))?R.string.q98_rejected:
                            expired?R.string.q98_expired:"ACCEPTED".equals(doc.getString("state"))?
                            R.string.q98_accepted:R.string.q98_sent;
                    counts.merge(state,1,Integer::sum);
                    String key=doc.getId();
                    labels.add("Q-"+key.substring(0,Math.min(12,key.length()))+" • "+host.getString(state)+"\n"
                            +Objects.toString(offer.customer,host.getString(R.string.q98_customer))+" • "
                            +UIHelper.formatSmartAmount(offer.net)+"\n"+host.getString(R.string.q98_until)+" "
                            +java.text.DateFormat.getDateInstance().format(doc.getDate("expires")));
                    actions.add(()->new QuoteSheet(host,key,null).open());
                }catch(RuntimeException e){
                    labels.add(host.getString(R.string.q98_error));
                    actions.add(()->{});
                }
            }
            if(docs.size()>30){
                labels.add(host.getString(R.string.q99_next));
                actions.add(()->{
                    var stack=new ArrayList<>(previous);
                    stack.add(after);
                    loadPage(host,company,uid,query,docs.get(29),stack);
                });
            }
            var chart=new com.hpp.accountantpro.ui.reports.ReportChart(R.string.offers107,false);
            counts.forEach((state,count)->chart.add(state,count.doubleValue()));
            host.render(host.getString(R.string.q99_page,previous.size()+1),labels,
                    index->actions.get(index).run(),false,chart);
        });
    }
}
