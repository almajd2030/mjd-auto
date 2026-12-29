package com.almajd.auto;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Speaks one Arabic sentence, understands it locally, runs it and logs what it heard. */
public class VoiceActivity extends Activity {
    private static final int REQ_AUDIO = 9101;

    private TextView status;
    private TextView heardView;
    private LinearLayout result;
    private Btn3D micBtn;
    private SpeechRecognizer recognizer;
    private String lastHeard = "";
    private Rule parsed;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTheme(android.R.style.Theme_Material_NoActionBar);
        try {
            getWindow().setStatusBarColor(Ui.BG);
            getWindow().setNavigationBarColor(Ui.BG);
        } catch (Throwable ignored) {
        }
        setContentView(build());
    }

    private View build() {
        LinearLayout root = Ui.vbox(this);
        root.setBackground(Ui.vertical(Ui.BG_TOP, Ui.BG, this, 0));
        root.setFitsSystemWindows(true);

        LinearLayout header = Ui.hbox(this);
        header.setPadding(Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 14), Ui.dp(this, 8));
        TextView back = Ui.text(this, "←", 22, Ui.GOLD, true);
        back.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 12), 0);
        back.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        header.addView(back);
        header.addView(Ui.text(this, "أمر صوتي", 19, Ui.TEXT, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(header);

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout body = Ui.vbox(this);
        body.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 18));

        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "اتكلم وأنا أنفّذ", 15, Ui.GOLD, true));
        card.addView(Ui.muted(this, "مثال: «اقفل الواي فاي» · «شيل الصوت» · «وصّي الصوت على الآخر» · «نوّر الشاشة» · «حطّ المنبه ٧»"));
        card.addView(Ui.gap(this, 12));
        micBtn = Ui.btn(this, "🎤  اضغط واتكلم", Btn3D.PRIMARY);
        micBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startListening();
            }
        });
        card.addView(micBtn, Ui.full());
        card.addView(Ui.gap(this, 10));
        status = Ui.muted(this, "مستعد — دوس الزرار واتكلم");
        status.setGravity(Gravity.CENTER);
        card.addView(status);
        heardView = Ui.text(this, "", 15, Ui.TEXT, true);
        heardView.setGravity(Gravity.CENTER);
        card.addView(heardView);
        body.addView(card);
        body.addView(Ui.gap(this, 12));

        result = Ui.vbox(this);
        body.addView(result);

        LinearLayout ex = Ui.card(this);
        ex.addView(Ui.text(this, "جرّب تقول", 15, Ui.GOLD, true));
        ex.addView(Ui.muted(this, "دوس على أي جملة وأنا أنفّذها فورًا:"));
        String[] samples = {"اقفل الواي فاي", "شيل الصوت", "وصّي الصوت على الآخر",
                "هدّي الصوت", "نوّر الشاشة", "حطّ المنبه سبعة", "اقرا الأذكار",
                "مواقيت الصلاة", "الجو عامل إيه النهاردة؟"};
        for (int i = 0; i < samples.length; i++) {
            final String sample = samples[i];
            Btn3D b = Ui.btn(this, sample, Btn3D.OUTLINE);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    handle(sample);
                }
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            blp.topMargin = Ui.dp(this, 6);
            ex.addView(b, blp);
        }
        ex.addView(Ui.gap(this, 12));
        Btn3D hf = Ui.btn(this, "🔊  خلّيه يسمع على طول («يا مجد»)", Btn3D.OUTLINE);
        hf.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Build.VERSION.SDK_INT >= 23
                        && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                        != PackageManager.PERMISSION_GRANTED) {
                    askMic();
                    return;
                }
                VoiceService.start(VoiceActivity.this);
                Ui.toast(VoiceActivity.this, "قل «يا مجد» وأنا أرد");
            }
        });
        ex.addView(hf, Ui.full());
        body.addView(ex);

        sv.addView(body);
        root.addView(sv);
        return root;
    }

    private boolean hasMic() {
        return Build.VERSION.SDK_INT < 23
                || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void startListening() {
        if (!hasMic()) {
            askMic();
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.setText("الجهاز مفيهوش خدمة تعرّف صوتي — تقدر تكتب الأمر في الخانة العربية.");
            return;
        }
        try {
            if (recognizer == null) recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(listener);
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG");
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-EG");
            i.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false);
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            recognizer.startListening(i);
            status.setText("بسمع…");
            heardView.setText("");
            result.removeAllViews();
        } catch (Throwable t) {
            status.setText("مش قادر أفتح المايك — جرّب تاني.");
        }
    }

    private void askMic() {
        result.removeAllViews();
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "محتاج صلاحية المايك", 15, Ui.GOLD, true));
        card.addView(Ui.muted(this, "عشان أسمع الأمر الصوتي. الصلاحية بتستخدم في لحظة الكلام بس، ومفيش أي تسجيل بيتحفظ."));
        card.addView(Ui.gap(this, 10));
        Btn3D allow = Ui.btn(this, "اسمح بالمايك", Btn3D.PRIMARY);
        allow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (Build.VERSION.SDK_INT >= 23) {
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, REQ_AUDIO);
                }
            }
        });
        card.addView(allow, Ui.full());
        card.addView(Ui.gap(this, 8));
        Btn3D settings = Ui.btn(this, "افتح إعدادات الصلاحية", Btn3D.OUTLINE);
        settings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    Intent i = new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            android.net.Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                } catch (Throwable ignored) {
                }
            }
        });
        card.addView(settings, Ui.full());
        result.addView(card);
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] res) {
        super.onRequestPermissionsResult(code, perms, res);
        if (code == REQ_AUDIO) {
            if (hasMic()) startListening();
            else {
                status.setText("المايك مرفوض — فعّله من الإعدادات عشان الأوامر الصوتية تشتغل.");
                askMic();
            }
        }
    }

    private final RecognitionListener listener = new RecognitionListener() {
        @Override
        public void onReadyForSpeech(Bundle params) {
            status.setText("بسمع… اتكلم دلوقتي");
        }

        @Override
        public void onBeginningOfSpeech() {
        }

        @Override
        public void onRmsChanged(float rmsdB) {
        }

        @Override
        public void onBufferReceived(byte[] buffer) {
        }

        @Override
        public void onEndOfSpeech() {
            status.setText("بفهم…");
        }

        @Override
        public void onError(int error) {
            status.setText(error == SpeechRecognizer.ERROR_NO_MATCH
                    || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    ? "مسمعتش حاجة — دوس واتكلم تاني"
                    : "المايك مش متاح دلوقتي — جرّب تاني");
        }

        @Override
        public void onResults(Bundle results) {
            ArrayList<String> texts = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            String best = texts != null && !texts.isEmpty() ? texts.get(0) : "";
            handle(best);
        }

        @Override
        public void onPartialResults(Bundle partial) {
            ArrayList<String> texts = partial.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (texts != null && !texts.isEmpty()) heardView.setText("«" + texts.get(0) + "»");
        }

        @Override
        public void onEvent(int eventType, Bundle params) {
        }
    };

    private void handle(String text) {
        lastHeard = text == null ? "" : text.trim();
        heardView.setText(lastHeard.length() == 0 ? "" : "«" + lastHeard + "»");
        result.removeAllViews();
        if (lastHeard.length() == 0) {
            status.setText("مسمعتش حاجة — جرّب تاني");
            return;
        }
        parsed = LocalParser.parse(lastHeard,
                LocalParser.appMapFrom(ParamDialog.launcherApps(this)), true).rule;
        if (parsed == null || parsed.actions.isEmpty()) {
            showNotUnderstood();
            return;
        }
        showUnderstood();
    }

    private void showUnderstood() {
        status.setText("فهمت — نفّذ؟");
        LinearLayout card = Ui.card(this);
        card.setBackground(Ui.bgStroke(0xFF14130C, Ui.GOLD_DARK, this, 18, 1));
        card.addView(Ui.text(this, "الأمر اللي فهمته", 13, Ui.GOLD, true));
        card.addView(Ui.gap(this, 4));
        card.addView(Ui.text(this, Preview.joinNodes(parsed.actions, " + "), 15, Ui.TEXT, false));
        if (!parsed.constraints.isEmpty()) {
            card.addView(Ui.muted(this, "بشرط: " + Preview.joinNodes(parsed.constraints, " و")));
        }
        card.addView(Ui.gap(this, 10));
        Btn3D run = Ui.btn(this, "نفّذ دلوقتي", Btn3D.PRIMARY);
        run.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Firing.runVoice(VoiceActivity.this, parsed, lastHeard);
                status.setText("اتنفّذ ✓ — اتسجّل في السجل");
                Ui.toast(VoiceActivity.this, "اتنفّذ");
                result.removeAllViews();
                showAgain();
            }
        });
        card.addView(run, Ui.full());
        result.addView(card);
        result.addView(Ui.gap(this, 10));
        showAgain();
    }

    private void showAgain() {
        LinearLayout row = Ui.hbox(this);
        Btn3D again = Ui.btn(this, "🎤  قول تاني", Btn3D.OUTLINE);
        again.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startListening();
            }
        });
        Btn3D shortcut = Ui.btn(this, "حطّ الاختصار على الشاشة", Btn3D.OUTLINE);
        shortcut.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pinShortcut();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = Ui.dp(this, 4);
        lp.rightMargin = Ui.dp(this, 4);
        row.addView(again, new LinearLayout.LayoutParams(lp));
        row.addView(shortcut, new LinearLayout.LayoutParams(lp));
        result.addView(row);
    }

    private void showNotUnderstood() {
        status.setText("مش فاهم");
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "مش فاهم الأمر ده", 15, Ui.RED, true));
        card.addView(Ui.muted(this, "جرّب صيغة تانية، أو قول «شيل الصوت» / «اقفل الواي فاي» / «نوّر الشاشة»."));
        card.addView(Ui.gap(this, 8));
        List<Rule> near = suggest(lastHeard);
        if (!near.isEmpty()) {
            card.addView(Ui.text(this, "يمكن تقصد:", 13, Ui.GOLD, true));
            for (Rule r : near) {
                card.addView(Ui.muted(this, "• " + r.name + " — " + Preview.sentence(r)));
            }
        }
        card.addView(Ui.gap(this, 10));
        Btn3D again = Ui.btn(this, "🎤  جرّب تاني بالصوت", Btn3D.PRIMARY);
        again.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startListening();
            }
        });
        card.addView(again, Ui.full());
        result.addView(card);
    }

    /** The two library rules that look closest to what was said. */
    private List<Rule> suggest(String said) {
        String s = LocalParser.norm(said);
        List<Rule> all = Recipes.all();
        java.util.ArrayList<Rule> best = new java.util.ArrayList<Rule>();
        java.util.ArrayList<Integer> scores = new java.util.ArrayList<Integer>();
        for (Rule r : all) {
            String hay = LocalParser.norm(r.name + " " + Preview.sentence(r));
            int score = 0;
            for (String w : s.split(" ")) {
                if (w.length() < 3) continue;
                if (hay.contains(w)) score++;
            }
            if (score == 0) continue;
            int pos = 0;
            while (pos < scores.size() && scores.get(pos) >= score) pos++;
            best.add(pos, r);
            scores.add(pos, score);
            if (best.size() > 2) {
                best.remove(2);
                scores.remove(2);
            }
        }
        return best;
    }

    private void pinShortcut() {
        try {
            if (Build.VERSION.SDK_INT >= 26) {
                android.content.pm.ShortcutManager sm =
                        (android.content.pm.ShortcutManager) getSystemService(Context.SHORTCUT_SERVICE);
                if (sm != null && sm.isRequestPinShortcutSupported()) {
                    android.content.pm.ShortcutInfo si = new android.content.pm.ShortcutInfo.Builder(
                            this, "voice_now")
                            .setShortLabel("أمر صوتي")
                            .setLongLabel("أمر صوتي — أتمتة المجد")
                            .setIcon(android.graphics.drawable.Icon.createWithResource(this, R.mipmap.ic_launcher))
                            .setIntent(new Intent(this, VoiceActivity.class)
                                    .setAction(Intent.ACTION_MAIN))
                            .build();
                    sm.requestPinShortcut(si, null);
                    Ui.toast(this, "وافق على «إضافة» وهتلاقي الاختصار على الشاشة");
                    return;
                }
            }
            Ui.toast(this, "الجهاز مش بيدعم تثبيت الاختصار — هتلاقيه في قائمة التطبيقات (ضغطة طويلة على الأيقونة)");
        } catch (Throwable t) {
            Ui.toast(this, "مش قادر أحط الاختصار — ضغطة طويلة على أيقونة التطبيق");
        }
    }

    @Override
    protected void onDestroy() {
        try {
            if (recognizer != null) {
                recognizer.destroy();
                recognizer = null;
            }
        } catch (Throwable ignored) {
        }
        super.onDestroy();
    }
}
