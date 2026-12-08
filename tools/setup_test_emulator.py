"""Install an isolated emulator/image for native background-playback tests."""
import json
import os
from pathlib import Path
import subprocess

project = Path(__file__).resolve().parents[1]
config = json.loads((project / 'toolchain.local.json').read_text())
sdk = Path(config['sdk'])
root = sdk.parent
env = dict(os.environ, JAVA_HOME=config['java_home'], ANDROID_HOME=str(sdk),
           ANDROID_SDK_ROOT=str(sdk), ANDROID_AVD_HOME=str(root / 'avd'),
           ANDROID_USER_HOME=str(root / 'android-user'),
           ANDROID_EMULATOR_HOME=str(root / 'emulator-home'))
env['PATH'] = str(Path(config['java_home']) / 'bin') + os.pathsep + env['PATH']
for key in ['ANDROID_AVD_HOME', 'ANDROID_USER_HOME', 'ANDROID_EMULATOR_HOME']:
    Path(env[key]).mkdir(parents=True, exist_ok=True)
cli = sdk / 'cmdline-tools/latest/bin/android.exe'
for package in ['emulator', 'system-images/android-36/aosp_atd/x86_64']:
    result = subprocess.run([str(cli), '--no-metrics', '--sdk=' + str(sdk), 'sdk', 'install', package],
                            env=env, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
                            input='y\n' * 100, timeout=1200)
    log = root / (package.replace('/', '-') + '.log')
    log.write_text(result.stdout, encoding='utf-8')
    print('EMULATOR_PACKAGE', package, result.returncode, result.stdout[-1800:], flush=True)
    if result.returncode:
        raise RuntimeError('Emulator package installation failed; see ' + str(log))
result = subprocess.run([str(sdk / 'emulator/emulator.exe'), '-accel-check'],
                        env=env, capture_output=True, text=True, timeout=30)
print('EMULATOR_ACCELERATION', result.returncode, result.stdout, result.stderr, flush=True)
help_result = subprocess.run([str(cli), '--no-metrics', '--sdk=' + str(sdk), 'emulator', 'create', '--help'],
                             env=env, capture_output=True, text=True, timeout=30)
print('EMULATOR_CREATE_HELP', help_result.stdout, help_result.stderr, flush=True)
(project / 'emulator.local.json').write_text(json.dumps({key: env[key] for key in
    ['ANDROID_AVD_HOME', 'ANDROID_USER_HOME', 'ANDROID_EMULATOR_HOME']}, indent=2))
