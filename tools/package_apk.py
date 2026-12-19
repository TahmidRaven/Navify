"""Create a versioned, verified personal-test delivery without embedding local config."""
import datetime
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import xml.etree.ElementTree as ET
import zipfile

project = Path(__file__).resolve().parents[1]
subprocess.run([sys.executable, str(project / 'tools/tabler_icons.py'), '--check'], cwd=project, check=True)
subprocess.run([sys.executable, str(project / 'tools/app_icons.py'), '--check'], cwd=project, check=True)


def checksum(path):
    digest = hashlib.sha256()
    with path.open('rb') as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(chunk)
    return digest.hexdigest()


apk = project / 'app/build/outputs/apk/debug/app-debug.apk'
metadata = json.loads((apk.parent / 'output-metadata.json').read_text())
version = metadata['elements'][0]['versionName']
assert apk.is_file()
inputs = list((project / 'app/src/main').rglob('*')) + [project / name for name in
    ['build.gradle.kts', 'settings.gradle.kts', 'gradle.properties', 'app/build.gradle.kts']]
inputs += [path for path in [project / '.env'] if path.exists()]
newer = [str(p.relative_to(project)) for p in inputs if p.is_file() and p.stat().st_mtime > apk.stat().st_mtime]
if newer:
    raise RuntimeError('Rebuild the APK before packaging; newer inputs: ' + ', '.join(newer))
tests = [ET.parse(path).getroot() for path in (project / 'app/build/test-results/testDebugUnitTest').glob('TEST-*.xml')]
if not tests:
    raise RuntimeError('No unit test reports found')
if any(int(test.attrib['failures']) or int(test.attrib['errors']) for test in tests):
    raise RuntimeError('Protocol tests are not passing; no delivery created')
apk_sha = checksum(apk)
native_path = project / 'test-evidence/native-test-result.json'
native = json.loads(native_path.read_text()) if native_path.exists() else None
test_apk = project / 'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
if (not native or native.get('passed') is not True or native.get('tests') != 62
        or native.get('app_apk_sha256') != apk_sha or not test_apk.is_file()
        or native.get('test_apk_sha256') != checksum(test_apk)):
    raise RuntimeError('Native tests failed, are incomplete, or belong to a different APK; rerun tools/device_test.py')
appearance_path = project / 'test-evidence/appearance-result.json'
appearance = json.loads(appearance_path.read_text()) if appearance_path.exists() else None
if appearance is not None:
    if (appearance.get('passed') is not True or appearance.get('tests') != 8
            or appearance.get('app_apk_sha256') != apk_sha
            or appearance.get('version') != version or appearance.get('visual_reviewed') is not True):
        raise RuntimeError('Native visuals are failed, incomplete, stale or unreviewed; recapture and review before packaging')
    published = appearance.get('published_images', {})
    for name in ['now-playing-window.png', 'now-playing.png', 'login.png', 'downloads.png', 'listening.png', 'updates.png']:
        image = project / 'docs/images' / version / name
        recorded = published.get(name, {})
        if (recorded.get('path') != image.relative_to(project).as_posix()
                or not image.is_file() or recorded.get('sha256') != checksum(image)):
            raise RuntimeError('Published native image is missing or changed; rerun tools/export_visuals.py and review')
    if (published['now-playing-window.png']['sha256'] != appearance.get('screenshot_sha256')
            or published['login.png']['sha256'] != appearance.get('login_screenshot_sha256')
            or published['downloads.png']['sha256'] != appearance.get('downloads_screenshot_sha256')
            or published['listening.png']['sha256'] != appearance.get('listening_screenshot_sha256')
            or published['updates.png']['sha256'] != appearance.get('updates_screenshot_sha256')):
        raise RuntimeError('Published native images do not match the captured evidence')
files = subprocess.check_output(['git', 'ls-files', '--cached', '--others', '--exclude-standard', '-z'], cwd=project)
source_names = [name for name in files.decode('utf-8').split(chr(0)) if name]
private_names = {'local.properties', 'toolchain.local.json', 'emulator.local.json',
                 'visual-emulator.local.json', 'delivery.local.json'}
for name in source_names:
    path = Path(name)
    if (any(part == '.env' or (part.startswith('.env.') and part != '.env.example') for part in path.parts)
            or path.name in private_names or path.suffix.lower() in {'.jks', '.keystore'}):
        raise RuntimeError('Private config or signing key found in source candidates; refusing to package it')
config = json.loads((project / 'toolchain.local.json').read_text())
env = dict(os.environ, JAVA_HOME=config['java_home'])
env['PATH'] = str(Path(config['java_home']) / 'bin') + os.pathsep + env['PATH']
signer = Path(config['sdk']) / 'build-tools/36.0.0/apksigner.bat'
result = subprocess.run([str(signer), 'verify', '--print-certs', str(apk)],
                        env=env, shell=True, text=True, capture_output=True, timeout=30)
if result.returncode:
    raise RuntimeError('APK signature verification failed: ' + result.stderr[-1000:])
timestamp = datetime.datetime.now().strftime('%Y%m%d-%H%M%S')
directory = project / 'releases' / f'{version}-debug-{timestamp}'
directory.mkdir(parents=True)
delivery = directory / f'Navify-{version}-debug.apk'
shutil.copy2(apk, delivery)
if checksum(delivery) != apk_sha:
    raise RuntimeError('APK changed during packaging; no verified delivery created')
source_zip = directory / f'Navify-{version}-source.zip'
with zipfile.ZipFile(source_zip, 'x', compression=zipfile.ZIP_DEFLATED) as archive:
    for name in source_names:
        path = project / name
        if path.is_file():
            archive.write(path, 'Navify/' + Path(name).as_posix())


checksums = {path.name: checksum(path) for path in [delivery, source_zip]}
(directory / 'SHA256SUMS.txt').write_text(''.join(f'{sha}  {name}\n' for name, sha in checksums.items()))
(directory / 'signature.txt').write_text(result.stdout)
report = {'app': 'Navify', 'version': version, 'variant': 'personal debug build',
          'package': metadata['applicationId'], 'created_at': datetime.datetime.now().isoformat(),
          'unit_tests': {'tests': sum(int(test.attrib['tests']) for test in tests), 'failures': 0, 'errors': 0},
          'native_emulator_test': native,
          'native_appearance': appearance,
          'checksums': checksums,
          'physical_phone_test': 'Not implied by this package. See DEVICE_TESTING.md and any recorded test results.'}
(directory / 'delivery.json').write_text(json.dumps(report, indent=2))
print('DELIVERY_CREATED', json.dumps({'directory': str(directory), 'apk': str(delivery),
      'bytes': delivery.stat().st_size, 'sha256': checksums[delivery.name], 'source': str(source_zip)}))
