package com.hpp.accountantpro.utils;

import android.content.Context;

import androidx.annotation.NonNull;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.hpp.accountantpro.R;

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * مدير قوائم الوحدات القياسية والمجموعات الموسّعة مع دعم الإضافة الدائمة لوحدات ومجموعات مخصصة.
 * ترتيب الوحدات الافتراضية المعتمد: حبة، علبة، كيلو، متر، كرتون (+ أي وحدات مضافة من المستخدم).
 */
public final class CatalogPrefsHelper {

    private static final Gson GSON = new Gson();
    private static final Type STRING_LIST_TYPE = new TypeToken<List<String>>() {}.getType();

    private CatalogPrefsHelper() {}

    @NonNull
    public static List<String> getDefaultUnits(@NonNull Context context) {
        List<String> list = new ArrayList<>();
        list.add(context.getString(R.string.piece));        // حبة
        list.add(context.getString(R.string.unit_box));     // علبة
        list.add(context.getString(R.string.unit_kg));      // كيلو
        list.add(context.getString(R.string.unit_meter));   // متر
        list.add(context.getString(R.string.unit_carton));  // كرتون
        return list;
    }

    @NonNull
    public static List<String> getAllUnits(@NonNull Context context) {
        List<String> merged = new ArrayList<>(getDefaultUnits(context));
        List<String> custom = readSavedList(context, PrefsManager.KEY_CUSTOM_UNITS_JSON);
        for (String item : custom) {
            if (!containsIgnoreCase(merged, item)) {
                merged.add(item);
            }
        }
        return merged;
    }

    public static boolean addCustomUnit(@NonNull Context context, String rawName) {
        String clean = rawName != null ? rawName.trim() : "";
        if (clean.isEmpty()) return false;
        if (containsIgnoreCase(getAllUnits(context), clean)) return false;

        List<String> custom = readSavedList(context, PrefsManager.KEY_CUSTOM_UNITS_JSON);
        custom.add(clean);
        saveList(context, PrefsManager.KEY_CUSTOM_UNITS_JSON, custom);
        return true;
    }

    @NonNull
    public static List<String> getDefaultCategories(@NonNull Context context) {
        List<String> list = new ArrayList<>();
        list.add(context.getString(R.string.cat_food));
        list.add(context.getString(R.string.cat_beverages));
        list.add(context.getString(R.string.cat_dairy));
        list.add(context.getString(R.string.cat_cleaning));
        list.add(context.getString(R.string.cat_cosmetics));
        list.add(context.getString(R.string.cat_pharmacy));
        list.add(context.getString(R.string.cat_electronics));
        list.add(context.getString(R.string.cat_mobiles));
        list.add(context.getString(R.string.cat_clothing));
        list.add(context.getString(R.string.cat_stationery));
        list.add(context.getString(R.string.cat_building));
        list.add(context.getString(R.string.cat_spare_parts));
        list.add(context.getString(R.string.cat_home_kitchen));
        list.add(context.getString(R.string.cat_toys_gifts));
        list.add(context.getString(R.string.cat_services));
        list.add(context.getString(R.string.cat_other));
        return list;
    }

    @NonNull
    public static List<String> getAllCategories(@NonNull Context context) {
        List<String> defaults = getDefaultCategories(context);
        List<String> custom = readSavedList(context, PrefsManager.KEY_CUSTOM_CATEGORIES_JSON);
        if (custom.isEmpty()) return defaults;

        // إدراج المجموعات المخصصة قبل «أخرى» للحفاظ على الترتيب المنطقي
        String otherLabel = context.getString(R.string.cat_other);
        List<String> merged = new ArrayList<>();
        for (String d : defaults) {
            if (!d.equalsIgnoreCase(otherLabel)) {
                merged.add(d);
            }
        }
        for (String item : custom) {
            if (!containsIgnoreCase(merged, item) && !item.equalsIgnoreCase(otherLabel)) {
                merged.add(item);
            }
        }
        merged.add(otherLabel);
        return merged;
    }

    public static boolean addCustomCategory(@NonNull Context context, String rawName) {
        String clean = rawName != null ? rawName.trim() : "";
        if (clean.isEmpty()) return false;
        if (containsIgnoreCase(getAllCategories(context), clean)) return false;

        List<String> custom = readSavedList(context, PrefsManager.KEY_CUSTOM_CATEGORIES_JSON);
        custom.add(clean);
        saveList(context, PrefsManager.KEY_CUSTOM_CATEGORIES_JSON, custom);
        return true;
    }

    private static List<String> readSavedList(Context context, String key) {
        String json = PrefsManager.getInstance(context).getString(key, "");
        if (json == null || json.trim().isEmpty()) return new ArrayList<>();
        try {
            List<String> parsed = GSON.fromJson(json, STRING_LIST_TYPE);
            return parsed != null ? new ArrayList<>(parsed) : new ArrayList<>();
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }

    private static void saveList(Context context, String key, List<String> list) {
        PrefsManager.getInstance(context).saveString(key, GSON.toJson(list));
    }

    private static boolean containsIgnoreCase(List<String> list, String target) {
        String norm = target.trim().toLowerCase(Locale.ROOT);
        for (String s : list) {
            if (s != null && s.trim().toLowerCase(Locale.ROOT).equals(norm)) return true;
        }
        return false;
    }
}
