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

    /** Recipes that ship enabled on first launch (chosen so none of them fight each other). */
    static final String[] SEED = Recipes.SEED;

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


    /** group -> {ruleId, priority, untilMillis, ruleName} */
    String[] lock(String group) {
        String raw = sp.getString("locks", "{}");
        try {
            JSONObject o = new JSONObject(raw).optJSONObject(group);
            if (o == null) return null;
            return new String[]{o.optString("id"), String.valueOf(o.optInt("pr", 0)),
                    String.valueOf(o.optLong("until", 0)), o.optString("name")};
        } catch (Throwable t) {
            return null;
        }
    }

    void setLock(String group, String ruleId, int priority, String ruleName) {
        try {
            JSONObject o = new JSONObject(sp.getString("locks", "{}"));
            JSONObject l = new JSONObject();
            l.put("id", ruleId);
            l.put("pr", priority);
            l.put("until", System.currentTimeMillis() + 60L * 60L * 1000L);
            l.put("name", ruleName);
            o.put(group, l);
            sp.edit().putString("locks", o.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    void clearLocksOf(String ruleId) {
        try {
            JSONObject o = new JSONObject(sp.getString("locks", "{}"));
            java.util.Iterator<String> it = o.keys();
            java.util.ArrayList<String> drop = new java.util.ArrayList<String>();
            while (it.hasNext()) {
                String k = it.next();
                JSONObject l = o.optJSONObject(k);
                if (l != null && ruleId.equals(l.optString("id"))) drop.add(k);
            }
            for (String k : drop) o.remove(k);
            sp.edit().putString("locks", o.toString()).apply();
        } catch (Throwable ignored) {
        }
    }

    void remove(String id) {
        for (int i = 0; i < rules.size(); i++) {
            if (rules.get(i).id.equals(id)) {
                rules.remove(i);
                clearLocksOf(id);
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

    int city() {
        return Math.max(0, Math.min(PrayerCalc.CITY_COORDS.length - 1, sp.getInt("city", 0)));
    }

    void setCity(int i) {
        sp.edit().putInt("city", i).apply();
        notifyListeners();
    }

    int method() {
        return Math.max(0, Math.min(PrayerCalc.METHODS.length - 1, sp.getInt("method", 0)));
    }

    void setMethod(int i) {
        sp.edit().putInt("method", i).apply();
        notifyListeners();
    }

    boolean voiceOn() {
        return sp.getBoolean("voice_on", false);
    }

    void setVoiceOn(boolean on) {
        sp.edit().putBoolean("voice_on", on).apply();
    }

    /** 0 = always listening, 1 = only while the screen is on. */
    int voiceMode() {
        return sp.getInt("voice_mode", 1);
    }

    void setVoiceMode(int m) {
        sp.edit().putInt("voice_mode", m).apply();
        notifyListeners();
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
            Store store = Store.get(ctx);
            if (!store.masterOn()) return;
            Env env = Phone.snapshot(ctx);
            List<Rule> hits = new ArrayList<Rule>();
            for (Rule r : store.rules()) {
                if (!Engine.triggerFires(r, ev, env)) continue;
                if (!Engine.constraintsPass(r, env)) {
                    LogStore.add(ctx, r.name, false,
                            one("المُشغّل حصل، بس الشروط مش متحققة — الأمر ما اشتغلش"));
                    continue;
                }
                hits.add(r);
            }
            if (hits.isEmpty()) return;
            java.util.LinkedHashMap<String, Rule> owners = Engine.owners(hits);
            for (Rule r : hits) execute(ctx, r, env, owners);
        } catch (Throwable t) {
            LogStore.add(ctx, "خطأ داخلي", false, one("توقف الأمر: " + t.getClass().getSimpleName()));
        }
    }

    /** Runs a rule spoken by voice, logging the sentence that was heard. */
    static String runVoice(Context ctx, Rule r, String heard) {
        List<String> lines = new ArrayList<String>();
        if (heard != null && heard.trim().length() > 0) lines.add("سمعت: " + heard.trim());
        boolean ok = true;
        int ran = 0;
        for (Node a : r.actions) {
            String res;
            try {
                res = Runner.run(ctx, a);
            } catch (Throwable t) {
                res = "فشل: " + t.getClass().getSimpleName();
            }
            if (!"تم".equals(res)) ok = false;
            lines.add(Specs.describe(a) + " ← " + res);
            ran++;
        }
        if (ran == 0) {
            lines.add("مفيش إجراء اتفهم");
            ok = false;
        }
        LogStore.add(ctx, "\uD83C\uDFA4 " + (r.name == null || r.name.length() == 0 ? "أمر صوتي" : r.name), ok, lines);
        try {
            Store.get(ctx).touch(r);
        } catch (Throwable ignored) {
        }
        return ok ? "تم" : "فيه حاجة ما تمّتش";
    }

    static void runOne(Context ctx, Rule r) {
        execute(ctx, r, Phone.snapshot(ctx), Engine.owners(java.util.Collections.singletonList(r)));
    }

    private static void execute(Context ctx, Rule r, Env env,
                                java.util.LinkedHashMap<String, Rule> owners) {
        if (!r.enabled) return;
        Store store = Store.get(ctx);
        List<String> lines = new ArrayList<String>();
        boolean ok = true;
        int ran = 0;
        for (Node a : r.actions) {
            String g = Engine.groupOf(a);
            if (g.length() > 0) {
                Rule owner = owners.get(g);
                if (owner != null && owner != r) {
                    ok = false;
                    lines.add(Specs.describe(a) + " ← اتخطّى (أمر أعلى أولوية: «" + owner.name + "»)");
                    continue;
                }
                String[] lock = store.lock(g);
                if (lock != null && !lock[0].equals(r.id)
                        && Integer.parseInt(lock[1]) > r.priority
                        && Long.parseLong(lock[2]) > System.currentTimeMillis()) {
                    ok = false;
                    lines.add(Specs.describe(a) + " ← مقفول بأمر أولوية أعلى: «" + lock[3] + "»");
                    continue;
                }
            }
            String res;
            try {
                res = Runner.run(ctx, a);
            } catch (Throwable t) {
                res = "فشل: " + t.getClass().getSimpleName();
            }
            if (!"تم".equals(res)) ok = false;
            lines.add(Specs.describe(a) + " ← " + res);
            ran++;
            if (g.length() > 0) store.setLock(g, r.id, r.priority, r.name);
        }
        if (lines.isEmpty()) lines.add("الأمر مفيهوش إجراءات");
        if (ran == 0 && !ok) {
            LogStore.add(ctx, r.name, false, lines);
            return;
        }
        LogStore.add(ctx, r.name, ok, lines);
        store.touch(r);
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
            long when = nextFire(c, r);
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

    static long nextFire(Context c, Rule r) {
        long best = prayerNext(c, r);
        long t = timeNext(r);
        if (best <= 0) return t;
        if (t <= 0) return best;
        return Math.min(best, t);
    }

    /** Next occurrence of a prayer trigger, in millis. */
    static long prayerNext(Context c, Rule r) {
        int city = Store.get(c).city();
        int method = Store.get(c).method();
        double lat = PrayerCalc.CITY_COORDS[city][0];
        double lon = PrayerCalc.CITY_COORDS[city][1];
        long best = -1;
        for (Node t : r.triggers) {
            if (!t.type.equals("prayer") && !t.type.equals("prayer_before")) continue;
            int idx = 0;
            for (int i = 0; i < PrayerCalc.KEYS.length; i++) if (PrayerCalc.KEYS[i].equals(t.get("which"))) idx = i;
            int off = t.type.equals("prayer") ? 0 : t.getInt("minutes", 15);
            if ("after".equals(t.get("dir"))) off = -off;
            for (int day = 0; day < 3; day++) {
                java.util.Calendar cal = java.util.Calendar.getInstance();
                cal.add(java.util.Calendar.DAY_OF_YEAR, day);
                int[] times = PrayerCalc.times(cal.get(java.util.Calendar.YEAR),
                        cal.get(java.util.Calendar.MONTH) + 1, cal.get(java.util.Calendar.DAY_OF_MONTH),
                        lat, lon, method);
                int target = times[idx] + off;
                if (target < 0) continue;
                java.util.Calendar when = (java.util.Calendar) cal.clone();
                when.set(java.util.Calendar.HOUR_OF_DAY, (target / 60) % 24);
                when.set(java.util.Calendar.MINUTE, target % 60);
                when.set(java.util.Calendar.SECOND, 0);
                when.set(java.util.Calendar.MILLISECOND, 0);
                long ms = when.getTimeInMillis();
                if (ms <= System.currentTimeMillis() + 2000) continue;
                if (best < 0 || ms < best) best = ms;
                break;
            }
        }
        return best;
    }

    static long timeNext(Rule r) {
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
