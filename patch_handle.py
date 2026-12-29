p = 'src/com/almajd/auto/VoiceActivity.java'
s = open(p).read()

handle = '''    private void handle(String text) {
        lastHeard = text == null ? "" : text.trim();
        heardView.setText(lastHeard.length() == 0 ? "" : "«" + lastHeard + "»");
        result.removeAllViews();
        if (lastHeard.length() == 0) {
            status.setText("مسمعتش حاجة — جرّب تاني");
            return;
        }
        parsed = LocalParser.parse(lastHeard,
                LocalParser.appMapFrom(ParamDialog.launcherApps(this)), true).rule;
        if (parsed == null || parsed.actions.isEmpty()) {
            Rule guess = LocalParser.bestLibraryMatch(lastHeard);
            if (guess != null && !guess.actions.isEmpty()) {
                parsed = guess;
                fromLibrary = true;
                showUnderstood();
                return;
            }
            fillRecent();
            askChat(lastHeard);
            return;
        }
        fromLibrary = false;
        showUnderstood();
    }

'''
anchor = '    private void logFail(String heard, String reason) {'
assert anchor in s
s = s.replace(anchor, handle + anchor, 1)

# the recognizer field is no longer used
s = s.replace('    private SpeechRecognizer recognizer;\n', '')
open(p, 'w').write(s)
print('restored handle')
