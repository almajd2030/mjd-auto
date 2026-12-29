package com.almajd.auto;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Understands common Egyptian-Arabic automation sentences with no network at all.
 * Rule-based on purpose: it must never stop working when the model is unreachable.
 */
final class LocalParser {

    /** «يا مجد» (and bare «مجد») is the wake word for hands-free listening. */
    static boolean hasWakeWord(String norm) {
        return norm.contains("يا مجد") || norm.startsWith("مجد ") || norm.equals("مجد")
                || norm.contains("ي مجد") || norm.contains("يامجد");
    }

    static String stripWakeWord(String norm) {
        String s = norm;
        s = s.replace("يا مجد", " ").replace("يامجد", " ").replace("ي مجد", " ");
        if (s.trim().startsWith("مجد")) s = s.trim().substring(3);
        return s.trim();
    }
    private LocalParser() {
    }

    static final String[][] KNOWN_APPS = {
            {"يوتيوب", "com.google.android.youtube"},
            {"واتساب", "com.whatsapp"},
            {"فيسبوك", "com.facebook.katana"},
            {"خرائط", "com.google.android.apps.maps"},
            {"كروم", "com.android.chrome"},
            {"انستجرام", "com.instagram.android"},
            {"تليجرام", "org.telegram.messenger"},
            {"كاميرا", "com.google.android.GoogleCamera"},
            {"تليفون", "com.android.dialer"},
            {"رسايل", "com.google.android.apps.messaging"},
    };

    static class Out {
        Rule rule;
        String note = "";
    }

