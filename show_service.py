s = open('src/com/almajd/auto/VoiceService.java').read().split('\n')
keys = ('SpeechRecognizer', 'void startListeningSoon', 'static boolean running', 'private void startListening',
        'public void onDestroy', 'static void start(', 'static void stop(', 'private void restart', 'listening =')
for i, l in enumerate(s, 1):
    if any(k in l for k in keys):
        print(i, l)
