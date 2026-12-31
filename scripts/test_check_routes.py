"""Tamper checks for the new, optional engineering trials."""
import unittest

import check_routes as routes


class RouteTrialTest(unittest.TestCase):
    def test_recorded_players_and_guides_agree(self):
        records = routes.bundled()
        routes.verify(records)
        with self.assertRaises(ValueError):
            routes.verify(records, {routes.CORE: "b" * 64})

    def test_one_batch_requires_the_same_test_driver(self):
        records = routes.bundled()
        records["field"]["mods"][routes.DRIVER] = "b" * 64
        with self.assertRaisesRegex(ValueError, "changed " + routes.DRIVER):
            routes.verify(records)

    def test_minimal_installation_omits_questions_but_preserves_field_help(self):
        records = routes.bundled()
        records["minimal"]["mods"] = records["field"]["mods"]
        with self.assertRaisesRegex(ValueError, "minimal: components"):
            routes.verify(records)
        records = routes.bundled()
        records["minimal"]["events"][0] += " changed"
        with self.assertRaisesRegex(ValueError, "Field hints changed"):
            routes.verify(records)

    def test_wrong_catalog_rotation_or_step_count(self):
        for old, new in (("rotation=0", "rotation=1"), ("placements=234", "placements=233")):
            records = routes.bundled()
            events = records["order"]["events"]
            index = next(i for i, line in enumerate(events) if line.startswith("ORDER BUILD rail_station rotation=0"))
            self.assertIn(old, events[index])
            events[index] = events[index].replace(old, new)
            with self.assertRaises(ValueError):
                routes.verify(records)

    def test_browse_must_preserve_the_whole_suggestion(self):
        records = routes.bundled()
        events = records["browse"]["events"]
        index = next(i for i, line in enumerate(events) if line.startswith("TRACE Step[id=craft.ender_eye,"))
        events[index] = events[index].replace("action=", "action=changed ")
        with self.assertRaises(ValueError):
            routes.verify(records)

    def test_missing_play_checks_cannot_be_hidden_by_pass_markers(self):
        for case, text in (("transit", "turn=1"), ("village", "patient recovered after"),
                           ("field", "pending work.rail_station"), ("field", "pending work.trade_hall"),
                           ("village", "assigned farmer"), ("handbook", "15 绿宝石"), ("field", "转向")):
            with self.subTest(case=case, text=text):
                records = routes.bundled()
                events = records[case]["events"]
                events.remove(next(line for line in events if text in line))
                with self.assertRaises(ValueError):
                    routes.verify(records)


if __name__ == "__main__":
    unittest.main()
