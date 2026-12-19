"""Shared pixel-halftone background for the Android and iOS launcher artwork."""
from math import hypot

from PIL import Image, ImageColor, ImageDraw

BAYER = ((0, 8, 2, 10), (12, 4, 14, 6), (3, 11, 1, 9), (15, 7, 13, 5))


def pixel_background(size, color):
    """Paint an ordered, deliberately visible grid below the unmodified brand mark."""
    rgb = ImageColor.getrgb(color)
    bright_on_dark = sum(rgb) < 390

    def tint(amount):
        return tuple(max(0, min(255, c + amount)) for c in rgb)

    # Draw on a small logical canvas so the same pixel grid reads at launcher size.
    grid, cell = 18, 8
    logical = grid * cell
    backdrop = Image.new("RGB", (logical, logical))
    pixels = []
    for y in range(logical):
        for x in range(logical):
            distance = min(1, hypot(x / logical - 0.24, y / logical - 0.20) / 0.93)
            pixels.append(tint(3 * round(((1 - distance) * 26 - 14) / 3)))
    backdrop.putdata(pixels)
    pen = ImageDraw.Draw(backdrop)
    for row in range(grid):
        for col in range(grid):
            # Ordered squares are progressively sparser along the diagonal.
            density = max(0.06, min(0.97, 1.24 - (col + 0.90 * row) / (grid * 1.35)))
            threshold = (BAYER[row % 4][col % 4] + 0.5) / 16
            if density <= threshold:
                continue
            extent = 5 if density > 0.57 else 4
            x, y = col * cell + 1, row * cell + 1
            lift = (49 if bright_on_dark else -41) if density > 0.37 else (38 if bright_on_dark else -29)
            pen.rectangle((x, y, x + extent - 1, y + extent - 1), fill=tint(lift))
    return backdrop.resize((size, size), Image.Resampling.NEAREST)
