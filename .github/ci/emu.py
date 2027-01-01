"""Installs the built APK in an Android emulator and uses it like a person; a pretend Nokia talks to it over the emulator's own Bluetooth.

Expects: old/*.apk (the released version before, optional), apk/PultKoprik-Full.apk. Pictures and answers go to ciout/.
"""
import base64, glob, hashlib, http.client, json, os, re, subprocess, sys, threading, time, traceback, urllib.parse
import xml.etree.ElementTree as ET
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__))); sys.dont_write_bytecode = True

OUT = 'ciout'; os.makedirs(OUT, exist_ok=True)
PKG = 'uz.pult.koprik'; PHONE = '+998901234567'
passed, notes = [], []


def adb(*a, wait=180):
    return subprocess.run(['adb', *a], capture_output=True, text=True, timeout=wait, errors='replace').stdout


def sh(*a):
    return adb('shell', *a)


def nodes():
    for _ in range(8):
        sh('uiautomator', 'dump', '/sdcard/u.xml')
        raw = sh('cat', '/sdcard/u.xml')
        try:
            return list(ET.fromstring(raw[raw.index('<?xml'):].strip()).iter('node'))
        except Exception:
            time.sleep(1)
    return []


def center(n):
    a = [int(x) for x in re.findall(r'\d+', n.get('bounds'))]
    return (a[0] + a[2]) // 2, (a[1] + a[3]) // 2


def names(n):
    return [x for x in (n.get('text'), n.get('content-desc')) if x]


def texts():
    return [x for n in nodes() for x in names(n)]


def match(n, text, exact):
    return any((x == text) if exact else (text.lower() in x.lower()) for x in names(n))


def shot(name):
    with open('%s/%s.png' % (OUT, name), 'wb') as f:
        f.write(subprocess.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)


def fail(m):
    shot('fail'); raise SystemExit('FAIL %s\n%s' % (m, texts()))


def wait(text, t=30, exact=False):
    end = time.time() + t
    while time.time() < end:
        for n in nodes():
            if match(n, text, exact):
                return n
        time.sleep(0.5)
    fail('not found: ' + text)


def touch(x, y):
    sh('input', 'tap', str(x), str(y)); time.sleep(0.9)


W, H = [int(x) for x in re.search(r'(\d+)x(\d+)', sh('wm', 'size')).groups()]


def swipe(x1, y1, x2, y2, ms):
    sh('input', 'swipe', *[str(int(v)) for v in (x1 * W, y1 * H, x2 * W, y2 * H)], str(ms))


def tap(text, exact=True, scroll=5, last=False):
    for i in range(scroll + 1):
        found = [n for n in nodes() if match(n, text, exact)]
        if found:
            touch(*center(found[-1] if last else found[0])); return
        swipe(.5, .7, .5, .4, 300); time.sleep(0.7)
    fail('cannot tap: ' + text)


def back():
    sh('input', 'keyevent', 'KEYCODE_BACK'); time.sleep(0.9)


def hide():
    """Closes the keyboard if it is still open; otherwise Back would leave the page."""
    if 'mInputShown=true' in sh('dumpsys', 'input_method'):
        back()


def home():
    """To the home page of the app, wherever it is now."""
    for _ in range(6):
        t = texts()
        if 'Jurnal' in t and 'Buyruqlar' in t and 'Rejimlar' in t:
            return
        back()
        if PKG not in sh('dumpsys', 'activity', 'activities').split('ResumedActivity', 1)[-1][:200]:
            start()
    fail('home page')


def write(text):
    sh('input', 'text', text.replace(' ', '%s').replace("'", "\\'")); time.sleep(0.6)


def need(c, m):
    if not c:
        fail(m)
    passed.append(m); print('PASS', m, flush=True)


def soft(c, m, more=''):
    """Depends on the emulator or on a website: reported, but does not stop the test."""
    (passed if c else notes).append(m); print('PASS' if c else 'NOTE', m, '|' if more else '', str(more)[:300].replace('\n', ' / '), flush=True)


