package com.almajd.auto;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Hands-free assistant: keeps listening for the wake word "يا مجد", then runs the
 * command locally or answers it through the chat function, out loud.
 */
public class VoiceService extends Service {
    public static final String ACTION_START = "com.almajd.auto.VOICE_START";
    public static final String ACTION_STOP = "com.almajd.auto.VOICE_STOP";
    public static final String ACTION_CUT = "com.almajd.auto.VOICE_CUT";
    public static final int NOTIF_ID = 4343;
    public static volatile boolean running = false;

    private SpeechRecognizer recognizer;
    private static VoiceService INSTANCE;
    private boolean paused = false;
    private TextToSpeech tts;
    private boolean ttsReady = false;
    private boolean ttsArabic = false;
    private Handler handler;
    private boolean listening = false;
    private boolean speaking = false;
    private boolean awake = false;
    private boolean stopped = false;
    private final List<String[]> history = new ArrayList<String[]>();
    private BroadcastReceiver screenRx;


    /** True while the background service is holding the microphone. */
    static boolean holdsMic() {
        return running && INSTANCE != null && INSTANCE.recognizer != null;
    }

    /** Hand the mic to the voice screen: stop listening and free the recognizer. */
    static void releaseMic() {
        if (INSTANCE == null) return;
        INSTANCE.paused = true;
        INSTANCE.listening = false;
        try {
            INSTANCE.stopListening();
        } catch (Throwable ignored) {
        }
        try {
            if (INSTANCE.recognizer != null) {
                INSTANCE.recognizer.cancel();
                INSTANCE.recognizer.destroy();
            }
        } catch (Throwable ignored) {
        }
        INSTANCE.recognizer = null;
    }

    /** Take the mic back after the voice screen is done with it. */
    static void resumeMic() {
        if (INSTANCE == null) return;
        INSTANCE.paused = false;
        INSTANCE.startListeningSoon(400);
    }

    public static void start(Context c) {
        try {
            Intent i = new Intent(c, VoiceService.class).setAction(ACTION_START);
            if (Build.VERSION.SDK_INT >= 26) c.startForegroundService(i);
            else c.startService(i);
        } catch (Throwable ignored) {
        }
    }

    public static void stop(Context c) {
        releaseMic();
        try {
            c.startService(new Intent(c, VoiceService.class).setAction(ACTION_STOP));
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
        INSTANCE = this;
        new Thread(new Runnable() {
            @Override
            public void run() {
                Net.ping();
            }
        }).start();
        handler = new Handler(Looper.getMainLooper());
        initTts();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String a = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(a)) {
            Store.get(this).setVoiceOn(false);
            stopSelf();
            return START_NOT_STICKY;
        }
        if (ACTION_CUT.equals(a)) {
            cutSpeech();
            return START_STICKY;
        }
        Store.get(this).setVoiceOn(true);
        if (!foreground()) {
            stopSelf();
            return START_NOT_STICKY;
        }
        running = true;
        stopped = false;
        if (screenRx == null) {
            screenRx = new BroadcastReceiver() {
                @Override
                public void onReceive(Context context, Intent i) {
                    if (Phone.screenOn(VoiceService.this)) startListeningSoon(300);
                }
            };
            IntentFilter f = new IntentFilter(Intent.ACTION_SCREEN_ON);
            try {
                if (Build.VERSION.SDK_INT >= 33) registerReceiver(screenRx, f, Context.RECEIVER_NOT_EXPORTED);
                else registerReceiver(screenRx, f);
            } catch (Throwable ignored) {
            }
        }
        startListeningSoon(200);
        return START_STICKY;
    }

