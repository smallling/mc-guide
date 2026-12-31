"""Recheck the opt-in builds, transport, villagers, completed rooms and survival isolation."""
import argparse
import hashlib
import json
import re
from pathlib import Path


BASE = Path(__file__).resolve().parents[1]
PREVIOUS = BASE / "test-data/routes"
VERSION = "1.0.0"
DATA = PREVIOUS / VERSION
CORE = f"mc-guide-{VERSION}.jar"
DRIVER = f"mc-guide-{VERSION}-test.jar"
PROJECTS = f"mc-guide-projects-{VERSION}.jar"
QUESTIONS = f"mc-guide-questions-{VERSION}.jar"
TRACES = ("bare", "idle", "browse")
PREVIOUS_CASES = (*TRACES, "order", "transit", "village", "handbook", "field", "minimal")
HOME_CASES = (*PREVIOUS_CASES, "homes", "homefield", "homekit")
PROJECTION_CASES = (*HOME_CASES, "projection", "projectionkit", "overlays")
CASES = (*PROJECTION_CASES, "workshop", "workshopui", "workshopkit", "survey", "structures", "gallery3", "motion", "linewatch")
HOMES = ("cottage", "glasshouse", "windmill", "boathouse", "library", "lighthouse")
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
    scenario = {"minimal": "field", "homekit": "homefield", "projectionkit": "projection",
                "workshopkit": "workshopui"}.get(name, name)
    prefixes = ("TRACE ", "BROWSE ", "SMOKE PASS ") if name in TRACES else (scenario.upper() + " ",)
    if name == "homes":
        prefixes += ("HOME ",)
    events = []
    for line in (path / "test.log").read_text(encoding="utf-8").splitlines():
        require("AssertionError" not in line, f"{name} failed assertion")
        require("Falling back to the diagram" not in line and "Project tracking stopped" not in line
                and "Workshop page error" not in line and "Stopped an unavailable" not in line
                and "Unreported exception thrown" not in line,
                f"{name} lost its preview")
        _, sep, marker = line.partition("MCGUIDE ")
        if sep and marker.startswith(prefixes):
            events.append("SMOKE PASS" if marker.startswith("SMOKE PASS ") else marker)
    return {"mods": mods, "events": events}


def check_order(events, atlas=None, previous=False):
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
    require(len(cells) == (30 if previous else 36) and ROUTES <= cells.keys(), "Missing drawings")
    require(all(len(h) == 4 and len(set(h.values())) == 1 for h in cells.values()), "Missing or divergent heading")
    totals = [(ROUTES, 3360, 9864), (cells.keys() - set(HOMES), 12149, 42252)]
    if not previous:
        require(set(HOMES) <= cells.keys(), "Missing homes")
        totals += [(HOMES, 2807, 10856), (cells, 14956, 53108)]
    for names, steps, placements in totals:
        require(sum(cells[n]["0"][0] for n in names) == steps
                and sum(sum(p for _, p in cells[n].values()) for n in names) == placements, "Placement totals")
    finals = (["ORDER FLUID PASS builds=20 sources=260",
               "ORDER PASS builds=120 placements=42252 sources=260 tilled=16"] if previous else
              ["ORDER FLUID PASS builds=24 sources=264",
               "ORDER PASS builds=144 placements=53108 sources=264 tilled=112"])
    require(events[-2:] == finals, "Order not complete")
    if atlas is not None:
        prefix = "const data = "
        data = json.loads(next(line for line in atlas.splitlines() if line.startswith(prefix))[len(prefix):].rstrip(";"))
        skip = {data["tile"][name] for name in ("CHECK", "AIR", "WATER", "LAVA", "FARMLAND", "HEAD", "DOOR_TOP")}
        if not previous:
            skip.add(data["tile"]["WOOD_TOP"])
            require(tuple(data["homes"]) == HOMES, "Missing gallery")
            for plan in data["drawings"]:
                if plan["id"] not in HOMES:
                    continue
                model = data["homes"][plan["id"]]
                require(model["guide"]["name"] == plan["name"], "Stale home name")
                final = {}
                for i, (x, y, z, tile, *_) in enumerate(plan["steps"]):
                    if tile not in {data["tile"]["CHECK"], data["tile"]["AIR"]}:
                        final[(x, y, z)] = i
                require({box[0] for box in model["boxes"]} == set(final.values()), "Stale home geometry")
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


