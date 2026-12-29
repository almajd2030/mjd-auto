p = 'src/com/almajd/auto/VoiceService.java'
s = open(p).read()

# 1) the service can hand the microphone over and take it back
helper = '''
    /** True while the background service is holding the microphone. */
    static boolean holdsMic() {
        return running && INSTANCE != null && INSTANCE.recognizer != null;
    }

    /** Hand the mic to the voice screen: stop listening and free the recognizer. */
    static void releaseMic() {
        if (INSTANCE == null) return;
        INSTANCE.paused = true;
        INSTANCE.listening = false;
        INSTANCE.handler.removeCallbacks(INSTANCE.restartRunnable);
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

'''
anchor = '    public static void start(Context c) {'
s = s.replace(anchor, helper + anchor, 1)

# 2) fields for the pause flag and the instance handle
s = s.replace('    private SpeechRecognizer recognizer;',
              '    private SpeechRecognizer recognizer;\n    private static VoiceService INSTANCE;\n    private boolean paused = false;', 1)

# 3) never listen while paused
s = s.replace('    private void startListening() {',
              '''    private void startListening() {
        if (paused) return;''', 1)

# 4) keep the instance and clear it on destroy
s = s.replace('''    public void onDestroy() {''', '''    public void onDestroy() {
        INSTANCE = null;''', 1)

open(p, 'w').write(s)
print('service patched')
