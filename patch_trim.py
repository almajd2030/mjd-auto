p = 'src/com/almajd/auto/VoiceActivity.java'
lines = open(p).read().split('\n')


def find(pred, start=0):
    for i in range(start, len(lines)):
        if pred(lines[i]):
            return i
    return -1


def block_end(start):
    """Index of the closing '    }' line of a method starting at start."""
    for i in range(start + 1, len(lines)):
        if lines[i] == '    }':
            return i
    return -1


# 1) new startListening: launch Google's speech screen, nothing else
i = find(lambda l: l.startswith('    private void startListening() {'))
end = block_end(i)
new_start = '''    /** The one and only recognition path: Google's own speech screen. */
    private void startListening() {
        if (!hasMic()) {
            askMic();
            return;
        }
        heardView.setText("");
        result.removeAllViews();
        try {
            Intent i = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG");
            i.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ar-EG");
            i.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
            i.putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, false);
            i.putExtra(RecognizerIntent.EXTRA_PROMPT, "اتكلم");
            startActivityForResult(i, REQ_SYSTEM_SPEECH);
            status.setText("بفتح شاشة الكلام…");
            if (engineView != null) engineView.setText("المحرك: شاشة جوجل الصوتية");
        } catch (Throwable t) {
            status.setText("مفيش شاشة كلام على الموبايل ده  [no_speech_screen]");
            if (engineView != null) engineView.setText("المحرك: مش موجود — استخدم خانة الكتابة");
            logFail(lastHeard, "no_speech_screen: " + t.getClass().getSimpleName());
            noRecognizerCard();
        }
    }'''.split('\n')
lines[i:end + 1] = new_start

# 2) delete beginAttempt .. openSystemRecognizer (they sit right after startListening)
i = find(lambda l: l.startswith('    private void beginAttempt('))
end = block_end(i)
j = find(lambda l: l.startswith('    protected void onActivityResult('))
lines[i:j] = []

# 3) delete makeRecognizer
i = find(lambda l: l.startswith('    private SpeechRecognizer makeRecognizer('))
end = block_end(i)
# drop a preceding doc comment if present
while i > 0 and (lines[i - 1].strip().startswith('/**') or lines[i - 1].strip().startswith('*')
                 or lines[i - 1].strip().startswith('*/')):
    i -= 1
    if lines[i].strip().startswith('/**'):
        break
lines[i:end + 1] = []

# 4) delete the SpeechRecognizer listener block
i = find(lambda l: l.startswith('    private final RecognitionListener listener'))
end = block_end(i)
lines[i:end + 1] = []

open(p, 'w').write('\n'.join(lines))
print('trimmed')
