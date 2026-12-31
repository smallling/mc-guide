"""Replay the exported construction order and check the indicated click targets in all headings."""
import argparse
import json
import re
from collections import Counter
from functools import lru_cache
from itertools import product
from math import ceil, floor
from pathlib import Path

GUIDE = Path(__file__).resolve().parents[1] / "build/generated/guide/MC-Guide.html"
OFFSETS = {"北": (0, -1), "东": (1, 0), "南": (0, 1), "西": (-1, 0)}
STRUCTURAL = {"STONE", "WALL", "GLASS", "TINTED", "DIRT", "OBSIDIAN", "GLOWSTONE", "BLUE_ICE"}
CLADDING = {"OAK", "FIR", "PALE", "BEAM", "COBBLE", "MASONRY", "BRICK", "SHALE", "TEAL",
            "IVORY", "OXIDE", "SAIL", "STRIPE", "BOOKS", "LEAVES"}
SOLID = STRUCTURAL | CLADDING | {"LIGHT", "OBSERVER", "POWER", "PISTON", "STICKY", "POST", "HAY"}
CONTAINER = {"CHEST", "HOPPER"}
SIDE = re.compile(r"(潜行)?点([东西南北])侧(方块|容器)的([东西南北])面。")
PROP = re.compile(r"在([东西南北])侧相邻格临时垫块，点它的([东西南北])面，放好拆垫块。")


def supports(note, placed, x, y, z):
    below = placed.get((x, y - 1, z))
    if note.startswith("点下方地基顶面") and y == 0 and below is None:
        return "foundation"
    if note.startswith("若悬空，先在下方垫块") and y != 0 and below is None:
        return "temporary"
    if note.startswith("点下方方块的顶面") and below in SOLID:
        return "below"
    if note.startswith("点上方方块的底面") and placed.get((x, y + 1, z)) in SOLID:
        return "above"
    if note.startswith("点下方台阶顶面") and below == "TOP_SLAB":
        return "slab"
    if note.startswith("潜行点下方容器顶沿") and below in CONTAINER:
        return "rim"
    if note.startswith("潜行点下方容器顶面") and below in {"DISPENSER", "DROPPER", "FURNACE", "CRAFTER"}:
        return "container"

    side = SIDE.match(note)
    prop = PROP.match(note)
    if side or prop:
        direction, face = side.group(2, 4) if side else prop.groups()
        dx, dz = OFFSETS[direction]
        if OFFSETS[face] != (-dx, -dz):
            return None
        neighbor = placed.get((x + dx, y, z + dz))
        if prop:
            if (neighbor is None and placed.get((x + dx, y - 1, z + dz)) in SOLID
                    and below in {"RAIL", "WATER"}):
                return "side prop"
        elif side[3] == "方块" and neighbor in SOLID:
            return "wall"
        elif side[3] == "容器" and side[1] and neighbor in CONTAINER:
            return "container side"
    return None


# Treat occupied cells as opaque cubes and ignore unplanned terrain. Search
# for an unobstructed ray to the indicated cell face. This does not check
# access to the chosen column, scaffolding or detailed hit boxes.
@lru_cache(maxsize=6)
def approaches(dx, dy, dz):
    face = (.5 + .5 * dx, .5 + .5 * dy, .5 + .5 * dz)
    offsets = product(range(-3, 4), range(-2, 4), range(-3, 4))
    paths = []
    for x, y, z in sorted(offsets, key=lambda pos: sum(map(abs, pos))):
        if x == z == 0 and y >= -1:
            continue
        eye = (x + .5, y + 1.62, z + .5)
        delta = tuple(end - start for start, end in zip(face, eye))
        if sum(d * d for d in delta) > 4.5**2 or delta[0] * dx + delta[1] * dy + delta[2] * dz >= 0:
            continue
        # Split the segment at grid boundaries. Each interval occupies one cell.
        cuts = {0., 1.}
        for start, end, d in zip(face, eye, delta):
            for edge in range(floor(min(start, end)) + 1, ceil(max(start, end))):
                cuts.add((edge - start) / d)
        segment = sorted(cuts)
        required = {(x, y, z), (x, y + 1, z)}
        previous = (0, 0, 0)
        for a, b in zip(segment, segment[1:]):
            current = tuple(floor(start + d * (a + b) / 2) for start, d in zip(face, delta))
            # Include both neighbours at an exact edge crossing. A diagonal
            # between two blocks is not a usable opening.
            required.update(product(*(set(pair) for pair in zip(previous, current))))
            previous = current
        paths.append(tuple(required))
    return paths


def reachable(note, placed, x, y, z, bottom):
    side = re.match(r"(?:潜行)?(?:点|在)([东西南北])侧", note)
    if side:
        dx, dz = OFFSETS[side[1]]
        toward = (dx, 0, dz)
    else:
        toward = (0, 1 if note.startswith("点上方") else -1, 0)
    for cells in approaches(*toward):
        if all(y + j >= bottom and (x + i, y + j, z + k) not in placed for i, j, k in cells):
            return True
    return False


def verify(html):
    prefix = "const data = "
    line, = (line for line in html.splitlines() if line.startswith(prefix))
    data = json.loads(line[len(prefix):].rstrip(";"))
    tiles = {number: tile for tile, number in data["tile"].items()}
    counts = Counter()
    for drawing in data["drawings"]:
        bottom = min(row[1] for row in drawing['steps'])
        for turns in range(4):
            placed = {}
            for i, (x, y, z, tile_id, action, _) in enumerate(drawing["steps"], 1):
                tile = tiles[tile_id]
                if tile == "CHECK":
                    continue
                for _ in range(turns):
                    x, z = -z, x
                if tile in STRUCTURAL or tile in CLADDING or tile == "CHEST":
                    note = data["instructions"][action]["note"][turns]
                    target = supports(note, placed, x, y, z)
                    if not target:
                        raise ValueError(f"{drawing['id']} turn={turns} step={i} at {(x, y, z)} {tile}: {note}")
                    if not reachable(note, placed, x, y, z, bottom):
                        raise ValueError(f"Obstructed face in {drawing['id']} turn={turns} step={i} at {(x, y, z)}")
                    counts[target] += 1
                if tile == "AIR":
                    placed.pop((x, y, z), None)
                else:
                    placed[x, y, z] = tile
    total = sum(counts.values())
    if len(data["drawings"]) != 36 or total != 11001 * 4 or counts["side prop"] != 8:
        raise ValueError(f"Check plan coverage after changing instructions: {counts}")
    print(f"PASS {total} click targets and clear sight lines in 36 plans, four headings, including {counts['side prop']} side props")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("guide", nargs="?", type=Path, default=GUIDE)
    verify(parser.parse_args().guide.read_text(encoding="utf-8"))
