package com.almajd.auto;

import java.util.ArrayList;
import java.util.List;

/**
 * Catalogue of every trigger, action and constraint the app understands.
 * Pure Java (no android.*) so the same table drives the UI, the preview text
 * and the server-side natural-language builder.
 */

class Param {
    static final int TEXT = 0;
    static final int NUMBER = 1;
    static final int TIME = 2;
    static final int DAYS = 3;
    static final int CHOICE = 4;
    static final int APP = 5;
    static final int PERCENT = 6;

    String key;
    String label;
    int kind;
    String def = "";
    String[] values;
    String[] labels;

    Param(String key, String label, int kind, String def) {
        this.key = key;
        this.label = label;
        this.kind = kind;
        this.def = def == null ? "" : def;
    }

    static Param choice(String key, String label, String[] values, String[] labels, String def) {
        Param p = new Param(key, label, CHOICE, def);
        p.values = values;
        p.labels = labels;
        return p;
    }

    String labelFor(String value) {
        if (values == null || labels == null) return value;
        for (int i = 0; i < values.length; i++) {
            if (values[i].equals(value)) return labels[i];
        }
        return value;
    }
}

class Spec {
    String type;
    String label;
    String emoji;
    String desc = "";
    List<Param> params = new ArrayList<Param>();

    Spec(String type, String label, String emoji) {
        this.type = type;
        this.label = label;
        this.emoji = emoji;
    }

    Spec p(Param... ps) {
        for (Param x : ps) params.add(x);
        return this;
    }

    Param param(String key) {
        for (Param p : params) if (p.key.equals(key)) return p;
        return null;
    }
}

final class Specs {
    private Specs() {
    }

    static final String[] RINGER_VALUES = {"silent", "vibrate", "normal"};
    static final String[] RINGER_LABELS = {"صامت", "اهتزاز", "عادي"};
    static final String[] STREAM_VALUES = {"media", "ring", "alarm"};
    static final String[] STREAM_LABELS = {"الوسائط", "الرنين", "المنبه"};
    static final String[] ONOFF_VALUES = {"on", "off"};
    static final String[] ONOFF_LABELS = {"تشغيل", "إيقاف"};

    static final List<Spec> TRIGGERS = new ArrayList<Spec>();
    static final List<Spec> ACTIONS = new ArrayList<Spec>();
    static final List<Spec> CONSTRAINTS = new ArrayList<Spec>();

