package com.almajd.auto;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Pure-Java core: rule model, JSON codec, matching engine, Arabic preview.
 * No android.* imports so it can be unit-tested on a plain JVM.
 */

class Node {
    String type = "";
    LinkedHashMap<String, String> p = new LinkedHashMap<String, String>();

    Node() {
    }

    Node(String type) {
        this.type = type;
    }

    String get(String k) {
        String v = p.get(k);
        return v == null ? "" : v;
    }

    int getInt(String k, int def) {
        try {
            return Integer.parseInt(get(k).trim());
        } catch (Exception e) {
            return def;
        }
    }

    Node set(String k, String v) {
        p.put(k, v == null ? "" : v);
        return this;
    }
}

class Rule {
    String id = "";
    String name = "";
    boolean enabled = true;
    List<Node> triggers = new ArrayList<Node>();
    List<Node> actions = new ArrayList<Node>();
    List<Node> constraints = new ArrayList<Node>();
    long lastRun = 0L;
    int runCount = 0;
    String source = "manual";
    String category = "";
    int priority = 5;

    Rule() {
    }

    Rule(String name) {
        this.name = name;
    }

    boolean usesTrigger(String t) {
        for (Node n : triggers) if (n.type.equals(t)) return true;
        return false;
    }

    boolean usesTriggerIn(String... ts) {
        for (String t : ts) if (usesTrigger(t)) return true;
        return false;
    }
}

class Ev {
    String type = "";
    LinkedHashMap<String, String> p = new LinkedHashMap<String, String>();

    Ev(String type) {
        this.type = type;
    }

    Ev put(String k, String v) {
        p.put(k, v == null ? "" : v);
        return this;
    }

    String get(String k) {
        String v = p.get(k);
        return v == null ? "" : v;
    }
}

class Env {
    int battery = 100;
    boolean charging = false;
    boolean screenLocked = false;
    String ssid = "";
    boolean hasSsid = false;
    int hour = 12;
    int minute = 0;
    int dayOfWeek = 2;
    String pkg = "";
}

final class TimeUtil {
    static final String[] DAY_NAMES = {
            "", "الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت"
    };

    private TimeUtil() {
    }

    /** "08:30" -> 510 ; invalid -> -1 */
    static int parseMinutes(String hhmm) {
        if (hhmm == null) return -1;
        String s = hhmm.trim();
        int c = s.indexOf(':');
        if (c < 0) return -1;
        try {
            int h = Integer.parseInt(s.substring(0, c).trim());
            int m = Integer.parseInt(s.substring(c + 1).trim());
            if (h < 0 || h > 23 || m < 0 || m > 59) return -1;
            return h * 60 + m;
        } catch (Exception e) {
            return -1;
        }
    }

    static String two(int v) {
        return v < 10 ? "0" + v : String.valueOf(v);
    }

    static String hhmm(int minutes) {
        if (minutes < 0) minutes = 0;
        minutes = minutes % (24 * 60);
        return two(minutes / 60) + ":" + two(minutes % 60);
    }

    /** "20:30" -> "8:30 م" */
    static String pretty(String hhmm) {
        int m = parseMinutes(hhmm);
        if (m < 0) return hhmm == null ? "" : hhmm;
        int h = m / 60;
        int mi = m % 60;
        String suffix = h < 12 ? "ص" : "م";
        int h12 = h % 12;
        if (h12 == 0) h12 = 12;
        return h12 + ":" + two(mi) + " " + suffix;
    }

    static String daysLabel(String csv) {
        if (csv == null || csv.trim().length() == 0) return "";
        String[] parts = csv.split(",");
        StringBuilder sb = new StringBuilder();
        for (String s : parts) {
            s = s.trim();
            if (s.length() == 0) continue;
            int d;
            try {
                d = Integer.parseInt(s);
            } catch (Exception e) {
                continue;
            }
            if (d >= 1 && d <= 7) {
                if (sb.length() > 0) sb.append("، ");
                sb.append(DAY_NAMES[d]);
            }
        }
        return sb.toString();
    }

    static boolean dayIn(String csv, int dayOfWeek) {
        if (csv == null || csv.trim().length() == 0) return true;
        for (String s : csv.split(",")) {
            try {
                if (Integer.parseInt(s.trim()) == dayOfWeek) return true;
            } catch (Exception ignored) {
            }
        }
        return false;
    }
}

final class RuleCodec {
    private RuleCodec() {
    }

    static JSONObject encNode(Node n) {
        JSONObject o = new JSONObject();
        try {
            o.put("type", n.type);
            JSONObject params = new JSONObject();
            for (String k : n.p.keySet()) params.put(k, n.p.get(k));
            o.put("p", params);
        } catch (Exception ignored) {
        }
        return o;
    }

    static Node decNode(JSONObject o) {
        Node n = new Node(o.optString("type", ""));
        JSONObject params = o.optJSONObject("p");
        if (params != null) {
            java.util.Iterator<String> it = params.keys();
            while (it.hasNext()) {
                String k = it.next();
                n.set(k, params.optString(k, ""));
            }
        }
        return n;
    }

