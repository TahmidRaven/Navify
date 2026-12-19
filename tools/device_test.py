"""Build and run native tests ONLY on Navify's explicitly owned emulator."""
import json
from pathlib import Path
import subprocess
import sys
import datetime
import hashlib
import re

project = Path(__file__).resolve().parents[1]
config = json.loads((project / 'toolchain.local.json').read_text())
emulator = json.loads((project / 'emulator.local.json').read_text())
serial = emulator['serial']
if not serial.startswith('emulator-') or emulator.get('avd') != 'Navify_Test_API36':
    raise RuntimeError('Refusing to install tests on an unowned device')
evidence = project / 'test-evidence'
evidence.mkdir(exist_ok=True)
report_path = evidence / 'native-test-result.json'
# Never leave an earlier passing report looking like evidence for a failed retry.
report_path.write_text(json.dumps({'passed': False, 'status': 'running',
    'physical_phone_tested': False, 'time': datetime.datetime.now().isoformat()}, indent=2))
adb = str(Path(config['sdk']) / 'platform-tools/adb.exe')
name = subprocess.check_output([adb, '-s', serial, 'emu', 'avd', 'name'], text=True, timeout=15)
if name.splitlines()[0] != 'Navify_Test_API36':
    raise RuntimeError('The selected emulator is not the Navify test AVD')
# Airplane mode can remove the automatically discovered emulator transport.
# Bind explicitly to this owned emulator's loopback ADB port, not a personal device.
transport = '127.0.0.1:' + str(int(serial.split('-')[1]) + 1)
subprocess.run([adb, 'connect', transport], check=True, capture_output=True, text=True, timeout=15)
actual = subprocess.check_output([adb, '-s', transport, 'shell', 'getprop', 'ro.boot.qemu.avd_name'], text=True, timeout=15)
if actual.strip() != 'Navify_Test_API36':
    raise RuntimeError('Loopback transport is not the owned Navify test AVD')
subprocess.run([sys.executable, str(project / 'tools/gradle.py'), 'testDebugUnitTest',
                'assembleDebug', 'assembleDebugAndroidTest'], cwd=project, check=True)
packages = [project / 'app/build/outputs/apk/debug/app-debug.apk',
            project / 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk']
for apk in packages:
    result = subprocess.run([adb, '-s', transport, 'install', '-r', str(apk)],
                            text=True, capture_output=True, timeout=90)
    print('TEST_EMULATOR_INSTALL', apk.name, result.returncode, result.stdout, result.stderr, flush=True)
    if result.returncode or 'Success' not in result.stdout:
        raise RuntimeError('Could not install the test APK on the isolated emulator')
try:
    result = subprocess.run([adb, '-s', transport, 'shell', 'am', 'instrument', '-w', '-r',
        'dev.sisyphus.navify.test/androidx.test.runner.AndroidJUnitRunner'],
        text=True, capture_output=True, timeout=420)
except subprocess.TimeoutExpired as error:
    text = lambda value: value.decode('utf-8', errors='replace') if isinstance(value, bytes) else (value or '')
    result = subprocess.CompletedProcess(error.cmd, -1, text(error.stdout), text(error.stderr) + '\nInstrumentation timed out.\n')
stamp = datetime.datetime.now().strftime('%Y%m%d-%H%M%S')
log = evidence / ('native-tests-' + stamp + '.txt')
log.write_text(result.stdout + result.stderr, encoding='utf-8')
print('NATIVE_INSTRUMENTATION', result.returncode, result.stdout, result.stderr, flush=True)
summary = re.search(r'OK \((\d+) tests?\)', result.stdout)
expected_tests = 62
passed = result.returncode == 0 and summary is not None and int(summary.group(1)) == expected_tests and 'FAILURES!!!' not in result.stdout
report = {'device': 'Navify_Test_API36', 'serial': serial, 'transport': transport, 'passed': passed,
          'tests': expected_tests,
           'scope': 'Repeated hold-to-seek with release/cancel/hidden/lifecycle/track-change cancellation, mini-player and accessibility actions; index-based relative seeks on unprepared restored queues; hour-aware player/lyrics timestamps; service checkpoint sampling, paused player/store recreation, matching-login and offline ViewModel restoration; compact/expanded synced/plain lyrics, seek/retry; precomposed activity-window player opening with real-frame 100ms budget, immediate selection and dismissal; update opt-in/reopen/errors, signed APK identity and scoped installer URI; display-off streaming/downloaded playback and listening reports; account isolation; login/Keystore; native transport and appearance fixtures',
          'physical_phone_tested': False, 'app_apk_sha256': hashlib.sha256(packages[0].read_bytes()).hexdigest(),
          'test_apk_sha256': hashlib.sha256(packages[1].read_bytes()).hexdigest(),
          'log': str(log), 'time': datetime.datetime.now().isoformat()}
report_path.write_text(json.dumps(report, indent=2))
print('NATIVE_TEST_RESULT', json.dumps(report), flush=True)
if not passed:
    try:
        crash = subprocess.run([adb, '-s', transport, 'logcat', '-d', '-t', '150', 'AndroidRuntime:E', '*:S'],
                                text=True, capture_output=True, timeout=15)
        print('TEST_EMULATOR_CRASH_LOG', crash.stdout[-8000:], flush=True)
    except subprocess.TimeoutExpired:
        print('TEST_EMULATOR_CRASH_LOG_UNAVAILABLE: device transport unresponsive', flush=True)
    raise SystemExit(1)
