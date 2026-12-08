"""Fast native appearance regression loop, restricted to Navify-owned emulators."""
import argparse
import datetime
import json
from pathlib import Path
import subprocess
import sys
import hashlib
import re

parser = argparse.ArgumentParser()
parser.add_argument('--serial', default='emulator-5580', choices=['emulator-5580', 'emulator-5582'])
args = parser.parse_args()
project = Path(__file__).resolve().parents[1]
evidence = project / 'test-evidence'
evidence.mkdir(exist_ok=True)
report_path = evidence / 'appearance-result.json'
if args.serial == 'emulator-5582':
    # A failed probe/build/capture must not leave an older reviewed pass current.
    report_path.write_text(json.dumps({'passed': False, 'status': 'running',
        'visual_reviewed': False, 'physical_phone_tested': False,
        'time': datetime.datetime.now().isoformat()}, indent=2), encoding='utf-8')
config = json.loads((project / 'toolchain.local.json').read_text())
adb = str(Path(config['sdk']) / 'platform-tools/adb.exe')
expected = {'emulator-5580': 'Navify_Test_API36', 'emulator-5582': 'Navify_Visual_API36'}[args.serial]
name = subprocess.check_output([adb, '-s', args.serial, 'emu', 'avd', 'name'], text=True, timeout=15)
if name.splitlines()[0] != expected:
    raise RuntimeError('Refusing to alter an unowned device')
subprocess.run([sys.executable, str(project / 'tools/gradle.py'), 'assembleDebug', 'assembleDebugAndroidTest'],
               cwd=project, check=True)
for relative in ['app/build/outputs/apk/debug/app-debug.apk',
                 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk']:
    subprocess.run([adb, '-s', args.serial, 'install', '-r', str(project / relative)], check=True, timeout=90)
try:
    result = subprocess.run([adb, '-s', args.serial, 'shell', 'am', 'instrument', '-w', '-r', '-e', 'class',
        'dev.sisyphus.navify.NowPlayingAppearanceTest', '-e', 'requireScreenshots', str(args.serial == 'emulator-5582').lower(),
        'dev.sisyphus.navify.test/androidx.test.runner.AndroidJUnitRunner'],
        text=True, capture_output=True, timeout=120)
except subprocess.TimeoutExpired as error:
    text = lambda value: value.decode('utf-8', errors='replace') if isinstance(value, bytes) else (value or '')
    result = subprocess.CompletedProcess(error.cmd, -1, text(error.stdout), text(error.stderr) + '\nInstrumentation timed out.\n')
print(result.stdout, result.stderr, flush=True)
stamp = datetime.datetime.now().strftime('%Y%m%d-%H%M%S')
log = evidence / ('appearance-check-' + stamp + '.txt')
log.write_text(result.stdout + result.stderr, encoding='utf-8')
summary = re.search(r'OK \((\d+) tests?\)', result.stdout)
if result.returncode or summary is None or int(summary.group(1)) != 8 or 'FAILURES!!!' in result.stdout:
    if args.serial == 'emulator-5582':
        report_path.write_text(json.dumps({'passed': False, 'status': 'failed',
            'visual_reviewed': False, 'physical_phone_tested': False, 'log': str(log),
            'time': datetime.datetime.now().isoformat()}, indent=2), encoding='utf-8')
    raise SystemExit(1)
if args.serial == 'emulator-5582':
    screenshot = project / 'design/preview/now-playing-native.png'
    screenshot.parent.mkdir(parents=True, exist_ok=True)
    for filename in ['now-playing-native.png', 'login-native.png', 'downloads-native.png', 'listening-native.png', 'updates-native.png']:
        subprocess.run([adb, '-s', args.serial, 'pull',
            '/sdcard/Android/data/dev.sisyphus.navify/files/' + filename, str(screenshot.parent / filename)], check=True, timeout=30)
    print('NATIVE_POPUP_SCREENSHOT', str(screenshot), flush=True)
if args.serial == 'emulator-5582':
    from PIL import Image, ImageStat
    with Image.open(screenshot) as image:
        rgb = image.convert('RGB')
        stats = ImageStat.Stat(rgb)
        if max(stats.stddev) <= 10:
            raise RuntimeError('Native screenshot is flat; do not treat it as visual evidence')
        dimensions = {'width': rgb.width, 'height': rgb.height}
    metadata = json.loads((project / 'app/build/outputs/apk/debug/output-metadata.json').read_text())
    report = {'version': metadata['elements'][0]['versionName'], 'emulator': expected, 'serial': args.serial,
        'tests': int(summary.group(1)), 'passed': True,
        'capture': 'PixelCopy of actual Android dialog window and Downloads/listening/update settings Compose roots; full-display login; local sample state, no production account or server',
        'dimensions': dimensions, 'screenshot_sha256': hashlib.sha256(screenshot.read_bytes()).hexdigest(),
         'login_screenshot_sha256': hashlib.sha256((screenshot.parent / 'login-native.png').read_bytes()).hexdigest(),
          'downloads_screenshot_sha256': hashlib.sha256((screenshot.parent / 'downloads-native.png').read_bytes()).hexdigest(),
          'listening_screenshot_sha256': hashlib.sha256((screenshot.parent / 'listening-native.png').read_bytes()).hexdigest(),
          'updates_screenshot_sha256': hashlib.sha256((screenshot.parent / 'updates-native.png').read_bytes()).hexdigest(),
        'app_apk_sha256': hashlib.sha256((project / 'app/build/outputs/apk/debug/app-debug.apk').read_bytes()).hexdigest(),
        'physical_phone_tested': False, 'visual_reviewed': False, 'time': datetime.datetime.now().isoformat()}
    report_path.write_text(json.dumps(report, indent=2), encoding='utf-8')
    print('NATIVE_CAPTURE_TESTS_PASSED', json.dumps(report), flush=True)