    private boolean foreground() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            String ch = "mjd_voice";
            if (Build.VERSION.SDK_INT >= 26 && nm != null) {
                nm.createNotificationChannel(new NotificationChannel(ch, "مجد بيسمع",
                        NotificationManager.IMPORTANCE_LOW));
            }
            int pf = PendingIntent.FLAG_UPDATE_CURRENT;
            if (Build.VERSION.SDK_INT >= 23) pf |= PendingIntent.FLAG_IMMUTABLE;
            PendingIntent open = PendingIntent.getActivity(this, 11,
                    new Intent(this, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), pf);
            PendingIntent stopPi = PendingIntent.getService(this, 12,
                    new Intent(this, VoiceService.class).setAction(ACTION_STOP), pf);
            Notification.Builder b = Build.VERSION.SDK_INT >= 26
                    ? new Notification.Builder(this, ch) : new Notification.Builder(this);
            b.setSmallIcon(android.R.drawable.ic_btn_speak_now)
                    .setContentTitle("مجد بيسمع")
                    .setContentText("قول «يا مجد» وأنا أرد عليك")
                    .setOngoing(true)
                    .setContentIntent(open)
                    .addAction(android.R.drawable.ic_menu_close_clear_cancel, "إيقاف", stopPi);
            Notification n = b.build();
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(NOTIF_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
            } else {
                startForeground(NOTIF_ID, n);
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    // ---------------- speech out ----------------

    private void initTts() {
        tts = new TextToSpeech(getApplicationContext(), new TextToSpeech.OnInitListener() {
            @Override
            public void onInit(int status) {
                if (status != TextToSpeech.SUCCESS) return;
                try {
                    int r = tts.setLanguage(new Locale("ar", "EG"));
                    if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) {
                        r = tts.setLanguage(new Locale("ar", "SA"));
                    }
                    ttsArabic = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED;
                    if (!ttsArabic) tts.setLanguage(Locale.getDefault());
                    tts.setSpeechRate(0.98f);
                } catch (Throwable ignored) {
                }
                ttsReady = true;
                tts.setOnUtteranceProgressListener(new UtteranceProgressListener() {
                    @Override
                    public void onStart(String id) {
                    }

                    @Override
                    public void onDone(String id) {
                        speaking = false;
                        startListeningSoon(250);
                    }

                    @Override
                    public void onError(String id) {
                        speaking = false;
                        startListeningSoon(250);
                    }
                });
            }
        });
    }

    private int failStreak = 0;

