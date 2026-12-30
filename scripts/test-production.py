"""Run a measured survival production trial in a new temporary world. See docs/production.md."""
import argparse
import json

from check_production import load
from qa_clients import check, fresh, launch, stop


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--days", type=int, default=12, help="measured Minecraft days after one day of warm-up")
    parser.add_argument("--period", type=int, choices=(600, 1200, 2400), default=600,
                        help="ticks between flush starts, with 160 ticks between button presses")
    parser.add_argument("--mirror", action="store_true", help="swap east and west sites")
    parser.add_argument("--stand-z", type=int, choices=(0, -26), default=0,
                        help="move only the waiting cell north by 26 blocks for a distance check")
    parser.add_argument("--towers", choices=("both", "natural", "creeper"), default="both",
                        help="build one tower alone or both sharing the spawn cap, always with both iron farms")
    parser.add_argument("--idle", action="store_true",
                        help="no button presses or lever changes, also leave all measured deliveries in the chests")
    parser.add_argument("--unattended", action="store_true",
                        help="do not empty output chests during measurement, keep the same controls")
    parser.add_argument("--interventions", action="store_true",
                        help="after an unattended run add two days, collecting tower output then also moving north")
    args = parser.parse_args()
    if not 1 <= args.days <= 60:
        parser.error("--days must be 1..60")
    if args.idle and args.period != 600:
        parser.error("--idle does not flush the towers, omit --period")
    if args.interventions and (not args.unattended or args.idle or args.mirror or args.period != 600
                               or args.towers != "both" or args.stand_z):
        parser.error("--interventions requires --unattended with both towers in their standard locations")
    folder = fresh("production") / "guide-smoke"
    print(folder, flush=True)
    settings = dict(stand_z=args.stand_z, days=args.days, period=args.period, towers=args.towers,
                    mirror=args.mirror, idle=args.idle, unattended=args.unattended or args.idle)
    props = {k: str(v).lower() for k, v in settings.items() if k != "stand_z"}
    props.update(standZ=args.stand_z, smoke="true", production="true")
    if args.interventions:
        props.update(interventions="true")
    clients = {}
    try:
        proc = launch(folder, "GuideTester", ["core", "projects", "smoke"], props, (480, 320))
        clients[folder] = (proc, f"MCGUIDE PRODUCTION PASS days={args.days}")
        check(clients, 1800 + 1800 * (args.days + 1 + 2 * args.interventions))
        if args.interventions:
            from check_restart import continuous
            result = continuous(folder)
            (folder / "interventions.json").write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
        report = load(folder / "production.jsonl")
        if any(report[key] != value for key, value in settings.items()):
            raise SystemExit("Ledger settings did not match the requested run. Rebuild prepareGuideRuntime.")
        out = folder / "summary.json"
        out.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
        print(out, flush=True)
        for name, farm in report["farms"].items():
            print(name, farm["primary"], farm["count"], "total,", farm["per_real_hour"], "per real hour")
    finally:
        stop(clients)


if __name__ == "__main__":
    main()
