s = open('src/com/almajd/auto/VoiceService.java').read().split('\n')
for i, l in enumerate(s, 1):
    if 'onCreate' in l or 'running = true' in l or 'restartRunnable' in l or 'private void restart' in l:
        print(i, l)
