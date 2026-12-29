p = 'src/com/almajd/auto/VoiceActivity.java'
s = open(p).read()

old_start = open('/tmp/old_start.txt').read().rstrip('\n')
old_listener = open('/tmp/old_listener.txt').read().rstrip('\n')

# 1) put the exact 69a089e0 recognition path back
i = s.index('    /** The one and only recognition path: Google\'s own speech screen. */')
j = s.index('\n    }\n', s.index('noRecognizerCard();\n        }\n    }')) + len('\n    }\n')
s = s[:i] + old_start + '\n' + s[j:]

# 2) recognizer field back
s = s.replace('    private boolean fromLibrary = false;',
              '    private boolean fromLibrary = false;\n    private SpeechRecognizer recognizer;', 1)

# 3) the listener back, right before logFail
anchor = '    private void logFail(String heard, String reason) {'
s = s.replace(anchor, old_listener + '\n\n' + anchor, 1)

# 4) optional button that hands over to Google's own speech screen
helper = '''    /** Optional, user-pressed fallback: Google's own speech screen. */
    private void openSystemRecognizer() {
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
        } catch (Throwable t) {
            status.setText("مفيش شاشة كلام على الموبايل ده  [no_speech_screen]");
            logFail(lastHeard, "no_speech_screen");
            noRecognizerCard();
        }
    }

'''
s = s.replace(anchor, helper + anchor, 1)

open(p, 'w').write(s)
print('reverted recognition path')
