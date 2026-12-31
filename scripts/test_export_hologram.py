"""Keep the offline projection tutorial tied to the intended captures."""
import json
import unittest
from unittest.mock import patch

import export_hologram as guide


class HologramGuideTest(unittest.TestCase):
    def setUp(self):
        self.chapters = json.loads((guide.HERE / "hologram.json").read_text(encoding="utf-8"))
        self.folders = {"projection": "controls", "overlays": "models"}

    @patch.object(guide, "screenshot", side_effect=lambda source, name: source)
    def test_comparison_comes_from_the_same_run(self, read):
        photos = guide.collect(self.chapters, self.folders)
        self.assertEqual(len(photos), 40)
        self.assertEqual(read.call_count, 40)
        for home in guide.HOMES:
            self.assertEqual(photos[home + "-simple"], "models")
            self.assertEqual(photos[home + "-built"], "models")
        for name in ("off", "error", "layer"):
            self.assertEqual(photos[name], "controls")
        for name in ("rail_station", "trade_hall", *guide.HOMES):
            self.assertEqual(photos[name], "models")

    @patch.object(guide, "screenshot")
    def test_rejects_files_outside_the_named_set_and_wrong_trials(self, read):
        for bad in ("../username", "bill", "01-spawn", "test.log"):
            self.chapters[0]["shots"][0][0] = bad
            with self.assertRaisesRegex(ValueError, "Unexpected"):
                guide.collect(self.chapters, self.folders)
        read.assert_not_called()

    @patch.object(guide, "screenshot")
    def test_missing_or_duplicate_shot_fails(self, read):
        shots = self.chapters[-1]["shots"]
        shots.pop()
        with self.assertRaisesRegex(ValueError, "Incomplete"):
            guide.collect(self.chapters, self.folders)
        shots.append(shots[-1])
        with self.assertRaisesRegex(ValueError, "duplicate"):
            guide.collect(self.chapters, self.folders)
