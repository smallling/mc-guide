"""Exercise the tour generator without shipping the game's raw screenshots."""
import json
from pathlib import Path
import struct
import tempfile
import unittest

import export_tour as tour


class TourTest(unittest.TestCase):
    @staticmethod
    def atlas():
        return {"tile": {"ROOF": 8}, "drawings": [
            {"id": "cottage", "steps": [[0, 0, 0, 8]] * 277}
        ]}

    def test_hud_and_captions_use_one_based_steps(self):
        events = ["HOMEFIELD picked roof turns=1 step=214", "HOMEFIELD advanced step=215"]
        chapters = tour.captions(events, self.atlas())
        images = {p["id"]: p for g in chapters for p in g["images"]}
        self.assertEqual(len(images), 25)
        self.assertTrue(tour.INTERACTIONS | tour.CONTROLS <= images.keys())
        self.assertIn("第 215 步", images["upside-down"]["text"])
        self.assertIn("第 216 步", images["corrected"]["text"])

    def test_rejects_skipped_steps_or_a_different_atlas(self):
        events = ["HOMEFIELD picked roof turns=1 step=194", "HOMEFIELD advanced step=195"]
        atlas = self.atlas()
        with self.assertRaisesRegex(ValueError, "next step"):
            tour.captions([events[0], "HOMEFIELD advanced step=196"], atlas)
        atlas["tile"]["ROOF"] = 9
        with self.assertRaisesRegex(ValueError, "Roof step"):
            tour.captions(events, atlas)
        atlas = self.atlas()
        atlas["drawings"][0]["steps"].pop()
        with self.assertRaisesRegex(ValueError, "Outdated"):
            tour.captions(events, atlas)

    def test_only_named_full_size_png_files_in_the_trial_are_allowed(self):
        with tempfile.TemporaryDirectory() as tmp:
            folder = Path(tmp)
            dest = folder / "captures"
            dest.mkdir()
            with self.assertRaisesRegex(ValueError, "capture name"):
                tour.screenshot(folder, "../other")
            (dest / "growth.png").write_bytes(b"\x89PNG\r\n\x1a\n" + bytes(8) + struct.pack(">II", 960, 720))
            with self.assertRaisesRegex(ValueError, "full-size"):
                tour.screenshot(folder, "growth")
            (dest / "books.png").write_text("not a picture", encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "expected a PNG"):
                tour.screenshot(folder, "books")

    def test_rejects_unfinished_or_mixed_builds(self):
        with tempfile.TemporaryDirectory() as tmp:
            folder = Path(tmp) / "guide-smoke"
            (folder / "mods").mkdir(parents=True)
            (folder / "mods.json").write_text(json.dumps({}), encoding="utf-8")
            (folder / "test.log").write_text("MCGUIDE HOME captured harbor\n", encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "different JARs"):
                tour.trial(folder, "homes", {tour.CORE: "a" * 64})
            with self.assertRaisesRegex(ValueError, "unfinished trial"):
                tour.trial(folder, "homes", {})


if __name__ == "__main__":
    unittest.main()
