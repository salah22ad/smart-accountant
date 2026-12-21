package com.hpp.accountantpro.utils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import java.util.Locale;
import java.util.regex.Pattern;

public final class EmployeeCodeHelper {

    public static final String DEFAULT_OWNER_CODE = "ADM";
    public static final int MAX_LENGTH = 6;
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9]{2,6}$");

    private EmployeeCodeHelper() {}

    @NonNull
    public static String normalize(@Nullable String raw) {
        if (raw == null) return "";
        return raw.trim().toUpperCase(Locale.US);
    }

    public static boolean isValid(@Nullable String raw) {
        String norm = normalize(raw);
        return CODE_PATTERN.matcher(norm).matches();
    }

    @NonNull
    public static String sanitizeOrDefault(@Nullable String raw, @NonNull String fallback) {
        String norm = normalize(raw);
        if (CODE_PATTERN.matcher(norm).matches()) {
            return norm;
        }
        String cleaned = norm.replaceAll("[^A-Z0-9]", "");
        if (cleaned.length() >= 2) {
            return cleaned.substring(0, Math.min(cleaned.length(), MAX_LENGTH));
        }
        return normalize(fallback);
    }
}
