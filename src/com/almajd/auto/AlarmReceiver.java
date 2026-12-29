package com.almajd.auto;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Fires the rule that owns a time trigger. */
public class AlarmReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        final Context ctx = c.getApplicationContext();
        final String id = intent == null ? null : intent.getStringExtra("ruleId");
        final PendingResult pr = goAsync();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    Rule r = Store.get(ctx).byId(id);
                    if (r != null && r.enabled) Firing.runOne(ctx, r);
                } catch (Throwable ignored) {
                }
                try {
                    AlarmScheduler.rescheduleAll(ctx);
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
