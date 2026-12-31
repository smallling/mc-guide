"""Replay the optional construction trials with remapped JARs in private, disposable worlds."""
import argparse
import json
from pathlib import Path
from zipfile import ZipFile

from check_routes import CASES, TRACES, capture, check_gallery, verify
from qa_clients import check, fresh, launch, stop


def sample(reopen):
    """Use a fresh copy of the archive, never the original trial or a player's saves."""
    folder = fresh("visit" if reopen else "sample") / "guide-smoke"
    props = {"smoke": "true"}
    if reopen:
        with ZipFile(Path(__file__).resolve().parents[1] / "build/distributions/SongwanVillage.zip") as archive:
            for name in archive.namelist():
                parts = Path(name).parts
                if not parts or parts[0] != "SongwanVillage" or ".." in parts:
                    raise ValueError("Unexpected archive member " + name)
                archive.extract(name, folder / "saves")
        props["homevisit"] = "true"
        marker = "MCGUIDE HOMEVISIT PASS"
    else:
        props.update(homes="true", gallery="true")
        marker = "MCGUIDE HOMES PASS"
    print(folder, flush=True)
    process = launch(folder, "GuideVisitor" if reopen else "GuideBuilder", ["core", "smoke", "projects"],
                     props, (1440, 936))
    clients = {folder: (process, marker)}
    try:
        check(clients, 1800)
    finally:
        stop(clients)
    if not reopen:
        print(f'./gradlew exportSample "-PguideSample={folder}"')


CATALOG = ("gallery3", "motion", "workshopui")
PREVIEWS = ("projection", "projectionkit", "overlays", *CATALOG, "workshopkit")
GRAPHICS = {"fast": (0, "false"), "fancy": (1, "true"), "fabulous": (2, "true")}


def graphics_options(name):
    mode, ambient = GRAPHICS[name]
    return ("version:3955", f"graphicsMode:{mode}", f"ao:{ambient}")


def run(batch, name, graphics=None):
    directory = batch / name / "guide-smoke"
    components = ["core", "smoke"]
    if name != "bare":
        components.append("projects")
    if name not in ("bare", "minimal", "homekit", "projectionkit", "workshopkit"):
        components.append("questions")
    scenario = {"field": "routefield", "minimal": "routefield", "homekit": "homefield",
                "projectionkit": "projection", "workshopkit": "workshopui"}.get(name, name)
    properties = {"smoke": "true"}
    if name == "workshopkit":
        properties["compact"] = "true"
    if name not in ("bare", "idle"):
        properties[scenario] = "true"
    label = "SMOKE" if name in TRACES else "FIELD" if scenario == "routefield" else scenario.upper()
    size = {"order": (700, 480), "linewatch": (760, 520), "handbook": (960, 720), "homekit": (960, 720),
            "homes": (1440, 936), "homefield": (1440, 936),
            "projection": (1440, 936), "projectionkit": (960, 720), "overlays": (1440, 936), "workshopui": (1440, 936),
            "workshop": (960, 720), "workshopkit": (960, 720), "gallery3": (1440, 936), "motion": (1440, 936)}.get(name, (1100, 720))
    print(name, directory, flush=True)
    chinese = name in ("workshop", "workshopui", "workshopkit", "motion", "gallery3", "survey", "structures", "linewatch")
    if graphics is not None or chinese:
        # This directory belongs to this disposable test client only.
        options = directory / "options.txt"
        directory.mkdir(parents=True, exist_ok=True)
        with options.open("x", encoding="utf-8") as out:
            values = list(graphics_options(graphics)) if graphics is not None else ["version:3955"]
            if chinese:
                values.append("lang:zh_cn")
            out.write("\n".join(values) + "\n")
    process = launch(directory, "GuideTester", components, properties, size)
    clients = {directory: (process, f"MCGUIDE {label} PASS")}
    try:
        check(clients, 1800)
    finally:
        stop(clients)
    if graphics is not None:
        actual = options.read_text(encoding="utf-8").splitlines()
        if not set(graphics_options(graphics)) <= set(actual):
            raise SystemExit(f"Game did not retain graphics setting {graphics}")
        print(f"PASS {name} graphics={graphics}", flush=True)
    record = capture(name, directory)
    (batch / f"{name}.json").write_text(json.dumps(record, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return record


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("case", choices=(*CASES, "all", "catalog", "sample", "visit"),
                        help="Run a trial, capture the workshop catalog, run all checks, or create/reopen the sample village")
    parser.add_argument("--graphics", choices=GRAPHICS, help="Check a projection trial at one vanilla graphics setting")
    args = parser.parse_args()
    if args.graphics and args.case not in (*PREVIEWS, "catalog"):
        parser.error("--graphics only applies to preview trials")
    if args.case in ("sample", "visit"):
        sample(args.case == "visit")
        return
    batch = fresh("routes")
    print(batch, flush=True)
    if args.case == "all":
        verify({name: run(batch, name) for name in CASES})
        print("PASS construction trials, survival and installation comparisons")
    elif args.case == "catalog":
        events = {name: run(batch, name, args.graphics)["events"] for name in CATALOG}
        check_gallery(events)
        print(f'./gradlew -PguideSmoke -PguideAddons "-PguideWorkshopDir={batch}" exportWorkshop')
    else:
        run(batch, args.case, args.graphics)


if __name__ == "__main__":
    main()
