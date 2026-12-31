"""Publish a local, offline guide from two full-size Fabric trial directories."""
import argparse
import hashlib
import json
from pathlib import Path

from check_routes import (CORE, DRIVER, HOMES, PROJECTS, QUESTIONS, VERSION, RESTORED_GOAL,
                          TEXTURE_CONTROLS, check_materials, require)
from export_tour import BUILD, HERE, screenshot, trial


SCENES = {*HOMES, "smelter", "rail_station", "trade_hall", "creeper", "social"}
CONTROLS = {"menu", "preview", "trial", "whole", "evening", "layer", "inspect", "error",
            "one", "off", "bill", "short", "placed", "target", "hidden", "hud-off", "cut"}


def collect(chapters, folders):
    """Only embed explicitly named frames. No files from player saves, logs or profile folders."""
    photos = {}
    for chapter in chapters:
        source = chapter["source"]
        require(source in folders, "Unexpected trial")
        for entry in chapter["shots"]:
            require(len(entry) == 6 and all(isinstance(s, str) and s for s in entry), "Invalid caption")
            name = entry[0]
            expected = SCENES if source == "overlays" else CONTROLS
            require(name in expected and name not in photos, "Unexpected or duplicate picture")
            photos[name] = screenshot(folders[source], name)
    require(photos.keys() == SCENES | CONTROLS, "Incomplete picture set")
    for name in HOMES:
        for view in ("-built", "-simple"):
            photos[name + view] = screenshot(folders["overlays"], name + view)
    return photos


def render(projection, overlays):
    paths = [BUILD / "libs" / name for name in (CORE, PROJECTS, QUESTIONS)]
    paths.append(BUILD / "smoke-jars" / DRIVER)
    hashes = {path.name: hashlib.sha256(path.read_bytes()).hexdigest() for path in paths}
    folders = {"projection": projection, "overlays": overlays}
    controls, drawings = [trial(folder, name, hashes) for name, folder in folders.items()]
    require(controls[-1] == "PROJECTION PASS modes=4 controls=3 restored=1", "Incomplete controls")
    require(TEXTURE_CONTROLS in controls, "Missing texture controls")
    require(RESTORED_GOAL in controls, "Missing survival goal after closing the projection")
    drawings = check_materials(drawings)
    require(len(drawings) == 37 and drawings[-1] == "OVERLAYS PASS drawings=36 pairs=36 homes=6",
            "Incomplete paired frames")
    require(SCENES <= {line.split()[2] for line in drawings if line.startswith("OVERLAYS frame ")},
            "Missing pictured projects")
    chapters = json.loads((HERE / "hologram.json").read_text(encoding="utf-8"))
    photos = collect(chapters, folders)
    template = (HERE / "atlas-hologram.html").read_text(encoding="utf-8")
    return (template.replace("/*VERSION*/", VERSION)
            .replace("/*DATA*/", json.dumps(chapters, ensure_ascii=False).replace("<", r"\u003c"))
            .replace("/*SHOTS*/", json.dumps(photos)))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("projection", "overlays"):
        parser.add_argument("--" + name, type=Path, required=True, help=f"test-routes.py {name} guide-smoke directory")
    args = parser.parse_args()
    try:
        html = render(args.projection, args.overlays)
    except (OSError, KeyError, ValueError) as error:
        parser.error(f"Check the player build and the two finished trials: {error}")
    dest = BUILD / "distributions" / "MC-Guide-Hologram.html"
    dest.parent.mkdir(parents=True, exist_ok=True)
    dest.write_text(html, encoding="utf-8")
    print(dest)


if __name__ == "__main__":
    main()
