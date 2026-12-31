"""Build an offline, searchable field guide from clean, remapped Minecraft runs."""
import argparse
import hashlib
import json
from pathlib import Path
import re

from check_routes import CORE, DRIVER, PROJECTS, QUESTIONS, VERSION, capture, check_gallery, require
from export_tour import BUILD, HERE, encoded, screenshot
from check_workshop import UI, validate, verify_guide

def photo(folder, key):
    require(re.fullmatch("[a-z0-9-]+", key), "Unexpected frame name")
    file = folder / "captures" / (key + ".jpg")
    require(file.resolve().parent == folder.resolve() / "captures" and not file.is_symlink() and file.is_file(), "Unsafe capture")
    require(10000 < file.stat().st_size < 4_000_000, f"Unusual frame size {key}")
    data = file.read_bytes()
    require(data.startswith(b"\xff\xd8") and data.endswith(b"\xff\xd9") and len(data) > 10000, f"Invalid JPEG {key}")
    return "data:image/jpeg;base64," + encoded(data)


def export(folders, target):
    hashes = {jar: hashlib.sha256((BUILD / where / jar).read_bytes()).hexdigest()
              for jar, where in [(CORE, "libs"), (PROJECTS, "libs"), (QUESTIONS, "libs"), (DRIVER, "smoke-jars")]}
    events = {}
    for case, folder in folders.items():
        require(folder.name == "guide-smoke", "Only disposable client trials are accepted")
        record = capture(case, folder)
        require(hashes.items() <= record["mods"].items(), f"{case}: mismatched JARs")
        events[case] = record["events"]
    sizes = check_gallery(events)
    require(events["workshopui"][-1] == "WORKSHOPUI PASS", "Incomplete menu walkthrough")
    folder = folders["gallery3"]
    path = folder / "workshop-index.json"
    require(not path.is_symlink() and path.stat().st_size < 2_000_000, "Unexpected index")
    index = json.loads(path.read_text(encoding="utf-8"))
    validate(index, sizes)
    photos = {k: photo(folder, k) for k in sizes}
    for key in sizes:
        if key.startswith("lesson-"):
            photos[key + "-a"] = photo(folders["motion"], key)
            photos[key + "-b"] = photo(folders["motion"], key + "-next")
    photos.update({key: screenshot(folders["workshopui"], key) for key in UI})
    require(len(set(photos.values())) == len(photos), "Duplicate frame")
    payload = json.dumps(dict(version=VERSION, mods=hashes, entries=index, photos=photos), separators=(",", ":"), ensure_ascii=False)
    html = (HERE / "atlas-workshop.html").read_text(encoding="utf-8")
    require(html.count("__WORKSHOP__") == 1, "Guide template changed")
    target.parent.mkdir(exist_ok=True, parents=True)
    html = html.replace("__WORKSHOP__", payload.replace("<", "\\u003c"))
    verify_guide(html, sizes, hashes)
    target.write_text(html, encoding="utf-8")
    print(f"PASS {len(index)} designs, {len(photos)} frames — {target}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    for trial in ("gallery3", "motion", "workshopui"):
        parser.add_argument(trial, type=Path, help="Path to the isolated " + trial + " guide-smoke folder")
    parser.add_argument("--out", type=Path, default=BUILD / "distributions/MC-Guide-Workshop.html")
    args = parser.parse_args()
    export({key: getattr(args, key) for key in ("gallery3", "motion", "workshopui")}, args.out)
