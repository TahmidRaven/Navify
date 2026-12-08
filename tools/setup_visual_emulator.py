"""Install the full API 36 image for Navify's isolated screenshot emulator."""
import json
import os
from pathlib import Path
import shutil
import subprocess


PROJECT = Path(__file__).resolve().parents[1]
NAME = 'Navify_Visual_API36'
PACKAGE = 'system-images/android-36/google_apis/x86_64'
METADATA = PROJECT / 'visual-emulator.local.json'
ANDROID_KEYS = ('ANDROID_AVD_HOME', 'ANDROID_USER_HOME', 'ANDROID_EMULATOR_HOME')


def main():
    config = json.loads((PROJECT / 'toolchain.local.json').read_text())
    sdk = Path(config['sdk'])
    root = sdk.parent
    free = shutil.disk_usage(root).free
    print('VISUAL_DISK_FREE_BYTES', free, flush=True)
    if free < 10 * 1024 ** 3:
        raise RuntimeError('At least 10 GiB free is required before installing the visual image')
    metadata = {
        'project': str(PROJECT),
        'avd': NAME,
        'package': PACKAGE,
        'ANDROID_AVD_HOME': str(root / 'visual-avd'),
        'ANDROID_USER_HOME': str(root / 'visual-android-user'),
        'ANDROID_EMULATOR_HOME': str(root / 'visual-emulator-home'),
    }
    if METADATA.exists():
        existing = json.loads(METADATA.read_text())
        if any(existing.get(key) != value for key, value in metadata.items()):
            raise RuntimeError('Visual emulator metadata does not match this project; refusing to overwrite')
        metadata.update(existing)
    env = dict(os.environ, JAVA_HOME=str(config['java_home']),
               ANDROID_HOME=str(sdk), ANDROID_SDK_ROOT=str(sdk),
               **{key: metadata[key] for key in ANDROID_KEYS})
    env['PATH'] = str(Path(config['java_home']) / 'bin') + os.pathsep + env['PATH']
    for key in ANDROID_KEYS:
        Path(env[key]).mkdir(parents=True, exist_ok=True)
    cli = sdk / 'cmdline-tools/latest/bin/android.exe'
    for package in ('emulator', PACKAGE):
        result = subprocess.run(
            [str(cli), '--no-metrics', '--sdk=' + str(sdk), 'sdk', 'install', package],
            env=env, text=True, stdout=subprocess.PIPE, stderr=subprocess.STDOUT,
            input='y\n' * 100, timeout=1800)
        log = root / ('visual-' + package.replace('/', '-') + '.log')
        log.write_text(result.stdout, encoding='utf-8')
        print('VISUAL_PACKAGE', package, result.returncode, result.stdout[-2000:], flush=True)
        if result.returncode:
            raise RuntimeError('Visual package install failed; inspect ' + str(log)
                               + '. No alternative image was selected.')
    package_xml = sdk / PACKAGE / 'package.xml'
    if not package_xml.is_file():
        raise RuntimeError('Image package installation is not complete: ' + str(package_xml))
    METADATA.write_text(json.dumps(metadata, indent=2), encoding='utf-8')
    print('VISUAL_SETUP_READY', str(METADATA), flush=True)


if __name__ == '__main__':
    main()
