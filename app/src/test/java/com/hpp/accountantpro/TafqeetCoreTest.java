package com.hpp.accountantpro;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.hpp.accountantpro.utils.TafqeetCore;
import com.hpp.accountantpro.utils.TafqeetWords;
import org.junit.Test;

/** P3-7: اختبار وحدة لنواة التفقيط في كل الأنماط المدعومة. */
public class TafqeetCoreTest {

    private static TafqeetWords arabic() {
        TafqeetWords w = new TafqeetWords();
        w.mode = "arabic";
        w.join = "\u0648";
        w.andWord = "\u0648";
        w.minus = "\u0633\u0627\u0644\u0628 ";
        w.zero = "\u0635\u0641\u0631";
        w.onlySuffix = "\u0644\u0627 \u063a\u064a\u0631";
        w.ones = new String[]{"", "\u0648\u0627\u062d\u062f", "\u0627\u062b\u0646\u0627\u0646", "\u062b\u0644\u0627\u062b\u0629",
                "\u0623\u0631\u0628\u0639\u0629", "\u062e\u0645\u0633\u0629", "\u0633\u062a\u0629", "\u0633\u0628\u0639\u0629",
                "\u062b\u0645\u0627\u0646\u064a\u0629", "\u062a\u0633\u0639\u0629", "\u0639\u0634\u0631\u0629",
                "\u0623\u062d\u062f \u0639\u0634\u0631", "\u0627\u062b\u0646\u0627 \u0639\u0634\u0631", "\u062b\u0644\u0627\u062b\u0629 \u0639\u0634\u0631",
                "\u0623\u0631\u0628\u0639\u0629 \u0639\u0634\u0631", "\u062e\u0645\u0633\u0629 \u0639\u0634\u0631", "\u0633\u062a\u0629 \u0639\u0634\u0631",
                "\u0633\u0628\u0639\u0629 \u0639\u0634\u0631", "\u062b\u0645\u0627\u0646\u064a\u0629 \u0639\u0634\u0631", "\u062a\u0633\u0639\u0629 \u0639\u0634\u0631"};
        w.tens = new String[]{"", "", "\u0639\u0634\u0631\u0648\u0646", "\u062b\u0644\u0627\u062b\u0648\u0646", "\u0623\u0631\u0628\u0639\u0648\u0646",
                "\u062e\u0645\u0633\u0648\u0646", "\u0633\u062a\u0648\u0646", "\u0633\u0628\u0639\u0648\u0646", "\u062b\u0645\u0627\u0646\u0648\u0646", "\u062a\u0633\u0639\u0648\u0646"};
        w.hundreds = new String[]{"", "\u0645\u0627\u0626\u0629", "\u0645\u0626\u062a\u0627\u0646", "\u062b\u0644\u0627\u062b\u0645\u0627\u0626\u0629",
                "\u0623\u0631\u0628\u0639\u0645\u0627\u0626\u0629", "\u062e\u0645\u0633\u0645\u0627\u0626\u0629", "\u0633\u062a\u0645\u0627\u0626\u0629",
                "\u0633\u0628\u0639\u0645\u0627\u0626\u0629", "\u062b\u0645\u0627\u0646\u0645\u0627\u0626\u0629", "\u062a\u0633\u0639\u0645\u0627\u0626\u0629"};
        w.scales = new String[]{"", "\u0623\u0644\u0641", "\u0645\u0644\u064a\u0648\u0646", "\u0645\u0644\u064a\u0627\u0631"};
        w.scalesDual = new String[]{"", "\u0623\u0644\u0641\u0627\u0646", "\u0645\u0644\u064a\u0648\u0646\u0627\u0646", "\u0645\u0644\u064a\u0627\u0631\u0627\u0646"};
        w.scalesPlural = new String[]{"", "\u0622\u0644\u0627\u0641", "\u0645\u0644\u0627\u064a\u064a\u0646", "\u0645\u0644\u064a\u0627\u0631\u0627\u062a"};
        w.cjkUnits = new String[]{"", "", "", ""};
        w.currency = new String[]{"\u0631\u064a\u0627\u0644", "\u0631\u064a\u0627\u0644\u0627\u0646", "\u0631\u064a\u0627\u0644\u0627\u062a",
                "\u0647\u0644\u0644\u0629", "\u0647\u0644\u0644\u062a\u0627\u0646", "\u0647\u0644\u0644\u0627\u062a"};
        return w;
    }

