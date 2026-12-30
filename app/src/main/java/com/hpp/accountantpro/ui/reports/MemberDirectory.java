package com.hpp.accountantpro.ui.reports;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;
import com.hpp.accountantpro.utils.NotificationHelper;
import java.util.*;

/** Resolve only the current page. A missing name must not expose a member UID. */
final class MemberDirectory {
    static List<String> missing(Collection<String> requested,Map<String,String> names){
        Set<String> ids=new LinkedHashSet<>();
        for(String id:requested){
            if(id==null || id.trim().isEmpty() || id.contains("/"))continue;
            String name=names.getOrDefault(id,"").trim();
            if(name.isEmpty() || name.equals(id))ids.add(id);
        }
        return new ArrayList<>(ids);
    }

    static void complete(String company,String uid,Collection<String> requested,
                         Map<String,String> names,Runnable ready){
        List<String> ids=missing(requested,names);
        if(ids.isEmpty()){ready.run();return;}
        List<Task<QuerySnapshot>> reads=new ArrayList<>();
        for(int i=0;i<ids.size();i+=30){
            reads.add(NotificationHelper.member(company,uid).getParent()
                    .whereIn(FieldPath.documentId(),ids.subList(i,Math.min(i+30,ids.size()))).get(Source.SERVER));
        }
        Tasks.whenAllComplete(reads).addOnCompleteListener(done->{
            for(var read:reads)if(read.isSuccessful())for(var member:read.getResult()){
                Object value=member.get("name");
                if(!(value instanceof String))continue;
                String name=((String)value).trim();
                if(!name.isEmpty() && !member.getId().equals(name))names.put(member.getId(),name);
            }
            ready.run();
        });
    }
}
