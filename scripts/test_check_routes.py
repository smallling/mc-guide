"""Tamper checks for the new, optional engineering trials."""
import unittest

import check_routes as routes


class RouteTrialTest(unittest.TestCase):
    def test_historical_materials_are_not_workshop_evidence(self):
        old = routes.bundled(routes.PREVIOUS / "beta.9", version="0.4.0-beta.9")
        routes.verify(old, version="0.4.0-beta.9")
        with self.assertRaises(ValueError):
            routes.verify(old)

    def test_workshop_requires_all_steps_and_distinct_visible_scenes(self):
        for case in ("workshop", "survey", "workshopui", "workshopkit", "structures", "gallery3", "motion", "linewatch"):
            records = routes.bundled()
            records[case]["events"].pop(0)
            with self.assertRaises(ValueError):
                routes.verify(records)
        for case in ("gallery3", "motion"):
            for duplicate in (True, False):
                records = routes.bundled()
                events = records[case]["events"]
                events[0] = events[1] if duplicate else events[0].split("visible=")[0] + "visible=0"
                with self.assertRaises(ValueError):
                    routes.verify(records)

    def test_manual_close_and_resume_are_required(self):
        for old, bad in [("accepted=manual", "accepted=auto"), ("restored=1", "restored=0")]:
            records = routes.bundled()
            rows = records["survey"]["events"]
            self.assertIn(old, rows[-2])
            rows[-2] = rows[-2].replace(old, bad)
            with self.assertRaisesRegex(ValueError, "Workshop survey"):
                routes.verify(records)

    def test_production_needs_server_and_meter_agreement(self):
        for key, change in [("minute=4", "minute=3"), ("gaps=0", "gaps=1"), ("rate=", "rate=99"),
                            ("net=", "net=99"), ("samples=", "samples=0 "), ("ms=", "ms=0 ")]:
            rows = list(routes.bundled()["linewatch"]["events"])
            n = next(i for i, row in enumerate(rows) if key in row)
            rows[n] = rows[n].replace(key, change)
            with self.subTest(key=key), self.assertRaises(ValueError):
                routes.check_linewatch(rows)

    def test_historical_batch_is_independent_of_the_new_pack(self):
        previous = routes.bundled(routes.PREVIOUS, version="0.4.0-beta.6")
        routes.verify(previous, version="0.4.0-beta.6")
        with self.assertRaises(ValueError):
            routes.verify(previous)

    def test_previous_homes_are_verified_with_their_original_driver(self):
        old = routes.bundled(routes.PREVIOUS / "beta.7", version="0.4.0-beta.7")
        routes.verify(old, version="0.4.0-beta.7")
        with self.assertRaises(ValueError):
            routes.verify(old)

    def test_previous_diagrams_are_checked_with_the_previous_driver(self):
        old = routes.bundled(routes.PREVIOUS / "beta.8", version="0.4.0-beta.8")
        routes.verify(old, version="0.4.0-beta.8")
        with self.assertRaises(ValueError):
            routes.verify(old)

    def test_texture_comparisons_require_each_built_scene_and_consistent_samples(self):
        for change in ("cells=53432", "tiles=99", "states=274", "alpha=204", "close=", "error=", "samples="):
            with self.subTest(change=change):
                records = routes.bundled()
                events = records["overlays"]["events"]
                i = next(i for i, line in enumerate(events) if change in line)
                events[i] = events[i].replace(change, change.split("=")[0] + "=9999999")
                with self.assertRaises(ValueError):
                    routes.verify(records)
        records = routes.bundled()
        events = records["overlays"]["events"]
        events.remove(next(line for line in events if "material cottage" in line))
        with self.assertRaises(ValueError):
            routes.verify(records)

    def test_projection_needs_a_real_placement_and_an_unobstructed_view(self):
        for case in ("projection", "projectionkit"):
            for change in ("pending=1", "blocked=1", "hudHidden=1", "stock=main+offhand", "restored=1",
                           "textures=vanilla", "reload=1", "opacity=3", "survey=toggle",
                           "handbook=build.plan", "after=cancel+pause"):
                with self.subTest(case=case, change=change):
                    records = routes.bundled()
                    events = records[case]["events"]
                    i = next(i for i, line in enumerate(events) if change in line)
                    events[i] = events[i].replace(change, "missing")
                    with self.assertRaisesRegex(ValueError, "[Pp]rojection"):
                        routes.verify(records)

    def test_every_overlay_must_change_the_rendered_view(self):
        for invalid in ("", "OVERLAYS frame natural turn=0 sampled=0", "OVERLAYS frame unknown turn=0 sampled=700"):
            records = routes.bundled()
            records["overlays"]["events"][1] = invalid
            with self.assertRaisesRegex(ValueError, "overlay"):
                routes.verify(records)

    def test_homes_require_in_world_use_and_a_real_placement(self):
        for case, fragment in (("homes", "hydrated="), ("homes", "accessible="), ("homes", "boatMoves="),
                               ("homes", "active=15"), ("homes", "climbable="), ("homes", "spent=0"),
                               ("homefield", "preview windmill"), ("homefield", "wrong-direction"),
                               ("homefield", "upside-down"), ("homefield", "pending"), ("homekit", "advanced")):
            with self.subTest(case=case, fragment=fragment):
                records = routes.bundled()
                events = records[case]["events"]
                events.remove(next(line for line in events if fragment in line))
                with self.assertRaises(ValueError):
                    routes.verify(records)

    def test_home_handoff_advances_only_one_cell_and_works_without_questions(self):
        records = routes.bundled()
        for case in ("homefield", "homekit"):
            records[case]["events"][-2] = "HOMEFIELD advanced step=999"
        with self.assertRaisesRegex(ValueError, "stair"):
            routes.verify(records)
        records = routes.bundled()
        records["homekit"]["mods"] = records["homefield"]["mods"]
        with self.assertRaisesRegex(ValueError, "homekit: components"):
            routes.verify(records)
        records = routes.bundled()
        records["homekit"]["events"][0] += " modified"
        with self.assertRaisesRegex(ValueError, "without questions"):
            routes.verify(records)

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
