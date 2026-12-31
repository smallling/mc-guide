"""Optional independent check for MC Guide's own export. Uses litemapy and nbtlib only on the build machine."""
import argparse
import csv
import gzip
import io
import json
from pathlib import Path
from zipfile import ZipFile

from check_routes import VERSION, require


def varints(octets):
    value = shift = 0
    for octet in octets:
        byte = int(octet) & 255
        require(shift <= 28, "Oversized block index")
        value |= (byte & 127) << shift
        if byte < 128:
            yield value
            value = shift = 0
        else:
            shift += 7
    require(not shift, "Truncated block index")


def normalized(state):
    name, sep, props = state.partition("[")
    require(name.startswith("minecraft:") and (not sep or props.endswith("]")), "Invalid material")
    return name, sorted(props[:-1].split(",")) if sep else []


def read_tag(archive, path):
    import nbtlib
    require(archive.getinfo(path).file_size <= 4 * 1024 * 1024, "Oversized file")
    with archive.open(path) as stream, gzip.GzipFile(fileobj=stream) as compressed:
        raw = compressed.read(12 * 1024 * 1024 + 1)
    require(len(raw) <= 12 * 1024 * 1024, "Oversized NBT")
    stream = io.BytesIO(raw)
    root = nbtlib.File.parse(stream)
    require(stream.tell() == len(raw), "Trailing data")
    return root


def compare(archive, row):
    from litemapy import Schematic
    name = row["文件名"]
    left = read_tag(archive, "litematic/" + name + ".litematic")
    right = read_tag(archive, "schem/" + name + ".schem")["Schematic"]
    require(left["Version"] == 6 and right["Version"] == 3, "Unexpected export format")
    require(left["MinecraftDataVersion"] == right["DataVersion"], "Inconsistent game versions")
    require(left["Metadata"]["Name"] == right["Metadata"]["Name"] == row["名称"], "Mixed drawings")
    reg, = Schematic.from_nbt(left).regions.values()
    width, height, depth = (int(right[k]) for k in ("Width", "Height", "Length"))
    require(0 < width * height * depth <= 400_000, "Unexpected size")
    require((width, height, depth) == (reg.width, reg.height, reg.length)
            == tuple(int(row[k]) for k in ("宽", "高", "深")), name + " dimensions")
    require((reg.x, reg.y, reg.z) == tuple(right["Offset"]), name + " offset")
    require(not reg.entities and not reg.tile_entities and not right["Blocks"]["BlockEntities"], "Entity data")
    ids = {int(value): normalized(key) for key, value in right["Blocks"]["Palette"].items()}
    data = list(varints(right["Blocks"]["Data"]))
    require(len(data) == width * height * depth == int(left["Metadata"]["TotalVolume"]), name + " volume")
    index = solids = 0
    for y in range(height):
        for z in range(depth):
            for x in range(width):
                a = normalized(reg[x, y, z].to_block_state_identifier())
                b = ids[data[index]]
                if a != b:
                    raise ValueError(f"{name} at {(x, y, z)}: {a} vs {b}")
                solids += a[0] != "minecraft:air"
                index += 1
    require(solids == int(left["Metadata"]["TotalBlocks"]) == int(row["成品方块数"]), name + " count")
    return solids, index


def verify(path, catalog):
    with ZipFile(path) as archive:
        rows = list(csv.DictReader(archive.read("图纸目录.csv").decode("utf-8-sig").splitlines()))
        require(len(rows) == 56 and len(archive.namelist()) == 114, "Incomplete library")
        expected = {"图纸目录.csv", "使用说明.txt"}
        total = blocks = 0
        if catalog is not None:
            require(len(catalog) == len(rows), "Incomplete in-game catalog")
        for i, row in enumerate(rows, 1):
            name = row["文件名"]
            require(name == f'{i:02}-{row["名称"]}' and "/" not in name and "\\" not in name, "Unexpected file")
            if catalog is not None:
                scene = catalog[i - 1]
                require(row["名称"] == scene["title"] and
                        [int(row[k]) for k in ("宽", "高", "深", "成品方块数")] ==
                        [scene[k] for k in ("width", "height", "depth", "blocks")], name + " differs in game")
            expected.update({f"{kind}/{name}.{kind}" for kind in ("schem", "litematic")})
            solid, cells = compare(archive, row)
            blocks += solid
            total += cells
        require(expected == set(archive.namelist()) and archive.testzip() is None, "Archive contents")
        print(f"PASS {len(rows)} matching pairs, {total} cells and {blocks} non-air blocks per format")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("archive", type=Path, nargs="?",
                        default=Path(__file__).resolve().parents[1] / f"build/distributions/mc-guide-{VERSION}-blueprints.zip")
    parser.add_argument("--index", type=Path, help="Path to workshop-index.json from the gallery3 trial")
    args = parser.parse_args()
    verify(args.archive, json.loads(args.index.read_text(encoding="utf-8")) if args.index else None)
