p = 'src/com/almajd/auto/VoiceActivity.java'
s = open(p).read()

# 1) heard text big and bold
s = s.replace('''        heardView = Ui.text(this, "", 15, Ui.TEXT, true);''',
              '''        heardView = Ui.text(this, "", 21, Ui.TEXT, true);''', 1)

# 2) optional Google-screen button next to the mic button
anchor = '''        card.addView(micBtn, Ui.full());'''
add = '''        card.addView(micBtn, Ui.full());
        card.addView(Ui.gap(this, 8));
        Btn3D googleScreen = Ui.btn(this, "استخدم شاشة جوجل", Btn3D.OUTLINE);
        googleScreen.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openSystemRecognizer();
            }
        });
        card.addView(googleScreen, Ui.full());'''
assert anchor in s
s = s.replace(anchor, add, 1)

# 3) the reverted listener must speak every outcome and keep the heard text
old_err = '''        @Override
        public void onError(int error) {
            status.setText(error == SpeechRecognizer.ERROR_NO_MATCH
                    || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT
                    ? "مسمعتش حاجة — دوس واتكلم تاني"
                    : "المايك مش متاح دلوقتي — جرّب تاني");
        }'''
new_err = '''        @Override
        public void onError(int error) {
            listeningNow = false;
            dots.removeCallbacks(dotTick);
            showRecognizerError(error, lastHeard);
            speak(errorText(error));
        }'''
assert old_err in s
s = s.replace(old_err, new_err, 1)

old_res = '''        @Override
        public void onResults(Bundle results) {
            ArrayList<String> texts = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            String best = texts != null && !texts.isEmpty() ? texts.get(0) : "";
            handle(best);
        }'''
new_res = '''        @Override
        public void onResults(Bundle results) {
            listeningNow = false;
            dots.removeCallbacks(dotTick);
            ArrayList<String> texts = results.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
            if (texts == null || texts.isEmpty()) {
                status.setText("مسمعتش حاجة  [no_match]");
                logFail("", "no_match: empty results");
                speak("مسمعتش حاجة");
                return;
            }
            String chosen = texts.get(0);
            for (String candidate : texts) {
                if (candidate == null || candidate.trim().length() == 0) continue;
                Rule probe = LocalParser.parse(candidate,
                        LocalParser.appMapFrom(ParamDialog.launcherApps(VoiceActivity.this)), true).rule;
                if (probe != null && !probe.actions.isEmpty()) {
                    chosen = candidate;
                    break;
                }
            }
            handle(chosen);
        }'''
assert old_res in s
s = s.replace(old_res, new_res, 1)

# 4) "not understood" and library-guess must be spoken too
s = s.replace('''    private void showNotUnderstood() {
        status.setText("مش فاهم");''', '''    private void showNotUnderstood() {
        status.setText("مش فاهم");
        speak("مش فاهم، جرّب تقولها بطريقة تانية");''', 1)

open(p, 'w').write(s)
print('ok')
