p = 'src/com/almajd/auto/VoiceActivity.java'
lines = open(p).read().split('\n')
assert lines[784].strip() == '@Override', lines[784]
del lines[784:786]
open(p, 'w').write('\n'.join(lines))
print('onRequestPermissionsResult', sum(1 for l in lines if 'onRequestPermissionsResult(' in l))
print('askMic', sum(1 for l in lines if 'private void askMic(' in l))
