package com.hpp.accountantpro.utils;

import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.Locale;

/**
 * أدوات مساعدة صافية لحساب أعمار الذمم (0–30 / 31–60 / +60 يوماً)،
 * تطبيع أرقام الهواتف، وبناء رسالة ورابط التذكير الاحترافي عبر واتساب.
 */
public final class DebtCollectionHelper {

    public static final int BUCKET_ALL = -1;
    public static final int BUCKET_0_30 = 0;
    public static final int BUCKET_31_60 = 1;
    public static final int BUCKET_61_PLUS = 2;

    public static final long MILLIS_PER_DAY = 24L * 60L * 60L * 1000L;

    private DebtCollectionHelper() {}

    public static int daysSinceActivity(long lastActivityMillis, long nowMillis) {
        if (lastActivityMillis <= 0L || nowMillis <= lastActivityMillis) return 0;
        return (int) ((nowMillis - lastActivityMillis) / MILLIS_PER_DAY);
    }

    public static int classifyAgingBucket(long lastActivityMillis, long nowMillis) {
        int days = daysSinceActivity(lastActivityMillis, nowMillis);
        if (days <= 30) return BUCKET_0_30;
        if (days <= 60) return BUCKET_31_60;
        return BUCKET_61_PLUS;
    }

    /**
     * تنظيف رقم الهاتف ليصلح لرابط https://wa.me/<digits>
     * يزيل المسافات والرموز والبادئة '+' أو '00'، ويُرجع سلسلة فارغة إذا كان الرقم غير صالح.
     */
    public static String normalizePhoneForWhatsApp(String rawPhone) {
        if (rawPhone == null) return "";
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < rawPhone.length(); i++) {
            char c = rawPhone.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
            } else if (c >= '\u0660' && c <= '\u0669') {
                digits.append((char) ('0' + (c - '\u0660')));
            } else if (c >= '\u06F0' && c <= '\u06F9') {
                digits.append((char) ('0' + (c - '\u06F0')));
            }
        }
        String clean = digits.toString();
        while (clean.startsWith("00")) {
            clean = clean.substring(2);
        }
        if (clean.length() < 7) return "";
        return clean;
    }

    public static boolean arabicReminder(String preference,Locale display){
        String lang=preference==null?"":preference.trim().replace('_','-');
        if(lang.isEmpty() || "system".equalsIgnoreCase(lang))return "ar".equals(display.getLanguage());
        return "ar".equals(Locale.forLanguageTag(lang).getLanguage());
    }

    public static String businessName(String arabic,String english,boolean isArabic){
        String first=isArabic?arabic:english;
        String second=isArabic?english:arabic;
        if(first!=null && !first.trim().isEmpty())return first.trim();
        return second==null?"":second.trim();
    }

    public static String buildWhatsAppReminderMessage(String shopName,
                                                      String partnerName,
                                                      double balance,
                                                      String currencySymbol,
                                                      String lastActivityDate,
                                                      boolean isArabic) {
        String formattedBal = String.format(Locale.US, "%,.2f", Math.max(0.0, balance));
        String sym = (currencySymbol != null && !currencySymbol.trim().isEmpty()) ? (" " + currencySymbol.trim()) : "";
        String biz = (shopName != null && !shopName.trim().isEmpty()) ? shopName.trim() : (isArabic ? "صافي برو" : "Safi Pro");
        String client = (partnerName != null && !partnerName.trim().isEmpty()) ? partnerName.trim() : "";

        if (isArabic) {
            StringBuilder sb = new StringBuilder();
            sb.append("السلام عليكم أخي الكريم ").append(client).append("،\n");
            sb.append("تحية طيبة من ").append(biz).append(".\n");
            sb.append("نود تذكيركم بلطف بأن الرصيد المستحق على حسابكم حالياً هو: ")
                    .append(formattedBal).append(sym).append(".\n");
            if (lastActivityDate != null && !lastActivityDate.trim().isEmpty()) {
                sb.append("تاريخ آخر حركة: ").append(lastActivityDate.trim()).append(".\n");
            }
            sb.append("نرجو التكرم بالسداد في أقرب وقت ممكن، وشاكرين لكم حسن تعاونكم وثقتكم بنا.");
            return sb.toString();
        } else {
            StringBuilder sb = new StringBuilder();
            sb.append("Hello ").append(client).append(",\n");
            sb.append("Warm greetings from ").append(biz).append(".\n");
            sb.append("This is a friendly reminder that your current outstanding balance is: ")
                    .append(formattedBal).append(sym).append(".\n");
            if (lastActivityDate != null && !lastActivityDate.trim().isEmpty()) {
                sb.append("Last activity date: ").append(lastActivityDate.trim()).append(".\n");
            }
            sb.append("We kindly appreciate your prompt settlement. Thank you for your continued trust.");
            return sb.toString();
        }
    }

    public static String buildWhatsAppUrl(String normalizedPhone, String message) {
        if (normalizedPhone == null || normalizedPhone.isEmpty()) return "";
        String encoded;
        try {
            encoded = URLEncoder.encode(message != null ? message : "", "UTF-8").replace("+", "%20");
        } catch (UnsupportedEncodingException e) {
            encoded = "";
        }
        return "https://wa.me/" + normalizedPhone + "?text=" + encoded;
    }
}
