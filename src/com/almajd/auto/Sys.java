package com.almajd.auto;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.wifi.WifiInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.app.KeyguardManager;
import android.os.PowerManager;
import android.provider.Settings;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.UUID;

/** Storage, environment snapshot, firing pipeline and time scheduling. */
final class Store {
    static final String PREF = "mjd_auto";
    private static Store I;
    private final SharedPreferences sp;
    private List<Rule> rules;
    private final List<Runnable> listeners = new ArrayList<Runnable>();

    private Store(Context c) {
        sp = c.getApplicationContext().getSharedPreferences(PREF, Context.MODE_PRIVATE);
        rules = RuleCodec.decodeRules(sp.getString("rules", "[]"));
    }

    static synchronized Store get(Context c) {
        if (I == null) I = new Store(c);
        return I;
    }

    List<Rule> rules() {
        return rules;
    }

    int enabledCount() {
        int n = 0;
        for (Rule r : rules) if (r.enabled) n++;
        return n;
    }

    Rule byId(String id) {
        if (id == null) return null;
        for (Rule r : rules) if (id.equals(r.id)) return r;
        return null;
    }

    boolean hasRecipe(String id) {
        return byId(id) != null;
    }

    /** Recipes that ship enabled on first launch, so the app is useful out of the box. */
    static final String[] SEED = {
            "rc_charger_silent", "rc_charger_normal", "rc_battery_save", "rc_battery_full",
            "rc_night_dnd", "rc_morning_reset", "rc_screen_off_silent", "rc_call_end_restore",
            "rc_boot_ready", "rc_wifi_off_data",
    };

    boolean seeded() {
        return sp.getBoolean("seeded", false);
    }

    void ensureSeeded(Context c) {
        if (seeded()) return;
        if (rules.isEmpty()) {
            int added = 0;
            for (String id : SEED) {
                for (Rule r : Recipes.all()) {
                    if (!r.id.equals(id)) continue;
                    Rule copy = RuleCodec.decRule(RuleCodec.encRule(r));
                    copy.id = "";
                    copy.enabled = true;
                    rules.add(copy);
                    added++;
                    break;
                }
            }
            persist();
            if (added > 0) {
                List<String> line = new ArrayList<String>();
                line.add("اتحمّلت " + added + " أوامر جاهزة وشغالة. تقدر تعدّل أو توقف أي أمر.");
                LogStore.add(c, "أتمتة المجد جاهزة", true, line);
            }
        }
        sp.edit().putBoolean("seeded", true).apply();
    }

    void add(Rule r) {
        if (r.id == null || r.id.length() == 0) r.id = "r_" + UUID.randomUUID().toString().substring(0, 8);
        rules.add(r);
        persist();
    }

    void persist() {
        sp.edit().putString("rules", RuleCodec.encodeRules(rules)).apply();
        notifyListeners();
    }

    void remove(String id) {
        for (int i = 0; i < rules.size(); i++) {
            if (rules.get(i).id.equals(id)) {
                rules.remove(i);
                break;
            }
        }
        persist();
    }

    void touch(Rule r) {
        r.lastRun = System.currentTimeMillis();
        r.runCount = r.runCount + 1;
        persist();
    }

    boolean masterOn() {
        return sp.getBoolean("master", true);
    }

    void setMasterOn(boolean on) {
        sp.edit().putBoolean("master", on).apply();
    }

    void addListener(Runnable r) {
        if (!listeners.contains(r)) listeners.add(r);
    }

    void removeListener(Runnable r) {
        listeners.remove(r);
    }

    void notifyListeners() {
        for (Runnable r : new ArrayList<Runnable>(listeners)) {
            try {
                r.run();
            } catch (Throwable ignored) {
            }
        }
    }
}

final class LogStore {
    static class Entry {
        long ts;
        String ruleName = "";
        boolean ok = true;
        List<String> lines = new ArrayList<String>();
    }

    private static List<Entry> cache;
    private static final int MAX = 250;

    private LogStore() {
    }

    static synchronized List<Entry> all(Context c) {
        if (cache == null) load(c);
        return cache;
    }

