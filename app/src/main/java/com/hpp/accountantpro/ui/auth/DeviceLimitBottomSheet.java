package com.hpp.accountantpro.ui.auth;

import android.content.DialogInterface;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.cloud.CloudAuthRepository;
import com.hpp.accountantpro.data.models.ActiveDeviceInfo;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;

import java.util.ArrayList;
import java.util.List;

/**
 * شيت إدارة الأجهزة النشطة عند بلوغ حد max_devices.
 * يعرض اسم الجهاز وموديله وآخر ظهور مع زر إزالة لكل جهاز، ويسمح بالدخول فور توفر مقعد شاغر.
 */
public class DeviceLimitBottomSheet extends ExpressiveBottomSheetDialogFragment {

    private static final String ARG_MAX_DEVICES = "arg_max_devices";
    private static final String ARG_DEVICES_JSON = "arg_devices_json";
    private static final String ARG_DOC_PATH = "arg_doc_path";
    private static final String ARG_IS_MEMBER = "arg_is_member";

    public interface OnDeviceLimitActionListener {
        void onDeviceSlotFreed();
        void onRequestEmployeeDeviceRemoval(String id);
        void onCancelled();
    }

    private int maxDevices = 1;
    private String targetDocPath = "";
    private boolean isMemberDoc = false;
    private final List<ActiveDeviceInfo> activeDevices = new ArrayList<>();
    private OnDeviceLimitActionListener listener;
    private boolean slotFreedDispatched = false;
    private boolean isBusy = false;

    private TextView tvSubtitle, tvQuotaBadge;
    private DeviceAdapter adapter;

    public static DeviceLimitBottomSheet newInstance(int maxDevices,
                                                     @NonNull List<ActiveDeviceInfo> devices,
                                                     @NonNull String targetDocPath,
                                                     boolean isMemberDoc) {
        DeviceLimitBottomSheet sheet = new DeviceLimitBottomSheet();
        Bundle args = new Bundle();
        args.putInt(ARG_MAX_DEVICES, Math.max(1, maxDevices));
        args.putString(ARG_DEVICES_JSON, ActiveDeviceInfo.toJsonString(devices));
        args.putString(ARG_DOC_PATH, targetDocPath);
        args.putBoolean(ARG_IS_MEMBER, isMemberDoc);
        sheet.setArguments(args);
        return sheet;
    }

    public void setActionListener(@Nullable OnDeviceLimitActionListener l) {
        this.listener = l;
    }

    @Override
    protected int getContentLayoutRes() {
        return R.layout.sheet_device_limit;
    }

    @Override
    protected void onSheetViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        setCancelable(true);

        if (getArguments() != null) {
            maxDevices = Math.max(1, getArguments().getInt(ARG_MAX_DEVICES, 1));
            targetDocPath = getArguments().getString(ARG_DOC_PATH, "");
            isMemberDoc = getArguments().getBoolean(ARG_IS_MEMBER, false);
            activeDevices.clear();
            activeDevices.addAll(ActiveDeviceInfo.fromJsonString(getArguments().getString(ARG_DEVICES_JSON, "")));
        }

        tvSubtitle = view.findViewById(R.id.tvDeviceLimitSubtitle);
        tvQuotaBadge = view.findViewById(R.id.tvDeviceQuotaBadge);
        ImageButton btnClose = view.findViewById(R.id.btnCloseDeviceLimit);
        MaterialButton btnCancel = view.findViewById(R.id.btnCancelDeviceLimit);
        RecyclerView rv = view.findViewById(R.id.rvActiveDevices);

        btnClose.setOnClickListener(v -> dismiss());
        btnCancel.setOnClickListener(v -> dismiss());

        adapter = new DeviceAdapter();
        rv.setLayoutManager(new LinearLayoutManager(requireContext()));
        rv.setAdapter(adapter);