    private void speak(String text) {
        if (text == null || text.trim().length() == 0) return;
        if (!ttsReady || tts == null) {
            startListeningSoon(400);
            return;
        }
        speaking = true;
        stopListening();
        try {
            tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "mjd");
        } catch (Throwable t) {
            speaking = false;
            startListeningSoon(400);
        }
    }

    private void cutSpeech() {
        speaking = false;
        awake = false;
        try {
            if (tts != null) tts.stop();
        } catch (Throwable ignored) {
        }
        startListeningSoon(200);
    }

    // ---------------- speech in ----------------

    private boolean hasMic() {
        return Build.VERSION.SDK_INT < 23
                || checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED;
    }

    private void startListeningSoon(int delay) {
        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                startListening();
            }
        }, delay);
    }

    private void startListening() {
        if (paused) return;
        if (stopped || speaking || listening || !Store.get(this).voiceOn()) return;
        if (!hasMic()) return;
        if (Store.get(this).voiceMode() == 1 && !Phone.screenOn(this)) return;
        try {
            if (!SpeechRecognizer.isRecognitionAvailable(this)) return;
            if (recognizer == null) {
                recognizer = SpeechRecognizer.createSpeechRecognizer(this);
                recognizer.setRecognitionListener(listener);
            }
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG");
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-EG");
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            recognizer.startListening(i);
            listening = true;
        } catch (Throwable t) {
            listening = false;
            startListeningSoon(1500);
        }
    }

    private void stopListening() {
        try {
            if (recognizer != null) recognizer.cancel();
        } catch (Throwable ignored) {
        }
        listening = false;
    }

    private final RecognitionListener listener = new RecognitionListener() {
        @Override
        public void onReadyForSpeech(Bundle params) {
            listening = true;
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
        }

        @Override
        public void onError(int error) {
            listening = false;
            if (speaking) return;
            LogStore.add(VoiceService.this, "\uD83C\uDFA4 استماع دائم", false,
                    Firing.one("خطأ تعرّف: " + VoiceActivity.errorCode(error)));
            boolean engineProblem = error == SpeechRecognizer.ERROR_CLIENT
                    || error == SpeechRecognizer.ERROR_SERVER || error == 12 || error == 13;
            if (engineProblem) {
                try {
                    if (recognizer != null) recognizer.destroy();
                } catch (Throwable ignored) {
                }
                recognizer = null;
                failStreak++;
                if (failStreak >= 2) {
                    failStreak = 0;
                    speak("محتاج أفتح الشاشة عشان أسمعك");
                    try {
                        Intent act = new Intent(VoiceService.this, VoiceActivity.class);
                        act.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        act.putExtra("listen_now", true);
                        startActivity(act);
                    } catch (Throwable ignored) {
                    }
                }
            } else {
                failStreak = 0;
            }
            int delay = (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                    || error == SpeechRecognizer.ERROR_CLIENT) ? 900 : 300;
            startListeningSoon(delay);
        }

        @Override
        public void onResults(Bundle results) {
            listening = false;
            ArrayList<String> texts = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            String best = texts != null && !texts.isEmpty() ? texts.get(0) : "";
            onHeard(best);
        }

        @Override
        public void onPartialResults(Bundle partial) {
        }

        @Override
        public void onEvent(int eventType, Bundle params) {
        }
    };

    // ---------------- what to do with what was heard ----------------

    static boolean hasWakeWord(String norm) {
        return LocalParser.hasWakeWord(norm);
    }

    static String stripWakeWord(String norm) {
        return LocalParser.stripWakeWord(norm);
    }

    private void onHeard(String raw) {
        final String text = raw == null ? "" : raw.trim();
        if (text.length() == 0) {
            startListeningSoon(200);
            return;
        }
        String norm = LocalParser.norm(text);
        if (!awake) {
            if (!hasWakeWord(norm)) {
                startListeningSoon(200);
                return;
            }
            awake = true;
            String rest = stripWakeWord(norm);
            if (rest.length() < 2) {
                speak("أيوه يا محمود، أؤمر.");
                awake = false;
                return;
            }
            handle(rest, text);
            return;
        }
        awake = false;
        handle(norm, text);
    }

    private void handle(final String norm, final String raw) {
        LocalParser.Out local = LocalParser.parse(norm,
                LocalParser.appMapFrom(ParamDialog.launcherApps(this)), true);
        if (local.rule != null && !local.rule.actions.isEmpty()) {
            Firing.runVoice(this, local.rule, raw);
            speak(shortAck(local.rule));
            return;
        }
        Rule guess = LocalParser.bestLibraryMatch(raw);
        if (guess != null && !guess.actions.isEmpty()) {
            Firing.runVoice(this, guess, raw);
            speak(shortAck(guess));
            return;
        }
        // not a command: ask the chat function
        speak("");
        final Runnable slow = new Runnable() {
            @Override
            public void run() {
                speak("ثانية واحدة");
            }
        };
        handler.postDelayed(slow, 6000);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final Net.ChatResult r = Net.chatStream(raw, history, new Net.SentenceSink() {
                    @Override
                    public void onSentence(String sentence) {
                        speakAdd(sentence);
                    }
                });
                handler.post(new Runnable() {
                    @Override
                    public void run() {
                        handler.removeCallbacks(slow);
                        if (r.ok) {
                            history.add(new String[]{"user", raw});
                            history.add(new String[]{"model", r.reply});
                            while (history.size() > 4) history.remove(0);
                            LogStore.add(VoiceService.this, "محادثة صوتية", true,
                                    Firing.one("سمعت: «" + raw + "» · رد: " + r.reply));
                            speak(r.reply);
                        } else {
                            LogStore.add(VoiceService.this, "محادثة صوتية", false,
                                    Firing.one("سمعت: «" + raw + "» · " + r.error));
                            speak(r.offline ? "النت واقف يا محمود. الأوامر المحلية شغالة عادي." : "مش قادر أرد دلوقتي.");
                        }
                    }
                });
            }
        }).start();
    }

    /** Queues a sentence without cutting what is already being spoken. */
    private void speakAdd(String text) {
        try {
            if (tts != null && text != null && text.trim().length() > 0) {
                tts.speak(text, android.speech.tts.TextToSpeech.QUEUE_ADD, null,
                        "mjd-add-" + System.nanoTime());
            }
        } catch (Throwable ignored) {
        }
    }

    static String shortAck(Rule r) {
        for (Node a : r.actions) {
            if (a.type.equals("ringer")) {
                String m = a.get("mode");
                return "silent".equals(m) ? "الصوت بقى صامت" : "vibrate".equals(m) ? "الصوت بقى اهتزاز" : "رجّعت الصوت";
            }
            if (a.type.equals("wifi")) return "on".equals(a.get("state")) ? "الواي فاي اتشغل" : "الواي فاي اتقفل";
            if (a.type.equals("bt")) return "on".equals(a.get("state")) ? "البلوتوث اتشغل" : "البلوتوث اتقفل";
            if (a.type.equals("dnd")) return "on".equals(a.get("state")) ? "عدم الإزعاج اتشغل" : "عدم الإزعاج اتقفل";
            if (a.type.equals("brightness")) return "ظبطت السطوع";
            if (a.type.equals("volume")) return "ظبطت الصوت";
            if (a.type.equals("alarm")) return "ظبطت المنبه";
        }
        return "تم";
    }

    @Override
    public void onDestroy() {
        INSTANCE = null;
        stopped = true;
        running = false;
        stopListening();
        try {
            if (recognizer != null) recognizer.destroy();
        } catch (Throwable ignored) {
        }
        try {
            if (tts != null) {
                tts.stop();
                tts.shutdown();
            }
        } catch (Throwable ignored) {
        }
        try {
            if (screenRx != null) unregisterReceiver(screenRx);
        } catch (Throwable ignored) {
        }
        if (handler != null) handler.removeCallbacksAndMessages(null);
        super.onDestroy();
    }
}
