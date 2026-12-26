package com.hpp.accountantpro.sync;

import android.content.Context;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.*;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.CashShift;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.utils.*;
import java.util.*;
import java.util.concurrent.TimeUnit;

public final class ShiftSync {
    private ShiftSync() {}

    public static boolean supervisor(User u) {
        return u != null && (u.isSuperAdmin || "ADMIN".equals(u.roleCode) || "ACCOUNTANT".equals(u.roleCode));
    }

    static void exchange(Context ctx, AppDatabase db, DocumentReference company, String device) throws Exception {
        User user = SessionManager.getInstance(ctx).getCurrentUser();
        if (user == null) return;
        var shifts = company.collection("shifts");
        for (CashShift s : db.shiftDao().getUnsyncedShiftsSync()) {
            if (!user.id.equals(s.userId) && !user.id.equals(s.approvedBy)) continue;
            Map<String,Object> data = new HashMap<>();
            data.put("userId",s.userId);
            data.put("userName",s.userName);
            data.put("boxId",s.boxId);
            data.put("shiftNumber",s.shiftNumber);
            data.put("status",s.status);
            data.put("openingBalance",s.openingBalance);
            data.put("transitAmount",s.transitAmount);
            data.put("actualClosingBalance",s.actualClosingBalance);
            data.put("expectedClosingBalance",s.expectedClosingBalance);
            data.put("variance",s.variance);
            data.put("openedAt",s.openedAt);
            data.put("closedAt",s.closedAt);
            data.put("updatedAt",s.updatedAt);
            data.put("approvedBy",s.approvedBy);
            data.put("approvedAt",s.approvedAt);
            data.put("notes",s.notes);
            data.put("serverUpdatedAt",FieldValue.serverTimestamp());
            if (s.approvedBy == null) data.put("device",device);
            var batch = company.getFirestore().batch();
            batch.set(shifts.document(s.id),data,SetOptions.merge());
            batch.set(company.collection("sync_beacons").document("master"),
                    Collections.singletonMap("masterVer",FieldValue.increment(1)),SetOptions.merge());
            Tasks.await(batch.commit(),25,TimeUnit.SECONDS);
            db.shiftDao().markUploaded(s.id,s.updatedAt,s.status);
        }
        // Refresh only this employee's pending receipts. Approval was already
        // posted by the supervisor, so do not create a second journal here.
        for (CashShift pending : db.shiftDao().getPendingHandoverShiftsSync()) {
            if (!pending.isSynced || !user.id.equals(pending.userId)) continue;
            DocumentSnapshot receipt = Tasks.await(shifts.document(pending.id).get(Source.SERVER),
                    25,TimeUnit.SECONDS);
            if (!"CLOSED".equals(receipt.getString("status"))
                    || !user.id.equals(receipt.getString("userId"))
                    || receipt.getString("approvedBy") == null) continue;
            CashShift approved = receipt.toObject(CashShift.class);
            if (approved == null) continue;
            db.runInTransaction(() -> {
                CashShift local = db.shiftDao().getByIdSync(pending.id);
                if (local == null || !local.isSynced || !"PENDING_HANDOVER".equals(local.status)
                        || local.updatedAt != pending.updatedAt) return;
                local.status = approved.status;
                local.approvedBy = approved.approvedBy;
                local.approvedAt = approved.approvedAt;
                local.updatedAt = approved.updatedAt;
                db.shiftDao().update(local);
            });
        }
        boolean ownOnly = !supervisor(user);
        if (ownOnly && !user.requireShiftOpening) return;
        var prefs = PrefsManager.getInstance(ctx);
        String key = "shift_pull_" + company.getId() + "_" + user.id;
        long cursor = prefs.getLong(key,0);
        long next = cursor;
        var active = shifts.whereGreaterThanOrEqualTo("serverUpdatedAt",new Date(cursor));
        if (ownOnly) active = active.whereEqualTo("userId", user.id);
        var docs = Tasks.await(active.get(Source.SERVER),25,TimeUnit.SECONDS);
        for (DocumentSnapshot doc : docs) {
            var stamp = doc.getDate("serverUpdatedAt");
            if (stamp != null) next = Math.max(next,stamp.getTime());
            CashShift s = doc.toObject(CashShift.class);
            if (s == null || s.userId == null || (ownOnly && !user.id.equals(s.userId))) continue;
            // Never resume another device's till from a historical snapshot.
            if (user.id.equals(s.userId) && CashShift.STATUS_OPEN.equals(s.status)) continue;
            s.id = doc.getId();
            s.isSynced = true;
            db.runInTransaction(() -> {
                CashShift old = db.shiftDao().getByIdSync(s.id);
                if (old == null || (old.isSynced && old.updatedAt < s.updatedAt))
                    db.shiftDao().insert(s);
            });
        }
        prefs.saveLong(key,next);
    }

    // Prevent two manager devices posting the same receipt while Room is offline.
    public static void claim(Context ctx, CashShift s) throws Exception {
        var prefs = PrefsManager.getInstance(ctx);
        if ("GUEST".equals(prefs.getString(PrefsManager.KEY_AUTH_TYPE,"GUEST"))) return;
        String device = DeviceInfoHelper.getOrCreateDeviceId(ctx);
        var fs = FirebaseFirestore.getInstance();
        var ref = fs.collection("companies").document(prefs.getString(PrefsManager.KEY_ACTIVE_COMPANY_ID,""))
                .collection("shifts").document(s.id);
        Tasks.await(fs.runTransaction(tx -> {
            var snapshot = tx.get(ref);
            String holder = snapshot.getString("claimDevice");
            if (!CashShift.STATUS_PENDING_HANDOVER.equals(snapshot.getString("status"))
                    || !s.userId.equals(snapshot.getString("userId"))
                    || snapshot.getDouble("transitAmount") == null
                    || !(Math.abs(s.transitAmount - snapshot.getDouble("transitAmount")) < 0.005)
                    || (holder != null && !holder.equals(device)))
                throw new IllegalStateException("تسليم غير متاح أو محجوز على جهاز آخر");
            if (holder == null) tx.update(ref,"claimDevice",device);
            return true;
        }),25,TimeUnit.SECONDS);
    }
}
