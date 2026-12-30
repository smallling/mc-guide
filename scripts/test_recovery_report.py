import csv
import gzip
import hashlib
import json
from pathlib import Path
import tempfile
import unittest

from check_production import DAY
from check_restart import ARMS, CONDITIONS, bundled
from recovery_report import data, export
from test_check_production import trial, deliver
from test_check_restart import SOURCE, copy_rows


def fixtures(root):
    """Construct two distinct test balances. Keep them out of the measured directories."""
    record = root / "recovery"
    manifest = {"files": {}}

    def write(path, content):
        if not isinstance(content, bytes):
            content = ("".join(json.dumps(r) + "\n" for r in content) if isinstance(content, list)
                       else json.dumps(content)).encode()
        path.parent.mkdir(parents=True, exist_ok=True)
        if path.suffix == ".gz":
            content = gzip.compress(content, mtime=0)
        path.write_bytes(content)
        if path.is_relative_to(record):
            manifest["files"][path.relative_to(record).as_posix()] = hashlib.sha256(content).hexdigest()

    original = trial(True, days=30)
    for row in original:
        row["age"] = SOURCE["last_age"] - SOURCE["last_tick"] + row["tick"]
    deliver(original, 32, "natural", "bone", 45)
    original[-1]["natural"]["hopper"] = {"arrow": 19}
    for field, name in (("source", root / "production/C.jsonl.gz"),
                        ("continuous", record / "continuous/production.jsonl.gz")):
        raw = "".join(json.dumps(r) + "\n" for r in original).encode()
        write(name, raw)
        manifest[field] = hashlib.sha256(raw).hexdigest()
        original[-1]["elapsed_ms"] += 1

    for arm, (z, clear) in zip(ARMS, CONDITIONS):
        rows = copy_rows(z, clear)
        if z:
            deliver(rows, 10, "creeper", "gunpowder", 6)
        write(record / arm / "source.json", dict(SOURCE, ledger=manifest["source"]))
        write(record / arm / "restart.jsonl", rows)

    for day, stem in enumerate(("collect", "move")):
        rows = copy_rows(-26 * day, True)
        del rows[0]["during_join"]
        for row in rows:
            row["age"] = SOURCE["last_age"] + DAY * day + row["tick"]
            row["day_time"] = SOURCE["last_tick"] + DAY * day + row["tick"]
            if day:
                row["natural"].update(chest={}, slots=0, removed={}, hopper={})
        deliver(rows, 12, "natural", "bone", 5)
        write(record / "continuous" / (stem + ".jsonl"), rows)
    (record / "manifest.json").write_text(json.dumps(manifest))


class RecoveryReportTest(unittest.TestCase):
    def test_verified_package_distinguishes_drained_hopper_and_new_input(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            fixtures(root)
            report = data(root)
            farm = report["continuous"]["collect"]["towers"]["natural"]
            self.assertEqual((farm["first_pickup"], farm["chest_in"], farm["system_in"]), (45, 24, 5))
            self.assertEqual(farm["minutes"][0]["chest_in"], 19)
            self.assertEqual(farm["minutes"][0]["system_in"], 0)
            self.assertEqual(farm["minutes"][11]["system_in"], 5)
            export(report, root / "out")
            with (root / "out/recovery.csv").open(encoding="utf-8", newline="") as stream:
                records = list(csv.DictReader(stream))
            self.assertEqual(len(records), 240)
            self.assertEqual(sum(int(r["system_powder"]) for r in records), 12)
            html = (root / "out/recovery.html").read_text(encoding="utf-8")
            self.assertIn(report["source"], html)
            self.assertNotIn("/*EXPERIMENT*/", html)

    def test_six_interventions_need_two_distinct_baselines_and_original_files(self):
        with tempfile.TemporaryDirectory() as folder:
            root = Path(folder)
            fixtures(root)
            target = root / "recovery/manifest.json"
            original = json.loads(target.read_text())
            for invalid in (dict(original, source=original["continuous"]), dict(original, files={})):
                target.write_text(json.dumps(invalid))
                with self.assertRaises(ValueError):
                    bundled(root)
            target.write_text(json.dumps(original))
            (root / "recovery/near/restart.jsonl").write_text("")
            with self.assertRaisesRegex(ValueError, "Checksum mismatch"):
                bundled(root)