    static JSONArray encNodes(List<Node> list) {
        JSONArray a = new JSONArray();
        for (Node n : list) a.put(encNode(n));
        return a;
    }

    static List<Node> decNodes(JSONArray a) {
        List<Node> out = new ArrayList<Node>();
        if (a == null) return out;
        for (int i = 0; i < a.length(); i++) {
            JSONObject o = a.optJSONObject(i);
            if (o != null) out.add(decNode(o));
        }
        return out;
    }

    static JSONObject encRule(Rule r) {
        JSONObject o = new JSONObject();
        try {
            o.put("id", r.id);
            o.put("name", r.name);
            o.put("enabled", r.enabled);
            o.put("triggers", encNodes(r.triggers));
            o.put("actions", encNodes(r.actions));
            o.put("constraints", encNodes(r.constraints));
            o.put("lastRun", r.lastRun);
            o.put("runCount", r.runCount);
            o.put("source", r.source);
            o.put("category", r.category);
            o.put("priority", r.priority);
        } catch (Exception ignored) {
        }
        return o;
    }

    static Rule decRule(JSONObject o) {
        Rule r = new Rule(o.optString("name", "أمر"));
        r.id = o.optString("id", "");
        r.enabled = o.optBoolean("enabled", true);
        r.triggers = decNodes(o.optJSONArray("triggers"));
        r.actions = decNodes(o.optJSONArray("actions"));
        r.constraints = decNodes(o.optJSONArray("constraints"));
        r.lastRun = o.optLong("lastRun", 0L);
        r.runCount = o.optInt("runCount", 0);
        r.source = o.optString("source", "manual");
        r.category = o.optString("category", "");
        r.priority = o.optInt("priority", 5);
        return r;
    }

    static String encodeRules(List<Rule> rules) {
        JSONArray a = new JSONArray();
        for (Rule r : rules) a.put(encRule(r));
        return a.toString();
    }

    static List<Rule> decodeRules(String json) {
        List<Rule> out = new ArrayList<Rule>();
        if (json == null || json.trim().length() == 0) return out;
        try {
            JSONArray a = new JSONArray(json);
            for (int i = 0; i < a.length(); i++) {
                JSONObject o = a.optJSONObject(i);
                if (o != null) out.add(decRule(o));
            }
        } catch (Exception ignored) {
        }
        return out;
    }
}


/** Threshold-crossing helpers, kept pure so they can be unit-tested. */
final class Cross {
    private Cross() {
    }

    static boolean down(int prev, int now, int threshold) {
        return prev > threshold && now <= threshold;
    }

    static boolean up(int prev, int now, int threshold) {
        return prev < threshold && now >= threshold;
    }
}

final class Engine {
    private Engine() {
    }

    static boolean triggerMatches(Node t, Ev ev, Env env) {
        if (!t.type.equals(ev.type)) return false;
        if (t.type.equals("wifi_connect") || t.type.equals("wifi_disconnect")) {
            String want = t.get("ssid").trim();
            if (want.length() == 0) return true;
            String got = ev.p.containsKey("ssid") ? ev.get("ssid") : env.ssid;
            return got != null && got.equalsIgnoreCase(want);
        }
        if (t.type.equals("bt_connect") || t.type.equals("bt_disconnect")) {
            String want = t.get("device").trim();
            if (want.length() == 0) return true;
            String got = ev.get("device");
            return got.toLowerCase().contains(want.toLowerCase());
        }
        if (t.type.equals("app_open")) {
            String want = t.get("pkg").trim();
            String got = ev.get("pkg");
            return want.length() == 0 || (got.length() > 0 && got.equals(want));
        }
        if (t.type.equals("battery_below")) return env.battery <= t.getInt("percent", 20);
        if (t.type.equals("battery_above")) return env.battery >= t.getInt("percent", 80);
        if (t.type.equals("prayer") || t.type.equals("prayer_before")) {
            String want = t.get("which");
            String got = ev.get("which");
            return want.length() == 0 || got.length() == 0 || want.equals(got);
        }
        if (t.type.equals("call_in")) {
            String want = t.get("who").trim();
            if (want.length() == 0) return true;
            String got = ev.get("who");
            return got.length() > 0 && got.contains(want);
        }
        if (t.type.equals("time")) {
            String days = t.get("days");
            if (days.trim().length() > 0 && !TimeUtil.dayIn(days, env.dayOfWeek)) return false;
            String want = t.get("time");
            int m = TimeUtil.parseMinutes(want);
            if (m >= 0 && env.hour * 60 + env.minute != m) return false;
            return true;
        }
        return true;
    }