    private static void load(Context c) {
        cache = new ArrayList<Entry>();
        SharedPreferences sp = c.getApplicationContext().getSharedPreferences(Store.PREF, Context.MODE_PRIVATE);
        String raw = sp.getString("log", "[]");
        try {
            JSONArray a = new JSONArray(raw);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o == null) continue;
                Entry e = new Entry();
                e.ts = o.optLong("ts", 0);
                e.ruleName = o.optString("name", "");
                e.ok = o.optBoolean("ok", true);
                JSONArray ls = o.optJSONArray("lines");
                if (ls != null) for (int j = 0; j < ls.length(); j++) e.lines.add(ls.optString(j, ""));
                cache.add(e);
            }
        } catch (Throwable ignored) {
        }
    }

    static synchronized void add(Context c, String ruleName, boolean ok, List<String> lines) {
        if (cache == null) load(c);
        Entry e = new Entry();
        e.ts = System.currentTimeMillis();
        e.ruleName = ruleName;
        e.ok = ok;
        e.lines = lines;
        cache.add(0, e);
        while (cache.size() > MAX) cache.remove(cache.size() - 1);
        save(c);
    }

    static synchronized void clear(Context c) {
        cache = new ArrayList<Entry>();
        save(c);
    }

    private static void save(Context c) {
        JSONArray a = new JSONArray();
        for (Entry e : cache) {
            JSONObject o = new JSONObject();
            try {
                o.put("ts", e.ts);
                o.put("name", e.ruleName);
                o.put("ok", e.ok);
                JSONArray ls = new JSONArray();
                for (String s : e.lines) ls.put(s);
                o.put("lines", ls);
            } catch (Throwable ignored) {
            }
            a.put(o);
        }
        c.getApplicationContext().getSharedPreferences(Store.PREF, Context.MODE_PRIVATE)
                .edit().putString("log", a.toString()).apply();
    }
}

final class Phone {
    private Phone() {
    }

