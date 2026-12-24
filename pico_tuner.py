#!/usr/bin/env python3
"""PICO Tuner: local browser UI and CLI, Python standard library only."""
import argparse
import http.server
import json
import os
from pathlib import Path
import re
import secrets
import shlex
import shutil
import subprocess
import sys
import tempfile
import threading
import webbrowser
from render_measurement import parse_render_log

FROZEN = getattr(sys, 'frozen', False)
HERE = Path(sys.executable).resolve().parent if FROZEN else Path(__file__).resolve().parent
RESOURCES = Path(sys._MEIPASS) if FROZEN else HERE
PACKAGE = 'ru.local.picotuner'
REMOTE = '/sdcard/Android/data/ru.local.picotuner/files'
WIDTH = 'persist.pvr.config.eyebuffer_width'
HEIGHT = 'persist.pvr.config.eyebuffer_height'
OVR_WIDTH = 'debug.sys.ovrport.fixedtexturewidth'
OVR_HEIGHT = 'debug.sys.ovrport.fixedtextureheight'
KNOWN = {
 'com.beatgames.beatsaber': 'Beat Saber',
 'mr.com.MightyCoconut.WalkaboutMiniGolf': 'Walkabout Mini Golf',
 'com.NeatCorporation.BudgetCutsUltimatewwxJD': 'Budget Cuts Ultimate',
 'com.SteelWoolGames.fnafhwEfPwRP': 'FNaF: Help Wanted',
 'com.polyarc.MossGame': 'Moss', 'com.polyarc.Moss2R71oE': 'Moss: Book II',
 'com.owlchemylabs.jobsim': 'Job Simulator',
 'com.owlchemylabs.vacationsimulato': 'Vacation Simulator',
 'com.schellgames.ieytdquest': 'I Expect You To Die',
 'com.schellgames.ieytd2': 'I Expect You To Die 2',
 'com.schellgames.ieytd3': 'I Expect You To Die 3',
 'unity.SUPERHOT_Team.SUPERHOT_V': 'SUPERHOT VR',
 'quest.eleven.forfunlab': 'Eleven Table Tennis',
 'com.AgainstGravity.RecRoom': 'Rec Room', 'com.drbeef.quake4': 'Quake 4',
}

def validate_package(p):
    if not isinstance(p, str) or not re.fullmatch(r'[A-Za-z][A-Za-z0-9_]*(?:\.[A-Za-z0-9_]+)+', p):
        raise ValueError('Некорректный пакет приложения')
    return p

def validate_size(n):
    if type(n) is not int or (n != 0 and not 1024 <= n <= 3072):
        raise ValueError('Разрешение: целое число 1024–3072, либо 0 для исходного')
    return n

def original_value(s):
    if not isinstance(s, str) or not re.fullmatch(r'[0-9]{0,5}', s):
        raise ValueError('Повреждены исходные настройки; запись отменена')
    return s

