import csv
import gzip
import json
from pathlib import Path
import tempfile
import unittest

from check_production import DAY, FARMS, MINUTE, VILLAGES, summarize
from production_report import bundled, daily, details, export, series


def trial(unattended=False, period=600, days=3):
    """One warm-up and three measured days. The sample balance has no production by default."""
    rows = []
    for tick in range(0, (days + 1) * DAY + 1, MINUTE):
        row = dict(days=days, mirror=False, unattended=unattended, period=period,
                   tick=tick, age=tick + 10, elapsed_ms=60 * tick,
                   collect=tick > 0 and tick % 6000 == 0 and (tick <= DAY or not unattended))
        for name in FARMS:
            data = dict(chest={}, hopper={}, slots=0, removed={}, seen={}, arrived=0,
                        alive=0, oldest_ticks=0, max_age_ticks=0)
            if name in VILLAGES:
                data.update(slept=0, full_nights=0, shutter_faults=0, switches=0)
                if name == "panic":
                    data["switches"] = sum(1 for start in range(DAY, tick, DAY)
                                           for event in (500, 11500) if start + event <= tick)
            else:
                data.update(cycles=len(range(580, tick + 1, period)), wet_faults=0, dry_faults=0, lit=0)
            row[name] = data
        rows.append(row)
    return rows


def deliver(rows, i, name, item, count):
    for row in rows[i:]:
        record = row[name]
        record["chest"][item] = record["chest"].get(item, 0) + count
        record["slots"] = len(record["chest"])
        if row["collect"]:
            record["removed"] = dict(record["chest"])
            break


