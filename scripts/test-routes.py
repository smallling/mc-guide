"""Replay the optional construction trials with remapped JARs in private, disposable worlds."""
import argparse
import json
from pathlib import Path
from zipfile import ZipFile

from check_routes import CASES, TRACES, capture, verify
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


PREVIEWS = ("projection", "projectionkit", "overlays")
GRAPHICS = {"fast": (0, "false"), "fancy": (1, "true"), "fabulous": (2, "true")}


def graphics_options(name):
    mode, ambient = GRAPHICS[name]
    return ("version:3955", f"graphicsMode:{mode}", f"ao:{ambient}")


def run(batch, name, graphics=None):
    directory = batch / name / "guide-smoke"
    components = ["core", "smoke"]
    if name != "bare":
        components.append("projects")
    if name not in ("bare", "minimal", "homekit", "projectionkit"):
        components.append("questions")
    scenario = {"field": "routefield", "minimal": "routefield", "homekit": "homefield",
                "projectionkit": "projection"}.get(name, name)
    properties = {"smoke": "true"}
    if name not in ("bare", "idle"):
        properties[scenario] = "true"
    label = "SMOKE" if name in TRACES else "FIELD" if scenario == "routefield" else scenario.upper()
    size = {"order": (700, 480), "handbook": (960, 720), "homekit": (960, 720),
            "homes": (1440, 936), "homefield": (1440, 936),
            "projection": (1440, 936), "projectionkit": (960, 720), "overlays": (1440, 936)}.get(name, (1100, 720))
    print(name, directory, flush=True)
    if graphics is not None:
        # This directory belongs to this disposable test client only.
        options = directory / "options.txt"
        directory.mkdir(parents=True, exist_ok=True)
        with options.open("x", encoding="utf-8") as out:
            out.write("\n".join(graphics_options(graphics)) + "\n")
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
    parser.add_argument("case", choices=(*CASES, "all", "sample", "visit"),
                        help="Select a single trial, run all checks, or create/reopen the sample village")
    parser.add_argument("--graphics", choices=GRAPHICS, help="Check a projection trial at one vanilla graphics setting")
    args = parser.parse_args()
    if args.graphics and args.case not in PREVIEWS:
        parser.error("--graphics only applies to projection, projectionkit or overlays")
    if args.case in ("sample", "visit"):
        sample(args.case == "visit")
        return
    batch = fresh("routes")
    print(batch, flush=True)
    if args.case == "all":
        verify({name: run(batch, name) for name in CASES})
        print("PASS construction trials, survival and installation comparisons")
    else:
        run(batch, args.case, args.graphics)


if __name__ == "__main__":
    main()
