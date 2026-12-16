package com.hpp.accountantpro.utils;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;

import androidx.core.content.ContextCompat;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.entities.User;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * مدير الطباعة الحرارية (ESC/POS) لقياس 80mm و 58mm عبر البلوتوث أو WiFi.
 */
public class ThermalPrinterManager {

    private static final UUID SPP_UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");

    private final Context context;
    private final PrefsManager prefs;

    public interface PrintCallback {
        void onSuccess(String message);
        void onError(String error);
    }

    public ThermalPrinterManager(Context context) {
        this.context = context.getApplicationContext();
        this.prefs = PrefsManager.getInstance(context);
    }

    public boolean isThermalConfigured() {
        int paperSize = prefs.getInt(PrefsManager.KEY_PAPER_SIZE, 0); // 0=80mm, 1=58mm, 2=A4
        return paperSize == 0 || paperSize == 1;
    }

    public void printInvoiceReceipt(InvoiceHeader header, List<InvoiceDetailItem> details, User user, PrintCallback callback) {
        int paperSize = prefs.getInt(PrefsManager.KEY_PAPER_SIZE, 0);
        int widthChars = (paperSize == 1) ? 32 : 48; // 58mm -> 32 chars, 80mm -> 48 chars
        int printerType = prefs.getInt(PrefsManager.KEY_PRINTER_TYPE, 0); // 0=Bluetooth, 1=WiFi, 2=USB

        byte[] payload = buildEscPosInvoiceBytes(header, details, user, widthChars);

        if (printerType == 1) {
            String ip = prefs.getString(PrefsManager.KEY_LOCAL_SERVER_IP, "").trim();
            if (ip.isEmpty()) {
                if (callback != null) callback.onError(context.getString(R.string.err_printer_connection_failed, "IP"));
                return;
            }
            sendTcpAsync(ip, 9100, payload, callback);
        } else {
            sendBluetoothAsync(payload, callback);
        }
    }

    public void printPlainText(String title, String body, PrintCallback callback) {
        int paperSize = prefs.getInt(PrefsManager.KEY_PAPER_SIZE, 0);
        int widthChars = (paperSize == 1) ? 32 : 48;
        int printerType = prefs.getInt(PrefsManager.KEY_PRINTER_TYPE, 0);

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            out.write(new byte[]{0x1B, 0x40});
            out.write(new byte[]{0x1B, 0x61, 0x01});
            String shopName = prefs.getString(PrefsManager.KEY_SHOP_NAME_AR, context.getString(R.string.app_name));
            String div = repeatChar('-', widthChars);
            StringBuilder sb = new StringBuilder();
            sb.append(shopName).append("\n");
            if (title != null && !title.trim().isEmpty()) {
                sb.append(title.trim()).append("\n");
            }
            sb.append(div).append("\n");
            if (body != null) {
                sb.append(body).append("\n");
            }
            sb.append(div).append("\n\n\n");
            out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            out.write(new byte[]{0x1D, 0x56, 0x42, 0x00});
        } catch (IOException ignored) {}