class Device:
    def __init__(self, adb=None, serial=None):
        bundled = HERE / 'platform-tools' / ('adb.exe' if os.name == 'nt' else 'adb')
        self.adb = adb or (str(bundled) if bundled.exists() else shutil.which('adb'))
        if not self.adb:
            raise RuntimeError('ADB не найден. Укажите --adb или распакуйте Android Platform Tools рядом с программой.')
        self.serial = serial

    def run(self, args, timeout=30, select=True, binary=False):
        command = [self.adb]
        if select:
            self.choose()
            command += ['-s', self.serial]
        result = subprocess.run(command + list(args), stdout=subprocess.PIPE, stderr=subprocess.PIPE,
                                timeout=timeout, creationflags=0x08000000 if os.name == 'nt' else 0)
        if result.returncode:
            raise RuntimeError(result.stderr.decode('utf-8', 'replace').strip() or result.stdout.decode('utf-8', 'replace').strip())
        return result.stdout if binary else result.stdout.decode('utf-8', 'replace').replace('\r', '').strip()

    def choose(self):
        if self.serial:
            return
        entries = []
        result = self.run(['devices'], select=False)
        for line in result.splitlines():
            parts = line.split()
            if len(parts) == 2 and parts[1] == 'device':
                entries.append(parts[0])
        if len(entries) != 1:
            raise RuntimeError('Нужен один подключённый шлем. Проверьте USB и разрешение отладки. При нескольких устройствах запустите с --serial СЕРИЙНЫЙ_НОМЕР.')
        self.serial = entries[0]

    def shell(self, command, timeout=30):
        return self.run(['shell', command], timeout=timeout)

    def root(self):
        if self.shell('getprop ro.product.model') != 'A8110' or self.shell('getprop ro.build.display.id') != '5.9.9':
            raise RuntimeError('Эта сборка проверяется только для PICO 4 A8110 с прошивкой 5.9.9; запись заблокирована для другого устройства.')
        if self.shell('id -u') != '0':
            raise RuntimeError('ADB подключён без root. Нужен уже настроенный root-ADB; программа не получает root через эксплойты.')

    def current(self):
        keys = [WIDTH, HEIGHT, 'persist.pvr.config.refresh_rate', 'sys.pvr.display.type', OVR_WIDTH, OVR_HEIGHT]
        # Prefix each value so empty properties are retained even after stdout.strip().
        command = ' ; '.join("printf 'K" + str(i) + "=%s\\n' \"$(getprop " + key + ")\"" for i, key in enumerate(keys))
        values = dict(line.split('=', 1) for line in self.shell(command).splitlines() if '=' in line)
        return [values.get('K' + str(i), '') for i in range(len(keys))]

    def read_state(self):
        self.root()
        if self.shell('if [ -f ' + shlex.quote(REMOTE + '/state.json') + ' ]; then echo yes; fi') == 'yes':
            state = json.loads(self.shell('cat ' + shlex.quote(REMOTE + '/state.json')))
            original_value(state['original']['width']); original_value(state['original']['height'])
            for p, n in state['profiles'].items():
                validate_package(p); validate_size(n)
            if 'ovr_width' not in state['original'] or 'ovr_height' not in state['original']:
                current = self.current()
                state['original'].setdefault('ovr_width', original_value(current[4]))
                state['original'].setdefault('ovr_height', original_value(current[5]))
                self.write_state(state)
            original_value(state['original']['ovr_width']); original_value(state['original']['ovr_height'])
            self.backup_original(state)
            return state
        current = self.current()
        state = {'original': {'width': original_value(current[0]), 'height': original_value(current[1]),
                              'ovr_width': original_value(current[4]), 'ovr_height': original_value(current[5])},
                 'profiles': json.loads((RESOURCES / 'assets/defaults.json').read_text('utf-8'))}
        self.write_state(state)
        return state

    def write_state(self, state):
        self.root()
        self.shell('mkdir -p ' + shlex.quote(REMOTE))
        with tempfile.TemporaryDirectory(prefix='pico-tuner-') as td:
            path = Path(td) / 'state.json'
            path.write_text(json.dumps(state, ensure_ascii=False, indent=2), encoding='utf-8')
            self.run(['push', str(path), REMOTE + '/state.pc-new.json'])
            self.shell('mv ' + shlex.quote(REMOTE + '/state.pc-new.json') + ' ' + shlex.quote(REMOTE + '/state.json'))
        self.backup_original(state)

    def backup_original(self, state):
        backups = HERE / 'backups'
        backups.mkdir(exist_ok=True)
        snapshot = backups / ('original-' + re.sub(r'[^A-Za-z0-9._-]', '_', self.serial) + '.json')
        if not snapshot.exists():
            with snapshot.open('x', encoding='utf-8') as f:
                json.dump(state['original'], f, ensure_ascii=False, indent=2)

    def apps(self):
        labels = {}
        try:
            labels = {a['package']: a['name'] for a in json.loads(self.shell('cat ' + shlex.quote(REMOTE + '/catalog.json')))}
        except (RuntimeError, ValueError, KeyError):
            pass
        installed = set(re.findall(r'^package:(.+)$', self.shell('pm list packages'), re.M))
        user = set(re.findall(r'^package:(.+)$', self.shell('pm list packages -3'), re.M))
        resolved = self.shell('cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER')
        launchable = {line.strip().split('/')[0] for line in resolved.splitlines() if re.fullmatch(r'[A-Za-z0-9_.]+/[A-Za-z0-9_.$]+', line.strip())}
        return sorted([{'package': p, 'name': labels.get(p, KNOWN.get(p, p)), 'system': p not in user}
                       for p in installed & launchable if p != PACKAGE], key=lambda a: a['name'].lower())

    def apply(self, state, resolution):
        validate_size(resolution); self.root()
        previous = self.current()
        original = state['original']
        target = [str(resolution)] * 4 if resolution else [original_value(original.get(k, '')) for k in ('width', 'height', 'ovr_width', 'ovr_height')]
        before = [previous[i] for i in (0, 1, 4, 5)]
        try:
            self.write_values(*target)
            after = self.current()
            if [after[i] for i in (0, 1, 4, 5)] != target:
                raise RuntimeError('Система не сохранила разрешение PICO/OVR')
        except Exception as failure:
            try:
                self.write_values(*before)
                after = self.current()
                if [after[i] for i in (0, 1, 4, 5)] != before:
                    raise RuntimeError('Значения после отката не совпали')
            except Exception as rollback:
                raise RuntimeError(f'{failure}; откат не удался: {rollback}') from failure
            raise

    def write_values(self, w, h, ovr_w, ovr_h):
        properties = [(WIDTH, w), (HEIGHT, h), (OVR_WIDTH, ovr_w), (OVR_HEIGHT, ovr_h)]
        self.shell(' && '.join('setprop ' + key + ' ' + shlex.quote(original_value(value)) for key, value in properties))

    def measure(self, package):
        validate_package(package)
        pids = self.shell('pidof ' + shlex.quote(package) + ' || true').split()
        if not pids or not pids[0].isdigit():
            return {'available': False, 'reason': 'Приложение сейчас не запущено'}
        log = self.shell('logcat -d -v threadtime --pid=' + pids[0] + ' -t 12000')
        result = parse_render_log(log)
        result.update(package=package, pid=int(pids[0]))
        if not result['available']:
            result['reason'] = 'В доступных логах нет размера Eye Buffer. Дождитесь загрузки игры и повторите проверку.'
        return result

    def launch(self, p, n):
        validate_package(p); validate_size(n); self.root()
        component = self.shell('cmd package resolve-activity --brief ' + shlex.quote(p)).splitlines()[-1]
        if not re.fullmatch(re.escape(p) + r'/[A-Za-z0-9_.$]+', component):
            raise RuntimeError('Не удалось определить точку запуска игры')
        state = self.read_state()
        previous = self.current()
        self.shell('am force-stop ' + shlex.quote(p))
        self.apply(state, n)
        try:
            output = self.shell('am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n ' + shlex.quote(component), timeout=50)
            if 'Status: ok' not in output or 'Error:' in output:
                raise RuntimeError(output)
        except Exception:
            self.write_values(previous[0], previous[1], previous[4], previous[5])
            raise
        state['profiles'][p] = n
        self.write_state(state)

    def dispatch(self, req):
        action = req['action']
        if action == 'status':
            state = self.read_state()
            return {'state': state, 'apps': self.apps(), 'device': 'PICO 4 · ' + self.shell('getprop ro.build.display.id'),
                    'current': self.current(), 'connected': True}
        if action == 'measure':
            return {'measurement': self.measure(req['package'])}
        if action == 'save':
            p, n = validate_package(req['package']), validate_size(req['resolution'])
            state = self.read_state(); state['profiles'][p] = n; self.write_state(state)
        elif action == 'restore':
            self.apply(self.read_state(), 0)
        elif action == 'launch':
            self.launch(req['package'], req['resolution'])
        elif action == 'install':
            apk = HERE / 'PICO-Tuner.apk'
            if not apk.exists():
                apk = RESOURCES / 'PICO-Tuner.apk' if FROZEN else HERE / 'dist/PICO-Tuner.apk'
            self.run(['install', '--no-incremental', '-r', str(apk)], timeout=90)
        elif action == 'activate':
            self.root()
            self.run(['tcpip', '5555'])
            self.run(['wait-for-device'])
        else:
            raise ValueError('Неизвестная команда')
        return {}

