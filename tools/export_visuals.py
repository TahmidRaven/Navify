"""Export versioned native captures for Git; no network or production-account access."""
import argparse
import hashlib
import json
from pathlib import Path
import shutil

from PIL import Image

parser = argparse.ArgumentParser()
parser.add_argument('--reviewed', action='store_true', help='Record that the exported native images were visually inspected')
args = parser.parse_args()
project = Path(__file__).resolve().parents[1]
report_path = project / 'test-evidence/appearance-result.json'
report = json.loads(report_path.read_text())
metadata = json.loads((project / 'app/build/outputs/apk/debug/output-metadata.json').read_text())
version = metadata['elements'][0]['versionName']
if report['version'] != version or not report['passed']:
    raise RuntimeError('Capture does not belong to this build version')


def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()


if sha(project / 'app/build/outputs/apk/debug/app-debug.apk') != report['app_apk_sha256']:
    raise RuntimeError('Capture belongs to a different APK; rerun the native appearance check')
source = project / 'design/preview/now-playing-native.png'
login = project / 'design/preview/login-native.png'
downloads = project / 'design/preview/downloads-native.png'
listening = project / 'design/preview/listening-native.png'
updates = project / 'design/preview/updates-native.png'
if sha(source) != report['screenshot_sha256'] or sha(login) != report['login_screenshot_sha256']:
    raise RuntimeError('Native screenshot checksum mismatch')
if sha(downloads) != report['downloads_screenshot_sha256']:
    raise RuntimeError('Native downloads screenshot checksum mismatch')
if sha(listening) != report['listening_screenshot_sha256']:
    raise RuntimeError('Native listening settings screenshot checksum mismatch')
if sha(updates) != report['updates_screenshot_sha256']:
    raise RuntimeError('Native update settings screenshot checksum mismatch')
out = project / 'docs/images' / version
out.mkdir(parents=True, exist_ok=True)
shutil.copy2(source, out / 'now-playing-window.png')
shutil.copy2(login, out / 'login.png')
shutil.copy2(downloads, out / 'downloads.png')
shutil.copy2(listening, out / 'listening.png')
shutil.copy2(updates, out / 'updates.png')
with Image.open(source) as image:
    bounds = image.convert('RGB').getbbox()
    if bounds is None:
        raise RuntimeError('Native dialog capture is blank')
    crop = image.crop(bounds).convert('RGBA')
    matte = Image.new('RGB', crop.size, '#0B0F12')
    matte.paste(crop, mask=crop.getchannel('A'))
    matte.save(out / 'now-playing.png', optimize=True)
report['visual_reviewed'] = args.reviewed
report['review_scope'] = ('Native popup, Downloads/listening/update settings Compose roots and example-address login images inspected; not physical-phone acceptance.'
                          if args.reviewed else 'Native captures exported; visual review still required.')
report['published_images'] = {name: {'path': (out / name).relative_to(project).as_posix(), 'sha256': sha(out / name)}
                              for name in ['now-playing-window.png', 'now-playing.png', 'login.png', 'downloads.png', 'listening.png', 'updates.png']}
report['popup_crop_bounds'] = list(bounds)
report['capture'] = 'PixelCopy of actual Android dialog window and Downloads/listening/update settings Compose roots; full-display login; local sample state, no production account or server'
report['preview_derivative'] = 'now-playing.png crops empty window margins and mattes native alpha onto Navify dark Ink; raw window PNG retained separately.'
report_path.write_text(json.dumps(report, indent=2), encoding='utf-8')
print('VERSIONED_NATIVE_VISUALS_EXPORTED', version, 'reviewed=' + str(args.reviewed))
