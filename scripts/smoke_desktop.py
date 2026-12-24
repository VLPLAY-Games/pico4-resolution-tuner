"""Smoke-check the packaged CLI and bundled ADB without accessing a device."""
from pathlib import Path
import os
import subprocess

root = Path(__file__).resolve().parents[1]
folder = root / 'dist/PICO-Tuner'
suffix = '.exe' if os.name == 'nt' else ''
version = (root / 'VERSION').read_text('utf-8').strip()
result = subprocess.run([str(folder / ('PICO-Tuner' + suffix)), '--version'],
                        check=True, capture_output=True, text=True, timeout=30)
if result.stdout.strip() != version:
    raise RuntimeError('Packaged application version mismatch: ' + result.stdout)
subprocess.run([str(folder / ('PICO-Tuner' + suffix)), '--help'],
               check=True, capture_output=True, timeout=30)
subprocess.run([str(folder / 'platform-tools' / ('adb' + suffix)), 'version'],
               check=True, capture_output=True, timeout=30)
for name in ('README.md', 'README.en.md', 'PICO-Tuner.apk', 'VERSION'):
    if not (folder / name).is_file():
        raise RuntimeError('Missing packaged file: ' + name)
print('Packaged application and ADB smoke checks passed: ' + version)
