package com.almajd.auto;

import java.util.ArrayList;
import java.util.List;

/** Ready-made Arabic automation recipes — one tap to add. */
final class Recipes {
    private Recipes() {
    }

    static Node n(String type, String... kv) {
        Node node = new Node(type);
        for (int i = 0; i + 1 < kv.length; i += 2) node.set(kv[i], kv[i + 1]);
        return node;
    }

    static Rule r(String id, String name, Node[] triggers, Node[] actions, Node[] constraints) {
        Rule rule = new Rule(name);
        rule.id = id;
        rule.source = "recipe";
        for (Node t : triggers) rule.triggers.add(t);
        for (Node a : actions) rule.actions.add(a);
        for (Node c : constraints) rule.constraints.add(c);
        return rule;
    }

    static final String[][] DAYS_ALL = null;

    static List<Rule> all() {
        List<Rule> list = new ArrayList<Rule>();

        list.add(r("rc_charger_silent", "الشاحن ← صامت",
                new Node[]{n("charger_on")},
                new Node[]{n("ringer", "mode", "silent"), n("vibrate", "ms", "150"),
                        n("notify", "title", "أتمتة المجد", "text", "الشاحن اتوصل — الموبايل بقى صامت")},
                new Node[]{}));

        list.add(r("rc_charger_normal", "فصل الشاحن ← رجّع الصوت",
                new Node[]{n("charger_off")},
                new Node[]{n("ringer", "mode", "normal"), n("volume", "stream", "ring", "percent", "100")},
                new Node[]{}));

        list.add(r("rc_battery_save", "بطارية ٢٠٪ ← توفير طاقة",
                new Node[]{n("battery_below", "percent", "20")},
                new Node[]{n("brightness", "percent", "30"), n("dnd", "state", "on"),
                        n("notify", "title", "البطارية قربت تخلص", "text", "شغّلت توفير الطاقة: سطوع ٣٠٪ وعدم إزعاج")},
                new Node[]{}));

        list.add(r("rc_home_wifi_loud", "واي فاي البيت ← صوت عالي",
                new Node[]{n("wifi_connect", "ssid", "")},
                new Node[]{n("ringer", "mode", "normal"), n("volume", "stream", "ring", "percent", "100")},
                new Node[]{}));

        list.add(r("rc_work_bright", "وصلت الشغل ← سطوع ٧٥٪ وإشعار",
                new Node[]{n("wifi_connect", "ssid", "")},
                new Node[]{n("brightness", "percent", "75"),
                        n("notify", "title", "وصلت الشغل", "text", "السطوع اتظبط على ٧٥٪ — يوم سعيد")},
                new Node[]{n("days", "days", "1,2,3,4,5")}));

        list.add(r("rc_night_dnd", "بالليل ← عدم الإزعاج",
                new Node[]{n("time", "time", "23:00", "days", "")},
                new Node[]{n("dnd", "state", "on"), n("ringer", "mode", "silent"),
                        n("brightness", "percent", "20")},
                new Node[]{}));

        list.add(r("rc_morning_reset", "الصبح ← رجّع كل حاجة",
                new Node[]{n("time", "time", "07:00", "days", "")},
                new Node[]{n("dnd", "state", "off"), n("ringer", "mode", "normal"),
                        n("brightness", "percent", "80"),
                        n("speak", "text", "صباح الخير يا محمود، يومك سعيد")},
                new Node[]{}));

        list.add(r("rc_bt_car", "بلوتوث العربية ← خرائط وإشعار",
                new Node[]{n("bt_connect", "device", "")},
                new Node[]{n("brightness", "percent", "90"),
                        n("launch", "pkg", "com.google.android.apps.maps", "app", "خرائط جوجل"),
                        n("notify", "title", "وصلت العربية", "text", "فتحت الخرائط وجهزت السطوع")},
                new Node[]{}));

        list.add(r("rc_screen_off_silent", "قفل الشاشة ← صامت",
                new Node[]{n("screen_off")},
                new Node[]{n("ringer", "mode", "silent")},
                new Node[]{n("time_between", "from", "22:00", "to", "07:00")}));

        list.add(r("rc_screen_on_greet", "فتح الشاشة الصبح ← قراءة الترحيب",
                new Node[]{n("screen_on")},
                new Node[]{n("speak", "text", "صباح الخير")},
                new Node[]{n("time_between", "from", "06:00", "to", "10:00")}));

        list.add(r("rc_youtube_bright", "فتح يوتيوب ← سطوع عالي",
                new Node[]{n("app_open", "pkg", "com.google.android.youtube", "app", "يوتيوب")},
                new Node[]{n("brightness", "percent", "90"), n("volume", "stream", "media", "percent", "70")},
                new Node[]{}));

        list.add(r("rc_call_dim", "مكالمة واردة ← سطوع خفيف واهتزاز",
                new Node[]{n("call_in", "who", "")},
                new Node[]{n("brightness", "percent", "40"), n("vibrate", "ms", "300")},
                new Node[]{}));

        list.add(r("rc_call_end_restore", "بعد المكالمة ← رجّع السطوع والصوت",
                new Node[]{n("call_end")},
                new Node[]{n("ringer", "mode", "normal"), n("brightness", "percent", "70")},
                new Node[]{}));

        list.add(r("rc_boot_ready", "بعد إعادة التشغيل ← إشعار جاهزية",
                new Node[]{n("boot")},
                new Node[]{n("notify", "title", "أتمتة المجد", "text", "رجعت شغالة بعد إعادة التشغيل")},
                new Node[]{}));

        list.add(r("rc_battery_full", "البطارية ٩٠٪ ← بلّغني",
                new Node[]{n("battery_above", "percent", "90")},
                new Node[]{n("notify", "title", "البطارية تمّت", "text", "تقدر تفصل الشاحن دلوقتي"),
                        n("vibrate", "ms", "200")},
                new Node[]{}));

        list.add(r("rc_wifi_off_data", "فصل الواي فاي ← بلّغني",
                new Node[]{n("wifi_disconnect", "ssid", "")},
                new Node[]{n("notify", "title", "الواي فاي فصل", "text", "راجع اتصالك بالنت")},
                new Node[]{}));

        return list;
    }
}
