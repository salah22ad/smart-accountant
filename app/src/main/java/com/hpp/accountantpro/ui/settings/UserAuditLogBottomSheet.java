package com.hpp.accountantpro.ui.settings;
import com.hpp.accountantpro.utils.AppExecutors;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.AuditLog;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import com.hpp.accountantpro.utils.AppFontHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Executors;

/**
 * شيت سجل نشاط وتدقيق الموظف (AuditLog BottomSheet) ببطاقات تعبيرية.
 */
public class UserAuditLogBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private static final String ARG_USER_ID = "arg_user_id";
    private static final String ARG_USER_NAME = "arg_user_name";

    public static UserAuditLogBottomSheet newInstance(@NonNull String userId, @NonNull String userName) {
        UserAuditLogBottomSheet sheet = new UserAuditLogBottomSheet();
        Bundle args = new Bundle();
        args.putString(ARG_USER_ID, userId);
        args.putString(ARG_USER_NAME, userName);
        sheet.setArguments(args);
        return sheet;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_user_audit_log;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View contentView, @Nullable Bundle savedInstanceState) {
        Bundle args = getArguments();
        if (args == null) return;

        String userId = args.getString(ARG_USER_ID, "");
        String userName = args.getString(ARG_USER_NAME, "");

        TextView tvTitle = contentView.findViewById(R.id.tvAuditSheetTitle);
        View emptyCard = contentView.findViewById(R.id.cardAuditEmpty);
        RecyclerView rv = contentView.findViewById(R.id.rvAuditLogs);

        tvTitle.setText(getString(R.string.audit_log_title, userName));

        AuditLogAdapter adapter = new AuditLogAdapter();
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        rv.setAdapter(adapter);

        Context appCtx = requireContext().getApplicationContext();
        AppExecutors.get().io().execute(() -> {
            List<AuditLog> logs = AppDatabase.getDatabase(appCtx).auditLogDao().getLogsByUserIdSync(userId);
            if (isAdded() && getActivity() != null) {
                getActivity().runOnUiThread(() -> {
                    boolean empty = (logs == null || logs.isEmpty());
                    emptyCard.setVisibility(empty ? View.VISIBLE : View.GONE);
                    rv.setVisibility(empty ? View.GONE : View.VISIBLE);
                    if (!empty) {
                        adapter.setItems(logs);
                    }
                });
            }
        });
    }

    private static class AuditLogAdapter extends RecyclerView.Adapter<AuditLogAdapter.VH> {
        private final List<AuditLog> items = new ArrayList<>();
        private final SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US);

        void setItems(List<AuditLog> list) {
            items.clear();
            if (list != null) items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_audit_log_card, parent, false);
            AppFontHelper.applyFontToViewTree(parent.getContext(), v);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            AuditLog log = items.get(position);
            long ts = log.timestamp > 0 ? log.timestamp
                    : (log.createdAt != null ? log.createdAt : System.currentTimeMillis());
            h.tvAction.setText(log.actionType != null && !log.actionType.isEmpty() ? log.actionType : "-");
            h.tvTime.setText(sdf.format(new Date(ts)));
            h.tvDetails.setText(log.details != null ? log.details : "");
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class VH extends RecyclerView.ViewHolder {
            final TextView tvAction;
            final TextView tvTime;
            final TextView tvDetails;

            VH(@NonNull View itemView) {
                super(itemView);
                tvAction = itemView.findViewById(R.id.tvAuditAction);
                tvTime = itemView.findViewById(R.id.tvAuditTime);
                tvDetails = itemView.findViewById(R.id.tvAuditDetails);
            }
        }
    }
}
