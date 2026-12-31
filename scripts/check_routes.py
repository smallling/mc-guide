"""Recheck the opt-in builds, in-game transport and villager trials, and survival isolation."""
import argparse
import hashlib
import json
import re
from pathlib import Path


BASE = Path(__file__).resolve().parents[1]
DATA = BASE / "test-data/routes"
VERSION = "0.4.0-beta.6"
CORE = f"mc-guide-{VERSION}.jar"
DRIVER = f"mc-guide-{VERSION}-test.jar"
PROJECTS = f"mc-guide-projects-{VERSION}.jar"
QUESTIONS = f"mc-guide-questions-{VERSION}.jar"
TRACES = ("bare", "idle", "browse")
CASES = (*TRACES, "order", "transit", "village", "handbook", "field", "minimal")
ROUTES = {"portal_hub", "rail_line", "rail_station", "rail_switch", "ice_line", "ice_junction",
          "breeder", "villager_transport", "trade_hall", "emerald_exchange", "librarian", "cure_clinic"}


def require(ok, detail):
    if not ok:
        raise ValueError(detail)


def capture(name, path):
    """Only include test-driver events. Keep names of the ephemeral saves out of the export."""
    mods = json.loads((path / "mods.json").read_text(encoding="utf-8"))
    actual = {p.name: hashlib.sha256(p.read_bytes()).hexdigest() for p in (path / "mods").glob("*.jar")}
    require(actual == mods, "JARs differ from the launch manifest")
    scenario = "field" if name == "minimal" else name
    prefixes = ("TRACE ", "BROWSE ", "SMOKE PASS ") if name in TRACES else (scenario.upper() + " ",)
    events = []
    for line in (path / "test.log").read_text(encoding="utf-8").splitlines():
        _, sep, marker = line.partition("MCGUIDE ")
        if sep and marker.startswith(prefixes):
            events.append("SMOKE PASS" if marker.startswith("SMOKE PASS ") else marker)
    return {"mods": mods, "events": events}


def check_order(events, atlas=None):
    cells = {}
    for line in events:
        if not line.startswith("ORDER BUILD "):
            continue
        m = re.fullmatch(r"ORDER BUILD (\w+) rotation=([0-3]) steps=(\d+) placements=(\d+)", line)
        require(m, "Incomplete placement record")
        name, turn, steps, placed = m.groups()
        heading = cells.setdefault(name, {})
        require(turn not in heading and 0 < int(placed) <= int(steps), "Duplicate or invalid orientation")
        heading[turn] = (int(steps), int(placed))
    require(len(cells) == 30 and ROUTES <= cells.keys(), "Missing drawings")
    require(all(len(h) == 4 and len(set(h.values())) == 1 for h in cells.values()), "Missing or divergent heading")
    for names, steps, placements in ((ROUTES, 3360, 9864), (cells, 12149, 42252)):
        require(sum(cells[n]["0"][0] for n in names) == steps
                and sum(sum(p for _, p in cells[n].values()) for n in names) == placements, "Placement totals")
    require(events[-2:] == ["ORDER FLUID PASS builds=20 sources=260",
                            "ORDER PASS builds=120 placements=42252 sources=260 tilled=16"], "Order not complete")
    if atlas is not None:
        prefix = "const data = "
        data = json.loads(next(line for line in atlas.splitlines() if line.startswith(prefix))[len(prefix):].rstrip(";"))
        skip = {data["tile"][name] for name in ("CHECK", "AIR", "WATER", "LAVA", "FARMLAND", "HEAD", "DOOR_TOP")}
        drawn = {d["id"]: (len(d["steps"]), sum(c[3] not in skip for c in d["steps"])) for d in data["drawings"]}
        require(drawn == {name: h["0"] for name, h in cells.items()}, "Atlas differs from placement logs")


