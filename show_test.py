ls = open('verify/src/com/almajd/auto/UiTest.java').read().split('\n')
print('\n'.join('%d %s' % (i + 1, l) for i, l in enumerate(ls[114:132], 114)))
