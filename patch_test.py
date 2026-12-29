p = 'verify/src/com/almajd/auto/UiTest.java'
s = open(p).read()

if 'systemSpeechResultIsHandled' not in s:
    test = '''
    @Test
    public void systemSpeechResultIsHandled() throws Exception {
        ActivityController<VoiceActivity> c = Robolectric.buildActivity(VoiceActivity.class).setup();
        VoiceActivity a = c.get();

        // what Google's speech screen returns
        android.content.Intent request = new android.content.Intent(
                android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        android.content.Intent data = new android.content.Intent();
        java.util.ArrayList<String> results = new java.util.ArrayList<String>();
        results.add("اقفل الواي فاي");
        data.putStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS, results);

        org.robolectric.Shadows.shadowOf(a).receiveResult(request, Activity.RESULT_OK, data);
        org.robolectric.shadows.ShadowLooper.idleMainLooper();

        // the result reached the parser: the screen offers to run the understood command
        assertNotNull("speech result did not reach the parser",
                findText(a.getWindow().getDecorView(), "الأمر اللي فهمته"));
        assertNotNull("heard text not shown",
                findText(a.getWindow().getDecorView(), "«اقفل الواي فاي»"));
    }
'''
    marker = '''    @Test
    public void screensRender() throws Exception {'''
    s = s.replace(marker, test + '\n' + marker, 1)

open(p, 'w').write(s)
print('test added')
