"""Static adaptation of the hero in landing/src/DitherGradient.svelte for launcher icons."""
from math import cos, exp, floor, sin

from PIL import Image

BAYER = (0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
PALETTES = {
    "red": ("#0a070a", "#1f080f", "#3d0916", "#650d1f", "#9b1129", "#cf1d36", "#f6444a", "#ff7d6f", "#ffbea7"),
    "black": ("#252a33", "#303745", "#3a4352", "#495465", "#5b687b", "#738196", "#939fb3", "#afb9c6", "#d7dfe7"),
    "blue": ("#080a14", "#0d152a", "#10254a", "#14376d", "#185096", "#226cbb", "#4494e3", "#7abcf7", "#badffa"),
    "purple": ("#0c0814", "#1a102c", "#2b164a", "#43216c", "#5e2d96", "#8139bb", "#a85ce3", "#c787f5", "#e7b9fa"),
}


def hero_intensity(u, v):
    """The landing's two bands and right-side beam, composed for a square at rest."""
    swell = sin(.8)
    wave = .79 + .18 * sin(u * 5.3 + .35) + .058 * sin(u * 13 + 1.8)
    wave2 = .61 + .22 * sin(u * 4.9 + 1.23 - .23 * swell)
    thickness = .073 + .027 * cos(u * 5.4 + .5)
    spill = .58 + .62 * (2 * u - 1) ** 2
    column = .20 * exp(-((u - .76) ** 2) * 63)
    ribbon = exp(-(((v - wave) / thickness) ** 2))
    halo = .27 * exp(-(((v - wave2) / .16) ** 2))
    beam = column * exp(-(((v - .21) / .47) ** 2))
    return (ribbon * .88 + halo) * spill + beam


def pixel_background(size, variant):
    colors = PALETTES[variant]
    # The square framing brings the original hero's lower ribbon into the safe crop.
    grid = 42
    backdrop = Image.new("P", (grid, grid))
    palette = [int(channel, 16) for color in colors for channel in (color[1:3], color[3:5], color[5:7])]
    backdrop.putpalette(palette + [0] * (768 - len(palette)))
    pixels = []
    maximum = len(colors) - 1
    for y in range(grid):
        for x in range(grid):
            u = x / (grid - 1)
            v = y / (grid - 1)
            mapped_v = .04 + .88 * v + .14 * (u - .5)
            tone = min(maximum, (.105 + .89 * hero_intensity(u, mapped_v)) * maximum)
            band = floor(tone)
            threshold = (BAYER[(y & 3) * 4 + (x & 3)] + .5) / 16
            pixels.append(min(maximum, band + (tone - band > threshold)))
    backdrop.putdata(pixels)
    return backdrop.resize((size, size), Image.Resampling.NEAREST).convert("RGB")
