"""The catalog must be traceable to complete client captures, with usable local shopping lists."""
import base64
import copy
import json
import struct
import tempfile
import unittest
from pathlib import Path

from check_routes import CORE, DRIVER, PROJECTS, QUESTIONS, VERSION
from check_workshop import UI, validate, verify_guide
from export_workshop import photo


class WorkshopExportTest(unittest.TestCase):
    def setUp(self):
        self.row = dict(id="lesson-add", title="半加器", family="第 7 级", description="两位相加", check="试 4 次",
                        width=9, height=3, depth=7, steps=20, blocks=19, components=18, zones=[],
                        observations=["00 → 00", "10 → 01", "01 → 01", "11 → 10"],
                        supplies=[dict(key="redstone", label="红石粉", count=3, hint="用铁镐挖")])
        self.sizes = {"lesson-add": 19}

    def test_accepts_matching_data(self):
        validate([self.row], self.sizes)

    def test_rejects_missing_or_wrong_scene(self):
        for field, wrong in [("id", "art-keep"), ("steps", 18), ("blocks", 20), ("height", 193), ("width", 0),
                             ("components", 20), ("depth", True), ("supplies", []), ("check", ""),
                             ("zones", ["missing"]), ("observations", []), ("title", "   "), ("family", None)]:
            with self.subTest(field=field), self.assertRaises(ValueError):
                validate([{**self.row, field: wrong}], self.sizes)
        with self.assertRaises(ValueError):
            validate([self.row, self.row], self.sizes)

    def test_rejects_unusable_materials(self):
        for field, wrong in [("key", "../test"), ("label", ""), ("count", -3), ("count", "3"), ("hint", "")]:
            row = copy.deepcopy(self.row)
            row["supplies"][0][field] = wrong
            with self.subTest(field=field), self.assertRaises(ValueError):
                validate([row], self.sizes)
        self.row["supplies"] *= 2
        with self.assertRaises(ValueError):
            validate([self.row], self.sizes)

    def test_guide_checks_local_frames_and_mod_identity(self):
        # Structural fixtures. Actual frame decoding is exercised on the exported document.
        hashes = {jar: "a" * 64 for jar in (CORE, DRIVER, PROJECTS, QUESTIONS)}
        photos = {}
        for key in [*UI, "lesson-add", "lesson-add-a", "lesson-add-b"]:
            body = key.encode() + bytes(10_000)
            if key in UI:
                prefix = "data:image/png;base64,"
                raw = (b"\x89PNG\r\n\x1a\n" + bytes(8) + struct.pack(">II", 1440, 936)
                       + body + b"IEND\xaeB\x60\x82")
            else:
                prefix = "data:image/jpeg;base64,"
                raw = b"\xff\xd8" + body + b"\xff\xd9"
            photos[key] = prefix + base64.b64encode(raw).decode()

        def run(mods=hashes, pictures=photos, version=VERSION):
            payload = json.dumps(dict(version=version, mods=mods, entries=[self.row], photos=pictures))
            verify_guide('<script id="dataset" type="application/json">' + payload + "</script>", self.sizes, hashes)

        run()
        for args in (dict(mods={**hashes, PROJECTS: "b" * 64}),
                     dict(pictures={**photos, "lesson-add-a": photos["lesson-add-b"]}),
                     dict(pictures={k: v for k, v in photos.items() if k != "rate"}),
                     dict(pictures={**photos, "plan": "https://example.org/non-local.png"}),
                     dict(version="old")):
            with self.assertRaises(ValueError):
                run(**args)

    def test_photo_rejects_paths_links_and_truncation(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            (root / "captures").mkdir()
            file = root / "captures/art-keep.jpg"
            file.write_bytes(b"\xff\xd8" + b"0" * 10001)
            with self.assertRaises(ValueError):
                photo(root, "art-keep")
            with self.assertRaises(ValueError):
                photo(root, "../other")
            (root / "captures/link.jpg").symlink_to(file)
            with self.assertRaises(ValueError):
                photo(root, "link")
