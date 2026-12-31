"""Cross-check an isolated campaign trace with the saved vanilla statistics and advancements."""
import argparse
import csv
import gzip
import hashlib
import json
import math
import re
import tempfile
from pathlib import Path


MILESTONES = {
    "STONE_TOOLS": "story/upgrade_tools",
    "IRON_TOOLS": "story/iron_tools",
    "NETHER": "story/enter_the_nether",
    "FORTRESS": "nether/find_fortress",
    "STRONGHOLD": "story/follow_ender_eye",
    "END": "story/enter_the_end",
    "DRAGON": "end/kill_dragon",
}


def check(condition, message):
    if not condition:
        raise SystemExit("FAIL " + message)


def contains_in_order(actual, expected):
    seq = iter(actual)
    for item in expected:
        check(item in seq, f"missing or out of order {item}")


# Repeating a visit or an early step is fine. Each checkpoint must be reached
# in the intended dimension after the previous verified checkpoint.
STAGES = (
    ("overworld", ("wood.log", "craft.wooden_pickaxe", "stone.gather", "craft.stone_pickaxe",
                   "iron.mine", "iron.wait", "iron.take", "craft.iron_pickaxe", "craft.shield",
                   "craft.diamond_pickaxe", "portal.mine", "portal.build", "portal.light", "portal.enter")),
    ("the_nether", ("nether.land", "nether.blaze", "nether.return")),
    ("overworld", ("craft.blaze_powder", "craft.ender_eye", "eyes.trace", "eyes.fill", "end.prepare")),
    ("the_end", ("dragon.land", "dragon.crystal", "dragon.fight", "done.DRAGON")),
)


def checkpoints(rows):
    verified = []
    events = iter(rows)
    for dimension, stage in STAGES:
        for hint in stage:
            row = next((r for r in events if r["hint"] == hint and r["dimension"] == dimension), None)
            check(row is not None, f"missing or out of order {hint} in {dimension}")
            verified.append(row)
    return verified


def observed_eye_launch(rows, require_follow):
    """Inventory changes may arrive a few ticks before the confirmed launch reaches the HUD."""
    searching = False
    for index, row in enumerate(rows):
        if row["dimension"] != "overworld" or "STRONGHOLD" in row["advancements"]:
            searching = False
            continue
        if index and rows[index - 1]["deaths"] != row["deaths"]:
            searching = False
        if row["hint"] == "eyes.trace" and int(row["eyes"]) > 0:
            searching = True
        if not searching or index == 0:
            continue
        before = rows[index - 1]
        if (before["dimension"] != "overworld" or before["deaths"] != row["deaths"]
                or int(before["eyes"]) - int(row["eyes"]) != 1):
            continue
        # The first development build did not have a separate in-flight hint.
        if not require_follow and before["hint"] == "eyes.trace":
            return True
        for j in range(index, len(rows)):
            candidate = rows[j]
            if (int(candidate["tick"]) - int(row["tick"]) > 20
                    or candidate["dimension"] != "overworld" or "STRONGHOLD" in candidate["advancements"]
                    or candidate["deaths"] != row["deaths"] or candidate["eyes"] != row["eyes"]):
                break
            if candidate["hint"] == "eyes.follow":
                return True
    return False


def observed_frame_fill(rows, slots):
    """Check a controlled single registration with one placement per visible count."""
    remaining = slots
    initial = None
    verified = False
    for row in rows:
        hint = row["hint"]
        if initial is None:
            if hint != "eyes.fill" or "STRONGHOLD" not in row["advancements"]:
                continue
            initial = previous_eyes = int(row["eyes"])
            deaths = row["deaths"]
        if (row["dimension"] != "overworld" or row["deaths"] != deaths
                or "STRONGHOLD" not in row["advancements"]):
            return False
        eyes = int(row["eyes"])
        # Counted frames are a controlled trial, with no trades, storage or replenishment.
        if not 0 <= previous_eyes - eyes <= 1:
            return False
        previous_eyes = eyes
        if hint == "end.prepare":
            return verified and eyes == initial - slots
        if hint == "eyes.verify":
            if remaining or eyes != initial - slots:
                return False
            verified = True
        elif hint == "eyes.fill":
            if verified:
                return False
            match = re.search(r"剩余 (\d+) 个空槽", row["action"])
            if not match:
                return False
            count = int(match[1])
            # The inventory can change before the next refresh of the displayed count.
            if count == remaining and remaining > 0 and eyes == initial - slots + count:
                remaining -= 1
            elif (count != remaining + 1 or count > slots
                  or eyes not in (initial - slots + count, initial - slots + count - 1)):
                return False
        elif hint != "-" and not hint.startswith("danger."):
            # A return to stronghold.room followed by re-registration can otherwise
            # look indistinguishable from a perfect countdown.
            return False
    return False