    static {
        // ---------- triggers ----------
        TRIGGERS.add(new Spec("charger_on", "توصيل الشاحن", "🔌"));
        TRIGGERS.add(new Spec("charger_off", "فصل الشاحن", "🔋"));
        TRIGGERS.add(new Spec("battery_below", "البطارية تنزل عن", "🪫")
                .p(new Param("percent", "النسبة", Param.PERCENT, "20")));
        TRIGGERS.add(new Spec("battery_above", "البطارية توصل", "⚡")
                .p(new Param("percent", "النسبة", Param.PERCENT, "80")));
        TRIGGERS.add(new Spec("wifi_connect", "الاتصال بشبكة واي فاي", "📶")
                .p(new Param("ssid", "اسم الشبكة (فاضي = أي شبكة)", Param.TEXT, "")));
        TRIGGERS.add(new Spec("wifi_disconnect", "الفصل عن الواي فاي", "📴")
                .p(new Param("ssid", "اسم الشبكة (فاضي = أي شبكة)", Param.TEXT, "")));
        TRIGGERS.add(new Spec("bt_connect", "توصيل البلوتوث بجهاز", "🔵")
                .p(new Param("device", "اسم الجهاز (فاضي = أي جهاز)", Param.TEXT, "")));
        TRIGGERS.add(new Spec("bt_disconnect", "فصل البلوتوث", "⚪")
                .p(new Param("device", "اسم الجهاز (فاضي = أي جهاز)", Param.TEXT, "")));
        TRIGGERS.add(new Spec("time", "وقت محدد", "⏰")
                .p(new Param("time", "الساعة", Param.TIME, "08:00"),
                        new Param("days", "أيام الأسبوع (فاضي = كل يوم)", Param.DAYS, "")));
        TRIGGERS.add(new Spec("app_open", "فتح تطبيق معين", "📱")
                .p(new Param("pkg", "التطبيق", Param.APP, "")));
        TRIGGERS.add(new Spec("prayer", "وقت الصلاة", "🕌")
                .p(Param.choice("which", "الصلاة", PrayerCalc.KEYS, PrayerCalc.NAMES, "fajr")));
        TRIGGERS.add(new Spec("prayer_before", "قبل/بعد الصلاة بدقايق", "⏳")
                .p(Param.choice("which", "الصلاة", PrayerCalc.KEYS, PrayerCalc.NAMES, "fajr"),
                        new Param("minutes", "عدد الدقايق", Param.NUMBER, "15"),
                        Param.choice("dir", "قبل ولا بعد", new String[]{"before", "after"},
                                new String[]{"قبل", "بعد"}, "before")));
        TRIGGERS.add(new Spec("screen_on", "فتح الشاشة", "🔆"));
        TRIGGERS.add(new Spec("screen_off", "قفل الشاشة", "🌙"));
        TRIGGERS.add(new Spec("boot", "إعادة تشغيل الموبايل", "🔄"));
        TRIGGERS.add(new Spec("call_in", "مكالمة واردة", "📞")
                .p(new Param("who", "رقم أو جزء منه (فاضي = أي حد)", Param.TEXT, "")));
        TRIGGERS.add(new Spec("call_end", "انتهاء المكالمة", "☎️"));

        // ---------- actions ----------
        ACTIONS.add(new Spec("ringer", "وضع الصوت", "🔔")
                .p(Param.choice("mode", "الوضع", RINGER_VALUES, RINGER_LABELS, "silent")));
        ACTIONS.add(new Spec("volume", "مستوى الصوت", "🎚")
                .p(Param.choice("stream", "الصوت", STREAM_VALUES, STREAM_LABELS, "media"),
                        new Param("percent", "المستوى", Param.PERCENT, "50")));
        ACTIONS.add(new Spec("brightness", "السطوع", "💡")
                .p(new Param("percent", "النسبة", Param.PERCENT, "70")));
        ACTIONS.add(new Spec("wifi", "الواي فاي", "📶")
                .p(Param.choice("state", "الحالة", ONOFF_VALUES, ONOFF_LABELS, "off")));
        ACTIONS.add(new Spec("bt", "البلوتوث", "🔵")
                .p(Param.choice("state", "الحالة", ONOFF_VALUES, ONOFF_LABELS, "off")));
        ACTIONS.add(new Spec("dnd", "عدم الإزعاج", "🌙")
                .p(Param.choice("state", "الحالة", ONOFF_VALUES, ONOFF_LABELS, "on")));
        ACTIONS.add(new Spec("launch", "تشغيل تطبيق", "🚀")
                .p(new Param("pkg", "التطبيق", Param.APP, "")));
        ACTIONS.add(new Spec("url", "فتح رابط", "🌐")
                .p(new Param("url", "الرابط", Param.TEXT, "https://")));
        ACTIONS.add(new Spec("notify", "إشعار", "🔔")
                .p(new Param("title", "العنوان", Param.TEXT, "أتمتة المجد"),
                        new Param("text", "النص", Param.TEXT, "")));
        ACTIONS.add(new Spec("speak", "قراءة نص بصوت عالي", "🗣")
                .p(new Param("text", "النص", Param.TEXT, "")));
        ACTIONS.add(new Spec("vibrate", "اهتزاز", "📳")
                .p(new Param("ms", "المدة (مللي ثانية)", Param.NUMBER, "500")));
        ACTIONS.add(new Spec("prayertimes", "مواقيت الصلاة بصوت", "🕌"));
        ACTIONS.add(new Spec("alarm", "ظبط منبه", "⏰")
                .p(new Param("time", "الوقت", Param.TIME, "07:00")));
        ACTIONS.add(new Spec("whatsapp", "رسالة واتساب", "💬")
                .p(new Param("number", "الرقم بالكود الدولي", Param.TEXT, "20"),
                        new Param("text", "نص الرسالة", Param.TEXT, "")));

        // ---------- constraints ----------
        CONSTRAINTS.add(new Spec("time_between", "بين ساعتين", "⏳")
                .p(new Param("from", "من", Param.TIME, "08:00"),
                        new Param("to", "إلى", Param.TIME, "23:00")));
        CONSTRAINTS.add(new Spec("days", "أيام محددة", "📅")
                .p(new Param("days", "الأيام", Param.DAYS, "1,2,3,4,5")));
        CONSTRAINTS.add(new Spec("screen_locked", "الشاشة مقفولة", "🔒"));
        CONSTRAINTS.add(new Spec("screen_unlocked", "الشاشة مفتوحة", "🔓"));
        CONSTRAINTS.add(new Spec("wifi_ssid", "متصل بشبكة معينة", "📶")
                .p(new Param("ssid", "اسم الشبكة", Param.TEXT, "")));
        CONSTRAINTS.add(new Spec("battery_min", "البطارية أعلى من", "🔋")
                .p(new Param("percent", "النسبة", Param.PERCENT, "30")));
    }

