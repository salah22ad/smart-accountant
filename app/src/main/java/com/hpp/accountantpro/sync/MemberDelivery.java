package com.hpp.accountantpro.sync;

import android.content.Context;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.Source;
import com.google.gson.Gson;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.cloud.CloudEmployeeRepository;
import com.hpp.accountantpro.data.dao.UserDao;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.utils.EmployeeCodeHelper;
import com.hpp.accountantpro.utils.PrefsManager;
import com.hpp.accountantpro.utils.SessionManager;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** The user row and its delivery token commit in the same Room transaction. */
public final class MemberDelivery {
    private MemberDelivery(){}

    public static void queue(Context context,UserDao dao,User user){
        if(!EmployeeCodeHelper.isAssignable(user.employeeCode)){
            for(int i=0;i<64;i++){
                String code=EmployeeCodeHelper.candidate(user.id,i);
                if(EmployeeCodeHelper.isAssignable(code) && dao.countByEmployeeCodeExcludingId(code,user.id)==0){
                    user.employeeCode=code;
                    break;
                }
            }
            if(!EmployeeCodeHelper.isAssignable(user.employeeCode))throw new IllegalStateException("No free employee code");
        }
        PrefsManager prefs=PrefsManager.getInstance(context);
        if("GUEST".equals(prefs.getString(PrefsManager.KEY_AUTH_TYPE,"GUEST")))return;
        user.memberCompany=prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID,"");
        if(user.memberCompany.trim().isEmpty())throw new IllegalStateException("Missing company");
        user.memberRequest=UUID.randomUUID().toString();
        user.memberError=null;
        if(user.notificationPrefs!=null)user.memberBells=new Gson().toJson(user.notificationPrefs);
        user.isSynced=false;
    }

    public static int changeLogin(Context context,String id,Boolean active,String hash){
        AppDatabase db=AppDatabase.getDatabase(context);
        try{
            boolean pending=db.runInTransaction(()->{
                var dao=db.userDao();
                User user=dao.getUserByIdSync(id);
                if(user==null || user.isDeleted)throw new IllegalStateException("Missing user");
                if(active!=null)user.isActive=active;
                if(hash!=null)user.passwordHash=hash;
                user.updatedAt=System.currentTimeMillis();
                if(!user.isSuperAdmin)queue(context,dao,user);
                dao.update(user);
                return user.memberRequest!=null;
            });
            if(pending)SyncManager.triggerSync(context);
            return pending?com.hpp.accountantpro.R.string.member_wait:0;
        }catch(RuntimeException failure){
            return com.hpp.accountantpro.R.string.member_local_failed;
        }
    }

    static boolean flush(Context context,AppDatabase db,DocumentReference company,boolean owner){
        User actor=SessionManager.getInstance(context).getCurrentUser();
        if(!owner && (actor==null || !actor.canManageUsers))return true;
        var dao=db.userDao();
        boolean success=true;
        for(User user:dao.pendingMembers(company.getId())){
            try{
                if(owner && user.employeeId!=null && !user.employeeId.isEmpty()){
                    var hr=db.employeeDao().getEmployeeByIdSync(user.employeeId);
                    if(hr==null || !hr.isSynced){success=false;continue;}
                }
                var remote=Tasks.await(company.collection("members").document(user.id).get(Source.SERVER),15,TimeUnit.SECONDS);
                String request=user.memberRequest;
                if(request.equals(remote.getString("memberRequestId"))){
                    dao.confirmMember(user.id,request,remote.getString("employeeCode"));
                    continue;
                }
                User latest=dao.getUserByIdSync(user.id);
                if(latest==null || !request.equals(latest.memberRequest))continue;
                if(user.memberBells!=null)user.notificationPrefs=new Gson().fromJson(user.memberBells,
                        new com.google.gson.reflect.TypeToken<java.util.Map<String,Boolean>>(){}.getType());
                CountDownLatch done=new CountDownLatch(1);
                int[] result={CloudEmployeeRepository.SAVE_ERROR};
                CloudEmployeeRepository.saveEmployeeToCloud(context,user,remote.getString("email"),remote.getString("phone"),
                        remote.exists(),(code,error)->{result[0]=code;done.countDown();});
                if(!done.await(65,TimeUnit.SECONDS))return false;
                switch(result[0]){
                    case CloudEmployeeRepository.SAVE_OK:
                        dao.confirmMember(user.id,request,user.employeeCode);break;
                    case CloudEmployeeRepository.SAVE_CONFLICT_EMAIL:dao.rejectMember(user.id,request,"email");break;
                    case CloudEmployeeRepository.SAVE_CONFLICT_PHONE:dao.rejectMember(user.id,request,"phone");break;
                    case CloudEmployeeRepository.SAVE_CONFLICT_CODE:dao.rejectMember(user.id,request,"code");break;
                    default:success=false;
                }
            }catch(InterruptedException stopped){
                Thread.currentThread().interrupt();
                return false;
            }catch(Exception unavailable){
                android.util.Log.w("MemberDelivery","Deferred: "+unavailable.getClass().getSimpleName());
                return false;
            }
        }
        return success;
    }
}
