"""Check tower recovery experiments, with and without reopening the trial world."""
import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path
import re

from check_production import DAY, MINUTE, FARMS, check_farm, number, read_trial, require

TOWERS = ("natural", "creeper")
ARMS = ("near", "nearclear", "far", "farclear")
CONDITIONS = [(0, False), (0, True), (-26, False), (-26, True)]


def validate(rows, source, *, continuous=False):
    require(len(rows) == DAY // MINUTE + 1, "Need exactly one day, including minute zero")
    first = rows[0]
    if not continuous:
        for key in ("ledger", "save"):
            require(re.fullmatch("[a-f0-9]{64}", source[key]), "Missing source digest")
    delay = number(first["age"], "age") - number(source["last_age"], "last_age")
    require((delay == 0 if continuous else 0 < delay < 600)
            and first["day_time"] == number(source["last_tick"], "last_tick") + delay,
            "Initial world time differs from the source")
    require(first["stand_z"] in (0, -26) and type(first["unattended"]) is bool, "Unknown restart conditions")
    config = dict(days=1, towers="both", idle=False, period=600, mirror=False,
                  stand_z=int(first["stand_z"]), unattended=first["unattended"])
    previous = None
    ids = set()
    for index, row in enumerate(rows):
        tick = index * MINUTE
        require(all(type(row[k]) is type(v) and row[k] == v for k, v in config.items()), "Configuration changed")
        require(number(row["tick"], "tick") == tick
                and number(row["day_time"], "day_time") == first["day_time"] + tick
                and number(row["age"], "age") == first["age"] + tick, f"Clock gap at {tick}")
        ms = number(row["elapsed_ms"], "elapsed_ms")
        require(not previous or ms > previous["elapsed_ms"], "Elapsed time did not increase")
        collect = not config["unattended"] and tick % 6000 == 0
        require(row["collect"] is collect, f"Pickup cadence at {tick}")
        for name in FARMS:
            farm = row[name]
            check_farm(name, farm, previous[name] if previous else None, tick,
                       collect and name in TOWERS, 600, False, restart=True)
            alive = number(farm["initial_alive"], "initial_alive")
            require(alive <= min(farm["alive"], first[name]["initial_alive"]), "Impossible survivor count")
            require("initial_ids" not in farm or not tick, "Unexpected census")
            if not tick:
                cohort = farm["initial_ids"]
                require(isinstance(cohort, list) and not ids.intersection(cohort)
                        and len(set(cohort)) == len(cohort) == sum(farm["seen"].values())
                        and all(re.fullmatch("[a-f0-9-]{36}", uid) for uid in cohort)
                        and alive == farm["alive"] and farm["arrived"] == 0, "Invalid starting population")
                ids.update(cohort)
        previous = row
    return delay


def summarize(name, rows):
    start, end = rows[0][name], rows[-1][name]
    incoming = Counter()
    for before, after in zip(rows, rows[1:]):
        inventory = Counter(before[name]["chest"]) - Counter(before[name]["removed"])
        incoming.update(Counter(after[name]["chest"]) - inventory)
    remaining = Counter(end["chest"]) - Counter(end["removed"])
    require(incoming + Counter(start["chest"]) == remaining
            + sum((Counter(row[name]["removed"]) for row in rows), Counter()), "Chest inventory mismatch")
    # Isolate net additions across the whole collection system from draining the old queue.
    change = incoming + Counter(end["hopper"])
    require(Counter(start["hopper"]) <= change, "Impossible before/after hopper balance")
    change.subtract(start["hopper"])
    seen = Counter(end["seen"]) - Counter(start["seen"])
    return dict(initial=start["seen"], initial_left=end["initial_alive"], new=seen,
                arrived=end["arrived"], start_hopper=sum(start["hopper"].values()),
                end_hopper=sum(end["hopper"].values()), chest_in=incoming.total(),
                system_in=change.total(), system_powder=change["gunpowder"],
                faults=sum(end[k] for k in ("wet_faults", "dry_faults", "lit")))


def continuous(folder):
    """Validate the two follow-ups starting on the exact end tick of the preceding ledger."""
    base = folder / "production.jsonl"
    compressed = folder / "production.jsonl.gz"
    require(base.exists() != compressed.exists(), "Supply exactly one baseline ledger")
    report, rows = read_trial(base if base.exists() else compressed)
    require(report["unattended"] and not report["idle"] and report["period"] == 600
            and not report["stand_z"] and not report["mirror"] and report["towers"] == "both",
            "Expected a standard unattended baseline")
    previous = rows[-1]
    result = {"ledger": report["sha256"], "days": report["days"]}
    for phase, z in (("collect", 0), ("move", -26)):
        rows = [json.loads(line) for line in (folder / (phase + ".jsonl")).read_bytes().splitlines()]
        source = dict(last_age=previous["age"], last_tick=previous.get("day_time", previous["tick"]))
        validate(rows, source, continuous=True)
        first = rows[0]
        require(first["stand_z"] == z and not first["unattended"], "Wrong intervention")
        for name in FARMS:
            require(first[name]["chest"] == Counter(previous[name]["chest"]) - Counter(previous[name]["removed"])
                    and first[name]["hopper"] == previous[name]["hopper"], f"Unmatched {name} inventories at {phase}")
        previous = rows[-1]
        result[phase] = dict(elapsed_ms=previous["elapsed_ms"] - first["elapsed_ms"],
                             towers={name: summarize(name, rows) for name in TOWERS})
    return result


def read_arm(folder):
    source = json.loads((folder / "source.json").read_text(encoding="utf-8"))
    rows = [json.loads(line) for line in (folder / "restart.jsonl").read_bytes().splitlines()]
    delay = validate(rows, source)
    first = rows[0]
    joins = first["during_join"]
    require(isinstance(joins, dict) and not any("during_join" in row for row in rows[1:]), "Unexpected load trace")
    for uid, trace in joins.items():
        require(re.fullmatch("[a-f0-9-]{36}", uid) and trace["tower"] in TOWERS
                and re.fullmatch("[a-z0-9_]+", trace["species"]), "Invalid entity during load")
        seen, landed = (number(trace[key], key) for key in ("seen", "landed"))
        require(source["last_age"] < seen <= first["age"] and (not landed or seen < landed <= first["age"]),
                "Entity event outside the load window")
    for name in TOWERS:
        observed = Counter(joins[uid]["species"] for uid in first[name]["initial_ids"]
                           if uid in joins and joins[uid]["tower"] == name)
        require(observed == first[name]["seen"], "Starting cohort not observed while loading")
    return dict(during_join=joins, stand_z=first["stand_z"], collect=not first["unattended"], source=source, delay=delay,
                elapsed_ms=rows[-1]["elapsed_ms"] - first["elapsed_ms"],
                census={name: {k: first[name][k] for k in ("initial_ids", "initial_alive", "seen", "chest", "hopper")}
                        for name in TOWERS},
                towers={name: summarize(name, rows) for name in TOWERS})


def compare(arms, trial, last):
    require(len(arms) == 4, "Need all four combinations")
    lookup = {(a["stand_z"], a["collect"]): a for a in arms}
    require(set(lookup) == set(CONDITIONS), "Repeated or missing condition")
    first = arms[0]
    source = first["source"]
    require(source["ledger"] == trial["sha256"] and source["last_age"] == last["age"]
            and source["last_tick"] == last["tick"], "Wrong original ledger")
    for arm in arms:
        require(arm["source"] == source, "Different save or ledger")
    # The same save can already differ at the first actionable frame. Compare the entities
    # actually observed in every join and surface any divergence, including draining hoppers.
    result = []
    common = set.intersection(*(set(a["during_join"]) for a in arms))
    for condition in CONDITIONS:
        arm = lookup[condition]
        row = {k: v for k, v in arm.items() if k not in ("census", "source", "during_join")}
        row["load"] = {}
        for name in TOWERS:
            start, end = arm["census"][name], last[name]
            ids = set(start["initial_ids"])
            require(all(arm["during_join"].get(uid, {}).get("tower") == name for uid in ids), "Census mismatch")
            # The insertion order of species in the exported report must not depend on Python's hash seed.
            traces = [arm["during_join"][uid] for uid in sorted(common) if arm["during_join"][uid]["tower"] == name]
            for uid in common:
                require(all(arm["during_join"][uid][k] == first["during_join"][uid][k]
                            for k in ("tower", "species")), "Load traces disagree")
            change = Counter(start["chest"]) + Counter(start["hopper"])
            change.subtract(Counter(end["chest"]) - Counter(end["removed"]) + Counter(end["hopper"]))
            require(all(n >= 0 for n in change.values()), "Inventory lost during reload")
            row["load"][name] = dict(before=end["alive"], at_start=start["initial_alive"],
                                     common=Counter(t["species"] for t in traces),
                                     landed=Counter(t["species"] for t in traces if t["landed"]),
                                     shared_at_start=len(ids & common), inventory_gain=+change,
                                     identical_start=all(a["census"][name] == start for a in arms))
        result.append(row)
    return result


def bundled(root):
    """Recheck a published set from the two separate baselines and all six additional days."""
    folder = root / "recovery"
    info = json.loads((folder / "manifest.json").read_text(encoding="utf-8"))
    expected = {f"{name}/{file}" for name in ARMS for file in ("restart.jsonl", "source.json")}
    expected.update(f"continuous/{f}" for f in ("production.jsonl.gz", "collect.jsonl", "move.jsonl"))
    require(set(info["files"]) == expected, "Missing or unexpected recovery records")
    for path in sorted(expected):
        require(hashlib.sha256((folder / path).read_bytes()).hexdigest() == info["files"][path],
                "Checksum mismatch: " + path)
    trial, rows = read_trial(root / "production" / "C.jsonl.gz")
    follow = continuous(folder / "continuous")
    require(trial["unattended"] and not trial["idle"] and trial["period"] == 600 and not trial["stand_z"]
            and not trial["mirror"] and trial["towers"] == "both" and trial["days"] == follow["days"] == 30,
            "Expected two 30-day unattended baselines")
    require(trial["sha256"] == info["source"] and follow["ledger"] == info["continuous"]
            and follow["ledger"] != trial["sha256"], "Mismatched or repeated baseline")
    arms = [read_arm(folder / name) for name in ARMS]
    require([(a["stand_z"], a["collect"]) for a in arms] == CONDITIONS, "Mislabeled restart folder")
    return dict(source=trial["sha256"], save=arms[0]["source"]["save"], continuous=follow,
                restart=compare(arms, trial, rows[-1]))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    modes = parser.add_mutually_exclusive_group()
    modes.add_argument("--bundled", action="store_true", help="Verify included restart and continuous trials")
    modes.add_argument("--continuous", type=Path, help="A --interventions directory, without reopening the world")
    parser.add_argument("ledger", type=Path, nargs="?", help="Original production.jsonl or compressed copy")
    parser.add_argument("folders", type=Path, nargs="*", help="Four restart directories")
    args = parser.parse_args()
    if args.continuous or args.bundled:
        if args.ledger or args.folders:
            parser.error("Do not supply additional ledgers with --bundled or --continuous")
        result = bundled(Path(__file__).resolve().parents[1] / "test-data") if args.bundled else continuous(args.continuous)
        print(json.dumps(result, indent=2))
        return
    if not args.ledger or len(args.folders) != 4:
        parser.error("Supply the original ledger and four restart folders, or use --continuous")
    trial, rows = read_trial(args.ledger)
    arms = [read_arm(folder) for folder in args.folders]
    print(json.dumps(compare(arms, trial, rows[-1]), indent=2))


if __name__ == "__main__":
    main()
