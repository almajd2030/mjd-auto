s = open('src/com/almajd/auto/VoiceActivity.java').read()
i = s.find('public void onError(int error)')
print(s[i - 150:i + 560])
