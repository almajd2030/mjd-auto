package com.almajd.auto;

import android.app.Activity;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

/**
 * Runs the real app code on the Android framework (Robolectric) and renders the
 * real screens to PNG so the UI can be inspected without a device.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33, manifest = Config.NONE)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class UiTest {

    private static final int W = 1080;
    private static final int H = 2200;

    @Before
    public void reset() throws Exception {
        java.lang.reflect.Field f = Store.class.getDeclaredField("I");
        f.setAccessible(true);
        f.set(null, null);
        java.lang.reflect.Field c = LogStore.class.getDeclaredField("cache");
        c.setAccessible(true);
        c.set(null, null);
    }

    private static TextView findText(View root, String s) {
        if (root instanceof TextView) {
            CharSequence t = ((TextView) root).getText();
            if (t != null && s.contentEquals(t)) return (TextView) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                TextView r = findText(g.getChildAt(i), s);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static android.widget.EditText findEdit(View root, String hintPart) {
        if (root instanceof android.widget.EditText) {
            CharSequence h = ((android.widget.EditText) root).getHint();
            if (h != null && h.toString().contains(hintPart)) return (android.widget.EditText) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.EditText r = findEdit(g.getChildAt(i), hintPart);
                if (r != null) return r;
            }
        }
        return null;
    }

    private static android.widget.ScrollView findScroll(View root) {
        if (root instanceof android.widget.ScrollView) return (android.widget.ScrollView) root;
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                android.widget.ScrollView r = findScroll(g.getChildAt(i));
                if (r != null) return r;
            }
        }
        return null;
    }

    private static void shot(Activity a, String name) throws Exception {
        View root = a.getWindow().getDecorView();
        root.measure(View.MeasureSpec.makeMeasureSpec(W, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(H, View.MeasureSpec.EXACTLY));
        root.layout(0, 0, W, H);
        Bitmap bmp = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        root.draw(canvas);
        File dir = new File("/workspace/mjdauto/shots");
        dir.mkdirs();
        FileOutputStream out = new FileOutputStream(new File(dir, name + ".png"));
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out);
        out.close();
        int nonBlank = 0;
        for (int y = 0; y < H; y += 17) {
            for (int x = 0; x < W; x += 17) {
                if (bmp.getPixel(x, y) != 0) nonBlank++;
            }
        }
        assertTrue("screen " + name + " rendered empty", nonBlank > 100);
    }


    @Test
    public void systemSpeechResultIsHandled() throws Exception {
        ActivityController<VoiceActivity> c = Robolectric.buildActivity(VoiceActivity.class).setup();
        VoiceActivity a = c.get();

        // press the Google-screen button, then hand back what that screen returns
        a.useGoogleScreen();
        org.robolectric.shadows.ShadowActivity.IntentForResult started =
                org.robolectric.Shadows.shadowOf(a).getNextStartedActivityForResult();
        assertNotNull("the app did not open the system speech screen", started);
        android.content.Intent request = started.intent;
        android.content.Intent data = new android.content.Intent();
        java.util.ArrayList<String> results = new java.util.ArrayList<String>();
        results.add("اقفل الواي فاي");
        data.putStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS, results);

        org.robolectric.Shadows.shadowOf(a).receiveResult(request, Activity.RESULT_OK, data);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();

        // the result reached the parser: the screen offers to run the understood command
        assertNotNull("speech result did not reach the parser",
                findText(a.getWindow().getDecorView(), "الأمر اللي فهمته"));
        assertNotNull("heard text not shown",
                findText(a.getWindow().getDecorView(), "«اقفل الواي فاي»"));
    }

    @Test
    public void screensRender() throws Exception {
        // first launch: nothing pre-seeded by hand — the app must fill itself
        ActivityController<MainActivity> c = Robolectric.buildActivity(MainActivity.class).setup();
        MainActivity main = c.get();
        assertNotNull("main activity created", main);
        Store store = Store.get(main);
        assertEquals("first launch seeds the ready set", Recipes.SEED.length, store.rules().size());
        int enabled = 0;
        for (Rule r : store.rules()) if (r.enabled) enabled++;
        assertEquals("seeded rules are enabled", Recipes.SEED.length, enabled);
        assertFalse("first launch log is not empty", LogStore.all(main).isEmpty());
        assertNotNull("title found", findText(main.getWindow().getDecorView(), "أتمتة المجد"));
        assertNotNull("setup card found",
                findText(main.getWindow().getDecorView(), "التطبيق شغال — " + Recipes.SEED.length + " أمر مفعّل من أول مرة"));
        shot(main, "01_first_launch");

        Rule ai = new Rule("توفير الطاقة عند انخفاض البطارية");
        ai.source = "ai";
        ai.triggers.add(new Node("battery_below").set("percent", "20"));
        ai.actions.add(new Node("brightness").set("percent", "30"));
        ai.actions.add(new Node("notify").set("title", "البطارية").set("text", "شغلنا التوفير"));
        store.add(ai);
        shot(main, "02_main");

        android.widget.ScrollView sv = findScroll(main.getWindow().getDecorView());
        if (sv != null) {
            sv.scrollTo(0, 100000);
            shot(main, "02b_prayer_card");
            sv.scrollTo(0, 0);
        }

        assertNotNull("seeded rule card found",
                findText(main.getWindow().getDecorView(), "الشاحن ← صامت"));

        TextView libTab = findText(main.getWindow().getDecorView(), "المكتبة");
        assertNotNull(libTab);
        ((View) libTab.getParent()).performClick();
        assertNotNull("library sections shown",
                findText(main.getWindow().getDecorView(), "الشحن والبطارية  (17)"));
        shot(main, "03_library");

        android.widget.EditText search = findEdit(main.getWindow().getDecorView(), "دوّر");
        assertNotNull("library search box found", search);
        search.setText("بطارية");
        shot(main, "03b_library_search");
        search.setText("");

        TextView logTab = findText(main.getWindow().getDecorView(), "السجل");
        assertNotNull(logTab);
        ((View) logTab.getParent()).performClick();
        shot(main, "04_log");

        TextView permTab = findText(main.getWindow().getDecorView(), "الصلاحيات");
        assertNotNull(permTab);
        ((View) permTab.getParent()).performClick();
        shot(main, "05_permissions");

        ActivityController<RuleEditActivity> e = Robolectric.buildActivity(RuleEditActivity.class).setup();
        shot(e.get(), "06_editor");

        ActivityController<NlActivity> n = Robolectric.buildActivity(NlActivity.class).setup();
        shot(n.get(), "07_ai_builder");

        ActivityController<VoiceActivity> vc = Robolectric.buildActivity(VoiceActivity.class).setup();
        shot(vc.get(), "08_voice_command");
        assertNotNull(findText(vc.get().getWindow().getDecorView(), "أمر صوتي"));
        assertNotNull("hands-free card missing",
                findText(vc.get().getWindow().getDecorView(), "الاستماع الدائم"));
        assertNotNull("recent card missing",
                findText(vc.get().getWindow().getDecorView(), "آخر اللي سمعته"));
        assertNotNull("empty log state missing",
                findText(vc.get().getWindow().getDecorView(), "لسه مبعتش حاجة — جرّب أي مثال تحت."));

        // the failure screen: what was heard plus the real reason
        vc.get().showRecognizerError(android.speech.SpeechRecognizer.ERROR_NO_MATCH, "اقفل الواي فاي");
        shot(vc.get(), "09_voice_error");
        assertNotNull(findText(vc.get().getWindow().getDecorView(), "سمعتك بس مش فاهم الكلام"));
        assertNotNull(findText(vc.get().getWindow().getDecorView(), "اللي سمعته: «اقفل الواي فاي»"));

        // the "مجد بيسمع" card on the home screen
        ActivityController<MainActivity> m2 = Robolectric.buildActivity(MainActivity.class).setup();
        assertNotNull("voice card missing", findText(m2.get().getWindow().getDecorView(), "مجد بيسمع"));
    }

    @Test
    public void pipelineRunsRuleAndLogs() {
        Activity host = Robolectric.setupActivity(Activity.class);
        Store store = Store.get(host);
        Rule r = new Rule("الشاحن ← اهتزاز");
        r.triggers.add(new Node("charger_on"));
        r.actions.add(new Node("vibrate").set("ms", "300"));
        r.actions.add(new Node("ringer").set("mode", "silent"));
        store.add(r);

        Firing.dispatch(host, new Ev("charger_on"));

        List<LogStore.Entry> log = LogStore.all(host);
        assertEquals("one log entry", 1, log.size());
        assertTrue("entry ok", log.get(0).ok);
        assertEquals("entry name", "الشاحن ← اهتزاز", log.get(0).ruleName);
        assertEquals("two action lines", 2, log.get(0).lines.size());
        assertTrue("action reported done", log.get(0).lines.get(0).endsWith("تم"));
        assertEquals("run count", 1, store.rules().get(0).runCount);
    }

    @Test
    public void constraintBlocksRun() {
        Activity host = Robolectric.setupActivity(Activity.class);
        Store store = Store.get(host);
        java.util.Calendar cal = java.util.Calendar.getInstance();
        int h = cal.get(java.util.Calendar.HOUR_OF_DAY);
        int from = (h + 2) % 24;
        int to = (h + 3) % 24;
        Rule r = new Rule("مش دلوقتي");
        r.triggers.add(new Node("charger_on"));
        r.actions.add(new Node("vibrate").set("ms", "100"));
        r.constraints.add(new Node("time_between")
                .set("from", TimeUtil.two(from) + ":00")
                .set("to", TimeUtil.two(to) + ":00"));
        store.add(r);

        Firing.dispatch(host, new Ev("charger_on"));
        List<LogStore.Entry> log = LogStore.all(host);
        assertEquals(1, log.size());
        assertFalse("blocked by constraint", log.get(0).ok);
        assertTrue(log.get(0).lines.get(0).contains("الشروط"));
    }

    @Test
    public void disabledRuleDoesNotRun() {
        Activity host = Robolectric.setupActivity(Activity.class);
        Store store = Store.get(host);
        Rule r = new Rule("مقفول");
        r.triggers.add(new Node("charger_on"));
        r.actions.add(new Node("vibrate").set("ms", "100"));
        r.enabled = false;
        store.add(r);
        Firing.dispatch(host, new Ev("charger_on"));
        assertEquals(0, LogStore.all(host).size());
    }

    @Test
    public void timeTriggerIsScheduledAhead() {
        Activity host = Robolectric.setupActivity(Activity.class);
        Rule r = new Rule("منبه الصبح");
        r.triggers.add(new Node("time").set("time", "07:00").set("days", ""));
        r.actions.add(new Node("notify").set("title", "صبح").set("text", "قوم"));
        long when = AlarmScheduler.nextFire(host, r);
        assertTrue("scheduled in the future", when > System.currentTimeMillis());
        assertTrue("within 8 days", when < System.currentTimeMillis() + 8L * 24 * 3600 * 1000);
        AlarmScheduler.rescheduleAll(host);
    }

    @Test
    public void actionsReportRealResults() {
        Activity host = Robolectric.setupActivity(Activity.class);
        assertEquals("تم", Runner.run(host, new Node("ringer").set("mode", "silent")));
        assertEquals("تم", Runner.run(host, new Node("ringer").set("mode", "normal")));
        assertEquals("تم", Runner.run(host, new Node("volume").set("stream", "media").set("percent", "40")));
        assertEquals("تم", Runner.run(host, new Node("vibrate").set("ms", "200")));
        String bright = Runner.run(host, new Node("brightness").set("percent", "50"));
        assertTrue("brightness runs or asks for its permission",
                bright.equals("تم") || bright.contains("صلاحية"));
        String wa = Runner.run(host, new Node("whatsapp").set("number", "12").set("text", "x"));
        assertTrue("bad number rejected", wa.contains("الرقم"));
    }

    @Test
    public void rulesSurviveReload() {
        Activity host = Robolectric.setupActivity(Activity.class);
        Store store = Store.get(host);
        Rule r = new Rule("حفظ");
        r.triggers.add(new Node("charger_on"));
        r.actions.add(new Node("speak").set("text", "أهلاً"));
        store.add(r);
        String raw = host.getSharedPreferences(Store.PREF, 0).getString("rules", "[]");
        List<Rule> back = RuleCodec.decodeRules(raw);
        assertEquals(1, back.size());
        assertEquals("حفظ", back.get(0).name);
        assertEquals("أهلاً", back.get(0).actions.get(0).get("text"));
    }
}
