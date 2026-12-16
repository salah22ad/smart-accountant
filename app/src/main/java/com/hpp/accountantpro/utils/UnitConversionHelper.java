package com.hpp.accountantpro.utils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * محرك التحويل والقيود الصارمة لوحدات التعبئة المتعددة (Multi-UoM).
 * يعمل وفق معيار تخزين المخزون بأصغر وحدة (الوحدة الأساسية) مع دعم 1..N وحدة تعبئة كبرى.
 */
public final class UnitConversionHelper {

    public static final int ERR_OK = 0;
    public static final int ERR_EMPTY_UNIT_NAME = 1;
    public static final int ERR_FACTOR_NOT_GREATER_THAN_ONE = 2;
    public static final int ERR_SAME_AS_BASE_UNIT = 3;
    public static final int ERR_DUPLICATE_UNIT_NAME = 4;
    public static final int ERR_DUPLICATE_BARCODE = 5;
    public static final int ERR_NEGATIVE_PRICE = 6;

    private static final double EPS = 1e-6;

    private UnitConversionHelper() {}

    public static class UnitSpec {
        public String name;
        public double factor;
        public String barcode;
        public double sellPriceRetail;
        public double sellPriceWholesale;
        public double costPrice;
        public boolean isDefaultPurchase;

        public UnitSpec(String name, double factor) {
            this(name, factor, null, 0.0, 0.0, 0.0, false);
        }

        public UnitSpec(String name, double factor, String barcode,
                        double sellPriceRetail, double sellPriceWholesale,
                        double costPrice, boolean isDefaultPurchase) {
            this.name = name;
            this.factor = factor;
            this.barcode = barcode;
            this.sellPriceRetail = sellPriceRetail;
            this.sellPriceWholesale = sellPriceWholesale;
            this.costPrice = costPrice;
            this.isDefaultPurchase = isDefaultPurchase;
        }
    }

    public static class ValidationResult {
        public final int code;
        public final String value;

        public ValidationResult(int code, String value) {
            this.code = code;
            this.value = value;
        }

        public boolean isValid() {
            return code == ERR_OK;
        }
    }

    /**
     * يتحقق من أن العدد المدخل داخل وحدة التعبئة أكبر قطعياً من 1 (لا يمكن لكرتون أن يحتوي على 1 حبة أو 1 علبة).
     */
    public static boolean isValidDirectFactor(double enteredQty) {
        return enteredQty > 1.0 + EPS;
    }

    /**
     * يحسب معامل التحويل النهائي بالنسبة للوحدة الأساسية عند تعريف وحدة متسلسلة
     * (مثلاً: شدة = 6 حبات، وكرتون = 4 شدات -> 24 حبة).
     */
    public static double resolveChainedFactor(double enteredQty, double parentUnitFactor) {
        double safeParent = parentUnitFactor > 0.0 ? parentUnitFactor : 1.0;
        return round4(enteredQty * safeParent);
    }

    /**
     * فحص شامل وصارم لجميع وحدات التعبئة الإضافية لصنف واحد قبل الحفظ.
     */
    public static ValidationResult validatePackagingUnits(String baseUnitName,
                                                          String baseBarcode,
                                                          List<UnitSpec> units) {
        if (units == null || units.isEmpty()) {
            return new ValidationResult(ERR_OK, "");
        }
        String normBaseName = normalizeKey(baseUnitName);
        String normBaseBarcode = normalizeKey(baseBarcode);
        Set<String> seenNames = new HashSet<>();
        Set<String> seenBarcodes = new HashSet<>();
        if (!normBaseBarcode.isEmpty()) {
            seenBarcodes.add(normBaseBarcode);
        }

        for (UnitSpec u : units) {
            if (u == null) continue;
            String rawName = u.name != null ? u.name.trim() : "";
            String normName = normalizeKey(rawName);
            if (normName.isEmpty()) {
                return new ValidationResult(ERR_EMPTY_UNIT_NAME, "");
            }
            if (!isValidDirectFactor(u.factor)) {
                return new ValidationResult(ERR_FACTOR_NOT_GREATER_THAN_ONE, rawName);
            }
            if (!normBaseName.isEmpty() && normName.equals(normBaseName)) {
                return new ValidationResult(ERR_SAME_AS_BASE_UNIT, rawName);
            }
            if (!seenNames.add(normName)) {
                return new ValidationResult(ERR_DUPLICATE_UNIT_NAME, rawName);
            }
            String rawBarcode = u.barcode != null ? u.barcode.trim() : "";
            String normBc = normalizeKey(rawBarcode);
            if (!normBc.isEmpty() && !seenBarcodes.add(normBc)) {
                return new ValidationResult(ERR_DUPLICATE_BARCODE, rawBarcode);
            }
            if (u.sellPriceRetail < -EPS || u.sellPriceWholesale < -EPS || u.costPrice < -EPS) {
                return new ValidationResult(ERR_NEGATIVE_PRICE, rawName);
            }
        }
        return new ValidationResult(ERR_OK, "");
    }

