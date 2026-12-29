package com.almajd.auto;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * Plain-JVM test harness for the app's core: rule model, JSON codec,
 * matching engine, catalogue and recipes. No Android needed.
 */
public class TestMain {
    static int pass = 0;
    static int fail = 0;
    static List<String> failures = new ArrayList<String>();

    static void ok(String name, boolean cond) {
        if (cond) {
            pass++;
            System.out.println("PASS  " + name);
        } else {
            fail++;
            failures.add(name);
            System.out.println("FAIL  " + name);
        }
    }

    static void eq(String name, Object a, Object b) {
        boolean same = a == null ? b == null : a.equals(b);
        if (!same) System.out.println("      expected <" + b + "> got <" + a + ">");
        ok(name, same);
    }

    static Node n(String type, String... kv) {
        Node node = new Node(type);
        for (int i = 0; i + 1 < kv.length; i += 2) node.set(kv[i], kv[i + 1]);
        return node;
    }

    static Rule rule(String name, Node[] trig, Node[] acts, Node[] cons) {
        Rule r = new Rule(name);
        r.id = "t_" + name.hashCode();
        for (Node t : trig) r.triggers.add(t);
        for (Node a : acts) r.actions.add(a);
        for (Node c : cons) r.constraints.add(c);
        return r;
    }

    static boolean near(int[] got, int[] want) {
        for (int i = 0; i < 5; i++) if (Math.abs(got[i] - want[i]) > 2) return false;
        return true;
    }

    static Env env(int battery, boolean locked, String ssid, int hour, int minute, int dow) {
        Env e = new Env();
        e.battery = battery;
        e.screenLocked = locked;
        e.ssid = ssid;
        e.hasSsid = ssid != null && ssid.length() > 0;
        e.hour = hour;
        e.minute = minute;
        e.dayOfWeek = dow;
        return e;
    }

