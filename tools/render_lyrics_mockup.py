"""Illustrative GIF, not an Android recording or measured navigation benchmark."""
from pathlib import Path
import math
from PIL import Image, ImageDraw, ImageFont

ROOT = Path(__file__).resolve().parents[1]
OUT = ROOT / 'design' / 'lyrics'
W, H = 480, 1000
INK, WHITE, MINT, MUTED = '#0B0F12', '#FFFFFF', '#2BE3A7', '#9BAAB0'
LINES = ['The city settles into blue', 'I find a quieter way through',
         'Every light becomes a song', 'And I can take the night along',
         'Let the world turn soft and slow', 'There is nowhere else to go']


def font(size, bold=False):
    return ImageFont.truetype('C:/Windows/Fonts/' + ('segoeuib.ttf' if bold else 'segoeui.ttf'), size)


def text(draw, xy, value, size=18, color=WHITE, bold=False):
    draw.text(xy, value, font=font(size, bold), fill=color)


def wrap(draw, value, size=30, width=380):
    lines, line = [], ''
    for word in value.split():
        next_line = (line + ' ' + word).strip()
        if draw.textlength(next_line, font=font(size, True)) > width and line:
            lines.append(line)
            line = word
        else:
            line = next_line
    return lines + [line]


def controls(draw, y, progress):
    draw.rounded_rectangle((36, y, 444, y + 3), radius=2, fill='#42504E')
    draw.rounded_rectangle((36, y, 36 + int(408 * progress), y + 3), radius=2, fill=WHITE)
    text(draw, (36, y + 12), '1:' + str(20 + int(progress * 30)).zfill(2), 13, MUTED)
    text(draw, (414, y + 12), '4:00', 13, MUTED)
    cy = y + 76
    draw.ellipse((210, cy - 30, 270, cy + 30), fill=WHITE)
    for x in [231, 245]:
        draw.rounded_rectangle((x, cy - 10, x + 5, cy + 10), radius=2, fill=INK)
    for x, direction in [(145, -1), (335, 1)]:
        draw.polygon([(x - direction * 9, cy - 10), (x + direction * 6, cy), (x - direction * 9, cy + 10)], fill=WHITE)
        draw.line((x + direction * 9, cy - 11, x + direction * 9, cy + 11), fill=WHITE, width=3)


def base():
    im = Image.new('RGB', (W, H), INK)
    d = ImageDraw.Draw(im)
    text(d, (28, 14), 'NAVIFY / LYRICS CONCEPT', 14, MINT, True)
    text(d, (28, 38), 'Illustrative mockup · original sample lyrics', 12, MUTED)
    return im, d


def player(t):
    im, d = base()
    d.rounded_rectangle((210, 78, 270, 82), radius=2, fill=MUTED)
    text(d, (143, 104), 'NAVIFY · NOW PLAYING', 13, MUTED)
    d.rounded_rectangle((32, 150, 448, 392), radius=20, fill='#243B51')
    for i in range(12):
        x = 85 + i * 28
        h = 18 + 58 * math.sin(i * .65) ** 2
        d.rounded_rectangle((x, 272 - h, x + 7, 272 + h), radius=3, fill='#8294A9')
    text(d, (32, 416), 'Evening stillness', 28, WHITE, True)
    text(d, (32, 458), 'Your music library', 16, MUTED)
    controls(d, 510, .38)
    text(d, (100, 626), 'Your queue', 15, MINT)
    text(d, (279, 626), 'Download', 15, MINT)
    d.rounded_rectangle((24, 680, 456, 948), radius=20, fill='#173D32')
    text(d, (45, 702), 'Lyrics', 18, WHITE, True)
    text(d, (355, 705), 'Expand ↗', 14, MINT)
    text(d, (45, 747), 'The city settles', 28, '#7FA095', True)
    text(d, (45, 785), 'into blue', 28, '#7FA095', True)
    text(d, (45, 832), 'I find a quieter', 28, WHITE, True)
    text(d, (45, 870), 'way through', 28, WHITE, True)
    text(d, (45, 922), 'LIVE LYRICS · VIA YOUR SERVER', 10, '#91B9A9')
    if t > 1.25:
        radius = int(10 + ((t - 1.25) / .6) * 16)
        d.ellipse((403 - radius, 716 - radius, 403 + radius, 716 + radius), outline=MINT, width=3)
    return im


def expanded(t):
    im, d = base()
    d.rounded_rectangle((16, 76, 464, 968), radius=26, fill='#173D32')
    text(d, (38, 102), '‹', 32)
    text(d, (82, 108), 'Evening stillness', 19, WHITE, True)
    text(d, (82, 138), 'Your music library', 13, '#A7C4B8')
    text(d, (38, 192), 'Lyrics', 15, WHITE, True)
    text(d, (271, 192), 'SYNCED · TAP TO SEEK', 11, '#A7C4B8')
    index = min(4, 1 + int(t / 1.4))
    y = 260
    for i in range(max(0, index - 1), min(len(LINES), index + 3)):
        color = WHITE if i == index else '#8CB09F' if i < index else '#63927C'
        for line in wrap(d, LINES[i]):
            text(d, (40, y), line, 31, color, True)
            y += 42
        y += 25
    # Clip lower lyric rows to leave transport controls unobstructed.
    d.rectangle((25, 793, 455, 958), fill='#173D32')
    text(d, (39, 797), 'Follow lyrics', 13, MINT)
    controls(d, 838, min(.8, .38 + t * .035))
    return im


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    frames = []
    for n in range(120):
        t = n / 12
        frame = player(t) if t < 1.9 or t >= 8.8 else expanded(t - 1.9)
        frames.append(frame.quantize(colors=96, method=Image.Quantize.MEDIANCUT))
    frames[0].save(OUT / 'navify-lyrics-mockup.gif', save_all=True, append_images=frames[1:],
                   duration=80, loop=0, optimize=True, disposal=2)
    expanded(2).save(OUT / 'navify-lyrics-mockup.png')
    print('MOCKUP_READY', OUT / 'navify-lyrics-mockup.gif')


if __name__ == '__main__':
    main()
