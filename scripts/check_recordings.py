"""Check current player artifacts separately from earlier survival, farm and engineering trials."""
import argparse
import contextlib
import hashlib
import io
import json
import runpy
import tempfile
from pathlib import Path
from zipfile import BadZipFile, ZipFile

import check_network
import check_routes
import check_workshop
import production_report
import recovery_report
from check_production import read_trial


ROOT = Path(__file__).resolve().parents[1]
VERSION = check_routes.VERSION
FARM_CORE = "mc-guide-0.4.0-beta.5.jar"
FARM_PROJECTS = "mc-guide-projects-0.4.0-beta.5.jar"
CORE = f"mc-guide-{VERSION}.jar"
PROJECTS = f"mc-guide-projects-{VERSION}.jar"
QUESTIONS = f"mc-guide-questions-{VERSION}.jar"
PLAYER_JARS = {"core": (CORE,), "optional": (PROJECTS, QUESTIONS)}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def profile(label):
    """Check conditions independently of the chart and file names."""
    return dict(days=30 if label in ("C", "H") else 15,
                period=1200 if label in ("D", "E") else 600,
                mirror=label in ("B", "E", "G"),
                stand_z=-26 if label in ("F", "G", "H", "K", "L", "N") else 0,
                towers="natural" if label in ("I", "K") else "creeper" if label in ("J", "L") else "both",
                idle=label in ("M", "N"), unattended=label in ("C", "H", "M", "N"))


def check_trial(label, summary, record, expected):
    for key, value in expected.items():
        require(summary[key] == value, f"{label}: wrong {key}")
    require(record["sha256_jsonl"] == summary["sha256"]
            and record["measured_ticks"] == summary["ticks"]
            and record["measured_ms"] == summary["elapsed_ms"], f"{label}: ledger and manifest differ")
    require(record["pass"] == f'MCGUIDE PRODUCTION PASS days={summary["days"]}', f"{label}: completion marker")


def verify_players(root, digests, *, build=False):
    for group, names in PLAYER_JARS.items():
        folder = root / "build/libs" if build else root / group
        if not build:
            require({p.name for p in folder.glob("*.jar")} == set(names), f"Unexpected JAR list in {folder}")
        for name in names:
            path = folder / name
            require(hashlib.sha256(path.read_bytes()).hexdigest() == digests[name],
                    f"{name}: differs from the multiplayer test")
            if name == PROJECTS:
                # Models and textures come from the running game. The comparison
                # rig and its world-building helpers belong only in the test JAR.
                try:
                    with ZipFile(path) as jar:
                        if build:
                            named = root / "build/devlibs" / name.replace(".jar", "-named.jar")
                            with ZipFile(named) as source:
                                require({p for p in jar.namelist() if p.endswith(".class")} ==
                                        {p for p in source.namelist() if p.endswith(".class")},
                                        "Project classes changed during remapping")
                        require(not any(entry.startswith(("assets/minecraft/", "net/minecraft/"))
                                        for entry in jar.namelist()), "Bundled game resources")
                        require(not any(Path(entry).stem.split("$")[0] in
                                        {"PlanTextures", "PlanOverlays", "PlanProjection", "PlanFixture", "Harbor",
                                         "PlanWorkshop", "WorkshopStructures", "WorkshopField", "WorkshopVisit",
                                         "WorkshopGallery", "LessonBench", "DistrictBench", "DrawingChecks",
                                         "WorkshopLineWatch", "PlacementChecks", "BlueprintArchive"}
                                        for entry in jar.namelist() if entry.endswith(".class")),
                                "Blueprint test classes in player mod")
                except BadZipFile as error:
                    raise ValueError(f"Invalid JAR {name}") from error


def verify_reports(docs, trials, recovery):
    """Check the actual tables and optional interactive reports without overwriting any of them."""
    files = ["production.csv", "recovery.csv"]
    charts = ["production.html", "recovery.html"]
    if any((docs / name).exists() for name in charts):
        files.extend(charts)
    with tempfile.TemporaryDirectory() as tmp:
        fresh = Path(tmp)
        production_report.export(trials, fresh / "production.html", fresh / "production.csv")
        recovery_report.export(recovery, fresh)
        for name in files:
            require((docs / name).is_file(), f"Missing report: {name}")
            require((fresh / name).read_text(encoding="utf-8") == (docs / name).read_text(encoding="utf-8"),
                    f"{name} differs from the recorded measurements")
    return files


