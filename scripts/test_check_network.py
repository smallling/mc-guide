"""Negative controls over the exported two-player records. No Minecraft installation required."""
import json
import unittest
from pathlib import Path

from check_network import RUNS, verify, verify_bundled


DATA = Path(__file__).resolve().parents[1] / "test-data/network"


def sample(name):
    return json.loads((DATA / (name + ".json")).read_text(encoding="utf-8"))


class NetworkTest(unittest.TestCase):
    def test_workshop_isolation_and_privacy_on_each_install(self):
        for run in ("addons", "long-delay", "both"):
            for marker in ("workshop-return", "workshop-clean", "workshop-preview", "workshop-hud", "workshop-private"):
                record = json.loads((DATA / "1.0.0" / (run + ".json")).read_text(encoding="utf-8"))
                events = record["guest"]["events"]
                events.remove(next(event for event in events if event.endswith("pass=" + marker)))
                with self.assertRaises(ValueError):
                    verify(record, *RUNS[run])

    def test_each_guest_handbook_must_keep_running_online(self):
        for run in ("core", "addons"):
            for marker in ("", "before=480 after=480 ticks=13", "before=480 after=481 ticks=1"):
                with self.subTest(run=run, marker=marker):
                    record = json.loads((DATA / "beta.7" / (run + ".json")).read_text(encoding="utf-8"))
                    events = record["guest"]["events"]
                    i = next(i for i, e in enumerate(events) if e.startswith("MENU visit=1 "))
                    events[i] = "MENU visit=1 " + marker if marker else ""
                    with self.assertRaisesRegex(ValueError, "handbook clock"):
                        verify(record, *RUNS[run])

    def test_local_book_survives_an_idle_hud_but_cannot_hide_an_early_failure(self):
        for valid, eyes, age in ((True, 16, 1901), (False, 16, 1900), (False, 0, 2000)):
            with self.subTest(eyes=eyes, age=age):
                record = json.loads((DATA / "beta.7/both.json").read_text(encoding="utf-8"))
                events = record["host"]["events"]
                i = next(i for i, e in enumerate(events) if e.startswith("BOOK visit=1 "))
                events[i] = f"BOOK visit=1 eyes={eyes} hint=eyes.trace hud=idle age={age}"
                if valid:
                    verify(record, *RUNS["both"])
                else:
                    with self.assertRaises(ValueError):
                        verify(record, *RUNS["both"])

    def test_building_preview_must_not_replace_or_keep_the_personal_goal(self):
        self.assertIn("mc-guide-projects-0.4.0-beta.7.jar", verify_bundled(DATA / "beta.7"))
        for action in ("house-preview", "house-track", "house-active", "house-stop", "resume-house-goal"):
            with self.subTest(action=action):
                record = json.loads((DATA / "beta.7/addons.json").read_text(encoding="utf-8"))
                events = record["guest"]["events"]
                events.remove(next(e for e in events if e.endswith("pass=" + action)))
                with self.assertRaises(ValueError):
                    verify(record, *RUNS["addons"])

    def test_new_build_requires_both_opt_in_projects_and_private_pairs(self):
        self.assertIn("mc-guide-projects-0.4.0-beta.6.jar", verify_bundled(DATA / "beta.6"))
        for action in ("village-tools", "rail-active", "resume-route-goal", "portal-memory", "private-pair",
                       "place-brake", "powered-brake", "unpowered-brake", "resume-after-brake"):
            with self.subTest(action=action):
                record = json.loads((DATA / "beta.6/addons.json").read_text(encoding="utf-8"))
                events = record["guest"]["events"]
                events.remove(next(e for e in events if e.endswith("pass=" + action)))
                with self.assertRaises(ValueError):
                    verify(record, *RUNS["addons"])

    def test_new_projects_must_release_the_hud_after_each_pause(self):
        for action in ("rail-track", "resume-route-goal", "resume-after-brake"):
            with self.subTest(action=action):
                record = json.loads((DATA / "beta.6/addons.json").read_text(encoding="utf-8"))
                events = record["guest"]["events"]
                i = next(i for i, e in enumerate(events) if e.endswith("pass=" + action))
                events[i-1] = events[i-1].replace("build.plan", "work.rail_switch.stage")
                with self.assertRaisesRegex(ValueError, "wrong HUD"):
                    verify(record, *RUNS["addons"])

    def test_client_cannot_advance_before_host_removes_brake_power(self):
        record = json.loads((DATA / "beta.6/long-delay.json").read_text(encoding="utf-8"))
        events = record["guest"]["events"]
        i = next(i for i, e in enumerate(events) if e.endswith("pass=powered-brake"))
        events[i-1] = events[i-1].replace("block.73", "block.74")
        with self.assertRaisesRegex(ValueError, "wrong HUD"):
            verify(record, *RUNS["long-delay"])

    def test_all_profiles_use_same_build_and_complete_the_return_visit(self):
        self.assertEqual(5, len(verify_bundled(DATA)))
        for name, args in RUNS.items():
            result = verify(sample(name), *args)
            self.assertEqual(3, result["connections"])
            self.assertEqual(47 if args[0] else 33, result["host_checks"])
            self.assertEqual(14 if args[1] else 0, result["local_checks"])

    def test_rejects_missing_acknowledgment_or_coordinate_restriction(self):
        for action in ("server-stored", "no-old-death", "relative-block", "full-stacks", "no-old-trail"):
            with self.subTest(action=action):
                record = sample("addons")
                events = record["guest"]["events"]
                events.remove(next(e for e in events if e.endswith("pass=" + action)))
                with self.assertRaises(ValueError):
                    verify(record, *RUNS["addons"])

    def test_rejects_wrong_world_player_count_or_eyes(self):
        for key, old, new in (("LISTEN visit=2 ", "level=", "level=other-"),
                              (" stored ", "players=2", "players=1"),
                              (" other-player ", "eyes=16", "eyes=15")):
            with self.subTest(key=key):
                record = sample("core")
                events = record["host"]["events"]
                i = next(i for i, event in enumerate(events) if key in event)
                events[i] = events[i].replace(old, new)
                with self.assertRaises(ValueError):
                    verify(record, *RUNS["core"])

    def test_rejects_one_sided_delay_or_impossible_chest_timing(self):
        for role in ("host", "guest"):
            record = sample("long-delay")
            record[role]["events"].remove("incoming delay_ms=250")
            with self.assertRaises(ValueError):
                verify(record, *RUNS["long-delay"])
        record = sample("long-delay")
        events = record["guest"]["events"]
        i = next(i for i, line in enumerate(events) if line.startswith("chest_open_ms="))
        events[i] = "chest_open_ms=499"
        with self.assertRaises(ValueError):
            verify(record, *RUNS["long-delay"])

    def test_rejects_leaked_local_inventory_or_world_preferences(self):
        for key, old, new in (("task=death", "eyes=15", "eyes=0"), ("corner=右上", "右上", "左上")):
            record = sample("both")
            events = record["host"]["events"]
            i = next(i for i, line in enumerate(events) if key in line)
            events[i] = events[i].replace(old, new)
            with self.assertRaises(ValueError):
                verify(record, *RUNS["both"])

    def test_rejects_missing_pickups_or_an_unexpected_host_mod(self):
        record = sample("both")
        record["guest_stats_a"]["picked_up_eyes"] -= 1
        with self.assertRaises(ValueError):
            verify(record, *RUNS["both"])
        record = sample("addons")
        record["host"]["mods"].update(sample("core")["guest"]["mods"])
        with self.assertRaises(ValueError):
            verify(record, *RUNS["addons"])


class ProjectionNetworkTest(unittest.TestCase):
    def test_projection_requires_all_three_fresh_sites_and_pause_returns(self):
        for run in ("addons", "long-delay", "both"):
            for marker in ("projection-open", "projection-all", "projection-layer", "projection-pause",
                           "projection-return"):
                with self.subTest(run=run, marker=marker):
                    record = json.loads((DATA / "beta.9" / (run + ".json")).read_text(encoding="utf-8"))
                    events = record["guest"]["events"]
                    events.remove(next(line for line in events if line.endswith("pass=" + marker)))
                    with self.assertRaises(ValueError):
                        verify(record, *RUNS[run])
