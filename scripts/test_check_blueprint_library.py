"""Check the independent comparison helpers without requiring external readers or game assets."""
import unittest

from check_blueprint_library import normalized, varints


class BlueprintFormatTest(unittest.TestCase):
    def test_sponge_palette_indices_use_unsigned_varints_in_a_signed_byte_array(self):
        raw = [0, 1, 127, -128, 1, -1, 1, -1, 63]
        self.assertEqual(list(varints(raw)), [0, 1, 127, 128, 255, 8191])
        for bad in [[-1], [-128] * 5 + [1], [13, 0, -4]]:
            with self.subTest(raw=bad), self.assertRaises(ValueError):
                list(varints(bad))

    def test_compare_every_property_without_depending_on_property_order(self):
        expected = normalized("minecraft:hopper[facing=west,enabled=true]")
        self.assertEqual(expected, normalized("minecraft:hopper[enabled=true,facing=west]"))
        for key in ("hopper", "hopper[enabled=true,facing=north]", "hopper[enabled=false,facing=west]"):
            self.assertNotEqual(expected, normalized("minecraft:" + key))
        for bad in ("non_vanilla:hopper", "minecraft:hopper[enabled=true", "hopper"):
            with self.subTest(key=bad), self.assertRaises(ValueError):
                normalized(bad)