def check_tasks(events):
    transit = events["transit"]
    turns = set()
    for line in transit[:-2]:
        m = re.fullmatch(r"TRANSIT turn=([0-3]) firstExit=-?1 detected=(\d+) stop=(\d+) auto=(\d+) home=(\d+)", line)
        require(m, "Incomplete station data")
        turn, detected, stopped, auto, home = map(int, m.groups())
        require(turn not in turns and 0 < detected < stopped < auto < home, "Station event order")
        turns.add(turn)
    require(len(turns) == 4 and transit[-2:] == ["TRANSIT arrived in Overworld",
            "TRANSIT PASS orientations=4 stations=8 switchExits=8 iceRuns=12 portalTrips=2"], "Transit coverage")
    village = events["village"]
    assigned = {s.split()[2] for s in village if s.startswith("VILLAGE assigned ")}
    require(assigned == {"farmer", "fletcher", "mason", "armorer", "cleric", "cartographer", "librarian"},
            "Missing occupations")
    for event in ("hard conversion at tick", "child at tick", "patient recovered after"):
        require(sum(s.startswith("VILLAGE " + event + " ") for s in village) == 1, event)
    require(re.fullmatch(r"VILLAGE PASS professions=13 assigned=7 reroll=1 restocked=7 feeders=2 child=1 "
                         r"transport=1 conversion=1 cure=1 ticks=\d+", village[-1]), "Village coverage")
    require(events["handbook"] == ["HANDBOOK offer 1 项售罄   ·   15 绿宝石 + 1 书 → 经验修补 · 剩 12 次",
            "HANDBOOK PASS jobs=13 counters=3 offers=2 trades=0 privacy=1"], "Missing adjusted price or privacy check")
    field = events["field"]
    steps = ("build.plan", "work.rail_station.block.73 铺制动", "pending work.rail_station.block.73",
             "work.rail_station.block.73 停车轨应熄灭",
             "work.rail_station.block.74 铺直轨", "build.plan", "work.trade_hall.block.110 后门",
             "work.trade_hall.block.111 核对占用", "work.trade_hall.block.111 转向 · 书面朝南",
             "work.trade_hall.block.111 放空讲台", "pending work.trade_hall.block.111",
             "work.trade_hall.block.112 核实本人", "build.plan",
             "PASS clicks=2 faults=3 manual=1 resumes=2")
    require(len(field) == len(steps) and all(s.startswith("FIELD " + tag) for s, tag in zip(field, steps)),
            "Missing field correction, manual checkpoint or survival return")
    require(events["minimal"] == field, "Field hints changed when questions were removed")


def verify(records, network=None, atlas=None):
    require(set(records) == set(CASES), "Incomplete route trials")
    hashes = {} if network is None else network.copy()
    events = {}
    for name, record in records.items():
        mods = record["mods"]
        fabric, = [k for k in mods if k.startswith("fabric-api-")]
        expected = {fabric, CORE, DRIVER}
        if name != "bare":
            expected.add(PROJECTS)
        if name not in ("bare", "minimal"):
            expected.add(QUESTIONS)
        require(set(mods) == expected, name + ": components")
        for jar, digest in mods.items():
            require(re.fullmatch("[0-9a-f]{64}", digest), "Invalid SHA-256")
            require(hashes.setdefault(jar, digest) == digest, name + ": changed " + jar)
        events[name] = record["events"]
        require(events[name], name + ": empty recording")
    ids = ("wood.log iron.mine iron.place table.place done.MINING craft.blaze_powder craft.ender_eye "
           "nether.land dragon.land dragon.crystal dragon.fight done.DRAGON build.plan").split()
    for name in TRACES:
        replay = [s for s in events[name] if s.startswith("TRACE ")]
        require(events[name][-1] == "SMOKE PASS" and len(replay) == len(ids)
                and all(s.startswith(f"TRACE Step[id={step},") for s, step in zip(replay, ids)), name + ": survival")
        require(replay == events["bare"][:-1], name + ": survival changed")
        visits = ["BROWSE " + t for t in "41 150 199 520 600".split()] if name == "browse" else []
        require([s for s in events[name] if s.startswith("BROWSE ")] == visits, name + ": visits")
    check_order(events["order"], atlas)
    check_tasks(events)


def bundled(folder=DATA):
    return {name: json.loads((folder / (name + ".json")).read_text(encoding="utf-8")) for name in CASES}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--capture", choices=CASES, help="Export the selected test client's markers")
    parser.add_argument("directory", nargs="?", type=Path)
    parser.add_argument("--atlas", type=Path, help="Also compare each blueprint with the exported guide")
    args = parser.parse_args()
    if args.capture:
        if args.directory is None:
            parser.error("Pass the client directory containing test.log and mods.json")
        print(json.dumps(capture(args.capture, args.directory), ensure_ascii=False, indent=2))
    else:
        verify(bundled(args.directory or DATA), atlas=args.atlas.read_text(encoding="utf-8") if args.atlas else None)
        print("PASS survival isolation, 120 builds, transit, villagers, handbook and placement feedback")


if __name__ == "__main__":
    main()
