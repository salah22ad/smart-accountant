package com.hpp.accountantpro.utils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/**
 * أدوات تطبيع البريد الإلكتروني ورقم الهاتف وتوليد مفاتيح البحث الحتمية
 * لفهرس دخول الموظفين employee_login_index في Firestore (آمنة لـ R8 والاختبار الآلي).
 */
public final class EmployeeAuthHelper {

    private EmployeeAuthHelper() {}

    public static String normalizeEmail(String raw) {
        if (raw == null) return "";
        return raw.trim().toLowerCase(Locale.ROOT);
    }

    public static boolean isValidEmail(String raw) {
        String norm = normalizeEmail(raw);
        if (norm.length() < 5 || norm.contains(" ")) return false;
        int at = norm.indexOf('@');
        if (at <= 0 || at != norm.lastIndexOf('@')) return false;
        int dot = norm.indexOf('.', at + 2);
        return dot > at + 1 && dot < norm.length() - 1;
    }

    public static String normalizePhone(String raw) {
        if (raw == null) return "";
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < raw.length(); i++) {
            char ch = raw.charAt(i);
            if (ch >= '0' && ch <= '9') {
                digits.append(ch);
            } else if (ch >= '\u0660' && ch <= '\u0669') {
                digits.append((char) ('0' + (ch - '\u0660')));
            } else if (ch >= '\u06F0' && ch <= '\u06F9') {
                digits.append((char) ('0' + (ch - '\u06F0')));
            }
        }
        String res = digits.toString();
        if (res.startsWith("00") && res.length() > 8) {
            res = res.substring(2);
        }
        return res;
    }

    public static boolean isValidPhone(String raw) {
        String norm = normalizePhone(raw);
        return norm.length() >= 7 && norm.length() <= 16;
    }

    public static boolean isEmailIdentifier(String raw) {
        return raw != null && raw.trim().contains("@");
    }

    public static String buildEmailLookupKey(String rawEmail) {
        String norm = normalizeEmail(rawEmail);
        if (norm.isEmpty()) return "";
        return "em_" + sha256Hex(norm);
    }

    public static String buildPhoneLookupKey(String rawPhone) {
        String norm = normalizePhone(rawPhone);
        if (norm.isEmpty()) return "";
        return "ph_" + sha256Hex(norm);
    }

    public static String buildLookupKeyForInput(String rawInput) {
        if (rawInput == null || rawInput.trim().isEmpty()) return "";
        if (isEmailIdentifier(rawInput)) {
            return buildEmailLookupKey(rawInput);
        }
        return buildPhoneLookupKey(rawInput);
    }

    public static String mapRoleCodeToCloudRole(String roleCode, boolean isSuperAdmin) {
        if (isSuperAdmin) return "owner";
        if (roleCode == null) return "cashier";
        switch (roleCode.trim().toUpperCase(Locale.ROOT)) {
            case "ADMIN":
                return "admin";
            case "ACCOUNTANT":
                return "accountant";
            case "STORE_KEEPER":
                return "store_keeper";
            case "PURCHASE_REP": return "purchase_rep";
            case "SALES_REP":
                return "sales_rep";
            case "AUDITOR":
                return "auditor";
            default:
                return "cashier";
        }
    }

    public static String sha256Hex(String input) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] hash = md.digest(input.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                sb.append(String.format(Locale.US, "%02x", b & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            return Integer.toHexString(input.hashCode());
        }
    }
}
