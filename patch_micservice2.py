p = 'src/com/almajd/auto/VoiceService.java'
s = open(p).read()

# keep a handle to the live service, and a cancellable restart runnable
s = s.replace('''    public void onCreate() {
        super.onCreate();''', '''    public void onCreate() {
        super.onCreate();
        INSTANCE = this;''', 1)

if 'private final Runnable restartRunnable' not in s:
    # whatever the restart method is called, wrap it in a field we can cancel
    import re
    m = re.search(r'\n    private void restart\(\) \{', s)
    if m:
        s = s[:m.start()] + '''
    private final Runnable restartRunnable = new Runnable() {
        @Override
        public void run() {
            restart();
        }
    };
''' + s[m.start():]

open(p, 'w').write(s)
print('ok', 'INSTANCE = this' in s, 'restartRunnable' in s)
