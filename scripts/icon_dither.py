"""Launcher backgrounds using the landing’s palette and ordered dither."""
from math import cos, exp, floor, pi, sin
from random import Random

from PIL import Image

BAYER = (0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
PALETTES = {
    "red": ("#0a070a", "#1f080f", "#3d0916", "#650d1f", "#9b1129", "#cf1d36", "#f6444a", "#ff7d6f", "#ffbea7"),
    "black": ("#252a33", "#303745", "#3a4352", "#495465", "#5b687b", "#738196", "#939fb3", "#afb9c6", "#d7dfe7"),
    "blue": ("#080a14", "#0d152a", "#10254a", "#14376d", "#185096", "#226cbb", "#4494e3", "#7abcf7", "#badffa"),
    "purple": ("#0c0814", "#1a102c", "#2b164a", "#43216c", "#5e2d96", "#8139bb", "#a85ce3", "#c787f5", "#e7b9fa"),
}


SEEDS = {"red": 651, "black": 221, "blue": 904, "purple": 133}
# Never select the near-white highlight bands from the landing.
CEILINGS = {"red": 5.0, "black": 6.0, "blue": 6.0, "purple": 6.0}


def color_field(variant):
    """Seed irregular, disconnected color patches; keep them consistent across both platforms."""
    rng = Random(SEEDS[variant])
    # The two largest patches sit off-center on opposing sides of the logo.
    anchors = ((.21, .74), (.81, .29), (.71, .80), (.24, .17))
    spots = [
        (
            x + rng.uniform(-.075, .075),
            y + rng.uniform(-.08, .08),
            rng.uniform(.15, .23) if i < 2 else rng.uniform(.09, .14),
            rng.uniform(.08, .14) if i < 2 else rng.uniform(.055, .095),
            rng.uniform(0, pi),
            rng.uniform(.77, .96) if i < 2 else rng.uniform(.36, .51),
            rng.uniform(0, 2 * pi),
        )
        for i, (x, y) in enumerate(anchors)
    ]

    def intensity(u, v):
        strength = 0.0
        for x, y, width, height, angle, level, phase in spots:
            # Domain warping breaks the ellipse into an uneven outline without random pixel noise.
            dx = u - x + .048 * sin(19 * v + phase) + .026 * sin(23 * u + phase)
            dy = v - y + .043 * sin(21 * u + phase) - .023 * cos(26 * v - phase)
            major = (dx * cos(angle) + dy * sin(angle)) / width
            minor = (-dx * sin(angle) + dy * cos(angle)) / height
            strength = max(strength, level * exp(-(major * major + minor * minor)))
        return strength

    return intensity


def pixel_background(size, variant):
    colors = PALETTES[variant]
    # A low-resolution grid keeps the dither visible at app-icon sizes.
    grid = 42
    backdrop = Image.new("P", (grid, grid))
    palette = [int(channel, 16) for color in colors for channel in (color[1:3], color[3:5], color[5:7])]
    backdrop.putpalette(palette + [0] * (768 - len(palette)))
    pixels = []
    maximum = len(colors) - 1
    field = color_field(variant)
    ceiling = CEILINGS[variant]
    for y in range(grid):
        for x in range(grid):
            u = x / (grid - 1)
            v = y / (grid - 1)
            tone = .83 + (ceiling - .83) * field(u, v)
            band = floor(tone)
            threshold = (BAYER[(y & 3) * 4 + (x & 3)] + .5) / 16
            pixels.append(min(maximum, band + (tone - band > threshold)))
    backdrop.putdata(pixels)
    return backdrop.resize((size, size), Image.Resampling.NEAREST).convert("RGB")
