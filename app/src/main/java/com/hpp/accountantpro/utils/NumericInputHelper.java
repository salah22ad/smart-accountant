package com.hpp.accountantpro.utils;

import android.content.Context;
import android.content.res.Resources;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.method.DigitsKeyListener;
import android.text.method.KeyListener;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.hpp.accountantpro.R;

import java.util.Arrays;
import java.util.Locale;

/**
 * المحرك الموحّد للأرقام والمدخلات (المرحلة F.5):
 * 1) إلزامية الأرقام الإنجليزية (0-9) في كل حقول الإدخال (بما فيها النصوص والشرح والملاحظات).
 * 2) فواصل الآلاف الحية أثناء الكتابة في جميع حقول المبالغ والأسعار والتكاليف والأرصدة والرواتب.
 * 3) التحديد الكامل وإظهار لوحة المفاتيح تلقائياً عند التركيز أو النقر على حقل المبلغ للتعديل السريع.
 * 4) تحليل آمن للأرقام المنظّفة (parseDouble) يزيل الفواصل ولا يخلط بينها وبين النقطة العشرية.
 */
public final class NumericInputHelper {

    private NumericInputHelper() {}

    /**
     * يحوّل الأرقام العربية (٠-٩) والفارسية (۰-۹) والفاصل العشري العربي (٫) إلى نظائرها الإنجليزية القياسية.
     */
    @NonNull
    public static String toAsciiDigits(@Nullable String raw) {
        if (raw == null || raw.isEmpty()) return "";
        StringBuilder sb = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c >= '\u0660' && c <= '\u0669') {
                sb.append((char) ('0' + (c - '\u0660')));
            } else if (c >= '\u06F0' && c <= '\u06F9') {
                sb.append((char) ('0' + (c - '\u06F0')));
            } else if (c == '\u066B') {
                sb.append('.');
            } else if (c == '\u066C') {
                sb.append(',');
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    /**
     * ينسّق نص المبلغ أثناء الكتابة بفواصل الآلاف الإنجليزية دون فقدان الفكة أو النقطة العشرية المؤقتة.
     */
    @NonNull
    public static String formatTypingAmount(@Nullable String raw) {
        if (raw == null) return "";
        String ascii = toAsciiDigits(raw).trim();
        if (ascii.isEmpty()) return "";

        boolean negative = ascii.startsWith("-");
        String body = negative ? ascii.substring(1) : ascii;

        StringBuilder clean = new StringBuilder(body.length());
        boolean dotSeen = false;
        for (int i = 0; i < body.length(); i++) {
            char c = body.charAt(i);
            if (c >= '0' && c <= '9') {
                clean.append(c);
            } else if (c == '.' && !dotSeen) {
                dotSeen = true;
                clean.append('.');
            }
        }

        String filtered = clean.toString();
        if (filtered.isEmpty()) return negative ? "-" : "";
        if (filtered.startsWith(".")) {
            filtered = "0" + filtered;
        }

        int dotIdx = filtered.indexOf('.');
        String intPart = dotIdx >= 0 ? filtered.substring(0, dotIdx) : filtered;
        String decPart = dotIdx >= 0 ? filtered.substring(dotIdx) : "";

        int nz = 0;
        while (nz < intPart.length() - 1 && intPart.charAt(nz) == '0') {
            nz++;
        }
        intPart = intPart.substring(nz);

        StringBuilder grouped = new StringBuilder(intPart.length() + 4);
        int len = intPart.length();
        for (int i = 0; i < len; i++) {
            if (i > 0 && (len - i) % 3 == 0) {
                grouped.append(',');
            }
            grouped.append(intPart.charAt(i));
        }

        return (negative ? "-" : "") + grouped.toString() + decPart;
    }

    /**
     * تحليل آمن لأي نص رقمي (يزيل فواصل الآلاف ويحوّل الأرقام العربية قبل التحليل).
     */
    public static double parseDouble(@Nullable String raw) {
        return parseDouble(raw, 0.0);
    }

    public static double parseDouble(@Nullable String raw, double defaultValue) {
        if (raw == null) return defaultValue;
        String cleaned = toAsciiDigits(raw).trim().replace(",", "");
        if (cleaned.isEmpty() || ".".equals(cleaned) || "-".equals(cleaned) || "-.".equals(cleaned)) {
            return defaultValue;
        }
        try {
            double v = Double.parseDouble(cleaned);
            return (Double.isNaN(v) || Double.isInfinite(v)) ? defaultValue : v;
        } catch (NumberFormatException e) {
            return defaultValue;
        }
    }

    public static boolean isMonetaryFieldName(@Nullable String entryName) {
        if (entryName == null || entryName.isEmpty()) return false;
        String n = entryName.toLowerCase(Locale.ROOT);
        if (n.contains("barcode") || n.contains("phone") || n.contains("email")
                || n.contains("password") || n.contains("code") || n.contains("tax")
                || n.contains("crnumber") || n.contains("cr_number") || n.contains("maxdiscount")
                || n.contains("max_discount") || n.contains("percent") || n.contains("factor")
                || n.contains("stock") || n.contains("qty") || n.contains("quantity")
                || n.contains("search") || n.contains("date") || n.contains("user")
                || n.contains("name") || n.contains("address") || n.contains("desc")
                || n.contains("note") || n.contains("footer") || n.contains("symbol")
                || n.contains("subunit") || n.contains("title")) {
            return false;
        }
        return n.contains("price") || n.contains("cost") || n.contains("amount")
                || n.contains("balance") || n.contains("salary") || n.contains("paid")
                || n.contains("received") || n.contains("discount") || n.contains("rate")
                || n.contains("limit") || n.contains("total") || n.contains("counted")
                || n.contains("actual") || n.contains("foreign");
    }

    public static void applyToViewTree(@NonNull Context context, @Nullable View root) {
        if (root == null) return;
        if (root instanceof EditText) {
            enhanceEditText(context, (EditText) root);
            return;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            int count = group.getChildCount();
            for (int i = 0; i < count; i++) {
                View child = group.getChildAt(i);
                if (child != null) {
                    applyToViewTree(context, child);
                }
            }
        }
    }

    private static void enhanceEditText(@NonNull Context context, @NonNull EditText et) {
        if (Boolean.TRUE.equals(et.getTag(R.id.tag_input_enhanced))) {
            return;
        }
        et.setTag(R.id.tag_input_enhanced, Boolean.TRUE);

        int inputType = et.getInputType();
        int variation = inputType & InputType.TYPE_MASK_VARIATION;
        boolean isPassword = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
                || variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD
                || variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD;

        // 1. إلزامية الأرقام الإنجليزية (0-9) في جميع الحقول غير السرية (بما فيها النصوص والشرح)
        if (!isPassword && inputType != InputType.TYPE_NULL) {
            attachAsciiDigitsFilter(et);
        }

        // إذا كان الحقل غير قابل للتحرير (مثل منتقي التاريخ أو القائمة المنسدلة) نتوقف هنا
        if (inputType == InputType.TYPE_NULL || !et.isFocusable()) {
            return;
        }

        String entryName = resolveEntryName(et);
        boolean isNumericInput = (inputType & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_NUMBER;
        boolean isMonetary = isNumericInput && isMonetaryFieldName(entryName);

        // 2. فواصل الآلاف الحية لحقول المبالغ والأسعار
        if (isMonetary) {
            et.setKeyListener(buildDecimalKeyListener(inputType));
            et.addTextChangedListener(new ThousandsSeparatorWatcher(et));
            CharSequence cur = et.getText();
            if (cur != null && cur.length() > 0) {
                String formatted = formatTypingAmount(cur.toString());
                if (!formatted.equals(cur.toString())) {
                    et.setText(formatted);
                }
            }
        }

        // 3. تحديد الرقم بالكامل وإظهار لوحة المفاتيح تلقائياً عند التركيز أو النقر على قيمة صفرية
        if (isNumericInput && !isPassword && (entryName == null || !entryName.toLowerCase(Locale.ROOT).contains("barcode"))) {
            et.setSelectAllOnFocus(true);
            final View.OnFocusChangeListener prevFocus = et.getOnFocusChangeListener();
            et.setOnFocusChangeListener((v, hasFocus) -> {
                if (prevFocus != null) prevFocus.onFocusChange(v, hasFocus);
                if (hasFocus && v instanceof EditText) {
                    EditText target = (EditText) v;
                    target.post(() -> {
                        if (target.hasFocus()) {
                            target.selectAll();
                            showKeyboard(target);
                        }
                    });
                }
            });
            et.setOnClickListener(v -> {
                if (v instanceof EditText) {
                    EditText target = (EditText) v;
                    String txt = target.getText() != null ? target.getText().toString().trim() : "";
                    if ("0".equals(txt) || "0.0".equals(txt) || "0.00".equals(txt)) {
                        target.selectAll();
                    }
                    showKeyboard(target);
                }
            });
        }
    }

    private static void attachAsciiDigitsFilter(@NonNull EditText et) {
        InputFilter[] existing = et.getFilters();
        if (existing != null) {
            for (InputFilter f : existing) {
                if (f instanceof AsciiDigitsInputFilter) return;
            }
            InputFilter[] expanded = Arrays.copyOf(existing, existing.length + 1);
            expanded[existing.length] = new AsciiDigitsInputFilter();
            et.setFilters(expanded);
        } else {
            et.setFilters(new InputFilter[]{new AsciiDigitsInputFilter()});
        }
    }

    private static KeyListener buildDecimalKeyListener(final int originalInputType) {
        final boolean signed = (originalInputType & InputType.TYPE_NUMBER_FLAG_SIGNED) != 0;
        final String accepted = signed ? "-0123456789.," : "0123456789.,";
        return new DigitsKeyListener(Locale.US, signed, true) {
            @Override
            protected char[] getAcceptedChars() {
                return accepted.toCharArray();
            }

            @Override
            public int getInputType() {
                return originalInputType != 0
                        ? originalInputType
                        : (InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
            }
        };
    }

    private static void showKeyboard(@NonNull View view) {
        try {
            InputMethodManager imm = (InputMethodManager) view.getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
            if (imm != null) {
                imm.showSoftInput(view, InputMethodManager.SHOW_IMPLICIT);
            }
        } catch (Throwable ignored) {
        }
    }

    @Nullable
    private static String resolveEntryName(@NonNull View view) {
        int id = view.getId();
        if (id == View.NO_ID) return null;
        try {
            return view.getResources().getResourceEntryName(id);
        } catch (Resources.NotFoundException e) {
            return null;
        }
    }

    public static final class AsciiDigitsInputFilter implements InputFilter {
        @Nullable
        @Override
        public CharSequence filter(CharSequence source, int start, int end, Spanned dest, int dstart, int dend) {
            if (source == null || end <= start) return null;
            boolean needsChange = false;
            for (int i = start; i < end; i++) {
                char c = source.charAt(i);
                if ((c >= '\u0660' && c <= '\u0669') || (c >= '\u06F0' && c <= '\u06F9')
                        || c == '\u066B' || c == '\u066C') {
                    needsChange = true;
                    break;
                }
            }
            if (!needsChange) return null;
            String converted = toAsciiDigits(source.subSequence(start, end).toString());
            if (source instanceof Spanned) {
                SpannableStringBuilder ssb = new SpannableStringBuilder(converted);
                return ssb;
            }
            return converted;
        }
    }

    private static final class ThousandsSeparatorWatcher implements TextWatcher {
        private final EditText editText;
        private boolean isFormatting = false;
        private int nonCommaBeforeCursor = 0;

        ThousandsSeparatorWatcher(EditText editText) {
            this.editText = editText;
        }

        @Override
        public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

        @Override
        public void onTextChanged(CharSequence s, int start, int before, int count) {
            if (isFormatting || s == null) return;
            int cursorAfter = Math.min(s.length(), start + count);
            int nonCommas = 0;
            for (int i = 0; i < cursorAfter; i++) {
                if (s.charAt(i) != ',') nonCommas++;
            }
            nonCommaBeforeCursor = nonCommas;
        }

        @Override
        public void afterTextChanged(Editable s) {
            if (isFormatting || s == null) return;
            String current = s.toString();
            String formatted = formatTypingAmount(current);
            if (formatted.equals(current)) return;

            isFormatting = true;
            try {
                s.replace(0, s.length(), formatted);
                int targetCursor = 0;
                int seen = 0;
                while (targetCursor < formatted.length() && seen < nonCommaBeforeCursor) {
                    if (formatted.charAt(targetCursor) != ',') seen++;
                    targetCursor++;
                }
                if (targetCursor > formatted.length()) targetCursor = formatted.length();
                editText.setSelection(targetCursor);
            } catch (Throwable ignored) {
            } finally {
                isFormatting = false;
            }
        }
    }
}
