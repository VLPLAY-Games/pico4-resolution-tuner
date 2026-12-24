# Build after the APK has been downloaded/built into dist/PICO-Tuner.apk.
from pathlib import Path
root = Path(SPECPATH)
a = Analysis([str(root / 'pico_tuner.py')], pathex=[str(root)],
             binaries=[], datas=[(str(root / 'assets'), 'assets'),
                                 (str(root / 'VERSION'), '.'),
                                 (str(root / 'dist/PICO-Tuner.apk'), '.')],
             hiddenimports=[], hookspath=[], hooksconfig={}, runtime_hooks=[],
             excludes=[], noarchive=False)
pyz = PYZ(a.pure)
exe = EXE(pyz, a.scripts, [], exclude_binaries=True, name='PICO-Tuner',
          debug=False, bootloader_ignore_signals=False, strip=False, upx=False,
          console=True, disable_windowed_traceback=False)
coll = COLLECT(exe, a.binaries, a.datas, strip=False, upx=False, name='PICO-Tuner')
