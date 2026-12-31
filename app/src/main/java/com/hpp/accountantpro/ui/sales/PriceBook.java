package com.hpp.accountantpro.ui.sales;

import android.app.Application;
import com.google.firebase.firestore.*;
import com.hpp.accountantpro.utils.NotificationHelper;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;

final class PriceBook {
    private final Application context;
    private final String company,uid;
    private final CountDownLatch initial=new CountDownLatch(1);
    private final Map<String,Object> prices=new ConcurrentHashMap<>();
    private volatile boolean verified;
    private final java.util.concurrent.atomic.AtomicBoolean warned=new java.util.concurrent.atomic.AtomicBoolean();
    private ListenerRegistration subscription;

    static CollectionReference collection(String company){
        return FirebaseFirestore.getInstance().collection("companies").document(company).collection("selling_prices");
    }

    static String key(String type,String... parts){
        StringBuilder result=new StringBuilder(type+"_");
        for(String part:parts)result.append(Base64.getUrlEncoder().withoutPadding()
                .encodeToString(Objects.toString(part,"").getBytes(StandardCharsets.UTF_8))).append('.');
        return result.toString();
    }

    static String item(String product,String unit,double factor,String currency){
        return key("item",product,unit,Double.toString(factor),currency);
    }

    PriceBook(Application app){
        context=app;
        company=NotificationHelper.company(app);
        uid=NotificationHelper.uid();
        if(!NotificationHelper.active(app,company,uid)){initial.countDown();return;}
        subscription=collection(company).addSnapshotListener(MetadataChanges.INCLUDE,(snap,error)->{
            synchronized(prices){
                verified=error==null && snap!=null && !snap.getMetadata().isFromCache();
                if(verified)warned.set(false);
                if(error!=null || snap==null || !NotificationHelper.active(app,company,uid))prices.clear();
                else for(DocumentChange change:snap.getDocumentChanges()){
                    var doc=change.getDocument();
                    Object value=doc.get("value");
                    if(change.getType()==DocumentChange.Type.REMOVED || value==null)prices.remove(doc.getId());
                    else prices.put(doc.getId(),value);
                }
            }
            initial.countDown();
        });
    }

    void close(){if(subscription!=null)subscription.remove();initial.countDown();prices.clear();}

    double[] lookup(String partner,String item){
        if(partner==null || partner.isEmpty() || !NotificationHelper.active(context,company,uid))return new double[2];
        try{if(!warned.get())initial.await(2,TimeUnit.SECONDS);}
        catch(InterruptedException cancelled){Thread.currentThread().interrupt();}
        if(!verified && warned.compareAndSet(false,true)){
            new android.os.Handler(android.os.Looper.getMainLooper()).post(()->{
                if(!verified && NotificationHelper.active(context,company,uid))
                    android.widget.Toast.makeText(context,com.hpp.accountantpro.R.string.price150_offline,android.widget.Toast.LENGTH_LONG).show();
            });
        }
        synchronized(prices){return resolve(prices,partner,item);}
    }

    static double[] resolve(Map<String,Object> prices,String partner,String item){
        Object list=prices.get(key("customer",partner));
        Object price=list instanceof String?prices.get(key("list",(String)list,item)):null;
        Object contract=prices.get(key("contract",partner,item));
        return new double[]{contract instanceof Long?(Long)contract/100d:0,price instanceof Long?(Long)price/100d:0};
    }
}