def until(fn, t=20):
    end = time.time() + t
    while time.time() < end:
        if fn():
            return True
        time.sleep(0.4)
    return False


def start():
    sh('am', 'start', '-W', '-n', PKG + '/.ui.MainActivity')


def act(a, v='', pin=None):
    """The door for Termux: the same actions that the Nokia asks for."""
    try:
        c = http.client.HTTPConnection('127.0.0.1', 8081, timeout=60)
        c.request('GET', '/act?' + urllib.parse.urlencode({'k': pin or PIN, 'a': a, 'v': v}))
        return c.getresponse().read().decode()
    except OSError as e:
        return 'DOWN %r' % e


def running():
    return 'BridgeService' in sh('dumpsys', 'activity', 'services', PKG)


def picture(body, name):
    at = body.find('IMG ')
    if at < 0:
        return 0
    data = base64.b64decode(body[at + 4:].split()[0])
    with open('%s/%s.jpg' % (OUT, name), 'wb') as f:
        f.write(data)
    return len(data)


def sms(n, cmd, arg='', pin=None):
    text = 'NP1 %d %s %s' % (n, cmd, hashlib.sha1(('%s|sms|%d|%s|%s' % (pin or PIN, n, cmd, arg)).encode()).hexdigest()[:12]) + (' ' + arg if arg else '')
    print('  sms:', adb('emu', 'sms', 'send', PHONE, *text.split(' ')).strip())


def over_the_air():
    """Real Bluetooth: the emulator's radio on one side, a pretend Nokia on the other."""
    from nokia_air import Nokia
    import logging
    logging.basicConfig(filename=OUT + '/bumble.txt', level=logging.DEBUG, format='%(asctime)s %(levelname)s %(name)s %(message)s')
    logging.getLogger('grpc').setLevel(logging.WARNING); logging.getLogger('asyncio').setLevel(logging.WARNING)
    sh('svc', 'bluetooth', 'enable'); time.sleep(3)
    nokia = Nokia()
    home(); tap('Nokia ulash', last=True); wait('Telefonlarni'); shot('10-ulash'); tap("Ko'rinsin"); time.sleep(2); shot('11-korinish-savoli'); tap('Allow', exact=False, scroll=0); time.sleep(1.5); shot('12-korinadi')
    found = nokia.find(); print('  found:', found); need(found, 'the phone is visible for the Nokia')
    address = next(iter(found))
    need(nokia.connect(address), 'the Nokia finds the service and connects')
    need(nokia.ask('/api/ping') == 'OK NokiaPult 3.0', 'the phone answers over Bluetooth')
    home(); wait('NOKIA ULANDI'); wait('Nokia C2-01'); shot('13-ulandi'); need(True, 'the screen shows the connected Nokia')
    rows = nokia.list(PIN).split('\n'); print('  rows:', len(rows)); need(len(rows) > 60 and any(r.startswith('hisob\t') for r in rows), 'the list of commands arrives')
    need(nokia.run('boshqa', 'batareya').startswith('ERR PIN'), 'another PIN is refused'); wait('PIN BOSHQA'); shot('14-pin'); need(True, 'the screen says that the PIN is different')
    need('= 230' in nokia.run(PIN, 'hisob', '200+15%'), 'a command runs over Bluetooth')
    for cmd, arg, want in [('info', '', 'Android'), ('batareya', '', 'Batareya'), ('ovoz_foiz', '40', 'Ovoz'), ('yozuv', 'Non olish', ''), ('yozuvlar', '', 'Non olish'), ('eslat', '30 Dam olish', ''), ('eslatmalar', '', 'Dam olish')]:
        a = nokia.run(PIN, cmd, arg); need(a.startswith('OK') and want in a, 'over the air: ' + cmd)
    for cmd, arg, want in [('ob_havo', 'Toshkent', 'Toshkent'), ('valyuta', '', 'USD'), ('ayirbosh', '100 usd', '100'), ('yangilik', '', ''), ('wiki', "Farg'ona", "Farg'ona"), ('brauzer', 'kun.uz', ''), ('brauzer', "Farg'ona tarixi", '')]:
        a = nokia.run(PIN, cmd, arg, 90); soft(a.startswith('OK') and want in a, 'internet over the air: %s %s' % (cmd, arg), a)
        with open('%s/javob-%s.txt' % (OUT, cmd + ('-' + arg if arg else '').replace(' ', '_').replace('/', '_')), 'w') as f:
            f.write(a)
    wait('NOKIA ULANDI'); need(True, 'after the right PIN the warning is gone'); a = nokia.run(PIN, 'ekran_rasm', '', 60); soft(picture(a, 'nokia-ekran-rasmi') > 2000, 'picture of the screen over the air', a[:80])
    nokia.close(); home(); wait('Nokia oxirgi'); shot('15-tayyor'); need(True, 'the screen shows when the Nokia was there')
    need(nokia.connect(address) and nokia.ask('/api/ping').startswith('OK'), 'the Nokia connects again'); nokia.close()
    sh('svc', 'bluetooth', 'disable'); wait("BLUETOOTH O'CHIQ", 30); shot('16-bluetooth-ochiq'); need(True, 'switched off Bluetooth is noticed')
    sh('svc', 'bluetooth', 'enable'); wait('TAYYOR', 40); time.sleep(3)
    need(until(lambda: again(nokia, address), 60), 'after Bluetooth is back the Nokia connects by itself'); nokia.close()


