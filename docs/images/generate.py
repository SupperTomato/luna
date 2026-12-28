#!/usr/bin/env python3
"""Draw the README's and the store's pictures from the app's own snapshots.

Run the snapshot tests, then this, with Pillow 10+ and NumPy:

    ./gradlew :shared:ui:jvmTest --tests '*SnapshotsTest*' :shared:ui:testAndroidHostTest --tests '*LunaSettingsPhoneTest*'
    ./gradlew :wearApp:testDebugUnitTest --tests '*LunaWearSnapshotsTest*'
    python3 docs/images/generate.py

Every screen shows sample data. The README's pictures come twice, `-night` and `-day`, and have no ground of their own:
GitHub shows the one that goes with the reader's theme, on its own page. The Moon is the app's (docs/third-party.md), and so
are the typefaces. A path given as an argument names another tree to take the snapshots from, or a folder of them.
"""

import random
import sys
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageEnhance, ImageFilter, ImageFont, ImageOps

ROOT = Path(__file__).resolve().parents[2]
TREE = Path(sys.argv[1]).resolve() if len(sys.argv) > 1 else ROOT
FLAT = not (TREE / "shared").is_dir()
SNAPS = TREE if FLAT else TREE / "shared/ui/build/magpie-snapshots"
WATCHES = TREE if FLAT else TREE / "wearApp/build/magpie-snapshots"
RES = ROOT / "shared/designsystem/src/androidMain/res"
DOCS = ROOT / "docs/images"
STORE = ROOT / "fastlane/metadata/android/en-US/images"

# Everything is drawn at twice its size and then brought down.
S = 2
LANCZOS = Image.Resampling.LANCZOS

NIGHT = (0, 0, 0)
MOONLIGHT, INK = (245, 234, 211), (27, 28, 32)

# The snapshots are 360dp wide at twice the density; a page is shown as far down as a phone of 880dp reaches.
PAGE_WIDTH, PAGE = 720, 1760


def ease(t):
    t = min(1.0, max(0.0, t))
    return t * t * (3 - 2 * t)


def type_(name, size):
    return ImageFont.truetype(str(RES / f"font/{name}.ttf"), round(size * S))


def rounded(size, radius):
    """A mask of a rounded square, smooth at its corners."""
    k = 3
    mask = Image.new("L", (size[0] * k, size[1] * k), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, size[0] * k - 1, size[1] * k - 1), radius * k, fill=255)
    return mask.resize(size, LANCZOS)


def shaded(size, high, low, slant=0.0):
    """[high] turning into [low], straight down or as far across as [slant] says."""
    small = Image.new("RGB", (64, 256))
    put = small.load()
    for y in range(256):
        for x in range(64):
            t = min(1.0, max(0.0, y / 255 * (1 - slant) + x / 63 * slant))
            put[x, y] = tuple(round(a + (b - a) * t) for a, b in zip(high, low))
    return small.resize(size, Image.Resampling.BICUBIC)


def snapshot(name, folder=SNAPS, page=PAGE):
    """A snapshot as far down as [page]; a page that goes on goes out softly, as it does under the app's own edges."""
    path = folder / f"{name}.png"
    if not path.exists():
        raise SystemExit(f"{path} is missing: run the snapshot tests first")
    picture = Image.open(path).convert("RGB")
    if page is None or picture.height <= page:
        return picture
    picture = picture.crop((0, 0, picture.width, page))
    fade = 150
    veil = Image.new("L", (1, page), 0)
    veil.putdata([round(255 * ease((y - (page - fade)) / (fade * 0.8))) for y in range(page)])
    return Image.composite(Image.new("RGB", picture.size, picture.getpixel((3, page - 1))), picture, veil.resize(picture.size))


def phone(screen, width):
    """[screen] in a phone [width] wide: a thin black border, held by a fine metal rim."""
    glass = screen.resize((width, round(width * screen.height / screen.width)), LANCZOS)
    border, rim = round(width * 0.020), max(2, round(width * 0.0095))
    corner, edge = round(width * 0.125), border + rim
    size = (glass.width + 2 * edge, glass.height + 2 * edge)
    body = Image.new("RGBA", size, (0, 0, 0, 0))
    body.paste(shaded(size, (206, 207, 211), (70, 71, 77), slant=0.35), (0, 0), rounded(size, corner + edge))
    inner = (size[0] - 2 * rim, size[1] - 2 * rim)
    body.paste(Image.new("RGB", inner, NIGHT), (rim, rim), rounded(inner, corner + border))
    body.paste(glass, (edge, edge), rounded(glass.size, corner))
    return body


