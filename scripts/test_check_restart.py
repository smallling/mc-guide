import copy
import gzip
import json
from pathlib import Path
import tempfile
import unittest

from check_production import FARMS, summarize as production
from check_restart import CONDITIONS, compare, continuous, read_arm, summarize, validate
from test_check_production import trial, deliver

SOURCE = dict(ledger="e" * 64, save="a" * 64, last_age=744189, last_tick=744000)


def copy_rows(z=0, collect=False):
    rows = trial(not collect, days=1)[:21]
    for row in rows:
        t = row["tick"]
        row.update(day_time=t + SOURCE["last_tick"] + 51, age=t + SOURCE["last_age"] + 51,
                   collect=collect and t % 6000 == 0, stand_z=z, towers="both", idle=False)
        row["panic"]["switches"] = int(t >= 500) + int(t >= 11500)
        for name in FARMS:
            farm = row[name]
            farm["initial_alive"] = 0
            if t == 0:
                farm["initial_ids"] = []
        natural = row["natural"]
        natural.update(seen={"spider": 1}, alive=1, initial_alive=1)
    rows[0]["during_join"] = {"b" * 36: dict(tower="natural", species="spider",
                                            seen=SOURCE["last_age"] + 1, landed=0)}
    rows[0]["natural"].update(initial_ids=["b" * 36], hopper={"arrow": 19})
    deliver(rows, 0, "natural", "bone", 45)
    deliver(rows, 1, "natural", "arrow", 19)
    return rows


class RestartTest(unittest.TestCase):
    def test_pickup_and_drained_queue_are_not_new_production(self):
        for collect in (True, False):
            rows = copy_rows(collect=collect)
            self.assertEqual(validate(rows, SOURCE), 51)
            total = summarize("natural", rows)
            self.assertEqual((total["chest_in"], total["system_in"]), (19, 0))
            deliver(rows, 6, "natural", "gunpowder", 4)
            rows[-1]["natural"]["hopper"]["gunpowder"] = 2
            validate(rows, SOURCE)
            total = summarize("natural", rows)
            self.assertEqual((total["chest_in"], total["system_in"], total["system_powder"]), (23, 6, 6))

    def test_census_and_arrivals_are_separate(self):
        rows = copy_rows(-26)
        rows[-1]["natural"].update(initial_alive=0, alive=2, seen=dict(spider=1, zombie=2))
        validate(rows, SOURCE)
        total = summarize("natural", rows)
        self.assertEqual((total["initial_left"], total["new"]), (0, {"zombie": 2}))

    def test_missing_or_inconsistent_rows(self):
        with self.assertRaises(ValueError):
            validate(copy_rows()[:-1], SOURCE)
        for index, field, value in ((1, "tick", 1201), (2, "stand_z", False), (3, "age", 20),
                                    (4, "day_time", 1), (6, "collect", True), (8, "unattended", False)):
            rows = copy_rows()
            rows[index][field] = value
            with self.assertRaises(ValueError):
                validate(rows, SOURCE)
        for i, key, value in ((0, "initial_ids", []), (4, "initial_alive", 2),
                              (7, "initial_ids", []), (8, "cycles", 4), (9, "removed", {"bone": 45})):
            rows = copy_rows()
            rows[i]["natural"][key] = value
            with self.assertRaises(ValueError):
                validate(rows, SOURCE)

    def test_source_and_four_distinct_conditions_required(self):
        arms = []
        with tempfile.TemporaryDirectory() as root:
            folder = Path(root)
            (folder / "source.json").write_text(json.dumps(SOURCE))
            for position, collect in CONDITIONS:
                rows = copy_rows(position, collect)
                (folder / "restart.jsonl").write_text("".join(json.dumps(r) + "\n" for r in rows))
                arms.append(read_arm(folder))
        last = copy_rows()[0]
        last.update(age=SOURCE["last_age"], tick=SOURCE["last_tick"])
        args = (dict(sha256=SOURCE["ledger"]), last)
        self.assertEqual(len(compare(arms[::-1], *args)), 4)
        with self.assertRaises(ValueError):
            compare(arms[:3] + [arms[0]], *args)
        for mutate in (lambda a: a["source"].update(save="a" * 63 + "b"),
                       lambda a: a["census"]["natural"].update(initial_ids=["f" * 36])):
            invalid = copy.deepcopy(arms)
            mutate(invalid[2])
            with self.assertRaises(ValueError):
                compare(invalid, *args)
        last["natural"]["hopper"]["arrow"] = 20
        with self.assertRaises(ValueError):
            compare(arms, *args)
        last["natural"]["hopper"]["arrow"] = 14
        observed = compare(arms, *args)[0]["load"]["natural"]
        self.assertEqual(observed["inventory_gain"], {"arrow": 5})
        self.assertEqual(observed["common"], {"spider": 1})

    def test_uninterrupted_handover_on_same_tick(self):
        with tempfile.TemporaryDirectory() as root:
            folder = Path(root)

            def write(stem, rows):
                data = "".join(json.dumps(row) + "\n" for row in rows)
                (folder / (stem + ".jsonl")).write_text(data)

            original = trial(True, days=1)
            deliver(original, 32, "natural", "bone", 45)
            original[-1]["natural"]["hopper"] = {"arrow": 19}
            write("production", original)
            t = original[-1]["tick"]
            for name, pos in (("collect", 0), ("move", -26)):
                rows = copy_rows(pos, True)
                del rows[0]["during_join"]
                for row in rows:
                    row["day_time"] = t + row["tick"]
                    row["age"] = row["day_time"] + 10
                    if pos:
                        row["natural"].update(chest={}, slots=0, hopper={}, removed={})
                write(name, rows)
                t = rows[-1]["day_time"]
            result = continuous(folder)
            self.assertEqual(result["collect"]["towers"]["natural"]["system_in"], 0)
            ledger = folder / "production.jsonl"
            archive = folder / "production.jsonl.gz"
            archive.write_bytes(gzip.compress(ledger.read_bytes()))
            with self.assertRaisesRegex(ValueError, "exactly one"):
                continuous(folder)
            ledger.unlink()
            self.assertEqual(result, continuous(folder))
            rows[0]["age"] += 1
            write("move", rows)
            with self.assertRaisesRegex(ValueError, "Initial world time"):
                continuous(folder)
            rows[0]["age"] -= 1
            rows[0]["creeper"]["hopper"] = {"gunpowder": 1}
            write("move", rows)
            with self.assertRaisesRegex(ValueError, "Unmatched"):
                continuous(folder)

    def test_nonempty_production_start_still_rejected(self):
        rows = trial()
        deliver(rows, 0, "natural", "bone", 45)
        with self.assertRaisesRegex(ValueError, "nonempty initial state"):
            production(rows)
