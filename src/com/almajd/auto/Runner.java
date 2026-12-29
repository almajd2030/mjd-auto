package com.almajd.auto;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.media.AudioManager;
import android.net.Uri;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.provider.Settings;
import android.speech.tts.TextToSpeech;

import java.util.Locale;

/** Runs one action on the device. Returns "تم" on success or a short Arabic reason. */
final class Runner {
    private static TextToSpeech tts;
    private static String pendingSpeech;

    private Runner() {
    }

    static String run(Context ctx, Node a) {
        String t = a.type;
        try {
            if (t.equals("ringer")) return ringer(ctx, a.get("mode"));
            if (t.equals("volume")) return volume(ctx, a);
            if (t.equals("brightness")) return brightness(ctx, a);
            if (t.equals("wifi")) return wifi(ctx, "on".equals(a.get("state")));
            if (t.equals("bt")) return bt(ctx, "on".equals(a.get("state")));
            if (t.equals("dnd")) return dnd(ctx, "on".equals(a.get("state")));
            if (t.equals("launch")) return launch(ctx, a);
            if (t.equals("url")) return openUrl(ctx, a.get("url"));
            if (t.equals("notify")) return notifyUser(ctx, a.get("title"), a.get("text"));
            if (t.equals("speak")) {
                speak(ctx, a.get("text"));
                return "تم";
            }
            if (t.equals("vibrate")) return vibrate(ctx, a.getInt("ms", 500));
            if (t.equals("whatsapp")) return whatsapp(ctx, a.get("number"), a.get("text"));
            if (t.equals("alarm")) return setAlarm(ctx, a.get("time"));
            if (t.equals("prayertimes")) return prayerTimes(ctx);
            return "نوع الإجراء مش معروف: " + t;
        } catch (SecurityException se) {
            return "محتاج صلاحية — افتح صفحة الصلاحيات";
        } catch (Throwable e) {
            return "فشل: " + e.getClass().getSimpleName();
        }
    }

    /** Says today's prayer times out loud, computed on the phone. */
    private static String prayerTimes(Context c) {
        int city = Store.get(c).city();
        int method = Store.get(c).method();
        double lat = PrayerCalc.CITY_COORDS[city][0];
        double lon = PrayerCalc.CITY_COORDS[city][1];
        int[] t = PrayerCalc.today(lat, lon, method);
        StringBuilder sb = new StringBuilder("مواقيت النهاردة في " + PrayerCalc.CITY_NAMES[city] + ": ");
        for (int i = 0; i < PrayerCalc.KEYS.length; i++) {
            sb.append(PrayerCalc.NAMES[i]).append(" ").append(PrayerCalc.hhmm(t[i]));
            if (i < PrayerCalc.KEYS.length - 1) sb.append("، ");
        }
        speak(c, sb.toString());
        return "تم";
    }

