package com.hpp.accountantpro.accounting;

import android.content.Context;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.functions.FirebaseFunctions;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.JournalEntry;
import com.hpp.accountantpro.utils.PrefsManager;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Run on a worker before the Room transaction. Cloud posting rechecks the claim. */
public final class PayrollSourceGuard {
    private PayrollSourceGuard() {}

    public static void check(Context context, JournalEntry entry) {
        if (entry == null) return;
        String type=entry.referenceType;
        if (!"PAYMENT".equals(type) && !"SHIFT_SHORTAGE".equals(type)
                && !"SHIFT_HANDOVER_SHORTAGE".equals(type) && !"SHIFT_REALLOC_SHIFT_SHORTAGE".equals(type)
                && !"SHIFT_REALLOC_SHIFT_HANDOVER_SHORTAGE".equals(type)) return;
        PrefsManager prefs=PrefsManager.getInstance(context);
        if ("GUEST".equals(prefs.getString(PrefsManager.KEY_AUTH_TYPE,"GUEST"))) return;
        String company=prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID,"");
        String unavailable=context.getString(R.string.pay92_check);
        if (company==null || company.isEmpty()) throw new IllegalStateException(unavailable);
        Map<String,Object> request=new HashMap<>();
        request.put("companyId",company);
        request.put("entryId",entry.id);
        request.put("checkOnly",true);
        Object response;
        try {
            response=Tasks.await(FirebaseFunctions.getInstance().getHttpsCallable("reverseJournalEntry")
                    .call(request),15,TimeUnit.SECONDS).getData();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(unavailable,e);
        } catch (Exception e) {
            throw new IllegalStateException(unavailable,e);
        }
        if (!company.equals(prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID,""))
                || !(response instanceof Map)) throw new IllegalStateException(unavailable);
        Object available=((Map<?,?>)response).get("available");
        if (Boolean.FALSE.equals(available)) throw new IllegalStateException(context.getString(R.string.pay92_used));
        if (!Boolean.TRUE.equals(available)) throw new IllegalStateException(unavailable);
    }
}
