"""Replay the optional construction trials with remapped JARs in private, disposable worlds."""
import argparse
import json

from check_routes import CASES, TRACES, capture, verify
from qa_clients import check, fresh, launch, stop


def run(batch, name):
    directory = batch / name / "guide-smoke"
    components = ["core", "smoke"]
    if name != "bare":
        components.append("projects")
    if name not in ("bare", "minimal"):
        components.append("questions")
    scenario = "routefield" if name in ("field", "minimal") else name
    properties = {"smoke": "true"}
    if name not in ("bare", "idle"):
        properties[scenario] = "true"
    label = "SMOKE" if name in TRACES else "FIELD" if scenario == "routefield" else name.upper()
    size = {"order": (700, 480), "handbook": (960, 720)}.get(name, (1100, 720))
    print(name, directory, flush=True)
    process = launch(directory, "GuideTester", components, properties, size)
    clients = {directory: (process, f"MCGUIDE {label} PASS")}
    try:
        check(clients, 1800)
    finally:
        stop(clients)
    record = capture(name, directory)
    (batch / f"{name}.json").write_text(json.dumps(record, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return record


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("case", choices=(*CASES, "all"), help="Select a single trial or run all sequentially")
    args = parser.parse_args()
    batch = fresh("routes")
    print(batch, flush=True)
    if args.case == "all":
        verify({name: run(batch, name) for name in CASES})
        print("PASS construction trials, survival and installation comparisons")
    else:
        run(batch, args.case)


if __name__ == "__main__":
    main()