    static Spec find(List<Spec> list, String type) {
        for (Spec s : list) if (s.type.equals(type)) return s;
        return null;
    }

    static Spec trigger(String type) {
        return find(TRIGGERS, type);
    }

    static Spec action(String type) {
        return find(ACTIONS, type);
    }

    static Spec constraint(String type) {
        return find(CONSTRAINTS, type);
    }

    static Spec any(String type) {
        Spec s = trigger(type);
        if (s != null) return s;
        s = action(type);
        if (s != null) return s;
        return constraint(type);
    }

    static String label(String type) {
        Spec s = any(type);
        return s == null ? type : s.label;
    }

    static String emoji(String type) {
        Spec s = any(type);
        return s == null ? "•" : s.emoji;
    }

    static boolean known(String type) {
        return any(type) != null;
    }

    /** One-line Arabic description of a trigger / action / constraint with its parameters. */
    static String describe(Node n) {
        String t = n.type;
        if (t.equals("charger_on")) return "توصل الشاحن";
        if (t.equals("charger_off")) return "تفصل الشاحن";
        if (t.equals("battery_below")) return "البطارية تنزل عن " + n.getInt("percent", 20) + "%";
        if (t.equals("battery_above")) return "البطارية توصل " + n.getInt("percent", 80) + "%";
        if (t.equals("wifi_connect")) {
            String s = n.get("ssid").trim();
            return s.length() == 0 ? "تتصل بأي شبكة واي فاي" : "تتصل بشبكة «" + s + "»";
        }
        if (t.equals("wifi_disconnect")) {
            String s = n.get("ssid").trim();
            return s.length() == 0 ? "تفصل الواي فاي" : "تفصل عن شبكة «" + s + "»";
        }
        if (t.equals("bt_connect")) {
            String s = n.get("device").trim();
            return s.length() == 0 ? "يتوصل البلوتوث بأي جهاز" : "يتوصل البلوتوث بـ «" + s + "»";
        }
        if (t.equals("bt_disconnect")) {
            String s = n.get("device").trim();
            return s.length() == 0 ? "يفصل البلوتوث" : "يفصل البلوتوث عن «" + s + "»";
        }
        if (t.equals("prayertimes")) return "اقول مواقيت الصلاة";
        if (t.equals("alarm")) return "منبه الساعة " + TimeUtil.pretty(n.get("time"));
        if (t.equals("time")) {
            String d = TimeUtil.daysLabel(n.get("days"));
            String base = "الساعة " + TimeUtil.pretty(n.get("time"));
            return d.length() == 0 ? base : base + " (" + d + ")";
        }
        if (t.equals("app_open")) return "تفتح تطبيق " + appLabel(n);
        if (t.equals("prayer")) return "يجي وقت صلاة " + PrayerCalc.nameOf(n.get("which"));
        if (t.equals("prayer_before")) {
            String d = "after".equals(n.get("dir")) ? "بعد" : "قبل";
            return d + " صلاة " + PrayerCalc.nameOf(n.get("which")) + " بـ" + n.getInt("minutes", 15) + " دقيقة";
        }
        if (t.equals("screen_on")) return "تفتح الشاشة";
        if (t.equals("screen_off")) return "تقفل الشاشة";
        if (t.equals("boot")) return "يعيد تشغيل الموبايل";
        if (t.equals("call_in")) {
            String w = n.get("who").trim();
            return w.length() == 0 ? "تجيلك مكالمة" : "تجيلك مكالمة من " + w;
        }
        if (t.equals("call_end")) return "تنتهي المكالمة";

        if (t.equals("ringer")) {
            String m = n.get("mode");
            return "وضع الصوت " + Param.choice("", "", RINGER_VALUES, RINGER_LABELS, "").labelFor(m);
        }
        if (t.equals("volume")) {
            String s = Param.choice("", "", STREAM_VALUES, STREAM_LABELS, "").labelFor(n.get("stream"));
            return "صوت " + s + " " + n.getInt("percent", 50) + "%";
        }
        if (t.equals("brightness")) return "السطوع " + n.getInt("percent", 70) + "%";
        if (t.equals("wifi")) return "الواي فاي " + onOff(n.get("state"));
        if (t.equals("bt")) return "البلوتوث " + onOff(n.get("state"));
        if (t.equals("dnd")) return "عدم الإزعاج " + onOff(n.get("state"));
        if (t.equals("launch")) return "تشغيل تطبيق " + appLabel(n);
        if (t.equals("url")) return "فتح رابط";
        if (t.equals("notify")) {
            String txt = n.get("text").trim();
            return txt.length() == 0 ? "إشعار" : "إشعار «" + cut(txt, 30) + "»";
        }
        if (t.equals("speak")) {
            String txt = n.get("text").trim();
            return txt.length() == 0 ? "قراءة نص" : "قراءة «" + cut(txt, 30) + "»";
        }
        if (t.equals("vibrate")) return "اهتزاز " + n.getInt("ms", 500) + " مللي";
        if (t.equals("whatsapp")) return "رسالة واتساب لـ " + n.get("number");

        if (t.equals("time_between"))
            return "الوقت بين " + TimeUtil.pretty(n.get("from")) + " و" + TimeUtil.pretty(n.get("to"));
        if (t.equals("days")) {
            String d = TimeUtil.daysLabel(n.get("days"));
            return d.length() == 0 ? "أي يوم" : "يوم " + d;
        }
        if (t.equals("screen_locked")) return "الشاشة مقفولة";
        if (t.equals("screen_unlocked")) return "الشاشة مفتوحة";
        if (t.equals("wifi_ssid")) return "متصل بشبكة «" + n.get("ssid") + "»";
        if (t.equals("battery_min")) return "البطارية أعلى من " + n.getInt("percent", 30) + "%";
        return t;
    }

    static String onOff(String v) {
        return "on".equals(v) ? "يتشغّل" : "يتقفل";
    }

    static String appLabel(Node n) {
        String name = n.get("app").trim();
        if (name.length() > 0) return name;
        String pkg = n.get("pkg").trim();
        return pkg.length() == 0 ? "…" : pkg;
    }

    static String cut(String s, int max) {
        if (s == null) return "";
        s = s.replace("\n", " ").trim();
        return s.length() <= max ? s : s.substring(0, max) + "…";
    }
}