def quiet_return(rows, pass_tick):
    """The trace only records changes. Material transfers do not break HUD silence."""
    if not rows or pass_tick < int(rows[-1]["tick"]):
        return False
    for row in reversed(rows):
        if (row["dimension"] != "overworld" or row["hint"] != "-"
                or "DRAGON" not in row["advancements"] or row["deaths"] != rows[-1]["deaths"]):
            return False
        # The first quiet tick counts as tick one in CampaignAudit.
        if pass_tick - int(row["tick"]) + 1 >= 60:
            return True
    return False


def check_settings(lines, name, random_seed, commitment=None):
    settings = "survival easy structures=true cheats=false bonusChest=false"
    reveals = [line for line in lines if line.startswith("# reveal")]
    if random_seed:
        check(len(reveals) == 1 and len(lines) >= 3 and lines[-2] == reveals[0]
              and lines[-1].startswith("# MCGUIDE CAMPAIGN PASS "), "expected a single seed reveal at completion")
        match = re.fullmatch(r"# reveal seed=(-?[0-9]{1,19})", reveals[0])
        check(match and -(1 << 63) <= int(match[1]) < (1 << 63)
              and str(int(match[1])) == match[1], "invalid random seed")
        digest = hashlib.sha256(f"{name}\n{match[1]}".encode("utf-8")).hexdigest()
        if commitment is not None:
            check(digest == commitment, "campaign does not match the SHA-256 recorded at launch")
        seed = "random-sha256=" + digest
    else:
        check(commitment is None, "--commitment requires --random-seed")
        check(not reveals, "unexpected seed reveal")
        seed = "seed=3125476"
    check(lines and lines[0] == f"# {name} {seed} {settings}", "world name, seed or initial settings mismatch")
    return int(match[1]) if random_seed else 3125476


def check_resumes(lines, random_seed):
    """Keep recovery gaps explicit. Timed checks cannot span a lost connection."""
    resumes = []
    for i, line in enumerate(lines):
        if not line.startswith("# resume"):
            continue
        match = re.fullmatch(r"# resume reason=cloud-restart afterInput=(\d+) lastChangeTick=(\d+) "
                             r"deaths=(\d+) lastChangeAge=(\d+) loadedAge=(\d+) commitment=verified", line)
        check(random_seed and match and 0 < i < len(lines) - 1, "invalid campaign resume")
        check("# empty inventory" in lines[:i] and "# credits" not in lines[:i], "resume outside gameplay")
        request, tick, deaths, age, loaded = map(int, match.groups())
        check(request > (resumes[-1] if resumes else 0) and age <= loaded, "out-of-order resume")
        before, after = [record.split("\t") for record in (lines[i - 1], lines[i + 1])]
        check(before[:4] == [str(tick), str(age), "overworld", str(deaths)]
              and after[:4] == [str(tick + 1), str(loaded), "overworld", str(deaths)],
              "resume does not match adjacent observations")
        check(not any("\teyes.trace\t" in event or "\teyes.fill\t" in event
                      or "\tthe_end\t" in event for event in lines[:i]), "resume after eye search began")
        resumes.append(request)
    return resumes


def pearl_evidence(rows, stats, progress):
    """Require pearls before the eyes. Direct trades don't increment picked_up."""
    pickups = stats.get("minecraft:picked_up", {}).get("minecraft:ender_pearl", 0)
    trades = stats.get("minecraft:custom", {}).get("minecraft:traded_with_villager", 0)
    trade_done = progress.get("minecraft:adventure/trade", {}).get("done", False)
    for row in rows:
        if int(row["eyes"]) > 0:
            break
        if int(row["pearls"]) > 0 and (pickups > 0 or
                (trades > 0 and trade_done and "TRADED" in row["advancements"])):
            return True
    return False


