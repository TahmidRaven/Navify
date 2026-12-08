"""Boot only Navify_Visual_API36 on port 5582 and verify its Android home capture."""
import json
import os
from pathlib import Path
import socket
import subprocess
import time
import xml.etree.ElementTree as ET

from PIL import Image, ImageStat


PROJECT = Path(__file__).resolve().parents[1]
NAME = 'Navify_Visual_API36'
PORT = 5582
PACKAGE = 'system-images/android-36/google_apis/x86_64'
METADATA = PROJECT / 'visual-emulator.local.json'
ANDROID_KEYS = ('ANDROID_AVD_HOME', 'ANDROID_USER_HOME', 'ANDROID_EMULATOR_HOME')


def main():
    config = json.loads((PROJECT / 'toolchain.local.json').read_text())
    extra = json.loads(METADATA.read_text())
    if extra.get('project') != str(PROJECT) or extra.get('avd') != NAME or extra.get('package') != PACKAGE:
        raise RuntimeError('Visual emulator metadata is not owned by this project')
    sdk = Path(config['sdk'])
    # Only environment strings belong here: metadata also contains an integer pid.
    emulator_env = {key: extra[key] for key in ANDROID_KEYS if isinstance(extra.get(key), str)}
    if len(emulator_env) != len(ANDROID_KEYS):
        raise RuntimeError('Missing visual emulator environment directory')
    env = dict(os.environ, **emulator_env, JAVA_HOME=str(config['java_home']),
               ANDROID_HOME=str(sdk), ANDROID_SDK_ROOT=str(sdk))
    env['PATH'] = str(Path(config['java_home']) / 'bin') + os.pathsep + env['PATH']
    for port in (PORT, PORT + 1):
        with socket.socket() as probe:
            if probe.connect_ex(('127.0.0.1', port)) == 0:
                raise RuntimeError('Dedicated visual emulator port is occupied: ' + str(port))
    home = Path(extra['ANDROID_AVD_HOME'])
    avd = home / (NAME + '.avd')
    ini = home / (NAME + '.ini')
    owner = home / (NAME + '.owner.json')
    expected_owner = {'project': str(PROJECT), 'name': NAME}
    if avd.exists() or ini.exists() or owner.exists():
        if not owner.is_file() or json.loads(owner.read_text()) != expected_owner:
            raise RuntimeError('Existing visual AVD is not owned by this project; refusing to alter it')
        if not avd.is_dir() or not ini.is_file():
            raise RuntimeError('Owned visual AVD is incomplete; inspect it manually')
    else:
        tools = sdk / 'cmdline-tools/latest'
        java = Path(config['java_home']) / 'bin/java.exe'
        args = [str(java), '-Dcom.android.sdkmanager.toolsdir=' + str(tools), '-classpath',
                str(tools / 'lib/avdmanager-classpath.jar'), 'com.android.sdklib.tool.AvdManagerCli',
                'create', 'avd', '--name', NAME, '--package', PACKAGE.replace('/', ';'),
                '--device', 'pixel_6', '--path', str(avd)]
        result = subprocess.run(args, env=env, input='no\n', text=True, capture_output=True, timeout=120)
        print('VISUAL_AVD_CREATE', result.returncode, result.stdout[-2500:], result.stderr[-2500:], flush=True)
        if result.returncode:
            raise RuntimeError('Could not create the isolated visual AVD')
        owner.write_text(json.dumps(expected_owner, indent=2), encoding='utf-8')
    serial = 'emulator-' + str(PORT)
    log_path = sdk.parent / 'navify-visual-emulator.log'
    with log_path.open('ab') as log:
        process = subprocess.Popen([str(sdk / 'emulator/emulator.exe'), '-avd', NAME,
            '-no-window', '-no-audio', '-no-boot-anim', '-no-snapshot-load', '-no-snapshot-save',
            '-accel', 'on', '-gpu', 'swiftshader', '-cores', '2', '-memory', '3072', '-port', str(PORT)],
            env=env, stdout=log, stderr=subprocess.STDOUT)
    extra.update({'serial': serial, 'pid': process.pid})
    METADATA.write_text(json.dumps(extra, indent=2), encoding='utf-8')
    adb = str(sdk / 'platform-tools/adb.exe')

    def command(*args, timeout=20):
        return subprocess.run([adb, '-s', serial, *args], env=env, check=True,
                              capture_output=True, text=True, timeout=timeout).stdout.strip()

    try:
        command('wait-for-device', timeout=240)
        deadline = time.monotonic() + 300
        while time.monotonic() < deadline:
            if process.poll() is not None:
                raise RuntimeError('The visual emulator exited during boot')
            try:
                if command('shell', 'getprop', 'sys.boot_completed') == '1':
                    break
            except subprocess.SubprocessError:
                pass
            time.sleep(2)
        else:
            raise RuntimeError('Visual emulator did not finish booting within five minutes')
        command('shell', 'input', 'keyevent', 'KEYCODE_WAKEUP')
        command('shell', 'wm', 'dismiss-keyguard')
        command('shell', 'input', 'keyevent', 'KEYCODE_HOME')
        resolution = command('shell', 'wm', 'size')
        density = command('shell', 'wm', 'density')
        output = PROJECT / 'design/preview/visual-emulator-ready.png'
        output.parent.mkdir(parents=True, exist_ok=True)
        deadline = time.monotonic() + 120
        while time.monotonic() < deadline:
            try:
                command('shell', 'uiautomator', 'dump', '/sdcard/navify-visual-home.xml', timeout=45)
                hierarchy = command('exec-out', 'cat', '/sdcard/navify-visual-home.xml')
                nodes = list(ET.fromstring(hierarchy).iter('node'))
                launcher_ready = any(node.get('resource-id') ==
                                     'com.google.android.apps.nexuslauncher:id/launcher' for node in nodes)
                if launcher_ready and len(nodes) >= 10:
                    (output.parent / 'visual-emulator-home.xml').write_text(hierarchy, encoding='utf-8')
                    break
            except (subprocess.SubprocessError, ET.ParseError):
                pass
            time.sleep(3)
        else:
            raise RuntimeError('Android launcher hierarchy did not finish loading within two minutes')
        deadline = time.monotonic() + 90
        while time.monotonic() < deadline:
            capture = subprocess.run([adb, '-s', serial, 'exec-out', 'screencap', '-p'],
                                     env=env, check=True, capture_output=True, timeout=30)
            output.write_bytes(capture.stdout)
            with Image.open(output) as image:
                rgb = image.convert('RGB')
                stats = ImageStat.Stat(rgb)
                nonblack = sum(count for count, pixel in rgb.getcolors(rgb.width * rgb.height)
                               if max(pixel) > 12) / (rgb.width * rgb.height)
                evidence = {'width': rgb.width, 'height': rgb.height, 'rgb_mean': stats.mean,
                            'rgb_stddev': stats.stddev, 'nonblack_fraction': nonblack}
            if nonblack > 0.1 and max(stats.stddev) > 10:
                break
            time.sleep(3)
        else:
            raise RuntimeError('Android home screenshot remained black or flat')
        report = {'serial': serial, 'avd': NAME, 'package': PACKAGE, 'pid': process.pid,
                  'resolution': resolution, 'density': density, 'screenshot': str(output),
                  'home_hierarchy_nodes': len(nodes), 'launcher_ready': launcher_ready,
                  'image': evidence, 'capture_command': 'adb -s ' + serial + ' exec-out screencap -p',
                  'scope': 'Generic Android home only; no Navify activity launched'}
        (output.parent / 'visual-emulator-ready.json').write_text(json.dumps(report, indent=2), encoding='utf-8')
        print('VISUAL_EMULATOR_READY', json.dumps(report), flush=True)
    except Exception:
        print('VISUAL_EMULATOR_LOG_TAIL', log_path.read_text(errors='replace')[-6500:], flush=True)
        raise


if __name__ == '__main__':
    main()
