"""Bind the finished village and client trial pictures to a fully offline, self-contained tour."""
import argparse
import base64
import hashlib
import json
from pathlib import Path
import re
import struct

from check_routes import BASE, CORE, DRIVER, HOMES, PROJECTS, capture, require


HERE = Path(__file__).parent
BUILD = BASE / "build"
GUIDE = BUILD / "generated/guide"
INTERACTIONS = {"growth", "level-30", "open-barrel"}
CONTROLS = {"front-cottage", "inside-library", "chosen", "upside-down", "wrong-slope", "corrected"}


def encoded(raw):
    return base64.b64encode(raw).decode("ascii")


def screenshot(folder, name):
    require(re.fullmatch(r"[a-z0-9_-]+", name), "Unexpected capture name")
    file = folder / "captures" / (name + ".png")
    require(file.resolve().parent == folder.resolve() / "captures", "Use the isolated trial captures")
    raw = file.read_bytes()
    require(raw.startswith(b"\x89PNG\r\n\x1a\n") and len(raw) >= 24, f"{name}: expected a PNG")
    require(struct.unpack(">II", raw[16:24]) == (1440, 936), f"{name}: run the full-size client trial")
    return "data:image/png;base64," + encoded(raw)


def trial(folder, name, hashes):
    require(folder.name == "guide-smoke", "Pass the guide-smoke folder printed by test-routes.py")
    record = capture(name, folder)
    require(hashes.items() <= record["mods"].items(), f"{name}: trial and build have different JARs")
    events = record["events"]
    require(events and events[-1].startswith(name.upper() + " PASS "), f"{name}: unfinished trial")
    return events


def captions(events, atlas):
    # Trial logs record zero-based indices. Use the step numbers shown in the pictures.
    picked = [s for s in events if s.startswith("HOMEFIELD picked roof ")]
    require(len(picked) == 1, "Missing roof selection")
    hit = re.fullmatch(r"HOMEFIELD picked roof turns=1 step=(\d+)", picked[0])
    require(hit is not None, "Wrong roof selection")
    step = int(hit[1])
    require(f"HOMEFIELD advanced step={step + 1}" in events, "Missing next step")
    cottage = next(d for d in atlas["drawings"] if d["id"] == "cottage")
    require(step < len(cottage["steps"]) - 1 and cottage["steps"][step][3] == atlas["tile"]["ROOF"],
            "Roof step differs from the supplied atlas")
    text = (HERE / "tour.json").read_text(encoding="utf-8")
    chapters = json.loads(text.replace("{roof}", str(step + 1)).replace("{next}", str(step + 2)))
    require([g["id"] for g in chapters] == ["village", *HOMES, "guide"], "Unexpected tour order")
    for plan in atlas["drawings"]:
        if plan["id"] in HOMES:
            chapter = next(g for g in chapters if g["id"] == plan["id"])
            require(chapter["brief"].endswith(f'{len(plan["steps"])} 步'), "Outdated tour dimensions")
    return chapters


def render(sample, homes, field):
    paths = [BUILD / "libs" / CORE, BUILD / "libs" / PROJECTS, BUILD / "smoke-jars" / DRIVER]
    hashes = {p.name: hashlib.sha256(p.read_bytes()).hexdigest() for p in paths}
    shots = trial(sample, "homes", hashes)
    interior = trial(homes, "homes", hashes)
    require(any(s.startswith("HOME visit survival=1") for s in interior), "Missing in-game interaction trial")
    changes = trial(field, "homefield", hashes)
    raw = (GUIDE / "MC-Guide-Homes.html").read_bytes()
    line = next(s for s in raw.decode("utf-8").splitlines() if s.startswith("const data = "))
    atlas = json.loads(line.removeprefix("const data = ").removesuffix(";"))
    groups = captions(changes, atlas)
    photos = {}
    # Only publish named, full-size captures. No directory enumeration, world files,
    # log contents, mod lists or paths are embedded in the finished HTML.
    for group in groups:
        for picture in group["images"]:
            key = picture["id"]
            require(key not in photos, "Duplicate tour picture")
            if key in CONTROLS:
                source = field
            elif key in INTERACTIONS:
                source = homes
            else:
                require("HOME captured " + key in shots, f"{key}: capture is not in the sample")
                source = sample
            photos[key] = screenshot(source, key)
    template = (HERE / "atlas-tour.html").read_text(encoding="utf-8")
    return (template.replace("/*DATA*/", json.dumps(groups, ensure_ascii=False).replace("<", r"\u003c"))
            .replace("/*SHOTS*/", json.dumps(photos)).replace("/*SOURCE*/", encoded(raw)))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--sample", type=Path, required=True, help="test-routes.py sample directory")
    parser.add_argument("--homes", type=Path, required=True, help="test-routes.py homes directory")
    parser.add_argument("--homefield", type=Path, required=True, help="test-routes.py homefield directory")
    args = parser.parse_args()
    try:
        html = render(args.sample, args.homes, args.homefield)
    except (OSError, KeyError, StopIteration, ValueError) as error:
        parser.error(f"Check the current build, atlas and finished trials: {error}")
    output = GUIDE / "Songwan-Tour.html"
    output.write_text(html, encoding="utf-8")
    print(output)


if __name__ == "__main__":
    main()
