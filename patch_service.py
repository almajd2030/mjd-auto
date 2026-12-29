p='src/com/almajd/auto/VoiceService.java'
s=open(p).read()
old = '''        public void onError(int error) {
            listening = false;
            if (speaking) return;
            int delay = (error == SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                    || error == SpeechRecognizer.ERROR_CLIENT) ? 900 : 300;
            startListeningSoon(delay);
        }'''
new = '''        public void onError(int error) {
            listening = false;
            if (speaking) return;
            LogStore.add(VoiceService.this, "\\uD83C\\uDFA4 استماع دائم", false,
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
        }'''
assert old in s, 'pattern missing'
s = s.replace(old, new, 1)
if 'private int failStreak' not in s:
    s = s.replace('    private void speak(String text) {',
                  '    private int failStreak = 0;\n\n    private void speak(String text) {', 1)
open(p, 'w').write(s)
print('ok')
