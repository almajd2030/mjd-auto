p = 'src/com/almajd/auto/VoiceService.java'
s = open(p).read()

s = s.replace('''        INSTANCE.paused = true;
        INSTANCE.listening = false;
        INSTANCE.handler.removeCallbacks(INSTANCE.restartRunnable);
        try {''', '''        INSTANCE.paused = true;
        INSTANCE.listening = false;
        try {
            INSTANCE.stopListening();
        } catch (Throwable ignored) {
        }
        try {''', 1)

# drop the unused runnable if it got inserted
i = s.find('    private final Runnable restartRunnable = new Runnable() {')
if i != -1:
    j = s.index('\n    }\n', s.index('restart();', i)) + len('\n    }\n')
    s = s[:i] + s[j:]

open(p, 'w').write(s)
print('ok')