    static boolean constraintPasses(Node c, Env env) {
        String t = c.type;
        if (t.equals("time_between")) {
            int a = TimeUtil.parseMinutes(c.get("from"));
            int b = TimeUtil.parseMinutes(c.get("to"));
            int now = env.hour * 60 + env.minute;
            if (a < 0 || b < 0) return true;
            if (a <= b) return now >= a && now <= b;
            return now >= a || now <= b;
        }
        if (t.equals("days")) {
            String csv = c.get("days");
            if (csv.trim().length() == 0) return true;
            return TimeUtil.dayIn(csv, env.dayOfWeek);
        }
        if (t.equals("screen_locked")) return env.screenLocked;
        if (t.equals("screen_unlocked")) return !env.screenLocked;
        if (t.equals("wifi_ssid")) {
            String want = c.get("ssid").trim();
            if (want.length() == 0) return true;
            return env.hasSsid && env.ssid.equalsIgnoreCase(want);
        }
        if (t.equals("battery_min")) return env.battery >= c.getInt("percent", 0);
        return true;
    }

    static boolean constraintsPass(Rule r, Env env) {
        for (Node c : r.constraints) if (!constraintPasses(c, env)) return false;
        return true;
    }

    static boolean triggerFires(Rule r, Ev ev, Env env) {
        if (!r.enabled) return false;
        for (Node t : r.triggers) if (triggerMatches(t, ev, env)) return true;
        return false;
    }

    static boolean ruleMatches(Rule r, Ev ev, Env env) {
        if (!r.enabled) return false;
        boolean trig = false;
        for (Node t : r.triggers) {
            if (triggerMatches(t, ev, env)) {
                trig = true;
                break;
            }
        }
        if (!trig) return false;
        return constraintsPass(r, env);
    }

    static List<Rule> pick(List<Rule> rules, Ev ev, Env env) {
        List<Rule> out = new ArrayList<Rule>();
        for (Rule r : rules) if (ruleMatches(r, ev, env)) out.add(r);
        return out;
    }

    /** Rules that reference a trigger type, for scheduling work. */
    static List<Rule> withTrigger(List<Rule> rules, String type) {
        List<Rule> out = new ArrayList<Rule>();
        for (Rule r : rules) if (r.enabled && r.usesTrigger(type)) out.add(r);
        return out;
    }

    /** Which setting an action touches, or "" when it touches nothing shared. */
    static String groupOf(Node a) {
        if (a.type.equals("ringer")) return "sound";
        if (a.type.equals("dnd")) return "sound";
        if (a.type.equals("volume")) {
            String st = a.get("stream");
            if (st.equals("ring")) return "sound";
            if (st.equals("media")) return "media";
            return "alarm";
        }
        if (a.type.equals("brightness")) return "brightness";
        if (a.type.equals("wifi")) return "wifi";
        if (a.type.equals("bt")) return "bt";
        return "";
    }

    /**
     * When several rules fire together, the highest priority rule wins each setting.
     * Returns group -> the rule allowed to change it.
     */
    static java.util.LinkedHashMap<String, Rule> owners(List<Rule> hits) {
        java.util.ArrayList<Rule> sorted = new java.util.ArrayList<Rule>(hits);
        java.util.Collections.sort(sorted, new java.util.Comparator<Rule>() {
            @Override
            public int compare(Rule a, Rule b) {
                if (a.priority != b.priority) return b.priority - a.priority;
                return 0;
            }
        });
        java.util.LinkedHashMap<String, Rule> out = new java.util.LinkedHashMap<String, Rule>();
        for (Rule r : sorted) {
            for (Node a : r.actions) {
                String g = groupOf(a);
                if (g.length() == 0 || out.containsKey(g)) continue;
                out.put(g, r);
            }
        }
        return out;
    }

}

final class Preview {
    private Preview() {
    }

    static String joinNodes(List<Node> nodes, String sep) {
        StringBuilder sb = new StringBuilder();
        for (Node n : nodes) {
            String d = Specs.describe(n);
            if (d.length() == 0) continue;
            if (sb.length() > 0) sb.append(sep);
            sb.append(d);
        }
        return sb.toString();
    }

    static String sentence(Rule r) {
        if (r.triggers.isEmpty() && r.actions.isEmpty()) {
            return "لسه ما اخترتش مُشغّل ولا إجراء — ابدأ من تحت: أضف مُشغّل، وبعده إجراء.";
        }
        if (r.actions.isEmpty()) {
            return "لما " + joinNodes(r.triggers, " أو ") + " — لسه محتاج إجراء يعمله.";
        }
        String trig = joinNodes(r.triggers, " أو ");
        String cons = joinNodes(r.constraints, " و");
        String acts = joinNodes(r.actions, " + ");
        StringBuilder sb = new StringBuilder();
        sb.append("لما ").append(trig.length() == 0 ? "…" : trig);
        if (cons.length() > 0) sb.append("، ولو ").append(cons);
        sb.append("، هيعمل: ").append(acts.length() == 0 ? "…" : acts);
        return sb.toString();
    }

    static String shortTrigger(Rule r) {
        String s = joinNodes(r.triggers, " أو ");
        return s.length() == 0 ? "بدون مُشغّل" : s;
    }

    static String shortActions(Rule r) {
        String s = joinNodes(r.actions, " + ");
        return s.length() == 0 ? "بدون إجراء" : s;
    }
}
