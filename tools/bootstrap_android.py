"""Install an isolated Android toolchain without changing system PATH or Java."""
from concurrent.futures import ThreadPoolExecutor
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import urllib.request
import xml.etree.ElementTree as ET
import zipfile

PROJECT = Path(__file__).resolve().parents[1]
TOOLS = Path('T:/NavifyBuildTools')
TOOLS.mkdir(parents=True, exist_ok=True)
if shutil.disk_usage(TOOLS).free < 5 * 1024**3:
    raise RuntimeError('At least 5 GiB free is needed for the isolated build tools')


def fetch(url):
    req = urllib.request.Request(url, headers={'User-Agent': 'NavifyBuilder/0.1'})
    return urllib.request.urlopen(req, timeout=120)


def text(element, name):
    child = next((x for x in element.iter() if x.tag.split('}')[-1] == name), None)
    return child.text if child is not None else None


with fetch('https://api.adoptium.net/v3/assets/latest/21/hotspot?architecture=x64&image_type=jdk&os=windows&vendor=eclipse') as response:
    java = json.load(response)[0]['binary']['package']
with fetch('https://services.gradle.org/distributions/gradle-8.13-bin.zip.sha256') as response:
    gradle_hash = response.read().decode().strip().split()[0]
with fetch('https://dl.google.com/android/repository/repository2-3.xml') as response:
    repository = ET.fromstring(response.read())
candidates = []
for package in repository:
    if not package.get('path', '').startswith('cmdline-tools;'):
        continue
    channel = next((x for x in package if x.tag.split('}')[-1] == 'channelRef'), None)
    if channel is not None and channel.get('ref') != 'channel-0':
        continue
    for archive in package.iter():
        if archive.tag.split('}')[-1] != 'archive' or text(archive, 'host-os') != 'windows':
            continue
        checksum = next(x for x in archive.iter() if x.tag.split('}')[-1] == 'checksum')
        candidates.append((int(text(package, 'major')), text(archive, 'url'), checksum.get('type', 'sha1'), checksum.text))
if not candidates:
    raise RuntimeError('No stable Windows Android command-line tools found')
_, sdk_name, sdk_algorithm, sdk_hash = max(candidates)
packages = [
    ('java', java['link'], 'sha256', java['checksum']),
    ('gradle', 'https://services.gradle.org/distributions/gradle-8.13-bin.zip', 'sha256', gradle_hash),
    ('command-line-tools', 'https://dl.google.com/android/repository/' + sdk_name, sdk_algorithm, sdk_hash),
]


def download(package):
    name, url, algorithm, expected = package
    target = TOOLS / (name + '.zip')
    digest = hashlib.new(algorithm)
    if target.exists():
        with target.open('rb') as inp:
            for chunk in iter(lambda: inp.read(1024 * 1024), b''):
                digest.update(chunk)
        if digest.hexdigest().lower() == expected.lower():
            print('VERIFIED_CACHED', name, flush=True)
            return name, target
        raise RuntimeError('A cached tool archive has an unexpected checksum: ' + str(target))
    temporary = target.with_suffix('.download')
    digest = hashlib.new(algorithm)
    with fetch(url) as response, temporary.open('wb') as out:
        for chunk in iter(lambda: response.read(1024 * 1024), b''):
            out.write(chunk)
            digest.update(chunk)
    if digest.hexdigest().lower() != expected.lower():
        raise RuntimeError('Downloaded tool archive failed checksum validation: ' + name)
    temporary.replace(target)
    print('DOWNLOADED_AND_VERIFIED', name, target.stat().st_size, flush=True)
    return name, target


with ThreadPoolExecutor(max_workers=3) as pool:
    archives = dict(pool.map(download, packages))
for name in ['java', 'gradle']:
    destination = TOOLS / name
    if not destination.exists():
        destination.mkdir()
        with zipfile.ZipFile(archives[name]) as archive:
            archive.extractall(destination)
sdk = TOOLS / 'android-sdk'
manager_root = sdk / 'cmdline-tools/latest'
if not manager_root.exists():
    manager_root.mkdir(parents=True)
    with zipfile.ZipFile(archives['command-line-tools']) as archive:
        for entry in archive.infolist():
            parts = Path(entry.filename).parts
            if not parts or parts[0] != 'cmdline-tools':
                continue
            relative = Path(*parts[1:])
            if relative == Path('.'):
                continue
            destination = manager_root / relative
            if entry.is_dir():
                destination.mkdir(parents=True, exist_ok=True)
            else:
                destination.parent.mkdir(parents=True, exist_ok=True)
                with archive.open(entry) as inp, destination.open('wb') as out:
                    shutil.copyfileobj(inp, out)
jdk = next(p.parent for p in (TOOLS / 'java').glob('*/bin'))
gradle = next((TOOLS / 'gradle').glob('*/bin/gradle.bat'))
env = dict(os.environ, JAVA_HOME=str(jdk), ANDROID_HOME=str(sdk), ANDROID_SDK_ROOT=str(sdk),
           GRADLE_USER_HOME=str(TOOLS / 'gradle-cache'))
env['PATH'] = str(jdk / 'bin') + os.pathsep + env['PATH']
manager = manager_root / 'bin/android.exe'
for package in ['platform-tools', 'platforms/android-36', 'build-tools/36.0.0']:
    label = package.replace('/', '-')
    result = subprocess.run([str(manager), '--no-metrics', '--sdk=' + str(sdk), 'sdk', 'install', package],
                            input='y\n' * 100, env=env, text=True,
                            stdout=subprocess.PIPE, stderr=subprocess.STDOUT, timeout=1200)
    (TOOLS / (label + '.log')).write_text(result.stdout, encoding='utf-8')
    print('SDK_OPERATION', label, result.returncode, result.stdout[-2500:], flush=True)
    if result.returncode:
        raise RuntimeError('Android SDK installation failed; inspect ' + str(TOOLS / (label + '.log')))
for required in [sdk / 'platforms/android-36/android.jar', sdk / 'build-tools/36.0.0/apksigner.bat',
                 sdk / 'platform-tools/adb.exe']:
    if not required.is_file():
        raise RuntimeError('SDK installer did not provide required file: ' + str(required))
configuration = {'java_home': str(jdk), 'sdk': str(sdk), 'gradle': str(gradle),
                 'gradle_user_home': env['GRADLE_USER_HOME']}
(PROJECT / 'toolchain.local.json').write_text(json.dumps(configuration, indent=2))
(PROJECT / 'local.properties').write_text('sdk.dir=' + sdk.as_posix() + '\n')
print('ANDROID_TOOLCHAIN_READY', json.dumps(configuration), flush=True)
