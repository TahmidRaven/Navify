"""Cheap guardrails for the app's core background-playback/security constraints."""
from pathlib import Path
import xml.etree.ElementTree as ET

project = Path(__file__).resolve().parents[1]
android = '{http://schemas.android.com/apk/res/android}'
manifest = ET.parse(project / 'app/src/main/AndroidManifest.xml').getroot()
permissions = {p.attrib[android + 'name'] for p in manifest.findall('uses-permission')}
assert {'android.permission.FOREGROUND_SERVICE', 'android.permission.FOREGROUND_SERVICE_MEDIA_PLAYBACK',
        'android.permission.WAKE_LOCK', 'android.permission.INTERNET'} <= permissions
application = manifest.find('application')
assert application.attrib[android + 'allowBackup'] == 'false'
service = next(s for s in application.findall('service') if s.attrib[android + 'name'] == '.PlaybackService')
assert service.attrib[android + 'foregroundServiceType'] == 'mediaPlayback'
assert service.attrib[android + 'stopWithTask'] == 'false'
source = project / 'app/src/main/java/dev/sisyphus/navify'
playback = (source / 'PlaybackService.kt').read_text(encoding='utf-8')
assert 'MediaSessionService()' in playback
assert 'setWakeMode(C.WAKE_MODE_NETWORK)' in playback
assert 'setHandleAudioBecomingNoisy(true)' in playback
for path in source.glob('*.kt'):
    assert 'WebView(' not in path.read_text(encoding='utf-8'), 'Playback must not become a browser wrapper'
vault = (source / 'AccountVault.kt').read_text(encoding='utf-8')
assert 'AndroidKeyStore' in vault and 'AES/GCM/NoPadding' in vault
print('PASS: native foreground playback, wake lock, media controls, encrypted credentials, no WebView')
