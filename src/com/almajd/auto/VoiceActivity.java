package com.almajd.auto;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.Bundle;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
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
    private TextToSpeech tts;
    private final List<String[]> history = new ArrayList<String[]>();
    private Switch hfSwitch;
    private TextView hfState;
    private LinearLayout recentBox;
    private final Handler dots = new Handler(Looper.getMainLooper());
    private int dotPhase = 0;
    private boolean listeningNow = false;
    private boolean onDeviceMode = false;
    private boolean fromLibrary = false;
    private TextView engineView;
    private static final int REQ_SYSTEM_SPEECH = 7301;
    private final Runnable dotTick = new Runnable() {
        @Override
        public void run() {
            if (!listeningNow) return;
            dotPhase = (dotPhase + 1) % 4;
            String d = dotPhase == 0 ? "…" : dotPhase == 1 ? "·…" : dotPhase == 2 ? "··…" : "···";
            status.setText("بسمعك" + d + "  اتكلم");
            dots.postDelayed(this, 450);
        }
    };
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
        if (getIntent() != null && getIntent().getBooleanExtra("listen_now", false)) {
            dots.postDelayed(new Runnable() {
                @Override
                public void run() {
                    startListening();
                }
            }, 250);
        }
        new Thread(new Runnable() {
            @Override
            public void run() {
                Net.ping();
            }
        }).start();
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
        card.addView(Ui.muted(this, "«اقفل الواي فاي» · «شيل الصوت» · «حطّ المنبه سبعة»"));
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
        engineView = Ui.muted(this, "المحرك: من النت · آخر حدث: لسه ما بدأتش");
        engineView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams evlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        evlp.topMargin = Ui.dp(this, 4);
        card.addView(engineView, evlp);
        heardView = Ui.text(this, "", 15, Ui.TEXT, true);
        heardView.setGravity(Gravity.CENTER);
        card.addView(heardView);
        card.addView(Ui.gap(this, 8));
        LinearLayout typeRow = Ui.hbox(this);
        final EditText typed = new EditText(this);
        typed.setHint("أو اكتب الأمر هنا");
        typed.setHintTextColor(Ui.MUTED);
        typed.setTextColor(Ui.TEXT);
        typed.setTextSize(14);
        typeRow.addView(typed, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Btn3D send = Ui.btn(this, "نفّذ", Btn3D.OUTLINE);
        send.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String t = typed.getText().toString().trim();
                if (t.length() < 2) {
                    Ui.toast(VoiceActivity.this, "اكتب الأمر الأول");
                    return;
                }
                typed.setText("");
                handle(t);
            }
        });
        LinearLayout.LayoutParams slp2 = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp2.leftMargin = Ui.dp(this, 8);
        typeRow.addView(send, slp2);
        card.addView(typeRow);
        body.addView(card);
        body.addView(Ui.gap(this, 12));

        result = Ui.vbox(this);
        body.addView(result);

        body.addView(handsFreeCard());
        body.addView(Ui.gap(this, 12));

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
        body.addView(ex);
        body.addView(Ui.gap(this, 12));

        body.addView(recentCard());
        body.addView(Ui.gap(this, 12));

        LinearLayout ask = Ui.card(this);
        ask.addView(Ui.text(this, "مش لاقي أمر؟ اسألني أي حاجة", 15, Ui.GOLD, true));
        ask.addView(Ui.muted(this, "أي كلام مش أمر بيتحوّل محادثة، وأنا أرد عليك بصوت."));
        ask.addView(Ui.gap(this, 8));
        Btn3D askBtn = Ui.btn(this, "🗣  اسألني بالصوت", Btn3D.OUTLINE);
        askBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (!hasMic()) {
                    askMic();
                    return;
                }
                status.setText("برد عليك…");
                VoiceService.start(VoiceActivity.this);
                Ui.toast(VoiceActivity.this, "قل «يا مجد» وبعدها سؤالك");
            }
        });
        ask.addView(askBtn, Ui.full());
        body.addView(ask);
        body.addView(Ui.gap(this, 12));
        body.addView(understandsCard());
        body.addView(Ui.gap(this, 12));
        body.addView(chatPreviewCard());
        body.addView(Ui.gap(this, 12));
        body.addView(statusCard());

        sv.addView(body);
        root.addView(sv);
        return root;
    }

    /** What the voice parser understands, by family. */
    private View understandsCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "اللي بفهمه بالصوت", 15, Ui.GOLD, true));
        String[][] rows = {
                {"التحكم", "الواي فاي، البلوتوث، الصوت، السطوع، عدم الإزعاج، وضع الطيران"},
                {"التطبيقات", "افتح يوتيوب، واتساب، فيسبوك، الكاميرا… وأي تطبيق على الموبايل"},
                {"التذكير", "حطّ المنبه، نبهني بعد نص ساعة، مواقيت الصلاة"},
                {"الكلام", "اقرا الأذكار، قول جملة بصوت عالي"},
                {"الأسئلة", "أي سؤال مش أمر → محادثة ورد بصوت"}};
        for (String[] r : rows) {
            LinearLayout row = Ui.vbox(this);
            row.addView(Ui.text(this, r[0], 13, Ui.GOLD_LIGHT, true));
            row.addView(Ui.muted(this, r[1]));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 7);
            row.setLayoutParams(lp);
            card.addView(row);
        }
        card.addView(Ui.gap(this, 4));
        card.addView(Ui.muted(this, "ولو الأمر مش من دول، المكتبة فيها ٢٠٧ أمر جاهز تنفّذهم بضغطة."));
        return card;
    }

    /** Shows what a spoken conversation looks like, without needing the network. */
    private View chatPreviewCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "شكل المحادثة", 15, Ui.GOLD, true));
        card.addView(Ui.gap(this, 8));
        card.addView(bubble("إنت: يا مجد، الجو عامل إيه النهاردة؟", false));
        card.addView(bubble("مجد: النهاردة دافي وشمس، ودرجة الحرارة حوالي ٢٢. خد جاكيت خفيف بالليل.", true));
        card.addView(Ui.gap(this, 6));
        card.addView(Ui.muted(this, "الرد بيقولُه بصوت عالي، وبيتسجل في السجل زي أي أمر."));
        return card;
    }

    private View bubble(String text, boolean mine) {
        TextView t = Ui.text(this, text, 13, mine ? Ui.GOLD_LIGHT : Ui.TEXT, false);
        t.setPadding(Ui.dp(this, 12), Ui.dp(this, 9), Ui.dp(this, 12), Ui.dp(this, 9));
        t.setBackground(Ui.bgStroke(mine ? 0xFF1B1A10 : Ui.CARD2, mine ? Ui.GOLD_DARK : Ui.LINE,
                this, 14, 1));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 6);
        t.setLayoutParams(lp);
        return t;
    }

    private View statusCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "الحالة على الموبايل ده", 15, Ui.GOLD, true));
        card.addView(Ui.gap(this, 6));
        boolean mic = hasMic();
        card.addView(statusRow("المايك", mic ? "متاح ✓" : "محتاج صلاحية", mic ? Ui.GREEN : Ui.RED));
        boolean hf = Store.get(this).voiceOn() && VoiceService.running;
        card.addView(statusRow("الاستماع الدائم", hf ? "شغال ✓" : "واقف — تقدر تشغّله من فوق",
                hf ? Ui.GREEN : Ui.MUTED));
        card.addView(Ui.gap(this, 10));
        LinearLayout row = Ui.hbox(this);
        Btn3D test = Ui.btn(this, "🔊 اختبر صوت الرد", Btn3D.OUTLINE);
        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                speakTest();
            }
        });
        Btn3D install = Ui.btn(this, "ثبّت صوت عربي", Btn3D.OUTLINE);
        install.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openTtsInstall();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = Ui.dp(this, 4);
        lp.rightMargin = Ui.dp(this, 4);
        row.addView(test, new LinearLayout.LayoutParams(lp));
        row.addView(install, new LinearLayout.LayoutParams(lp));
        card.addView(row);
        return card;
    }

    private View statusRow(String label, String value, int color) {
        LinearLayout row = Ui.hbox(this);
        row.addView(Ui.text(this, label, 13, Ui.MUTED, false),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(Ui.text(this, value, 13, color, true));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 4);
        row.setLayoutParams(lp);
        return row;
    }

    private void speakTest() {
        try {
            final android.speech.tts.TextToSpeech t = new android.speech.tts.TextToSpeech(this,
                    new android.speech.tts.TextToSpeech.OnInitListener() {
                        @Override
                        public void onInit(int state) {
                            // handled on first speak
                        }
                    });
            t.setLanguage(new Locale("ar", "EG"));
            t.speak("أهلاً يا محمود، أنا مجد. صوت الرد شغال.",
                    android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "voicetest");
            Ui.toast(this, "لو مسمعتش حاجة، دوس «ثبّت صوت عربي»");
        } catch (Throwable e) {
            Ui.toast(this, "صوت الرد مش متاح — دوس «ثبّت صوت عربي»");
        }
    }

    private void openTtsInstall() {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW,
                    android.net.Uri.parse("market://details?id=com.google.android.tts")));
        } catch (Throwable e) {
            try {
                startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                        "https://play.google.com/store/apps/details?id=com.google.android.tts")));
            } catch (Throwable ignored) {
            }
        }
    }

    private View handsFreeCard() {
        LinearLayout card = Ui.card(this);
        card.setBackground(Ui.bgStroke(0xFF101722, 0xFF2C4A6B, this, 18, 1));
        LinearLayout top = Ui.hbox(this);
        top.addView(Ui.text(this, "الاستماع الدائم", 15, Ui.GOLD, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        hfSwitch = new Switch(this);
        hfSwitch.setChecked(Store.get(this).voiceOn() && VoiceService.running);
        hfSwitch.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                if (on) {
                    if (!hasMic()) {
                        b.setChecked(false);
                        askMic();
                        return;
                    }
                    VoiceService.start(VoiceActivity.this);
                    Ui.toast(VoiceActivity.this, "قل «يا مجد» وأنا أرد");
                } else {
                    VoiceService.stop(VoiceActivity.this);
                }
                refreshHandsFree();
            }
        });
        top.addView(hfSwitch);
        card.addView(top);
        card.addView(Ui.muted(this, "قول «يا مجد» في أي وقت، وأنا أسمعك وأرد."));
        hfState = Ui.text(this, "", 13, Ui.MUTED, false);
        LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        slp.topMargin = Ui.dp(this, 6);
        card.addView(hfState, slp);
        refreshHandsFree();
        return card;
    }

    private void refreshHandsFree() {
        if (hfState == null) return;
        boolean on = Store.get(this).voiceOn() && VoiceService.running;
        if (hfSwitch != null && hfSwitch.isChecked() != on) hfSwitch.setChecked(on);
        hfState.setText(on ? "● بيسمع دلوقتي — شغال" : "○ واقف — السويتش بيشغّله");
        hfState.setTextColor(on ? Ui.GREEN : Ui.MUTED);
    }

    private View recentCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "آخر اللي سمعته", 15, Ui.GOLD, true));
        card.addView(Ui.gap(this, 6));
        recentBox = Ui.vbox(this);
        card.addView(recentBox);
        fillRecent();
        return card;
    }

    private void fillRecent() {
        if (recentBox == null) return;
        recentBox.removeAllViews();
        SimpleDateFormat f = new SimpleDateFormat("HH:mm", Locale.US);
        int shown = 0;
        for (LogStore.Entry e : LogStore.all(this)) {
            if (e.ruleName == null || !e.ruleName.startsWith("\uD83C\uDFA4")) continue;
            String said = "";
            boolean chatReply = false;
            for (String line : e.lines) {
                if (line.startsWith("سمعت:") && said.length() == 0) {
                    said = line.substring(line.indexOf(':') + 1).trim();
                }
                if (line.startsWith("رد:")) chatReply = true;
            }
            if (said.length() == 0) continue;
            LinearLayout row = Ui.hbox(this);
            row.addView(Ui.text(this, said, 13, Ui.TEXT, false),
                    new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            String verdictText = chatReply ? "رد" : (e.ok ? "نفّذ" : "مش فاهم");
            TextView verdict = Ui.text(this, verdictText, 12,
                    (chatReply || e.ok) ? Ui.GREEN : Ui.RED, true);
            LinearLayout.LayoutParams vlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            vlp.rightMargin = Ui.dp(this, 8);
            row.addView(verdict, vlp);
            row.addView(Ui.text(this, f.format(new Date(e.ts)), 11, Ui.MUTED, false));
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.topMargin = Ui.dp(this, 5);
            recentBox.addView(row, rlp);
            if (++shown == 5) break;
        }
        if (shown == 0) recentBox.addView(Ui.muted(this, "لسه مبعتش حاجة — جرّب أي مثال تحت."));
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
            status.setText("الموبايل مفيهوش خدمة تعرّف صوت — نزّل Google");
            noRecognizerCard();
            return;
        }
        heardView.setText("");
        result.removeAllViews();
        beginAttempt(false);
    }

    /**
     * One recognition attempt with a brand new recognizer. On-device is only used when the
     * phone really has it; any failure of it falls straight back to the cloud recognizer.
     */
    private void beginAttempt(boolean forceCloud) {
        try {
            if (recognizer != null) {
                try {
                    recognizer.destroy();
                } catch (Throwable ignored) {
                }
                recognizer = null;
            }
            recognizer = makeRecognizer(forceCloud);
            recognizer.setRecognitionListener(listener);
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG");
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-EG");
            i.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false);
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            i.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, false);
            recognizer.startListening(i);
            listeningNow = true;
            dotPhase = 0;
            status.setText("بسمعك…  اتكلم");
            if (engineView != null) {
                engineView.setText("المحرك: " + (onDeviceMode ? "على الموبايل" : "من النت")
                        + " · آخر حدث: بدأ الاستماع");
            }
            dots.removeCallbacks(dotTick);
            dots.postDelayed(dotTick, 450);
            armWatchdog();
        } catch (Throwable t) {
            status.setText("في حاجة ماسكة المايك [client]");
            logFail(lastHeard, "client: " + t.getClass().getSimpleName());
            if (!forceCloud) {
                onDeviceMode = false;
                dots.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        beginAttempt(true);
                    }
                }, 300);
            } else {
                openSystemRecognizer();
            }
        }
    }

    /** If nothing at all arrives in 5s, hand over to the system speech screen. */
    private void armWatchdog() {
        dots.removeCallbacks(watchdog);
        dots.postDelayed(watchdog, 5000);
    }

    private final Runnable watchdog = new Runnable() {
        @Override
        public void run() {
            if (!listeningNow || lastHeard.length() > 0) return;
            if (engineView != null) engineView.setText("المحرك: مفيش رد في ٥ ثواني — بفتح شاشة جوجل");
            logFail("", "watchdog_5s");
            try {
                if (recognizer != null) recognizer.cancel();
            } catch (Throwable ignored) {
            }
            openSystemRecognizer();
        }
    };

    /** The guaranteed path: Google's own speech screen. */
    private void openSystemRecognizer() {
        listeningNow = false;
        dots.removeCallbacks(dotTick);
        dots.removeCallbacks(watchdog);
        try {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG");
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-EG");
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            i.putExtra(RecognizerIntent.EXTRA_PROMPT, "اتكلم وأنا أنفّذ");
            startActivityForResult(i, REQ_SYSTEM_SPEECH);
            status.setText("بفتح شاشة الصوت بتاعة جوجل…");
        } catch (Throwable t) {
            status.setText("شاشة الصوت مش متاحة  [system_intent]");
            logFail(lastHeard, "system_intent: " + t.getClass().getSimpleName());
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req != REQ_SYSTEM_SPEECH) return;
        if (res != RESULT_OK || data == null) {
            status.setText("شاشة الصوت اتقفلت من غير كلام  [system_cancel]");
            logFail("", "system_cancel");
            return;
        }
        ArrayList<String> texts = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
        if (texts == null || texts.isEmpty()) {
            status.setText("مسمعتش حاجة  [system_empty]");
            logFail("", "system_empty");
            return;
        }
        String chosen = texts.get(0);
        for (String candidate : texts) {
            if (candidate == null || candidate.trim().length() == 0) continue;
            Rule probe = LocalParser.parse(candidate,
                    LocalParser.appMapFrom(ParamDialog.launcherApps(this)), true).rule;
            if (probe != null && !probe.actions.isEmpty()) {
                chosen = candidate;
                break;
            }
        }
        handle(chosen);
    }

    /**
     * The Google network recognizer is the first and normal choice for ar-EG: it is the one that
     * works on every phone. On-device recognition is never picked automatically, because phones
     * without the Arabic offline pack answer with ERROR_LANGUAGE_NOT_SUPPORTED (12) instead of
     * listening at all.
     */
    private SpeechRecognizer makeRecognizer(boolean forceCloud) {
        onDeviceMode = false;
        return SpeechRecognizer.createSpeechRecognizer(this);
    }

    private void logFail(String heard, String reason) {
        LogStore.add(this, "\uD83C\uDFA4 " + (heard.length() == 0 ? "أمر صوتي" : heard), false,
                java.util.Arrays.asList(
                        "سمعت: " + (heard.length() == 0 ? "(مفيش)" : heard),
                        "سبب: " + reason));
        fillRecent();
    }

    /** One clear Arabic sentence per failure cause. */
    static String errorText(int code) {
        if (code == SpeechRecognizer.ERROR_NO_MATCH) return "سمعتك بس مش فاهم الكلام";
        if (code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) return "مسمعتش حاجة";
        if (code == SpeechRecognizer.ERROR_NETWORK) return "النت واقف — التعرّف محتاج نت";
        if (code == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) return "النت بطيء — التعرّف اتأخر";
        if (code == SpeechRecognizer.ERROR_CLIENT) return "في حاجة ماسكة المايك";
        if (code == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) return "في حاجة ماسكة المايك";
        if (code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) return "المايك مقفول — افتح الصلاحية";
        if (code == SpeechRecognizer.ERROR_SERVER) return "خدمة التعرّف رجّعت خطأ";
        if (code == SpeechRecognizer.ERROR_AUDIO) return "المايك مش بيسمع — جرّب تاني";
        return "التعرّف وقف";
    }

    static String errorCode(int code) {
        if (code == SpeechRecognizer.ERROR_NO_MATCH) return "no_match";
        if (code == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) return "speech_timeout";
        if (code == SpeechRecognizer.ERROR_NETWORK) return "network";
        if (code == SpeechRecognizer.ERROR_NETWORK_TIMEOUT) return "network_timeout";
        if (code == SpeechRecognizer.ERROR_CLIENT) return "client";
        if (code == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) return "recognizer_busy";
        if (code == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) return "insufficient_permissions";
        if (code == SpeechRecognizer.ERROR_SERVER) return "server";
        if (code == SpeechRecognizer.ERROR_AUDIO) return "audio";
        return "unknown_" + code;
    }

    /** The one screen that says what went wrong and what was heard. */
    void showRecognizerError(int error, String heard) {
        final String reason = errorText(error);
        final String code = errorCode(error);
        status.setText(reason + "  [" + code + "]");
        logFail(heard, code);
        result.removeAllViews();
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, reason, 15, Ui.RED, true));
        card.addView(Ui.muted(this, "الكود: " + code
                + (onDeviceMode ? " · تعرّف على الموبايل" : " · تعرّف من النت")));
        card.addView(Ui.gap(this, 8));
        card.addView(Ui.text(this, "اللي سمعته: «" + (heard.length() == 0 ? "مفيش" : heard) + "»",
                14, Ui.TEXT, false));
        card.addView(Ui.gap(this, 10));
        if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
            Btn3D settings = Ui.btn(this, "افتح صلاحية المايك", Btn3D.PRIMARY);
            settings.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openAppSettings();
                }
            });
            card.addView(settings, Ui.full());
        } else {
            Btn3D again = Ui.btn(this, "🎤  جرّب تاني", Btn3D.PRIMARY);
            again.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    if (error == SpeechRecognizer.ERROR_CLIENT
                            || error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY) {
                        try {
                            if (recognizer != null) recognizer.destroy();
                        } catch (Throwable ignored) {
                        }
                        recognizer = null;
                    }
                    startListening();
                }
            });
            card.addView(again, Ui.full());
        }
        card.addView(Ui.gap(this, 8));
        card.addView(Ui.muted(this, "أو اكتب الأمر تحت في الخانة — بيكمّل عادي."));
        result.addView(card);
    }

    private void noRecognizerCard() {
        result.removeAllViews();
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "الموبايل مفيهوش خدمة تعرّف صوت", 15, Ui.RED, true));
        card.addView(Ui.muted(this, "نزّل تطبيق Google من المتجر، وبعدها الأوامر الصوتية هتشتغل."));
        card.addView(Ui.gap(this, 10));
        Btn3D install = Ui.btn(this, "نزّل Google", Btn3D.PRIMARY);
        install.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                            "market://details?id=com.google.android.googlequicksearchbox")));
                } catch (Throwable e) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(
                                "https://play.google.com/store/apps/details?id=com.google.android.googlequicksearchbox")));
                    } catch (Throwable ignored) {
                    }
                }
            }
        });
        card.addView(install, Ui.full());
        result.addView(card);
    }

    private void openAppSettings() {
        try {
            startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:" + getPackageName())));
        } catch (Throwable ignored) {
        }
    }

    private void askMic() {
        result.removeAllViews();
        LinearLayout card = Ui.card(this);
        boolean blocked = Build.VERSION.SDK_INT >= 23 && !hasMic()
                && !shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO);
        card.addView(Ui.text(this, blocked ? "المايك مقفول — افتح الصلاحية" : "محتاج صلاحية المايك",
                15, blocked ? Ui.RED : Ui.GOLD, true));
        card.addView(Ui.muted(this, blocked
                ? "الصلاحية مرفوضة نهائي، لازم تفتحها من إعدادات التطبيق: الصلاحيات ← الميكروفون."
                : "عشان أسمع الأمر الصوتي. الصلاحية بتستخدم في لحظة الكلام بس، ومفيش أي تسجيل بيتحفظ."));
        if (blocked) {
            status.setText("المايك مقفول — افتح الصلاحية  [permission_denied]");
            logFail("", "permission_denied");
        }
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
            dots.removeCallbacks(watchdog);
            listeningNow = true;
            dots.removeCallbacks(dotTick);
            dots.postDelayed(dotTick, 450);
            status.setText("بسمعك… اتكلم");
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
            listeningNow = false;
            dots.removeCallbacks(dotTick);
            status.setText("بفهم…");
        }

        @Override
        public void onError(int error) {
            listeningNow = false;
            dots.removeCallbacks(dotTick);
            dots.removeCallbacks(watchdog);
            if (engineView != null) {
                engineView.setText("المحرك: " + (onDeviceMode ? "على الموبايل" : "من النت")
                        + " · آخر حدث: " + errorCode(error));
            }
            boolean engineProblem = error == SpeechRecognizer.ERROR_CLIENT
                    || error == SpeechRecognizer.ERROR_SERVER
                    || error == 12 || error == 13 || error == 14;
            if (error == 12 || error == 13 || error == 14) {
                // language not supported / unavailable / cannot check: this engine cannot do
                // Arabic at all, so hand over to the system speech screen instead of a dead end
                if (engineView != null) {
                    engineView.setText("المحرك: التعرّف العربي مش متاح هنا — بفتح شاشة جوجل");
                }
                openSystemRecognizer();
                return;
            }
            if (engineProblem && onDeviceMode) {
                // the on-device engine has no Arabic: switch to the cloud one once, quietly
                onDeviceMode = false;
                dots.postDelayed(new Runnable() {
                    @Override
                    public void run() {
                        beginAttempt(true);
                    }
                }, 300);
                return;
            }
            showRecognizerError(error, lastHeard);
        }

        @Override
        public void onResults(Bundle results) {
            listeningNow = false;
            dots.removeCallbacks(dotTick);
            dots.removeCallbacks(watchdog);
            ArrayList<String> texts = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (texts == null || texts.isEmpty()) {
                status.setText("مسمعتش حاجة  [no_match]");
                logFail("", "no_match: empty results");
                return;
            }
            // the parser tries each candidate; the first one it understands wins
            String chosen = texts.get(0);
            for (String candidate : texts) {
                if (candidate == null || candidate.trim().length() == 0) continue;
                Rule probe = LocalParser.parse(candidate,
                        LocalParser.appMapFrom(ParamDialog.launcherApps(VoiceActivity.this)), true).rule;
                if (probe != null && !probe.actions.isEmpty()) {
                    chosen = candidate;
                    break;
                }
            }
            handle(chosen);
        }

        @Override
        public void onPartialResults(Bundle partial) {
            ArrayList<String> texts = partial.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (texts != null && !texts.isEmpty()) {
                lastHeard = texts.get(0) == null ? "" : texts.get(0).trim();
                heardView.setText("«" + lastHeard + "»");
            }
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
            Rule guess = LocalParser.bestLibraryMatch(lastHeard);
            if (guess != null && !guess.actions.isEmpty()) {
                parsed = guess;
                fromLibrary = true;
                showUnderstood();
                return;
            }
            fillRecent();
            askChat(lastHeard);
            return;
        }
        fromLibrary = false;
        showUnderstood();
    }

    private void showUnderstood() {
        status.setText("فهمت — نفّذ؟");
        LinearLayout card = Ui.card(this);
        card.setBackground(Ui.bgStroke(0xFF14130C, Ui.GOLD_DARK, this, 18, 1));
        card.addView(Ui.text(this, fromLibrary ? "أقرب أمر في المكتبة" : "الأمر اللي فهمته",
                13, Ui.GOLD, true));
        if (fromLibrary) card.addView(Ui.muted(this, "«" + parsed.name + "»"));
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
                fillRecent();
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

    // ---------------- talking back: chat function + Arabic TTS ----------------

    private void initTts() {
        if (tts != null) return;
        try {
            tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
                @Override
                public void onInit(int state) {
                    try {
                        if (tts.setLanguage(new Locale("ar", "EG")) != TextToSpeech.LANG_AVAILABLE) {
                            tts.setLanguage(new Locale("ar", "SA"));
                        }
                    } catch (Throwable ignored) {
                    }
                }
            });
        } catch (Throwable ignored) {
        }
    }

    private void speak(String text) {
        if (text == null || text.trim().length() == 0) return;
        initTts();
        try {
            if (tts != null) {
                tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mjd-voice");
            }
        } catch (Throwable ignored) {
        }
    }

    private void speakQueued(String text) {
        if (text == null || text.trim().length() == 0) return;
        initTts();
        try {
            if (tts != null) {
                tts.speak(text, TextToSpeech.QUEUE_ADD, null, "mjd-voice-" + System.nanoTime());
            }
        } catch (Throwable ignored) {
        }
    }

    private void stopSpeaking() {
        try {
            if (tts != null) tts.stop();
        } catch (Throwable ignored) {
        }
    }

    /** Not a command: ask the chat function and answer out loud. */
    private void askChat(final String said) {
        status.setText("برد عليك…");
        result.removeAllViews();
        LinearLayout card = Ui.card(this);
        card.addView(bubble("إنت: " + said, false));
        final TextView thinking = Ui.muted(this, "بفكر…");
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(this, 8);
        card.addView(thinking, tlp);
        result.addView(card);

        final Runnable slow = new Runnable() {
            @Override
            public void run() {
                thinking.setText("ثانية واحدة…");
                speak("ثانية واحدة");
            }
        };
        dots.postDelayed(slow, 6000);
        final LinearLayout chatCard = card;
        final TextView replyView = Ui.text(this, "", 14, Ui.TEXT, false);
        final StringBuilder shown = new StringBuilder();
        final boolean[] started = {false};
        new Thread(new Runnable() {
            @Override
            public void run() {
                Net.ChatResult r = Net.chatStream(said, history, new Net.SentenceSink() {
                    @Override
                    public void onSentence(final String sentence) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                dots.removeCallbacks(slow);
                                thinking.setVisibility(View.GONE);
                                if (!started[0]) {
                                    started[0] = true;
                                    chatCard.addView(replyView);
                                }
                                shown.append(sentence).append(" ");
                                replyView.setText("مجد: " + shown.toString().trim());
                            }
                        });
                        speakQueued(sentence);
                    }
                });
                final Net.ChatResult res = r;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        dots.removeCallbacks(slow);
                        thinking.setVisibility(View.GONE);
                        if (res.ok) {
                            history.add(new String[]{"user", said});
                            history.add(new String[]{"model", res.reply});
                            while (history.size() > 4) history.remove(0);
                            if (!started[0]) {
                                chatCard.addView(bubble("مجد: " + res.reply, true));
                                speak(res.reply);
                            }
                            status.setText("ردّيت ✓ — اتسجّل في السجل");
                            LogStore.add(VoiceActivity.this, "\uD83C\uDFA4 " + said, true,
                                    java.util.Arrays.asList("سمعت: " + said, "رد: " + res.reply));
                            fillRecent();
                            showAgain();
                            addStopButton();
                        } else if (res.offline) {
                            speak("النت واقف");
                            status.setText("النت واقف");
                            showOffline(said);
                        } else {
                            status.setText(res.error);
                            showNotUnderstood();
                        }
                    }
                });
            }
        }).start();
    }

    private void addStopButton() {
        Btn3D stop = Ui.btn(this, "⏹  اقطع", Btn3D.OUTLINE);
        stop.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                stopSpeaking();
                status.setText("وقفت الكلام");
            }
        });
        result.addView(stop, Ui.full());
    }

    private void showOffline(final String said) {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "النت واقف", 15, Ui.RED, true));
        card.addView(Ui.muted(this, "السؤال ده محتاج نت. الأوامر المحلية شغالة عادي من غير نت."));
        card.addView(Ui.gap(this, 8));
        Btn3D retry = Ui.btn(this, "جرّب تاني", Btn3D.PRIMARY);
        retry.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                askChat(said);
            }
        });
        card.addView(retry, Ui.full());
        result.addView(card);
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
        listeningNow = false;
        dots.removeCallbacks(dotTick);
        stopSpeaking();
        try {
            if (tts != null) {
                tts.shutdown();
                tts = null;
            }
        } catch (Throwable ignored) {
        }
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
