package com.almajd.auto;

import android.app.Activity;
import android.app.NotificationManager;
import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final int TAB_RULES = 0;
    private static final int TAB_LIBRARY = 1;
    private static final int TAB_LOG = 2;
    private static final int TAB_PERMS = 3;

    private LinearLayout content;
    private LinearLayout tabRow;
    private TextView statusText;
    private TextView[] tabLabels = new TextView[4];
    private View[] tabDots = new View[4];
    private int tab = TAB_RULES;
    private final Runnable listener = new Runnable() {
        @Override
        public void run() {
            rebuild();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        // keep the voice assistant warm so the first question is fast
        new Thread(new Runnable() {
            @Override
            public void run() {
                Net.ping();
            }
        }).start();
        setTheme(android.R.style.Theme_Material_NoActionBar);
        try {
            getWindow().setStatusBarColor(Ui.BG);
            getWindow().setNavigationBarColor(Ui.BG);
        } catch (Throwable ignored) {
        }
        setContentView(buildShell());
        Store.get(this).addListener(listener);
        Store.get(this).ensureSeeded(this);
        if (Store.get(this).masterOn()) AutomationService.start(this);
        rebuild();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (setupStep >= 0 && setupWaiting) {
            setupWaiting = false;
            setupStep++;
            advanceSetup();
            return;
        }
        rebuild();
    }

    @Override
    protected void onDestroy() {
        Store.get(this).removeListener(listener);
        super.onDestroy();
    }

    private View buildShell() {
        LinearLayout root = Ui.vbox(this);
        root.setBackground(Ui.vertical(Ui.BG_TOP, Ui.BG, this, 0));
        root.setFitsSystemWindows(true);

        LinearLayout header = Ui.hbox(this);
        header.setPadding(Ui.dp(this, 16), Ui.dp(this, 14), Ui.dp(this, 16), Ui.dp(this, 10));
        LinearLayout titles = Ui.vbox(this);
        TextView t = Ui.text(this, "أتمتة المجد", 24, Ui.GOLD, true);
        t.setLetterSpacing(0.02f);
        titles.addView(t);
        statusText = Ui.text(this, "", 11, Ui.MUTED, false);
        titles.addView(statusText);
        header.addView(titles, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch master = new Switch(this);
        master.setChecked(Store.get(this).masterOn());
        master.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                Store.get(b.getContext()).setMasterOn(on);
                if (on) {
                    AutomationService.start(MainActivity.this);
                    Ui.toast(MainActivity.this, "الأتمتة اشتغلت");
                } else {
                    AutomationService.stop(MainActivity.this);
                    Ui.toast(MainActivity.this, "الأتمتة وقفت");
                }
                rebuild();
            }
        });
        header.addView(master);
        root.addView(header);

        ScrollView scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
        scroll.setFillViewport(true);
        content = Ui.vbox(this);
        content.setPadding(Ui.dp(this, 14), Ui.dp(this, 4), Ui.dp(this, 14), Ui.dp(this, 18));
        scroll.addView(content);
        root.addView(scroll);

        tabRow = Ui.hbox(this);
        tabRow.setBackground(Ui.bgStroke(0xFF101116, 0xFF24262D, this, 0, 1));
        tabRow.setPadding(Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 6), Ui.dp(this, 8));
        String[] names = {"أوامري", "المكتبة", "السجل", "الصلاحيات"};
        for (int i = 0; i < names.length; i++) {
            final int idx = i;
            LinearLayout cell = Ui.vbox(this);
            cell.setGravity(Gravity.CENTER);
            cell.setPadding(0, Ui.dp(this, 8), 0, 0);
            cell.setClickable(true);
            TextView lbl = Ui.text(this, names[i], 12, Ui.MUTED, true);
            lbl.setGravity(Gravity.CENTER);
            cell.addView(lbl);
            View dot = new View(this);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(Ui.dp(this, 18), Ui.dp(this, 3));
            dlp.topMargin = Ui.dp(this, 5);
            dot.setLayoutParams(dlp);
            dot.setBackground(Ui.bg(0x00000000, this, 2));
            cell.addView(dot);
            cell.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    tab = idx;
                    rebuild();
                }
            });
            tabLabels[i] = lbl;
            tabDots[i] = dot;
            tabRow.addView(cell, new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        }
        root.addView(tabRow);
        return root;
    }

    private void rebuild() {
        if (content == null) return;
        for (int i = 0; i < tabLabels.length; i++) {
            boolean on = i == tab;
            tabLabels[i].setTextColor(on ? Ui.GOLD : Ui.MUTED);
            tabDots[i].setBackground(Ui.bg(on ? Ui.GOLD : 0x00000000, this, 2));
        }
        int n = Store.get(this).enabledCount();
        boolean master = Store.get(this).masterOn();
        statusText.setText(master ? "MJD Auto · " + n + " أمر نشط شغال في الخلفية"
                : "MJD Auto · الأتمتة مقفولة — شغّلها من المفتاح");
        statusText.setTextColor(master ? Ui.GREEN : Ui.RED);
        content.removeAllViews();
        if (tab == TAB_RULES) buildRules();
        else if (tab == TAB_LIBRARY) buildLibrary();
        else if (tab == TAB_LOG) buildLog();
        else buildPerms();
    }

    // ---------------- rules ----------------

    private void buildRules() {
        content.addView(voiceCard());
        content.addView(Ui.gap(this, 12));
        content.addView(setupCard());
        content.addView(Ui.gap(this, 12));

        LinearLayout nl = Ui.card(this);
        nl.addView(Ui.text(this, "اكتب أمرك بالعربي", 15, Ui.TEXT, true));
        nl.addView(Ui.muted(this, "مثال: لما البطارية تنزل تحت ٢٠٪ خلّي الموبايل يوفر طاقة وبلّغني"));
        nl.addView(Ui.gap(this, 8));
        final EditText input = Ui.field(this, "اكتب الأمر هنا…");
        input.setMinLines(2);
        input.setMaxLines(4);
        nl.addView(input);
        nl.addView(Ui.gap(this, 10));
        Btn3D go = Ui.btn(this, "افهم الأمر ✨", Btn3D.PRIMARY);
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String txt = input.getText().toString().trim();
                if (txt.length() < 3) {
                    Ui.toast(MainActivity.this, "اكتب الأمر الأول");
                    return;
                }
                Intent i = new Intent(MainActivity.this, NlActivity.class);
                i.putExtra("text", txt);
                startActivity(i);
            }
        });
        nl.addView(go, Ui.full());
        content.addView(nl);
        content.addView(Ui.gap(this, 12));

        Btn3D add = Ui.btn(this, "➕ أمر جديد من الصفر", Btn3D.OUTLINE);
        add.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, RuleEditActivity.class));
            }
        });
        content.addView(add, Ui.full());
        content.addView(Ui.gap(this, 14));

        List<Rule> rules = Store.get(this).rules();
        if (rules.isEmpty()) {
            LinearLayout empty = Ui.card(this);
            empty.addView(Ui.text(this, "لسه مفيش أوامر", 15, Ui.GOLD, true));
            empty.addView(Ui.muted(this, "ابدأ من المكتبة الجاهزة، أو اكتب أمرك بالعربي فوق، أو ابنيه بنفسك."));
            content.addView(empty);
            return;
        }
        for (final Rule r : rules) {
            content.addView(ruleCard(r));
            content.addView(Ui.gap(this, 10));
        }
        content.addView(Ui.gap(this, 6));
        content.addView(prayerCard());
    }

    private View voiceCard() {
        final LinearLayout card = Ui.card(this);
        card.setBackground(Ui.bgStroke(0xFF101722, 0xFF2C4A6B, this, 18, 1));
        LinearLayout top = Ui.hbox(this);
        top.addView(Ui.text(this, "مجد بيسمع", 15, Ui.GOLD, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final Switch sw = new Switch(this);
        sw.setChecked(Store.get(this).voiceOn() && VoiceService.running);
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                if (on) {
                    if (Build.VERSION.SDK_INT >= 23
                            && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                            != PackageManager.PERMISSION_GRANTED) {
                        requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 9003);
                        b.setChecked(false);
                        return;
                    }
                    VoiceService.start(MainActivity.this);
                    Ui.toast(MainActivity.this, "قل «يا مجد» وأنا أرد");
                } else {
                    VoiceService.stop(MainActivity.this);
                }
                rebuild();
            }
        });
        top.addView(sw);
        card.addView(top);
        card.addView(Ui.muted(this, "قول «يا مجد» + أمرك أو سؤالك، وأنا أنفّذ أو أرد بصوت. الأوامر المحلية شغالة من غير نت."));
        card.addView(Ui.gap(this, 8));
        LinearLayout modes = Ui.hbox(this);
        final int mode = Store.get(this).voiceMode();
        Btn3D always = Ui.btn(this, "دايم", mode == 0 ? Btn3D.PRIMARY : Btn3D.OUTLINE);
        always.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Store.get(MainActivity.this).setVoiceMode(0);
                if (VoiceService.running) VoiceService.start(MainActivity.this);
                rebuild();
            }
        });
        Btn3D screen = Ui.btn(this, "لما الشاشة مفتوحة", mode == 1 ? Btn3D.PRIMARY : Btn3D.OUTLINE);
        screen.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Store.get(MainActivity.this).setVoiceMode(1);
                if (VoiceService.running) VoiceService.start(MainActivity.this);
                rebuild();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = Ui.dp(this, 4);
        lp.rightMargin = Ui.dp(this, 4);
        modes.addView(always, new LinearLayout.LayoutParams(lp));
        modes.addView(screen, new LinearLayout.LayoutParams(lp));
        card.addView(modes);
        card.addView(Ui.gap(this, 6));
        card.addView(Ui.muted(this, mode == 0
                ? "الاستماع الدايم بياخد تقريبًا ٤–٨٪ من البطارية في الساعة، وعشان ما يتقفلش لازم استثناء البطارية."
                : "بيسمع بس لما الشاشة مفتوحة — أقل استهلاك للبطارية، وبيرجع لوحده أول ما تفتح الشاشة."));
        card.addView(Ui.gap(this, 8));
        Btn3D open = Ui.btn(this, "🎤  افتح الأمر الصوتي", Btn3D.OUTLINE);
        open.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, VoiceActivity.class));
            }
        });
        card.addView(open, Ui.full());
        return card;
    }

    private View prayerCard() {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, "مواقيت الصلاة", 14, Ui.GOLD, true));
        int city = Store.get(this).city();
        int method = Store.get(this).method();
        int[] t = PrayerCalc.today(PrayerCalc.CITY_COORDS[city][0], PrayerCalc.CITY_COORDS[city][1], method);
        StringBuilder line = new StringBuilder();
        for (int i = 0; i < PrayerCalc.KEYS.length; i++) {
            if (line.length() > 0) line.append(" · ");
            line.append(PrayerCalc.NAMES[i]).append(" ").append(PrayerCalc.hhmm(t[i]));
        }
        card.addView(Ui.muted(this, "النهاردة في " + PrayerCalc.CITY_NAMES[city] + ":"));
        card.addView(Ui.text(this, line.toString(), 12, Ui.TEXT, false));
        card.addView(Ui.gap(this, 8));
        LinearLayout row = Ui.hbox(this);
        Btn3D cityBtn = Ui.btn(this, "المدينة: " + PrayerCalc.CITY_NAMES[city], Btn3D.OUTLINE);
        cityBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("اختار المدينة")
                        .setItems(PrayerCalc.CITY_NAMES, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                Store.get(MainActivity.this).setCity(which);
                                AlarmScheduler.rescheduleAll(MainActivity.this);
                            }
                        }).show();
            }
        });
        Btn3D methodBtn = Ui.btn(this, "الطريقة: " + PrayerCalc.METHOD_NAMES[method], Btn3D.OUTLINE);
        methodBtn.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(MainActivity.this)
                        .setTitle("طريقة الحساب")
                        .setItems(PrayerCalc.METHOD_NAMES, new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface d, int which) {
                                Store.get(MainActivity.this).setMethod(which);
                                AlarmScheduler.rescheduleAll(MainActivity.this);
                            }
                        }).show();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp.leftMargin = Ui.dp(this, 4);
        lp.rightMargin = Ui.dp(this, 4);
        row.addView(cityBtn, new LinearLayout.LayoutParams(lp));
        row.addView(methodBtn, new LinearLayout.LayoutParams(lp));
        card.addView(row);
        card.addView(Ui.muted(this, "الحساب بيتم على الموبايل من غير نت، وبيتحدّث كل يوم لوحده."));
        return card;
    }

    // ---------------- one-tap setup ----------------

    private static final int S_RUNTIME = 0;
    private static final int S_EXACT = 1;
    private static final int S_DND = 2;
    private static final int S_WRITE = 3;
    private static final int S_USAGE = 4;
    private static final int S_OVERLAY = 5;
    private static final int S_BATTERY = 6;
    private static final int STEP_COUNT = 7;

    private int setupStep = -1;
    private boolean setupWaiting = false;

    private String[] runtimePerms() {
        java.util.ArrayList<String> l = new java.util.ArrayList<String>();
        if (Build.VERSION.SDK_INT >= 33) l.add("android.permission.POST_NOTIFICATIONS");
        l.add("android.permission.ACCESS_FINE_LOCATION");
        l.add("android.permission.READ_PHONE_STATE");
        if (Build.VERSION.SDK_INT >= 31) l.add("android.permission.BLUETOOTH_CONNECT");
        return l.toArray(new String[0]);
    }

    private boolean runtimeAllGranted() {
        if (Build.VERSION.SDK_INT < 23) return true;
        for (String p : runtimePerms()) {
            if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) return false;
        }
        return true;
    }

    private boolean exactAlarmsOk() {
        if (Build.VERSION.SDK_INT < 31) return true;
        try {
            android.app.AlarmManager am = (android.app.AlarmManager) getSystemService(Context.ALARM_SERVICE);
            return am != null && am.canScheduleExactAlarms();
        } catch (Throwable t) {
            return false;
        }
    }

    private boolean stepGranted(int step) {
        try {
            if (step == S_RUNTIME) return runtimeAllGranted();
            if (step == S_EXACT) return exactAlarmsOk();
            if (step == S_DND) {
                NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                return nm != null && nm.isNotificationPolicyAccessGranted();
            }
            if (step == S_WRITE) return Phone.canWriteSettings(this);
            if (step == S_USAGE) return Phone.hasUsageAccess(this);
            if (step == S_OVERLAY) return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
            if (step == S_BATTERY) {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
            }
        } catch (Throwable ignored) {
        }
        return true;
    }

    private String stepLabel(int step) {
        if (step == S_RUNTIME) return "الإشعارات والموقع والمكالمات";
        if (step == S_EXACT) return "المنبهات الدقيقة";
        if (step == S_DND) return "عدم الإزعاج";
        if (step == S_WRITE) return "السطوع وإعدادات النظام";
        if (step == S_USAGE) return "معرفة التطبيق المفتوح";
        if (step == S_OVERLAY) return "فتح التطبيقات من الخلفية";
        if (step == S_BATTERY) return "استثناء البطارية";
        return "";
    }

    private int missingSteps() {
        int n = 0;
        for (int i = 0; i < STEP_COUNT; i++) if (!stepGranted(i)) n++;
        return n;
    }

    private View setupCard() {
        int missing = missingSteps();
        LinearLayout card = Ui.card(this);
        if (missing == 0) {
            LinearLayout row = Ui.hbox(this);
            row.addView(Ui.pill(this, "جاهز ✓", Ui.GREEN));
            row.addView(Ui.gapW(this, 8));
            TextView t = Ui.text(this, "كل حاجة جاهزة — الأوامر شغالة", 14, Ui.TEXT, true);
            row.addView(t, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            card.addView(row);
            return card;
        }
        card.setBackground(Ui.bgStroke(0xFF16140B, Ui.GOLD_DARK, this, 18, 1));
        card.addView(Ui.text(this, "التطبيق شغال — " + Store.get(this).enabledCount() + " أمر مفعّل من أول مرة", 15, Ui.GOLD, true));
        card.addView(Ui.muted(this, setupStep >= 0
                ? "خطوة " + (Math.min(setupStep, STEP_COUNT - 1) + 1) + " من " + STEP_COUNT
                + " — " + stepLabel(Math.min(setupStep, STEP_COUNT - 1)) + ". دوس سماح وارجع للتطبيق."
                : "هفتحلك شاشات الصلاحيات واحدة ورا التانية بالترتيب. دوس «سماح» في كل واحدة وارجع."));
        card.addView(Ui.gap(this, 10));
        Btn3D go = Ui.btn(this, missing + " صلاحية ناقصة — فعّل كل حاجة", Btn3D.PRIMARY);
        go.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startSetup();
            }
        });
        card.addView(go, Ui.full());
        return card;
    }

    private void startSetup() {
        setupStep = 0;
        setupWaiting = false;
        advanceSetup();
    }

    private void advanceSetup() {
        while (setupStep >= 0 && setupStep < STEP_COUNT && stepGranted(setupStep)) setupStep++;
        if (setupStep < 0) return;
        if (setupStep >= STEP_COUNT) {
            setupStep = -1;
            Ui.toast(this, "كل حاجة جاهزة ✓");
            rebuild();
            return;
        }
        rebuild();
        runStep(setupStep);
    }

    private void runStep(int step) {
        try {
            if (step == S_RUNTIME) {
                requestPermissions(runtimePerms(), 9002);
                return;
            }
            Intent i;
            if (step == S_EXACT) {
                i = new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:" + getPackageName()));
            } else if (step == S_DND) {
                i = new Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS);
            } else if (step == S_WRITE) {
                i = new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                        Uri.parse("package:" + getPackageName()));
            } else if (step == S_USAGE) {
                i = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
            } else if (step == S_OVERLAY) {
                i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
            } else {
                i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName()));
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            setupWaiting = true;
            startActivity(i);
        } catch (Throwable t) {
            setupWaiting = false;
            setupStep++;
            advanceSetup();
        }
    }

    private View ruleCard(final Rule r) {
        LinearLayout card = Ui.card(this);
        LinearLayout top = Ui.hbox(this);
        LinearLayout col = Ui.vbox(this);
        col.addView(Ui.text(this, r.name, 15, Ui.TEXT, true));
        col.addView(Ui.muted(this, "لما: " + Preview.shortTrigger(r)));
        col.addView(Ui.muted(this, "هيعمل: " + Preview.shortActions(r)));
        if (!r.constraints.isEmpty()) {
            col.addView(Ui.muted(this, "بشرط: " + Preview.joinNodes(r.constraints, " و")));
        }
        top.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Switch sw = new Switch(this);
        sw.setChecked(r.enabled);
        sw.setOnCheckedChangeListener(new android.widget.CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(android.widget.CompoundButton b, boolean on) {
                r.enabled = on;
                Store.get(MainActivity.this).persist();
                AlarmScheduler.rescheduleAll(MainActivity.this);
            }
        });
        top.addView(sw);
        card.addView(top);
        card.addView(Ui.gap(this, 6));
        LinearLayout meta = Ui.hbox(this);
        meta.addView(Ui.pill(this, "أولوية " + r.priority, Ui.GOLD));
        meta.addView(Ui.gapW(this, 8));
        TextView stats = Ui.muted(this, "اتنفّذ " + r.runCount + " مرة · آخر مرة: " + Ui.timeAgo(r.lastRun));
        meta.addView(stats, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        card.addView(meta);
        card.addView(Ui.gap(this, 8));

        LinearLayout acts = Ui.hbox(this);
        Btn3D edit = Ui.btn(this, "تعديل", Btn3D.OUTLINE);
        edit.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent i = new Intent(MainActivity.this, RuleEditActivity.class);
                i.putExtra("ruleId", r.id);
                startActivity(i);
            }
        });
        Btn3D test = Ui.btn(this, "جرّب الآن", Btn3D.OUTLINE);
        test.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Firing.runOne(MainActivity.this, r);
                tab = TAB_LOG;
                rebuild();
                Ui.toast(MainActivity.this, "اتنفّذ — شوف السجل");
            }
        });
        Btn3D del = Ui.btn(this, "حذف", Btn3D.GHOST);
        del.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmDelete(r);
            }
        });
        LinearLayout.LayoutParams p1 = new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        p1.leftMargin = Ui.dp(this, 4);
        p1.rightMargin = Ui.dp(this, 4);
        acts.addView(edit, new LinearLayout.LayoutParams(p1));
        acts.addView(test, new LinearLayout.LayoutParams(p1));
        acts.addView(del, new LinearLayout.LayoutParams(p1));
        card.addView(acts);
        return card;
    }

    private void confirmDelete(final Rule r) {
        new AlertDialog.Builder(this)
                .setTitle("حذف الأمر؟")
                .setMessage(r.name)
                .setPositiveButton("احذف", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        Store.get(MainActivity.this).remove(r.id);
                        AlarmScheduler.rescheduleAll(MainActivity.this);
                        Ui.toast(MainActivity.this, "اتحذف");
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    // ---------------- library ----------------

    private String libQuery = "";

    private void buildLibrary() {
        content.addView(Ui.text(this, "مكتبة الأوامر", 18, Ui.GOLD, true));
        content.addView(Ui.muted(this, Recipes.all().size() + " أمر جاهز في "
                + Recipes.CATEGORIES.length + " قسم. دوس «أضف» ويبقى شغال فورًا."));
        content.addView(Ui.gap(this, 10));

        final EditText search = Ui.field(this, "دوّر باسم الأمر أو القسم…");
        search.setText(libQuery);
        search.addTextChangedListener(new android.text.TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void onTextChanged(CharSequence s, int a, int b, int c) {
            }

            @Override
            public void afterTextChanged(android.text.Editable e) {
                libQuery = e.toString();
                rebuildLibraryList();
            }
        });
        content.addView(search);
        content.addView(Ui.gap(this, 10));
        libList = Ui.vbox(this);
        content.addView(libList);
        rebuildLibraryList();
    }

    private LinearLayout libList;

    private void rebuildLibraryList() {
        if (libList == null) return;
        libList.removeAllViews();
        String q = LocalParser.norm(libQuery);
        java.util.List<Rule> all = Recipes.all();
        int shown = 0;
        for (String cat : Recipes.CATEGORIES) {
            java.util.ArrayList<Rule> inCat = new java.util.ArrayList<Rule>();
            for (Rule r : all) {
                if (!cat.equals(r.category)) continue;
                if (q.length() > 0) {
                    String hay = LocalParser.norm(r.name + " " + r.category + " " + Preview.sentence(r));
                    if (!hay.contains(q)) continue;
                }
                inCat.add(r);
            }
            if (inCat.isEmpty()) continue;
            TextView head = Ui.text(this, cat + "  (" + inCat.size() + ")", 15, Ui.GOLD, true);
            head.setPadding(0, Ui.dp(this, 10), 0, Ui.dp(this, 6));
            libList.addView(head);
            for (Rule rec : inCat) {
                libList.addView(libraryCard(rec));
                libList.addView(Ui.gap(this, 8));
                shown++;
            }
        }
        if (shown == 0) {
            LinearLayout none = Ui.card(this);
            none.addView(Ui.text(this, "مفيش أمر بالاسم ده", 14, Ui.TEXT, true));
            none.addView(Ui.muted(this, "جرّب كلمة تانية، أو ابنيه بنفسك من «أوامري»."));
            libList.addView(none);
        }
    }

    private View libraryCard(final Rule rec) {
        LinearLayout card = Ui.card(this);
        card.addView(Ui.text(this, rec.name, 14, Ui.TEXT, true));
        card.addView(Ui.gap(this, 4));
        card.addView(Ui.muted(this, Preview.sentence(rec)));
        card.addView(Ui.gap(this, 8));
        boolean has = Store.get(this).hasRecipe(rec.id);
        Btn3D b = Ui.btn(this, has ? "مضاف ✓" : "أضف الأمر", has ? Btn3D.GHOST : Btn3D.PRIMARY);
        if (has) {
            b.setEnabled(false);
        } else {
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    Rule copy = RuleCodec.decRule(RuleCodec.encRule(rec));
                    copy.id = "";
                    copy.enabled = true;
                    Store.get(MainActivity.this).add(copy);
                    AlarmScheduler.rescheduleAll(MainActivity.this);
                    Ui.toast(MainActivity.this, "اتضاف: " + copy.name);
                }
            });
        }
        card.addView(b, Ui.full());
        return card;
    }

    // ---------------- log ----------------

    private void buildLog() {
        LinearLayout head = Ui.hbox(this);
        LinearLayout col = Ui.vbox(this);
        col.addView(Ui.text(this, "سجل التنفيذ", 18, Ui.GOLD, true));
        col.addView(Ui.muted(this, "آخر ٦٠ تنفيذ — إمتى اشتغل الأمر وإيه اللي حصل."));
        head.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        Btn3D clear = Ui.btn(this, "مسح", Btn3D.GHOST);
        clear.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                LogStore.clear(MainActivity.this);
                rebuild();
            }
        });
        LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(Ui.dp(this, 80),
                ViewGroup.LayoutParams.WRAP_CONTENT);
        head.addView(clear, clp);
        content.addView(head);
        content.addView(Ui.gap(this, 12));

        List<LogStore.Entry> all = LogStore.all(this);
        if (all.isEmpty()) {
            LinearLayout card = Ui.card(this);
            card.addView(Ui.text(this, "لسه مفيش تنفيذ", 15, Ui.TEXT, true));
            card.addView(Ui.muted(this, "أول ما أمر يشتغل، هتلاقي هنا الساعة والنتيجة بالتفصيل."));
            content.addView(card);
            return;
        }
        SimpleDateFormat f = new SimpleDateFormat("dd/MM · HH:mm", Locale.US);
        int shown = 0;
        for (LogStore.Entry e : all) {
            if (shown++ >= 60) break;
            LinearLayout card = Ui.card(this);
            LinearLayout row = Ui.hbox(this);
            row.addView(Ui.pill(this, e.ok ? "تم ✓" : "فيه ملاحظة", e.ok ? Ui.GREEN : Ui.RED));
            row.addView(Ui.gapW(this, 8));
            TextView nm = Ui.text(this, e.ruleName, 14, Ui.TEXT, true);
            row.addView(nm, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(Ui.muted(this, f.format(new Date(e.ts))));
            card.addView(row);
            card.addView(Ui.gap(this, 6));
            for (String line : e.lines) {
                TextView lt = Ui.text(this, "• " + line, 12, Ui.MUTED, false);
                lt.setPadding(Ui.dp(this, 2), Ui.dp(this, 2), 0, 0);
                card.addView(lt);
            }
            content.addView(card);
            content.addView(Ui.gap(this, 8));
        }
    }

    // ---------------- permissions ----------------

    private static final int K_RUNTIME = 0;
    private static final int K_ACTION = 1;
    private static final int K_OVERLAY = 2;
    private static final int K_BATTERY = 3;

    private static class Perm {
        String title;
        String why;
        int kind;
        String value;

        Perm(String title, String why, int kind, String value) {
            this.title = title;
            this.why = why;
            this.kind = kind;
            this.value = value;
        }
    }

    private boolean granted(Perm p) {
        try {
            if (p.kind == K_RUNTIME) {
                if (Build.VERSION.SDK_INT < 23) return true;
                return checkSelfPermission(p.value) == PackageManager.PERMISSION_GRANTED;
            }
            if (p.kind == K_OVERLAY) return Build.VERSION.SDK_INT < 23 || Settings.canDrawOverlays(this);
            if (p.kind == K_BATTERY) {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                return pm != null && pm.isIgnoringBatteryOptimizations(getPackageName());
            }
            if (Settings.ACTION_MANAGE_WRITE_SETTINGS.equals(p.value)) return Phone.canWriteSettings(this);
            if (Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS.equals(p.value)) {
                NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
                return nm != null && nm.isNotificationPolicyAccessGranted();
            }
            if (Settings.ACTION_USAGE_ACCESS_SETTINGS.equals(p.value)) return Phone.hasUsageAccess(this);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void buildPerms() {
        content.addView(Ui.text(this, "الصلاحيات", 18, Ui.GOLD, true));
        content.addView(Ui.text(this, "فعّل الصلاحيات دي مرة واحدة بس، وبعدها التطبيق يشتغل لوحده.", 13, Ui.TEXT, false));
        content.addView(Ui.muted(this, "كل صلاحية ليها سبب مكتوب. اللي مش محتاجه مش هتحتاجه — بس الأمر اللي محتاجها مش هيشتغل من غيرها."));
        content.addView(Ui.gap(this, 12));

        java.util.ArrayList<Perm> perms = new java.util.ArrayList<Perm>();
        if (Build.VERSION.SDK_INT >= 33) {
            perms.add(new Perm("الإشعارات", "عشان التنبيهات اللي الأوامر بتبعتها، وعشان الخدمة تفضل شغالة.",
                    K_RUNTIME, "android.permission.POST_NOTIFICATIONS"));
        }
        perms.add(new Perm("حالة المكالمات", "عشان أوامر «مكالمة واردة» و«انتهاء المكالمة».",
                K_RUNTIME, "android.permission.READ_PHONE_STATE"));
        perms.add(new Perm("الموقع", "أندرويد بيطلبها عشان التطبيق يعرف اسم شبكة الواي فاي المتصلة.",
                K_RUNTIME, "android.permission.ACCESS_FINE_LOCATION"));
        if (Build.VERSION.SDK_INT >= 31) {
            perms.add(new Perm("البلوتوث", "عشان أوامر توصيل وفصل البلوتوث.",
                    K_RUNTIME, "android.permission.BLUETOOTH_CONNECT"));
        }
        perms.add(new Perm("تعديل إعدادات النظام", "عشان التحكم في سطوع الشاشة.",
                K_ACTION, Settings.ACTION_MANAGE_WRITE_SETTINGS));
        perms.add(new Perm("عدم الإزعاج", "عشان تشغيل وإيقاف وضع عدم الإزعاج.",
                K_ACTION, Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS));
        perms.add(new Perm("استخدام التطبيقات", "عشان أمر «فتح تطبيق معين».",
                K_ACTION, Settings.ACTION_USAGE_ACCESS_SETTINGS));
        perms.add(new Perm("الظهور فوق التطبيقات", "أندرويد بيمنع فتح التطبيقات والروابط من الخلفية من غير الصلاحية دي.",
                K_OVERLAY, ""));
        perms.add(new Perm("استثناء من توفير البطارية", "عشان النظام ما يوقّفش خدمة الأتمتة لما الموبايل ينام.",
                K_BATTERY, ""));

        for (final Perm p : perms) {
            LinearLayout card = Ui.card(this);
            LinearLayout row = Ui.hbox(this);
            LinearLayout col = Ui.vbox(this);
            col.addView(Ui.text(this, p.title, 14, Ui.TEXT, true));
            col.addView(Ui.muted(this, p.why));
            row.addView(col, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            boolean ok = granted(p);
            row.addView(Ui.pill(this, ok ? "مفعّلة" : "مطلوبة", ok ? Ui.GREEN : Ui.RED));
            card.addView(row);
            card.addView(Ui.gap(this, 8));
            Btn3D b = Ui.btn(this, ok ? "افتح الإعدادات" : "افتح وأفعّلها", ok ? Btn3D.GHOST : Btn3D.PRIMARY);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    openPerm(p);
                }
            });
            card.addView(b, Ui.full());
            content.addView(card);
            content.addView(Ui.gap(this, 10));
        }
        content.addView(Ui.gap(this, 6));
        LinearLayout note = Ui.card(this);
        note.addView(Ui.text(this, "حاجات أندرويد بيمنعها", 14, Ui.GOLD, true));
        note.addView(Ui.muted(this, "• تشغيل/إيقاف الواي فاي والبلوتوث برمجيًا: أندرويد ١٠+ بيمنعها للتطبيقات العادية — التطبيق بيفتحلك اللوحة بدل ما يغيّرها بنفسه."));
        note.addView(Ui.muted(this, "• إرسال رسالة واتساب لوحده: واتساب بيمنع الإرسال التلقائي — التطبيق بيفتح المحادثة والرسالة جاهزة وتدوس إرسال."));
        note.addView(Ui.muted(this, "• وضع الطيران: مقفول لأي تطبيق عادي."));
        content.addView(note);
    }

    private void openPerm(Perm p) {
        try {
            if (p.kind == K_RUNTIME) {
                requestPermissions(new String[]{p.value}, 9001);
                return;
            }
            Intent i;
            if (p.kind == K_OVERLAY) {
                i = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
            } else if (p.kind == K_BATTERY) {
                i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:" + getPackageName()));
            } else {
                i = new Intent(p.value);
            }
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(i);
        } catch (Throwable t) {
            Ui.toast(this, "مش قادر أفتح الإعدادات دي على الجهاز");
        }
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] perms, int[] results) {
        super.onRequestPermissionsResult(code, perms, results);
        if (code == 9002 && setupStep >= 0) {
            setupStep++;
            advanceSetup();
            return;
        }
        rebuild();
    }
}