def verify(path, require_follow=False, frames=None, random_seed=False, commitment=None):
    lines = path.read_text(encoding="utf-8").splitlines()
    world_seed = check_settings(lines, path.stem, random_seed, commitment)
    if commitment is not None:
        print("verified launch SHA-256", commitment)
    check(lines.count("# empty inventory") == 1 and lines.count("# credits") == 1,
          "start or credits missing or repeated")
    check(lines[-1].startswith("# MCGUIDE CAMPAIGN PASS "), "no verified return")
    for request in check_resumes(lines, random_seed):
        print("verified same-save recovery record after input", request, "(recorded ticks exclude the gap)")
    rows = list(csv.DictReader((s for s in lines if not s.startswith("#")), delimiter="\t"))
    check(len(rows) > 1 and rows[-1]["hint"] == "-", "expected a quiet HUD after returning")
    check(rows[0]["dimension"] == rows[-1]["dimension"] == "overworld", "wrong starting or ending dimension")
    check(all(int(a["tick"]) < int(b["tick"]) for a, b in zip(rows, rows[1:])), "unordered trace")
    check(rows[0]["deaths"] == "0", "unexpected initial death count")
    check(all(int(b["deaths"]) - int(a["deaths"]) in (0, 1) for a, b in zip(rows, rows[1:])),
          "non-continuous death counter")
    check(lines[-1].split()[4] == "deaths=" + rows[-1]["deaths"], "inconsistent final death count")
    check(int(lines[-1].split("tick=")[-1]) >= int(rows[-1]["tick"]), "record ended before final event")
    contains_in_order((r["dimension"] for r in rows),
                      ["overworld", "the_nether", "overworld", "the_end", "overworld"])
    ordered = checkpoints(rows)
    print("verified", len(ordered), "ordered checkpoints in their dimensions")
    before_credits = lines[:lines.index("# credits")]
    check(any("\tthe_end\t" in row and "\tdone.DRAGON\t" in row for row in before_credits),
          "no verified exit instruction before credits")
    check(any(row["dimension"] == "the_nether" and int(row["rods"]) > 0 for row in rows),
          "no blaze rods observed in the Nether")
    check(any(row["dimension"] == "overworld" and row["hint"] == "eyes.trace"
              and int(row["eyes"]) > 0 for row in rows), "no usable eye during stronghold search")
    check(observed_eye_launch(rows, require_follow), "no verified eye launch during the search")
    check(any(row["dimension"] == "overworld" and row["hint"] == "eyes.fill"
              and "STRONGHOLD" in row["advancements"] for row in rows), "no frame check in the stronghold")
    if frames is not None:
        check(observed_frame_fill(rows, frames), "incomplete frame sequence or inventory mismatch")
        print("verified", frames, "frame counts and portal confirmation")
    after_credits = rows[sum(line[:1].isdigit() for line in before_credits):]
    check(quiet_return(after_credits, int(lines[-1].split("tick=")[-1])),
          "missing 60 quiet Overworld ticks after credits")
    print("verified 60 quiet ticks after credits")
    for row in rows:
        dimension = row["dimension"]
        if dimension in ("the_nether", "the_end"):
            check(not row["hint"].startswith(("night.", "home.")), "unsafe shelter prompt")
        if dimension == "the_end" and row["hint"] == "done.DRAGON":
            check("DRAGON" in row["advancements"], "dragon confirmation preceded the advancement")

    world = path.parent / "saves" / path.stem
    files = list((world / "stats").glob("*.json"))
    check(len(files) == 1, "expected the matching single-player save and one player")
    stats = json.loads(files[0].read_text(encoding="utf-8"))["stats"]
    progress = json.loads((world / "advancements" / files[0].name).read_text(encoding="utf-8"))
    check(stats.get("minecraft:custom", {}).get("minecraft:deaths", 0) == int(rows[-1]["deaths"]),
          "death count mismatch")
    for mark, advancement in MILESTONES.items():
        check(mark in rows[-1]["advancements"], f"client did not see {mark}")
        check(progress.get("minecraft:" + advancement, {}).get("done"), f"missing {advancement}")
    for advancement in ("story/smelt_iron", "story/mine_diamond", "story/form_obsidian", "nether/obtain_blaze_rod"):
        check(progress.get("minecraft:" + advancement, {}).get("done"), f"missing {advancement}")
    check(stats.get("minecraft:mined", {}).get("minecraft:obsidian", 0) >= 10,
          "not enough mined obsidian for the specified route")
    check(pearl_evidence(rows, stats, progress), "no pearls and pickup/trade evidence before crafting eyes")
    print("picked_up ender_pearl", stats.get("minecraft:picked_up", {}).get("minecraft:ender_pearl", 0))
    for category, names in {
        "crafted": ["wooden_pickaxe", "stone_pickaxe", "iron_pickaxe", "diamond_pickaxe",
                    "shield", "blaze_powder", "ender_eye"],
        "mined": ["obsidian"],
        "killed": ["blaze", "ender_dragon"],
        "picked_up": ["raw_iron", "blaze_rod"],
        "used": ["ender_eye", "bow"],
    }.items():
        for name in names:
            amount = stats.get("minecraft:" + category, {}).get("minecraft:" + name, 0)
            check(amount > 0, f"missing statistic {category}/{name}")
            print(category, name, amount)
    print("PASS", path.stem, len(rows), "events", rows[-1]["deaths"], "deaths")
    return world_seed


