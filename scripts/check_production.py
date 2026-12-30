"""Check the complete minute ledger from ProductionTrial and report actual chest delivery rates."""
import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path
import re
import statistics

DAY = 24_000
MINUTE = 1_200
VILLAGES = {"panic": 3, "social": 5}
FARMS = ("natural", "creeper", *VILLAGES)
KEYS = ("days", "mirror", "period", "unattended")


def require(ok, message):
    if not ok:
        raise ValueError(message)


def number(value, name):
    require(type(value) is int and value >= 0, f"{name} must be a nonnegative integer")
    return value


def counts(table, source):
    require(isinstance(table, dict), f"{source} must be an item breakdown")
    for key, value in table.items():
        require(re.fullmatch("[a-z0-9_]+", key) and number(value, source) > 0, f"Invalid count for {source} {key}")
    return Counter(table)


def check_farm(name, current, previous, tick, collect, period):
    tag = f"{name} @ {tick}"
    chest, removed, hopper, seen = (counts(current[k], tag + "/" + k)
                                    for k in ("chest", "removed", "hopper", "seen"))
    slots = number(current["slots"], "slots")
    require(len(chest) <= slots <= 27 and slots <= chest.total() <= 64 * slots, f"{tag}: slot count")
    require(hopper.total() <= (18 if name in VILLAGES else 32) * 5 * 64, f"{tag}: hopper capacity")
    require(removed == (chest if collect else {}), f"{tag}: incorrect pickup")
    arrived = number(current["arrived"], "arrived")
    require(arrived <= seen.total() and number(current["alive"], "alive") <= seen.total(),
            f"{tag}: inconsistent entity counts")
    require(number(current["oldest_ticks"], "oldest_ticks") <= number(current["max_age_ticks"], "max_age_ticks")
            <= tick, f"{tag}: inconsistent age")
    if not previous:
        require(not (chest or hopper or seen), f"{tag}: nonempty initial state")
    else:
        require(Counter(previous["chest"]) - Counter(previous["removed"]) <= chest,
                f"{tag}: unexplained inventory loss")
        require(Counter(previous["seen"]) <= seen and arrived >= previous["arrived"]
                and current["max_age_ticks"] >= previous["max_age_ticks"], f"{tag}: counters decreased")

    if name in VILLAGES:
        require(set(seen) <= {"iron_golem"}, f"{tag}: golem counters")
        require(set(chest | hopper) <= {"iron_ingot", "poppy"}, f"{tag}: unexpected material")
        slept = number(current["slept"], "slept")
        require(slept <= VILLAGES[name], f"{tag}: too many sleepers")
        require(slept == 0 or tick > 0 and (tick % DAY == 0 or tick % DAY >= DAY // 2),
                f"{tag}: invalid night")
        full = (previous["full_nights"] if previous else 0) + (tick % DAY == 0 and slept == VILLAGES[name])
        require(number(current["full_nights"], "full_nights") == full, f"{tag}: bad night count")
        switches = sum(max(0, (tick - t) // DAY) for t in (500, 11500)) if name == "panic" else 0
        require(number(current["switches"], "switches") == switches, f"{tag}: incorrect lever timing")
        metrics = ("shutter_faults",)
    else:
        cycles = (tick + period - 580) // period
        require(number(current["cycles"], "cycles") == cycles, f"{tag}: incorrect flush count")
        metrics = ("wet_faults", "dry_faults", "lit")
    for key in metrics:
        require(number(current[key], key) >= (previous[key] if previous else 0), f"{tag}: {key} decreased")


def validate(rows):
    require(rows, "Empty trial")
    first = rows[0]
    days = number(first["days"], "days")
    period = number(first["period"], "period")
    require(1 <= days <= 60 and period in (600, 1200, 2400), "Invalid days or period")
    require(type(first["mirror"]) is bool and type(first["unattended"]) is bool, "Invalid trial flags")
    config = {k: first[k] for k in KEYS}
    # Early ledgers have only one supported waiting cell, centred on z=0.
    stand_z = first.get("stand_z", 0)
    require(type(stand_z) is int and stand_z in (0, -26), "Invalid waiting position")
    require(len(rows) == 1 + (days + 1) * DAY // MINUTE, "Missing minutes or incomplete trial")
    previous = None
    for i, row in enumerate(rows):
        tick = i * MINUTE
        require(all(type(row[k]) is type(v) and row[k] == v for k, v in config.items()), "Configuration changed")
        require(("stand_z" in first) == ("stand_z" in row) and type(row.get("stand_z", 0)) is int
                and row.get("stand_z", 0) == stand_z, "Waiting position changed")
        require(number(row["tick"], "tick") == tick and number(row["age"], "age") == first["age"] + tick,
                f"Clock discontinuity at {tick}")
        ms = number(row["elapsed_ms"], "elapsed_ms")
        require(not previous or ms > previous["elapsed_ms"], f"Elapsed time at {tick}")
        collect = tick > 0 and tick % 6000 == 0 and (tick <= DAY or not config["unattended"])
        require(row["collect"] is collect, f"Invalid pickup cadence at {tick}")
        for name in FARMS:
            check_farm(name, row[name], previous[name] if previous else None, tick, collect, period)
        previous = row
    config["stand_z"] = stand_z
    return config


def delivery(name, rows):
    """Attribute a delivery to the time it entered the chest. Never count material in transit."""
    current = Counter()
    for index, row in enumerate(rows):
        record = row[name]
        inventory = Counter(record["chest"])
        gain = inventory - current
        current = inventory - Counter(record["removed"])
        if row["tick"] > DAY:
            yield index, gain


def material(name, amounts):
    if name == "creeper":
        return amounts.get("gunpowder", 0)
    if name in VILLAGES:
        return amounts.get("iron_ingot", 0)
    return sum(amounts.values())


def group(samples, width):
    return [sum(samples[i:i + width], Counter()) for i in range(0, len(samples), width)]


def summarize(rows):
    config = validate(rows)
    baseline = DAY // MINUTE
    elapsed_ms = rows[-1]["elapsed_ms"] - rows[baseline]["elapsed_ms"]
    minutes = config["days"] * DAY // MINUTE
    result = dict(config, elapsed_ms=elapsed_ms, ticks=minutes * MINUTE,
                  tps=round(minutes * MINUTE * 1000 / elapsed_ms, 4), farms={})
    for name in FARMS:
        start, finish = (rows[i][name] for i in (baseline, -1))
        post = [row[name] for row in rows[baseline + 1:]]
        samples = [gain for _, gain in delivery(name, rows)]
        total = sum(samples, Counter())
        # A second calculation must agree without summing any intermediate chest snapshot.
        require(sum((Counter(item["removed"]) for item in post), Counter())
                + Counter(finish["chest"]) - Counter(finish["removed"]) == total, f"{name}: conservation")
        output = material(name, total)
        days = group(samples, DAY // MINUTE)
        day_counts = [material(name, day) for day in days]
        zero_windows = sum(material(name, s) == 0 for s in group(samples, 5))
        full = [i for i, item in enumerate(post, 1) if item["slots"] == 27]
        activity = [i for i, item in enumerate(samples, 1) if material(name, item)]
        report = {
            "chest": dict(sorted(total.items())),
            "primary": "iron_ingot" if name in VILLAGES else "gunpowder" if name == "creeper" else "all_items",
            "count": output, "per_game_hour": round(output * 60 / minutes, 2),
            "per_real_hour": round(output * 3_600_000 / elapsed_ms, 2),
            "daily": day_counts, "median_day": statistics.median(day_counts),
            "days_delivering": len(day_counts) - day_counts.count(0),
            "empty_5min": zero_windows,
            "first_output_min": activity[0] if activity else None,
            "last_output_min": activity[-1] if activity else None,
            "first_all_slots_used_min": full[0] if full else None,
            "max_slots": max(item["slots"] for item in post),
            "hopper_at_start": start["hopper"], "hopper_at_end": finish["hopper"],
            "max_queued": max(sum(item["hopper"].values()) for item in post),
            "seen": dict(Counter(finish["seen"]) - Counter(start["seen"])),
            "arrived": finish["arrived"] - start["arrived"],
            "alive_at_start": start["alive"], "alive_at_end": finish["alive"],
            "samples_with_entity_age_2400": sum(r["oldest_ticks"] >= 2400 for r in post),
            "longest_seen_ticks_including_warmup": finish["max_age_ticks"],
        }
        extra = ("full_nights", "switches", "shutter_faults") if name in VILLAGES else (
            "cycles", "wet_faults", "dry_faults", "lit")
        for key in extra:
            report[key] = finish[key] - start[key]
        result["farms"][name] = report
    return result


def read_trial(path):
    raw = path.read_bytes()
    rows = [json.loads(line) for line in raw.splitlines()]
    result = summarize(rows)
    result["sha256"] = hashlib.sha256(raw).hexdigest()
    return result, rows


def load(path):
    return read_trial(path)[0]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("files", type=Path, nargs="+", help="production.jsonl files")
    args = parser.parse_args()
    try:
        results = [load(path) for path in args.files]
    except (OSError, ValueError, KeyError, IndexError, TypeError) as error:
        parser.error(str(error))
    print(json.dumps(results, ensure_ascii=False, indent=2))


if __name__ == "__main__":
    main()
