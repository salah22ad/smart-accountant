package com.hpp.accountantpro.ui.common;

import android.Manifest;
import android.app.Dialog;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.Gravity;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageButton;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.DialogFragment;

import com.hpp.accountantpro.R;
import com.journeyapps.barcodescanner.DecoratedBarcodeView;

/** ماسح باركود مدمج بنافذة صغيرة بوسط الشاشة (يعمل بدون GMS) مع طلب إذن الكاميرا runtime. */
public class BarcodeScannerDialogFragment extends DialogFragment {
    public interface OnScan { void onScan(String code); }
    private OnScan listener;
    private DecoratedBarcodeView scannerView;
    private boolean delivered = false;
    private boolean cameraReady = false;

    private final ActivityResultLauncher<String> requestCamera =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted) {
                    cameraReady = true;
                    if (scannerView != null) scannerView.resume();
                } else {
                    Toast.makeText(requireContext(), R.string.scanner_camera_permission_needed, Toast.LENGTH_LONG).show();
                    dismiss();
                }
            });

    public BarcodeScannerDialogFragment setOnScanListener(OnScan l){ this.listener = l; return this; }

    @NonNull @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Dialog d = new Dialog(requireContext());
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        d.setContentView(R.layout.dialog_barcode_scanner);
        Window w = d.getWindow();
        if (w != null) {
            w.setGravity(Gravity.CENTER);
            w.setLayout(dp(320), WindowManager.LayoutParams.WRAP_CONTENT);
            w.setDimAmount(0.5f);
        }
        d.setCanceledOnTouchOutside(true);
        scannerView = d.findViewById(R.id.scannerView);
        ImageButton close = d.findViewById(R.id.btnCloseScanner);
        close.setOnClickListener(v -> dismiss());
        scannerView.decodeContinuous(result -> {
            if (delivered) return;
            String txt = result.getText();
            if (txt == null || txt.trim().isEmpty()) return;
            delivered = true;
            if (listener != null) listener.onScan(txt.trim());
            dismiss();
        });
        return d;
    }

    private int dp(int v){ return (int)(v*getResources().getDisplayMetrics().density); }

    @Override public void onResume() {
        super.onResume();
        if (ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            cameraReady = true;
            if (scannerView != null) scannerView.resume();
        } else {
            requestCamera.launch(Manifest.permission.CAMERA);
        }
    }
    @Override public void onPause() {
        if (scannerView != null) scannerView.pause();
        super.onPause();
    }
    @Override public void onDestroyView() {
        if (scannerView != null) scannerView.pause();
        scannerView = null;
        super.onDestroyView();
    }
}