class Server(http.server.HTTPServer):
    allow_reuse_address = False
    def __init__(self, address, device):
        self.device, self.token = device, secrets.token_urlsafe(32)
        super().__init__(address, Handler)

class Handler(http.server.BaseHTTPRequestHandler):
    def log_message(self, *_):
        pass
    def send(self, status, payload, content_type):
        self.send_response(status)
        self.send_header('Content-Type', content_type)
        self.send_header('Content-Length', str(len(payload)))
        self.send_header('Cache-Control', 'no-store')
        self.send_header('X-Content-Type-Options', 'nosniff')
        self.send_header('Content-Security-Policy', "default-src 'none'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; frame-ancestors 'none'; base-uri 'none'")
        self.end_headers(); self.wfile.write(payload)
    def valid_host(self):
        return self.headers.get('Host') == '127.0.0.1:' + str(self.server.server_port)
    def do_GET(self):
        if self.path != '/' or not self.valid_host():
            self.send(404, b'Not found', 'text/plain'); return
        html = (RESOURCES / 'assets/index.html').read_text('utf-8').replace('__TOKEN__', self.server.token)
        self.send(200, html.encode('utf-8'), 'text/html; charset=utf-8')
    def do_POST(self):
        if (self.path != '/api' or not self.valid_host() or not secrets.compare_digest(self.headers.get('X-Pico-Token', ''), self.server.token)
            or self.headers.get('Content-Type') != 'application/json'):
            self.send(403, b'Forbidden', 'text/plain'); return
        try:
            length = int(self.headers.get('Content-Length', '0'))
            if not 0 < length <= 16384:
                raise ValueError('Некорректный запрос')
            req = json.loads(self.rfile.read(length))
            result = dict(self.server.device.dispatch(req), ok=True)
        except Exception as e:
            result = {'ok': False, 'error': str(e)}
        self.send(200, json.dumps(result, ensure_ascii=False).encode('utf-8'), 'application/json; charset=utf-8')

