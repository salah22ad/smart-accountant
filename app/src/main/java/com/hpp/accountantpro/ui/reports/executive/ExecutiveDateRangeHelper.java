package com.hpp.accountantpro.ui.reports.executive;

import androidx.annotation.NonNull;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public final class ExecutiveDateRangeHelper {

    public static class Bucket {
        public final String label;
        public final long startMs;
        public final long endMs;

        public Bucket(String label, long startMs, long endMs) {
            this.label = label;
            this.startMs = startMs;
            this.endMs = endMs;
        }
    }

    private ExecutiveDateRangeHelper() {}

    public static long[] computeRange(@NonNull ExecutiveReportModels.DatePreset preset) {
        Calendar start = Calendar.getInstance();
        Calendar end = Calendar.getInstance();
        end.set(Calendar.HOUR_OF_DAY, 23);
        end.set(Calendar.MINUTE, 59);
        end.set(Calendar.SECOND, 59);
        end.set(Calendar.MILLISECOND, 999);

        if (preset == ExecutiveReportModels.DatePreset.ALL_TIME) {
            return new long[]{0L, end.getTimeInMillis()};
        }

        start.set(Calendar.HOUR_OF_DAY, 0);
        start.set(Calendar.MINUTE, 0);
        start.set(Calendar.SECOND, 0);
        start.set(Calendar.MILLISECOND, 0);

        switch (preset) {
            case TODAY:
                break;
            case THIS_WEEK:
                int firstDay = start.getFirstDayOfWeek();
                int guard = 0;
                while (start.get(Calendar.DAY_OF_WEEK) != firstDay && guard < 7) {
                    start.add(Calendar.DAY_OF_YEAR, -1);
                    guard++;
                }
                break;
            case THIS_MONTH:
                start.set(Calendar.DAY_OF_MONTH, 1);
                end.set(Calendar.DAY_OF_MONTH, end.getActualMaximum(Calendar.DAY_OF_MONTH));
                break;
            case THIS_YEAR:
            case CUSTOM:
            default:
                start.set(Calendar.MONTH, Calendar.JANUARY);
                start.set(Calendar.DAY_OF_MONTH, 1);
                end.set(Calendar.MONTH, Calendar.DECEMBER);
                end.set(Calendar.DAY_OF_MONTH, 31);
                break;
        }
        return new long[]{start.getTimeInMillis(), end.getTimeInMillis()};
    }

    public static long utcPickerDayToLocalMillis(long utcMillis, boolean endOfDay) {
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.setTimeInMillis(utcMillis);
        Calendar local = Calendar.getInstance();
        local.set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH),
                endOfDay ? 23 : 0, endOfDay ? 59 : 0, endOfDay ? 59 : 0);
        local.set(Calendar.MILLISECOND, endOfDay ? 999 : 0);
        return local.getTimeInMillis();
    }

    public static long localMillisToUtcPickerDay(long localMillis) {
        Calendar local = Calendar.getInstance();
        local.setTimeInMillis(Math.max(localMillis, 0L));
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH));
        return utc.getTimeInMillis();
    }

    @NonNull
    public static String formatDate(long ts) {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date(ts));
    }

    @NonNull
    public static String formatRange(long startMs, long endMs) {
        SimpleDateFormat sdf = new SimpleDateFormat("dd/MM/yyyy", Locale.US);
        if (startMs <= 0L) {
            return sdf.format(new Date(endMs));
        }
        String sStr = sdf.format(new Date(startMs));
        String eStr = sdf.format(new Date(endMs));
        if (sStr.equals(eStr)) {
            return sStr;
        }
        return sStr + " - " + eStr;
    }

    @NonNull
    public static List<Bucket> buildBuckets(long startMs, long endMs,
                                            @NonNull ExecutiveReportModels.DatePreset preset,
                                            boolean isRtl) {
        List<Bucket> list = new ArrayList<>();
        long effectiveEnd = endMs > 0L ? endMs : System.currentTimeMillis();

        if (preset == ExecutiveReportModels.DatePreset.TODAY) {
            Calendar base = Calendar.getInstance();
            base.setTimeInMillis(startMs > 0L ? startMs : effectiveEnd);
            base.set(Calendar.MINUTE, 0);
            base.set(Calendar.SECOND, 0);
            base.set(Calendar.MILLISECOND, 0);
            int[] hours = {0, 4, 8, 12, 16, 20};
            for (int h : hours) {
                base.set(Calendar.HOUR_OF_DAY, h);
                long bs = base.getTimeInMillis();
                long be = bs + (4L * 3600L * 1000L) - 1L;
                list.add(new Bucket(String.format(Locale.US, "%02d:00", h + 4 <= 24 ? h + 4 : 24), bs, be));
            }
            return list;
        }

        if (preset == ExecutiveReportModels.DatePreset.THIS_YEAR
                || preset == ExecutiveReportModels.DatePreset.ALL_TIME) {
            String[] arMonths = {"يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو",
                    "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر"};
            String[] enMonths = {"Jan", "Feb", "Mar", "Apr", "May", "Jun",
                    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"};
            Calendar ref = Calendar.getInstance();
            ref.setTimeInMillis(effectiveEnd);
            int year = ref.get(Calendar.YEAR);
            for (int m = 0; m < 12; m++) {
                Calendar c1 = Calendar.getInstance();
                c1.set(year, m, 1, 0, 0, 0);
                c1.set(Calendar.MILLISECOND, 0);
                Calendar c2 = Calendar.getInstance();
                c2.set(year, m, c1.getActualMaximum(Calendar.DAY_OF_MONTH), 23, 59, 59);
                c2.set(Calendar.MILLISECOND, 999);
                list.add(new Bucket(isRtl ? arMonths[m] : enMonths[m], c1.getTimeInMillis(), c2.getTimeInMillis()));
            }
            return list;
        }

        if (preset == ExecutiveReportModels.DatePreset.THIS_WEEK) {
            SimpleDateFormat df = new SimpleDateFormat("EEE", isRtl ? new Locale("ar") : Locale.US);
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(startMs);
            for (int i = 0; i < 7; i++) {
                long bs = c.getTimeInMillis();
                long be = bs + (24L * 3600L * 1000L) - 1L;
                list.add(new Bucket(df.format(new Date(bs)), bs, be));
                c.add(Calendar.DAY_OF_YEAR, 1);
            }
            return list;
        }

        if (preset == ExecutiveReportModels.DatePreset.THIS_MONTH) {
            Calendar c = Calendar.getInstance();
            c.setTimeInMillis(startMs);
            int maxDay = c.getActualMaximum(Calendar.DAY_OF_MONTH);
            int[][] ranges = {{1, 7}, {8, 14}, {15, 21}, {22, maxDay}};
            for (int i = 0; i < ranges.length; i++) {
                Calendar c1 = (Calendar) c.clone();
                c1.set(Calendar.DAY_OF_MONTH, ranges[i][0]);
                c1.set(Calendar.HOUR_OF_DAY, 0);
                c1.set(Calendar.MINUTE, 0);
                c1.set(Calendar.SECOND, 0);
                c1.set(Calendar.MILLISECOND, 0);
                Calendar c2 = (Calendar) c.clone();
                c2.set(Calendar.DAY_OF_MONTH, ranges[i][1]);
                c2.set(Calendar.HOUR_OF_DAY, 23);
                c2.set(Calendar.MINUTE, 59);
                c2.set(Calendar.SECOND, 59);
                c2.set(Calendar.MILLISECOND, 999);
                String lbl = isRtl ? ("أسبوع " + (i + 1)) : ("Wk " + (i + 1));
                list.add(new Bucket(lbl, c1.getTimeInMillis(), c2.getTimeInMillis()));
            }
            return list;
        }

        // CUSTOM
        long effStart = startMs > 0L ? startMs : (effectiveEnd - (30L * 24L * 3600L * 1000L));
        long span = Math.max(effectiveEnd - effStart, 1L);
        int count = span <= (2L * 86400_000L) ? 4 : (span <= (14L * 86400_000L) ? 7 : 6);
        long step = span / count;
        SimpleDateFormat shortDf = new SimpleDateFormat("dd/MM", Locale.US);
        for (int i = 0; i < count; i++) {
            long bs = effStart + (i * step);
            long be = (i == count - 1) ? effectiveEnd : (effStart + ((i + 1) * step) - 1L);
            list.add(new Bucket(shortDf.format(new Date(bs)), bs, be));
        }
        return list;
    }
}
