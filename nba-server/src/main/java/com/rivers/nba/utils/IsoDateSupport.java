package com.rivers.nba.utils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * ISO 日期/时间显式校验解析（不依赖异常控制流程）。
 */
public final class IsoDateSupport {

    private static final Pattern DATE = Pattern.compile("^(\\d{4})-(\\d{2})-(\\d{2})$");

    private static final Pattern DATE_TIME = Pattern.compile(
            "^(\\d{4})-(\\d{2})-(\\d{2})T(\\d{2}):(\\d{2})(?::(\\d{2})(?:\\.(\\d{1,9}))?)?"
                    + "(Z|([+-])(\\d{2}):?(\\d{2}))$");

    private static final int[] DAYS_OF_MONTH = {31, 28, 31, 30, 31, 30, 31, 31, 30, 31, 30, 31};

    private IsoDateSupport() {
    }

    public static Optional<LocalDate> parseLocalDate(String value) {
        if (value == null) {
            return Optional.empty();
        }
        Matcher matcher = DATE.matcher(value.trim());
        if (!matcher.matches()) {
            return Optional.empty();
        }
        return buildDate(Integer.parseInt(matcher.group(1)),
                Integer.parseInt(matcher.group(2)),
                Integer.parseInt(matcher.group(3)));
    }

    public static Optional<OffsetDateTime> parseOffsetDateTime(String value) {
        if (value == null) {
            return Optional.empty();
        }
        Matcher matcher = DATE_TIME.matcher(value.trim());
        if (!matcher.matches()) {
            return Optional.empty();
        }
        Optional<LocalDate> date = buildDate(Integer.parseInt(matcher.group(1)),
                Integer.parseInt(matcher.group(2)),
                Integer.parseInt(matcher.group(3)));
        int hour = Integer.parseInt(matcher.group(4));
        int minute = Integer.parseInt(matcher.group(5));
        int second = matcher.group(6) == null ? 0 : Integer.parseInt(matcher.group(6));
        if (date.isEmpty() || hour > 23 || minute > 59 || second > 59) {
            return Optional.empty();
        }
        int nano = parseNano(matcher.group(7));
        Optional<ZoneOffset> offset = parseOffset(matcher.group(8), matcher.group(9),
                matcher.group(10), matcher.group(11));
        if (offset.isEmpty()) {
            return Optional.empty();
        }
        LocalDateTime local = LocalDateTime.of(date.get(),
                LocalTime.of(hour, minute, second, nano));
        return Optional.of(OffsetDateTime.of(local, offset.get()));
    }

    private static Optional<LocalDate> buildDate(int year, int month, int day) {
        if (month < 1 || month > 12) {
            return Optional.empty();
        }
        int maxDay = DAYS_OF_MONTH[month - 1];
        if (month == 2 && isLeapYear(year)) {
            maxDay = 29;
        }
        if (day < 1 || day > maxDay) {
            return Optional.empty();
        }
        return Optional.of(LocalDate.of(year, month, day));
    }

    private static boolean isLeapYear(int year) {
        return (year % 4 == 0 && year % 100 != 0) || year % 400 == 0;
    }

    private static int parseNano(String fraction) {
        if (fraction == null || fraction.isEmpty()) {
            return 0;
        }
        StringBuilder normalized = new StringBuilder(fraction);
        while (normalized.length() < 9) {
            normalized.append('0');
        }
        return Integer.parseInt(normalized.toString());
    }

    private static Optional<ZoneOffset> parseOffset(String raw, String sign,
                                                    String hourText, String minuteText) {
        if ("Z".equals(raw)) {
            return Optional.of(ZoneOffset.UTC);
        }
        int hours = Integer.parseInt(hourText);
        int minutes = Integer.parseInt(minuteText);
        if (hours > 18 || minutes > 59 || (hours == 18 && minutes > 0)) {
            return Optional.empty();
        }
        int totalSeconds = hours * 3600 + minutes * 60;
        if ("-".equals(sign)) {
            totalSeconds = -totalSeconds;
        }
        return Optional.of(ZoneOffset.ofTotalSeconds(totalSeconds));
    }
}
