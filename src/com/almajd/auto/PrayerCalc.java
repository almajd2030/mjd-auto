package com.almajd.auto;

import java.util.Calendar;
import java.util.TimeZone;

/**
 * Prayer times computed on the phone, with no internet: standard solar position
 * formulas (the PrayTimes method) for a given latitude/longitude and calculation
 * method. Defaults to Tanta, Egypt, Egyptian General Authority of Survey.
 */
final class PrayerCalc {
    static final int FAJR = 0;
    static final int DHUHR = 1;
    static final int ASR = 2;
    static final int MAGHRIB = 3;
    static final int ISHA = 4;

    static final String[] KEYS = {"fajr", "dhuhr", "asr", "maghrib", "isha"};
    static final String[] NAMES = {"الفجر", "الظهر", "العصر", "المغرب", "العشاء"};

    // methods: {name, fajrAngle, ishaAngle (0 = minutes after maghrib), maghribMinutes}
    static final String[] METHOD_NAMES = {
            "الهيئة المصرية العامة للمساحة", "رابطة العالم الإسلامي", "أم القرى", "كراتشي"
    };
    static final double[][] METHODS = {
            {19.5, 17.5, 0},
            {18.0, 17.0, 0},
            {18.5, 0, 90},
            {18.0, 18.0, 0},
    };

    static final String[] CITY_NAMES = {"طنطا", "القاهرة", "الإسكندرية", "المنصورة", "أسيوط", "أسوان"};
    static final double[][] CITY_COORDS = {
            {30.7894, 31.0019},
            {30.0444, 31.2357},
            {31.2001, 29.9187},
            {31.0409, 31.3785},
            {27.1809, 31.1837},
            {24.0889, 32.8998},
    };

    private PrayerCalc() {
    }

    static double sin(double d) {
        return Math.sin(Math.toRadians(d));
    }

    static double cos(double d) {
        return Math.cos(Math.toRadians(d));
    }

    static double tan(double d) {
        return Math.tan(Math.toRadians(d));
    }

    static double arccos(double x) {
        return Math.toDegrees(Math.acos(Math.max(-1, Math.min(1, x))));
    }

    static double arctan2(double y, double x) {
        return Math.toDegrees(Math.atan2(y, x));
    }

    static double arcsin(double x) {
        return Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, x))));
    }

    static double arccot(double x) {
        return Math.toDegrees(Math.atan(1.0 / x));
    }

    static double fixAngle(double a) {
        a = a - 360.0 * Math.floor(a / 360.0);
        return a < 0 ? a + 360.0 : a;
    }

    static double fixHour(double a) {
        a = a - 24.0 * Math.floor(a / 24.0);
        return a < 0 ? a + 24.0 : a;
    }

    static double julian(int year, int month, int day) {
        int y = year;
        int m = month;
        if (m <= 2) {
            y -= 1;
            m += 12;
        }
        double a = Math.floor(y / 100.0);
        double b = 2 - a + Math.floor(a / 4);
        return Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + day + b - 1524.5;
    }

    /** declination (degrees) and equation of time (hours) for a julian day. */
    static double[] sunPosition(double jd) {
        double d = jd - 2451545.0;
        double g = fixAngle(357.529 + 0.98560028 * d);
        double q = fixAngle(280.459 + 0.98564736 * d);
        double l = fixAngle(q + 1.915 * sin(g) + 0.020 * sin(2 * g));
        double e = 23.439 - 0.00000036 * d;
        double ra = fixHour(arctan2(cos(e) * sin(l), cos(l)) / 15.0);
        double decl = arcsin(sin(e) * sin(l));
        double eqt = q / 15.0 - ra;
        if (eqt > 12) eqt -= 24;
        if (eqt < -12) eqt += 24;
        return new double[]{decl, eqt};
    }

    static double midDay(double jd) {
        return fixHour(12 - sunPosition(jd)[1]);
    }

    static double sunAngleTime(double angle, double jd, double lat, boolean beforeNoon) {
        double decl = sunPosition(jd)[0];
        double noon = midDay(jd);
        double cosArg = (-sin(angle) - sin(decl) * sin(lat)) / (cos(decl) * cos(lat));
        if (cosArg < -1 || cosArg > 1) return Double.NaN;
        double t = arccos(cosArg) / 15.0;
        return noon + (beforeNoon ? -t : t);
    }

    static double asrTime(double factor, double jd, double lat) {
        double decl = sunPosition(jd)[0];
        double angle = -arccot(factor + tan(Math.abs(lat - decl)));
        return sunAngleTime(angle, jd, lat, false);
    }

    /**
     * Prayer times for a date, in minutes from local midnight.
     * @return int[5] fajr, dhuhr, asr, maghrib, isha (local time)
     */
    static int[] times(int year, int month, int day, double lat, double lon, int method) {
        double[] m = METHODS[Math.max(0, Math.min(METHODS.length - 1, method))];
        double fajrAngle = m[0];
        double ishaAngle = m[1];
        double ishaMinutes = m[2];

        double jd = julian(year, month, day);
        double shift = lon / 15.0;
        double dhuhrUtc = midDay(jd) - shift;
        double fajrUtc = sunAngleTime(fajrAngle, jd, lat, true) - shift;
        double asrUtc = asrTime(1, jd, lat) - shift;
        double sunsetUtc = sunAngleTime(0.833, jd, lat, false) - shift;
        double ishaUtc = (ishaAngle > 0 ? sunAngleTime(ishaAngle, jd, lat, false) - shift
                : sunsetUtc + ishaMinutes / 60.0);

        return new int[]{
                toLocalMinutes(year, month, day, fajrUtc),
                toLocalMinutes(year, month, day, dhuhrUtc),
                toLocalMinutes(year, month, day, asrUtc),
                toLocalMinutes(year, month, day, sunsetUtc),
                toLocalMinutes(year, month, day, ishaUtc),
        };
    }

    static int toLocalMinutes(int year, int month, int day, double utcHours) {
        if (Double.isNaN(utcHours)) return -1;
        Calendar utc = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utc.clear();
        utc.set(year, month - 1, day, 0, 0, 0);
        utc.add(Calendar.MINUTE, (int) Math.round(utcHours * 60));
        Calendar local = Calendar.getInstance();
        local.setTimeInMillis(utc.getTimeInMillis());
        return local.get(Calendar.HOUR_OF_DAY) * 60 + local.get(Calendar.MINUTE);
    }

    static int[] today(double lat, double lon, int method) {
        Calendar c = Calendar.getInstance();
        return times(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1,
                c.get(Calendar.DAY_OF_MONTH), lat, lon, method);
    }

    /** "05:22" */
    static String hhmm(int minutes) {
        if (minutes < 0) return "--:--";
        return TimeUtil.two((minutes / 60) % 24) + ":" + TimeUtil.two(minutes % 60);
    }

    static String nameOf(String key) {
        for (int i = 0; i < KEYS.length; i++) if (KEYS[i].equals(key)) return NAMES[i];
        return "الصلاة";
    }

    /** Minutes from now until the next occurrence of this prayer, or -1. */
    static int minutesUntil(String key, double lat, double lon, int method) {
        int idx = 0;
        for (int i = 0; i < KEYS.length; i++) if (KEYS[i].equals(key)) idx = i;
        Calendar now = Calendar.getInstance();
        int nowMin = now.get(Calendar.HOUR_OF_DAY) * 60 + now.get(Calendar.MINUTE);
        int[] t = today(lat, lon, method);
        int target = t[idx];
        if (target < 0) return -1;
        if (target >= nowMin) return target - nowMin;
        return (24 * 60 - nowMin) + target;
    }
}