def verify_farms(data, network, candidate):
    folder = data / "production"
    records = json.loads((folder / "manifest.json").read_text(encoding="utf-8"))
    require(set(records) == set("ABCDEFGHIJKLMN"), "Expected all 14 production runs A through N")
    trials = production_report.bundled(folder)
    for sample in trials:
        label = sample["id"]
        row = records[label]
        check_trial(label, sample, row, profile(label))
        require(row["jars"][FARM_CORE] == candidate and row["jars"][FARM_PROJECTS] == records["A"]["jars"][FARM_PROJECTS],
                f"{label}: different long-run build")
    used = {sample["sha256"] for sample in trials}
    days = sum(sample["days"] for sample in trials)
    print(f"PASS {len(trials)} production runs, {days} measured days")
    recovery = recovery_report.data(data)
    require(recovery["continuous"]["ledger"] not in used, "Reused continuous baseline")
    used.add(recovery["continuous"]["ledger"])
    print("PASS continuous recovery and four reloads from the same save")

    folder = data / "confirmation"
    records = json.loads((folder / "manifest.json").read_text(encoding="utf-8"))
    require(set(records) == {"P", "Q", "S"}, "Expected P, Q and S")
    for label in ("P", "Q", "S"):
        record = records[label]
        summary, _ = read_trial(folder / (label + ".jsonl.gz"))
        check_trial(label, summary, record, dict(profile("A"), days=5))
        require(summary["sha256"] not in used, f"{label}: duplicate ledger")
        used.add(summary["sha256"])
        require(record["jars"][FARM_PROJECTS] == network[FARM_PROJECTS], f"{label}: different projects add-on")
        if label in ("Q", "S"):
            require(record["jars"][FARM_CORE] == network[FARM_CORE], f"{label}: different core")
    # The separate furnace placement test was rebuilt between Q and S. Compare the
    # actual production driver, its inner classes, the fixture and the player mods.
    trial_classes = records["Q"]["trial_classes"]
    require({"ProductionTrial.class", "PlanFixture.class"} <= trial_classes.keys()
            and trial_classes == records["S"]["trial_classes"], "Q and S used different production checks")
    require(records["P"]["jars"][FARM_CORE] != network[FARM_CORE], "Expected P to use the earlier preview core")
    print("PASS three separate five-day controls, Q and S match the two beta.5 farm JARs")
    files = verify_reports(data.parent / "docs", trials, recovery)
    print("PASS regenerated " + ", ".join(files))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--build", action="store_true", help="Check the local JARs and atlas after ./gradlew playtestZip")
    args = parser.parse_args()
    data = ROOT / "test-data"
    try:
        campaign = runpy.run_path(str(Path(__file__).with_name("check-campaign.py")))
        with contextlib.redirect_stdout(io.StringIO()):
            campaign["verify_bundled"](data / "campaign")
        launch = (data / "campaign/beta.5/blind-commitment.txt").read_text(encoding="utf-8").splitlines()
        print("PASS two different random campaigns, both dragon kills, credits and quiet returns")
        print("Historical beta.5 network and farm results")
        network = check_network.verify_bundled(data / "network")
        verify_farms(data, network, launch[1].split()[0])
        print("Historical beta.6 network and route results")
        previous = check_network.verify_bundled(data / "network/beta.6")
        check_routes.verify(check_routes.bundled(data / "routes", version="0.4.0-beta.6"), previous, version="0.4.0-beta.6")
        print("Historical beta.7 network, routes and building results")
        homes = check_network.verify_bundled(data / "network/beta.7")
        old = check_routes.bundled(data / "routes/beta.7", version="0.4.0-beta.7")
        check_routes.verify(old, homes, version="0.4.0-beta.7")
        print("Historical beta.8 network, holograms and engineering results")
        overlays = check_network.verify_bundled(data / "network/beta.8")
        old = check_routes.bundled(data / "routes/beta.8", version="0.4.0-beta.8")
        check_routes.verify(old, overlays, version="0.4.0-beta.8")
        print("Historical beta.9 network, block models and material comparisons")
        materials = check_network.verify_bundled(data / "network/beta.9")
        old = check_routes.bundled(data / "routes/beta.9", version="0.4.0-beta.9")
        check_routes.verify(old, materials, version="0.4.0-beta.9")
        print(f"{VERSION} network, workshop, block models and engineering results")
        current = check_network.verify_bundled(data / "network" / VERSION)
        require({CORE, PROJECTS, QUESTIONS} <= current.keys(), "Missing workshop network trial")
        atlas = None
        if args.build or not (ROOT / "build.gradle").is_file():
            verify_players(ROOT, current, build=args.build)
            print("PASS all three player JARs match the network records")
            path = ROOT / ("build/generated/guide" if args.build else "docs") / "MC-Guide.html"
            atlas = path.read_text(encoding="utf-8")
            gallery = path.with_name("MC-Guide-Homes.html").read_text(encoding="utf-8")
            require(gallery == atlas.replace("<body>", '<body data-start="homes">').replace(
                "<title>MC Guide · 逐格建造图册", "<title>MC Guide · 松湾村建筑图鉴"), "Mixed atlas versions")
            supports = runpy.run_path(str(Path(__file__).with_name("check-supports.py")))
            supports["verify"](atlas)
        else:
            print("Source tree: recordings only. Add --build to check the local JARs and atlas.")
        records = check_routes.bundled()
        check_routes.verify(records, current, atlas)
        if atlas is not None:
            workshop = ROOT / ("build/generated/workshop" if args.build else "docs") / "MC-Guide-Workshop.html"
            if workshop.is_file():
                sizes = check_routes.check_gallery({k: v["events"] for k, v in records.items()})
                check_workshop.verify_guide(workshop.read_text(encoding="utf-8"), sizes, records["gallery3"]["mods"])
                print("PASS workshop guide, 56 designs and 99 client frames")
        print("PASS survival isolation, 144 classic builds, workshop, animations, diagnostics and menus with/without questions")
    except (OSError, ValueError, KeyError, IndexError, TypeError, StopIteration, AssertionError) as error:
        parser.error(str(error))


if __name__ == "__main__":
    main()
