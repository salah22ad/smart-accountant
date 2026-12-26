package com.hpp.accountantpro.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Locale;
import java.util.regex.Pattern;

public final class EmployeeCodeHelper {

    public static final String DEFAULT_OWNER_CODE = "MAN";
    public static final String DEFAULT_GUEST_CODE = "GUS";
    public static final String DEFAULT_EMPLOYEE_CODE = "EMP";
    public static final int EXACT_LENGTH = 3;
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z]{3}$");

    private EmployeeCodeHelper() {}

    @NonNull
    public static String normalize(@Nullable String raw) {
        if (raw == null) return "";
        return raw.trim().toUpperCase(Locale.US);
    }

    public static String candidate(String memberId, int attempt) {
        int n = Math.floorMod(memberId.hashCode() + 101 * attempt, 26 * 26 * 26);
        return new String(new char[]{(char) ('A' + n / 676), (char) ('A' + n / 26 % 26), (char) ('A' + n % 26)});
    }

    public static boolean isAssignable(@Nullable String raw) {
        String code = normalize(raw);
        return isValid(code) && !DEFAULT_OWNER_CODE.equals(code) && !DEFAULT_GUEST_CODE.equals(code)
                && !DEFAULT_EMPLOYEE_CODE.equals(code);
    }

    public static boolean isValid(@Nullable String raw) {
        return CODE_PATTERN.matcher(normalize(raw)).matches();
    }

    @NonNull
    public static String sanitizeOrDefault(@Nullable String raw, @NonNull String fallback) {
        String norm = normalize(raw);
        if (CODE_PATTERN.matcher(norm).matches()) {
            return norm;
        }
        String letters = norm.replaceAll("[^A-Z]", "");
        if (letters.length() >= EXACT_LENGTH) {
            return letters.substring(0, EXACT_LENGTH);
        }
        String fb = normalize(fallback).replaceAll("[^A-Z]", "");
        if (fb.length() >= EXACT_LENGTH) {
            return fb.substring(0, EXACT_LENGTH);
        }
        return DEFAULT_OWNER_CODE;
    }

    /**
     * الصيغة المعتمدة: PREFIX-YY-XXX-0001 (تتمدد تلقائياً بعد 9999 إلى 10000+)
     */
    @NonNull
    public static String formatDocumentNumber(@NonNull String prefix,
                                              int fiscalYear,
                                              @Nullable String employeeCode,
                                              long sequenceNumber) {
        int shortYear = Math.abs(fiscalYear % 100);
        String safeCode = isValid(employeeCode) ? normalize(employeeCode) : DEFAULT_OWNER_CODE;
        long safeSeq = Math.max(1L, sequenceNumber);
        return String.format(Locale.US, "%s-%02d-%s-%04d", prefix.trim(), shortYear, safeCode, safeSeq);
    }

    /**
     * يقبل الصيغة الجديدة PREFIX-YY-XXX-0001+ ويحافظ على توافق الصيغ القديمة عند الفحص.
     */
    public static boolean matchesOfficialDocumentNumber(@Nullable String currentNumber,
                                                        @NonNull String expectedPrefix) {
        if (currentNumber == null || currentNumber.trim().isEmpty()) return false;
        String q = Pattern.quote(expectedPrefix.trim());
        String t = currentNumber.trim();
        return t.matches("^" + q + "-\\d{2}-[A-Z]{3}-\\d{4,}$")
                || t.matches("^" + q + "-[A-Z]{3}-\\d{4,}$")
                || t.matches("^" + q + "-\\d{4}-\\d{4,}$");
    }
}
