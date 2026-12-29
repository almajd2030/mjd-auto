p = 'src/com/almajd/auto/VoiceActivity.java'
s = open(p).read()
if 'void useGoogleScreen()' not in s:
    s = s.replace('''    /** Optional, user-pressed fallback: Google's own speech screen. */''',
                  '''    /** Used by the "استخدم شاشة جوجل" button (and by the test). */
    void useGoogleScreen() {
        openSystemRecognizer();
    }

    /** Optional, user-pressed fallback: Google's own speech screen. */''', 1)
open(p, 'w').write(s)

p = 'verify/src/com/almajd/auto/UiTest.java'
s = open(p).read()
old = '''        // what Google's speech screen returns
        android.content.Intent request = new android.content.Intent(
                android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        android.content.Intent data = new android.content.Intent();'''
new = '''        // press the Google-screen button, then hand back what that screen returns
        a.useGoogleScreen();
        org.robolectric.shadows.ShadowActivity.StartActivityForResultIntent started =
                org.robolectric.Shadows.shadowOf(a).getNextStartedActivityForResult();
        assertNotNull("the app did not open the system speech screen", started);
        android.content.Intent request = started.intent;
        android.content.Intent data = new android.content.Intent();'''
s = s.replace(old, new, 1)
open(p, 'w').write(s)
print('ok')
