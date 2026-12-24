"""Generate checksums for the complete set of required release packages."""
import hashlib
from pathlib import Path
import sys

folder = Path(sys.argv[1] if len(sys.argv) > 1 else 'release-assets')
names = ['PICO-Tuner.apk', 'PICO-Tuner-Windows-x64.zip', 'PICO-Tuner-Linux-x64.zip']
lines = []
for name in sorted(names):
    path = folder / name
    if not path.is_file() or path.stat().st_size == 0:
        raise RuntimeError('Missing or empty release package: ' + name)
    checksum = hashlib.sha256()
    with path.open('rb') as stream:
        for block in iter(lambda: stream.read(1024 * 1024), b''):
            checksum.update(block)
    lines.append(checksum.hexdigest() + '  ' + name + '\n')
(folder / 'SHA256SUMS.txt').write_text(''.join(lines), encoding='utf-8')
print('Checksums written for all three release packages')
