# Tabler icon assets

27 SVGs from **Tabler Icons 3.56.0**, licensed under MIT (see `LICENSE`).
The original 24 approved glyphs are joined by `download`, `trash` and `check`
for the offline-download feature.
Source: https://github.com/tabler/tabler-icons/tree/v3.56.0/icons
Pinned download package: `@tabler/icons@3.56.0` on jsDelivr.

`manifest.json` records the original SVG SHA-256 checksums. No SVG is downloaded
at app runtime. The original shapes are converted to native Compose ImageVectors;
outline strokes retain 2px width, round caps and round joins. Play, pause and the
selected heart use filled variants. Repeat all/off uses `repeat`; repeat one uses
`repeat-once`. The existing Navify brand mark is deliberately not replaced.

Back, logout and queue retain the app's existing RTL auto-mirroring policy;
transport and repeat icons are not mirrored.

Regenerate offline: `python tools/tabler_icons.py`.
Verify generated output and SVG hashes: `python tools/tabler_icons.py --check`.
Refetch the pinned upstream SVGs: `python tools/tabler_icons.py --download`.
The generator also bundles the MIT notice in the APK's `assets/tabler-LICENSE.txt`.
