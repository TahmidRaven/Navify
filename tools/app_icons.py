"""Generate Android branding and favicon assets from the user's original image."""
import argparse
from io import BytesIO
from pathlib import Path

from PIL import Image, ImageChops

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / 'design/branding/icon-source.png'
RES = ROOT / 'app/src/main/res'


def png(image):
    output = BytesIO()
    image.save(output, format='PNG', optimize=True)
    return output.getvalue()


def assets():
    image = Image.open(SOURCE).convert('RGBA')
    assert image.size == (1024, 1024), 'Keep the original 1024x1024 source'
    result = {}
    for density, size in [('mdpi', 48), ('hdpi', 72), ('xhdpi', 96), ('xxhdpi', 144), ('xxxhdpi', 192)]:
        resized = image.resize((size, size), Image.Resampling.LANCZOS)
        for name in ['ic_launcher', 'ic_launcher_round']:
            result[RES / f'mipmap-{density}/{name}.png'] = png(resized)
    result[RES / 'drawable-nodpi/navify_logo.png'] = png(image.resize((512, 512), Image.Resampling.LANCZOS))

    # The 72dp foreground sits inside a 108dp adaptive canvas, preserving safe mask margins.
    foreground = Image.new('RGBA', (432, 432))
    foreground.alpha_composite(image.resize((288, 288), Image.Resampling.LANCZOS), (72, 72))
    result[RES / 'drawable-nodpi/ic_launcher_foreground.png'] = png(foreground)
    red, green, blue, _ = image.split()
    mask = ImageChops.darker(ImageChops.subtract(green, red), ImageChops.subtract(green, blue)).point(
        lambda difference: 255 if difference > 12 else 0)
    mark = Image.new('RGBA', image.size, 'white')
    mark.putalpha(mask)
    themed = Image.new('RGBA', (432, 432))
    themed.alpha_composite(mark.resize((288, 288), Image.Resampling.LANCZOS), (72, 72))
    result[RES / 'drawable-nodpi/ic_launcher_monochrome.png'] = png(themed)
    # Notification glyphs are alpha silhouettes; opaque backgrounds become unreadable when tinted.
    crop = mark.crop(mask.getbbox())
    for density, size in [('mdpi', 24), ('hdpi', 36), ('xhdpi', 48), ('xxhdpi', 72), ('xxxhdpi', 96)]:
        fitted = crop.copy()
        fitted.thumbnail((size, size), Image.Resampling.LANCZOS)
        glyph = Image.new('RGBA', (size, size))
        glyph.alpha_composite(fitted, ((size - fitted.width) // 2, (size - fitted.height) // 2))
        result[RES / f'drawable-{density}/ic_stat_navify.png'] = png(glyph)
    for size in [16, 32]:
        result[ROOT / f'design/branding/favicon-{size}.png'] = png(image.resize((size, size), Image.Resampling.LANCZOS))
    ico = BytesIO()
    image.save(ico, format='ICO', sizes=[(s, s) for s in [16, 24, 32, 48, 64, 128, 256]])
    result[ROOT / 'design/branding/favicon.ico'] = ico.getvalue()
    return result


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--check', action='store_true')
    args = parser.parse_args()
    outputs = assets()
    for path, data in outputs.items():
        if args.check:
            assert path.is_file() and path.read_bytes() == data, f'Stale/missing branding asset: {path.relative_to(ROOT)}'
        else:
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)
    print('APP_ICONS_VERIFIED' if args.check else 'APP_ICONS_GENERATED', len(outputs), 'assets from original artwork')


if __name__ == '__main__':
    main()