    public static double toBaseQuantity(double quantity, double conversionFactor) {
        double f = conversionFactor > 0.0 ? conversionFactor : 1.0;
        return round4(quantity * f);
    }

    public static double fromBaseQuantity(double baseQuantity, double conversionFactor) {
        double f = conversionFactor > 0.0 ? conversionFactor : 1.0;
        return round4(baseQuantity / f);
    }

    public static double calculateBaseUnitCost(double packagingUnitCost, double conversionFactor) {
        if (packagingUnitCost <= 0.0) return 0.0;
        double f = conversionFactor > 0.0 ? conversionFactor : 1.0;
        return round4(packagingUnitCost / f);
    }

    public static double suggestUnitPrice(double basePrice, double conversionFactor) {
        if (basePrice <= 0.0) return 0.0;
        double f = conversionFactor > 0.0 ? conversionFactor : 1.0;
        return round2(basePrice * f);
    }

    /**
     * يحوّل الرصيد المخزّن بالوحدة الأساسية إلى عرض ذكي مقروء للتاجر
     * مثال: 237 حبة مع (كرتون = 24) -> "9 كرتون + 21 حبة".
     */
    public static String formatSmartStockBreakdown(double baseQty,
                                                   String baseUnitName,
                                                   List<UnitSpec> extraUnits) {
        String baseLabel = (baseUnitName != null && !baseUnitName.trim().isEmpty())
                ? baseUnitName.trim() : "";
        if (Math.abs(baseQty) < 0.0005) {
            return baseLabel.isEmpty() ? "0" : ("0 " + baseLabel);
        }

        boolean negative = baseQty < 0.0;
        double remaining = Math.abs(baseQty);

        List<UnitSpec> sorted = new ArrayList<>();
        if (extraUnits != null) {
            for (UnitSpec u : extraUnits) {
                if (u != null && u.name != null && !u.name.trim().isEmpty() && u.factor > 1.0 + EPS) {
                    sorted.add(u);
                }
            }
        }
        Collections.sort(sorted, (a, b) -> Double.compare(b.factor, a.factor));

        List<String> parts = new ArrayList<>();
        for (UnitSpec u : sorted) {
            long whole = (long) Math.floor((remaining + EPS) / u.factor);
            if (whole > 0) {
                parts.add(whole + " " + u.name.trim());
                remaining = round4(remaining - (whole * u.factor));
                if (remaining < 0.0005) remaining = 0.0;
            }
        }

        if (remaining >= 0.0005 || parts.isEmpty()) {
            String qtyStr = formatQty(remaining);
            parts.add(baseLabel.isEmpty() ? qtyStr : (qtyStr + " " + baseLabel));
        }

        String joined = joinWithPlus(parts);
        if (negative) {
            return parts.size() > 1 ? ("-(" + joined + ")") : ("-" + joined);
        }
        return joined;
    }

    public static String formatQty(double val) {
        double rounded = Math.rint(val);
        if (Math.abs(val - rounded) < 0.001) {
            return String.format(Locale.US, "%d", Math.round(rounded));
        }
        return String.format(Locale.US, "%.2f", val);
    }

    private static String joinWithPlus(List<String> parts) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) sb.append(" + ");
            sb.append(parts.get(i));
        }
        return sb.toString();
    }

    private static String normalizeKey(String raw) {
        return raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
    }

    private static double round2(double val) {
        return Math.round(val * 100.0) / 100.0;
    }

    private static double round4(double val) {
        return Math.round(val * 10000.0) / 10000.0;
    }
}