    public static void main(String[] args) {
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Africa/Cairo"));
        // ---- codec ----
        Rule r1 = rule("أمر الاختبار",
                new Node[]{n("battery_below", "percent", "20"), n("charger_on")},
                new Node[]{n("ringer", "mode", "silent"), n("notify", "title", "ت", "text", "نص")},
                new Node[]{n("time_between", "from", "22:00", "to", "07:00"),
                        n("days", "days", "1,2,3")});
        String json = RuleCodec.encRule(r1).toString();
        Rule r2 = RuleCodec.decRule(new org.json.JSONObject(json));
        eq("codec: name", r2.name, "أمر الاختبار");
        eq("codec: triggers", r2.triggers.size(), 2);
        eq("codec: action param", r2.actions.get(0).get("mode"), "silent");
        eq("codec: arabic text survives", r2.actions.get(1).get("text"), "نص");
        eq("codec: constraint days", r2.constraints.get(1).get("days"), "1,2,3");
        eq("codec: round-trip stable", RuleCodec.encRule(r2).toString(), json);
        eq("codec: list encode", RuleCodec.decodeRules(RuleCodec.encodeRules(java.util.Arrays.asList(r1, r2))).size(), 2);
        eq("codec: garbage", RuleCodec.decodeRules("not json at all").size(), 0);
        eq("codec: empty", RuleCodec.decodeRules("").size(), 0);

        // ---- trigger matching ----
        Env e = env(50, false, "Home", 10, 0, Calendar.MONDAY);
        ok("trigger: charger_on fires", Engine.ruleMatches(
                rule("a", new Node[]{n("charger_on")}, new Node[]{n("ringer", "mode", "silent")}, new Node[]{}),
                new Ev("charger_on"), e));
        ok("trigger: charger_on does not fire on charger_off", !Engine.ruleMatches(
                rule("b", new Node[]{n("charger_on")}, new Node[]{n("ringer", "mode", "silent")}, new Node[]{}),
                new Ev("charger_off"), e));
        ok("trigger: battery_below fires when level under threshold", Engine.ruleMatches(
                rule("c", new Node[]{n("battery_below", "percent", "20")}, new Node[]{n("vibrate")}, new Node[]{}),
                new Ev("battery_below"), env(15, false, "", 10, 0, Calendar.MONDAY)));
        ok("trigger: battery_below skipped when level above threshold", !Engine.ruleMatches(
                rule("d", new Node[]{n("battery_below", "percent", "20")}, new Node[]{n("vibrate")}, new Node[]{}),
                new Ev("battery_below"), env(40, false, "", 10, 0, Calendar.MONDAY)));
        ok("trigger: wifi name matches", Engine.ruleMatches(
                rule("e", new Node[]{n("wifi_connect", "ssid", "home")}, new Node[]{n("vibrate")}, new Node[]{}),
                new Ev("wifi_connect").put("ssid", "Home"), e));
        ok("trigger: wifi other network skipped", !Engine.ruleMatches(
                rule("f", new Node[]{n("wifi_connect", "ssid", "home")}, new Node[]{n("vibrate")}, new Node[]{}),
                new Ev("wifi_connect").put("ssid", "Cafe"), e));
        ok("trigger: wifi any network fires", Engine.ruleMatches(
                rule("g", new Node[]{n("wifi_connect", "ssid", "")}, new Node[]{n("vibrate")}, new Node[]{}),
                new Ev("wifi_connect").put("ssid", "Anything"), e));
        ok("trigger: app_open matches package", Engine.ruleMatches(
                rule("h", new Node[]{n("app_open", "pkg", "com.google.android.youtube")},
                        new Node[]{n("vibrate")}, new Node[]{}),
                new Ev("app_open").put("pkg", "com.google.android.youtube"), e));
        ok("trigger: app_open other package skipped", !Engine.ruleMatches(
                rule("i", new Node[]{n("app_open", "pkg", "com.google.android.youtube")},
                        new Node[]{n("vibrate")}, new Node[]{}),
                new Ev("app_open").put("pkg", "com.whatsapp"), e));
        ok("trigger: call from number", Engine.ruleMatches(
                rule("j", new Node[]{n("call_in", "who", "0102")}, new Node[]{n("vibrate")}, new Node[]{}),
                new Ev("call_in").put("who", "+201025276827"), e));
        ok("trigger: call from other number skipped", !Engine.ruleMatches(
                rule("k", new Node[]{n("call_in", "who", "0102")}, new Node[]{n("vibrate")}, new Node[]{}),
                new Ev("call_in").put("who", "+201555920940"), e));
        ok("trigger: time matches hour and minute", Engine.ruleMatches(
                rule("l", new Node[]{n("time", "time", "07:30", "days", "")}, new Node[]{n("vibrate")}, new Node[]{}),
                new Ev("time"), env(50, false, "", 7, 30, Calendar.MONDAY)));
        ok("trigger: time wrong minute skipped", !Engine.ruleMatches(
                rule("m", new Node[]{n("time", "time", "07:30", "days", "")}, new Node[]{n("vibrate")}, new Node[]{}),
                new Ev("time"), env(50, false, "", 7, 31, Calendar.MONDAY)));
        ok("trigger: time wrong day skipped", !Engine.ruleMatches(
                rule("n", new Node[]{n("time", "time", "07:30", "days", "3")}, new Node[]{n("vibrate")}, new Node[]{}),
                new Ev("time"), env(50, false, "", 7, 30, Calendar.MONDAY)));
        ok("trigger: time right day fires", Engine.ruleMatches(
                rule("o", new Node[]{n("time", "time", "07:30", "days", "2,4")}, new Node[]{n("vibrate")}, new Node[]{}),
                new Ev("time"), env(50, false, "", 7, 30, Calendar.MONDAY)));
        ok("trigger: bluetooth name contains", Engine.ruleMatches(
                rule("p", new Node[]{n("bt_connect", "device", "car")}, new Node[]{n("vibrate")}, new Node[]{}),
                new Ev("bt_connect").put("device", "My Car Audio"), e));

        // ---- constraints ----
        Rule night = rule("ليل", new Node[]{n("charger_on")}, new Node[]{n("ringer", "mode", "silent")},
                new Node[]{n("time_between", "from", "22:00", "to", "07:00")});
        ok("constraint: night window inside", Engine.ruleMatches(night, new Ev("charger_on"),
                env(50, false, "", 23, 15, Calendar.MONDAY)));
        ok("constraint: night window after midnight", Engine.ruleMatches(night, new Ev("charger_on"),
                env(50, false, "", 3, 0, Calendar.MONDAY)));
        ok("constraint: night window outside", !Engine.ruleMatches(night, new Ev("charger_on"),
                env(50, false, "", 12, 0, Calendar.MONDAY)));
        Rule work = rule("شغل", new Node[]{n("wifi_connect", "ssid", "")}, new Node[]{n("brightness", "percent", "75")},
                new Node[]{n("days", "days", "2,3,4,5,6")});
        ok("constraint: weekday passes", Engine.ruleMatches(work, new Ev("wifi_connect").put("ssid", "Work"),
                env(50, false, "Work", 9, 0, Calendar.TUESDAY)));
        ok("constraint: weekend blocked", !Engine.ruleMatches(work, new Ev("wifi_connect").put("ssid", "Work"),
                env(50, false, "Work", 9, 0, Calendar.SATURDAY)));
        Rule lockedOnly = rule("مقفول", new Node[]{n("screen_off")}, new Node[]{n("ringer", "mode", "silent")},
                new Node[]{n("screen_locked")});
        ok("constraint: screen locked passes", Engine.ruleMatches(lockedOnly, new Ev("screen_off"),
                env(50, true, "", 12, 0, Calendar.MONDAY)));
        ok("constraint: screen unlocked blocked", !Engine.ruleMatches(lockedOnly, new Ev("screen_off"),
                env(50, false, "", 12, 0, Calendar.MONDAY)));
        Rule battMin = rule("بطارية", new Node[]{n("charger_on")}, new Node[]{n("vibrate")},
                new Node[]{n("battery_min", "percent", "30")});
        ok("constraint: battery above minimum", Engine.ruleMatches(battMin, new Ev("charger_on"),
                env(45, false, "", 12, 0, Calendar.MONDAY)));
        ok("constraint: battery below minimum blocked", !Engine.ruleMatches(battMin, new Ev("charger_on"),
                env(10, false, "", 12, 0, Calendar.MONDAY)));
        Rule ssidOnly = rule("شبكة", new Node[]{n("charger_on")}, new Node[]{n("vibrate")},
                new Node[]{n("wifi_ssid", "ssid", "Home")});
        ok("constraint: on named wifi", Engine.ruleMatches(ssidOnly, new Ev("charger_on"),
                env(50, false, "home", 12, 0, Calendar.MONDAY)));
        ok("constraint: not on named wifi", !Engine.ruleMatches(ssidOnly, new Ev("charger_on"),
                env(50, false, "Cafe", 12, 0, Calendar.MONDAY)));

        // ---- disabled + multi-rule pick ----
        Rule off = rule("مقفول", new Node[]{n("charger_on")}, new Node[]{n("vibrate")}, new Node[]{});
        off.enabled = false;
        List<Rule> pool = new ArrayList<Rule>();
        pool.add(off);
        pool.add(rule("شغال", new Node[]{n("charger_on")}, new Node[]{n("vibrate")}, new Node[]{}));
        eq("engine: disabled rule skipped", Engine.pick(pool, new Ev("charger_on"), e).size(), 1);
        eq("engine: withTrigger", Engine.withTrigger(pool, "charger_on").size(), 1);

        // ---- crossing helpers ----
        ok("cross: down crossing", Cross.down(25, 19, 20));
        ok("cross: down no repeat", !Cross.down(19, 18, 20));
        ok("cross: up crossing", Cross.up(75, 80, 80));
        ok("cross: up no repeat", !Cross.up(85, 90, 80));

        // ---- time helpers ----
        eq("time: parse", TimeUtil.parseMinutes("07:30"), 450);
        eq("time: parse bad", TimeUtil.parseMinutes("xx"), -1);
        eq("time: pretty pm", TimeUtil.pretty("20:05"), "8:05 م");
        eq("time: pretty am", TimeUtil.pretty("07:30"), "7:30 ص");
        eq("time: days label", TimeUtil.daysLabel("2,4"), "الاثنين، الأربعاء");
        ok("time: dayIn empty means every day", TimeUtil.dayIn("", 5));

        // ---- catalogue ----
        eq("specs: trigger count", Specs.TRIGGERS.size(), 17);
        eq("specs: action count", Specs.ACTIONS.size(), 14);
        eq("specs: constraint count", Specs.CONSTRAINTS.size(), 6);
        int described = 0;
        for (Spec s : Specs.TRIGGERS) {
            Node node = new Node(s.type);
            for (Param p : s.params) node.set(p.key, p.def);
            String d = Specs.describe(node);
            if (d != null && d.length() > 0 && !d.equals(s.type)) described++;
        }
        eq("specs: every trigger describes itself", described, Specs.TRIGGERS.size());
        described = 0;
        for (Spec s : Specs.ACTIONS) {
            Node node = new Node(s.type);
            for (Param p : s.params) node.set(p.key, p.def);
            String d = Specs.describe(node);
            if (d != null && d.length() > 0 && !d.equals(s.type)) described++;
        }
        eq("specs: every action describes itself", described, Specs.ACTIONS.size());
        described = 0;
        for (Spec s : Specs.CONSTRAINTS) {
            Node node = new Node(s.type);
            for (Param p : s.params) node.set(p.key, p.def);
            String d = Specs.describe(node);
            if (d != null && d.length() > 0 && !d.equals(s.type)) described++;
        }
        eq("specs: every constraint describes itself", described, Specs.CONSTRAINTS.size());
        boolean choicesOk = true;
        for (List<Spec> list : java.util.Arrays.asList(Specs.TRIGGERS, Specs.ACTIONS, Specs.CONSTRAINTS)) {
            for (Spec s : list) {
                for (Param p : s.params) {
                    if (p.kind == Param.CHOICE) {
                        boolean found = false;
                        for (String v : p.values) if (v.equals(p.def)) found = true;
                        if (!found) choicesOk = false;
                    }
                }
            }
        }
        ok("specs: every choice default is a real value", choicesOk);

        // ---- recipes ----
        List<Rule> recipes = Recipes.all();
        ok("recipes: at least 200", recipes.size() >= 200);
        java.util.HashSet<String> cats = new java.util.HashSet<String>();
        for (Rule r : recipes) cats.add(r.category);
        eq("recipes: twelve sections", cats.size(), 12);
        java.util.HashMap<String, Integer> perCat = new java.util.HashMap<String, Integer>();
        for (Rule r : recipes) perCat.put(r.category, (perCat.containsKey(r.category) ? perCat.get(r.category) : 0) + 1);
        boolean catsBig = true;
        for (String c : perCat.keySet()) if (perCat.get(c) < 10) catsBig = false;
        ok("recipes: every section has at least ten rules", catsBig);
        java.util.HashSet<String> sigs = new java.util.HashSet<String>();
        boolean noDupes = true;
        for (Rule r : recipes) {
            StringBuilder sig = new StringBuilder();
            for (Node t : r.triggers) sig.append(t.type).append(t.p.toString()).append("|");
            sig.append("=>");
            for (Node a : r.actions) sig.append(a.type).append(a.p.toString()).append("|");
            sig.append("?");
            for (Node c : r.constraints) sig.append(c.type).append(c.p.toString()).append("|");
            if (!sigs.add(sig.toString())) noDupes = false;
        }
        ok("recipes: no two rules do the same thing", noDupes);
        ok("recipes: seeds between 30 and 40", Recipes.SEED.length >= 30 && Recipes.SEED.length <= 40);
        java.util.HashSet<String> ids2 = new java.util.HashSet<String>();
        for (Rule r : recipes) ids2.add(r.id);
        boolean seedsExist = true;
        for (String sid : Recipes.SEED) if (!ids2.contains(sid)) seedsExist = false;
        ok("recipes: every seed id exists", seedsExist);
        java.util.HashSet<String> ids = new java.util.HashSet<String>();
        boolean recipesValid = true;
        boolean idsUnique = true;
        for (Rule r : recipes) {
            if (!ids.add(r.id)) idsUnique = false;
            if (r.triggers.isEmpty() || r.actions.isEmpty()) recipesValid = false;
            for (Node t : r.triggers) if (Specs.trigger(t.type) == null) recipesValid = false;
            for (Node a : r.actions) if (Specs.action(a.type) == null) recipesValid = false;
            for (Node c : r.constraints) if (Specs.constraint(c.type) == null) recipesValid = false;
            String sentence = Preview.sentence(r);
            String trig = Preview.shortTrigger(r);
            boolean bad = sentence.length() < 15 || trig.contains("…") || trig.length() == 0
                    || r.name == null || r.name.trim().length() == 0;
            if (bad) {
                recipesValid = false;
                System.out.println("      bad recipe: " + r.id + " -> " + sentence);
            }
        }
        ok("recipes: all valid, known types, real previews", recipesValid);
        ok("recipes: unique ids", idsUnique);

        // ---- preview ----
        Rule sample = rule("وضع الليل", new Node[]{n("charger_on")},
                new Node[]{n("ringer", "mode", "silent"), n("notify", "title", "أتمتة", "text", "تم")},
                new Node[]{n("time_between", "from", "20:00", "to", "23:00")});
        String sentence = Preview.sentence(sample);
        System.out.println("      preview: " + sentence);
        ok("preview: starts with لما", sentence.startsWith("لما توصل الشاحن"));
        ok("preview: has condition", sentence.contains("الوقت بين 8:00 م و11:00 م"));
        ok("preview: has actions", sentence.contains("وضع الصوت صامت") && sentence.contains("إشعار"));

        // ---- JSON handed to / from the builder ----
        JSONObject ai = new JSONObject();
        try {
            ai.put("name", "توفير طاقة");
            org.json.JSONArray trig = new org.json.JSONArray();
            trig.put(RuleCodec.encNode(n("battery_below", "percent", "20")));
            org.json.JSONArray acts = new org.json.JSONArray();
            acts.put(RuleCodec.encNode(n("brightness", "percent", "30")));
            acts.put(RuleCodec.encNode(n("notify", "title", "توفير", "text", "شغّلنا التوفير")));
            ai.put("triggers", trig);
            ai.put("actions", acts);
        } catch (Throwable t) {
            ok("ai json build", false);
        }
        Rule fromAi = RuleCodec.decRule(ai);
        ok("ai: rule decoded", fromAi.triggers.size() == 1 && fromAi.actions.size() == 2);
        ok("ai: preview works", Preview.sentence(fromAi).contains("البطارية تنزل عن 20%"));


        // ---- local Arabic parser (offline) ----
        LocalParser.Out l1 = LocalParser.parse("لما البطارية تنزل تحت ٢٠٪ خلّي الموبايل يوفر طاقة وبلّغني", null);
        ok("local: battery sentence understood", l1.rule != null);
        if (l1.rule != null) {
            eq("local: trigger type", l1.rule.triggers.get(0).type, "battery_below");
            eq("local: trigger percent", l1.rule.triggers.get(0).get("percent"), "20");
            ok("local: two actions", l1.rule.actions.size() >= 2);
        }
        LocalParser.Out l2 = LocalParser.parse("لما اشحن الموبايل خليه صامت", null);
        ok("local: charger -> silent", l2.rule != null
                && l2.rule.triggers.get(0).type.equals("charger_on")
                && l2.rule.actions.get(0).get("mode").equals("silent"));
        LocalParser.Out l3 = LocalParser.parse("كل يوم الساعة ١١ بالليل شغل عدم الإزعاج", null);
        ok("local: time -> dnd", l3.rule != null
                && l3.rule.triggers.get(0).type.equals("time")
                && l3.rule.triggers.get(0).get("time").equals("23:00")
                && l3.rule.actions.get(0).type.equals("dnd"));
        LocalParser.Out l4 = LocalParser.parse("لما اتوصل بشبكة البيت خلي الصوت عالي", null);
        ok("local: wifi -> loud", l4.rule != null && l4.rule.triggers.get(0).type.equals("wifi_connect")
                && l4.rule.actions.get(0).type.equals("ringer"));
        LocalParser.Out l5 = LocalParser.parse("النهاردة الجو حلو", null);
        ok("local: unrelated sentence refused", l5.rule == null);
        LocalParser.Out l6 = LocalParser.parse("لما البطارية تنزل تحت ١٥٪ نزل السطوع", null);
        ok("local: brightness number", l6.rule != null && l6.rule.actions.get(0).get("percent").equals("15"));


        Rule loud = rule("صوت عالي", new Node[]{n("charger_on")},
                new Node[]{n("ringer", "mode", "normal")}, new Node[]{});
        loud.priority = 9;
        Rule quiet = rule("صامت", new Node[]{n("charger_on")},
                new Node[]{n("ringer", "mode", "silent"), n("brightness", "percent", "30")}, new Node[]{});
        quiet.priority = 3;
        java.util.List<Rule> both = new java.util.ArrayList<Rule>();
        both.add(quiet);
        both.add(loud);
        java.util.LinkedHashMap<String, Rule> own = Engine.owners(both);
        eq("priority: sound goes to the louder rule", own.get("sound").name, "صوت عالي");
        eq("priority: brightness goes to the only rule that sets it", own.get("brightness").name, "صامت");
        eq("priority: default is five", new Rule("x").priority, 5);
        eq("priority: group of dnd", Engine.groupOf(n("dnd", "state", "on")), "sound");
        eq("priority: group of ring volume", Engine.groupOf(n("volume", "stream", "ring", "percent", "80")), "sound");
        eq("priority: group of media volume", Engine.groupOf(n("volume", "stream", "media", "percent", "80")), "media");
        eq("priority: notify touches nothing shared", Engine.groupOf(n("notify", "title", "t", "text", "x")), "");
        Rule p2 = rule("أولوية", new Node[]{n("charger_on")}, new Node[]{n("vibrate")}, new Node[]{});
        p2.priority = 8;
        eq("priority: survives the codec", RuleCodec.decRule(RuleCodec.encRule(p2)).priority, 8);


        int[] jan = PrayerCalc.times(2026, 1, 15, 30.7894, 31.0019, 0);
        int[] apr = PrayerCalc.times(2026, 4, 15, 30.7894, 31.0019, 0);
        int[] jul = PrayerCalc.times(2026, 7, 15, 30.7894, 31.0019, 0);
        int[] oct = PrayerCalc.times(2026, 10, 15, 30.7894, 31.0019, 0);
        int[] dec = PrayerCalc.times(2026, 12, 15, 30.7894, 31.0019, 0);
        System.out.println("      Tanta 15/01 " + PrayerCalc.hhmm(jan[0]) + " " + PrayerCalc.hhmm(jan[1]) + " " + PrayerCalc.hhmm(jan[2]) + " " + PrayerCalc.hhmm(jan[3]) + " " + PrayerCalc.hhmm(jan[4]));
        System.out.println("      Tanta 15/04 " + PrayerCalc.hhmm(apr[0]) + " " + PrayerCalc.hhmm(apr[1]) + " " + PrayerCalc.hhmm(apr[2]) + " " + PrayerCalc.hhmm(apr[3]) + " " + PrayerCalc.hhmm(apr[4]));
        System.out.println("      Tanta 15/07 " + PrayerCalc.hhmm(jul[0]) + " " + PrayerCalc.hhmm(jul[1]) + " " + PrayerCalc.hhmm(jul[2]) + " " + PrayerCalc.hhmm(jul[3]) + " " + PrayerCalc.hhmm(jul[4]));
        System.out.println("      Tanta 15/10 " + PrayerCalc.hhmm(oct[0]) + " " + PrayerCalc.hhmm(oct[1]) + " " + PrayerCalc.hhmm(oct[2]) + " " + PrayerCalc.hhmm(oct[3]) + " " + PrayerCalc.hhmm(oct[4]));
        System.out.println("      Tanta 15/12 " + PrayerCalc.hhmm(dec[0]) + " " + PrayerCalc.hhmm(dec[1]) + " " + PrayerCalc.hhmm(dec[2]) + " " + PrayerCalc.hhmm(dec[3]) + " " + PrayerCalc.hhmm(dec[4]));
        ok("prayer: January matches Egypt", near(jan, new int[]{5 * 60 + 22, 12 * 60 + 5, 14 * 60 + 56, 17 * 60 + 17, 18 * 60 + 39}));
        ok("prayer: April matches Egypt", near(apr, new int[]{3 * 60 + 57, 11 * 60 + 56, 15 * 60 + 31, 18 * 60 + 24, 19 * 60 + 45}));
        ok("prayer: July matches Egypt", near(jul, new int[]{4 * 60 + 19, 13 * 60 + 2, 16 * 60 + 40, 20 * 60 + 0, 21 * 60 + 32}));
        ok("prayer: October within two minutes", near(oct, new int[]{5 * 60 + 31, 12 * 60 + 42, 15 * 60 + 59, 18 * 60 + 25, 19 * 60 + 43}));
        ok("prayer: December within two minutes", near(dec, new int[]{5 * 60 + 13, 11 * 60 + 51, 14 * 60 + 38, 16 * 60 + 56, 18 * 60 + 20}));
        eq("prayer: five names", PrayerCalc.NAMES.length, 5);
        ok("prayer: times ordered", jan[0] < jan[1] && jan[1] < jan[2] && jan[2] < jan[3] && jan[3] < jan[4]);
        ok("prayer: summer fajr earlier than winter", jul[0] < jan[0]);
        eq("prayer: describe", Specs.describe(new Node("prayer").set("which", "maghrib")), "يجي وقت صلاة المغرب");
        ok("prayer: describe before", Specs.describe(new Node("prayer_before").set("which", "fajr")
                .set("minutes", "20").set("dir", "before")).contains("قبل صلاة الفجر"));
        ok("prayer: trigger matches same prayer", Engine.triggerMatches(
                new Node("prayer").set("which", "asr"), new Ev("prayer").put("which", "asr"), env(50, false, "", 12, 0, 1)));
        ok("prayer: trigger rejects other prayer", !Engine.triggerMatches(
                new Node("prayer").set("which", "asr"), new Ev("prayer").put("which", "isha"), env(50, false, "", 12, 0, 1)));
        boolean anyPrayer = false;
        for (Rule r : Recipes.all()) if (r.usesTrigger("prayer") || r.usesTrigger("prayer_before")) anyPrayer = true;
        ok("prayer: library uses computed prayer triggers", anyPrayer);

        // ---------- voice ----------
        ok("voice: wake word recognised", LocalParser.hasWakeWord(LocalParser.norm("يا مجد اقفل الواي فاي")));
        ok("voice: bare مجد recognised", LocalParser.hasWakeWord(LocalParser.norm("مجد")));
        ok("voice: ordinary sentence is not a wake word",
                !LocalParser.hasWakeWord(LocalParser.norm("الجو حلو النهاردة")));
        eq("voice: wake word stripped",
                LocalParser.stripWakeWord(LocalParser.norm("يا مجد اقفل الواي فاي")), "اقفل الواي فاي");
        eq("voice: wake word stripped, bare",
                LocalParser.stripWakeWord(LocalParser.norm("مجد شيل الصوت")), "شيل الصوت");
        LocalParser.Out v1 = LocalParser.parse("اقفل الواي فاي", new java.util.HashMap<String,String>(), true);
        ok("voice: imperative wifi command parses", v1.rule != null && !v1.rule.actions.isEmpty());
        LocalParser.Out v2 = LocalParser.parse("شيل الصوت", new java.util.HashMap<String,String>(), true);
        ok("voice: imperative silent parses", v2.rule != null && !v2.rule.actions.isEmpty());
        LocalParser.Out v3 = LocalParser.parse("حط المنبه سبعة", new java.util.HashMap<String,String>(), true);
        ok("voice: set alarm parses", v3.rule != null && !v3.rule.actions.isEmpty());
        LocalParser.Out v4 = LocalParser.parse("الجو عامل ايه النهاردة", new java.util.HashMap<String,String>(), true);
        ok("voice: small talk is not a command", v4.rule == null || v4.rule.actions.isEmpty());
        eq("voice: alarm described", Specs.describe(new Node("alarm").set("time", "07:00")), "منبه الساعة 7:00 ص");

        // ---------- Egyptian verb variants ----------
        ok("voice: «قفل الواي فاي»", LocalParser.parse("قفل الواي فاي",
                new java.util.HashMap<String,String>(), true).rule != null);
        ok("voice: «اطفي الواي فاي»", LocalParser.parse("اطفي الواي فاي",
                new java.util.HashMap<String,String>(), true).rule != null);
        ok("voice: «شيل الواي فاي»", LocalParser.parse("شيل الواي فاي",
                new java.util.HashMap<String,String>(), true).rule != null);
        ok("voice: «بطل البلوتوث»", LocalParser.parse("بطل البلوتوث",
                new java.util.HashMap<String,String>(), true).rule != null);
        ok("voice: «شغل البلوتوث»", LocalParser.parse("شغل البلوتوث",
                new java.util.HashMap<String,String>(), true).rule != null);
        ok("voice: «وصّل البلوتوث»", LocalParser.parse("وصّل البلوتوث",
                new java.util.HashMap<String,String>(), true).rule != null);
        eq("voice: punctuation stripped", LocalParser.norm("اقفل الواي فاي؟!"), "اقفل الواي فاي");
        ok("voice: one-letter slip tolerated", LocalParser.nearContains("وصل البلوتوس", "البلوتوث"));
        ok("voice: fuzzy does not cross word gaps", !LocalParser.nearContains("خلي الصوت عالي", "علي الصوت"));

        // ---------- the ten core voice commands, end to end ----------
        String[] core = {"اقفل الواي فاي", "افتح الواي فاي", "شيل الصوت", "وصي الصوت", "هدي الصوت",
                "نور الشاشة", "حط المنبه سبعة", "اقرا الاذكار", "مواقيت الصلاة", "اقفل البلوتوث"};
        int handled = 0;
        for (String c : core) {
            LocalParser.Out o = LocalParser.parse(c, new java.util.HashMap<String, String>(), true);
            if (o.rule != null && !o.rule.actions.isEmpty()) handled++;
            else {
                Rule g = LocalParser.bestLibraryMatch(c);
                if (g != null && !g.actions.isEmpty()) handled++;
            }
        }
        eq("voice: all ten core commands handled locally", handled, 10);
        eq("voice: prayer times described",
                Specs.describe(new Node("prayertimes")), "اقول مواقيت الصلاة");

        // ---------- streaming sentences ----------
        eq("stream: sentence cut at full stop", Net.sentenceCut("تمام كده. وبعدين"), 9);
        ok("stream: no cut inside a short fragment", Net.sentenceCut("تمام") < 0);
        ok("stream: arabic question mark cuts", Net.sentenceCut("ازاي أعمل كده؟ طيب") > 0);
        ok("stream: open sentence stays open", Net.sentenceCut("هفكرك تشرب مية") < 0);

        System.out.println();
        System.out.println("RESULT: " + pass + " passed, " + fail + " failed");
        if (fail > 0) {
            System.out.println("Failed: " + failures);
            System.exit(1);
        }
    }
}
