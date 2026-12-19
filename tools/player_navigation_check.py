"""Run the native player regression only on Navify's owned rendering emulator."""
import argparse
from datetime import datetime
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[1]


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--skip-build', action='store_true')
    parser.add_argument('--class-name', default='dev.sisyphus.navify.PlayerNavigationTest')
    parser.add_argument('--all', action='store_true', help='Run the complete native suite on the owned emulator')
    parser.add_argument('--screenshots', action='store_true', help='Capture the native lyrics fixture (requires LyricsUiTest)')
    args = parser.parse_args()
    config = json.loads((ROOT / 'toolchain.local.json').read_text())
    metadata = json.loads((ROOT / 'visual-emulator.local.json').read_text())
    serial = metadata.get('serial', 'emulator-5582')
    assert serial == 'emulator-5582' and metadata['avd'] == 'Navify_Visual_API36'
    adb = str(Path(config['sdk']) / 'platform-tools/adb.exe')

    transport = serial

    def command(*values, timeout=60):
        return subprocess.run([adb, '-s', transport, *values], capture_output=True,
                              text=True, encoding='utf-8', errors='replace', timeout=timeout)

    avd = command('emu', 'avd', 'name')
    assert avd.returncode == 0 and avd.stdout.splitlines()[0] == 'Navify_Visual_API36'
    # Keep the owned device addressable during its airplane-mode playback tests.
    transport = '127.0.0.1:5583'
    subprocess.run([adb, 'connect', transport], check=True, capture_output=True, timeout=20)
    assert command('shell', 'getprop', 'ro.boot.qemu.avd_name').stdout.strip() == 'Navify_Visual_API36'
    if not args.skip_build:
        subprocess.run([sys.executable, str(ROOT / 'tools/gradle.py'), 'testDebugUnitTest', 'assembleDebug',
                        'assembleDebugAndroidTest'], cwd=ROOT, check=True)
    apks = [ROOT / 'app/build/outputs/apk/debug/app-debug.apk',
            ROOT / 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk']
    for apk in apks:
        installed = command('install', '-r', str(apk), timeout=120)
        assert installed.returncode == 0 and 'Success' in installed.stdout, installed.stderr
    filters = [] if args.all else ['-e', 'class', args.class_name]
    if args.screenshots:
        filters += ['-e', 'requireScreenshots', 'true']
    result = command('shell', 'am', 'instrument', '-w', '-r', *filters,
                     'dev.sisyphus.navify.test/androidx.test.runner.AndroidJUnitRunner', timeout=600)
    stamp = datetime.now().strftime('%Y%m%d-%H%M%S')
    directory = ROOT / 'test-evidence' / 'player-navigation'
    directory.mkdir(parents=True, exist_ok=True)
    output = result.stdout + result.stderr
    log = directory / f'{stamp}.txt'
    log.write_text(output, encoding='utf-8')
    passed = result.returncode == 0 and 'OK (' in output and 'FAILURES!!!' not in output
    count = re.search(r'OK \((\d+) tests?\)', output)
    if args.all:
        passed = passed and count is not None and int(count.group(1)) == 62
    report = {'passed': passed, 'class': 'all' if args.all else args.class_name, 'device': 'Navify_Visual_API36',
              'physical_phone_tested': False, 'log': str(log),
              'tests': int(count.group(1)) if count else None,
              'app_sha256': hashlib.sha256(apks[0].read_bytes()).hexdigest(),
              'test_apk_sha256': hashlib.sha256(apks[1].read_bytes()).hexdigest()}
    if passed and args.screenshots:
        capture = ROOT / 'design' / 'lyrics' / f'lyrics-native-{stamp}.png'
        pulled = command('pull', '/sdcard/Android/data/dev.sisyphus.navify/files/lyrics-native.png', str(capture))
        assert pulled.returncode == 0, pulled.stderr
        report['native_lyrics_capture'] = str(capture)
        compact = ROOT / 'design' / 'lyrics' / f'compact-lyrics-native-{stamp}.png'
        pulled = command('pull', '/sdcard/Android/data/dev.sisyphus.navify/files/compact-lyrics-native.png', str(compact))
        assert pulled.returncode == 0, pulled.stderr
        report['native_compact_lyrics_capture'] = str(compact)
        long_audio = ROOT / 'docs' / 'images' / '0.6.1' / f'long-audio-native-{stamp}.png'
        long_audio.parent.mkdir(parents=True, exist_ok=True)
        pulled = command('pull', '/sdcard/Android/data/dev.sisyphus.navify/files/long-audio-native.png', str(long_audio))
        assert pulled.returncode == 0, pulled.stderr
        report['native_long_audio_capture'] = str(long_audio)
        for name, key in [('app-icon-native', 'native_app_icon_capture'), ('login-native', 'native_login_capture')]:
            capture = ROOT / 'docs' / 'images' / '0.6.1' / f'{name}-{stamp}.png'
            pulled = command('pull', f'/sdcard/Android/data/dev.sisyphus.navify/files/{name}.png', str(capture))
            assert pulled.returncode == 0, pulled.stderr
            report[key] = str(capture)
    (directory / f'{stamp}.json').write_text(json.dumps(report, indent=2), encoding='utf-8')
    print(output.encode('ascii', 'backslashreplace').decode(), flush=True)
    print('PLAYER_REGRESSION_RESULT', json.dumps(report), flush=True)
    return 0 if passed else 1


if __name__ == '__main__':
    raise SystemExit(main())