class ProductionTest(unittest.TestCase):
    def test_bundled_measured_runs_use_manifest_labels_and_hashes(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            manifest = {}
            for k, count in [("B", 2), ("A", 1)]:
                rows = trial()
                deliver(rows, 22, "panic", "iron_ingot", count)
                path = root / (k + ".jsonl.gz")
                path.write_bytes(gzip.compress("".join(json.dumps(r) + "\n" for r in rows).encode()))
                record, = series([path])
                manifest[k] = dict(sha256_jsonl=record["sha256"], measured_ticks=record["ticks"],
                                   measured_ms=record["elapsed_ms"])
            index = root / "manifest.json"
            index.write_text(json.dumps(manifest), encoding="utf-8")
            self.assertEqual([(r["id"], r["farms"]["panic"]["count"]) for r in bundled(root)],
                             [("A", 1), ("B", 2)])
            manifest["A"]["sha256_jsonl"] = manifest["B"]["sha256_jsonl"]
            index.write_text(json.dumps(manifest), encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "Trial A"):
                bundled(root)
            del manifest["A"]
            index.write_text(json.dumps(manifest), encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "labels"):
                bundled(root)

    def test_pickup_warmup_and_two_time_bases(self):
        rows = trial()
        deliver(rows, 20, "panic", "iron_ingot", 14)
        deliver(rows, 21, "panic", "iron_ingot", 4)
        deliver(rows, 22, "panic", "poppy", 2)
        deliver(rows, 24, "panic", "iron_ingot", 3)
        deliver(rows, 80, "panic", "iron_ingot", 5)
        rows[80]["panic"]["hopper"]["iron_ingot"] = 3
        farm = summarize(rows)["farms"]["panic"]
        self.assertEqual(farm["chest"], {"iron_ingot": 12, "poppy": 2})
        self.assertEqual(farm["daily"], [7, 0, 5])
        self.assertEqual(farm["count"], farm["per_game_hour"])
        self.assertEqual(farm["per_real_hour"], 10)
        self.assertEqual((farm["days_delivering"], farm["empty_5min"], farm["max_queued"]), (2, 10, 3))

    def test_uncollected_chest_counted_once(self):
        rows = trial(True, 1200)
        deliver(rows, 19, "creeper", "gunpowder", 51)
        deliver(rows, 25, "creeper", "gunpowder", 1)
        deliver(rows, 61, "creeper", "gunpowder", 13)
        deliver(rows, 62, "creeper", "string", 2)
        farm = summarize(rows)["farms"]["creeper"]
        self.assertEqual(farm["chest"], {"gunpowder": 14, "string": 2})
        self.assertEqual((farm["count"], farm["daily"], farm["cycles"]), (14, [1, 0, 13], 60))

    def test_report_uses_measured_minutes_and_checks_each_file(self):
        with tempfile.TemporaryDirectory() as folder:
            source = Path(folder) / "production.jsonl"
            rows = trial()
            deliver(rows, 18, "natural", "bone", 9)
            deliver(rows, 21, "natural", "bone", 4)
            deliver(rows, 26, "natural", "arrow", 2)
            source.write_text("".join(json.dumps(item) + "\n" for item in rows), encoding="utf-8")
            with self.assertRaisesRegex(ValueError, "Duplicate trial"):
                series([source, source])
            trials = series([source])
            self.assertEqual(len(trials[0]["farms"]["natural"]["minutes"]), 60)
            table = list(daily(trials))
            self.assertEqual(len(table), 12)
            self.assertEqual(table[0]["output"], 6)
            self.assertEqual(table[0]["elapsed_ms"], 60 * DAY)
            target = Path(folder) / "production.html"
            export(trials, target, target.with_suffix(".csv"))
            html = target.read_text(encoding="utf-8")
            self.assertNotIn("/*TRIALS*/[]", html)
            self.assertIn(trials[0]["sha256"], html)
            with target.with_suffix(".csv").open(encoding="utf-8") as csv_input:
                self.assertEqual(next(csv.DictReader(csv_input))["output"], "6")

    def test_archived_ledger_preserves_fingerprint_and_rejects_duplicate(self):
        with tempfile.TemporaryDirectory() as folder:
            source = Path(folder) / "A.jsonl"
            packed = Path(folder) / "A.jsonl.gz"
            source.write_text("".join(json.dumps(r) + "\n" for r in trial()), encoding="utf-8")
            packed.write_bytes(gzip.compress(source.read_bytes(), mtime=0))
            self.assertEqual(series([source]), series([packed]))
            with self.assertRaisesRegex(ValueError, "Duplicate"):
                series([source, packed])
            packed.write_bytes(packed.read_bytes()[:-4])
            with self.assertRaisesRegex(ValueError, "Truncated"):
                series([packed])

    def test_compare_fixed_offset_and_long_presence(self):
        rows = trial()
        self.assertEqual(summarize(rows)["stand_z"], 0)
        for row in rows:
            row["stand_z"] = -26
        for row in rows[20:]:
            row["natural"].update(seen={"spider": 1}, max_age_ticks=4500)
        for row in rows[20:23]:
            row["natural"].update(alive=1, oldest_ticks=2400)
        trial_report = summarize(rows)
        self.assertEqual(trial_report["stand_z"], -26)
        self.assertEqual(trial_report["farms"]["natural"]["samples_with_entity_age_2400"], 2)
        rows[-1]["stand_z"] = 0
        with self.assertRaises(ValueError):
            summarize(rows)

    def test_gunpowder_in_mixed_deliveries(self):
        rows = trial()
        deliver(rows, 19, "natural", "gunpowder", 11)
        deliver(rows, 21, "natural", "arrow", 4)
        deliver(rows, 22, "natural", "gunpowder", 3)
        deliver(rows, 23, "natural", "gunpowder", 1)
        deliver(rows, 42, "natural", "bone", 2)
        deliver(rows, 78, "natural", "gunpowder", 5)
        mixed = summarize(rows)["farms"]["natural"]
        self.assertEqual(mixed["count"], 15)
        powder = mixed["gunpowder"]
        self.assertEqual(powder["count"], 9)
        self.assertEqual(powder["daily"], [4, 0, 5])
        self.assertEqual(powder["per_real_hour"], 7.5)
        self.assertEqual((powder["first_output_min"], powder["last_output_min"], powder["empty_5min"]), (2, 58, 10))
        minute = details(rows, "natural")[2]
        self.assertEqual((minute["stored"], minute["stored_powder"]), (8, 4))

    def test_absent_tower_does_not_count_as_zero(self):
        for alone, missing in (("natural", "creeper"), ("creeper", "natural")):
            rows = trial()
            for r in rows:
                r["towers"] = alone
                del r[missing]
            self.assertEqual(set(summarize(rows)["farms"]), {alone, "panic", "social"})
            rows[2]["towers"] = "both"
            with self.assertRaisesRegex(ValueError, "Configuration changed"):
                summarize(rows)
            rows[2]["towers"] = alone
            rows[2][missing] = rows[2][alone]
            with self.assertRaisesRegex(ValueError, "Farm selection"):
                summarize(rows)
        with self.assertRaises(ValueError):
            summarize([dict(r, towers="unknown") for r in trial()])

    def test_idle_excludes_controls_and_collections(self):
        rows = trial(True)
        for r in rows:
            r["idle"] = True
            r["natural"]["cycles"] = r["creeper"]["cycles"] = 0
            r["panic"]["switches"] = 0
        deliver(rows, 21, "social", "iron_ingot", 5)
        summary = summarize(rows)
        self.assertEqual(summary["farms"]["social"]["count"], 5)
        self.assertTrue(summary["unattended"])
        for name, k in (("natural", "cycles"), ("panic", "switches"), ("creeper", "wet_faults")):
            rows[-1][name][k] = 1
            with self.assertRaises(ValueError):
                summarize(rows)
            rows[-1][name][k] = 0
        with self.assertRaisesRegex(ValueError, "idle"):
            summarize([dict(r, unattended=False) for r in rows])

    def test_old_alive_is_a_snapshot_not_a_sum(self):
        rows = trial()
        for i, r in enumerate(rows):
            r["natural"]["old_alive"] = {}
            if i > 4:
                r["natural"].update(seen={"spider": 3, "zombie": 2}, max_age_ticks=4800)
        for r in rows[5:22]:
            r["natural"].update(alive=3, old_alive={"spider": 3}, oldest_ticks=3600)
        rows[21]["natural"].update(old_alive={"spider": 2, "zombie": 1})
        rows[24]["natural"].update(alive=1, old_alive={"spider": 1}, oldest_ticks=2400)
        report = summarize(rows)["farms"]["natural"]
        self.assertEqual(report["old_alive_peak"], {"spider": 2, "zombie": 1})
        self.assertEqual(report["samples_with_entity_age_2400"], 2)
        for bad in ({"spider": 2}, {}, {"skeleton": 1}):
            rows[24]["natural"]["old_alive"] = bad
            with self.assertRaisesRegex(ValueError, "late observations"):
                summarize(rows)
        del rows[24]["natural"]["old_alive"]
        with self.assertRaisesRegex(ValueError, "observation format"):
            summarize(rows)

    def test_capacity_accounts_for_different_item_stacks(self):
        rows = trial()
        deliver(rows, 21, "natural", "bone", 65)
        deliver(rows, 21, "natural", "arrow", 30)
        with self.assertRaisesRegex(ValueError, "slot count"):
            summarize(rows)
        for r in rows[21:26]:
            r["natural"]["slots"] = 3
        self.assertEqual(summarize(rows)["farms"]["natural"]["count"], 95)

    def test_empty_day_is_data(self):
        result = summarize(trial(period=2400))
        self.assertEqual(result["farms"]["natural"]["daily"], [0, 0, 0])
        self.assertEqual(result["farms"]["natural"]["cycles"], 30)
        self.assertIsNone(result["farms"]["social"]["last_output_min"])

    def test_reject_truncation_clock_changes_and_unexpected_collection(self):
        for patch in (lambda r: r.pop(), lambda r: r[10].update(tick=0), lambda r: r[10].update(age=80),
                      lambda r: r[42].update(elapsed_ms=1), lambda r: r[-1].update(period=1200),
                      lambda r: r[17].update(collect=True), lambda r: r[20].update(unattended=True)):
            rows = trial()
            patch(rows)
            with self.assertRaises(ValueError):
                summarize(rows)

    def test_disappearing_or_unbalanced_inventory(self):
        for i in [22, 25]:
            rows = trial()
            deliver(rows, 21, "natural", "arrow", 3)
            rows[i]["natural"]["chest"]["arrow"] = 2
            with self.assertRaises(ValueError):
                summarize(rows)

    def test_invalid_controls_and_observations(self):
        for name, key, value in [("natural", "cycles", 0), ("natural", "arrived", 1),
                                 ("social", "slept", 6), ("panic", "switches", 0),
                                 ("panic", "full_nights", 1), ("creeper", "lit", -1)]:
            rows = trial()
            rows[-1][name][key] = value
            with self.assertRaises(ValueError):
                summarize(rows)


if __name__ == "__main__":
    unittest.main()
