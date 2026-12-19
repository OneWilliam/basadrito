"""Regenerate iOS app icon sets and Compose previews from the project's brand assets.

Run from the repository root with Python and Pillow. Android uses native adaptive
layers; these PNGs are the flat variants, without an iOS mask baked in.
"""
from colorsys import hsv_to_rgb, rgb_to_hsv
from pathlib import Path
import json

from PIL import Image, ImageOps

from icon_dither import pixel_background

DESKTOP = Path("app/desktopApp/src/main/resources")
CATALOG = Path("app/iosApp/iosApp/Assets.xcassets")
PREVIEWS = Path("app/shared/src/commonMain/composeResources/drawable")


def jewel(name, hue_shift):
    asset = "basadrito.png" if name == "Black" else "basadrito-red.png"
    source = Image.open(DESKTOP / asset).convert("RGBA")
    if hue_shift:
        pixels = []
        samples = source.get_flattened_data() if hasattr(source, "get_flattened_data") else source.getdata()
        for r, g, b, a in samples:
            h, s, v = rgb_to_hsv(r / 255, g / 255, b / 255)
            if a and s > 0.2:
                r, g, b = (round(c * 255) for c in hsv_to_rgb((h + hue_shift) % 1, s, v))
            pixels.append((r, g, b, a))
        source.putdata(pixels)
    return source


def render(name, hue_shift):
    mark = jewel(name, hue_shift)
    mark = ImageOps.contain(mark.crop(mark.getbbox()), (670, 670), Image.Resampling.LANCZOS)
    icon = pixel_background(1024, name.lower())
    icon.paste(mark, ((1024 - mark.width) // 2, (1008 - mark.height) // 2), mark)
    folder = CATALOG / ("AppIcon.appiconset" if name == "Red" else f"AppIcon{name}.appiconset")
    folder.mkdir(exist_ok=True)
    icon.save(folder / "app-icon-1024.png", optimize=True)
    metadata = {
        "images": [{"filename": "app-icon-1024.png", "idiom": "universal",
                    "platform": "ios", "size": "1024x1024"}],
        "info": {"author": "xcode", "version": 1},
    }
    (folder / "Contents.json").write_text(json.dumps(metadata, indent=2) + "\n")
    icon.resize((72, 72), Image.Resampling.LANCZOS).save(
        PREVIEWS / f"app_icon_{name.lower()}.png", optimize=True
    )


def render_launch_mark(icon):
    """Use the default red artwork for the fixed, native iOS launch screen."""
    folder = CATALOG / "LaunchMark.imageset"
    folder.mkdir(exist_ok=True)
    images = []
    for scale in (1, 2, 3):
        filename = f"launch-mark@{scale}x.png"
        # Keep the intrinsic size at 96 pt on every device.
        icon.resize((96 * scale, 96 * scale), Image.Resampling.LANCZOS).save(
            folder / filename, optimize=True
        )
        images.append({"filename": filename, "idiom": "universal", "scale": f"{scale}x"})
    metadata = {"images": images, "info": {"author": "xcode", "version": 1}}
    (folder / "Contents.json").write_text(json.dumps(metadata, indent=2) + "\n")


for variant in [
    ("Black", 0),
    ("Red", 0),
    ("Blue", 0.61),
    ("Purple", 0.76),
]:
    render(*variant)

render_launch_mark(Image.open(CATALOG / "AppIcon.appiconset" / "app-icon-1024.png"))
