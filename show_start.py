s = open('src/com/almajd/auto/VoiceActivity.java').read()
i = s.index('    private void startListening() {')
j = s.index('\n    }\n', s.index('recognizer.startListening(i);', i)) + len('\n    }\n')
print(s[i:j])
