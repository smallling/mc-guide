"""Regression tests for the eye throw, frame and return checks, using the fields written by CampaignAudit."""
import hashlib
import runpy
import unittest
from pathlib import Path


campaign = runpy.run_path(str(Path(__file__).with_name("check-campaign.py")))
observed_eye_launch = campaign["observed_eye_launch"]
observed_frame_fill = campaign["observed_frame_fill"]
quiet_return = campaign["quiet_return"]


def event(tick, hint="-", eyes=14, dimension="overworld", deaths=0, advancements=""):
    return dict(tick=str(tick), hint=hint, eyes=str(eyes), dimension=dimension,
                deaths=str(deaths), advancements=advancements)


class PearlTest(unittest.TestCase):
    def setUp(self):
        self.check = campaign["pearl_evidence"]
        self.pearls = dict(event(1, eyes=0, advancements="[TRADED]"), pearls="16")
        self.eyes = dict(event(2, eyes=16, advancements="[TRADED]"), pearls="0")
        self.trades = {"minecraft:custom": {"minecraft:traded_with_villager": 24}}
        self.progress = {"minecraft:adventure/trade": {"done": True}}

    def test_direct_trade_needs_no_drop(self):
        rows = [self.pearls, self.eyes]
        self.assertTrue(self.check(rows, self.trades, self.progress))
        self.assertTrue(self.check(rows, {"minecraft:picked_up": {"minecraft:ender_pearl": 1}}, {}))

    def test_cannot_use_trade_alone_or_pearls_after_crafting(self):
        for rows in [[self.eyes], [self.eyes, self.pearls], [dict(self.pearls, advancements="[]"), self.eyes]]:
            self.assertFalse(self.check(rows, self.trades, self.progress))
        self.assertFalse(self.check([self.pearls], {}, self.progress))
        self.assertFalse(self.check([self.pearls], self.trades, {}))


class ResumeTest(unittest.TestCase):
    def setUp(self):
        self.check = campaign["check_resumes"]
        self.marker = ("# resume reason=cloud-restart afterInput=75 lastChangeTick=500 "
                       "deaths=2 lastChangeAge=504 loadedAge=552 commitment=verified")
        self.trace = ["# empty inventory", "500\t504\toverworld\t2", self.marker, "501\t552\toverworld\t2"]

    def test_unchanged_uninterrupted_runs(self):
        self.assertEqual(self.check([], False), [])
        self.assertEqual(self.check(["# empty inventory", "# credits"], True), [])

    def test_recovery_uses_the_last_recorded_tick_and_non_decreasing_world_time(self):
        self.assertEqual(self.check(self.trace, True), [75])
        with self.assertRaises(SystemExit):
            self.check(self.trace, False)
        for field in ("afterInput=75", "lastChangeTick=500", "deaths=2", "lastChangeAge=504",
                      "loadedAge=552", "commitment=verified"):
            trace = list(self.trace)
            trace[2] = trace[2].replace(field, field.split("=")[0] + "=0")
            with self.subTest(field=field), self.assertRaises(SystemExit):
                self.check(trace, True)

    def test_no_gaps_during_eye_or_credit_checks(self):
        for prior in ("# credits", "123\tx\teyes.trace\ty", "124\tx\teyes.fill\ty"):
            with self.subTest(prior=prior), self.assertRaises(SystemExit):
                self.check([prior] + self.trace, True)
        with self.assertRaises(SystemExit):
            self.check(self.trace[:-1], True)


class CheckpointTest(unittest.TestCase):
    def setUp(self):
        self.rows = [event(0, hint, dimension=dimension)
                     for dimension, hints in campaign["STAGES"] for hint in hints]

    def test_revisits_keep_the_next_valid_step(self):
        self.rows.insert(0, event(0, "craft.shield"))
        self.rows.insert(4, event(0, "recover.choose"))
        ordered = campaign["checkpoints"](self.rows)
        self.assertEqual(len(ordered), 26)
        self.assertEqual(ordered[-1]["hint"], "done.DRAGON")

    def test_out_of_order_or_wrong_dimension_is_not_a_checkpoint(self):
        self.rows[1], self.rows[2] = self.rows[2], self.rows[1]
        with self.assertRaisesRegex(SystemExit, "stone.gather"):
            campaign["checkpoints"](self.rows)
        self.rows[1], self.rows[2] = self.rows[2], self.rows[1]
        self.rows[-1]["dimension"] = "overworld"
        with self.assertRaisesRegex(SystemExit, "done.DRAGON in the_end"):
            campaign["checkpoints"](self.rows)


