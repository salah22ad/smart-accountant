package com.hpp.accountantpro.ui.main;

import android.os.Bundle;
import android.view.View;
import android.widget.*;
import com.google.firebase.functions.*;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.NotificationHelper;
import java.util.*;

public final class BroadcastSheet extends ExpressiveBottomSheetDialogFragment {
    static BroadcastSheet create(String company,String uid) {
        BroadcastSheet sheet=new BroadcastSheet();
        Bundle b=new Bundle();
        b.putString("company",company);
        b.putString("uid",uid);
        sheet.setArguments(b);
        return sheet;
    }
    @Override protected int getContentLayoutRes() { return R.layout.sheet_broadcast; }
    @Override protected void onSheetViewCreated(View root,Bundle state) {
        Bundle args=requireArguments();
        String company=args.getString("company"), uid=args.getString("uid");
        EditText body=root.findViewById(R.id.announcementBody);
        View send=root.findViewById(R.id.submitBroadcast);
        View cancel=root.findViewById(R.id.cancelBroadcast);
        cancel.setOnClickListener(v->dismiss());
        send.setOnClickListener(v->{
            String message=body.getText().toString().trim();
            if (message.isEmpty()) { body.setError(getString(R.string.bell_announcement)); return; }
            if (!NotificationHelper.active(requireContext(),company,uid)) { dismiss(); return; }
            if (!message.equals(args.getString("last"))) {
                args.putString("last",message);
                args.putString("requestId",UUID.randomUUID().toString());
            }
            Map<String,Object> data=new HashMap<>();
            data.put("requestId",args.getString("requestId"));
            data.put("companyId",company);
            data.put("message",message);
            setCancelable(false);
            send.setEnabled(false);
            body.setEnabled(false);
            cancel.setEnabled(false);
            FirebaseFunctions.getInstance().getHttpsCallable("sendCompanyAnnouncement").call(data).addOnCompleteListener(task->{
                if (!isAdded() || !root.isAttachedToWindow()) return;
                setCancelable(true);
                send.setEnabled(true);
                cancel.setEnabled(true);
                body.setEnabled(true);
                Exception e=task.getException();
                boolean limit=e instanceof FirebaseFunctionsException &&
                    ((FirebaseFunctionsException)e).getCode()==FirebaseFunctionsException.Code.RESOURCE_EXHAUSTED;
                String status = getString(limit ? R.string.bell_quota : R.string.bell_failed);
                if (task.isSuccessful()) {
                    status = getString(R.string.bell_sent);
                    Object response = task.getResult().getData();
                    if (response instanceof Map && ((Map<?,?>)response).get("inboxes") instanceof Number) {
                        Map<?,?> values=(Map<?,?>)response;
                        Number n=(Number)values.get("inboxes");
                        Object accepted = values.get("accepted");
                        status = getString(R.string.bell_delivery,n.intValue(),accepted == null ? "…" : accepted.toString());
                    }
                } else if (e instanceof FirebaseFunctionsException && !limit) {
                    status = ((FirebaseFunctionsException)e).getCode()==FirebaseFunctionsException.Code.FAILED_PRECONDITION
                            ? getString(R.string.bell_none) : status+" · "+((FirebaseFunctionsException)e).getCode().name();
                }
                Toast.makeText(requireContext(),status,Toast.LENGTH_LONG).show();
                if (task.isSuccessful()) dismissAllowingStateLoss();
            });
        });
    }
}