        updateHeaderCounters();
    }

    private void updateHeaderCounters() {
        int activeCount = activeDevices.size();
        tvQuotaBadge.setText(getString(R.string.device_limit_quota_badge_fmt, activeCount, maxDevices));
        if(isMemberDoc) tvSubtitle.setText(R.string.device87_hint);
        else if (maxDevices <= 1) {
            tvSubtitle.setText(R.string.device_limit_subtitle_single);
        } else {
            tvSubtitle.setText(getString(R.string.device_limit_subtitle_multi, maxDevices, activeCount));
        }
    }

    private void confirmAndRemoveDevice(@NonNull ActiveDeviceInfo device) {
        com.hpp.accountantpro.utils.FeedbackTone.play(requireContext(),true);
        if (isBusy) return;
        String displayName = !device.deviceName.isEmpty() ? device.deviceName : getString(R.string.device_unknown_name);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(isMemberDoc?R.string.device87_title:R.string.confirm_remove_device_title)
                .setMessage(getString(isMemberDoc?R.string.device87_confirm:R.string.confirm_remove_device_msg, displayName))
                .setPositiveButton((isMemberDoc?R.string.device87_ask:R.string.btn_remove_device), (d, w) -> performRemoval(device))
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void performRemoval(@NonNull ActiveDeviceInfo device) {
        if (targetDocPath == null || targetDocPath.isEmpty()) return;
        isBusy = true;
        adapter.notifyDataSetChanged();

        if (isMemberDoc) {
            if (listener != null) {
                slotFreedDispatched = true;
                listener.onRequestEmployeeDeviceRemoval(device.deviceId);
            }
            dismiss();
            return;
        }
        CloudAuthRepository.removeDeviceFromDoc(targetDocPath, device.deviceId, isMemberDoc, (success, errorMsg) -> {
            if (!isAdded() || getActivity() == null) return;
            getActivity().runOnUiThread(() -> {
                if (!isAdded()) return;
                isBusy = false;
                if (!success) {
                    adapter.notifyDataSetChanged();
                    Toast.makeText(requireContext(), R.string.err_remove_device_failed, Toast.LENGTH_LONG).show();
                    return;
                }

                activeDevices.remove(device);
                adapter.notifyDataSetChanged();
                updateHeaderCounters();

                if (activeDevices.size() < maxDevices) {
                    slotFreedDispatched = true;
                    Toast.makeText(requireContext(), R.string.msg_device_removed_entering, Toast.LENGTH_SHORT).show();
                    if (listener != null) {
                        listener.onDeviceSlotFreed();
                    }
                    dismissAllowingStateLoss();
                } else {
                    Toast.makeText(requireContext(), R.string.msg_device_removed_need_more, Toast.LENGTH_LONG).show();
                }
            });
        });
    }

    @Override
    public void onDismiss(@NonNull DialogInterface dialog) {
        super.onDismiss(dialog);
        if (!slotFreedDispatched && listener != null) {
            listener.onCancelled();
        }
    }

    private class DeviceAdapter extends RecyclerView.Adapter<DeviceAdapter.VH> {
        @NonNull @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_active_device_row, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH h, int position) {
            ActiveDeviceInfo d = activeDevices.get(position);
            h.tvName.setText(!d.deviceName.isEmpty() ? d.deviceName : getString(R.string.device_unknown_name));

            String sub = d.getDisplaySubtitle();
            if (sub.isEmpty()) {
                h.tvModel.setVisibility(View.GONE);
            } else {
                h.tvModel.setVisibility(View.VISIBLE);
                h.tvModel.setText(sub);
            }

            h.tvLastSeen.setText(getString(R.string.device_last_seen_fmt, d.formatLastSeen()));
            h.btnRemove.setEnabled(!isBusy);
            h.btnRemove.setText(isBusy ? R.string.btn_removing_device : (isMemberDoc?R.string.device87_ask:R.string.btn_remove_device));
            h.btnRemove.setOnClickListener(v -> confirmAndRemoveDevice(d));
        }

        @Override
        public int getItemCount() {
            return activeDevices.size();
        }

        class VH extends RecyclerView.ViewHolder {
            TextView tvName, tvModel, tvLastSeen;
            MaterialButton btnRemove;
            VH(View v) {
                super(v);
                tvName = v.findViewById(R.id.tvDeviceName);
                tvModel = v.findViewById(R.id.tvDeviceModel);
                tvLastSeen = v.findViewById(R.id.tvDeviceLastSeen);
                btnRemove = v.findViewById(R.id.btnRemoveActiveDevice);
            }
        }
    }
}
