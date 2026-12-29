p = 'src/com/almajd/auto/VoiceService.java'
s = open(p).read()
if 'static void stop(Context c) {' in s:
    i = s.index('static void stop(Context c) {')
    j = s.index('\n    }\n', i)
    body = s[i:j]
    if 'releaseMic' not in body:
        s = s[:i] + body.replace('{', '{\n        releaseMic();', 1) + s[j:]
open(p, 'w').write(s)

p = 'src/com/almajd/auto/VoiceActivity.java'
s = open(p).read()
s = s.replace('''    private void refreshHandsFree() {
        if (hfState == null) return;''', '''    private void refreshHandsFree() {
        if (micView != null) {
            micView.setText(VoiceService.holdsMic()
                    ? "المايك: ماسكه الاستماع الدائم" : "المايك: حر");
        }
        if (hfState == null) return;''', 1)
open(p, 'w').write(s)
print('ok')
