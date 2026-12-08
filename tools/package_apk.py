"""Create a versioned, verified personal-test delivery without embedding local config."""
import datetime
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import xml.etree.ElementTree as ET
import zipfile

project = Path(__file__).resolve().parents[1]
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
source_zip = directory / f'Navify-{version}-source.zip'
files = subprocess.check_output(['git', 'ls-files', '--cached', '--others', '--exclude-standard', '-z'], cwd=project)
with zipfile.ZipFile(source_zip, 'x', compression=zipfile.ZIP_DEFLATED) as archive:
    for name in files.decode('utf-8').split(chr(0)):
        if not name:
            continue
        path = project / name
        if any(part == '.env' or (part.startswith('.env.') and part != '.env.example') for part in path.parts):
            raise RuntimeError('Private environment file found in source candidates; refusing to package it')
        if path.is_file():
            archive.write(path, 'Navify/' + Path(name).as_posix())


def checksum(path):
    digest = hashlib.sha256()
    with path.open('rb') as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b''):
            digest.update(chunk)
    return digest.hexdigest()


checksums = {path.name: checksum(path) for path in [delivery, source_zip]}
(directory / 'SHA256SUMS.txt').write_text(''.join(f'{sha}  {name}\n' for name, sha in checksums.items()))
(directory / 'signature.txt').write_text(result.stdout)
native_path = project / 'test-evidence/native-test-result.json'
native = json.loads(native_path.read_text()) if native_path.exists() else None
if native and native.get('app_apk_sha256') != checksums[delivery.name]:
    raise RuntimeError('Native test evidence belongs to a different APK; rerun tools/device_test.py')
report = {'app': 'Navify', 'version': version, 'variant': 'personal debug build',
          'package': metadata['applicationId'], 'created_at': datetime.datetime.now().isoformat(),
          'unit_tests': {'tests': sum(int(test.attrib['tests']) for test in tests), 'failures': 0, 'errors': 0},
          'native_emulator_test': native,
          'checksums': checksums,
          'physical_phone_test': 'Not implied by this package. See DEVICE_TESTING.md and any recorded test results.'}
(directory / 'delivery.json').write_text(json.dumps(report, indent=2))
print('DELIVERY_CREATED', json.dumps({'directory': str(directory), 'apk': str(delivery),
      'bytes': delivery.stat().st_size, 'sha256': checksums[delivery.name], 'source': str(source_zip)}))
