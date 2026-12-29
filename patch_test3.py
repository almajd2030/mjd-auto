p = 'verify/src/com/almajd/auto/UiTest.java'
s = open(p).read()
s = s.replace('org.robolectric.shadows.ShadowActivity.StartActivityForResultIntent started =',
              'org.robolectric.shadows.ShadowActivity.IntentForResult started =')
open(p, 'w').write(s)
print('ok')