class CampaignSeedTest(unittest.TestCase):
    name = "mcguide-survival-trial"
    rules = "survival easy structures=true cheats=false bonusChest=false"

    def trace(self, seed):
        digest = hashlib.sha256(f"{self.name}\n{seed}".encode()).hexdigest()
        return [f"# {self.name} random-sha256={digest} {self.rules}", "# credits",
                f"# reveal seed={seed}", "# MCGUIDE CAMPAIGN PASS deaths=0 tick=100"]

    def test_signed_seed_boundaries(self):
        for seed in (-(1 << 63), -1, 0, (1 << 63) - 1):
            campaign["check_settings"](self.trace(seed), self.name, True)

    def test_commitment_binds_a_specific_run_even_if_the_whole_trace_is_swapped(self):
        saved = hashlib.sha256(f"{self.name}\n-5".encode()).hexdigest()
        campaign["check_settings"](self.trace(-5), self.name, True, saved)
        with self.assertRaisesRegex(SystemExit, "recorded at launch"):
            campaign["check_settings"](self.trace(7), self.name, True, saved)
        with self.assertRaisesRegex(SystemExit, "requires --random-seed"):
            campaign["check_settings"]([f"# {self.name} seed=3125476 {self.rules}"], self.name, False, saved)

    def test_reject_invalid_or_substituted_seed(self):
        for seed in (1 << 63, -(1 << 63) - 1, "01", "-0", "x", "+2"):
            with self.assertRaises(SystemExit):
                campaign["check_settings"](self.trace(seed), self.name, True)
        changed = self.trace(12)
        changed[-2] = "# reveal seed=13"
        with self.assertRaises(SystemExit):
            campaign["check_settings"](changed, self.name, True)

    def test_require_reveal_at_the_end_and_matching_save(self):
        rows = self.trace(-20)
        for other in (rows[:-1], rows[:-2] + rows[-1:], rows[:1] + rows[-2:-1] + rows[1:],
                      [rows[0], rows[2], rows[1], rows[3]], [rows[0].replace("easy", "hard")] + rows[1:],
                      [rows[0].replace(self.name, "other")] + rows[1:]):
            with self.assertRaises(SystemExit):
                campaign["check_settings"](other, "other" if "other" in other[0] else self.name, True)

    def test_modes_cannot_substitute_for_each_other(self):
        fixed = [f"# {self.name} seed=3125476 {self.rules}"]
        campaign["check_settings"](fixed, self.name, False)
        with self.assertRaises(SystemExit):
            campaign["check_settings"](fixed, self.name, True)
        with self.assertRaises(SystemExit):
            campaign["check_settings"](self.trace(3125476), self.name, False)


class ReturnTest(unittest.TestCase):
    def setUp(self):
        self.arrival = event(100, advancements="END, DRAGON")

    def test_requires_sixty_quiet_ticks_including_arrival(self):
        self.assertFalse(quiet_return([], 159))
        self.assertFalse(quiet_return([self.arrival], 158))
        self.assertTrue(quiet_return([self.arrival], 159))

    def test_a_new_hint_restarts_the_quiet_period(self):
        rows = [self.arrival, event(133, "danger.fire", advancements="END, DRAGON"),
                event(142, advancements="END, DRAGON")]
        self.assertFalse(quiet_return(rows, 200))
        self.assertTrue(quiet_return(rows, 201))

    def test_quiet_inventory_change_does_not_restart_it(self):
        rows = [self.arrival, event(148, eyes=13, advancements="END, DRAGON")]
        self.assertFalse(quiet_return(rows, 147))
        self.assertTrue(quiet_return(rows, 159))

    def test_cannot_count_other_dimensions_deaths_or_missing_dragon(self):
        for change in (dict(deaths=1), dict(dimension="the_end"), dict(advancements="END")):
            with self.subTest(change=change):
                rows = [self.arrival, event(134, **{"advancements": "END, DRAGON", **change})]
                self.assertFalse(quiet_return(rows, 159))