def count_empty_frames(observation):
    """Count from first-hit block observations, independently of the G menu and the trace."""
    blocks = {}
    empty = 0
    for line in observation.splitlines():
        match = re.fullmatch(r"(-?\d+) (-?\d+) (-?\d+) Block\{minecraft:end_portal_frame\}"
                             r"\[eye=(true|false),facing=(north|south|east|west)\]", line)
        check(match, "expected a visible portal frame")
        point = tuple(map(int, match.group(1, 2, 3)))
        check(point not in blocks, "duplicate frame position")
        blocks[point] = match[5]
        empty += match[4] == "false"
    check(len(blocks) == 12, "expected twelve distinct frames")
    x, y, z = map(min, zip(*blocks))
    expected = {}
    for i in (1, 2, 3):
        expected[x + i, y, z] = "south"
        expected[x + i, y, z + 4] = "north"
        expected[x, y, z + i] = "east"
        expected[x + 4, y, z + i] = "west"
    check(blocks == expected, "expected four inward-facing sides at the same height")
    return empty


def launch_record(launch, version):
    # beta.4 kept the test controller hashes alongside the core. beta.5 stored
    # those separately in protocol.sha256 in the full campaign archive.
    files = [f"mc-guide-0.4.0-{version}.jar"]
    if version == "beta.4":
        files += ["driver-test.jar", "Keys.java", "CampaignAudit.java", "Pilot.java", "launch.py"]
    check(len(launch) == 1 + len(files), "incomplete launch record")
    header = re.fullmatch(r"# (mcguide-survival-[0-9a-f-]{36}) random-sha256=([0-9a-f]{64}) "
                          r"survival easy structures=true cheats=false bonusChest=false", launch[0])
    check(header, "invalid random launch header")
    for line, file in zip(launch[1:], files):
        check(re.fullmatch(r"[0-9a-f]{64}  " + re.escape(file), line), f"incorrect launch entry for {file}")
    return header.groups()


