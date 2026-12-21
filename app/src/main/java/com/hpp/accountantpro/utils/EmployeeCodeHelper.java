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
        return DEFAULT_EMPLOYEE_CODE;
    }
}
