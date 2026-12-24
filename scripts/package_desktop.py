"""Download official platform tools alongside the executable; create a portable zip."""
import argparse
from pathlib import Path
import shutil
import urllib.request
import zipfile

p = argparse.ArgumentParser()
p.add_argument('--platform', choices=['windows', 'linux'], required=True)
args = p.parse_args()
root = Path(__file__).resolve().parents[1]
portable = root / 'dist/PICO-Tuner'
url = 'https://dl.google.com/android/repository/platform-tools-latest-' + args.platform + '.zip'
archive = root / 'dist/platform-tools.zip'
urllib.request.urlretrieve(url, archive)
with zipfile.ZipFile(archive) as z:
    base = portable.resolve()
    for info in z.infolist():
        target = (portable / info.filename).resolve()
        if not target.is_relative_to(base):
            raise RuntimeError('Invalid archive path')
    z.extractall(portable)
if args.platform == 'linux':
    (portable / 'platform-tools/adb').chmod(0o755)
for name in ('README.md', 'README.en.md', 'VERSION'):
    shutil.copy2(root / name, portable / name)
shutil.copy2(root / 'docs/SAFETY.md', portable / 'SAFETY.md')
shutil.copy2(root / 'dist/PICO-Tuner.apk', portable / 'PICO-Tuner.apk')
output = root / ('dist/PICO-Tuner-' + ('Windows-x64' if args.platform == 'windows' else 'Linux-x64'))
shutil.make_archive(str(output), 'zip', root / 'dist', 'PICO-Tuner')
print(str(output) + '.zip')
