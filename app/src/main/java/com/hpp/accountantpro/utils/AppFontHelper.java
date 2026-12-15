package com.hpp.accountantpro.utils;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.style.MetricAffectingSpan;
import android.view.Menu;
import android.view.MenuItem;
import android.view.SubMenu;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.res.ResourcesCompat;

import com.hpp.accountantpro.R;
import com.hpp.accountantpro.ui.base.BasicActivity;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * مدير الخطوط الموحّد لتطبيق المحاسب الذكي:
 * يعتمد خط Cairo للغات التي يدعمها، وخط NotoSans (أو NotoSansCJK) لبقية اللغات تلقائياً
 * عبر جميع الشاشات والـ Fragments والـ BottomSheets والنوافذ الحوارية.
 */
public final class AppFontHelper {

    private static final Set<String> CAIRO_SUPPORTED_LANGUAGES = new HashSet<>(Arrays.asList(
            "ar", "fa", "ur",
            "en", "de", "es", "fr", "tr", "no", "nb", "nn", "fi", "pt", "lt",
            "sv", "sw", "is", "it", "et", "cs", "hr", "lv", "hu", "sk", "sl",
            "ca", "zu", "pl", "da", "ro", "nl", "id", "ms"
    ));

    private static final Set<String> CJK_LANGUAGES = new HashSet<>(Arrays.asList(
            "zh", "ja", "ko"
    ));

    private static volatile Typeface cachedCairo;
    private static volatile Typeface cachedNotoSans;
    private static volatile Typeface cachedNotoCjk;
    private static volatile boolean cjkAssetChecked = false;

    private AppFontHelper() {}

    public static String resolveEffectiveLanguage(@NonNull Context context) {
        String saved = BasicActivity.getSavedLanguage(context);
        if (saved == null || saved.trim().isEmpty() || BasicActivity.LANG_SYSTEM.equals(saved)) {
            return normalizeLangCode(Locale.getDefault().getLanguage());
        }
        return normalizeLangCode(saved);
    }

    public static String normalizeLangCode(@Nullable String rawCode) {
        if (rawCode == null || rawCode.trim().isEmpty()) {
            return Locale.getDefault().getLanguage().toLowerCase(Locale.US);
        }
        String code = rawCode.trim().toLowerCase(Locale.US);
        if (code.contains("-")) code = code.split("-")[0];
        if (code.contains("_")) code = code.split("_")[0];
        return code;
    }

    public static boolean isCairoSupported(@Nullable String langCode) {
        return CAIRO_SUPPORTED_LANGUAGES.contains(normalizeLangCode(langCode));
    }

    public static void applyThemeFontOverlay(@NonNull Activity activity) {
        String lang = resolveEffectiveLanguage(activity);
        if (isCairoSupported(lang)) {
            activity.getTheme().applyStyle(R.style.ThemeOverlay_AccountantPro_Font_Cairo, true);
        }
    }

    @NonNull
    public static Typeface getAppTypeface(@NonNull Context context) {
        String lang = resolveEffectiveLanguage(context);

        if (isCairoSupported(lang)) {
            if (cachedCairo == null) {
                try {
                    cachedCairo = ResourcesCompat.getFont(context, R.font.cairo);
                } catch (Exception ignored) {}
            }
            if (cachedCairo != null) {
                return cachedCairo;
            }
        }

        if (CJK_LANGUAGES.contains(lang)) {
            if (!cjkAssetChecked) {
                cjkAssetChecked = true;
                try {
                    cachedNotoCjk = Typeface.createFromAsset(context.getAssets(), "NotoSansCJK-Regular.ttf");
                } catch (Exception ignored) {
                    cachedNotoCjk = null;
                }
            }
            if (cachedNotoCjk != null) {
                return cachedNotoCjk;
            }
        }

        if (cachedNotoSans == null) {
            try {
                    cachedNotoSans = Typeface.createFromAsset(context.getAssets(), "NotoSans.ttf");
                } catch (Exception ignored) {
                    cachedNotoSans = null;
                }
        }
        return cachedNotoSans != null ? cachedNotoSans : Typeface.SANS_SERIF;
    }

    public static void applyFontToDialog(@NonNull Context context, @Nullable Dialog dialog) {
        if (dialog == null || dialog.getWindow() == null) return;
        applyFontToViewTree(context, dialog.getWindow().getDecorView());
    }

    public static void applyFontToViewTree(@NonNull Context context, @Nullable View root) {
        if (root == null) return;
        Typeface baseTypeface = getAppTypeface(context);
        applyRecursive(root, baseTypeface);
    }

    public static void applyFontToMenu(@NonNull Context context, @Nullable Menu menu) {
        if (menu == null) return;
        Typeface typeface = getAppTypeface(context);
        styleMenuRecursive(menu, typeface);
    }

    private static void applyRecursive(@NonNull View view, @NonNull Typeface baseTypeface) {
        if ("exclude_global_font".equals(view.getTag())) {
            return;
        }
        if (view instanceof TextView) {
            TextView tv = (TextView) view;
            Typeface existing = tv.getTypeface();
            int style = existing != null ? existing.getStyle() : Typeface.NORMAL;
            tv.setTypeface(baseTypeface, style);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            int count = group.getChildCount();
            for (int i = 0; i < count; i++) {
                View child = group.getChildAt(i);
                if (child != null) {
                    applyRecursive(child, baseTypeface);
                }
            }
        }
    }

    private static void styleMenuRecursive(@NonNull Menu menu, @NonNull Typeface typeface) {
        for (int i = 0; i < menu.size(); i++) {
            MenuItem item = menu.getItem(i);
            if (item == null) continue;
            CharSequence rawTitle = item.getTitle();
            if (rawTitle != null && rawTitle.length() > 0) {
                SpannableString styled = new SpannableString(rawTitle.toString());
                styled.setSpan(new CustomTypefaceSpan(typeface), 0, styled.length(), Spanned.SPAN_INCLUSIVE_INCLUSIVE);
                item.setTitle(styled);
            }
            if (item.hasSubMenu()) {
                SubMenu subMenu = item.getSubMenu();
                if (subMenu != null) styleMenuRecursive(subMenu, typeface);
            }
        }
    }

    private static final class CustomTypefaceSpan extends MetricAffectingSpan {
        private final Typeface typeface;
        CustomTypefaceSpan(@NonNull Typeface typeface) { this.typeface = typeface; }
        @Override public void updateDrawState(@NonNull TextPaint ds) { apply(ds); }
        @Override public void updateMeasureState(@NonNull TextPaint paint) { apply(paint); }
        private void apply(@NonNull Paint paint) {
            Typeface old = paint.getTypeface();
            int style = old != null ? old.getStyle() : Typeface.NORMAL;
            paint.setTypeface(Typeface.create(typeface, style));
        }
    }
}