def check_homes(events):
    rooms = ["HOME cottage doors=5 chest=27 bedSide=1 smoke=1",
             "HOME glasshouse hydrated=24 mature=24 minBlockLight=9",
             "HOME windmill accessible=16 slots=432",
             "HOME library active=15 level=30",
             "HOME boathouse water=80 lanes=3 boatMoves=192",
             "HOME lighthouse climbable=15 exits=2 lamp=15"]
    rooms += ["HOME captured " + name for name in HOMES]
    rooms += ["HOME visit survival=1 mature=1 slots=27 level=30 spent=0 resumes=3",
              "HOMES PASS builds=6 hydrated=24 slots=432 power=30 lanes=3 ladder=15"]
    require(events["homes"] == rooms, "Missing finished building or in-game visit")
    field = events["homefield"]
    expected = [f"HOMEFIELD preview {name} views=4 interior=1 unchanged=1" for name in HOMES]
    require(field[:6] == expected and len(field) == 12, "In-game gallery")
    picked = re.fullmatch(r"HOMEFIELD picked roof turns=1 step=(\d+)", field[6])
    require(picked and 0 < int(picked[1]) < 276
            and field[7:] == ["HOMEFIELD upside-down", "HOMEFIELD wrong-direction", "HOMEFIELD pending",
                                    f"HOMEFIELD advanced step={int(picked[1]) + 1}",
                                    "HOMEFIELD PASS previews=6 angles=24 interiors=6 picked=1 corrections=2 placed=1 restored=1"],
            "Missing rotated stair corrections, server acknowledgement or survival return")
    require(events["homekit"] == field, "Home guidance changed without questions")


TEXTURE_CONTROLS = "PROJECTION textures=vanilla opacity=3 survey=toggle cancel=clean reload=1"
RESTORED_GOAL = "PROJECTION handbook=build.plan after=cancel+pause"
HOME_STATES = dict(zip(HOMES, (274, 353, 661, 208, 552, 673)))


def check_materials(shots):
    require(len(shots) == 44 and shots[0] == "OVERLAYS models headings=144 cells=53432 tiles=99",
            "Missing overlay model checks")
    frames, checked = [], set()
    for line in shots[1:]:
        if not line.startswith("OVERLAYS material "):
            frames.append(line)
            continue
        m = re.fullmatch(r"OVERLAYS material (\w+) states=(\d+) alpha=204 samples=(\d+) close=(\d+) error=(\d+)", line)
        require(m and m[1] in HOME_STATES and m[1] not in checked and frames
                and frames[-1].startswith("OVERLAYS frame " + m[1] + " "), "Unexpected material comparison")
        states, count, close, error = map(int, m.groups()[1:])
        require(states == HOME_STATES[m[1]] and 674 <= count <= 52000 and 9 * count <= 10 * close <= 10 * count
                and 91 * (count - close) <= error < count * 45, "Invalid material comparison for " + m[1])
        checked.add(m[1])
    require(checked == set(HOMES), "Missing material comparison")
    return frames


def check_projection(events, textured=True):
    required = ["PROJECTION trial=move+turn cancel=clean restore=1 commit=1",
                "PROJECTION layer=0 correct=1 wrong=1 missing=visible",
                "PROJECTION keys=3 filters=3 stock=main+offhand pending=1 confirmed=1",
                "PROJECTION aim=material+error blocked=1 hudHidden=1 labelsOff=1",
                "PROJECTION PASS modes=4 controls=3 restored=1"]
    if textured:
        required.insert(1, TEXTURE_CONTROLS)
        required.insert(-1, RESTORED_GOAL)
    require(events["projection"] == required, "Incomplete projection trial")
    require(events["projectionkit"] == required, "Projection changed without questions")
    shots = check_materials(events["overlays"]) if textured else events["overlays"]
    require(len(shots) == 37 and shots[-1] == "OVERLAYS PASS drawings=36 pairs=36 homes=6",
            "Missing overlay frames")
    plans = {s.split()[2] for s in events["order"] if s.startswith("ORDER BUILD ")}
    for i, line in enumerate(shots[:-1]):
        frame = re.fullmatch(r"OVERLAYS frame (\w+) turn=([0-3]) sampled=(\d+)", line)
        require(frame and frame[1] in plans and int(frame[2]) == (0 if frame[1] in HOMES else i % 4)
                and 674 <= int(frame[3]) <= 52000, "Missing or unchanged overlay")
        plans.remove(frame[1])
    require(not plans, "Missing projected plans")


def check_workshop(events):
    """Bind actual renders to the full set of distinct designs, not only a summary."""
    require(events["workshop"] == [
        "WORKSHOP drawings=36 architecture=36 poses=8 palettes=6 roofs=36 formats=2",
        "WORKSHOP transfers=4 filter+bypass+storage",
        "WORKSHOP lessons=15 physical=120 checks=504", "WORKSHOP predictions=4904", "WORKSHOP PASS"], "Workshop bench")
    actions = ["WORKSHOPUI preview=night+mirror+explode lesson=adder controls=JGHK restored=1",
               "WORKSHOPUI handoff=classic book=1 gather=return audit=missing",
               "WORKSHOPUI corners=2 exports=2 chest=3+5 observed=30s", "WORKSHOPUI PASS"]
    for kit in ("workshopui", "workshopkit"):
        require(events[kit] == actions, kit + ": workshop visit or goal restoration")
    require(events["survey"] == ["SURVEY errors=hopper+delay+mode+dot+wire+external",
                                 "SURVEY repairs=6 occluded=unknown", "SURVEY filter=manual+renamed+41", "SURVEY vanilla-poses=125",
                                 "SURVEY stand=1 supports=3 occupied=warn",
                                 "SURVEY supply=missing+skip+restock+return",
                                 "SURVEY hand=1 pending=1 server=gold_block advanced=1 stopped=manual",
                                 "SURVEY accepted=manual restored=1", "SURVEY PASS"], "Workshop survey")
    builds = events["structures"]
    require(len(builds) == 1 and re.fullmatch(r"STRUCTURES PASS designs=36 builds=76 placed=\d+", builds[0])
            and 40_000 <= int(builds[0].split("=")[-1]) <= 100_000, "Workshop support checks")
    check_gallery(events)
    check_linewatch(events["linewatch"])


