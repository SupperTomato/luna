"""Run with python3 desktopApp/icons/test_icons.py (requires Pillow)."""

import unittest
import xml.etree.ElementTree as ET
from pathlib import Path

ICONS = Path(__file__).resolve().parent
RESOURCES = ICONS.parent / "src/jvmMain/resources"
ROOT = ICONS.parent.parent
ANDROID = "{http://schemas.android.com/apk/res/android}"


class LunaIconTest(unittest.TestCase):
    def test_one_glyph_across_platforms(self):
        def paths(filename):
            return [path.attrib["d"] for path in ET.parse(RESOURCES / filename).iter("{http://www.w3.org/2000/svg}path")]

        glyph = paths("luna-tray.svg")
        self.assertEqual(len(glyph), 2)
        self.assertEqual(paths("luna-tray-mono.svg"), glyph)
        compose = ROOT / "shared/designsystem/src/commonMain/kotlin/dev/hermeskotlin/designsystem/LunaMark.kt"
        source = compose.read_text(encoding="utf-8")
        for path in glyph:
            self.assertIn(path, source)
        for app, name in (
            ("androidApp", "ic_launcher_monochrome"),
            ("androidApp", "ic_notification"),
            ("wearApp", "ic_launcher_monochrome"),
            ("wearApp", "ic_luna_moon"),
        ):
            with self.subTest(app=app, icon=name):
                xml = ET.parse(ROOT / app / f"src/main/res/drawable/{name}.xml")
                self.assertEqual([p.attrib[ANDROID + "pathData"] for p in xml.iter("path")], glyph)

    def test_every_launcher_icon_has_its_own_moon(self):
        res = ROOT / "androidApp/src/main/res"
        moons = set()
        for icon in (res / "mipmap-anydpi").glob("ic_launcher*.xml"):
            layers = {e.tag: e.get(ANDROID + "drawable").removeprefix("@drawable/") for e in ET.parse(icon).getroot()}
            self.assertEqual(layers["monochrome"], "ic_launcher_monochrome", icon.name)
            self.assertTrue((res / f"drawable/{layers['background']}.xml").is_file(), icon.name)
            self.assertTrue((res / f"drawable-nodpi/{layers['foreground']}.webp").is_file(), icon.name)
            moons.add(layers["foreground"])
        # The round one is the default again.
        self.assertEqual(len(moons), len(list((res / "mipmap-anydpi").glob("ic_launcher*.xml"))) - 1)

    def test_the_desktop_tile_is_the_moon_at_every_size(self):
        from PIL import Image

        for ext in ("png", "ico", "icns"):
            with self.subTest(ext=ext), Image.open(ICONS / f"luna.{ext}") as opened:
                tile = opened.convert("RGBA")
                self.assertEqual(tile.getpixel((0, 0))[3], 0, "the corners are clear")
                small = tile.resize((32, 32), Image.Resampling.LANCZOS)
                lit = sum(small.getpixel((11, 18))[:3]) / 3
                dark = sum(small.getpixel((23, 11))[:3]) / 3
                self.assertGreater(lit, 140, "the lit side")
                self.assertLess(dark, 110, "the dark side")
                self.assertGreater(dark, 24, "the dark side is still to be seen")


if __name__ == "__main__":
    unittest.main()