def watch(screen, width):
    """[screen], round, in a watch [width] wide with its crown at the right."""
    glass = screen.resize((width, width), LANCZOS)
    border, rim = round(width * 0.045), round(width * 0.018)
    edge = border + rim
    crown = round(width * 0.035)
    side = width + 2 * edge
    body = Image.new("RGBA", (side + crown, side), (0, 0, 0, 0))
    metal = shaded((side, side), (188, 190, 196), (50, 51, 56), slant=0.45)
    stud = (2 * crown, round(width * 0.17))
    body.paste(metal.crop((0, 0, *stud)).point(lambda v: round(v * 0.72)), (side - crown, (side - stud[1]) // 2), rounded(stud, crown // 2))
    body.paste(metal, (0, 0), rounded((side, side), side // 2))
    inner = side - 2 * rim
    body.paste(Image.new("RGB", (inner, inner), NIGHT), (rim, rim), rounded((inner, inner), inner // 2))
    body.paste(glass, (edge, edge), rounded(glass.size, width // 2))
    return body


def words(canvas, at, text, font, ink, anchor="mm"):
    ImageDraw.Draw(canvas).text(at, text, font=font, fill=ink, anchor=anchor)


def save(canvas, path):
    path.parent.mkdir(parents=True, exist_ok=True)
    canvas.resize((canvas.width // S, canvas.height // S), LANCZOS).save(path, optimize=True)
    print(path.relative_to(ROOT), f"{canvas.width // S}x{canvas.height // S}", f"{path.stat().st_size // 1024} KB")


# limb.webp's own edge: a circle about this point, in its pixels.
LIMB_AT, LIMB_RADIUS = (824, 2020), 1900


def sky(canvas, below, seed=7):
    """A few faint stars, above [below]."""
    rng, draw = random.Random(seed), ImageDraw.Draw(canvas)
    for _ in range(90):
        x, y, light = rng.uniform(0, canvas.width), rng.uniform(0, below), rng.uniform(18, 92)
        r = rng.uniform(0.35, 0.95) * S
        draw.ellipse((x - r, y - r, x + r, y + r), fill=tuple(round(light * c / 255) for c in (255, 246, 230)))


def window(screen, width):
    """[screen] as a window on a computer: softly rounded, held by a hairline."""
    glass = screen.resize((width, round(width * screen.height / screen.width)), LANCZOS)
    rim, corner = max(2, round(width * 0.0016)), round(width * 0.014)
    size = (glass.width + 2 * rim, glass.height + 2 * rim)
    body = Image.new("RGBA", size, (0, 0, 0, 0))
    body.paste(shaded(size, (150, 151, 156), (62, 63, 69), slant=0.35), (0, 0), rounded(size, corner + rim))
    body.paste(glass, (rim, rim), rounded(glass.size, corner))
    return body


class Scene:
    """A picture without a ground, for Night or for Day, [width] by [height] as it is shown at twice its size."""

    def __init__(self, width, height, night):
        self.night = night
        self.canvas = Image.new("RGBA", (width * S, height * S), (0, 0, 0, 0))
        self.width, self.height = width, height

    def grid(self):
        """Where every pixel is, across and down."""
        y, x = np.mgrid[0:self.canvas.height, 0:self.canvas.width].astype(np.float32) / S
        return x, y

    def ends(self, reach=150):
        """1 all over, going out toward the picture's edges so that what is drawn to them doesn't stop at one."""
        x, y = self.grid()
        near = np.clip(np.minimum(np.minimum(x, self.width - x), np.minimum(y, self.height - y)) / reach, 0, 1)
        return near * near * (3 - 2 * near)

    def keep(self, much):
        """Leaves [much] (0 to 1, for every pixel) of what is drawn so far."""
        self.canvas.putalpha(Image.fromarray((np.asarray(self.canvas.getchannel("A"), np.float32) * np.clip(much, 0, 1)).astype(np.uint8)))

    def sphere(self, name, size, x, y, colour=1.0):
        """A moon or a world from the app, [size] wide about ([x], [y]), with [colour] (0 to 1) of its own colour."""
        ball = Image.open(RES / f"drawable-nodpi/{name}.webp").convert("RGBA").resize((round(size * S),) * 2, LANCZOS)
        if colour < 1:
            thick = ball.getchannel("A")
            ball = ImageEnhance.Color(ball.convert("RGB")).enhance(colour).convert("RGBA")
            ball.putalpha(thick)
        self.stand(ball, x, y - size / 2, lift=0.3)

    def dark_side(self, size, x, y):
        """The whole Moon out of the light, [size] wide about ([x], [y]), to lay a phase over by day."""
        ball = Image.open(RES / "drawable-nodpi/moon_08.webp").convert("RGBA").resize((round(size * S),) * 2, LANCZOS)
        thick = ball.getchannel("A")
        face = ImageOps.autocontrast(ball.convert("L"), cutoff=2, mask=thick.point(lambda a: 255 if a > 250 else 0))
        ball = ImageOps.colorize(face, (92, 101, 121), (158, 166, 183)).convert("RGBA")
        ball.putalpha(thick)
        self.canvas.alpha_composite(ball, (round(x * S - ball.width / 2), round(y * S - ball.height / 2)))

    def page(self, name, page=PAGE):
        for end in ("-night", "-dark") if self.night else ("-dawn", "-light"):
            if (SNAPS / f"{name}{end}.png").exists():
                return snapshot(name + end, page=page)
        raise SystemExit(f"{name} is missing: run the snapshot tests first")

    def lay(self, colour, alpha):
        """[colour] over the scene, as thick as [alpha] (0 to 1, one figure for every pixel) says."""
        layer = Image.new("RGBA", self.canvas.size, (*colour, 0))
        layer.putalpha(Image.fromarray((np.clip(alpha, 0, 1) * 255).astype(np.uint8)))
        self.canvas.alpha_composite(layer)

    def stand(self, item, middle, top, lift=1.0):
        """Puts [item] with its middle at [middle], as far over what is behind it as [lift] says.

        By day it throws a soft shadow on the page. By night only on what it stands before: a dark page shows none.
        """
        at = (round(middle * S - item.width / 2), round(top * S))
        edges = None if self.night else Image.fromarray((self.ends(56) * 255).astype(np.uint8))
        for drop, blur, dark in ((30, 34, 0.26), (6, 7, 0.16)) if not self.night else ((10, 30, 0.75),):
            shape = Image.new("L", self.canvas.size, 0)
            shape.paste(item.getchannel("A"), (at[0], at[1] + round(drop * lift * S)))
            shape = shape.filter(ImageFilter.GaussianBlur(blur * lift * S)).point(lambda a, dark=dark: round(a * dark))
            if self.night:
                shape = ImageChops.multiply(shape, self.canvas.getchannel("A"))
            else:
                # A shadow that reached the picture's edge would end there in a line.
                shape = ImageChops.multiply(shape, edges)
            layer = Image.new("RGBA", self.canvas.size, (26, 32, 48, 0) if not self.night else (0, 0, 0, 0))
            layer.putalpha(shape)
            self.canvas.alpha_composite(layer)
        self.canvas.alpha_composite(item, at)

    def save(self, name):
        path = DOCS / f"{name}-{'night' if self.night else 'day'}.webp"
        size = (self.canvas.width // S, self.canvas.height // S)
        # Brought down with its colours weighed by how thick they are, so that no edge turns dark.
        self.canvas.convert("RGBa").resize(size, LANCZOS).convert("RGBA").save(path, quality=88, alpha_quality=95, method=6)
        print(path.relative_to(ROOT), "x".join(map(str, size)), f"{path.stat().st_size // 1024} KB")


def both(name, width, height, draw):
    for night in (True, False):
        scene = Scene(width, height, night)
        draw(scene)
        scene.save(name)


class Horizon:
    """The Moon's edge across a scene, its highest point [crest] down: [glow] goes behind what stands there, [ground] before it."""

    def __init__(self, scene, crest, scale):
        self.scene = scene
        w, h = scene.canvas.size
        scale, crest = scale * S, crest * S
        radius = LIMB_RADIUS * scale
        y, self.x = np.mgrid[0:h, 0:w].astype(np.float32)
        self.out = np.hypot(self.x - w / 2, y - crest - radius) - radius
        self.body = np.clip(0.5 - self.out / S, 0, 1)
        # It goes out toward the sides and the foot, so that the picture has no edge of its own.
        along = np.clip(np.minimum(self.x, w - self.x) / (w * 0.13), 0, 1)
        self.ends = along * along * (3 - 2 * along)
        self.down = np.clip(np.clip((h - y) / (h - crest), 0, 1) * 1.5, 0, 1) ** 1.2
        limb = Image.open(RES / "drawable-nodpi/limb.webp").convert("L")
        part = (LIMB_AT[0] - w / 2 / scale, LIMB_AT[1] - LIMB_RADIUS, LIMB_AT[0] + w / 2 / scale, LIMB_AT[1] - LIMB_RADIUS + (h - crest) / scale)
        self.rock = np.zeros((h, w), np.float32)
        self.rock[crest:] = np.asarray(limb.resize((w, h - crest), LANCZOS, box=part), np.float32) / 255

    def glow(self):
        height, air = np.clip(self.out, 0, None) / S, (1 - self.body) * self.ends
        if self.scene.night:
            self.scene.lay((255, 236, 205), air * (0.30 * np.exp(-height / 26) + 0.20 * np.exp(-height / 120)))
        else:
            self.scene.lay((150, 166, 194), air * (0.16 * np.exp(-height / 40) + 0.12 * np.exp(-height / 180)))

    def ground(self):
        canvas = self.scene.canvas
        seen = np.asarray(canvas.getchannel("A"), np.float32) * (1 - self.body)
        canvas.putalpha(Image.fromarray(seen.astype(np.uint8)))
        edge = np.exp(-(np.abs(self.out) / (1.1 * S)) ** 2) * self.ends
        if self.scene.night:
            # Only the lit rock is laid down, so its shadows are as dark as the page they are on.
            dusk = 1 - 0.78 * np.clip((self.x / canvas.width - 0.40) / 0.45, 0, 1)
            self.scene.lay((255, 245, 228), self.body * self.ends * dusk * self.rock * self.down)
            self.scene.lay((255, 247, 230), edge * (0.35 + 0.65 * dusk))
        else:
            # By day the rock is light and only its shadows are laid down.
            self.scene.lay((58, 63, 76), self.body * self.ends * (0.16 + 0.74 * (1 - self.rock) ** 1.5) * self.down)
            self.scene.lay((58, 63, 76), edge * 0.8)


def hero(scene):
    """The name over the family it goes by: a computer, a phone and a watch coming up behind the Moon's edge."""
    w = scene.width
    if scene.night:
        rng, draw = random.Random(7), ImageDraw.Draw(scene.canvas)
        for _ in range(110):
            x, y, r = rng.uniform(0, w * S), rng.uniform(0, 700 * S), rng.uniform(0.5, 1.2) * S
            draw.ellipse((x - r, y - r, x + r, y + r), fill=(255, 246, 230, round(rng.uniform(26, 130))))
    moon = Horizon(scene, 790, 1.5)
    moon.glow()
    words(scene.canvas, (w / 2 * S, 206 * S), "Luna", type_("newsreader_display", 208), MOONLIGHT if scene.night else INK, "ms")
    scene.stand(window(scene.page("luna-shell-wide"), 1200 * S), w / 2, 296)
    scene.stand(phone(scene.page("luna-shell-home"), 312 * S), w / 2 + 656, 336)
    scene.stand(watch(snapshot("luna-wear-home", WATCHES, page=None), 196 * S), w / 2 - 708, 664)
    moon.ground()


# What the scenes carry on past the phone, in a snapshot's own pixels: the light along the Moon's edge in a voice chat
# (its middle and radius), and the bots' orbit (its middle, half axes and lean; SystemPlan in BotSystem.kt).
VOICE_LIGHT = (360, 1632.7, 577.6)
# How strong that light is (0 to 1) so many pixels out from its line by night; and in from it by day.
VOICE_FALL_NIGHT = ((-5, 0), (-3, 0.45), (-1, 1), (1, 0.98), (2, 0.74), (4, 0.69), (8, 0.60), (15, 0.53), (25, 0.45), (40, 0.35), (60, 0.27), (90, 0.21), (120, 0.17), (160, 0.13), (260, 0.07), (400, 0.02), (520, 0))
VOICE_FALL_DAY = ((-2, 0), (2, 0.06), (4, 0.29), (8, 0.46), (15, 0.44), (25, 0.41), (40, 0.37), (60, 0.33), (90, 0.27), (120, 0.22), (160, 0.17), (260, 0.08), (400, 0))
BOTS_ORBIT = (360, 638, 252, 188, -8)


def on_page(width, middle, top, x, y):
    """Where a snapshot's ([x], [y]) comes to in the scene, on a phone [width] wide that stands at [middle] and [top]."""
    edge = (round(width * S * 0.020) + max(2, round(width * S * 0.0095))) / S
    return middle - width / 2 + x * width / PAGE_WIDTH, top + edge + y * width / PAGE_WIDTH


def home(scene):
    """Home and Today under a month of Moons."""
    x, y = scene.grid()
    middle, low, across, up = scene.width / 2, 990, 772, 890
    off = np.abs(np.hypot((x - middle) / across, (y - low) / up) - 1) * up
    ink = MOONLIGHT if scene.night else (58, 63, 76)
    scene.lay(ink, np.exp(-(off / 0.95) ** 2) * (0.40 if scene.night else 0.50) * np.clip((low - 60 - y) / 260, 0, 1))
    for turn, phase in zip(np.radians(np.linspace(200, 340, 9)), (1, 3, 5, 7, 8, 9, 11, 13, 15)):
        at, size = (middle + across * np.cos(turn), low + up * np.sin(turn)), 128 if phase == 8 else 98
        if not scene.night:
            # On white the dark side needs a tone of its own, or a crescent looks like a full Moon.
            scene.dark_side(size, *at)
        scene.sphere(f"moon_{'' if scene.night else 'd_'}{phase:02d}", size, *at)
    scene.stand(phone(scene.page("luna-shell-home"), 440 * S), middle - 250, 350)
    scene.stand(phone(scene.page("luna-i-today-top"), 440 * S), middle + 250, 350)


def chat(scene):
    """A finished reply on a computer, and one at work on a phone."""
    scene.stand(window(scene.page("luna-shell-wide-cards"), 1300 * S), 712, 150)
    scene.stand(phone(scene.page("luna-chat-working"), 424 * S), 1470, 52)


def approve(scene):
    """What waits for the user, before the Moon in the Earth's shadow: the app's own sign for it."""
    middle, down, size = scene.width / 2, 560, 1000
    x, y = scene.grid()
    far = np.hypot(x - middle, y - down) / (size / 2)
    scene.lay((233, 120, 70), (0.36 if scene.night else 0.17) * np.clip(1 - (far - 0.92) / 0.8, 0, 1) ** 2.4 * scene.ends(170))
    scene.sphere("moon_eclipse", size, middle, down)
    scene.stand(watch(snapshot("luna-wear-ring", WATCHES, page=None), 384 * S), 322, 606)
    scene.stand(phone(scene.page("luna-voice-incoming"), 400 * S), 1438, 330)
    scene.stand(phone(scene.page("luna-chat-approval"), 490 * S), middle, 214)


def talk(scene):
    """A voice chat whose light goes on past the phone, and the watch listening and answering."""
    middle, top, wide = scene.width / 2, 52, 490
    cx, cy = on_page(wide, middle, top, *VOICE_LIGHT[:2])
    radius = VOICE_LIGHT[2] * wide / PAGE_WIDTH
    x, y = scene.grid()
    out = np.hypot(x - cx, y - cy) - radius
    lit = np.clip((cy + radius * 0.6 - y) / (radius * 1.05), 0, 1) * scene.ends(180)
    # The line itself is never thinner than the page can show, so its light is laid in the snapshot's own measure.
    out *= PAGE_WIDTH / wide
    fall = VOICE_FALL_NIGHT if scene.night else VOICE_FALL_DAY
    scene.lay((255, 241, 210) if scene.night else (88, 116, 155), np.interp(out if scene.night else -out, *zip(*fall)) * lit)
    scene.stand(phone(scene.page("luna-voice-speaking"), wide * S), middle, top)
    for name, side in (("luna-wear-voice", -1), ("luna-wear-home", 1)):
        scene.stand(watch(snapshot(name, WATCHES, page=None), 384 * S), middle + side * 580, 318)


def bots(scene):
    """The bots' orbit on the phone, with the ones further out on the page round it."""
    middle, top, wide = scene.width / 2, 64, 490
    cx, cy = on_page(wide, middle, top, *BOTS_ORBIT[:2])
    across, down = (half * wide / PAGE_WIDTH for half in BOTS_ORBIT[2:4])
    lean = np.radians(BOTS_ORBIT[4])
    x, y = scene.grid()
    u, v = (x - cx) * np.cos(lean) + (y - cy) * np.sin(lean), (y - cy) * np.cos(lean) - (x - cx) * np.sin(lean)
    ends = scene.ends(300)
    rings = (2.3, 3.45, 4.7)
    for ring in rings:
        off = np.abs(np.hypot(u / across, v / down) - ring) * (across + down) / 2
        scene.lay(MOONLIGHT if scene.night else (58, 63, 76), np.exp(-(off / 0.95) ** 2) * ends * (0.42 if scene.night else 0.62))
    for ring, turn, world, size in ((0, 203, "io", 58), (0, 27, "europa", 50), (1, 153, "titan", 84), (1, 327, "ganymede", 72),
                                    (2, 207, "callisto", 96), (2, 17, "triton", 104), (2, 126, "dione", 62), (2, 57, "iapetus", 76)):
        angle = np.radians(turn)
        a, b = across * rings[ring] * np.cos(angle), down * rings[ring] * np.sin(angle)
        scene.sphere(f"world_{world}", size, cx + a * np.cos(lean) - b * np.sin(lean), cy + a * np.sin(lean) + b * np.cos(lean), colour=0.6)
    scene.stand(phone(scene.page("luna-i-bots"), wide * S), middle, top)


def usage(scene):
    """A wall of the pages that count: each runs on past the picture's top and foot."""
    wide, gap = 412, 28
    sheets = (("quotas-phone", 5330), ("luna-hermes-insights-tall", -50), ("overview-phone", 850), ("models-phone", 1040))
    left, long = (scene.width - len(sheets) * wide - (len(sheets) - 1) * gap) / 2, round((scene.height + 40) * PAGE_WIDTH / wide)
    for i, (name, start) in enumerate(sheets):
        page = scene.page(name, page=None)
        sheet = Image.new("RGB", (PAGE_WIDTH, long), page.getpixel((3, 3)))
        sheet.paste(page, (0, -start))
        scene.stand(window(sheet, wide * S), left + i * (wide + gap) + wide / 2, -20)
    _, y = scene.grid()
    rise, fall = np.clip(y / 170, 0, 1), np.clip((scene.height - y) / 260, 0, 1)
    scene.keep(rise * rise * (3 - 2 * rise) * fall * fall * (3 - 2 * fall))


def line(name, text, font, size):
    """[text] by itself, set in the app's own type, as wide as it is."""
    face = type_(font, size)
    left, _, right, _ = face.getbbox(text, anchor="ls")
    width, height = -(-(right - left) // S // 2) * 2 + 8, round(size * 1.36 / 2) * 2
    both(name, width, height, lambda scene: words(scene.canvas, (scene.canvas.width / 2, size * 0.98 * S), text, face, MOONLIGHT if scene.night else INK, "ms"))


def key(text, first):
    """A key to press, drawn like the app's own."""
    def draw(scene):
        w, h = scene.canvas.size
        ink = MOONLIGHT if scene.night else INK
        fill = (*ink, 255) if first else (*ink, 30 if scene.night else 20)
        scene.canvas.paste(Image.new("RGBA", (w, h), fill), (0, 0), rounded((w, h), h // 2))
        if not first:
            ImageDraw.Draw(scene.canvas).rounded_rectangle((S, S, w - 1 - S, h - 1 - S), h // 2 - S, outline=(*ink, 120), width=2 * S)
        words(scene.canvas, (w / 2, h / 2 - S), text, type_("hanken_semibold", 34), ((21, 19, 15) if scene.night else (255, 255, 255)) if first else ink)
    return draw


def phases(scene):
    """From new to full and back, for the foot of the page."""
    w, h = scene.canvas.size
    for i in range(16):
        moon = Image.open(RES / f"drawable-nodpi/moon_{'' if scene.night else 'd_'}{i:02d}.webp").convert("RGBA").resize((56 * S, 56 * S), LANCZOS)
        scene.canvas.alpha_composite(moon, (round((i + 0.5) * w / 16 - moon.width / 2), (h - moon.height) // 2))


def banner():
    """The store's banner: the name, and the Moon it goes by."""
    canvas = Image.new("RGB", (1024 * S, 500 * S), NIGHT)
    sky(canvas, canvas.height, seed=11)
    moon = Image.open(RES / "drawable-nodpi/moon_11.webp").convert("RGBA").resize((640 * S, 640 * S), LANCZOS)
    tint = ImageChops.multiply(moon.convert("RGB"), Image.new("RGB", moon.size, (255, 244, 222)))
    at = (494 * S, -70 * S)
    halo = Image.new("L", (canvas.width // 8, canvas.height // 8), 0)
    ImageDraw.Draw(halo).ellipse([v / 8 for v in (at[0], at[1], at[0] + moon.width, at[1] + moon.height)], fill=255)
    halo = halo.filter(ImageFilter.GaussianBlur(11 * S)).point(lambda a: round(a * 0.17)).resize(canvas.size, Image.Resampling.BICUBIC)
    canvas = Image.composite(Image.new("RGB", canvas.size, (196, 180, 150)), canvas, halo)
    canvas.paste(tint, at, moon.getchannel("A"))
    words(canvas, (70 * S, 256 * S), "Luna", type_("newsreader_display", 150), MOONLIGHT, "ls")
    words(canvas, (76 * S, 312 * S), "Your own Hermes Agent,", type_("hanken_regular", 32), (222, 214, 197), "ls")
    words(canvas, (76 * S, 354 * S), "by moonlight", type_("hanken_regular", 32), (222, 214, 197), "ls")
    save(canvas, STORE / "featureGraphic.png")


def store():
    banner()
    Image.open(ROOT / "desktopApp/icons/luna-art.webp").convert("RGB").resize((512, 512), LANCZOS).save(STORE / "icon.png", optimize=True)
    shots = (("1_home", "luna-shell-home-night"), ("2_chat", "luna-chat-night"), ("3_cards", "luna-chat-cards-dawn"), ("4_talk", "luna-voice-speaking-night"),
             ("5_today", "luna-i-today-top-dawn"), ("6_inbox", "luna-i-inbox-night"), ("7_magpie", "overview-phone-dark"), ("8_settings", "luna-settings-phone-dawn"))
    for name, page in shots:
        path = STORE / f"phoneScreenshots/{name}.png"
        snapshot(page).save(path, optimize=True)
        print(path.relative_to(ROOT), f"{path.stat().st_size // 1024} KB")


if __name__ == "__main__":
    both("hero", 1760, 1020, hero)
    both("home", 1760, 1542, home)
    both("chat", 1760, 1204, chat)
    both("approve", 1760, 1532, approve)
    both("talk", 1760, 1370, talk)
    both("bots", 1760, 1382, bots)
    both("usage", 1760, 1160, usage)
    line("line", "Your own Hermes Agent, by moonlight", "newsreader_italic", 72)
    for title in ("Home", "Chat", "Approvals", "Talk", "Bots", "Usage"):
        line(f"title-{title.lower()}", title, "newsreader_display", 112)
    both("key-download", 460, 104, key("Download for Android", True))
    both("key-build", 376, 104, key("Build it yourself", False))
    both("phases", 1200, 72, phases)
    if not FLAT:
        store()