def check_linewatch(rows):
    require(len(rows) == 13 and rows[0] == "LINEWATCH slept=3 filter=41 warehouse=0"
            and rows[-1] == "LINEWATCH PASS", "Incomplete production trial")
    golems = blocks = 0
    for minute, row in enumerate(rows[1:11], 1):
        match = re.fullmatch(r"LINEWATCH minute=(\d+) golems=(\d+) blocks=(\d+)", row)
        require(match and int(match[1]) == minute and int(match[2]) >= golems and int(match[3]) >= blocks,
                "Non-monotone server samples")
        golems, blocks = int(match[2]), int(match[3])
    require(golems >= 3 and 0 < 9 * blocks <= 5 * golems, "Invalid production totals")
    client = re.fullmatch(r"LINEWATCH measured=(\d+) net=(\d+) ms=(\d+) samples=(\d+) gaps=0 rate=(\d+\.\d{2})",
                          rows[-2])
    require(client and int(client[1]) == int(client[2]) == blocks and int(client[3]) >= 600_000
            and int(client[4]) >= 400 and abs(float(client[5]) - blocks * 3_600_000 / int(client[3])) <= .0051,
            "Meter and server disagree")


def check_gallery(events):
    art = ("keep inn smith wall shrine zen spring goju court canal gazebo pagoda villa flats pool mall factory "
           "clock shop mage tree sky mine vault dungeon grotto dome port sloop roof living kitchen storage flower pond path")
    bases = "iron mob farm works nether"
    courses = "wire not repeat compare observe push slime gate clock sort craft door fly bit add"
    diagrams = [f"art-{n}" for n in art.split()] + [f"base-{n}" for n in bases.split()]
    labs = [f"lesson-{n}" for n in courses.split()]
    sizes = {}
    for key, scenes, minimum, completion in [
        ("gallery3", diagrams + labs, 160, "GALLERY3 PASS architecture=36 bases=5 courses=15"),
        ("motion", labs, 20, "MOTION PASS pairs=15")]:
        frames = events[key]
        require(len(frames) == len(scenes)+1 and frames[-1] == completion, f"{key}: partial run")
        for scene, record in zip(scenes, frames):
            match = re.fullmatch(fr"{key.upper()} {scene} blocks=(\d+) visible=(\d+)", record)
            require(match and minimum <= int(match[2]) <= 1440*936 and 1 <= int(match[1]) <= 8191,
                    f"{key}: missing model or unchanged frame for {scene}")
            require(sizes.setdefault(scene, match[1]) == match[1], f"{key}: different model for {scene}")
    return {k: int(v) for k, v in sizes.items()}


def cases(version):
    return {"0.4.0-beta.6": PREVIOUS_CASES, "0.4.0-beta.7": HOME_CASES,
            "0.4.0-beta.8": PROJECTION_CASES, "0.4.0-beta.9": PROJECTION_CASES, VERSION: CASES}[version]


def verify(records, network=None, atlas=None, version=VERSION):
    previous = version == "0.4.0-beta.6"
    require(set(records) == set(cases(version)), "Incomplete route trials")
    hashes = {} if network is None else network.copy()
    events = {}
    for name, record in records.items():
        mods = record["mods"]
        fabric, = [k for k in mods if k.startswith("fabric-api-")]
        expected = {fabric, CORE, DRIVER}
        if name != "bare":
            expected.add(PROJECTS)
        if name not in ("bare", "minimal", "homekit", "projectionkit", "workshopkit"):
            expected.add(QUESTIONS)
        expected = {jar.replace(VERSION, version) for jar in expected}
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
        labels = "41 150 199 520 600" if previous else "41 glasshouse 150 199 520 600"
        if version == VERSION:
            labels = labels.replace("41 glasshouse", "41 workshop glasshouse")
        visits = ["BROWSE " + t for t in labels.split()] if name == "browse" else []
        require([s for s in events[name] if s.startswith("BROWSE ")] == visits, name + ": visits")
    check_order(events["order"], atlas, previous)
    check_tasks(events)
    if not previous:
        check_homes(events)
    if version in ("0.4.0-beta.8", "0.4.0-beta.9", VERSION):
        check_projection(events, textured=version != "0.4.0-beta.8")
    if version == VERSION:
        check_workshop(events)


def bundled(folder=DATA, version=VERSION):
    return {name: json.loads((folder / (name + ".json")).read_text(encoding="utf-8"))
            for name in cases(version)}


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
        print("PASS 23 trials: survival, classic builds, workshop, lessons, diagnostics, holograms and output meter")


if __name__ == "__main__":
    main()
