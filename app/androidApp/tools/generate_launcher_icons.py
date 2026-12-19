#!/usr/bin/env python3
"""Rebuild the Android launcher alternates from the existing Basadrito artwork (Pillow)."""
from colorsys import hsv_to_rgb, rgb_to_hsv
from pathlib import Path
import sys

from PIL import Image, ImageDraw, ImageOps

app = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(app.parents[1] / "scripts"))
from icon_dither import pixel_background

res = app / "src/main/res"
desktop = app.parent / "desktopApp/src/main/resources"
designs = {
    "black": ("basadrito.png", "#576174", None),
    "red": ("basadrito-red.png", "#662D39", None),
    "blue": ("basadrito-red.png", "#284764", 211),
    "purple": ("basadrito-red.png", "#4E3C69", 269),
}


def jewel(filename, hue):
    source = Image.open(desktop / filename).convert("RGBA")
    if hue is not None:
        def recolor(pixel):
            r, g, b, a = pixel
            old_hue, sat, value = rgb_to_hsv(r / 255, g / 255, b / 255)
            if min(old_hue, 1 - old_hue) > 0.13 or sat < 0.18:
                return pixel
            rgb = hsv_to_rgb(hue / 360, sat, min(value * 1.12, 1))
            return (*[round(c * 255) for c in rgb], a)

        pixels = source.get_flattened_data() if hasattr(source, "get_flattened_data") else source.getdata()
        source.putdata([recolor(pixel) for pixel in pixels])
    return source.crop(source.getbbox())


layers = res / "drawable-nodpi"
layers.mkdir(exist_ok=True)
for color, (filename, background, hue) in designs.items():
    mark = jewel(filename, hue)
    adaptive = Image.new("RGBA", (432, 432))
    # 208 px of 432 px stays inside Android's guaranteed 66 of 108 dp safe zone.
    fit = ImageOps.contain(mark, (208, 208), Image.Resampling.LANCZOS)
    adaptive.alpha_composite(fit, ((432 - fit.width) // 2, (432 - fit.height) // 2))
    adaptive.save(layers / f"ic_launcher_{color}_foreground.png", optimize=True)

    pixel_background(216, background).save(layers / f"ic_launcher_{color}_background.png", optimize=True)
    legacy = pixel_background(192, background).convert("RGBA")
    mask = Image.new("L", (192, 192))
    ImageDraw.Draw(mask).rounded_rectangle((5, 5, 186, 186), radius=44, fill=255)
    legacy.putalpha(mask)
    fit = ImageOps.contain(mark, (124, 124), Image.Resampling.LANCZOS)
    legacy.alpha_composite(fit, ((192 - fit.width) // 2, (192 - fit.height) // 2))
    # The legacy art is density-independent; the launcher scales it as needed.
    legacy.save(layers / f"ic_launcher_{color}_legacy.png", optimize=True)

    (res / "mipmap-anydpi-v26" / f"ic_launcher_{color}.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        f'    <background android:drawable="@drawable/ic_launcher_{color}_background" />\n'
        f'    <foreground android:drawable="@drawable/ic_launcher_{color}_foreground" />\n'
        '    <monochrome android:drawable="@mipmap/ic_launcher_monochrome" />\n'
        '</adaptive-icon>\n',
        encoding="utf-8",
    )

aliases = '<?xml version="1.0" encoding="utf-8"?>\n<resources>\n'
for color in designs:
    aliases += (
        f'    <item type="mipmap" name="ic_launcher_{color}">@drawable/ic_launcher_{color}_legacy</item>\n'
    )
(res / "values" / "launcher_alternates.xml").write_text(aliases + "</resources>\n", encoding="utf-8")
