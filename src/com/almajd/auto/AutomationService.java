package com.almajd.auto;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.bluetooth.BluetoothDevice;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.ServiceInfo;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkRequest;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.telephony.TelephonyManager;

import java.util.HashSet;

/** Foreground service that listens for trigger events and runs the user's rules. */
public class AutomationService extends Service {
    public static final String ACTION_START = "com.almajd.auto.START";
    public static final String ACTION_STOP = "com.almajd.auto.STOP";
    public static final int NOTIF_ID = 4242;
    public static volatile boolean running = false;

    private Handler handler;
    private BroadcastReceiver rx;
    private ConnectivityManager.NetworkCallback netCb;
    private int lastBattery = -1;
    private String lastSsid = "";
    private boolean wasRinging = false;
    private boolean wasOffhook = false;
    private String lastPkg = "";
    private final HashSet<String> minuteFired = new HashSet<String>();

    public static void start(Context c) {
        try {
            Intent i = new Intent(c, AutomationService.class).setAction(ACTION_START);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable ignored) {
        }
    }

    public static void stop(Context c) {
        try {
            Intent i = new Intent(c, AutomationService.class).setAction(ACTION_STOP);
            c.startService(i);
        } catch (Throwable ignored) {
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        handler = new Handler(Looper.getMainLooper());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            Store.get(this).setMasterOn(false);
            stopSelf();
            return START_NOT_STICKY;
        }
        Store.get(this).setMasterOn(true);
        if (!startForegroundSafe()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        running = true;
        registerAll();
        AlarmScheduler.rescheduleAll(this);
        handler.removeCallbacks(tick);
        handler.post(tick);
        return START_STICKY;
    }

    private boolean startForegroundSafe() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            String ch = "mjd_service";
            if (Build.VERSION.SDK_INT >= 26 && nm != null) {
                nm.createNotificationChannel(new NotificationChannel(ch, "خدمة الأتمتة",
                        NotificationManager.IMPORTANCE_LOW));
            }
            int count = Store.get(this).enabledCount();
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, ch) : new Notification.Builder(this);
            Intent open = new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            int pf = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) pf |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent pi = PendingIntent.getActivity(this, 1, open, pf);
            Intent stopI = new Intent(this, AutomationService.class).setAction(ACTION_STOP);
            PendingIntent stopPi = PendingIntent.getService(this, 2, stopI, pf);
            b.setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle("أتمتة المجد شغالة")
                    .setContentText(count == 0 ? "جاهزة — ضيف أمرك الأول" : count + " أمر نشط بيشتغل في الخلفية")
                    .setOngoing(true)
                    .setContentIntent(pi)
                    .addAction(android.R.drawable.ic_menu_close_clear_cancel, "إيقاف", stopPi);
            Notification n = b.build();
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
            } else {
                startForeground(NOTIF_ID, n);
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private void registerAll() {
        if (rx == null) {
            rx = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent intent) {
                    try {
                        handle(intent);
                    } catch (Throwable ignored) {
                    }
                }
            };
        }
        IntentFilter f = new IntentFilter();
        f.addAction(Intent.ACTION_POWER_CONNECTED);
        f.addAction(Intent.ACTION_POWER_DISCONNECTED);
        f.addAction(Intent.ACTION_BATTERY_CHANGED);
        f.addAction(Intent.ACTION_SCREEN_ON);
        f.addAction(Intent.ACTION_SCREEN_OFF);
        f.addAction(Intent.ACTION_USER_PRESENT);
        f.addAction(BluetoothDevice.ACTION_ACL_CONNECTED);
        f.addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED);
        f.addAction(TelephonyManager.ACTION_PHONE_STATE_CHANGED);
        try {
            if (Build.VERSION.SDK_INT >= 33) registerReceiver(rx, f, Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(rx, f);
        } catch (Throwable ignored) {
        }
        try {
            ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
            if (cm != null && netCb == null) {
                NetworkRequest req = new NetworkRequest.Builder()
                        .addTransportType(android.net.NetworkCapabilities.TRANSPORT_WIFI).build();
                netCb = new ConnectivityManager.NetworkCallback() {
                    @Override
                    public void onAvailable(Network network) {
                        handler.postDelayed(new Runnable() {
                            @Override
                            public void run() {
                                String s = Phone.currentSsid(AutomationService.this);
                                if (!s.equals(lastSsid)) {
                                    lastSsid = s;
                                    Firing.dispatch(AutomationService.this,
                                            new Ev("wifi_connect").put("ssid", s));
                                }
                            }
                        }, 1500);
                    }

                    @Override
                    public void onLost(Network network) {
                        String old = lastSsid;
                        lastSsid = "";
                        Firing.dispatch(AutomationService.this, new Ev("wifi_disconnect").put("ssid", old));
                    }
                };
                cm.registerNetworkCallback(req, netCb);
            }
        } catch (Throwable ignored) {
        }
    }

    private void handle(Intent intent) {
        String a = intent.getAction();
        if (a == null) return;
        if (a.equals(Intent.ACTION_POWER_CONNECTED)) {
            Firing.dispatch(this, new Ev("charger_on"));
        } else if (a.equals(Intent.ACTION_POWER_DISCONNECTED)) {
            Firing.dispatch(this, new Ev("charger_off"));
        } else if (a.equals(Intent.ACTION_BATTERY_CHANGED)) {
            battery(intent);
        } else if (a.equals(Intent.ACTION_SCREEN_ON)) {
            Firing.dispatch(this, new Ev("screen_on"));
        } else if (a.equals(Intent.ACTION_SCREEN_OFF)) {
            Firing.dispatch(this, new Ev("screen_off"));
        } else if (a.equals(BluetoothDevice.ACTION_ACL_CONNECTED)) {
            Firing.dispatch(this, new Ev("bt_connect").put("device", deviceName(intent)));
        } else if (a.equals(BluetoothDevice.ACTION_ACL_DISCONNECTED)) {
            Firing.dispatch(this, new Ev("bt_disconnect").put("device", deviceName(intent)));
        } else if (a.equals(TelephonyManager.ACTION_PHONE_STATE_CHANGED)) {
            phoneState(intent);
        }
    }

    private String deviceName(Intent intent) {
        try {
            BluetoothDevice d = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if (d == null) return "";
            String n = d.getName();
            return n == null ? "" : n;
        } catch (Throwable t) {
            return "";
        }
    }

    private void battery(Intent intent) {
        int lvl = intent.getIntExtra("level", -1);
        int scale = intent.getIntExtra("scale", 100);
        if (lvl < 0 || scale <= 0) return;
        int level = Math.round(lvl * 100f / scale);
        if (lastBattery < 0) {
            lastBattery = level;
            return;
        }
        int prev = lastBattery;
        lastBattery = level;
        if (prev == level) return;
        for (Rule r : Store.get(this).rules()) {
            if (!r.enabled) continue;
            for (Node t : r.triggers) {
                if (t.type.equals("battery_below")) {
                    int thr = t.getInt("percent", 20);
                    if (Cross.down(prev, level, thr)) Firing.runOne(this, r);
                } else if (t.type.equals("battery_above")) {
                    int thr = t.getInt("percent", 80);
                    if (Cross.up(prev, level, thr)) Firing.runOne(this, r);
                }
            }
        }
    }

    private void phoneState(Intent intent) {
        String state = intent.getStringExtra(TelephonyManager.EXTRA_STATE);
        if (TelephonyManager.EXTRA_STATE_RINGING.equals(state)) {
            wasRinging = true;
            String num = intent.getStringExtra(TelephonyManager.EXTRA_INCOMING_NUMBER);
            Firing.dispatch(this, new Ev("call_in").put("who", num == null ? "" : num));
        } else if (TelephonyManager.EXTRA_STATE_OFFHOOK.equals(state)) {
            wasOffhook = true;
        } else if (TelephonyManager.EXTRA_STATE_IDLE.equals(state)) {
            if (wasRinging || wasOffhook) Firing.dispatch(this, new Ev("call_end"));
            wasRinging = false;
            wasOffhook = false;
        }
    }

    private boolean anyAppOpenRule() {
        for (Rule r : Store.get(this).rules()) if (r.enabled && r.usesTrigger("app_open")) return true;
        return false;
    }

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            try {
                tickBody();
            } catch (Throwable ignored) {
            }
            if (handler != null) handler.postDelayed(this, 5000);
        }
    };

    private void tickBody() {
        Env env = Phone.snapshot(this);
        int nowMin = env.hour * 60 + env.minute;
        for (Rule r : Store.get(this).rules()) {
            if (!r.enabled) continue;
            for (Node t : r.triggers) {
                if (!t.type.equals("time")) continue;
                int m = TimeUtil.parseMinutes(t.get("time"));
                if (m != nowMin) continue;
                if (!TimeUtil.dayIn(t.get("days"), env.dayOfWeek)) continue;
                String key = r.id + "@" + nowMin;
                if (minuteFired.contains(key)) continue;
                minuteFired.add(key);
                Firing.runOne(this, r);
            }
        }
        if (minuteFired.size() > 400) minuteFired.clear();
        if (anyAppOpenRule()) pollAppOpen();
    }

    private void pollAppOpen() {
        if (!Phone.hasUsageAccess(this)) return;
        try {
            android.app.usage.UsageStatsManager usm =
                    (android.app.usage.UsageStatsManager) getSystemService(Context.USAGE_STATS_SERVICE);
            if (usm == null) return;
            long now = System.currentTimeMillis();
            android.app.usage.UsageEvents evs = usm.queryEvents(now - 12000, now);
            android.app.usage.UsageEvents.Event e = new android.app.usage.UsageEvents.Event();
            String found = null;
            while (evs.hasNextEvent()) {
                evs.getNextEvent(e);
                int type = e.getEventType();
                boolean foreground = type == android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND
                        || (Build.VERSION.SDK_INT >= 29
                        && type == android.app.usage.UsageEvents.Event.ACTIVITY_RESUMED);
                if (foreground) found = e.getPackageName();
            }
            if (found == null || found.equals(lastPkg) || found.equals(getPackageName())) return;
            lastPkg = found;
            Firing.dispatch(this, new Ev("app_open").put("pkg", found));
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onDestroy() {
        running = false;
        try {
            if (rx != null) unregisterReceiver(rx);
        } catch (Throwable ignored) {
        }
        try {
            if (netCb != null) {
                ConnectivityManager cm = (ConnectivityManager) getSystemService(CONNECTIVITY_SERVICE);
                if (cm != null) cm.unregisterNetworkCallback(netCb);
            }
        } catch (Throwable ignored) {
        }
        if (handler != null) handler.removeCallbacks(tick);
        super.onDestroy();
    }
}
