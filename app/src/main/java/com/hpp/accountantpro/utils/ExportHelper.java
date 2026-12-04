package com.hpp.accountantpro.utils;

import android.content.Context;
import android.os.Environment;
import android.widget.Toast;
import com.hpp.accountantpro.data.entities.InvoiceHeader;
import com.hpp.accountantpro.data.relations.InvoiceDetailItem;

import java.io.File;
import java.io.FileWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ExportHelper {

    public static File exportInvoicesToCSV(Context context, List<InvoiceHeader> invoices, String fileName) {
        try {
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "AccountantPro/Exports");
            if (!dir.exists()) dir.mkdirs();

            String fullName = fileName + "_" + System.currentTimeMillis() + ".csv";
            File file = new File(dir, fullName);

            FileWriter writer = new FileWriter(file);

            // إضافة BOM ليدعم اللغة العربية في Excel
            writer.write("\ufeff");

            // العناوين
            writer.append("رقم الفاتورة,التاريخ,المورد,القيمة,المدفوع,المتبقي\n");

            SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);

            for (InvoiceHeader inv : invoices) {
                writer.append(inv.invoiceNumber).append(",");
                writer.append(sdf.format(new Date(inv.date))).append(",");
                writer.append(inv.partnerId != null ? "مورد مسجل" : "نقدي").append(","); // يحتاج جلب الاسم
                writer.append(String.valueOf(inv.netAmount)).append(",");
                writer.append(String.valueOf(inv.paidAmount)).append(",");
                writer.append(String.valueOf(inv.netAmount - inv.paidAmount)).append("\n");
            }

            writer.flush();
            writer.close();

            Toast.makeText(context, "تم الحفظ في المستندات: " + fullName, Toast.LENGTH_LONG).show();
            return file;

        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(context, "فشل التصدير: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            return null;
        }
    }
    public static void exportInvoiceToExcel(Context context, InvoiceHeader header, List<InvoiceDetailItem> details) {
        // لتصدير CSV بسيط يعمل في Excel
        try {
            File dir = new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "AccountantPro");
            if (!dir.exists()) dir.mkdirs();

            File file = new File(dir, "Invoice_" + header.invoiceNumber + ".csv");
            FileWriter writer = new FileWriter(file);

            // كتابة الرأس
            writer.append("رقم الفاتورة,التاريخ,الإجمالي\n");
            writer.append(header.invoiceNumber).append(",")
                    .append(new java.util.Date(header.date).toString()).append(",")
                    .append(String.valueOf(header.netAmount)).append("\n\n");

            // كتابة التفاصيل
            writer.append("الصنف,الكمية,السعر,الإجمالي\n");
            for (InvoiceDetailItem item : details) {
                writer.append(item.productName).append(",")
                        .append(String.valueOf(item.quantity)).append(",")
                        .append(String.valueOf(item.price)).append(",")
                        .append(String.valueOf(item.total)).append("\n");
            }

            writer.flush();
            writer.close();
            Toast.makeText(context, "تم التصدير إلى: " + file.getAbsolutePath(), Toast.LENGTH_LONG).show();

        } catch (Exception e) {
            e.printStackTrace();
            Toast.makeText(context, "خطأ في التصدير: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }
}