    static Env snapshot(Context c) {
        Env e = new Env();
        try {
            Intent b = c.registerReceiver(null, new android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (b != null) {
                int lvl = b.getIntExtra("level", -1);
                int scale = b.getIntExtra("scale", 100);
                if (lvl >= 0 && scale > 0) e.battery = Math.round(lvl * 100f / scale);
                int st = b.getIntExtra("status", -1);
                e.charging = st == android.os.BatteryManager.BATTERY_STATUS_CHARGING
                        || st == android.os.BatteryManager.BATTERY_STATUS_FULL;
            }
        } catch (Throwable ignored) {
        }
        try {
            KeyguardManager km = (KeyguardManager) c.getSystemService(Context.KEYGUARD_SERVICE);
            e.screenLocked = km != null && km.isKeyguardLocked();
        } catch (Throwable ignored) {
        }
        String ssid = currentSsid(c);
        e.ssid = ssid;
        e.hasSsid = ssid.length() > 0;
        Calendar cal = Calendar.getInstance();
        e.hour = cal.get(Calendar.HOUR_OF_DAY);
        e.minute = cal.get(Calendar.MINUTE);
        e.dayOfWeek = cal.get(Calendar.DAY_OF_WEEK);
        return e;
    }

    /** Connected Wi-Fi name, or "" when unknown (needs the location permission on Android 8+). */
    static String currentSsid(Context c) {
        try {
            WifiManager wm = (WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return "";
            WifiInfo wi = wm.getConnectionInfo();
            if (wi == null) return "";
            String s = wi.getSSID();
            if (s == null) return "";
            s = s.trim();
            if (s.startsWith("\"") && s.endsWith("\"") && s.length() > 1) s = s.substring(1, s.length() - 1);
            if (s.equals("<unknown ssid>") || s.equals("0x")) return "";
            return s;
        } catch (Throwable t) {
            return "";
        }
    }

    static boolean screenOn(Context c) {
        try {
            PowerManager pm = (PowerManager) c.getSystemService(Context.POWER_SERVICE);
            return pm != null && pm.isInteractive();
        } catch (Throwable t) {
            return true;
        }
    }

    static boolean canWriteSettings(Context c) {
        if (Build.VERSION.SDK_INT < 23) return true;
        return Settings.System.canWrite(c);
    }

    static boolean hasUsageAccess(Context c) {
        try {
            android.app.AppOpsManager ops = (android.app.AppOpsManager) c.getSystemService(Context.APP_OPS_SERVICE);
            int mode = ops.checkOpNoThrow(android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(), c.getPackageName());
            return mode == android.app.AppOpsManager.MODE_ALLOWED;
        } catch (Throwable t) {
            return false;
        }
    }
}

final class Firing {
    private Firing() {
    }

    static void dispatch(Context ctx, Ev ev) {
        try {
            if (!Store.get(ctx).masterOn()) return;
            Env env = Phone.snapshot(ctx);
            for (Rule r : Store.get(ctx).rules()) {
                if (!Engine.triggerFires(r, ev, env)) continue;
                if (!Engine.constraintsPass(r, env)) {
                    LogStore.add(ctx, r.name, false,
                            one("المُشغّل حصل، بس الشروط مش متحققة — الأمر ما اشتغلش"));
                    continue;
                }
                execute(ctx, r, env);
            }
        } catch (Throwable t) {
            LogStore.add(ctx, "خطأ داخلي", false, one("توقف الأمر: " + t.getClass().getSimpleName()));
        }
    }

    static void runOne(Context ctx, Rule r) {
        execute(ctx, r, Phone.snapshot(ctx));
    }

    private static void execute(Context ctx, Rule r, Env env) {
        if (!r.enabled) return;
        if (!Engine.constraintsPass(r, env)) {
            LogStore.add(ctx, r.name, false, one("الشروط مش متحققة دلوقتي — الأمر ما اشتغلش"));
            return;
        }
        List<String> lines = new ArrayList<String>();
        boolean ok = true;
        for (Node a : r.actions) {
            String res;
            try {
                res = Runner.run(ctx, a);
            } catch (Throwable t) {
                res = "فشل: " + t.getClass().getSimpleName();
            }
            if (!"تم".equals(res)) ok = false;
            lines.add(Specs.describe(a) + " ← " + res);
        }
        if (lines.isEmpty()) lines.add("الأمر مفيهوش إجراءات");
        LogStore.add(ctx, r.name, ok, lines);
        Store.get(ctx).touch(r);
    }

    static List<String> one(String s) {
        List<String> l = new ArrayList<String>();
        l.add(s);
        return l;
    }
}

final class AlarmScheduler {
    private AlarmScheduler() {
    }

    static void rescheduleAll(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        for (Rule r : Store.get(c).rules()) {
            PendingIntent pi = pi(c, r.id);
            am.cancel(pi);
            if (!r.enabled) continue;
            long when = nextFire(r);
            if (when <= 0) continue;
            try {
                if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
                } else {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, pi);
                }
            } catch (Throwable t) {
                try {
                    am.set(AlarmManager.RTC_WAKEUP, when, pi);
                } catch (Throwable ignored) {
                }
            }
        }
    }

    static long nextFire(Rule r) {
        long best = -1;
        for (Node t : r.triggers) {
            if (!t.type.equals("time")) continue;
            int m = TimeUtil.parseMinutes(t.get("time"));
            if (m < 0) continue;
            String days = t.get("days");
            Calendar now = Calendar.getInstance();
            for (int add = 0; add < 8; add++) {
                Calendar cand = (Calendar) now.clone();
                cand.add(Calendar.DAY_OF_YEAR, add);
                cand.set(Calendar.HOUR_OF_DAY, m / 60);
                cand.set(Calendar.MINUTE, m % 60);
                cand.set(Calendar.SECOND, 0);
                cand.set(Calendar.MILLISECOND, 0);
                if (cand.getTimeInMillis() <= System.currentTimeMillis() + 2000) continue;
                if (!TimeUtil.dayIn(days, cand.get(Calendar.DAY_OF_WEEK))) continue;
                long w = cand.getTimeInMillis();
                if (best < 0 || w < best) best = w;
                break;
            }
        }
        return best;
    }

    static PendingIntent pi(Context c, String ruleId) {
        Intent i = new Intent(c, AlarmReceiver.class);
        i.setAction("com.almajd.auto.TIME");
        i.putExtra("ruleId", ruleId);
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return PendingIntent.getBroadcast(c, ruleId == null ? 0 : ruleId.hashCode(), i, flags);
    }
}
