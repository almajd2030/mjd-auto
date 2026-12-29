package com.almajd.auto;

import android.app.Activity;
import android.content.Context;
import android.app.AlertDialog;
import android.app.TimePickerDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Typeface;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.TimePicker;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;

/** Builds a small Arabic form for a trigger's / action's parameters. */
class ParamDialog {
    interface Callback {
        void onDone(LinkedHashMap<String, String> values);
    }

    interface AppCb {
        void onPick(String pkg, String label);
    }

    private ParamDialog() {
    }

    static void show(final Activity a, final Spec spec, LinkedHashMap<String, String> initial,
                     final Callback cb) {
        final LinkedHashMap<String, String> vals = new LinkedHashMap<String, String>();
        for (Param p : spec.params) {
            String v = initial != null && initial.containsKey(p.key) ? initial.get(p.key) : p.def;
            vals.put(p.key, v == null ? "" : v);
        }
        if (initial != null && initial.containsKey("app")) vals.put("app", initial.get("app"));

        final LinkedHashMap<String, EditText> edits = new LinkedHashMap<String, EditText>();
        LinearLayout box = Ui.vbox(a);
        box.setPadding(Ui.dp(a, 18), Ui.dp(a, 8), Ui.dp(a, 18), Ui.dp(a, 4));

        for (final Param p : spec.params) {
            TextView lbl = Ui.text(a, p.label, 13, Ui.GOLD, true);
            lbl.setPadding(0, Ui.dp(a, 6), 0, Ui.dp(a, 4));
            box.addView(lbl);

            if (p.kind == Param.TEXT || p.kind == Param.NUMBER || p.kind == Param.PERCENT) {
                EditText e = Ui.field(a, p.kind == Param.TEXT ? "" : "0");
                e.setText(vals.get(p.key));
                if (p.kind != Param.TEXT) e.setInputType(InputType.TYPE_CLASS_NUMBER);
                edits.put(p.key, e);
                box.addView(e);
            } else if (p.kind == Param.TIME) {
                final TextView tv = Ui.text(a, TimeUtil.pretty(vals.get(p.key)), 16, Ui.TEXT, true);
                tv.setGravity(Gravity.CENTER);
                tv.setPadding(0, Ui.dp(a, 12), 0, Ui.dp(a, 12));
                tv.setBackground(Ui.bgStroke(Ui.CARD2, Ui.LINE, a, 12, 1));
                final String key = p.key;
                tv.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        int m = TimeUtil.parseMinutes(vals.get(key));
                        if (m < 0) m = 8 * 60;
                        new TimePickerDialog(a, android.R.style.Theme_Material_Dialog_Alert,
                                new TimePickerDialog.OnTimeSetListener() {
                                    @Override
                                    public void onTimeSet(TimePicker view, int hour, int minute) {
                                        String hhmm = TimeUtil.two(hour) + ":" + TimeUtil.two(minute);
                                        vals.put(key, hhmm);
                                        tv.setText(TimeUtil.pretty(hhmm));
                                    }
                                }, m / 60, m % 60, true).show();
                    }
                });
                box.addView(tv, Ui.full());
            } else if (p.kind == Param.DAYS) {
                box.addView(daysRow(a, p, vals));
            } else if (p.kind == Param.CHOICE) {
                Spinner sp = new Spinner(a);
                ArrayAdapter<String> ad = new ArrayAdapter<String>(a,
                        android.R.layout.simple_spinner_dropdown_item, p.labels);
                sp.setAdapter(ad);
                int idx = 0;
                for (int i = 0; i < p.values.length; i++) {
                    if (p.values[i].equals(vals.get(p.key))) idx = i;
                }
                sp.setSelection(idx);
                final Param pp = p;
                sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
                    @Override
                    public void onItemSelected(AdapterView<?> parent, View view, int pos, long id) {
                        vals.put(pp.key, pp.values[pos]);
                    }

                    @Override
                    public void onNothingSelected(AdapterView<?> parent) {
                    }
                });
                box.addView(sp);
            } else if (p.kind == Param.APP) {
                final TextView tv = Ui.text(a, appLabel(vals), 15, Ui.TEXT, true);
                tv.setGravity(Gravity.CENTER);
                tv.setPadding(0, Ui.dp(a, 12), 0, Ui.dp(a, 12));
                tv.setBackground(Ui.bgStroke(Ui.CARD2, Ui.LINE, a, 12, 1));
                tv.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        pickApp(a, new AppCb() {
                            @Override
                            public void onPick(String pkg, String label) {
                                vals.put(p.key, pkg);
                                vals.put("app", label);
                                tv.setText(label);
                            }
                        });
                    }
                });
                box.addView(tv, Ui.full());
            }
            box.addView(Ui.gap(a, 6));
        }

        ScrollView sv = new ScrollView(a);
        sv.addView(box);

        new AlertDialog.Builder(a)
                .setTitle(spec.label)
                .setView(sv)
                .setPositiveButton("تم", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int w) {
                        for (String k : edits.keySet()) {
                            vals.put(k, edits.get(k).getText().toString().trim());
                        }
                        cb.onDone(vals);
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    private static String appLabel(LinkedHashMap<String, String> vals) {
        String name = vals.get("app");
        if (name != null && name.length() > 0) return name;
        String pkg = vals.get("pkg");
        return pkg == null || pkg.length() == 0 ? "اختار تطبيق…" : pkg;
    }

    private static View daysRow(Activity a, Param p, final LinkedHashMap<String, String> vals) {
        LinearLayout row = Ui.hbox(a);
        row.setGravity(Gravity.CENTER);
        final List<TextView> chips = new ArrayList<TextView>();
        final String key = p.key;
        String csv = vals.get(key);
        for (int d = 1; d <= 7; d++) {
            final int day = d;
            final TextView chip = Ui.text(a, TimeUtil.DAY_NAMES[d].substring(0, 3), 12, Ui.MUTED, true);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding(Ui.dp(a, 6), Ui.dp(a, 6), Ui.dp(a, 6), Ui.dp(a, 6));
            chip.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            boolean on = TimeUtil.dayIn(csv, d) && csv != null && csv.trim().length() > 0;
            styleChip(chip, on, a);
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean now = isOn(v, a);
                    styleChip(chip, !now, a);
                }
            });
            chips.add(chip);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = Ui.dp(a, 2);
            lp.rightMargin = Ui.dp(a, 2);
            row.addView(chip, lp);
        }
        // read the chips back when the dialog closes
        vals.put(key, csv == null ? "" : csv);
        row.setTag(chips);
        chipSync(row, vals, key, a);
        return row;
    }

    private static void chipSync(View row, final LinkedHashMap<String, String> vals, final String key,
                                 final Activity a) {
        // Chips write their state into vals on every tap through a listener attached here.
        @SuppressWarnings("unchecked")
        final List<TextView> chips = (List<TextView>) row.getTag();
        for (final TextView chip : chips) {
            chip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    boolean now = !chip.isSelected();
                    styleChip(chip, now, a);
                    StringBuilder sb = new StringBuilder();
                    for (int i = 0; i < chips.size(); i++) {
                        if (chips.get(i).isSelected()) {
                            if (sb.length() > 0) sb.append(",");
                            sb.append(i + 1);
                        }
                    }
                    vals.put(key, sb.toString());
                }
            });
        }
    }

    private static boolean isOn(View v, Activity a) {
        return v.isSelected();
    }

    private static void styleChip(TextView chip, boolean on, Activity a) {
        chip.setSelected(on);
        chip.setTextColor(on ? Ui.INK : Ui.MUTED);
        chip.setBackground(on ? Ui.bg(Ui.GOLD, a, 10) : Ui.bgStroke(Ui.CARD2, Ui.LINE, a, 10, 1));
    }

    static void pickApp(final Activity a, final AppCb cb) {
        final List<String[]> apps = launcherApps(a);
        String[] labels = new String[apps.size()];
        for (int i = 0; i < apps.size(); i++) labels[i] = apps.get(i)[0];
        new AlertDialog.Builder(a)
                .setTitle("اختار تطبيق")
                .setItems(labels, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface d, int which) {
                        cb.onPick(apps.get(which)[1], apps.get(which)[0]);
                    }
                })
                .setNegativeButton("إلغاء", null)
                .show();
    }

    static List<String[]> launcherApps(Context a) {
        List<String[]> out = new ArrayList<String[]>();
        try {
            PackageManager pm = a.getPackageManager();
            Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
            List<ResolveInfo> ris = pm.queryIntentActivities(i, 0);
            for (ResolveInfo ri : ris) {
                if (ri.activityInfo == null) continue;
                String label = ri.loadLabel(pm).toString();
                String pkg = ri.activityInfo.packageName;
                boolean dup = false;
                for (String[] o : out) if (o[1].equals(pkg)) dup = true;
                if (!dup) out.add(new String[]{label, pkg});
            }
            Collections.sort(out, new Comparator<String[]>() {
                @Override
                public int compare(String[] x, String[] y) {
                    return x[0].compareToIgnoreCase(y[0]);
                }
            });
        } catch (Throwable ignored) {
        }
        return out;
    }
}
