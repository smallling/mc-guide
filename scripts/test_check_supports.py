"""Exercise the independent atlas checker on missing, reversed and hidden contacts."""
import runpy
import unittest
from pathlib import Path


checks = runpy.run_path(str(Path(__file__).with_name("check-supports.py")))
supports = checks["supports"]
reachable = checks["reachable"]


class ContactTest(unittest.TestCase):
    def test_face_always_points_back_toward_target(self):
        for direction, (dx, dz) in checks["OFFSETS"].items():
            column = {(5 + dx, 2, -3 + dz): "WALL"}
            for face, other in checks["OFFSETS"].items():
                with self.subTest(side=direction, face=face):
                    note = f"点{direction}侧方块的{face}面。"
                    self.assertEqual(bool(supports(note, column, 5, 2, -3)), other == (-dx, -dz))

    def test_container_requires_sneaking(self):
        placed = {(1, 0, 0): "HOPPER"}
        note = "点东侧容器的西面。"
        self.assertIsNone(supports(note, placed, 0, 0, 0))
        self.assertEqual("container side", supports("潜行" + note, placed, 0, 0, 0))

    def test_removed_or_non_solid_support_is_rejected(self):
        note = "点下方方块的顶面。"
        below = (0, 0, 0)
        self.assertTrue(supports(note, {below: "TINTED"}, 0, 1, 0))
        for part in ("WIRE", "WATER", "RAIL", "SIGN"):
            with self.subTest(part=part):
                self.assertIsNone(supports(note, {below: part}, 0, 1, 0))
        self.assertIsNone(supports(note, {}, 0, 1, 0))

    def test_cane_farm_prop_needs_clear_side_and_existing_base(self):
        note = "在北侧相邻格临时垫块，点它的南面，放好拆垫块。"
        base = {(0, 0, 0): "RAIL"}
        self.assertIsNone(supports(note, base, 0, 1, 0))
        base[0, 0, -1] = "STONE"
        self.assertEqual("side prop", supports(note, base, 0, 1, 0))
        base[0, 1, -1] = "GLASS"
        self.assertIsNone(supports(note, base, 0, 1, 0))

    def test_correct_floor_is_not_sufficient_inside_sealed_cell(self):
        note = "点下方方块的顶面。"
        cells = {(0, -1, 0): "STONE", (0, 1, 0): "STONE"}
        self.assertTrue(reachable(note, cells, 0, 0, 0, -1))
        for x, z in checks["OFFSETS"].values():
            cells[x, 0, z] = "WALL"
        self.assertTrue(supports(note, cells, 0, 0, 0))
        self.assertFalse(reachable(note, cells, 0, 0, 0, -1))


if __name__ == "__main__":
    unittest.main()
