package com.hpp.accountantpro.ui.base;

import android.app.Activity;
import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;

import androidx.activity.EdgeToEdge;
import androidx.annotation.DrawableRes;
import androidx.annotation.LayoutRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.hpp.accountantpro.R;
import com.hpp.accountantpro.utils.AppFontHelper;
import com.hpp.accountantpro.utils.PrefsManager;

import java.util.Locale;

/**
 * الكلاس الأساسي المشترك لجميع شاشات التطبيق (BasicActivity).
 * يتولى مركزياً:
 * 1. توريث الخطوط الذكي (AppFontHelper) لكل Activity و Fragment و BottomSheet و Dialog.
 * 2. دعم Edge-to-Edge الحقيقي والكارد العائم وزر المساعدة التفاعلية.
 * 3. تبديل اللغة (عربي / إنجليزي / تلقائي) والوضع (فاتح / داكن) ووضع الاستخدام (سهل / متقدم).
 */
public abstract class BasicActivity extends AppCompatActivity {

    public static final String LANG_SYSTEM = "system";
    public static final String LANG_AR = "ar";
    public static final String LANG_EN = "en";

    public static final int THEME_SYSTEM = 0;
    public static final int THEME_LIGHT = 1;
    public static final int THEME_DARK = 2;

    public static final int MODE_SIMPLE = 0;
    public static final int MODE_ADVANCED = 1;

    private String appliedLanguage;
    private int appliedExperienceMode;

    @Override
    protected void attachBaseContext(Context newBase) {
        super.attachBaseContext(wrapContextWithLanguage(newBase));
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        applySavedThemeMode(this);
        AppFontHelper.applyThemeFontOverlay(this);
        appliedLanguage = getSavedLanguage(this);
        appliedExperienceMode = getSavedExperienceMode(this);
        super.onCreate(savedInstanceState);
        EdgeToEdge.enable(this);

        // توريث الخطوط تلقائياً لجميع الـ Fragments و الـ BottomSheetDialogFragments
        getSupportFragmentManager().registerFragmentLifecycleCallbacks(
                new FragmentManager.FragmentLifecycleCallbacks() {
                    @Override
                    public void onFragmentViewCreated(@NonNull FragmentManager fm,
                                                      @NonNull Fragment f,
                                                      @NonNull View v,
                                                      @Nullable Bundle savedInstanceState) {
                        AppFontHelper.applyFontToViewTree(BasicActivity.this, v);
                    }
                }, true
        );
    }

    @Override
    public void setContentView(@LayoutRes int layoutResID) {
        super.setContentView(layoutResID);
        AppFontHelper.applyFontToViewTree(this, getWindow().getDecorView());
    }

    @Override
    public void setContentView(View view) {
        super.setContentView(view);
        AppFontHelper.applyFontToViewTree(this, view);
    }

    @Override
    public void setContentView(View view, ViewGroup.LayoutParams params) {
        super.setContentView(view, params);
        AppFontHelper.applyFontToViewTree(this, view);
    }

    @Override
    protected void onResume() {
        super.onResume();
        String currentLang = getSavedLanguage(this);
        int currentMode = getSavedExperienceMode(this);
        if ((appliedLanguage != null && !appliedLanguage.equals(currentLang))
                || appliedExperienceMode != currentMode) {
            recreate();
        }
    }

