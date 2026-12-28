"""Regenerate the desktop's icons from luna-art.webp.

Run python3 desktopApp/icons/generate.py with Pillow 10+. The art is the launcher icon's middle, as a launcher shows it
before cutting it to a shape: a rendering of the Moon (docs/third-party.md). Nothing is drawn at build time.
"""

from pathlib import Path

from PIL import Image, ImageFilter

ICONS = Path(__file__).resolve().parent
RESOURCES = ICONS.parent / "src/jvmMain/resources"
# macOS sets its icons on a grid: a tile of 824 in a square of 1024, with a soft shadow under it.
MAC_TILE = 824 / 1024


def tile(size):
    """The art of [size], cut to a rounded square whose corners start gently, as those of the systems' own icons do."""
    art = Image.open(ICONS / "luna-art.webp").convert("RGB")
    scale = 4 if size <= 512 else 2
    n = size * scale
    # A superellipse, worked out a row at a time.
    mask = Image.new("L", (n, n), 0)
    pixels = mask.load()
    for y in range(n):
        v = abs((y + 0.5) / n * 2 - 1)
        half = (1 - v ** 5) ** (1 / 5) * n / 2
        for x in range(max(0, round(n / 2 - half)), min(n, round(n / 2 + half))):
            pixels[x, y] = 255
    picture = art.resize((size, size), Image.Resampling.LANCZOS)
    if size <= 48:
        # Craters blur at this size; a little more contrast at the light's edge keeps it the Moon.
        picture = picture.filter(ImageFilter.UnsharpMask(0.8, 90, 0))
    picture.putalpha(mask.resize((size, size), Image.Resampling.LANCZOS))
    return picture


def mac(size):
    inner = round(size * MAC_TILE)
    face = tile(inner)
    at = (size - inner) // 2
    canvas = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    if size >= 128:
        shade = Image.new("L", (size, size), 0)
        shade.paste(face.getchannel("A"), (at, at + round(size * 0.010)))
        shade = shade.filter(ImageFilter.GaussianBlur(size * 0.010)).point(lambda a: round(a * 0.32))
        canvas.putalpha(shade)
    layer = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    layer.paste(face, (at, at))
    return Image.alpha_composite(canvas, layer)


def generate():
    sizes = (16, 24, 32, 48, 64, 128, 256)
    frames = {n: tile(n) for n in sizes}
    tile(512).save(ICONS / "luna.png", optimize=True)
    frames[256].save(ICONS / "luna.ico", append_images=[frames[n] for n in sizes])
    frames[256].save(RESOURCES / "luna.png", optimize=True)
    # The same squares again for screens of twice the density.
    macs = [mac(n) for n in (16, 32, 64, 128, 256, 512)]
    mac(1024).save(ICONS / "luna.icns", append_images=macs)


if __name__ == "__main__":
    generate()
