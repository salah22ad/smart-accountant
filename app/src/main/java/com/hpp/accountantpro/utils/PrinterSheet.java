package com.hpp.accountantpro.utils;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.bluetooth.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.hardware.usb.*;
import android.net.nsd.*;
import android.os.*;
import android.view.View;
import android.widget.*;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.FragmentActivity;
import com.google.android.material.button.MaterialButton;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.ExpressiveBottomSheetDialogFragment;
import java.util.*;

@SuppressLint("MissingPermission")
public final class PrinterSheet extends ExpressiveBottomSheetDialogFragment {
    static final String USB = "thermal_usb", PORT = "thermal_port";
    private static final String TAG = "printerPicker";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<String> shown = new HashSet<>();
    private final List<Runnable> cleanup = new ArrayList<>();
    private int generation, type;
    private TextView status;
    private LinearLayout devices;
    private Runnable selected, cancelled;
    private final ActivityResultLauncher<String[]> permissions = registerForActivityResult(
            new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                if (getView() != null && type == 0) scan(0, false);
            });

    public static void open(FragmentActivity host, int type, Runnable selected, Runnable cancelled) {
        if (host == null || host.isFinishing() || host.isDestroyed()
                || host.getSupportFragmentManager().isStateSaved()
                || host.getSupportFragmentManager().findFragmentByTag(TAG) != null) {
            cancelled.run();
            return;
        }
        PrinterSheet sheet = new PrinterSheet();
        Bundle args = new Bundle();
        args.putInt("type", type);
        sheet.setArguments(args);
        sheet.selected = selected;
        sheet.cancelled = cancelled;
        sheet.showNow(host.getSupportFragmentManager(), TAG);
    }

    static String key(int type) {
        return type == 0 ? PrefsManager.KEY_PRINTER_MAC : type == 1 ? PrefsManager.KEY_PRINTER_WIFI_IP : USB;
    }

    public static String label(PrefsManager prefs, int type) {
        return prefs.getString("printer_label_" + type, prefs.getString(key(type), ""));
    }

    @Override protected int getContentLayoutRes() { return R.layout.sheet_printers; }

    @Override protected void onSheetViewCreated(View root, Bundle state) {
        if (selected == null) { dismissAllowingStateLoss(); return; }
        status = root.findViewById(R.id.discoveryStatus);
        devices = root.findViewById(R.id.devices);
        Spinner transport = root.findViewById(R.id.transport);
        transport.setAdapter(new ArrayAdapter<>(requireContext(), android.R.layout.simple_spinner_dropdown_item,
                new String[]{"Bluetooth", "Wi-Fi", "USB"}));
        transport.setSelection(requireArguments().getInt("type"));
        EditText ip = root.findViewById(R.id.manualIp);
        View use = root.findViewById(R.id.useIp);
        use.setOnClickListener(v -> {
            String address = ip.getText().toString().trim();
            if (!android.util.Patterns.IP_ADDRESS.matcher(address).matches()) ip.setError(getString(R.string.printer_host));
            else choose(address, address, 9100);
        });
        transport.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            public void onNothingSelected(AdapterView<?> parent) {}
            public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                ip.setVisibility(position == 1 ? View.VISIBLE : View.GONE);
                use.setVisibility(ip.getVisibility());
                scan(position, true);
            }
        });
        root.findViewById(R.id.rescan).setOnClickListener(v -> scan(type, true));
        root.findViewById(R.id.dismissPicker).setOnClickListener(v -> dismiss());
    }

    private void choose(String address, String name, int port) {
        if (selected == null) return;
        PrefsManager prefs = PrefsManager.getInstance(requireContext());
        prefs.saveString(key(type), address);
        prefs.saveString("printer_label_" + type, name);
        if (type == 1) prefs.saveInt(PORT, port);
        prefs.saveInt(PrefsManager.KEY_PRINTER_TYPE, type);
        Runnable resume = selected;
        selected = cancelled = null;
        stop();
        dismissAllowingStateLoss();
        resume.run();
    }

    private void stop() {
        generation++;
        main.removeCallbacksAndMessages(null);
        for (Runnable action : cleanup) {
            try { action.run(); } catch (RuntimeException ignored) {}
        }
        cleanup.clear();
    }

    @Override public void onDestroyView() {
        stop();
        if (cancelled != null) cancelled.run();
        selected = cancelled = null;
        super.onDestroyView();
    }

    private void scan(int mode, boolean ask) {
        stop();
        int token = generation;
        type = mode;
        devices.removeAllViews();
        shown.clear();
        status.setText(R.string.printer_searching);
        try {
            if (type == 0) bluetooth(token, ask);
            else if (type == 1) network(token);
            else usb(token);
        } catch (RuntimeException failure) {
            status.setText(R.string.printer_none);
        }
        main.postDelayed(() -> {
            if (generation == token && type != 0) status.setText(shown.isEmpty() ? R.string.printer_none : R.string.printer_choose);
        }, 10000);
    }

    private void row(String address, String title, Runnable select) {
        if (!shown.add(address)) return;
        MaterialButton button = (MaterialButton) getLayoutInflater().inflate(R.layout.item_thermal_printer, devices, false);
        button.setText(title);
        button.setAllCaps(false);
        button.setOnClickListener(v -> select.run());
        devices.addView(button);
    }

    private void bluetooth(int token, boolean ask) {
        Context c = requireContext();
        String[] required = Build.VERSION.SDK_INT >= 31
                ? new String[]{Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN}
                : new String[]{Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION};
        for (String permission : required) {
            if (c.checkSelfPermission(permission) != PackageManager.PERMISSION_GRANTED) {
                status.setText(R.string.printer_enable);
                if (ask) permissions.launch(required);
                return;
            }
        }
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null || !adapter.isEnabled()) {
            status.setText(R.string.printer_enable);
            return;
        }
        status.setText(R.string.printer_bt);
        for (BluetoothDevice device : adapter.getBondedDevices()) addBluetooth(device);
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                if (token != generation) return;
                try {
                    BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                    if (device != null) addBluetooth(device);
                } catch (SecurityException denied) { status.setText(R.string.printer_enable); }
            }
        };
        ContextCompat.registerReceiver(c, receiver, new IntentFilter(BluetoothDevice.ACTION_FOUND), ContextCompat.RECEIVER_EXPORTED);
        cleanup.add(() -> c.unregisterReceiver(receiver));
        if (adapter.startDiscovery()) cleanup.add(adapter::cancelDiscovery);
        main.postDelayed(() -> {
            if (token == generation && shown.isEmpty()) status.setText(R.string.printer_none);
        }, 15000);
    }

    private void addBluetooth(BluetoothDevice device) {
        if (device.getType() == BluetoothDevice.DEVICE_TYPE_LE) return;
        BluetoothClass category = device.getBluetoothClass();
        if (category != null) {
            int major = category.getMajorDeviceClass();
            if (major == BluetoothClass.Device.Major.AUDIO_VIDEO || major == BluetoothClass.Device.Major.PHONE
                    || major == BluetoothClass.Device.Major.WEARABLE || major == BluetoothClass.Device.Major.COMPUTER) return;
        }
        String address = device.getAddress();
        String name = device.getName();
        String title = name == null ? address : name + "\n" + address;
        row(address, title, () -> choose(address, title, 0));
    }

    private void usb(int token) {
        Context c = requireContext();
        UsbManager manager = c.getSystemService(UsbManager.class);
        for (UsbDevice device : manager.getDeviceList().values()) {
            UsbPrinter printer = UsbPrinter.find(device);
            if (printer == null) continue;
            String name = (device.getProductName() == null ? "USB" : device.getProductName()) + " · " + printer.id();
            row(printer.id(), name, () -> {
                if (manager.hasPermission(device)) {
                    choose(printer.id(), name, 0);
                    return;
                }
                String action = c.getPackageName() + ".USB." + UUID.randomUUID();
                BroadcastReceiver receiver = new BroadcastReceiver() {
                    @Override public void onReceive(Context context, Intent intent) {
                        if (token != generation) return;
                        if (manager.hasPermission(device)) choose(printer.id(), name, 0);
                        else status.setText(R.string.printer_cancel);
                    }
                };
                ContextCompat.registerReceiver(c, receiver, new IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED);
                cleanup.add(() -> c.unregisterReceiver(receiver));
                manager.requestPermission(device, PendingIntent.getBroadcast(c, 0, new Intent(action).setPackage(c.getPackageName()),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_ONE_SHOT));
            });
        }
        status.setText(shown.isEmpty() ? R.string.printer_none : R.string.printer_choose);
    }

    private void network(int token) {
        NsdManager nsd = requireContext().getSystemService(NsdManager.class);
        class Discovery implements NsdManager.DiscoveryListener, NsdManager.ResolveListener {
            final Queue<NsdServiceInfo> queue = new ArrayDeque<>();
            boolean busy;
            public void onDiscoveryStarted(String type) {}
            public void onDiscoveryStopped(String type) {}
            public void onStopDiscoveryFailed(String type, int code) {}
            public void onStartDiscoveryFailed(String type, int code) {
                main.post(() -> { if (generation == token) status.setText(R.string.printer_none); });
            }
            public void onServiceLost(NsdServiceInfo service) {}
            public void onServiceFound(NsdServiceInfo service) {
                main.post(() -> {
                    if (generation != token) return;
                    queue.add(service);
                    if (!busy) next();
                });
            }
            void next() {
                if (generation != token) return;
                busy = !queue.isEmpty();
                if (busy) {
                    try { nsd.resolveService(queue.remove(), this); }
                    catch (RuntimeException e) { main.post(this::next); }
                }
            }
            public void onResolveFailed(NsdServiceInfo info, int code) { main.post(this::next); }
            public void onServiceResolved(NsdServiceInfo info) {
                main.post(() -> {
                    if (generation != token) return;
                    if (info.getHost() != null) {
                        String ip = info.getHost().getHostAddress();
                        String title = info.getServiceName() + "\n" + ip + ":" + info.getPort();
                        row(title, title, () -> choose(ip, title, info.getPort()));
                        status.setText(R.string.printer_choose);
                    }
                    next();
                });
            }
        }
        Discovery listener = new Discovery();
        nsd.discoverServices("_pdl-datastream._tcp.", NsdManager.PROTOCOL_DNS_SD, listener);
        cleanup.add(() -> nsd.stopServiceDiscovery(listener));
    }
}
