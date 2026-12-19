package com.hpp.accountantpro.utils;

import com.hpp.accountantpro.R;
import android.content.Context;
import android.os.Environment;
import android.widget.Toast;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.models.TransactionRow;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ExportHelper {

    private static void showToastOnMain(Context context, String msg, int duration) {
        new android.os.Handler(android.os.Looper.getMainLooper()).post(() ->
                Toast.makeText(context.getApplicationContext(), msg, duration).show());
    }

    private static File resolveExportDir(Context context) {
        File baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
        if (baseDir == null) baseDir = context.getCacheDir();
        File dir = new File(baseDir, "Exports");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public static File exportInvoicesToCSV(Context context, List<InvoiceHeader> invoices, String fileName) {
        try {
            File dir = resolveExportDir(context);

            String fullName = fileName + "_" + System.currentTimeMillis() + ".csv";
            File file = new File(dir, fullName);

            FileWriter writer = new FileWriter(file);

            // إضافة BOM ليدعم اللغة العربية في Excel
            writer.write("\ufeff");

            // العناوين
            writer.append(context.getString(R.string.csv_header_purchases_report)).append("\n");

            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

            for (InvoiceHeader inv : invoices) {
                writer.append(inv.invoiceNumber).append(",");
                writer.append(sdf.format(new Date(inv.date))).append(",");
                writer.append(inv.partnerId != null ? context.getString(R.string.registered_supplier) : context.getString(R.string.cash_short)).append(","); // يحتاج جلب الاسم
                writer.append(String.valueOf(inv.netAmount)).append(",");
                writer.append(String.valueOf(inv.paidAmount)).append(",");
                writer.append(String.valueOf(inv.netAmount - inv.paidAmount)).append("\n");
            }

            writer.flush();
            writer.close();

            showToastOnMain(context, context.getString(R.string.msg_saved_in_documents, fullName), Toast.LENGTH_LONG);
            return file;

        } catch (Exception e) {
            e.printStackTrace();
            showToastOnMain(context, context.getString(R.string.err_export_failed, e.getMessage()), Toast.LENGTH_SHORT);
            return null;
        }
    }
    public static void exportInvoiceToExcel(Context context, InvoiceHeader header, List<InvoiceDetailItem> details) {
        // لتصدير CSV بسيط يعمل في Excel
        try {
            File dir = resolveExportDir(context);

            File file = new File(dir, "Invoice_" + header.invoiceNumber + ".csv");
            FileWriter writer = new FileWriter(file);
            writer.write("\ufeff");

            // كتابة الرأس
            writer.append(context.getString(R.string.csv_header_invoice_summary)).append("\n");
            writer.append(header.invoiceNumber).append(",")
                    .append(new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.US)
                            .format(new java.util.Date(header.date))).append(",") // P1-10
                    .append(String.valueOf(header.netAmount)).append("\n\n");

            // كتابة التفاصيل
            writer.append(context.getString(R.string.csv_header_invoice_items)).append("\n");
            for (InvoiceDetailItem item : details) {
                writer.append(csvEscape(item.productName)).append(",")
                        .append(csvEscape(String.valueOf(item.quantity))).append(",")
                        .append(csvEscape(String.valueOf(item.price))).append(",")
                        .append(csvEscape(String.valueOf(item.total))).append("\n"); // P1-10
            }

            writer.flush();
            writer.close();
            showToastOnMain(context, context.getString(R.string.msg_exported_to, file.getAbsolutePath()), Toast.LENGTH_LONG);

        } catch (Exception e) {
            e.printStackTrace();
            showToastOnMain(context, context.getString(R.string.err_export_error, e.getMessage()), Toast.LENGTH_SHORT);
        }
    }

    public static File exportStatementToCSV(Context context, String accountName, List<TransactionRow> rows) {
        try {
            File baseDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS);
            if (baseDir == null) baseDir = context.getCacheDir();
            File dir = new File(baseDir, "Exports");
            if (!dir.exists()) dir.mkdirs();

            String safeName = (accountName != null ? accountName.replaceAll("[^A-Za-z0-9\\u0600-\\u06FF_-]", "_") : "Statement");
            File file = new File(dir, "Statement_" + safeName + "_" + System.currentTimeMillis() + ".csv");

            FileWriter writer = new FileWriter(file);
            writer.write("\ufeff");
            writer.append(context.getString(R.string.csv_header_statement)).append("\n");

            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
            for (TransactionRow r : rows) {
                String desc = r.description != null ? r.description.replace(",", " ") : "";
                writer.append(r.date > 0 ? sdf.format(new Date(r.date)) : "-").append(",");
                writer.append(r.refNumber != null ? r.refNumber : "-").append(",");
                writer.append(desc).append(",");
                writer.append(String.format(Locale.US, "%.2f", r.debit)).append(",");
                writer.append(String.format(Locale.US, "%.2f", r.credit)).append(",");
                writer.append(String.format(Locale.US, "%.2f", r.balance)).append("\n");
            }

            writer.flush();
            writer.close();
            showToastOnMain(context, context.getString(R.string.msg_statement_exported, file.getName()), Toast.LENGTH_LONG);
            return file;
        } catch (Exception e) {
            e.printStackTrace();
            showToastOnMain(context, context.getString(R.string.err_export_failed, e.getMessage()), Toast.LENGTH_SHORT);
            return null;
        }
    }


    // P1-10: تهريب قيم CSV بعلامات اقتباس مزدوجة
    private static String csvEscape(String v) {
        if (v == null) return "";
        if (v.contains(",") || v.contains("\"") || v.contains("\n")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }}
