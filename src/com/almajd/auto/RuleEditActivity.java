package com.almajd.auto;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONObject;

import java.util.LinkedHashMap;
import java.util.List;

public class RuleEditActivity extends Activity {
    private Rule rule;
    private boolean isNew;
    private EditText nameField;
    private LinearLayout body;
    private TextView preview;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTheme(android.R.style.Theme_Material_NoActionBar);
        String id = getIntent().getStringExtra("ruleId");
        String json = getIntent().getStringExtra("ruleJson");
        if (json != null) {
            try {
                rule = RuleCodec.decRule(new JSONObject(json));
                isNew = true;
            } catch (Throwable ignored) {
            }
        }
        if (rule == null && id != null) {
            rule = Store.get(this).byId(id);
            isNew = rule == null;
        }
        if (rule == null) {
            rule = new Rule("");
            isNew = true;
        }
        try {
            getWindow().setStatusBarColor(Ui.BG);
            getWindow().setNavigationBarColor(Ui.BG);
        } catch (Throwable ignored) {
        }
        setContentView(build());
        refresh();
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
        header.addView(Ui.text(this, isNew ? "أمر جديد" : "تعديل الأمر", 19, Ui.TEXT, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(header);

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        body = Ui.vbox(this);
        body.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 16));
        sv.addView(body);
        root.addView(sv);