def verify_flights(flights, used, frames):
    """Reconstruct bearings from the observed positions alone, without the seed or map."""
    check(len(flights) + frames == used, "eye throws and frame inserts do not balance vanilla uses")
    seen, rays = set(), []
    last = 0
    for flight in flights:
        batch, entity = flight["batch"], flight["entity"]
        check(type(batch) is int and batch > last and type(entity) is int and entity not in seen,
              "reordered throw or duplicate eye")
        last = batch
        seen.add(entity)
        points = flight["samples"]
        check(points and all(len(v) == 3 and all(type(c) in (int, float) and math.isfinite(c) for c in v)
                             for v in [flight["origin"], *points]), "bad flight observation")
        x, _, z = flight["origin"]
        # An eye may drift back slightly. Use its furthest visible horizontal sample.
        u, _, v = max(points, key=lambda p: math.hypot(p[0] - x, p[2] - z))
        dx, dz = u - x, v - z
        span = math.hypot(dx, dz)
        yaw = round(math.degrees(math.atan2(-dx, dz)), 2)
        check(0 < span < 16 and round(span, 2) == flight["span"] and yaw == flight["yaw"],
              "eye bearing or distance differs from samples")
        # Keep a brief sighting in the count, but do not extrapolate a very short line.
        if span >= 8:
            rays.append((x, z, dx, dz))
    meetings = []
    for i, (x, z, dx, dz) in enumerate(rays):
        for u, v, du, dv in rays[:i]:
            det = dx * dv - dz * du
            if abs(det) < 1e-6:
                continue
            t = ((u - x) * dv - (v - z) * du) / det
            s = ((u - x) * dz - (v - z) * dx) / det
            if t > 0 and s > 0:
                meetings.append((round(x + t * dx), round(z + t * dz)))
    check(meetings, "no forward intersection for the two recorded long flights")
    return meetings


def verify_bundled(root):
    """Re-run the normal verifier on the two compact, post-return evidence sets."""
    launches = set()
    seeds = set()
    for version in ("beta.4", "beta.5"):
        case = root / version
        launch = (case / "blind-commitment.txt").read_text(encoding="utf-8").splitlines()
        name, digest = launch_record(launch, version)
        check(name not in launches, "duplicate campaign")
        launches.add(name)
        frames = count_empty_frames((case / "frames-visible.txt").read_text(encoding="utf-8"))
        check(frames > 0, "this route requires filling at least one frame")
        flights = json.loads((case / "flights.json").read_text(encoding="utf-8"))
        print(version, "recorded core", launch[1].split()[0])
        # Only the trace and the two vanilla JSON documents are needed. The original
        # world and player files never enter the plugin or this temporary directory.
        with tempfile.TemporaryDirectory() as folder:
            trace = Path(folder) / (name + ".tsv")
            trace.write_bytes(gzip.decompress((case / "trace.tsv.gz").read_bytes()))
            for kind in ("stats", "advancements"):
                here = trace.parent / "saves" / name / kind
                here.mkdir(parents=True)
                (here / "trial.json").write_bytes(gzip.decompress((case / (kind + ".json.gz")).read_bytes()))
            seed = verify(trace, require_follow=True, frames=frames, random_seed=True, commitment=digest)
            stats = json.loads((trace.parent / "saves" / name / "stats/trial.json").read_bytes())["stats"]
            estimates = verify_flights(flights, stats["minecraft:used"]["minecraft:ender_eye"], frames)
            print("verified", len(flights), "throws, horizontal intersections", estimates)
            check(seed not in seeds, "same world seed in both recordings")
            seeds.add(seed)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--bundled", action="store_true", help="Check both completed random campaigns offline")
    parser.add_argument("trace", type=Path, nargs="?", help="build/guide-smoke/mcguide-survival-….tsv")
    parser.add_argument("--require-follow", action="store_true",
                        help="Require the post-throw eyes.follow prompt introduced during beta.4")
    parser.add_argument("--frames", type=int, choices=range(1, 13),
                        help="Check a single stronghold registration and each remaining slot count")
    parser.add_argument("--random-seed", action="store_true",
                        help="Require a random campaign header and verify its post-return seed reveal")
    parser.add_argument("--commitment", help="Compare against the random-sha256 saved independently at launch")
    args = parser.parse_args()
    if args.bundled:
        if args.trace or args.require_follow or args.frames or args.random_seed or args.commitment is not None:
            parser.error("--bundled supplies its own traces, settings and frame counts")
        verify_bundled(Path(__file__).resolve().parents[1] / "test-data" / "campaign")
    elif args.trace:
        verify(args.trace, args.require_follow, args.frames, args.random_seed, args.commitment)
    else:
        parser.error("supply a trace or --bundled")
