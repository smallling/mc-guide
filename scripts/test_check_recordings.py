"""Checks for accidental sample swaps and archive assembly errors in the offline replay."""
import hashlib
import tempfile
import unittest
from pathlib import Path
from zipfile import ZipFile

import production_report
import recovery_report
from check_recordings import CORE, PROJECTS, QUESTIONS, check_trial, profile, verify_players, verify_reports
from test_recovery_report import fixtures


class RecordingTest(unittest.TestCase):
    def test_reports_follow_records_and_optional_charts_travel_as_a_pair(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            fixtures(root)
            trials = production_report.series([root / "production/C.jsonl.gz"])
            recovery = recovery_report.data(root)
            docs = root / "docs"
            recovery_report.export(recovery, docs)
            production_report.export(trials, docs / "production.html", docs / "production.csv")
            verify_reports(docs, trials, recovery)
            for name in ("production.csv", "recovery.csv", "production.html", "recovery.html"):
                path = docs / name
                initial = path.read_bytes()
                path.write_bytes(initial + b"stale")
                with self.subTest(name=name), self.assertRaisesRegex(ValueError, name):
                    verify_reports(docs, trials, recovery)
                self.assertEqual(path.read_bytes(), initial + b"stale")
                path.write_bytes(initial)
            (docs / "recovery.html").unlink()
            with self.assertRaisesRegex(ValueError, "Missing report"):
                verify_reports(docs, trials, recovery)
            (docs / "production.html").unlink()
            verify_reports(docs, trials, recovery)

    def test_idle_and_unattended_are_distinct_even_with_the_same_distance(self):
        summary = dict(profile("H"), ticks=720000, sha256="a" * 64, elapsed_ms=36000000)
        record = dict(measured_ticks=720000, measured_ms=36000000, sha256_jsonl="a" * 64,
                      **{"pass": "MCGUIDE PRODUCTION PASS days=30"})
        check_trial("H", summary, record, profile("H"))
        for field, value in (("idle", True), ("unattended", False), ("stand_z", 0), ("towers", "natural"),
                             ("sha256", "b" * 64), ("ticks", 719999), ("elapsed_ms", 35999999)):
            with self.subTest(change=field), self.assertRaises(ValueError):
                check_trial("H", {**summary, field: value}, record, profile("H"))

    def test_rejects_replaced_or_extra_player_mods(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            (root / "core").mkdir()
            (root / "optional").mkdir()
            hashes = {}
            for name in (CORE, PROJECTS, QUESTIONS):
                group = "core" if name == CORE else "optional"
                path = root / group / name
                with ZipFile(path, "w") as jar:
                    jar.writestr("fabric.mod.json", name)
                hashes[name] = hashlib.sha256(path.read_bytes()).hexdigest()
            verify_players(root, hashes)
            with self.assertRaises(ValueError):
                verify_players(root, {**hashes, PROJECTS: hashes[QUESTIONS]})
            projects = root / "optional" / PROJECTS
            for entry, reason in [("assets/minecraft/textures/block/test.png", "game resources"),
                                  ("net/minecraft/A.class", "game resources"),
                                  ("app/WorkshopLineWatch.class", "test classes"),
                                  ("app/BlueprintArchive.class", "test classes"),
                                  ("app/PlanOverlays$Scene.class", "test classes")]:
                with self.subTest(entry=entry):
                    with ZipFile(projects, "w") as jar:
                        jar.writestr(entry, "test")
                    hashes[PROJECTS] = hashlib.sha256(projects.read_bytes()).hexdigest()
                    with self.assertRaisesRegex(ValueError, reason):
                        verify_players(root, hashes)
            (root / "optional/test-driver.jar").touch()
            with self.assertRaises(ValueError):
                verify_players(root, hashes)

    def test_remapping_cannot_keep_a_deleted_renderer(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            libs = root / "build/libs"
            libs.mkdir(parents=True)
            hashes = {}
            for name in (CORE, PROJECTS, QUESTIONS):
                file = libs / name
                with ZipFile(file, "w") as jar:
                    jar.writestr("mod/Active.class", "remapped")
                hashes[name] = hashlib.sha256(file.read_bytes()).hexdigest()
            named = root / "build/devlibs" / PROJECTS.replace(".jar", "-named.jar")
            named.parent.mkdir(parents=True)
            with ZipFile(named, "w") as jar:
                jar.writestr("mod/Active.class", "source")
            verify_players(root, hashes, build=True)
            with ZipFile(libs / PROJECTS, "a") as jar:
                jar.writestr("mod/OldRenderer.class", "deleted")
            hashes[PROJECTS] = hashlib.sha256((libs / PROJECTS).read_bytes()).hexdigest()
            with self.assertRaisesRegex(ValueError, "remapping"):
                verify_players(root, hashes, build=True)
