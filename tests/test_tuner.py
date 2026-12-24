import http.client
import json
import sys
import threading
import unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from pico_tuner import Device, Server, validate_package, validate_size

class FakeDevice(Device):
    def __init__(self):
        self.values = ['1920', '1920', '90', '90.000000', '', '']
        self.calls = []
        self.fail_once = False
    def root(self): pass
    def current(self): return self.values[:]
    def write_values(self, w, h, ow, oh):
        self.calls.append((w, h, ow, oh))
        if self.fail_once:
            self.values[0] = w
            self.fail_once = False
            raise RuntimeError('second property failed')
        self.values[:2] = [w, h]
        self.values[4:] = [ow, oh]
    def dispatch(self, req):
        self.calls.append(req)
        return {'connected': True}

class Tests(unittest.TestCase):
    def test_validation_rejects_shell_injection_and_oversized_resolution(self):
        for p in ['com.test;reboot', 'com.a\nreboot', "com.a'", '', 'com.a/Activity']:
            with self.assertRaises(ValueError): validate_package(p)
        for n in [-1, 100, 4096, 1650.5, '1920', True]:
            with self.assertRaises(ValueError): validate_size(n)
        self.assertEqual(validate_size(1650), 1650)

    def test_partial_write_rolls_back_both_values(self):
        d = FakeDevice(); d.fail_once = True
        with self.assertRaisesRegex(RuntimeError, 'second property failed'):
            d.apply({'original': {'width': '1504', 'height': '1504'}}, 1680)
        self.assertEqual(d.values[:2], ['1920', '1920'])
        self.assertEqual(d.calls, [('1680', '1680', '1680', '1680'), ('1920', '1920', '', '')])

    def test_restore_preserves_unset_and_nonsquare_originals(self):
        for w, h in [('', ''), ('1800', '1920')]:
            d = FakeDevice()
            d.apply({'original': {'width': w, 'height': h}}, 0)
            self.assertEqual(d.values[:2], [w, h])

    def test_restore_clears_temporary_ovr_overrides(self):
        d = FakeDevice(); d.values[4:] = ['1920', '1920']
        d.apply({'original': {'width': '1920', 'height': '1920', 'ovr_width': '', 'ovr_height': ''}}, 0)
        self.assertEqual(d.values[4:], ['', ''])

    def test_desktop_api_requires_secret_and_valid_host(self):
        device = FakeDevice(); server = Server(('127.0.0.1', 0), device)
        thread = threading.Thread(target=server.serve_forever, daemon=True); thread.start()
        try:
            c = http.client.HTTPConnection('127.0.0.1', server.server_port)
            c.request('POST', '/api', json.dumps({'action':'restore'}), {'Content-Type':'application/json'})
            self.assertEqual(c.getresponse().status, 403); c.close()
            self.assertEqual(device.calls, [])
            c = http.client.HTTPConnection('127.0.0.1', server.server_port)
            c.request('POST', '/api', json.dumps({'action':'status'}), {'Content-Type':'application/json','X-Pico-Token':server.token})
            r = c.getresponse(); self.assertEqual(r.status, 200); self.assertTrue(json.loads(r.read())['ok']); c.close()
            c = http.client.HTTPConnection('127.0.0.1', server.server_port)
            c.request('GET', '/', headers={'Host': 'attacker.invalid'})
            self.assertEqual(c.getresponse().status, 404); c.close()
        finally:
            server.shutdown(); server.server_close(); thread.join()

if __name__ == '__main__': unittest.main()
