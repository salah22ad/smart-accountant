package com.hpp.accountantpro.utils;

import android.Manifest;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Color;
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
import android.graphics.Canvas;
import android.text.Layout;
import android.text.StaticLayout;
import android.text.TextPaint;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import android.os.Looper;
import androidx.annotation.Nullable;
import com.hpp.accountantpro.data.AppDatabase;
import com.hpp.accountantpro.data.entities.Box;
import com.hpp.accountantpro.data.entities.Partner;
import com.hpp.accountantpro.data.entities.Voucher;
import com.hpp.accountantpro.data.enums.InvoiceType;
import java.util.HashMap;
import java.util.Map;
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
        if (header == null) return;
        if (Looper.myLooper() == Looper.getMainLooper()) {
            new Thread(() -> {
                String partnerName = null;
                List<Voucher> vouchers = null;
                Map<String, String> boxNames = new HashMap<>();
                try {
                    AppDatabase db = AppDatabase.getDatabase(context);
                    if (header.partnerId != null && !header.partnerId.trim().isEmpty()) {
                        Partner partner = db.partnerDao().getPartnerByIdSync(header.partnerId);
                        if (partner != null) partnerName = partner.name;
                    }
                    vouchers = db.voucherDao().getVouchersByInvoiceIdSync(header.id);
                    List<Box> boxes = db.boxDao().getAllBoxesSync();
                    if (boxes != null) {
                        for (Box b : boxes) {
                            if (b != null && b.id != null) boxNames.put(b.id, b.name != null ? b.name : "");
                        }
                    }
                } catch (Exception ignored) {}
                printInvoiceReceipt(header, details, user, partnerName, vouchers, boxNames, callback);
            }).start();
            return;
        }
        String partnerName = null;
        List<Voucher> vouchers = null;
        Map<String, String> boxNames = new HashMap<>();
        try {
            AppDatabase db = AppDatabase.getDatabase(context);
            if (header.partnerId != null && !header.partnerId.trim().isEmpty()) {
                Partner partner = db.partnerDao().getPartnerByIdSync(header.partnerId);
                if (partner != null) partnerName = partner.name;
            }
            vouchers = db.voucherDao().getVouchersByInvoiceIdSync(header.id);
            List<Box> boxes = db.boxDao().getAllBoxesSync();
            if (boxes != null) {
                for (Box b : boxes) {
                    if (b != null && b.id != null) boxNames.put(b.id, b.name != null ? b.name : "");
                }
            }
        } catch (Exception ignored) {}
        printInvoiceReceipt(header, details, user, partnerName, vouchers, boxNames, callback);
    }

    public void printInvoiceReceipt(InvoiceHeader header,
                                    List<InvoiceDetailItem> details,
                                    User user,
                                    @Nullable String partnerName,
                                    @Nullable List<Voucher> vouchers,
                                    @Nullable Map<String, String> boxNames,
                                    PrintCallback callback) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            new Thread(() -> printInvoiceReceipt(header, details, user, partnerName, vouchers, boxNames, callback)).start();
            return;
        }
        int paperSize = prefs.getInt(PrefsManager.KEY_PAPER_SIZE, 0);
        int widthChars = (paperSize == 1) ? 32 : 48;
        int printerType = prefs.getInt(PrefsManager.KEY_PRINTER_TYPE, 0);

        byte[] payload = buildEscPosInvoiceBytes(header, details, user, partnerName, vouchers, boxNames, widthChars);

        if (printerType == 1) {
            String ip = prefs.getString(PrefsManager.KEY_PRINTER_WIFI_IP,
                    prefs.getString(PrefsManager.KEY_LOCAL_SERVER_IP, "")).trim();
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
        if (Looper.myLooper() == Looper.getMainLooper()) {
            new Thread(() -> printPlainText(title, body, callback)).start();
            return;
        }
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
            sb.append(div).append("\n");
            writeReceipt(out, sb, widthChars);
            out.write(new byte[]{0x1D, 0x56, 0x42, 0x00});
        } catch (IOException ignored) {}

        byte[] payload = out.toByteArray();
        if (printerType == 1) {
            String ip = prefs.getString(PrefsManager.KEY_PRINTER_WIFI_IP,
                    prefs.getString(PrefsManager.KEY_LOCAL_SERVER_IP, "")).trim();
            if (ip.isEmpty()) {
                if (callback != null) callback.onError(context.getString(R.string.err_printer_connection_failed, "IP"));
                return;
            }
            sendTcpAsync(ip, 9100, payload, callback);
        } else {
            sendBluetoothAsync(payload, callback);
        }
    }

    private byte[] buildEscPosInvoiceBytes(InvoiceHeader header,
                                           List<InvoiceDetailItem> details,
                                           User user,
                                           @Nullable String partnerName,
                                           @Nullable List<Voucher> vouchers,
                                           @Nullable Map<String, String> boxNames,
                                           int cols) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            out.write(new byte[]{0x1B, 0x40});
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

            if (header != null) {
                String invType = header.type != null ? header.type : InvoiceType.SALES.name();
                boolean isPurchaseLike = InvoiceType.PURCHASE.name().equals(invType)
                        || InvoiceType.PURCHASE_RETURN.name().equals(invType);
                if (InvoiceType.PURCHASE.name().equals(invType)) {
                    sb.append(context.getString(R.string.pdf_purchase_invoice)).append("\n");
                } else if (InvoiceType.SALES_RETURN.name().equals(invType)) {
                    sb.append(context.getString(R.string.pdf_sales_return_invoice)).append("\n");
                } else if (InvoiceType.PURCHASE_RETURN.name().equals(invType)) {
                    sb.append(context.getString(R.string.pdf_purchase_return_invoice)).append("\n");
                } else {
                    sb.append(context.getString(R.string.pdf_sales_tax_invoice)).append("\n");
                }
                String invNum = header.invoiceNumber != null ? header.invoiceNumber : "-";
                long dt = header.date != null ? header.date : System.currentTimeMillis();
                String dateStr = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(dt));
                sb.append(context.getString(R.string.label_invoice_number_colon)).append(" ").append(invNum).append("\n");
                sb.append(context.getString(R.string.label_date_colon)).append(" ").append(dateStr).append("\n");
                String displayPartner = (partnerName != null && !partnerName.trim().isEmpty())
                        ? partnerName.trim()
                        : ((header.partnerId != null && !header.partnerId.trim().isEmpty())
                        ? context.getString(isPurchaseLike ? R.string.registered_supplier : R.string.registered_customer)
                        : context.getString(isPurchaseLike ? R.string.cash_supplier : R.string.cash_customer));
                sb.append(context.getString(isPurchaseLike ? R.string.label_supplier_colon : R.string.label_customer_colon))
                        .append(" ").append(displayPartner).append("\n");
            }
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
                            UIHelper.formatSmartAmount(item.price),
                            UIHelper.formatSmartAmount(item.total));
                    sb.append(name).append("\n");
                    sb.append(line2).append("\n");
                }
            }

            InvoicePaymentDisplayHelper.Summary paySummary =
                    (header != null) ? InvoicePaymentDisplayHelper.summarize(context, header, vouchers) : null;
            String payBaseCur = (paySummary != null) ? paySummary.baseSymbol : InvoicePaymentDisplayHelper.resolveBaseSymbol(context);

            sb.append(div).append("\n");
            if (header != null && paySummary != null) {
                sb.append(context.getString(R.string.label_total_colon)).append(" ")
                        .append(UIHelper.formatSmartAmount(header.totalAmount)).append("\n");
                if (header.discountAmount > 0.001) {
                    sb.append(context.getString(R.string.label_discount_colon)).append(" ")
                            .append(UIHelper.formatSmartAmount(header.discountAmount)).append("\n");
                }
                if (header.taxAmount > 0.001) {
                    sb.append(context.getString(R.string.label_tax_colon)).append(" ")
                            .append(UIHelper.formatSmartAmount(header.taxAmount)).append("\n");
                }
                sb.append(context.getString(R.string.label_net_colon)).append(" ")
                        .append(UIHelper.formatSmartAmount(header.netAmount)).append(" ").append(payBaseCur).append("\n");
                if (paySummary.showExtendedSummary) {
                    sb.append(context.getString(R.string.label_total_tendered_colon)).append(" ")
                            .append(UIHelper.formatSmartAmount(paySummary.totalTendered)).append(" ").append(payBaseCur).append("\n");
                }
                sb.append(context.getString(R.string.label_paid_colon)).append(" ")
                        .append(UIHelper.formatSmartAmount(header.paidAmount)).append(" ").append(payBaseCur).append("\n");
                if (paySummary.totalChangeReturned > 0.009) {
                    sb.append(context.getString(R.string.label_change_returned_colon)).append(" ")
                            .append(UIHelper.formatSmartAmount(paySummary.totalChangeReturned)).append(" ").append(payBaseCur).append("\n");
                }
                if (paySummary.creditedToAccount > 0.009) {
                    int credRes = paySummary.isPurchase
                            ? R.string.label_credited_to_supplier_colon
                            : R.string.label_credited_to_account_colon;
                    sb.append(context.getString(credRes)).append(" ")
                            .append(UIHelper.formatSmartAmount(paySummary.creditedToAccount)).append(" ").append(payBaseCur).append("\n");
                }
                if (header.remainingAmount > 0.009) {
                    sb.append(context.getString(R.string.label_remaining_colon)).append(" ")
                            .append(UIHelper.formatSmartAmount(header.remainingAmount)).append(" ").append(payBaseCur).append("\n");
                }
            }

            if (vouchers != null && !vouchers.isEmpty()) {
                sb.append(div).append("\n");
                sb.append(context.getString(R.string.label_payments_breakdown)).append("\n");
                for (Voucher v : vouchers) {
                    if (v == null) continue;
                    String vNum = v.voucherNumber != null ? v.voucherNumber : "-";
                    String bName = (boxNames != null && v.boxId != null && boxNames.containsKey(v.boxId))
                            ? boxNames.get(v.boxId) : "-";
                    boolean isChange = InvoicePaymentDisplayHelper.isChangeVoucher(context, header, v);
                    String typeTag = isChange
                            ? context.getString(R.string.label_change_returned_short)
                            : context.getString("PAYMENT".equalsIgnoreCase(v.type) ? R.string.label_voucher_payment_short : R.string.label_voucher_receipt_short);
                    sb.append(vNum).append(" | ").append(bName).append(" (").append(typeTag).append(")\n");
                    if (InvoicePaymentDisplayHelper.isForeignVoucher(v)) {
                        sb.append("  ").append(InvoicePaymentDisplayHelper.formatForeignConversionNote(context, v, payBaseCur)).append("\n");
                    } else {
                        sb.append("  ").append(InvoicePaymentDisplayHelper.formatVoucherAmount(context, v, isChange, payBaseCur)).append("\n");
                    }
                }
            }

            sb.append(div).append("\n");
            writeReceipt(out, sb, cols);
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
            // P1-10: اختيار الطابعة المقترنة المحفوظة أولاً بدل أول جهاز
            String savedMac = prefs.getString(PrefsManager.KEY_PRINTER_MAC, "");
            BluetoothDevice target = null;
            if (savedMac != null && !savedMac.trim().isEmpty()) {
                for (BluetoothDevice d : bonded) {
                    if (savedMac.equalsIgnoreCase(d.getAddress())) { target = d; break; }
                }
            }
            if (target == null) target = bonded.iterator().next();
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

    /**
     * طباعة قائمة ملصقات باركود كصور نقطية عالية الوضوح عبر أمر ESC/POS (GS v 0)
     * لضمان طباعة اسم الشركة العربي ورمز الريال ﷼ والباركود بوضوح تام على الطابعات الحرارية.
     */
    public void printBitmapLabels(List<Bitmap> labelBitmaps, PrintCallback callback) {
        if (labelBitmaps == null || labelBitmaps.isEmpty()) {
            if (callback != null) callback.onError(context.getString(R.string.err_barcode_queue_empty));
            return;
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            out.write(new byte[]{0x1B, 0x40}); // ESC @
            out.write(new byte[]{0x1B, 0x61, 0x01}); // Center
            for (Bitmap bmp : labelBitmaps) {
                if (bmp == null) continue;
                out.write(encodeBitmapEscPosRaster(bmp));
                out.write(new byte[]{0x1B, 0x64, 0x03}); // Feed 3 lines between labels
            }
            out.write(new byte[]{0x1D, 0x56, 0x42, 0x00}); // Partial cut
        } catch (IOException ignored) {}

        byte[] payload = out.toByteArray();
        int printerType = prefs.getInt(PrefsManager.KEY_PRINTER_TYPE, 0);
        if (printerType == 1) {
            String ip = prefs.getString(PrefsManager.KEY_PRINTER_WIFI_IP,
                    prefs.getString(PrefsManager.KEY_LOCAL_SERVER_IP, "")).trim();
            if (ip.isEmpty()) {
                if (callback != null) callback.onError(context.getString(R.string.err_printer_connection_failed, "IP"));
                return;
            }
            sendTcpAsync(ip, 9100, payload, callback);
        } else {
            sendBluetoothAsync(payload, callback);
        }
    }

    private void writeReceipt(ByteArrayOutputStream out, StringBuilder text, int columns) throws IOException {
        String footer = prefs.getString(PrefsManager.KEY_INVOICE_FOOTER_MSG, "").trim();
        text.append(footer.isEmpty() ? context.getString(R.string.pdf2_footer_exported) : footer);
        writeRaster(out, text, columns == 32 ? 384 : 576);
        out.write(new byte[]{0x1B, 0x64, 0x03});
    }

    // Shape complete paragraphs once, then stream bounded GS v 0 strips without splitting glyphs.
    static void writeRaster(ByteArrayOutputStream out, CharSequence text, int width) throws IOException {
        TextPaint paint = new TextPaint(TextPaint.ANTI_ALIAS_FLAG);
        paint.setTextSize(23);
        paint.setColor(Color.BLACK);
        StaticLayout layout = StaticLayout.Builder.obtain(text, 0, text.length(), paint, width - 16)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setBreakStrategy(Layout.BREAK_STRATEGY_SIMPLE)
                .setIncludePad(true).build();
        for (int y = 0; y < layout.getHeight(); y += 128) {
            Bitmap strip = Bitmap.createBitmap(width, Math.min(128, layout.getHeight() - y), Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(strip);
            canvas.drawColor(Color.WHITE);
            canvas.translate(8, -y);
            layout.draw(canvas);
            out.write(encodeBitmapEscPosRaster(strip));
            strip.recycle();
        }
    }

    private static byte[] encodeBitmapEscPosRaster(Bitmap src) {
        int width = src.getWidth();
        int height = src.getHeight();
        int widthBytes = (width + 7) / 8;
        ByteArrayOutputStream baos = new ByteArrayOutputStream(8 + widthBytes * height);
        // GS v 0 m xL xH yL yH
        baos.write(0x1D);
        baos.write(0x76);
        baos.write(0x30);
        baos.write(0x00);
        baos.write(widthBytes & 0xFF);
        baos.write((widthBytes >> 8) & 0xFF);
        baos.write(height & 0xFF);
        baos.write((height >> 8) & 0xFF);

        int[] rowPixels = new int[width];
        for (int y = 0; y < height; y++) {
            src.getPixels(rowPixels, 0, width, 0, y, width, 1);
            for (int xb = 0; xb < widthBytes; xb++) {
                int b = 0;
                for (int bit = 0; bit < 8; bit++) {
                    int x = xb * 8 + bit;
                    if (x < width) {
                        int c = rowPixels[x];
                        int lum = (Color.red(c) * 30 + Color.green(c) * 59 + Color.blue(c) * 11) / 100;
                        if (lum < 160) {
                            b |= (1 << (7 - bit));
                        }
                    }
                }
                baos.write(b);
            }
        }
        return baos.toByteArray();
    }

    private String formatQty(double q) {
        return (q % 1 == 0) ? String.format(Locale.US, "%d", (int) q) : String.format(Locale.US, "%.2f", q);
    }

    private String repeatChar(char c, int count) {
        StringBuilder sb = new StringBuilder(count);
        for (int i = 0; i < count; i++) sb.append(c);
        return sb.toString();
    }

    public void printVoucherReceipt(Voucher v,
                                    @Nullable String partnerName,
                                    @Nullable String accountName,
                                    @Nullable String boxName,
                                    @Nullable User user,
                                    PrintCallback callback) {
        if (v == null) return;
        boolean isReceipt = "RECEIPT".equalsIgnoreCase(v.type);
        String title = context.getString(isReceipt ? R.string.voucher_btn_post_receipt : R.string.voucher_btn_post_payment);
        String vNum = v.voucherNumber != null ? v.voucherNumber : "-";
        long dt = v.date != null ? v.date : System.currentTimeMillis();
        String dateStr = new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date(dt));
        String counterpart = (partnerName != null && !partnerName.trim().isEmpty())
                ? partnerName.trim()
                : ((accountName != null && !accountName.trim().isEmpty()) ? accountName.trim() : "-");
        String sym = (v.currencySymbol != null && !v.currencySymbol.trim().isEmpty()) ? (" " + v.currencySymbol.trim()) : "";
        double shownAmt = v.currencyAmount > 0.0 ? v.currencyAmount : v.amount;

        StringBuilder sb = new StringBuilder();
        sb.append(context.getString(R.string.label_voucher_number_colon)).append(" ").append(vNum).append("\n");
        sb.append(context.getString(R.string.label_date_colon)).append(" ").append(dateStr).append("\n");
        sb.append(context.getString(R.string.label_counterpart_colon)).append(" ").append(counterpart).append("\n");
        sb.append(context.getString(R.string.label_box_bank_colon)).append(" ").append(boxName != null ? boxName : "-").append("\n");
        sb.append(context.getString(R.string.label_amount_colon)).append(" ").append(UIHelper.formatSmartAmount(shownAmt)).append(sym).append("\n");
        if (v.exchangeRate > 0.0 && Math.abs(v.exchangeRate - 1.0) > 0.0001) {
            sb.append(context.getString(R.string.label_exchange_rate_colon)).append(" ").append(UIHelper.formatSmartAmount(v.exchangeRate)).append("\n");
            sb.append(context.getString(R.string.label_equivalent_colon)).append(" ").append(UIHelper.formatSmartAmount(v.amount)).append("\n");
        }
        if (v.description != null && !v.description.trim().isEmpty()) {
            sb.append(context.getString(R.string.label_description_colon)).append(" ").append(v.description.trim()).append("\n");
        }
        if (user != null && user.fullName != null) {
            sb.append(context.getString(R.string.label_user_colon)).append(" ").append(user.fullName).append("\n");
        }
        sb.append(Tafqeet.toWords(context, Math.abs(v.amount))).append("\n");
        printPlainText(title, sb.toString(), callback);
    }
}
