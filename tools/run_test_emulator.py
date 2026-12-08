"""Create/boot Navify's isolated emulator; never alter another device or AVD."""
import json
import os
from pathlib import Path
import socket
import subprocess
import time

project = Path(__file__).resolve().parents[1]
config = json.loads((project / 'toolchain.local.json').read_text())
extra = json.loads((project / 'emulator.local.json').read_text())
sdk = Path(config['sdk'])
emulator_env = {key: str(extra[key]) for key in ('ANDROID_AVD_HOME', 'ANDROID_USER_HOME', 'ANDROID_EMULATOR_HOME') if key in extra}
env = dict(os.environ, **emulator_env, JAVA_HOME=config['java_home'], ANDROID_HOME=str(sdk), ANDROID_SDK_ROOT=str(sdk))
env['PATH'] = str(Path(config['java_home']) / 'bin') + os.pathsep + env['PATH']
name = 'Navify_Test_API36'
home = Path(extra['ANDROID_AVD_HOME'])
avd = home / (name + '.avd')
owner = home / (name + '.owner.json')
if avd.exists() and (not owner.exists() or json.loads(owner.read_text()).get('project') != str(project)):
    raise RuntimeError('Existing AVD is not owned by this project; refusing to overwrite it')
if not avd.exists():
    tools = sdk / 'cmdline-tools/latest'
    java = Path(config['java_home']) / 'bin/java.exe'
    args = [str(java), '-Dcom.android.sdkmanager.toolsdir=' + str(tools), '-classpath',
            str(tools / 'lib/avdmanager-classpath.jar'), 'com.android.sdklib.tool.AvdManagerCli',
            'create', 'avd', '--name', name, '--package', 'system-images;android-36;aosp_atd;x86_64',
            '--device', 'pixel_6', '--path', str(avd)]
    result = subprocess.run(args, env=env, input='no\n', text=True, capture_output=True, timeout=90)
    print('AVD_CREATE', result.returncode, result.stdout[-2500:], result.stderr[-2500:], flush=True)
    if result.returncode:
        raise RuntimeError('Could not create the isolated test AVD')
    owner.write_text(json.dumps({'project': str(project), 'name': name}, indent=2))
port = 5580
with socket.socket() as probe:
    if probe.connect_ex(('127.0.0.1', port)) == 0:
        raise RuntimeError('The dedicated emulator port is occupied; not touching that process')
serial = 'emulator-' + str(port)
log_path = sdk.parent / 'navify-emulator.log'
with log_path.open('ab') as log:
    process = subprocess.Popen([str(sdk / 'emulator/emulator.exe'), '-avd', name,
        '-no-window', '-no-audio', '-no-boot-anim', '-no-snapshot-load', '-no-snapshot-save',
        '-accel', 'on', '-gpu', 'swiftshader', '-cores', '2', '-memory', '2048', '-port', str(port)],
        env=env, stdout=log, stderr=subprocess.STDOUT)
extra.update({'serial': serial, 'pid': process.pid, 'avd': name})
(project / 'emulator.local.json').write_text(json.dumps(extra, indent=2))
adb = str(sdk / 'platform-tools/adb.exe')
try:
    subprocess.run([adb, '-s', serial, 'wait-for-device'], env=env, check=True, timeout=180)
    deadline = time.monotonic() + 180
    while time.monotonic() < deadline:
        if process.poll() is not None:
            raise RuntimeError('The emulator exited during boot')
        result = subprocess.run([adb, '-s', serial, 'shell', 'getprop', 'sys.boot_completed'],
                                env=env, capture_output=True, text=True, timeout=10)
        if result.stdout.strip() == '1':
            print('NAVIFY_EMULATOR_READY', json.dumps(extra), flush=True)
            break
        time.sleep(1)
    else:
        raise RuntimeError('Emulator did not finish booting within three minutes')
except Exception:
    print('EMULATOR_LOG_TAIL', log_path.read_text(errors='replace')[-6500:], flush=True)
    raise