def main():
    ap = argparse.ArgumentParser(description=__doc__)
    ap.add_argument('--version', action='version', version=(RESOURCES / 'VERSION').read_text('utf-8').strip())
    ap.add_argument('--adb'); ap.add_argument('--serial'); ap.add_argument('--no-browser', action='store_true')
    sub = ap.add_subparsers(dest='command')
    sub.add_parser('status'); sub.add_parser('restore'); sub.add_parser('install'); sub.add_parser('activate')
    measure_parser = sub.add_parser('measure'); measure_parser.add_argument('package')
    for command in ('save', 'launch'):
        p = sub.add_parser(command); p.add_argument('package'); p.add_argument('resolution', type=int)
    args = ap.parse_args()
    device = Device(args.adb, args.serial)
    if args.command:
        req = {'action': args.command}
        if args.command in ('save', 'launch'):
            req.update(package=args.package, resolution=args.resolution)
        if args.command == 'measure':
            req['package'] = args.package
        print(json.dumps(device.dispatch(req), ensure_ascii=False, indent=2)); return
    server = Server(('127.0.0.1', 0), device)
    url = 'http://127.0.0.1:' + str(server.server_port) + '/'
    print('PICO Tuner: ' + url + '\nДля остановки закройте это окно или нажмите Ctrl+C.', flush=True)
    if not args.no_browser:
        threading.Timer(0.4, lambda: webbrowser.open(url)).start()
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        pass
    finally:
        server.server_close()

if __name__ == '__main__':
    try:
        main()
    except Exception as e:
        print('Ошибка: ' + str(e), file=sys.stderr)
        sys.exit(1)