    /** Opens the system alarm screen pre-filled, so the user taps Save once. */
    private static String setAlarm(Context c, String time) {
        String hh = "07";
        String mm = "00";
        try {
            String[] hm = (time == null ? "" : time.trim()).split(":");
            if (hm.length == 2) {
                hh = hm[0];
                mm = hm[1];
            }
        } catch (Throwable ignored) {
        }
        Intent i = new Intent(android.provider.AlarmClock.ACTION_SET_ALARM);
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            i.putExtra(android.provider.AlarmClock.EXTRA_HOUR, Integer.parseInt(hh));
            i.putExtra(android.provider.AlarmClock.EXTRA_MINUTES, Integer.parseInt(mm));
        } catch (Throwable ignored) {
        }
        i.putExtra(android.provider.AlarmClock.EXTRA_SKIP_UI, false);
        i.putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, "أتمتة المجد");
        c.startActivity(i);
        return "تم";
    }

    private static AudioManager audio(Context c) {
        return (AudioManager) c.getSystemService(Context.AUDIO_SERVICE);
    }

    private static String ringer(Context c, String mode) {
        AudioManager am = audio(c);
        if (am == null) return "الصوت مش متاح";
        int m = AudioManager.RINGER_MODE_NORMAL;
        if ("silent".equals(mode)) m = AudioManager.RINGER_MODE_SILENT;
        else if ("vibrate".equals(mode)) m = AudioManager.RINGER_MODE_VIBRATE;
        am.setRingerMode(m);
        return "تم";
    }

    private static String volume(Context c, Node a) {
        AudioManager am = audio(c);
        if (am == null) return "الصوت مش متاح";
        int stream = AudioManager.STREAM_MUSIC;
        String s = a.get("stream");
        if ("ring".equals(s)) stream = AudioManager.STREAM_RING;
        else if ("alarm".equals(s)) stream = AudioManager.STREAM_ALARM;
        int max = am.getStreamMaxVolume(stream);
        int target = Math.round(max * Math.max(0, Math.min(100, a.getInt("percent", 50))) / 100f);
        am.setStreamVolume(stream, target, 0);
        return "تم";
    }

    private static String brightness(Context c, Node a) {
        if (!Phone.canWriteSettings(c)) return "محتاج صلاحية «تعديل إعدادات النظام» من صفحة الصلاحيات";
        int pct = Math.max(1, Math.min(100, a.getInt("percent", 70)));
        int value = Math.max(10, Math.round(255 * pct / 100f));
        Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL);
        boolean ok = Settings.System.putInt(c.getContentResolver(), Settings.System.SCREEN_BRIGHTNESS, value);
        return ok ? "تم" : "النظام رفض تغيير السطوع";
    }

    @SuppressWarnings("deprecation")
    private static String wifi(Context c, boolean on) {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                Intent i = new Intent(Settings.Panel.ACTION_WIFI);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i);
                return "أندرويد ١٠+ بيمنع التطبيقات من تشغيل/إيقاف الواي فاي — فتحتلك لوحة الواي فاي";
            } catch (Throwable t) {
                return "أندرويد ١٠+ بيمنع التطبيقات من تشغيل/إيقاف الواي فاي";
            }
        }
        try {
            android.net.wifi.WifiManager wm =
                    (android.net.wifi.WifiManager) c.getApplicationContext().getSystemService(Context.WIFI_SERVICE);
            if (wm == null) return "الواي فاي مش متاح";
            boolean ok = wm.setWifiEnabled(on);
            return ok ? "تم" : "الجهاز رفض تغيير الواي فاي";
        } catch (Throwable t) {
            return "الجهاز رفض تغيير الواي فاي";
        }
    }

    @SuppressWarnings("deprecation")
    private static String bt(Context c, boolean on) {
        if (Build.VERSION.SDK_INT >= 33) {
            try {
                Intent i = new Intent(Settings.ACTION_BLUETOOTH_SETTINGS);
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                c.startActivity(i);
                return "أندرويد ١٣+ بيمنع تشغيل/إيقاف البلوتوث برمجيًا — فتحتلك إعدادات البلوتوث";
            } catch (Throwable t) {
                return "أندرويد ١٣+ بيمنع تشغيل/إيقاف البلوتوث برمجيًا";
            }
        }
        try {
            android.bluetooth.BluetoothManager bm =
                    (android.bluetooth.BluetoothManager) c.getSystemService(Context.BLUETOOTH_SERVICE);
            if (bm == null || bm.getAdapter() == null) return "البلوتوث مش متاح";
            boolean ok = bm.getAdapter().enable();
            return ok ? "تم" : "الجهاز رفض تغيير البلوتوث";
        } catch (Throwable t) {
            return "محتاج صلاحية البلوتوث";
        }
    }

    private static String dnd(Context c, boolean on) {
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return "الإشعارات مش متاحة";
        if (Build.VERSION.SDK_INT >= 23 && !nm.isNotificationPolicyAccessGranted()) {
            return "محتاج صلاحية «الوصول لعدم الإزعاج» من صفحة الصلاحيات";
        }
        nm.setInterruptionFilter(on ? NotificationManager.INTERRUPTION_FILTER_PRIORITY
                : NotificationManager.INTERRUPTION_FILTER_ALL);
        return "تم";
    }

    private static String launch(Context c, Node a) {
        String pkg = a.get("pkg").trim();
        if (pkg.length() == 0) return "اختار تطبيق أول";
        Intent i = c.getPackageManager().getLaunchIntentForPackage(pkg);
        if (i == null) return "التطبيق مش متسطّب على الموبايل";
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            c.startActivity(i);
            return "تم";
        } catch (Throwable t) {
            return "أندرويد بيمنع فتح التطبيقات من الخلفية — افتح صلاحية «الظهور فوق التطبيقات»";
        }
    }

    private static String openUrl(Context c, String url) {
        String u = url == null ? "" : url.trim();
        if (u.length() == 0) return "الرابط فاضي";
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://" + u;
        try {
            Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
            i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            c.startActivity(i);
            return "تم";
        } catch (Throwable t) {
            return "أندرويد بيمنع فتح الروابط من الخلفية — افتح صلاحية «الظهور فوق التطبيقات»";
        }
    }

    private static String notifyUser(Context c, String title, String text) {
        try {
            if (Build.VERSION.SDK_INT >= 33
                    && c.checkSelfPermission("android.permission.POST_NOTIFICATIONS")
                    != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                return "الإشعارات مقفولة للتطبيق — افتحها من صفحة الصلاحيات";
            }
            NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
            if (nm == null) return "الإشعارات مش متاحة";
            String ch = "mjd_rules";
            if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(new NotificationChannel(ch, "أوامر الأتمتة",
                        NotificationManager.IMPORTANCE_DEFAULT));
            }
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(c, ch) : new Notification.Builder(c);
            String ttl = title == null || title.trim().length() == 0 ? "أتمتة المجد" : title;
            String body = text == null ? "" : text;
            b.setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle(ttl)
                    .setContentText(body)
                    .setStyle(new Notification.BigTextStyle().bigText(body))
                    .setAutoCancel(true);
            nm.notify((int) (System.currentTimeMillis() % 100000), b.build());
            return "تم";
        } catch (Throwable t) {
            return "فشل الإشعار: " + t.getClass().getSimpleName();
        }
    }

    private static void speak(Context c, String text) {
        final String say = text == null ? "" : text.trim();
        if (say.length() == 0) return;
        if (tts == null) {
            pendingSpeech = say;
            tts = new TextToSpeech(c.getApplicationContext(), new TextToSpeech.OnInitListener() {
                @Override
                public void onInit(int status) {
                    if (status != TextToSpeech.SUCCESS) return;
                    try {
                        int r = tts.setLanguage(new Locale("ar"));
                        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                            tts.setLanguage(Locale.getDefault());
                        }
                    } catch (Throwable ignored) {
                    }
                    if (pendingSpeech != null) {
                        tts.speak(pendingSpeech, TextToSpeech.QUEUE_FLUSH, null, "mjd");
                        pendingSpeech = null;
                    }
                }
            });
        } else {
            try {
                tts.speak(say, TextToSpeech.QUEUE_FLUSH, null, "mjd");
            } catch (Throwable ignored) {
            }
        }
    }

    private static String vibrate(Context c, int ms) {
        Vibrator v = (Vibrator) c.getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) return "الجهاز مفيهوش اهتزاز";
        int d = Math.max(50, Math.min(10000, ms));
        if (Build.VERSION.SDK_INT >= 26) {
            v.vibrate(VibrationEffect.createOneShot(d, VibrationEffect.DEFAULT_AMPLITUDE));
        } else {
            v.vibrate(d);
        }
        return "تم";
    }

    private static String whatsapp(Context c, String number, String text) {
        String digits = number == null ? "" : number.replaceAll("[^0-9]", "");
        if (digits.length() < 8) return "الرقم مش مظبوط — اكتبه بالكود الدولي";
        String url = "https://wa.me/" + digits;
        if (text != null && text.trim().length() > 0) url += "?text=" + Uri.encode(text);
        Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            c.startActivity(i);
            return "تم — فتحتلك المحادثة والرسالة جاهزة للإرسال";
        } catch (Throwable t) {
            try {
                c.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
                return "تم — فتحت رابط واتساب";
            } catch (Throwable t2) {
                return "واتساب مش متسطّب على الموبايل";
            }
        }
    }
}
