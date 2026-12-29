p = 'src/com/almajd/auto/VoiceActivity.java'
s = open(p).read()

old = s[s.index('    private void startListening() {'):]
old = old[:old.index('\n    }\n', old.index('recognizer.startListening(i);')) + len('\n    }\n')]

new = '''    private void startListening() {
        if (!hasMic()) {
            askMic();
            return;
        }
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            status.setText("الجهاز مفيهوش خدمة تعرّف صوتي — تقدر تكتب الأمر في الخانة العربية.");
            return;
        }
        heardView.setText("");
        result.removeAllViews();
        // only one recognizer may hold the mic: make the background service let go first
        boolean serviceHadMic = VoiceService.holdsMic();
        if (serviceHadMic) {
            VoiceService.releaseMic();
            micView.setText("المايك: وقفنا الاستماع الدائم مؤقتًا عشان تكلّمني");
        } else {
            micView.setText("المايك: حر");
        }
        if (serviceHadMic) {
            dots.postDelayed(new Runnable() {
                @Override
                public void run() {
                    beginManualListening();
                }
            }, 400);
        } else {
            beginManualListening();
        }
    }

    /** A brand new recognizer every time, so a stale one can never hold the mic. */
    private void beginManualListening() {
        try {
            if (recognizer != null) {
                try {
                    recognizer.destroy();
                } catch (Throwable ignored) {
                }
                recognizer = null;
            }
            recognizer = SpeechRecognizer.createSpeechRecognizer(this);
            recognizer.setRecognitionListener(listener);
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG");
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-EG");
            i.putExtra(RecognizerIntent.EXTRA_ONLY_RETURN_LANGUAGE_PREFERENCE, false);
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true);
            recognizer.startListening(i);
            listeningNow = true;
            dotPhase = 0;
            status.setText("بسمعك…  اتكلم");
            if (engineView != null) engineView.setText("المحرك: تعرّف جوجل · بدأ الاستماع");
            dots.removeCallbacks(dotTick);
            dots.postDelayed(dotTick, 450);
        } catch (Throwable t) {
            status.setText("مش قادر أفتح المايك — جرّب تاني.");
            logFail(lastHeard, "manual_start: " + t.getClass().getSimpleName());
            speak("مش قادر أفتح المايك");
        }
    }

    /** Give the mic back to the background service when the manual turn is over. */
    private void handMicBack() {
        if (Store.get(this).voiceOn()) {
            VoiceService.resumeMic();
            if (micView != null) micView.setText("المايك: رجّعناه للاستماع الدائم");
        } else if (micView != null) {
            micView.setText("المايك: حر");
        }
    }
'''
s = s.replace(old, new, 1)

# mic ownership line on screen
s = s.replace('''        engineView = Ui.muted(this, "المحرك: من النت · آخر حدث: لسه ما بدأتش");''',
              '''        micView = Ui.muted(this, VoiceService.holdsMic()
                ? "المايك: ماسكه الاستماع الدائم" : "المايك: حر");
        micView.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams mvlp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        mvlp.topMargin = Ui.dp(this, 6);
        card.addView(micView, mvlp);
        engineView = Ui.muted(this, "المحرك: تعرّف جوجل · آخر حدث: لسه ما بدأتش");''', 1)

s = s.replace('    private TextView engineView;', '    private TextView engineView;\n    private TextView micView;', 1)

# results / errors hand the mic back
s = s.replace('''            showRecognizerError(error, lastHeard);
            speak(errorText(error));''', '''            showRecognizerError(error, lastHeard);
            speak(errorText(error));
            handMicBack();''', 1)
s = s.replace('''            handle(chosen);
        }

        @Override
        public void onPartialResults''', '''            handle(chosen);
            handMicBack();
        }

        @Override
        public void onPartialResults''', 1)

open(p, 'w').write(s)
print('activity patched')
