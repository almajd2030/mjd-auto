p = 'src/com/almajd/auto/VoiceActivity.java'
s = open(p).read()

lines = s.split('\n')


def idx(pred, start=0):
    for i in range(start, len(lines)):
        if pred(lines[i]):
            return i
    return -1


def block_end(start):
    for i in range(start + 1, len(lines)):
        if lines[i] == '    }':
            return i
    return -1


# the splice brought a second copy of askMic and onRequestPermissionsResult:
# keep the first of each and drop the later duplicates.
for marker in ('    private void askMic() {', '    public void onRequestPermissionsResult('):
    first = idx(lambda l, m=marker: l.startswith(m))
    second = idx(lambda l, m=marker: l.startswith(m), first + 1)
    if second != -1:
        end = block_end(second)
        del lines[second:end + 1]
        # drop a blank line left behind
        if second < len(lines) and lines[second].strip() == '':
            del lines[second]

open(p, 'w').write('\n'.join(lines))
print('deduped')
