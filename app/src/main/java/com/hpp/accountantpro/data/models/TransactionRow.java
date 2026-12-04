package com.hpp.accountantpro.data.models;

public class TransactionRow implements Comparable<TransactionRow> {
    public String id;          // UUID للفاتورة أو السند
    public long date;          // للتاريخ والترتيب
    public String type;        // "فاتورة مبيعات"، "سند قبض"
    public String refNumber;   // رقم المرجع
    public String description; // البيان
    public double debit;       // مدين (عليه)
    public double credit;      // دائن (له)
    public double balance;     // الرصيد بعد الحركة (يحسب وقت العرض)

    @Override
    public int compareTo(TransactionRow o) {
        return Long.compare(this.date, o.date);
    }
}