    protected void setupEdgeToEdge(@NonNull View rootView, @Nullable View floatingTopBar, @Nullable View bottomInsetView) {
        final int topBaseMargin = getTopMargin(floatingTopBar);
        final int rootBaseTop = rootView.getPaddingTop();
        final int rootBaseLeft = rootView.getPaddingLeft();
        final int rootBaseRight = rootView.getPaddingRight();
        final int rootBaseBottom = rootView.getPaddingBottom();
        final int bottomBasePad = bottomInsetView != null ? bottomInsetView.getPaddingBottom() : rootBaseBottom;

        ViewCompat.setOnApplyWindowInsetsListener(rootView, (v, windowInsets) -> {
            Insets sysBars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout()
            );
            Insets ime = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            int effectiveBottom = Math.max(sysBars.bottom, ime.bottom);

            if (floatingTopBar != null) {
                ViewGroup.LayoutParams lp = floatingTopBar.getLayoutParams();
                if (lp instanceof ViewGroup.MarginLayoutParams) {
                    ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                    mlp.topMargin = topBaseMargin + sysBars.top;
                    floatingTopBar.setLayoutParams(mlp);
                } else {
                    floatingTopBar.setPadding(
                            floatingTopBar.getPaddingLeft(),
                            sysBars.top,
                            floatingTopBar.getPaddingRight(),
                            floatingTopBar.getPaddingBottom()
                    );
                }
                v.setPadding(rootBaseLeft + sysBars.left, rootBaseTop, rootBaseRight + sysBars.right,
                        bottomInsetView == null ? rootBaseBottom + effectiveBottom : rootBaseBottom);
            } else {
                v.setPadding(rootBaseLeft + sysBars.left, rootBaseTop + sysBars.top,
                        rootBaseRight + sysBars.right,
                        bottomInsetView == null ? rootBaseBottom + effectiveBottom : rootBaseBottom);
            }

            if (bottomInsetView != null) {
                bottomInsetView.setPadding(
                        bottomInsetView.getPaddingLeft(),
                        bottomInsetView.getPaddingTop(),
                        bottomInsetView.getPaddingRight(),
                        bottomBasePad + effectiveBottom
                );
            }

            return windowInsets;
        });
        ViewCompat.requestApplyInsets(rootView);
    }

    private int getTopMargin(@Nullable View view) {
        if (view != null && view.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            return ((ViewGroup.MarginLayoutParams) view.getLayoutParams()).topMargin;
        }
        return 0;
    }

    protected void initFloatingToolbar(@NonNull View rootView,
                                       @NonNull View floatingCard,
                                       @NonNull MaterialToolbar toolbar,
                                       @NonNull String title,
                                       @DrawableRes int navIconRes,
                                       @Nullable View.OnClickListener navClickListener) {
        initFloatingToolbar(rootView, floatingCard, null, toolbar, title, navIconRes, navClickListener);
    }

    protected void initFloatingToolbar(@NonNull View rootView,
                                       @NonNull View floatingCard,
                                       @Nullable View bottomInsetView,
                                       @NonNull MaterialToolbar toolbar,
                                       @NonNull String title,
                                       @DrawableRes int navIconRes,
                                       @Nullable View.OnClickListener navClickListener) {
        toolbar.setTitle(title);
        if (navIconRes != 0) {
            toolbar.setNavigationIcon(navIconRes);
        }
        setSupportActionBar(toolbar);
        setupScreenHelpButton((toolbar != null && toolbar.getParent() instanceof View) ? (View) toolbar.getParent() : toolbar, title);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(title);
        }
        if (navClickListener != null) {
            toolbar.setNavigationOnClickListener(navClickListener);
        } else {
            toolbar.setNavigationOnClickListener(v -> finish());
        }
        setupEdgeToEdge(rootView, floatingCard, bottomInsetView);
    }

    public static Context wrapContextWithLanguage(Context base) {
        String lang = PrefsManager.getInstance(base).getString(PrefsManager.KEY_APP_LANGUAGE, LANG_SYSTEM);
        if (lang == null || lang.isEmpty() || LANG_SYSTEM.equals(lang)) {
            return base;
        }
        Locale locale = new Locale(lang);
        Locale.setDefault(locale);
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(locale);
        config.setLayoutDirection(locale);
        return base.createConfigurationContext(config);
    }

    public static String getSavedLanguage(Context context) {
        return PrefsManager.getInstance(context).getString(PrefsManager.KEY_APP_LANGUAGE, LANG_SYSTEM);
    }

    public static void setAppLanguage(@NonNull Activity activity, @NonNull String langCode) {
        PrefsManager.getInstance(activity).saveString(PrefsManager.KEY_APP_LANGUAGE, langCode);
        activity.recreate();
    }

    public void showLanguagePickerDialog() {
        String[] labels = {
                getString(R.string.lang_system),
                getString(R.string.lang_arabic),
                getString(R.string.lang_english)
        };
        String[] codes = {LANG_SYSTEM, LANG_AR, LANG_EN};
        String current = getSavedLanguage(this);
        int checked = 0;
        for (int i = 0; i < codes.length; i++) {
            if (codes[i].equals(current)) {
                checked = i;
                break;
            }
        }
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.app_language)
                .setIcon(R.drawable.ic_language)
                .setSingleChoiceItems(labels, checked, (d, which) -> {
                    d.dismiss();
                    if (!codes[which].equals(current)) {
                        setAppLanguage(this, codes[which]);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
        AppFontHelper.applyFontToDialog(this, dialog);
    }

    public static int getSavedThemeMode(Context context) {
        return PrefsManager.getInstance(context).getInt(PrefsManager.KEY_THEME_MODE, THEME_SYSTEM);
    }

    public static void applySavedThemeMode(Context context) {
        applyThemeModeValue(getSavedThemeMode(context));
    }

    public static void setThemeMode(Context context, int mode) {
        PrefsManager.getInstance(context).saveInt(PrefsManager.KEY_THEME_MODE, mode);
        applyThemeModeValue(mode);
    }

    private static void applyThemeModeValue(int mode) {
        int nightMode;
        if (mode == THEME_LIGHT) {
            nightMode = AppCompatDelegate.MODE_NIGHT_NO;
        } else if (mode == THEME_DARK) {
            nightMode = AppCompatDelegate.MODE_NIGHT_YES;
        } else {
            nightMode = AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM;
        }
        if (AppCompatDelegate.getDefaultNightMode() != nightMode) {
            AppCompatDelegate.setDefaultNightMode(nightMode);
        }
    }

    public void showThemePickerDialog() {
        String[] labels = {
                getString(R.string.theme_system),
                getString(R.string.theme_light),
                getString(R.string.theme_dark)
        };
        int current = getSavedThemeMode(this);
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.app_theme)
                .setIcon(R.drawable.ic_theme)
                .setSingleChoiceItems(labels, current, (d, which) -> {
                    d.dismiss();
                    if (which != current) {
                        setThemeMode(this, which);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
        AppFontHelper.applyFontToDialog(this, dialog);
    }

    public static int getSavedExperienceMode(Context context) {
        return PrefsManager.getInstance(context).getInt(PrefsManager.KEY_EXPERIENCE_MODE, MODE_SIMPLE);
    }

    public static boolean isAdvancedMode(Context context) {
        return getSavedExperienceMode(context) == MODE_ADVANCED;
    }

    public static void setExperienceMode(@NonNull Activity activity, int mode) {
        PrefsManager.getInstance(activity).saveInt(PrefsManager.KEY_EXPERIENCE_MODE, mode);
        activity.recreate();
    }

    public void showExperienceModeDialog() {
        String[] labels = {
                getString(R.string.mode_simple_label),
                getString(R.string.mode_advanced_label)
        };
        int current = getSavedExperienceMode(this);
        AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.experience_mode_title)
                .setIcon(R.drawable.ic_account_tree)
                .setSingleChoiceItems(labels, current, (d, which) -> {
                    d.dismiss();
                    if (which != current) {
                        setExperienceMode(this, which);
                    }
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
        AppFontHelper.applyFontToDialog(this, dialog);
    }

    protected String getHelpScreenKey() {
        return getClass().getSimpleName();
    }

    protected void setupScreenHelpButton(@Nullable View topBarContainer, @Nullable CharSequence screenTitle) {
        View btnHelp = (topBarContainer != null) ? topBarContainer.findViewById(R.id.btnScreenHelp) : null;
        if (btnHelp == null) btnHelp = findViewById(R.id.btnScreenHelp);
        if (btnHelp != null) {
            btnHelp.setOnClickListener(v ->
                    com.hpp.accountantpro.utils.ScreenHelpHelper.showHelpForScreen(this, getHelpScreenKey(), screenTitle));
        }
    }
}
