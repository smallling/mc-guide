"""Rebuild the offline collection and reload comparison from both sets of checked records."""
import argparse
from collections import Counter
import csv
import json
from pathlib import Path

from check_production import require
from check_restart import ARMS, TOWERS, bundled


def increments(phase, tower, rows, totals):
    """The starting chest predates the experiment. Record only additions after minute zero."""
    table = []
    for minute, (previous, current) in enumerate(zip(rows, rows[1:]), 1):
        a, b = previous[tower], current[tower]
        chest = Counter(b["chest"]) - (Counter(a["chest"]) - Counter(a["removed"]))
        system = chest + Counter(b["hopper"])
        system.subtract(a["hopper"])
        require(all(n >= 0 for n in system.values()), f"{phase}/{tower}: inventory loss at minute {minute}")
        table.append(dict(phase=phase, tower=tower, minute=minute, north=-current["stand_z"],
                          picking=int(not current["unattended"]), elapsed_ms=current["elapsed_ms"] - rows[0]["elapsed_ms"],
                          chest_in=chest.total(), system_in=system.total(), system_powder=system["gunpowder"],
                          queued=sum(b["hopper"].values()), chest=sum(b["chest"].values()),
                          removed=sum(b["removed"].values()), slots=b["slots"],
                          seen=sum(b["seen"].values()) - sum(a["seen"].values()),
                          arrived=b["arrived"] - a["arrived"], alive=b["alive"], survivors=b["initial_alive"]))
    for key in ("chest_in", "system_in", "system_powder", "arrived"):
        require(sum(r[key] for r in table) == totals[key], f"{phase}/{tower}: bad {key} total")
    require(sum(r["seen"] for r in table) == sum(totals["new"].values()), "Mismatched upper population")
    return table


def data(root):
    checked = bundled(root)
    for name, phase in [("collect", checked["continuous"]["collect"]), ("move", checked["continuous"]["move"]),
                        *zip(ARMS, checked["restart"])]:
        path = "continuous/" + name + ".jsonl" if name not in ARMS else name + "/restart.jsonl"
        rows = [json.loads(line) for line in (root / "recovery" / path).read_bytes().splitlines()]
        for tower in TOWERS:
            farm = phase["towers"][tower]
            farm["start_chest"] = sum(rows[0][tower]["chest"].values())
            farm["first_pickup"] = sum(rows[0][tower]["removed"].values())
            farm["minutes"] = increments(name, tower, rows, farm)
    return checked


def export(report, out):
    out.mkdir(parents=True, exist_ok=True)
    template = Path(__file__).with_name("recovery.html").read_text(encoding="utf-8")
    payload = json.dumps(report, allow_nan=False, separators=(",", ":")).replace("<", "\\u003c")
    (out / "recovery.html").write_text(template.replace("/*EXPERIMENT*/{}", payload), encoding="utf-8")
    experiments = [report["continuous"][phase] for phase in ("collect", "move")] + report["restart"]
    rows = [r for e in experiments for name in TOWERS for r in e["towers"][name]["minutes"]]
    with (out / "recovery.csv").open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, rows[0], lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    try:
        export(data(Path(__file__).resolve().parents[1] / "test-data"), args.out)
    except (OSError, KeyError, TypeError, ValueError, IndexError) as error:
        parser.error(str(error))


if __name__ == "__main__":
    main()
