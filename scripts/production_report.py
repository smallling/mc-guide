"""Build one offline comparison from complete, individually checked production trials."""
import argparse
import csv
import json
from pathlib import Path

from check_production import DAY, MINUTE, VILLAGES, delivery, material, read_trial

PER_DAY = DAY // MINUTE


def details(rows, name):
    """Increments and end-of-minute snapshots, in measurement time, omitting the warm-up."""
    observed = []
    for index, added in delivery(name, rows):
        row = rows[index]
        current = row[name]
        previous = rows[index - 1][name]
        if name in VILLAGES:
            controls = current["switches"] - previous["switches"]
            faults = current["shutter_faults"] - previous["shutter_faults"]
        else:
            controls = current["cycles"] - previous["cycles"]
            faults = sum(current[k] - previous[k] for k in ("lit", "wet_faults", "dry_faults"))
        observed.append(dict(
            items=dict(sorted(added.items())), primary=material(name, added),
            stored=material(name, current["chest"]), slots=current["slots"],
            stored_powder=current["chest"].get("gunpowder", 0) if name == "natural" else None,
            queued=sum(current["hopper"].values()),
            seen=sum(current["seen"].values()) - sum(previous["seen"].values()),
            arrived=current["arrived"] - previous["arrived"], alive=current["alive"],
            oldest=current["oldest_ticks"], old_alive=current.get("old_alive"),
            slept=current.get("slept"), controls=controls, faults=faults,
            elapsed_ms=row["elapsed_ms"] - rows[index - 1]["elapsed_ms"]))
    return observed


def series(paths):
    if not 1 <= len(paths) <= 26:
        raise ValueError("Provide 1..26 ledgers")
    trials = []
    fingerprints = set()
    for index, path in enumerate(paths):
        report, rows = read_trial(path)
        fingerprint = report["sha256"]
        if fingerprint in fingerprints:
            raise ValueError("Duplicate trial")
        fingerprints.add(fingerprint)
        report["id"] = chr(ord("A") + index)
        for name, farm in report["farms"].items():
            farm["minutes"] = details(rows, name)
        trials.append(report)
    return trials


def daily(trials):
    for trial in trials:
        for name, farm in trial["farms"].items():
            for i, output in enumerate(farm["daily"]):
                minutes = farm["minutes"][i * PER_DAY:(i + 1) * PER_DAY]
                yield dict(trial=trial["id"], mirror=int(trial["mirror"]), pickup=int(not trial["unattended"]),
                           stand_z=trial["stand_z"], towers=trial["towers"], idle=int(trial["idle"]),
                           period_ticks=0 if trial["idle"] else trial["period"], farm=name,
                           day=i + 1, metric=farm["primary"],
                           output=output, gunpowder=sum(m["items"].get("gunpowder", 0) for m in minutes)
                           if name not in VILLAGES else None, elapsed_ms=sum(m["elapsed_ms"] for m in minutes),
                           seen=sum(m["seen"] for m in minutes), arrived=sum(m["arrived"] for m in minutes),
                           max_slots=max(m["slots"] for m in minutes), max_queued=max(m["queued"] for m in minutes),
                           long_presence=sum(m["oldest"] >= 2400 for m in minutes),
                           old_spider_peak=max(m["old_alive"].get("spider", 0) for m in minutes)
                           if name not in VILLAGES and minutes[0]["old_alive"] is not None else None,
                           slept=minutes[-1]["slept"], controls=sum(m["controls"] for m in minutes),
                           faults=sum(m["faults"] for m in minutes))


def export(trials, html, table):
    template = Path(__file__).with_name("production.html").read_text(encoding="utf-8")
    encoded = json.dumps(trials, separators=(",", ":"), allow_nan=False).replace("<", "\\u003c")
    html.write_text(template.replace("/*TRIALS*/[]", encoded), encoding="utf-8")
    rows = list(daily(trials))
    with table.open("w", encoding="utf-8", newline="") as stream:
        writer = csv.DictWriter(stream, rows[0], lineterminator="\n")
        writer.writeheader()
        writer.writerows(rows)


def bundled(folder):
    """Load the measured runs in their published order, even on shells without wildcard expansion."""
    manifest = json.loads((folder / "manifest.json").read_text(encoding="utf-8"))
    if not isinstance(manifest, dict) or not 1 <= len(manifest) <= 26:
        raise ValueError("Invalid trial list")
    labels = [chr(ord("A") + n) for n in range(len(manifest))]
    if sorted(manifest) != labels:
        raise ValueError("Expected consecutive trial labels starting at A")
    trials = series([folder / (label + ".jsonl.gz") for label in labels])
    for data in trials:
        label = data["id"]
        record = manifest[label]
        if (data["sha256"] != record["sha256_jsonl"] or data["ticks"] != record["measured_ticks"]
                or data["elapsed_ms"] != record["measured_ms"]):
            raise ValueError(f"Trial {label} does not match the manifest")
    return trials


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("files", type=Path, nargs="*", help="ledgers, in the order to label A through Z")
    parser.add_argument("--bundled", action="store_true", help="verify and compare the included production records")
    parser.add_argument("--out", required=True, type=Path, help="output directory")
    args = parser.parse_args()
    if args.bundled == bool(args.files):
        parser.error("Use --bundled or supply one or more ledgers")
    try:
        folder = Path(__file__).resolve().parents[1] / "test-data" / "production"
        trials = bundled(folder) if args.bundled else series(args.files)
        args.out.mkdir(exist_ok=True, parents=True)
        export(trials, args.out / "production.html", args.out / "production.csv")
    except (OSError, ValueError, KeyError, IndexError, TypeError) as error:
        parser.error(str(error))


if __name__ == "__main__":
    main()