class LaunchTest(unittest.TestCase):
    def setUp(self):
        self.trace = event(10, "eyes.trace")
        self.quiet = event(100)
        self.drop = event(103, eyes=13)
        self.follow = event(109, "eyes.follow", 13)

    def test_launch_when_the_search_hint_is_auto_hidden(self):
        self.assertTrue(observed_eye_launch([self.trace, self.quiet, self.drop, self.follow], True))

    def test_same_tick_and_time_limit(self):
        for delay in (0, 3, 6, 20, 21):
            with self.subTest(delay=delay):
                rows = [self.trace, self.quiet]
                if delay:
                    rows.append(self.drop)
                rows.append(event(103 + delay, "eyes.follow", 13))
                self.assertEqual(observed_eye_launch(rows, True), delay <= 20)

    def test_requires_search_and_exactly_one_eye_consumed(self):
        self.assertFalse(observed_eye_launch([self.quiet, self.drop, self.follow], True))
        for count in (12, 14, 15):
            with self.subTest(count=count):
                rows = [self.trace, event(103, eyes=count), event(109, "eyes.follow", count)]
                self.assertFalse(observed_eye_launch(rows, True))

    def test_no_matching_across_changed_context_or_counts(self):
        for change in (dict(dimension="the_nether"), dict(advancements="STRONGHOLD"),
                       dict(deaths=1), dict(eyes=12), dict(eyes=15)):
            with self.subTest(change=change):
                interruption = event(104, **{"eyes": 13, **change})
                rows = [self.trace, self.drop, interruption, self.follow]
                self.assertFalse(observed_eye_launch(rows, True))

    def test_recovered_eye_can_be_thrown_again(self):
        rows = [self.trace, self.drop, event(104, eyes=14), self.follow]
        self.assertTrue(observed_eye_launch(rows, True))

    def test_rejects_inventory_loss_on_death(self):
        loss = [event(103, eyes=13, deaths=1), event(109, "eyes.follow", 13, deaths=1)]
        self.assertFalse(observed_eye_launch([self.trace, *loss], True))
        self.assertFalse(observed_eye_launch([self.trace, event(100, deaths=1), *loss], True))
        self.assertTrue(observed_eye_launch([self.trace, event(100, "eyes.trace", deaths=1), *loss], True))

    def test_legacy_trace_requires_a_visible_search_hint_before_consumption(self):
        self.assertTrue(observed_eye_launch([self.trace, self.drop], False))
        self.assertFalse(observed_eye_launch([self.trace, self.drop], True))
        self.assertFalse(observed_eye_launch([self.trace, self.quiet, self.drop], False))


class FrameTest(unittest.TestCase):
    def setUp(self):
        self.rows = [
            dict(event(10, "eyes.fill", 3), action="将末影之眼放入剩余 2 个空槽"),
            dict(event(13, "eyes.fill", 2), action="将末影之眼放入剩余 2 个空槽"),
            dict(event(18, "eyes.fill", 2), action="将末影之眼放入剩余 1 个空槽"),
            event(40, "eyes.verify", 1),
            event(60, "end.prepare", 1),
        ]
        for row in self.rows:
            row["advancements"] = "STRONGHOLD"

    def test_every_slot_confirmed_with_a_spare_eye(self):
        self.assertTrue(observed_frame_fill(self.rows, 2))
        self.assertFalse(observed_frame_fill(self.rows, 1))

    def test_cannot_skip_slots_confirmation_or_active_portal(self):
        for index in (0, 2, 3, 4):
            with self.subTest(index=index):
                rows = self.rows.copy()
                rows.pop(index)
                self.assertFalse(observed_frame_fill(rows, 2))

    def test_re_registration_cannot_repair_a_failed_single_count_trial(self):
        # The third playthrough lost its count after the very first insertion.
        for hint in ("stronghold.room", "eyes.trace", "stronghold.known"):
            with self.subTest(hint=hint):
                rows = self.rows.copy()
                rows.insert(2, dict(rows[1], tick="15", hint=hint))
                self.assertFalse(observed_frame_fill(rows, 2))

    def test_danger_or_silence_may_hide_a_count_without_replacing_it(self):
        rows = self.rows.copy()
        rows.insert(2, dict(rows[1], tick="15", hint="danger.hurt"))
        rows.insert(3, dict(rows[1], tick="16", hint="-"))
        self.assertTrue(observed_frame_fill(rows, 2))

    def test_no_replenishing_or_unobserved_batch_loss_during_the_trial(self):
        for count in ("4", "1"):
            with self.subTest(count=count):
                rows = self.rows.copy()
                rows[1] = dict(rows[1], eyes=count)
                self.assertFalse(observed_frame_fill(rows, 2))

    def test_inventory_and_context_must_match(self):
        for change in (dict(eyes="3"), dict(deaths="1"), dict(dimension="the_end")):
            with self.subTest(change=change):
                rows = self.rows.copy()
                rows[2] = dict(rows[2], **change)
                self.assertFalse(observed_frame_fill(rows, 2))


if __name__ == "__main__":
    unittest.main()
