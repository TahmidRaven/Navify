# Navify app branding

`icon-source.png` is the user's original 1024×1024 image, moved unchanged from
their Downloads folder on 2026-12-19. Preserve it as the source of truth.

Regenerate/check assets with Pillow installed:

```text
python tools/app_icons.py
python tools/app_icons.py --check
```

Outputs include density-specific legacy/round launcher icons, a safe-inset adaptive
foreground on black, Android 13+ themed monochrome artwork, white-alpha notification
icons and the in-app login logo. Monochrome variants use the colored mark only,
not the white circle/black square, so Android tinting keeps the mark recognizable.

`favicon.ico` and `favicon-{16,32}.png` are also retained for repository/web preview
use. Navify itself is a native Android app and has no runtime browser favicon.
Transport/action icons remain the existing Tabler set.
