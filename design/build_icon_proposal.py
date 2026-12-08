"""Build an offline icon contact sheet using real, pinned upstream SVG assets.

Only writes design/preview artifacts. Does not change Android code or publish.
"""
import base64
from concurrent.futures import ThreadPoolExecutor
import json
from pathlib import Path
import urllib.request
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parent
OUT = ROOT / 'preview'
TABLER = '3.56.0'
MATERIAL = '0.14.15'
ROWS = [
    ('play', 'Play', 'Playback', 'play_arrow', 'round', 'player-play', 'filled'),
    ('pause', 'Pause', 'Playback', 'pause', 'round', 'player-pause', 'filled'),
    ('previous', 'Previous track', 'Playback', 'skip_previous', 'round', 'player-track-prev', 'outline'),
    ('next', 'Next track', 'Playback', 'skip_next', 'round', 'player-track-next', 'outline'),
    ('shuffle', 'Shuffle / quick mix', 'Playback', 'shuffle', 'filled', 'arrows-shuffle', 'outline'),
    ('queue', 'Your queue', 'Playback', 'queue_music', 'filled', 'playlist', 'outline'),
    ('heart', 'Not favorited', 'Playback', 'favorite_border', 'filled', 'heart', 'outline'),
    ('heart-filled', 'Favorited', 'Playback', 'favorite', 'filled', 'heart', 'filled'),
    ('wave', 'Current track / placeholder', 'Playback', 'graphic_eq', 'filled', 'wave-sine', 'outline'),
    ('home', 'Home', 'Navigation', 'home', 'filled', 'home', 'outline'),
    ('search', 'Search', 'Navigation', 'search', 'filled', 'search', 'outline'),
    ('library', 'Music library', 'Navigation', 'library_music', 'filled', 'music', 'outline'),
    ('settings', 'Settings', 'Navigation', 'settings', 'filled', 'settings', 'outline'),
    ('back', 'Back', 'Navigation', 'arrow_back', 'filled', 'arrow-left', 'outline'),
    ('open', 'Open details', 'Navigation', 'chevron_right', 'filled', 'chevron-right', 'outline'),
    ('refresh', 'Refresh library', 'Navigation', 'refresh', 'filled', 'refresh', 'outline'),
    ('clear', 'Clear search', 'Navigation', 'close', 'filled', 'x', 'outline'),
    ('logout', 'Sign out', 'Navigation', 'logout', 'filled', 'logout', 'outline'),
    ('tailscale', 'Tailscale preset', 'Connection', 'cloud', 'filled', 'cloud', 'outline'),
    ('wifi', 'Home Wi-Fi preset', 'Connection', 'wifi', 'filled', 'wifi', 'outline'),
    ('eye', 'Show password', 'Connection', 'visibility', 'filled', 'eye', 'outline'),
    ('eye-off', 'Hide password', 'Connection', 'visibility_off', 'filled', 'eye-off', 'outline'),
    ('repeat', 'Repeat all / off', 'Playback', 'repeat', 'filled', 'repeat', 'outline'),
    ('repeat-one', 'Repeat one', 'Playback', 'repeat_one', 'filled', 'repeat-once', 'outline'),
    ('logo', 'Navify brand mark', 'Keep unchanged', 'graphic_eq', 'filled', None, None),
]


def download(url):
    with urllib.request.urlopen(url, timeout=30) as response:
        return response.read()


def icon(url):
    data = download(url)
    root = ET.fromstring(data)
    if root.tag.split('}')[-1] != 'svg':
        raise ValueError('Not SVG: ' + url)
    for node in root.iter():
        if node.tag.split('}')[-1] in {'script', 'foreignObject', 'image', 'use'}:
            raise ValueError('Unexpected active/external SVG content: ' + url)
        if any(key.lower().startswith('on') for key in node.attrib):
            raise ValueError('Unexpected SVG event handler: ' + url)
    return 'data:image/svg+xml;base64,' + base64.b64encode(data).decode('ascii')


def row(spec):
    ident, label, group, old, old_style, new, new_style = spec
    old_url = f'https://cdn.jsdelivr.net/npm/@material-design-icons/svg@{MATERIAL}/{old_style}/{old}.svg'
    new_url = f'https://cdn.jsdelivr.net/npm/@tabler/icons@{TABLER}/icons/{new_style}/{new}.svg' if new else old_url
    old_image = icon(old_url)
    return {'id': ident, 'label': label, 'group': group, 'oldName': old, 'oldStyle': old_style,
            'newName': new or old, 'newStyle': new_style or 'kept', 'kept': new is None,
            'oldImage': old_image, 'newImage': icon(new_url) if new else old_image,
            'source': new_url, 'page': 'https://tabler.io/icons/icon/' + new if new else None}


OUT.mkdir(exist_ok=True)
with ThreadPoolExecutor(max_workers=8) as pool:
    rows = list(pool.map(row, ROWS))
licenses = {
    'Tabler MIT': download(f'https://cdn.jsdelivr.net/npm/@tabler/icons@{TABLER}/LICENSE').decode(),
    'Material Apache-2.0': download(f'https://cdn.jsdelivr.net/npm/@material-design-icons/svg@{MATERIAL}/LICENSE').decode(),
}
payload = {'tablerVersion': TABLER, 'materialVersion': MATERIAL, 'rows': rows, 'licenses': licenses}
template = (ROOT / 'tabler-icon-proposal.template.html').read_text(encoding='utf-8')
assert template.count('/*__ICON_DATA__*/') == 1
output = template.replace('/*__ICON_DATA__*/', 'const ICON_DATA = ' + json.dumps(payload) + ';')
destination = OUT / 'tabler-icon-proposal.html'
destination.write_text(output, encoding='utf-8')
print('ICON_PROPOSAL_READY', destination, len(rows), 'real upstream glyphs; Android app unchanged')
