#!/usr/bin/env python3
import re
import sys
from pathlib import Path

ROOT = Path(sys.argv[1]) if len(sys.argv) > 1 else Path("/mnt/sdcard/Projects/smart-accountant")
JAVA = ROOT / "app/src/main/java/com/hpp/accountantpro"

prefs_path = JAVA / "utils/PrefsManager.java"
if prefs_path.exists():
    src = prefs_path.read_text(encoding="utf-8")
    if "KEY_CURRENCY_SUBUNIT" not in src:
        m = re.search(r'(public\s+static\s+final\s+String\s+KEY_[A-Z0-9_]+\s*=\s*"[^"]+";)', src)
        if m:
            insert_at = m.end()
            addition = '\n    public static final String KEY_CURRENCY_SUBUNIT = "currency_subunit";'
            src = src[:insert_at] + addition + src[insert_at:]
            prefs_path.write_text(src, encoding="utf-8")
            print("[UPDATED] PrefsManager.java: added KEY_CURRENCY_SUBUNIT")
        else:
            print("[WARN] PrefsManager.java: could not find KEY_* anchor")
    else:
        print("[OK] PrefsManager.java: KEY_CURRENCY_SUBUNIT already exists")

cm_path = JAVA / "ui/settings/CurrencyManagerBottomSheet.java"
if cm_path.exists():
    src = cm_path.read_text(encoding="utf-8")
    if "resolveArabicUi()" not in src:
        helper = """
    private boolean resolveArabicUi() {
        try {
            android.content.res.Configuration cfg = requireContext().getResources().getConfiguration();
            if (cfg != null && cfg.getLocales() != null && !cfg.getLocales().isEmpty()) {
                String lang = cfg.getLocales().get(0).getLanguage();
                if ("ar".equalsIgnoreCase(lang)) return true;
                if ("en".equalsIgnoreCase(lang)) return false;
            }
        } catch (Exception ignored) {}
        return "ar".equalsIgnoreCase(java.util.Locale.getDefault().getLanguage());
    }
"""
        src_new, n = re.subn(r"(\n\s*private void setupSubunitDropdown\(\))", helper + r"\1", src, count=1)
        if n:
            src_new = re.sub(r"(isArabicUi\s*=\s*)[^;]+;", r"\1resolveArabicUi();", src_new)
            if "setupSubunitDropdown();" in src_new and "isArabicUi = resolveArabicUi();" not in src_new:
                src_new = src_new.replace(
                    "setupSubunitDropdown();",
                    "isArabicUi = resolveArabicUi();\n        setupSubunitDropdown();",
                    1
                )
            cm_path.write_text(src_new, encoding="utf-8")
            print("[UPDATED] CurrencyManagerBottomSheet.java: locale resolution")
    else:
        print("[OK] CurrencyManagerBottomSheet.java: already updated")

ae_path = JAVA / "accounting/AccountingEngine.java"
if ae_path.exists():
    src = ae_path.read_text(encoding="utf-8")
    if "assertFiscalYearOpen" in src:
        print("[WARN] AccountingEngine.java contains assertFiscalYearOpen; revert it if deferred until year closing.")
