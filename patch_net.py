p = 'src/com/almajd/auto/VoiceActivity.java'
s = open(p).read()

# 1) listen_now extra from the hands-free service
if 'listen_now' not in s:
    s = s.replace('''        setContentView(build());''', '''        setContentView(build());
        if (getIntent() != null && getIntent().getBooleanExtra("listen_now", false)) {
            dots.postDelayed(new Runnable() {
                @Override
                public void run() {
                    startListening();
                }
            }, 250);
        }''', 1)

# 2) network recognizer first, always. On-device only if the phone proves it supports Arabic.
old_mr = '''    /** On-device only when the phone truly has it; the cloud recognizer is the default. */
    private SpeechRecognizer makeRecognizer(boolean forceCloud) {
        onDeviceMode = false;
        if (!forceCloud && Build.VERSION.SDK_INT >= 31) {
            try {
                if (SpeechRecognizer.isOnDeviceRecognitionAvailable(this)) {
                    SpeechRecognizer onDevice = SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
                    if (onDevice != null) {
                        onDeviceMode = true;
                        return onDevice;
                    }
                }
            } catch (Throwable ignored) {
                onDeviceMode = false;
            }
        }
        return SpeechRecognizer.createSpeechRecognizer(this);
    }'''
new_mr = '''    /**
     * The Google network recognizer is the first and normal choice for ar-EG: it is the one that
     * works on every phone. On-device recognition is never picked automatically, because phones
     * without the Arabic offline pack answer with ERROR_LANGUAGE_NOT_SUPPORTED (12) instead of
     * listening at all.
     */
    private SpeechRecognizer makeRecognizer(boolean forceCloud) {
        onDeviceMode = false;
        return SpeechRecognizer.createSpeechRecognizer(this);
    }'''
assert old_mr in s, 'makeRecognizer block changed'
s = s.replace(old_mr, new_mr, 1)

# 3) 12/13/14 never reach the user: they mean "this engine cannot do Arabic", so move on quietly
old_err = '''            boolean engineProblem = error == SpeechRecognizer.ERROR_CLIENT
                    || error == SpeechRecognizer.ERROR_SERVER
                    || error == 12 || error == 13;   // language not supported / unavailable
            if (engineProblem && onDeviceMode) {'''
new_err = '''            boolean engineProblem = error == SpeechRecognizer.ERROR_CLIENT
                    || error == SpeechRecognizer.ERROR_SERVER
                    || error == 12 || error == 13 || error == 14;
            if (error == 12 || error == 13 || error == 14) {
                // language not supported / unavailable / cannot check: this engine cannot do
                // Arabic at all, so hand over to the system speech screen instead of a dead end
                if (engineView != null) {
                    engineView.setText("المحرك: التعرّف العربي مش متاح هنا — بفتح شاشة جوجل");
                }
                openSystemRecognizer();
                return;
            }
            if (engineProblem && onDeviceMode) {'''
assert old_err in s, 'error block changed'
s = s.replace(old_err, new_err, 1)

open(p, 'w').write(s)
print('ok')
