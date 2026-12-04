package com.hpp.accountantpro.utils;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

public class SecurityHelper {

    /**
     * تشفير النص باستخدام SHA-256
     * @param password كلمة المرور النصية
     * @return النص المشفر (Hex String)
     */
    public static String hashPassword(String password) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(password.getBytes(StandardCharsets.UTF_8));
            StringBuilder hexString = new StringBuilder();
            for (byte b : hash) {
                String hex = Integer.toHexString(0xff & b);
                if (hex.length() == 1) hexString.append('0');
                hexString.append(hex);
            }
            return hexString.toString();
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    /**
     * التحقق من صحة كلمة المرور
     * @param inputPassword كلمة المرور المدخلة
     * @param storedHash الهاش المخزن في قاعدة البيانات
     */
    public static boolean checkPassword(String inputPassword, String storedHash) {
        String inputHash = hashPassword(inputPassword);
        return inputHash != null && inputHash.equals(storedHash);
    }
}