"""Writes the wallpaper the glass theme is shown on, as an asset both the app and the sheet use.

Refraction is invisible on a flat ground. This is the stand-in the reference renderer draws and
the app's own preview harness loads, so the sheet and the CI render are the same picture on the
same ground and can be compared. On the phone the theme uses the user's own wallpaper; this file
is what a machine without a wallpaper can look at.
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from glass_material import detail_wallpaper  # noqa: E402

OUT = 'app/src/main/assets/wallpapers/detail.png'

if __name__ == '__main__':
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    detail_wallpaper(720, 1600).convert('RGB').save(OUT, optimize=True)
    print('wrote', OUT)
