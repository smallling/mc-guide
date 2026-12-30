"""Reopen a fresh copy of a completed two-tower QA trial for one more day. No player saves."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil

from check_production import read_trial, require
from qa_clients import check, fresh, launch, stop


def fingerprint(save):
    result = hashlib.sha256()
    for entry in sorted(save.rglob("*")):
        require(not entry.is_symlink(), "Unexpected link in trial copy")
        if entry.is_file():
            result.update(entry.relative_to(save).as_posix().encode() + b"\0")
            result.update(hashlib.sha256(entry.read_bytes()).digest())
    return result.hexdigest()


def stage(source, directory):
    source = source.resolve(strict=True)
    require(source.name == "guide-smoke" and source.parent.name.startswith("production-"), "Not a trial directory")
    log = (source / "test.log").read_text(encoding="utf-8", errors="replace")
    require("MCGUIDE PRODUCTION PASS" in log and "All dimensions are saved" in log, "Incomplete original trial")
    report, rows = read_trial(source / "production.jsonl")
    require(not any(report[k] for k in ("mirror", "idle", "stand_z"))
            and report["towers"] == "both" and report["period"] == 600, "Unexpected initial layout")
    save, = (source / "saves").iterdir()
    require(re.fullmatch("mcguide-qa-[a-f0-9-]{36}", save.name) and not save.is_symlink()
            and save.resolve().is_relative_to(source) and (save / "level.dat").is_file(), "Unexpected save")
    digest = fingerprint(save)
    copy = directory / "saves" / save.name
    shutil.copytree(save, copy, symlinks=True)
    require(fingerprint(copy) == digest, "Copy differs from the original")
    info = dict(ledger=report["sha256"], save=digest, last_age=rows[-1]["age"], last_tick=rows[-1]["tick"])
    (directory / "source.json").write_text(json.dumps(info, indent=2) + "\n", encoding="utf-8")
    return save, info


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("source", type=Path, help="A completed test-production.py run's guide-smoke directory")
    parser.add_argument("--stand-z", type=int, choices=(0, -26), default=0)
    parser.add_argument("--collect", action="store_true", help="Clear tower chests at tick 0 and every 6,000 ticks")
    args = parser.parse_args()
    directory = fresh("restart") / "guide-smoke"
    print(directory, flush=True)
    save, info = stage(args.source, directory)
    props = dict(smoke="true", production="true", productionCopy=save.name, days=1,
                 standZ=args.stand_z, unattended=str(not args.collect).lower())
    clients = {}
    try:
        proc = launch(directory, "GuideTester", ["core", "projects", "smoke"], props, (480, 320))
        clients[directory] = (proc, "MCGUIDE RESTART PASS")
        check(clients, 3000)
    finally:
        stop(clients)
    require(fingerprint(save) == info["save"], "Source changed during trial")
    from check_restart import read_arm
    result = read_arm(directory)
    require(result["stand_z"] == args.stand_z and result["collect"] == args.collect, "Wrong restart conditions")
    print(json.dumps(result["towers"], ensure_ascii=False), flush=True)


if __name__ == "__main__":
    main()