    static String norm(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= 0x0660 && c <= 0x0669) {          // ٠-٩
                sb.append((char) ('0' + (c - 0x0660)));
            } else if (c >= 0x06F0 && c <= 0x06F9) {   // ۰-۹
                sb.append((char) ('0' + (c - 0x06F0)));
            } else if (c == 'أ' || c == 'إ' || c == 'آ' || c == 'ٱ') {
                sb.append('ا');
            } else if (c == 'ى') {
                sb.append('ي');
            } else if (c == 'ة') {
                sb.append('ه');
            } else if (c == 'ـ' || (c >= 0x064B && c <= 0x0652) || c == 0x0670) {
                // tatweel and diacritics: drop
            } else {
                sb.append(Character.toLowerCase(c));
            }
        }
        String out = sb.toString();
        out = out.replace('؟', ' ').replace('?', ' ').replace('!', ' ').replace('،', ' ')
                .replace(',', ' ').replace('.', ' ').replace('؛', ' ').replace(':', ' ');
        return out.replaceAll("\\s+", " ").trim();
    }

    /** Best library rule when at least 70% of the words appear in it, else null. */
    static Rule bestLibraryMatch(String text) {
        String s = norm(text);
        String[] toks = s.split(" ");
        if (toks.length == 0) return null;
        Rule best = null;
        double bestScore = 0;
        for (Rule r : Recipes.all()) {
            StringBuilder hay = new StringBuilder(norm(r.name));
            for (Node n : r.actions) hay.append(" ").append(norm(Specs.describe(n)));
            for (Node n : r.triggers) hay.append(" ").append(norm(Specs.describe(n)));
            String h = hay.toString();
            int hit = 0;
            int counted = 0;
            for (String t : toks) {
                if (t.length() < 3) continue;
                counted++;
                if (h.contains(t)) hit++;
            }
            if (counted == 0) continue;
            double score = (double) hit / counted;
            if (score > bestScore) {
                bestScore = score;
                best = r;
            }
        }
        return bestScore >= 0.7 ? best : null;
    }

    static boolean has(String s, String... words) {
        for (String w : words) {
            if (s.contains(w)) return true;
            // speech recognition slips one letter now and then: allow it on long words
            if (w.length() >= 5 && nearContains(s, w)) return true;
        }
        return false;
    }

    /** True when a whole word of s differs from w (one word, 5+ letters) in at most one letter. */
    static boolean nearContains(String s, String w) {
        if (w.indexOf(' ') >= 0) return false;
        int n = w.length();
        if (n < 5) return false;
        for (int i = 0; i + n <= s.length(); i++) {
            if (i > 0 && s.charAt(i - 1) != ' ') continue;
            if (i + n < s.length() && s.charAt(i + n) != ' ') continue;
            int diff = 0;
            for (int j = 0; j < n && diff <= 1; j++) {
                if (s.charAt(i + j) != w.charAt(j)) diff++;
            }
            if (diff <= 1) return true;
        }
        return false;
    }

    static int firstNumber(String s, int def) {
        StringBuilder num = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '0' && c <= '9') num.append(c);
            else if (num.length() > 0) break;
        }
        if (num.length() == 0) return def;
        try {
            int v = Integer.parseInt(num.toString());
            return v >= 0 && v <= 100 ? v : def;
        } catch (Exception e) {
            return def;
        }
    }

    /** "8:30" / "الساعة 8" / "8 ص" -> "HH:mm" or "" */
    /** Spoken Egyptian hour words, e.g. «حط المنبه سبعة» -> 7. */
    static int hourWord(String s) {
        String[][] w = {
                {"حداشر", "11"}, {"اتناشر", "12"}, {"اثناشر", "12"}, {"عشره", "10"},
                {"سبعه", "7"}, {"سبعة", "7"}, {"تمانيه", "8"}, {"ثمانيه", "8"}, {"تسعه", "9"},
                {"سته", "6"}, {"خمسه", "5"}, {"اربعه", "4"}, {"أربعه", "4"}, {"تلاته", "3"}, {"ثلاثه", "3"},
                {"اتنين", "2"}, {"اثنين", "2"}, {"واحده", "1"}};
        for (String[] x : w) if (s.contains(x[0])) return Integer.parseInt(x[1]);
        return -1;
    }

    static String timeOf(String s) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("(\\d{1,2})\\s*[:.]\\s*(\\d{2})").matcher(s);
        if (m.find()) {
            int h = Integer.parseInt(m.group(1));
            int mi = Integer.parseInt(m.group(2));
            if (h <= 23 && mi <= 59) return TimeUtil.two(h) + ":" + TimeUtil.two(mi);
        }
        m = java.util.regex.Pattern.compile("(?:الساعه|الساعة|ساعه)\\s*(\\d{1,2})").matcher(s);
        if (m.find()) {
            int h = Integer.parseInt(m.group(1));
            if (h <= 23) return TimeUtil.two(h) + ":00";
        }
        int word = hourWord(s);
        if (word > 0) return TimeUtil.two(word) + ":00";
        m = java.util.regex.Pattern.compile("(\\d{1,2})\\s*(ص|م)").matcher(s);
        if (m.find()) {
            int h = Integer.parseInt(m.group(1));
            boolean pm = m.group(2).equals("م");
            if (h <= 12) {
                if (pm && h < 12) h += 12;
                if (!pm && h == 12) h = 0;
                return TimeUtil.two(h) + ":00";
            }
        }
        return "";
    }

    static String daysOf(String s) {
        String[][] map = {
                {"الاحد", "1"}, {"الاثنين", "2"}, {"الاتنين", "2"}, {"الثلاثاء", "3"},
                {"الاربعاء", "4"}, {"الخميس", "5"}, {"الجمعه", "6"}, {"السبت", "7"},
        };
        List<String> out = new ArrayList<String>();
        for (String[] d : map) {
            if (s.contains(d[0]) && !out.contains(d[1])) out.add(d[1]);
        }
        StringBuilder sb = new StringBuilder();
        for (String d : out) {
            if (sb.length() > 0) sb.append(",");
            sb.append(d);
        }
        return sb.toString();
    }

    static String quoted(String s) {
        java.util.regex.Matcher m = java.util.regex.Pattern
                .compile("[«\"“]([^»\"”]{2,120})[»\"”]").matcher(s);
        if (m.find()) return m.group(1).trim();
        return "";
    }

    static String knownApp(String s, Map<String, String> extra) {
        for (String[] a : KNOWN_APPS) {
            if (s.contains(a[0])) return a[1];
        }
        if (extra != null) {
            for (String name : extra.keySet()) {
                String n = norm(name);
                if (n.length() >= 3 && s.contains(n)) return extra.get(name);
            }
        }
        return "";
    }

    static String appNameOf(String s, Map<String, String> extra) {
        for (String[] a : KNOWN_APPS) if (s.contains(a[0])) return a[0];
        if (extra != null) {
            for (String name : extra.keySet()) {
                String n = norm(name);
                if (n.length() >= 3 && s.contains(n)) return name;
            }
        }
        return "";
    }

    /**
     * @param text  the user's Arabic sentence
     * @param apps  installed app labels -> package names (may be null)
     */
    static Out parse(String text, Map<String, String> apps) {
        return parse(text, apps, false);
    }

    /** @param allowNoTrigger true for spoken commands like "اقفل الواي فاي" */
    static Out parse(String text, Map<String, String> apps, boolean allowNoTrigger) {
        Out out = new Out();
        String s = norm(text);
        if (s.length() < 3) return out;

        List<Node> triggers = new ArrayList<Node>();
        List<Node> actions = new ArrayList<Node>();
        List<Node> constraints = new ArrayList<Node>();

        // ---------- triggers ----------
        if (has(s, "شاحن", "الشحن", "شحن", "اشحن")) {
            if (has(s, "فصل", "يشيل", "شيل", "نزع", "افصل")) {
                triggers.add(new Node("charger_off"));
            } else {
                triggers.add(new Node("charger_on"));
            }
        }
        if (has(s, "بطار")) {
            int pct = firstNumber(s, 20);
            if (has(s, "فوق", "اكتر", "اعلي", "اكثر", "تمتلي", "وصلت")) {
                triggers.add(new Node("battery_above").set("percent", String.valueOf(pct)));
            } else if (has(s, "تحت", "اقل", "تنزل", "نزلت", "وصلت ل", "قربت")) {
                triggers.add(new Node("battery_below").set("percent", String.valueOf(pct)));
            }
        }
        if (has(s, "واي فاي", "وايفاي", "wifi", "شبكه", "الشبكه")) {
            boolean off = has(s, "فصل", "خرجت", "قطعت", "بطلت");
            Node t = new Node(off ? "wifi_disconnect" : "wifi_connect");
            String q = quoted(s);
            if (q.length() > 0) t.set("ssid", q);
            else {
                java.util.regex.Matcher m = java.util.regex.Pattern
                        .compile("(?:شبكه|شبكة|واي فاي)\\s+([A-Za-z0-9_\\-]{2,32})").matcher(text);
                if (m.find()) t.set("ssid", m.group(1));
            }
            triggers.add(t);
        }
        if (has(s, "بلوتوث")) {
            boolean off = has(s, "فصل", "خرجت", "قطعت");
            Node t = new Node(off ? "bt_disconnect" : "bt_connect");
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("بلوتوث\\s+([A-Za-z0-9_\\- ]{2,24})").matcher(text);
            if (m.find()) t.set("device", m.group(1).trim());
            triggers.add(t);
        }
        String time = timeOf(s);
        if (time.length() > 0) {
            int hh = Integer.parseInt(time.substring(0, 2));
            if (has(s, "بالليل", "مساء", "بعد الضهر", "العشاء") && hh < 12) {
                time = TimeUtil.two(hh + 12) + time.substring(2);
            } else if (has(s, "الصبح", "صباح") && hh == 12) {
                time = "00" + time.substring(2);
            }
        }
        if (time.length() > 0 && has(s, "الساعه", "الساعة", "ساعه", "كل يوم", "الصبح", "بالليل", "الظهر", "المساء", "ص", "م")) {
            Node t = new Node("time").set("time", time);
            String days = daysOf(s);
            if (days.length() > 0) t.set("days", days);
            triggers.add(t);
        } else if (has(s, "كل يوم الصبح", "كل صباح")) {
            triggers.add(new Node("time").set("time", "07:00"));
        }
        if (has(s, "افتح تطبيق", "فتح تطبيق", "لما افتح", "لما اشغل", "لما أفتح")) {
            String pkg = knownApp(s, apps);
            if (pkg.length() > 0) {
                triggers.add(new Node("app_open").set("pkg", pkg).set("app", appNameOf(s, apps)));
            }
        }
        if (has(s, "قفل الشاشه", "الشاشه تقفل", "اقفل الشاشه")) triggers.add(new Node("screen_off"));
        else if (has(s, "فتح الشاشه", "الشاشه تفتح", "اصحي الشاشه")) triggers.add(new Node("screen_on"));
        if (has(s, "مكالمه جايه", "مكالمه وارده", "حد يتصل", "مكالمه")) triggers.add(new Node("call_in").set("who", ""));
        if (has(s, "اعاده تشغيل", "ريستارت")) triggers.add(new Node("boot"));

        // ---------- actions ----------
        // imperative spoken commands (no trigger needed)
        boolean wifiWord = has(s, "واي فاي", "وايفاي", "wifi", "الشبكه", "شبكه");
        boolean btWord = has(s, "بلوتوث");
        boolean closeWord = has(s, "اقفل", "قفل", "اقفلي", "اطفي", "طفّي", "طفي", "اقطع", "فصل",
                "شيل", "بطل", "عطل", "اوقف", "وقّف", "الغي");
        boolean openWord = has(s, "افتح", "افتحلي", "فتح", "شغل", "شغّل", "وصل", "وصّل", "ركب",
                "ركّب", "فعّل", "فعل");
        if (wifiWord && closeWord && !has(s, "لما")) {
            actions.add(new Node("wifi").set("state", "off"));
        } else if (wifiWord && openWord && !has(s, "لما")) {
            actions.add(new Node("wifi").set("state", "on"));
        }
        if (btWord && closeWord && !has(s, "لما")) {
            actions.add(new Node("bt").set("state", "off"));
        } else if (btWord && openWord && !has(s, "لما")) {
            actions.add(new Node("bt").set("state", "on"));
        }
        if (has(s, "شيل الصوت", "اقفل الصوت", "من غير صوت", "اسكت", "صامت", "على الصامت")) {
            actions.add(new Node("ringer").set("mode", "silent"));
        } else if (has(s, "اهتزاز", "فايبريت", "هز بس")) {
            actions.add(new Node("ringer").set("mode", "vibrate"));
        } else if (has(s, "رجّع الصوت", "رجع الصوت", "شغل الرنين", "عادي")) {
            actions.add(new Node("ringer").set("mode", "normal"));
        }
        if (has(s, "على الاخر", "ع الاخر", "اخر حاجه", "اقصى صوت", "اعلى صوت")) {
            actions.add(new Node("volume").set("stream", "media").set("percent", "100"));
        } else if (has(s, "وصي الصوت", "علي الصوت", "زود الصوت", "علي شويه")) {
            actions.add(new Node("volume").set("stream", "media").set("percent", "80"));
        } else if (has(s, "هدي", "وطي الصوت", "نزل الصوت", "هدي الصوت")) {
            actions.add(new Node("volume").set("stream", "media").set("percent", "30"));
        }
        if (has(s, "نور", "نوّر", "نور الشاشه", "خلي الشاشه نور")) {
            actions.add(new Node("brightness").set("percent", "100"));
        }
        if (has(s, "الاذكار", "اذكار", "اقرا الاذكار")) {
            actions.add(new Node("speak").set("text", "سبحان الله والحمد لله ولا إله إلا الله والله أكبر"));
        }
        if (has(s, "مواقيت", "ميعاد الصلاه", "امتي الصلاه", "وقت الصلاه", "الصلاه امتي")) {
            actions.add(new Node("prayertimes"));
        }
        if (has(s, "المنبه", "منبه", "نبهني")) {
            String at = timeOf(s);
            if (at.length() > 0) actions.add(new Node("alarm").set("time", at));
        }

        if (has(s, "صامت", "اسكت", "مكتوم")) actions.add(new Node("ringer").set("mode", "silent"));
        else if (has(s, "اهتزاز", "فايبريت")) actions.add(new Node("ringer").set("mode", "vibrate"));
        else if (has(s, "عادي", "رجع الصوت", "شغل الرنين", "صوت عالي")) actions.add(new Node("ringer").set("mode", "normal"));

        if (has(s, "توفير طاقه", "وفر الطاقه", "وفر البطاريه", "توفير الطاقه", "يوفر طاقه",
                "وفر طاقه", "توفير للطاقه", "طاقه")) {
            actions.add(new Node("brightness").set("percent", "30"));
            actions.add(new Node("dnd").set("state", "on"));
        }
        if (has(s, "عدم الازعاج", "مش ازعاج")) {
            boolean off = has(s, "اقفل", "اوقف", "الغاء", "شيل");
            actions.add(new Node("dnd").set("state", off ? "off" : "on"));
        }
        if (has(s, "سطوع", "اضاءه", "نور الشاشه")) {
            int pct = firstNumber(s, 70);
            actions.add(new Node("brightness").set("percent", String.valueOf(pct)));
        }
        if (has(s, "صوت الوسائط", "صوت الميديا", "صوت الاغاني")) {
            int pct = firstNumber(s, 60);
            actions.add(new Node("volume").set("stream", "media").set("percent", String.valueOf(pct)));
        } else if (has(s, "صوت الرنين", "صوت الجرس")) {
            int pct = firstNumber(s, 100);
            actions.add(new Node("volume").set("stream", "ring").set("percent", String.valueOf(pct)));
        }
        if (has(s, "بلّغني", "بلغني", "اعمل اشعار", "اشعار", "نبهني", "قوللي")) {
            String q = quoted(s);
            actions.add(new Node("notify").set("title", "أتمتة المجد")
                    .set("text", q.length() > 0 ? q : "الأمر اشتغل"));
        }
        if (has(s, "اقرا", "قول بصوت", "نطق", "صوت عالي لي")) {
            String q = quoted(s);
            actions.add(new Node("speak").set("text", q.length() > 0 ? q : "تم تنفيذ الأمر"));
        }
        if (has(s, "واتساب")) {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(\\+?\\d[\\d\\s\\-]{6,20})").matcher(text);
            if (m.find()) {
                actions.add(new Node("whatsapp")
                        .set("number", m.group(1).replaceAll("[^0-9]", ""))
                        .set("text", quoted(s)));
            }
        }
        if (has(s, "رابط", "لينك", "موقع")) {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(https?://\\S+)").matcher(text);
            if (m.find()) actions.add(new Node("url").set("url", m.group(1)));
        }
        if (has(s, "اهتز", "هز الموبايل")) actions.add(new Node("vibrate").set("ms", "500"));
        if (has(s, "شغل تطبيق", "افتح تطبيق", "تشغيل تطبيق")) {
            String pkg = knownApp(s, apps);
            if (pkg.length() > 0 && !has(s, "لما افتح")) {
                actions.add(new Node("launch").set("pkg", pkg).set("app", appNameOf(s, apps)));
            }
        }
        if (actions.isEmpty() && has(s, "واي فاي", "وايفاي")) {
            boolean on = has(s, "شغل", "افتح", "وصل");
            actions.add(new Node("wifi").set("state", on ? "on" : "off"));
        }
        if (actions.isEmpty() && has(s, "بلوتوث")) {
            boolean on = has(s, "شغل", "افتح", "وصل");
            actions.add(new Node("bt").set("state", on ? "on" : "off"));
        }

        // ---------- constraints ----------
        java.util.regex.Matcher between = java.util.regex.Pattern
                .compile("(?:بين|من)\\s*(\\d{1,2}(?::\\d{2})?)\\s*(?:و|ل|الي|إلى)\\s*(\\d{1,2}(?::\\d{2})?)")
                .matcher(s);
        if (between.find()) {
            String from = timeOf(between.group(1));
            String to = timeOf(between.group(2));
            if (from.length() > 0 && to.length() > 0) {
                constraints.add(new Node("time_between").set("from", from).set("to", to));
            }
        }
        String days = daysOf(s);
        if (days.length() > 0 && time.length() == 0) {
            constraints.add(new Node("days").set("days", days));
        }
        if (has(s, "الشاشه مقفوله", "الشاشه مقفول")) constraints.add(new Node("screen_locked"));
        if (has(s, "الشاشه مفتوحه")) constraints.add(new Node("screen_unlocked"));
        java.util.regex.Matcher battMin = java.util.regex.Pattern
                .compile("البطاريه (?:فوق|اكتر من|اعلي من)\\s*(\\d{1,3})").matcher(s);
        if (battMin.find()) {
            constraints.add(new Node("battery_min").set("percent", battMin.group(1)));
        }

        if (actions.isEmpty()) return out;
        if (triggers.isEmpty() && !allowNoTrigger) return out;

        Rule r = new Rule("");
        r.triggers = triggers;
        r.actions = actions;
        r.constraints = constraints;
        r.source = "local";
        r.name = nameFor(triggers, actions);
        out.rule = r;
        out.note = "فهمتها من غير نت.";
        return out;
    }

    static String nameFor(List<Node> triggers, List<Node> actions) {
        String t = Preview.joinNodes(triggers, " أو ");
        String a = Preview.joinNodes(actions, " + ");
        String name = t + " ← " + a;
        if (name.length() > 48) name = name.substring(0, 48).trim();
        return name;
    }

    /** Label -> package map for the installed apps, used to resolve "افتح يوتيوب". */
    static Map<String, String> appMapFrom(List<String[]> apps) {
        Map<String, String> m = new LinkedHashMap<String, String>();
        if (apps == null) return m;
        for (String[] a : apps) {
            if (a != null && a.length >= 2) m.put(a[0], a[1]);
        }
        return m;
    }
}