        LinearLayout footer = Ui.hbox(this);
        footer.setPadding(Ui.dp(this, 14), Ui.dp(this, 8), Ui.dp(this, 14), Ui.dp(this, 14));
        Btn3D save = Ui.btn(this, "حفظ الأمر", Btn3D.PRIMARY);
        save.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                save();
            }
        });
        footer.addView(save, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f));
        Btn3D test = Ui.btn(this, "جرّب", Btn3D.OUTLINE);
        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Firing.runOne(RuleEditActivity.this, rule);
                Ui.toast(RuleEditActivity.this, "اتنفّذ — شوف السجل في الرئيسية");
            }
        });
        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        tlp.rightMargin = Ui.dp(this, 8);
        footer.addView(test, tlp);
        root.addView(footer);
        return root;
    }

    private void refresh() {
        body.removeAllViews();
        TextView nameLbl = Ui.text(this, "اسم الأمر", 13, Ui.GOLD, true);
        body.addView(nameLbl);
        body.addView(Ui.gap(this, 4));
        nameField = Ui.field(this, "مثال: وضع الليل");
        nameField.setText(rule.name);
        body.addView(nameField);
        body.addView(Ui.gap(this, 10));

        final TextView prioLabel = Ui.text(this, "", 13, Ui.GOLD, true);
        body.addView(prioLabel);
        final android.widget.SeekBar prio = new android.widget.SeekBar(this);
        prio.setMax(9);
        prio.setProgress(Math.max(0, Math.min(9, rule.priority - 1)));
        final Runnable showPrio = new Runnable() {
            @Override
            public void run() {
                rule.priority = prio.getProgress() + 1;
                prioLabel.setText("الأولوية: " + rule.priority
                        + (rule.priority >= 8 ? "  (الأعلى — بيغلب غيره عند التعارض)"
                        : rule.priority <= 3 ? "  (الأقل — بيتخطّى عند التعارض)" : ""));
            }
        };
        prio.setOnSeekBarChangeListener(new android.widget.SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(android.widget.SeekBar sb, int p, boolean fromUser) {
                showPrio.run();
            }

            @Override
            public void onStartTrackingTouch(android.widget.SeekBar sb) {
            }

            @Override
            public void onStopTrackingTouch(android.widget.SeekBar sb) {
            }
        });
        showPrio.run();
        body.addView(prio, Ui.full());
        body.addView(Ui.muted(this, "لو أكتر من أمر اشتغلوا في نفس اللحظة وبيغيّروا نفس الإعداد، الأعلى أولوية هو اللي ينفّذ."));
        body.addView(Ui.gap(this, 14));

        section("المُشغّلات", "إيه اللي يشغّل الأمر؟ (ممكن أكتر من مُشغّل)", rule.triggers, Specs.TRIGGERS);
        body.addView(Ui.gap(this, 12));
        section("الإجراءات", "إيه اللي يحصل لما الأمر يشتغل؟", rule.actions, Specs.ACTIONS);
        body.addView(Ui.gap(this, 12));
        section("الشروط", "اختياري — الأمر ما يشتغلش غير لو الشروط دي متحققة.", rule.constraints,
                Specs.CONSTRAINTS);
        body.addView(Ui.gap(this, 16));

        LinearLayout pv = Ui.card(this);
        pv.setBackground(Ui.bgStroke(0xFF14130C, Ui.GOLD_DARK, this, 18, 1));
        pv.addView(Ui.text(this, "معاينة الأمر", 13, Ui.GOLD, true));
        pv.addView(Ui.gap(this, 4));
        preview = Ui.text(this, "", 14, Ui.TEXT, false);
        pv.addView(preview);
        body.addView(pv);
        updatePreview();
    }

    private void section(final String title, String hint, final List<Node> list, final List<Spec> specs) {
        body.addView(Ui.text(this, title, 16, Ui.GOLD, true));
        body.addView(Ui.muted(this, hint));
        body.addView(Ui.gap(this, 6));
        for (final Node n : list) {
            body.addView(nodeRow(n, list, specs));
            body.addView(Ui.gap(this, 6));
        }
        Btn3D add = Ui.btn(this, "➕ أضف", Btn3D.OUTLINE);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String[] labels = new String[specs.size()];
                for (int i = 0; i < specs.size(); i++) labels[i] = specs.get(i).emoji + "  " + specs.get(i).label;
                new AlertDialog.Builder(RuleEditActivity.this)
                        .setTitle("اختار " + title.substring(0, Math.max(1, title.length() - 1)))
                        .setItems(labels, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                final Spec spec = specs.get(which);
                                if (spec.params.isEmpty()) {
                                    list.add(new Node(spec.type));
                                    refresh();
                                    return;
                                }
                                ParamDialog.show(RuleEditActivity.this, spec, null,
                                        new ParamDialog.Callback() {
                                            @Override
                                            public void onDone(LinkedHashMap<String, String> values) {
                                                Node node = new Node(spec.type);
                                                for (String k : values.keySet()) node.set(k, values.get(k));
                                                list.add(node);
                                                refresh();
                                            }
                                        });
                            }
                        })
                        .setNegativeButton("إلغاء", null)
                        .show();
            }
        });
        body.addView(add, Ui.full());
    }

    private View nodeRow(final Node n, final List<Node> list, final List<Spec> specs) {
        LinearLayout row = Ui.hbox(this);
        row.setBackground(Ui.bgStroke(Ui.CARD, Ui.LINE, this, 14, 1));
        row.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
        final Spec spec = Specs.any(n.type);
        String text = (spec == null ? "•" : spec.emoji) + "  " + Specs.describe(n);
        TextView tv = Ui.text(this, text, 13, Ui.TEXT, false);
        row.addView(tv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView del = Ui.text(this, "✕", 16, Ui.RED, true);
        del.setGravity(Gravity.CENTER);
        del.setPadding(Ui.dp(this, 10), 0, 0, 0);
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                list.remove(n);
                refresh();
            }
        });
        row.addView(del);
        if (spec != null && !spec.params.isEmpty()) {
            row.setClickable(true);
            row.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    ParamDialog.show(RuleEditActivity.this, spec, n.p, new ParamDialog.Callback() {
                        @Override
                        public void onDone(LinkedHashMap<String, String> values) {
                            n.p.clear();
                            for (String k : values.keySet()) n.set(k, values.get(k));
                            refresh();
                        }
                    });
                }
            });
        }
        return row;
    }

    private void updatePreview() {
        if (preview == null) return;
        Rule tmp = new Rule(nameField == null ? "" : nameField.getText().toString());
        tmp.triggers = rule.triggers;
        tmp.actions = rule.actions;
        tmp.constraints = rule.constraints;
        preview.setText(Preview.sentence(tmp));
    }

    private void save() {
        String name = nameField.getText().toString().trim();
        if (rule.triggers.isEmpty()) {
            Ui.toast(this, "ضيف مُشغّل واحد على الأقل");
            return;
        }
        if (rule.actions.isEmpty()) {
            Ui.toast(this, "ضيف إجراء واحد على الأقل");
            return;
        }
        rule.name = name.length() == 0 ? Preview.shortTrigger(rule) : name;
        rule.enabled = true;
        if (isNew) Store.get(this).add(rule);
        else Store.get(this).persist();
        AlarmScheduler.rescheduleAll(this);
        if (Store.get(this).masterOn()) AutomationService.start(this);
        Ui.toast(this, "اتحفظ: " + rule.name);
        finish();
    }
}
