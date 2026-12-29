s = open('src/com/almajd/auto/VoiceService.java').read().split('\n')
for i, l in enumerate(s, 1):
    if 'private void restart' in l or 'startListeningSoon(int' in l or 'restartRunnable' in l:
        print(i, l)
print('---- 226..252 ----')
print('\n'.join('%d %s' % (i, l) for i, l in enumerate(s[225:252], 226)))