        byte[] payload = out.toByteArray();
        if (printerType == 1) {
            String ip = prefs.getString(PrefsManager.KEY_LOCAL_SERVER_IP, "").trim();
            if (ip.isEmpty()) {
                if (callback != null) callback.onError(context.getString(R.string.err_printer_connection_failed, "IP"));
                return;
            }
            sendTcpAsync(ip, 9100, payload, callback);
        } else {
            sendBluetoothAsync(payload, callback);
        }
    }

    private byte[] buildEscPosInvoiceBytes(InvoiceHeader header, List<InvoiceDetailItem> details, User user, int cols) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            // ESC @ (Initialize printer)
            out.write(new byte[]{0x1B, 0x40});
            // Center align
            out.write(new byte[]{0x1B, 0x61, 0x01});

            String shopName = prefs.getString(PrefsManager.KEY_SHOP_NAME_AR, context.getString(R.string.app_name));
            String address = prefs.getString(PrefsManager.KEY_ADDRESS, "");
            String phone = prefs.getString(PrefsManager.KEY_PHONE, "");
            String taxNo = prefs.getString(PrefsManager.KEY_TAX_NUMBER, "");

            StringBuilder sb = new StringBuilder();
            String div = repeatChar('-', cols);
            sb.append(shopName).append("\n");
            if (!address.isEmpty()) sb.append(address).append("\n");
            if (!phone.isEmpty()) sb.append(phone).append("\n");
            if (!taxNo.isEmpty()) sb.append(context.getString(R.string.tax_number)).append(": ").append(taxNo).append("\n");
            sb.append(div).append("\n");

            String invNum = header != null && header.invoiceNumber != null ? header.invoiceNumber : "-";
            long dt = header != null && header.date != null ? header.date : System.currentTimeMillis();
            String dateStr = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(dt));
            sb.append(context.getString(R.string.label_invoice_number_colon)).append(" ").append(invNum).append("\n");
            sb.append(context.getString(R.string.label_date_colon)).append(" ").append(dateStr).append("\n");
            if (user != null && user.fullName != null) {
                sb.append(context.getString(R.string.label_user_colon)).append(" ").append(user.fullName).append("\n");
            }
            sb.append(div).append("\n");

            if (details != null) {
                for (InvoiceDetailItem item : details) {
                    String name = item.productName != null ? item.productName : "-";
                    String uSuffix = (item.unitName != null && !item.unitName.trim().isEmpty())
                            ? (" " + item.unitName.trim()) : "";
                    String line2 = String.format(Locale.US, "%s%s x %s = %s",
                            formatQty(item.quantity),
                            uSuffix,
                            String.format(Locale.US, "%.2f", item.price),
                            String.format(Locale.US, "%.2f", item.total));
                    sb.append(name).append("\n");
                    sb.append(line2).append("\n");
                }
            }

            sb.append(div).append("\n");
            if (header != null) {
                sb.append(context.getString(R.string.label_total_colon)).append(" ")
                        .append(String.format(Locale.US, "%.2f", header.totalAmount)).append("\n");
                if (header.discountAmount > 0) {
                    sb.append(context.getString(R.string.label_discount_colon)).append(" ")
                            .append(String.format(Locale.US, "%.2f", header.discountAmount)).append("\n");
                }
                sb.append(context.getString(R.string.label_net_colon)).append(" ")
                        .append(String.format(Locale.US, "%.2f", header.netAmount)).append("\n");
            }

            String footerMsg = prefs.getString(PrefsManager.KEY_INVOICE_FOOTER_MSG, "").trim();
            if (!footerMsg.isEmpty()) {
                sb.append(div).append("\n");
                sb.append(footerMsg).append("\n");
            }
            sb.append("\n\n");

            out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            // Feed & partial cut
            out.write(new byte[]{0x1D, 0x56, 0x42, 0x00});
        } catch (IOException ignored) {}
        return out.toByteArray();
    }

    private void sendBluetoothAsync(byte[] data, PrintCallback callback) {
        new Thread(() -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) {
                    if (callback != null) callback.onError(context.getString(R.string.err_no_bluetooth_permission));
                    return;
                }
            }
            BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
            if (adapter == null || !adapter.isEnabled()) {
                if (callback != null) callback.onError(context.getString(R.string.err_no_paired_bluetooth_printer));
                return;
            }
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded == null || bonded.isEmpty()) {
                if (callback != null) callback.onError(context.getString(R.string.err_no_paired_bluetooth_printer));
                return;
            }
            BluetoothDevice target = bonded.iterator().next();
            BluetoothSocket socket = null;
            try {
                socket = target.createRfcommSocketToServiceRecord(SPP_UUID);
                socket.connect();
                OutputStream os = socket.getOutputStream();
                os.write(data);
                os.flush();
                if (callback != null) callback.onSuccess(context.getString(R.string.msg_print_sent));
            } catch (Exception e) {
                if (callback != null) callback.onError(context.getString(R.string.err_printer_connection_failed, e.getMessage()));
            } finally {
                if (socket != null) {
                    try { socket.close(); } catch (IOException ignored) {}
                }
            }
        }).start();
    }

    private void sendTcpAsync(String host, int port, byte[] data, PrintCallback callback) {
        new Thread(() -> {
            try (Socket socket = new Socket()) {
                socket.connect(new InetSocketAddress(host, port), 4000);
                OutputStream os = socket.getOutputStream();
                os.write(data);
                os.flush();
                if (callback != null) callback.onSuccess(context.getString(R.string.msg_print_sent));
            } catch (Exception e) {
                if (callback != null) callback.onError(context.getString(R.string.err_printer_connection_failed, e.getMessage()));
            }
        }).start();
    }

    private String formatQty(double q) {
        return (q % 1 == 0) ? String.format(Locale.US, "%d", (int) q) : String.format(Locale.US, "%.2f", q);
    }

    private String repeatChar(char c, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) sb.append(c);
        return sb.toString();
    }
}