def again(nokia, address):
    try:
        nokia.connect(address); return nokia.ask('/api/ping').startswith('OK')
    except Exception as e:
        print('  again:', repr(e)[:150]); time.sleep(3); return False


api = int(sh('getprop', 'ro.build.version.sdk').strip()); print('Android API', api)
PIN = ''
try:
    sh('settings', 'put', 'global', 'hide_error_dialogs', '1'); sh('settings', 'put', 'secure', 'immersive_mode_confirmations', 'confirmed'); time.sleep(15)
    for n in nodes():
        if n.get('text') == 'Wait':
            touch(*center(n))
    old = glob.glob('old/*.apk'); new = 'apk/PultKoprik-Full.apk'
    if old:
        PIN = 'sinov77'; print(adb('install', old[0]))
        start(); wait('PultKoprik'); tap('PIN (pult.json dagi)'); write(PIN); back(); tap('Ruxsat etilgan raqamlar (SMS)'); write(PHONE); back(); tap('Saqlash'); time.sleep(1); shot('00-eski')
        need('Success' in adb('install', '-r', new), 'installs over version 2')
    else:
        need('Success' in adb('install', new), 'installs')
    start()
    if old:
        wait('Nima yangi'); shot('01-yangiliklar'); need(True, 'news are shown after the update'); tap('Tushunarli')
    wait("Ko'prikni yoqish"); time.sleep(1); shot('02-boshi')
    if old:
        need(any('RUXSAT KERAK' in x for x in texts()) or api < 31, 'the switched on bridge asks for its permission')
    tap("Ko'prikni yoqish"); time.sleep(1.5)
    if api >= 31:
        shot('03-ruxsat'); tap('Allow', exact=True, scroll=0)
    need(until(running, 15), 'the bridge is running'); time.sleep(3); shot('04-yoqilgan'); t = ' '.join(texts()); print('  screen:', t[:160])
    need("To'xtatish" in t, 'the keys follow the state')
    for p in ['POST_NOTIFICATIONS', 'CAMERA', 'ACCESS_COARSE_LOCATION', 'ACCESS_FINE_LOCATION', 'RECEIVE_SMS', 'SEND_SMS']:
        sh('pm', 'grant', PKG, 'android.permission.' + p)
    if not PIN:
        tap('Sozlamalar'); tap('PIN'); time.sleep(.5); shot('05-pin'); PIN = [x for x in texts() if re.fullmatch(r'\d{6}', x)][-1]; home()
    adb('forward', 'tcp:8081', 'tcp:8081')
    need(act('info').startswith('OK\n'), 'the PIN stayed the same' if old else 'the first PIN works'); print('  ', act('info').replace('\n', ' / '))
    need('PIN' in act('info', pin='boshqa'), 'another PIN is refused at the inner door')

    if os.environ.get('ONLY') == 'air':
        start(); home(); over_the_air(); raise SystemExit(0)

    # what the Nokia can do with the phone
    for a, v in [('battery', ''), ('volume_set', '40'), ('volume_up', ''), ('mute', ''), ('mute', ''), ('notify', 'Salom'), ('media_play_pause', ''), ('ring', ''), ('ring_stop', ''), ('apps', '')]:
        r = act(a, v); need(r.startswith('OK'), 'phone: ' + a)
    for a, v in [('vibrate', ''), ('torch_on', ''), ('torch_off', ''), ('say', 'salom'), ('music', 'info')]:
        r = act(a, v); soft(r.startswith('OK'), 'phone: ' + a, r)
    need('ERR' in act('screen'), 'screen commands need the permission')
    sh('settings', 'put', 'secure', 'enabled_accessibility_services', PKG + '/' + PKG + '.control.ControlService'); sh('settings', 'put', 'secure', 'accessibility_enabled', '1')
    need(until(lambda: act('screen').startswith('OK'), 20), 'screen control switches on')
    need(act('home').startswith('OK'), 'home key'); r = act('open_app', 'Settings'); print('  ', r[:200].replace('\n', ' / ')); need(r.startswith('OK') and ('Network' in r or until(lambda: 'Network' in act('screen'), 15)), 'an app is opened and its screen is read')
    for _ in range(4):
        if 'Battery' in r: break
        r = act('swipe', 'yuqori')
    r = act('tap', 'Battery'); need(r.startswith('OK'), 'a row is pressed by its name'); act('back')
    r = act('screen_image'); soft(picture(r, 'ekran-rasmi') > 2000, 'picture of the screen', r[:60]); r = act('live', 'start'); print('  live:', r[:160].replace('\n', ' / '))
    for a in ['recents', 'notifications', 'quick_settings', 'home']:
        need(act(a).startswith('OK'), 'key: ' + a)
    act('lock'); need(until(lambda: 'Asleep' in sh('dumpsys', 'power') or 'Dozing' in sh('dumpsys', 'power'), 10), 'the phone is locked'); act('wake'); need(until(lambda: 'mWakefulness=Awake' in sh('dumpsys', 'power'), 10), 'and woken'); sh('wm', 'dismiss-keyguard'); time.sleep(1)
    if api >= 29:
        sh('cmd', 'notification', 'allow_listener', PKG + '/' + PKG + '.notif.NotifService'); time.sleep(3)
        sh('cmd notification post -t Aziz sinov "Ertaga soat 9 da kelasizmi"'); need(until(lambda: 'Ertaga soat 9' in act('notif_list'), 15), 'a message that came to the phone is read')
    adb('emu', 'geo', 'fix', '71.7864', '40.3864'); r = act('location'); soft('40.38' in r, 'place of the phone', r)
    r = act('camera', 'orqa'); soft(picture(r, 'kamera') > 2000, 'picture of the camera', r[:80])

    if api >= 31:
        start()
        try:
            over_the_air()
        except (SystemExit, Exception) as e:
            shot('bluetooth-fail'); traceback.print_exc(); soft(False, 'Bluetooth over the air', repr(e)); sh('svc', 'bluetooth', 'enable')

    # commands by SMS
    start(); home(); tap('SMS')
    if not old:
        tap('Nokia raqami', exact=False); write(PHONE); tap("Qo'shish"); hide()
    need(any(PHONE[-7:] in x.replace(' ', '') for x in texts()) or until(lambda: any(PHONE[-7:] in x.replace(' ', '') for x in texts()), 5), 'the allowed number is there'); tap('SMS buyruqlarini qabul qilish'); time.sleep(1); shot('20-sms')
    sms(1, 'batareya'); need(until(lambda: any('#1' in x for x in texts()), 30), 'an SMS command arrives'); back()
    tap('Jurnal'); wait('SMS', 20); time.sleep(3); t = ' | '.join(texts()); shot('21-jurnal'); print('  log:', t[:400]); need('javob' in t.lower() and 'Batareya' in t, 'it runs and is answered by SMS')
    sms(1, 'batareya'); need(until(lambda: 'eski' in ' '.join(texts()).lower(), 30), 'the same SMS does not run twice'); home()

    # a reminder while the phone sleeps
    tap('Buyruqlar'); tap('Buyruq qidirish'); write('eslatma qoyish'); back(); tap("Eslatma qo'yish"); tap('Matn yoki son', exact=False); write('1 choy tayyor'); back(); tap('Bajarish'); wait('Bajarildi'); shot('22-sinov'); need(True, 'a command is tried in the app')
    sh('input', 'keyevent', 'KEYCODE_SLEEP'); need(until(lambda: 'choy tayyor' in sh('dumpsys', 'notification', '--noredact'), 110), 'the reminder comes while the phone sleeps'); sh('input', 'keyevent', 'KEYCODE_WAKEUP'); sh('wm', 'dismiss-keyguard'); time.sleep(1); start(); home()

    # update, tile, the phone kills the app
    tap('Sozlamalar'); tap('Yangilanishni tekshirish'); time.sleep(4); shot('23-sozlama'); t = ' '.join(texts()); soft('Eng yangi versiya turibdi' in t or 'Yangi versiya tayyor' in t, 'update check', t[:200]); home()
    if api >= 29:
        tile = PKG + '/.outside.BridgeTile'; sh('cmd', 'statusbar', 'add-tile', tile); time.sleep(2); sh('cmd', 'statusbar', 'click-tile', tile); off = until(lambda: not running(), 10); sh('cmd', 'statusbar', 'click-tile', tile); soft(off and until(running, 10), 'the quick settings tile switches the bridge'); start()
    if not running():
        tap("Ko'prikni yoqish"); need(until(running, 10), 'the bridge is on again')
    adb('root'); time.sleep(4); adb('forward', 'tcp:8081', 'tcp:8081'); pid = sh('pidof', PKG).strip(); sh('input', 'keyevent', 'KEYCODE_HOME'); sh('kill', '-9', pid)
    need(until(lambda: act('battery').startswith('OK'), 60) and sh('pidof', PKG).strip() != pid, 'the bridge comes back after the phone kills the app')

    # pictures
    sh('cmd', 'uimode', 'night', 'yes'); time.sleep(2); start(); time.sleep(2); shot('30-qorongi'); sh('settings', 'put', 'system', 'font_scale', '1.3'); time.sleep(3); start(); time.sleep(2); shot('31-katta'); sh('settings', 'put', 'system', 'font_scale', '1.0')
    sh('cmd', 'uimode', 'night', 'no'); sh('settings', 'put', 'system', 'accelerometer_rotation', '0'); sh('settings', 'put', 'system', 'user_rotation', '1'); time.sleep(3); start(); time.sleep(2); shot('32-yonbosh'); sh('settings', 'put', 'system', 'user_rotation', '0'); time.sleep(2)
    start(); home(); tap("To'xtatish"); need(until(lambda: not running(), 10), 'the bridge stops'); wait("O'CHIQ"); shot('33-ochiq')
    crash = adb('logcat', '-d', '-b', 'crash'); need(PKG not in crash, 'no crashes')
    print('ALL PASSED', len(passed), '| NOTES', notes)
finally:
    with open(OUT + '/log.txt', 'w') as f:
        f.write('\n'.join(passed) + '\n--- notes\n' + '\n'.join(notes) + '\n--- crash\n' + adb('logcat', '-d', '-b', 'crash')[-8000:])
        f.write('\n---\n' + '\n'.join(l for l in adb('logcat', '-d').splitlines() if re.search(r'pult|Pult|koprik|AndroidRuntime|bt_btif|RFCOMM|rfcomm', l))[-20000:])
