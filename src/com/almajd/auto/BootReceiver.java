package com.almajd.auto;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

/** Starts the automation service again after a reboot or an app update. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        String a = intent == null ? null : intent.getAction();
        if (a == null) return;
        final Context ctx = c.getApplicationContext();
        try {
            if (Store.get(ctx).masterOn()) AutomationService.start(ctx);
            AlarmScheduler.rescheduleAll(ctx);
        } catch (Throwable ignored) {
        }
        if (Intent.ACTION_BOOT_COMPLETED.equals(a) || Intent.ACTION_MY_PACKAGE_REPLACED.equals(a)) {
            final PendingResult pr = goAsync();
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        Thread.sleep(4000);
                        Firing.dispatch(ctx, new Ev("boot"));
                    } catch (Throwable ignored) {
                    }
                    try {
                        pr.finish();
                    } catch (Throwable ignored) {
                    }
                }
            }).start();
        }
    }
}