    private static TafqeetWords english() {
        TafqeetWords w = new TafqeetWords();
        w.mode = "latin";
        w.join = "";
        w.andWord = "and";
        w.minus = "Minus ";
        w.zero = "Zero";
        w.onlySuffix = "only";
        w.ones = new String[]{"", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten",
                "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen", "Seventeen", "Eighteen", "Nineteen"};
        w.tens = new String[]{"", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"};
        w.hundreds = new String[]{"", "One Hundred", "Two Hundred", "Three Hundred", "Four Hundred", "Five Hundred",
                "Six Hundred", "Seven Hundred", "Eight Hundred", "Nine Hundred"};
        w.scales = new String[]{"", "Thousand", "Million", "Billion"};
        w.currency = new String[]{"Riyal", "Riyal", "Riyals", "Halala", "Halala", "Halalas"};
        return w;
    }

    private static TafqeetWords chinese() {
        TafqeetWords w = new TafqeetWords();
        w.mode = "cjk";
        w.join = "";
        w.andWord = "";
        w.minus = "-";
        w.zero = "\u96f6";
        w.onlySuffix = "";
        w.ones = new String[]{"\u96f6", "\u4e00", "\u4e8c", "\u4e09", "\u56db", "\u4e94", "\u516d", "\u4e03", "\u516b", "\u4e5d", "\u5341",
                "\u5341\u4e00", "\u5341\u4e8c", "\u5341\u4e09", "\u5341\u56db", "\u5341\u4e94", "\u5341\u516d", "\u5341\u4e03", "\u5341\u516b", "\u5341\u4e5d"};
        w.tens = new String[]{"", "", "\u4e8c\u5341", "\u4e09\u5341", "\u56db\u5341", "\u4e94\u5341", "\u516d\u5341", "\u4e03\u5341", "\u516b\u5341", "\u4e5d\u5341"};
        w.hundreds = new String[]{"", "\u4e00\u767e", "\u4e8c\u767e", "\u4e09\u767e", "\u56db\u767e", "\u4e94\u767e", "\u516d\u767e", "\u4e03\u767e", "\u516b\u767e", "\u4e5d\u767e"};
        w.scales = new String[]{"", "\u4e07", "\u4ebf", "\u5146"};
        w.cjkUnits = new String[]{"", "\u5341", "\u767e", "\u5343"};
        w.currency = new String[]{"\u91cc\u4e9a\u5c14", "\u91cc\u4e9a\u5c14", "\u91cc\u4e9a\u5c14",
                "\u54c8\u62c9\u62c9", "\u54c8\u62c9\u62c9", "\u54c8\u62c9\u62c9"};
        return w;
    }

    @Test
    public void arabicThousandAndFraction() {
        String out = TafqeetCore.toWords(arabic(), 1234.5);
        assertTrue(out.contains("\u0623\u0644\u0641"));
        assertTrue(out.contains("\u0645\u0626\u062a\u0627\u0646"));
        assertTrue(out.contains("\u062e\u0645\u0633\u0648\u0646"));
        assertTrue(out.contains("\u0647\u0644\u0644\u0629"));
        assertTrue(out.endsWith("\u0644\u0627 \u063a\u064a\u0631"));
        assertFalse("no hard-coded english connector", out.contains("and"));
    }

    @Test
    public void englishHasNoArabicJoinerButHasAnd() {
        String out = TafqeetCore.toWords(english(), 1234.5);
        assertTrue(out.contains("One Thousand"));
        assertTrue(out.contains("Thirty"));
        assertTrue(out.contains("and"));
        assertTrue(out.contains("Halala"));
        assertTrue(out.contains("only"));
    }

    @Test
    public void chineseUsesCjkUnitsWithoutConnector() {
        String out = TafqeetCore.toWords(chinese(), 1234.0);
        assertTrue(out.contains("\u4e00\u5343"));
        assertTrue(out.contains("\u4e09\u5341"));
        assertFalse("no english connector in chinese", out.contains("and"));
        assertTrue(TafqeetCore.toWords(chinese(), 20000.0).contains("\u4e07"));
    }

    @Test
    public void zeroAndNegative() {
        assertTrue(TafqeetCore.toWords(arabic(), 0.0).contains("\u0635\u0641\u0631"));
        assertTrue(TafqeetCore.toWords(english(), -1500.0).startsWith("Minus"));
    }

    @Test
    public void hugeAndEmptyWordSetsDoNotCrash() {
        assertFalse(TafqeetCore.toWords(arabic(), 1.0e15).isEmpty());
        assertNotNull(TafqeetCore.toWords(new TafqeetWords(), 1000.25));
        assertEquals("", TafqeetCore.toWords(null, 1.0));
    }
}
