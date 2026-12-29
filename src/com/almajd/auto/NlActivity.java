package com.almajd.auto;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class NlActivity extends Activity {
    private EditText input;
    private LinearLayout result;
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
        String text = getIntent().getStringExtra("text");
        if (text != null && text.trim().length() > 0) {
            input.setText(text);
            run();
        }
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
        header.addView(Ui.text(this, "افهم أمرك بالعربي", 19, Ui.TEXT, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(header);

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        LinearLayout body = Ui.vbox(this);
        body.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 18));

        LinearLayout card = Ui.card(this);
        card.addView(Ui.muted(this, "اكتب الأمر بكلامك العادي، وأنا أحوّله لمُشغّل وإجراءات وشروط — وتراجعه قبل الحفظ."));
        card.addView(Ui.gap(this, 8));
        input = Ui.field(this, "لما البطارية تنزل تحت ٢٠٪ خلّي الموبايل يوفر طاقة وبلّغني");
        input.setMinLines(3);
        card.addView(input);
        card.addView(Ui.gap(this, 10));
        Btn3D go = Ui.btn(this, "حوّل الأمر ✨", Btn3D.PRIMARY);
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                run();
            }
        });
        card.addView(go, Ui.full());
        body.addView(card);

        body.addView(Ui.gap(this, 12));
        body.addView(Ui.text(this, "أمثلة دوس عليها", 13, Ui.GOLD, true));
        body.addView(Ui.gap(this, 6));
        final String[] examples = {
                "لما البطارية تنزل تحت ٢٠٪ وفّر طاقة وبلّغني",
                "لما الشاحن يتوصل خلّي الموبايل صامت",
                "كل يوم الساعة ١١ بالليل شغّل عدم الإزعاج",
                "لما أفتح يوتيوب خلّي السطوع ٩٠٪",
                "لما أتصل بشبكة البيت خلّي الصوت عالي",
                "لما الشاشة تقفل خلّيه صامت",
        };
        for (String ex : examples) {
            final String exx = ex;
            TextView chip = Ui.text(this, ex, 13, Ui.TEXT, false);
            chip.setPadding(Ui.dp(this, 14), Ui.dp(this, 13), Ui.dp(this, 14), Ui.dp(this, 13));
            chip.setBackground(Ui.bgStroke(0xFF212430, 0xFF3D414D, this, 14, 1));
            chip.setClickable(true);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    input.setText(exx);
                    input.setSelection(input.getText().length());
                    run();
                }
            });
            body.addView(chip, Ui.full());
            body.addView(Ui.gap(this, 6));
        }

        body.addView(Ui.gap(this, 8));
        LinearLayout how = Ui.card(this);
        how.addView(Ui.text(this, "إزاي أكتب أمر؟", 13, Ui.GOLD, true));
        how.addView(Ui.muted(this, "قول إيه اللي يشغّله، وإيه اللي يحصل، وإيه الشرط."));
        how.addView(Ui.muted(this, "مثال: لما البطارية تنزل تحت ٢٠٪، ولو الوقت بين ٨ص و١١م، خلّيه صامت وبلّغني."));
        body.addView(how);

        Rule last = lastUnderstood();
        if (last != null) {
            body.addView(Ui.gap(this, 10));
            LinearLayout prev = Ui.card(this);
            prev.addView(Ui.text(this, "آخر أمر فهمته", 13, Ui.GOLD, true));
            prev.addView(Ui.text(this, last.name, 14, Ui.TEXT, true));
            prev.addView(Ui.muted(this, Preview.sentence(last)));
            body.addView(prev);
        }

        body.addView(Ui.gap(this, 14));
        result = Ui.vbox(this);
        body.addView(result);

        sv.addView(body);
        root.addView(sv);
        return root;
    }


    private Rule lastUnderstood() {
        java.util.List<Rule> rules = Store.get(this).rules();
        for (int i = rules.size() - 1; i >= 0; i--) {
            Rule r = rules.get(i);
            if ("ai".equals(r.source) || "local".equals(r.source)) return r;
        }
        return null;
    }

    private android.speech.tts.TextToSpeech tts;
    private final java.util.List<String[]> history = new java.util.ArrayList<String[]>();

    private void speak(String text) {
        if (text == null || text.trim().length() == 0) return;
        try {
            if (tts == null) {
                tts = new android.speech.tts.TextToSpeech(this,
                        new android.speech.tts.TextToSpeech.OnInitListener() {
                            @Override
                            public void onInit(int state) {
                                try {
                                    if (tts.setLanguage(new java.util.Locale("ar", "EG"))
                                            != android.speech.tts.TextToSpeech.LANG_AVAILABLE) {
                                        tts.setLanguage(new java.util.Locale("ar", "SA"));
                                    }
                                } catch (Throwable ignored) {
                                }
                            }
                        });
            }
            tts.speak(text, android.speech.tts.TextToSpeech.QUEUE_ADD, null,
                    "nl-" + System.nanoTime());
        } catch (Throwable ignored) {
        }
    }

    /** Not a command: answer it like a conversation, out loud, and keep the words on screen. */
    private void askChat(final String said) {
        result.removeAllViews();
        final LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "اللي كتبته", 13, Ui.GOLD, true));
        card.addView(Ui.text(this, said, 15, Ui.TEXT, false));
        final TextView thinking = Ui.muted(this, "بفكر…");
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        tlp.topMargin = Ui.dp(this, 10);
        card.addView(thinking, tlp);
        final TextView replyView = Ui.text(this, "", 14, Ui.TEXT, false);
        final StringBuilder shown = new StringBuilder();
        final boolean[] started = {false};
        result.addView(card);

        new Thread(new Runnable() {
            @Override
            public void run() {
                Net.ChatResult r = Net.chatStream(said, history, new Net.SentenceSink() {
                    @Override
                    public void onSentence(final String sentence) {
                        runOnUiThread(new Runnable() {
                            @Override
                            public void run() {
                                thinking.setVisibility(View.GONE);
                                if (!started[0]) {
                                    started[0] = true;
                                    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.WRAP_CONTENT);
                                    lp.topMargin = Ui.dp(NlActivity.this, 10);
                                    card.addView(replyView, lp);
                                }
                                shown.append(sentence).append(" ");
                                replyView.setText("مجد: " + shown.toString().trim());
                            }
                        });
                        speak(sentence);
                    }
                });
                final Net.ChatResult res = r;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        thinking.setVisibility(View.GONE);
                        if (res.ok) {
                            history.add(new String[]{"user", said});
                            history.add(new String[]{"model", res.reply});
                            while (history.size() > 4) history.remove(0);
                            if (!started[0]) {
                                card.addView(Ui.text(NlActivity.this, "مجد: " + res.reply, 14,
                                        Ui.TEXT, false));
                                speak(res.reply);
                            }
                            LogStore.add(NlActivity.this, "\uD83D\uDCAC " + said, true,
                                    java.util.Arrays.asList("كتبت: " + said, "رد: " + res.reply));
                            Btn3D again = Ui.btn(NlActivity.this, "اسأل سؤال تاني", Btn3D.OUTLINE);
                            again.setOnClickListener(new View.OnClickListener() {
                                @Override
                                public void onClick(View v) {
                                    input.setText("");
                                    input.requestFocus();
                                }
                            });
                            result.addView(again, Ui.full());
                        } else {
                            LogStore.add(NlActivity.this, "\uD83D\uDCAC " + said, false,
                                    java.util.Arrays.asList("كتبت: " + said, "خطأ: " + res.error));
                            LinearLayout err = Ui.card(NlActivity.this);
                            err.addView(Ui.text(NlActivity.this, "مش عارف أحوّله", 15, Ui.RED, true));
                            err.addView(Ui.muted(NlActivity.this, res.error));
                            err.addView(Ui.gap(NlActivity.this, 10));
                            Btn3D retry = Ui.btn(NlActivity.this, "جرّب تاني", Btn3D.PRIMARY);
                            retry.setOnClickListener(new View.OnClickListener() {
                                @Override
                                public void onClick(View v) {
                                    askChat(said);
                                }
                            });
                            err.addView(retry, Ui.full());
                            err.addView(Ui.gap(NlActivity.this, 8));
                            Btn3D manual = Ui.btn(NlActivity.this, "ابنيه بنفسك", Btn3D.OUTLINE);
                            manual.setOnClickListener(new View.OnClickListener() {
                                @Override
                                public void onClick(View v) {
                                    startActivity(new Intent(NlActivity.this, RuleEditActivity.class));
                                }
                            });
                            err.addView(manual, Ui.full());
                            result.addView(err);
                        }
                    }
                });
            }
        }).start();
    }

    private void run() {
        final String text = input.getText().toString().trim();
        if (text.length() < 3) {
            Ui.toast(this, "اكتب الأمر الأول");
            return;
        }
        parsed = null;
        result.removeAllViews();
        LocalParser.Out local = LocalParser.parse(text,
                LocalParser.appMapFrom(ParamDialog.launcherApps(this)));
        if (local.rule != null) {
            Net.Result lr = new Net.Result();
            lr.ok = true;
            lr.rule = local.rule;
            lr.note = "فهمتها محليًا من غير نت — راجعها قبل الحفظ";
            showResult(lr);
            return;
        }
        LinearLayout wait = Ui.card(this);
        wait.addView(Ui.text(this, "بفهم الأمر…", 15, Ui.GOLD, true));
        wait.addView(Ui.muted(this, "ثانية واحدة."));
        result.addView(wait);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Net.Result r = Net.build(text);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        showResult(r);
                    }
                });
            }
        }).start();
    }

    private void showResult(final Net.Result r) {
        if (!r.ok) {
            // not a rule: it is probably a question, so answer it
            askChat(input.getText().toString().trim());
            return;
        }
        result.removeAllViews();
        parsed = r.rule;
        if (parsed.name == null || parsed.name.trim().length() == 0) {
            parsed.name = Preview.shortTrigger(parsed);
        }

        LinearLayout pv = Ui.card(this);
        pv.setBackground(Ui.bgStroke(0xFF14130C, Ui.GOLD_DARK, this, 18, 1));
        pv.addView(Ui.text(this, "الأمر اللي فهمته", 13, Ui.GOLD, true));
        pv.addView(Ui.gap(this, 6));
        pv.addView(Ui.text(this, Preview.sentence(parsed), 15, Ui.TEXT, false));
        pv.addView(Ui.gap(this, 10));
        pv.addView(Ui.text(this, "الاسم: " + parsed.name, 13, Ui.MUTED, false));
        result.addView(pv);
        result.addView(Ui.gap(this, 10));

        LinearLayout parts = Ui.card(this);
        parts.addView(Ui.text(this, "التفاصيل", 13, Ui.GOLD, true));
        for (Node n : parsed.triggers) {
            parts.addView(Ui.text(this, "• مُشغّل: " + Specs.describe(n), 13, Ui.TEXT, false));
        }
        for (Node n : parsed.actions) {
            parts.addView(Ui.text(this, "• إجراء: " + Specs.describe(n), 13, Ui.TEXT, false));
        }
        for (Node n : parsed.constraints) {
            parts.addView(Ui.text(this, "• شرط: " + Specs.describe(n), 13, Ui.TEXT, false));
        }
        result.addView(parts);
        if (r.note != null && r.note.trim().length() > 0) {
            result.addView(Ui.gap(this, 8));
            result.addView(Ui.muted(this, r.note));
        }

        if (!r.unsupported.isEmpty()) {
            result.addView(Ui.gap(this, 10));
            LinearLayout un = Ui.card(this);
            un.addView(Ui.text(this, "حاجات التطبيق مش بيعملها", 13, Ui.RED, true));
            for (String s : r.unsupported) {
                un.addView(Ui.muted(this, "• " + s));
            }
            un.addView(Ui.muted(this, "شيلتها من الأمر. لو محتاجها، قولّي وأنا أدور على بديل."));
            result.addView(un);
        }

        result.addView(Ui.gap(this, 14));
        Btn3D save = Ui.btn(this, "حفظ الأمر", Btn3D.PRIMARY);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (parsed == null) return;
                parsed.id = "";
                parsed.source = "ai";
                parsed.enabled = true;
                Store.get(NlActivity.this).add(parsed);
                AlarmScheduler.rescheduleAll(NlActivity.this);
                if (Store.get(NlActivity.this).masterOn()) AutomationService.start(NlActivity.this);
                Ui.toast(NlActivity.this, "اتحفظ: " + parsed.name);
                finish();
            }
        });
        result.addView(save, Ui.full());
        result.addView(Ui.gap(this, 8));
        Btn3D edit = Ui.btn(this, "عدّل يدويًا الأول", Btn3D.OUTLINE);
        edit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (parsed == null) return;
                Intent i = new Intent(NlActivity.this, RuleEditActivity.class);
                i.putExtra("ruleJson", RuleCodec.encRule(parsed).toString());
                startActivity(i);
                finish();
            }
        });
        result.addView(edit, Ui.full());
    }
}
