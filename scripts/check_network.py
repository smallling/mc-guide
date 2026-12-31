"""Reconcile two independent client logs, mod manifests and the guest's vanilla statistics."""
import argparse
import hashlib
import json
import re
from pathlib import Path


RUNS = {"core": (False, False, 0), "addons": (True, False, 125),
        "long-delay": (True, False, 250), "both": (True, True, 125)}


def require(condition, message):
    if not condition:
        raise ValueError(message)


def capture(root):
    """Export test-driver markers only. Never copy a world, player identity or full game log."""
    result = {}
    for role in ("host", "guest"):
        directory = root / role
        mods = json.loads((directory / "mods.json").read_text(encoding="utf-8"))
        hashes = {p.name: hashlib.sha256(p.read_bytes()).hexdigest() for p in (directory / "mods").glob("*.jar")}
        require(mods == hashes, f"{role}: changed JARs")
        log = (directory / "test.log").read_text(encoding="utf-8", errors="replace")
        require("AssertionError" not in log, f"{role}: failed assertion")
        events = [line.split("MCGUIDE NETWORK ", 1)[1].strip() for line in log.splitlines()
                  if "MCGUIDE NETWORK " in line]
        result[role] = {"mods": mods, "events": events}
    for name in ("mcguide", "mcguide-projects"):
        require(not (root / "guest/config" / name).exists(), "guest wrote world settings")
    players = [json.loads(p.read_text(encoding="utf-8"))["stats"]
               for p in (root / "host/saves").glob("*-a/stats/*.json")]
    guests = [s for s in players if s.get("minecraft:custom", {}).get("minecraft:deaths") == 1]
    require(len(guests) == 1, "no unique guest with one death on A")
    result["guest_stats_a"] = {
        "deaths": guests[0]["minecraft:custom"]["minecraft:deaths"],
        "used_eyes": guests[0]["minecraft:used"]["minecraft:ender_eye"],
        "picked_up_eyes": guests[0]["minecraft:picked_up"]["minecraft:ender_eye"],
    }
    return result


def tasks(addons, routes=False):
    first = ("ready iron missing restored eyes stored retrieved other-player placed creative survival "
             "death-pad death hide-coords show-coords leave")
    second = "ready adventure spectator survival nether trail-bend hide-coords show-coords return nether return "
    if addons:
        second += ("hide-coords show-coords tower-end tower-exit tower-limit tower-edge tower-near tower-far "
                   "tower-reverse stock-near stock-partial stock-full freed peaceful ")
        if routes:
            second += "brake-pad brake-feed brake-check brake-off "
    return [first.split(), (second + "leave").split(), "ready iron recover-drops recovered leave".split()]


def check_jars(host, guest, addons, local):
    core, = [key for key in guest if re.fullmatch(r"mc-guide-\d+\.\d+\.\d+[-.\w]*\.jar", key)
             and not key.endswith("-test.jar")]
    version = core.removeprefix("mc-guide-")
    framework, = [k for k in guest if k.startswith("fabric-api-") and k.endswith(".jar")]
    base = {framework, core.removesuffix(".jar") + "-network-test.jar"}
    extras = {"mc-guide-" + name + "-" + version for name in ("projects", "questions")}
    require(set(host) == (base | {core} if local else base), "unexpected host setup")
    require(set(guest) == base | {core} | (extras if addons else set()), "unexpected guest setup")
    require(host.items() <= guest.items(), "host and guest builds differ")
    require(all(re.fullmatch("[0-9a-f]{64}", digest) for digest in guest.values()), "invalid JAR hash")


def check_host(lines, addons, local, routes=False, homes=False):
    worlds, visits, samples, corners = [], [[], [], []], [], []
    books = []
    expected = {"eyes": 16, "stored": 0, "retrieved": 16, "other-player": 16, "placed": 14,
                "death-pad": 14, "death": 0, "recover-drops": 0, "recovered": 14}
    for line in lines:
        if line.startswith("LISTEN "):
            match = re.fullmatch(r"LISTEN visit=(\d) level=(\S+) loopback=true guide=(true|false)", line)
            require(match and int(match[1]) == len(worlds) and match[3] == str(local).lower(), "listener")
            worlds.append(match[2])
        if line.startswith("HOST ") and line != "HOST PASS":
            match = re.fullmatch(r"HOST (\d)-(\d+) ([a-z-]+) players=2 eyes=(\d+)", line)
            require(match and int(match[1]) == len(worlds) - 1 < 3, "two-player event outside its visit")
            visit, task = int(match[1]), match[3]
            require(int(match[2]) == len(visits[visit]), "host event order")
            visits[visit].append(task)
            if task in expected:
                require(int(match[4]) == expected[task], f"{task}: wrong synchronized inventory")
        if line.startswith("LOCAL "):
            (corners if " corner=" in line else samples).append(line)
        if line.startswith("BOOK "):
            match = re.fullmatch(r"BOOK visit=(\d) eyes=(\d+) hint=eyes.trace hud=(idle|visible) age=(\d+)", line)
            require(match and int(match[1]) == len(worlds) - 1 < 3 and visits[int(match[1])][-1:] == ["leave"],
                    "host book outside exit check")
            require(match[3] == "visible" or int(match[4]) > 1900, "unexpectedly hidden host HUD")
            books.append((int(match[1]), int(match[2])))
    require(len(worlds) == 3 and worlds[0] == worlds[2] != worlds[1], "expected A, B, original A")
    require(visits == tasks(addons, routes), "missing or out-of-order server interactions")
    require(lines[-1:] == ["HOST PASS"], "host did not complete")
    expected_samples = []
    if local:
        for visit, names in enumerate(visits):
            eyes = 16
            for name in names:
                if name == "other-player":
                    eyes = 15
                if name in ("ready", "missing", "stored", "other-player", "placed", "death",
                            "nether", "recovered", "leave"):
                    expected_samples.append(f"LOCAL visit={visit} task={name} eyes={eyes} hint=eyes.trace")
    require(samples == expected_samples, "local guide inventory or hint changed with guest")
    expected_corners = [f"LOCAL visit={i} corner={c}" for i, c in enumerate(("左上", "左上", "右上"))]
    require(corners == (expected_corners if local else []), "local preference across worlds")
    require(books == ([(0, 15), (1, 16), (2, 16)] if local and homes else []), "host book inventory or hint")
    return len(samples)


def check_routes(lines, index, names, homes=False, projection=False, workshop=False):
    order = ["portal-memory", "village-tools", "village-track", "village-active", "village-stop",
             "rail-track", "rail-start", "rail-active", "rail-stop", "resume-route-goal"]
    if homes:
        order = ["house-preview", "house-track", "house-active", "house-stop", "resume-house-goal"] + order
    if projection:
        order += ["projection-open", "projection-all", "projection-layer", "projection-pause", "projection-return"]
    if workshop:
        order += ["workshop-clean", "workshop-preview", "workshop-apply", "workshop-hud", "workshop-pause", "workshop-return"]
    order.append("no-stale-site")
    if index == 1:
        order += ["open-pair", "private-pair", "relative-site", "resume-personal-goal",
                  "server-brake-pad", "aim-brake", "mark-brake", "server-brake-feed", "place-brake",
                  "server-brake-check", "powered-brake", "server-brake-off", "unpowered-brake", "pause-brake",
                  "resume-after-brake"]
    if workshop and index == 1:
        order.insert(order.index("resume-personal-goal"), "workshop-private")
    require([name for name in names if name in order] == order, f"visit {index}: engineering action order")
    # The test driver logs the current HUD immediately before the corresponding pass marker.
    # Requiring the two returns to the personal goal catches a stale project after either pause.
    expected = {"village-tools": "build.plan", "village-active": "work.librarian.stage",
                "rail-track": "build.plan", "rail-active": "work.rail_switch.stage",
                "resume-route-goal": "build.plan"}
    if homes:
        expected.update({"house-track": "build.plan", "house-active": "work.cottage.stage",
                         "resume-house-goal": "build.plan"})
    if workshop:
        expected.update({"workshop-preview": "projects.workshop 教学演示", "workshop-hud": "projects.workshop",
                         "workshop-return": "build.plan"})
    if projection:
        expected.update({"projection-all": "work.cottage.block.0 垒圆石",
                         "projection-layer": "work.cottage.block.0 垒圆石", "projection-return": "build.plan"})
    if index == 1:
        expected.update({"place-brake": "work.rail_station.block.73 铺制动动力铁轨",
                         "powered-brake": "work.rail_station.block.73 停车轨应熄灭，等脉冲结束再查",
                         "unpowered-brake": "work.rail_station.block.74 铺直轨",
                         "resume-after-brake": "build.plan"})
    for i, line in enumerate(lines):
        if line.startswith(f"GUEST visit={index} "):
            step = line.rsplit("pass=", 1)[-1]
            if step in expected:
                require(i > 0 and lines[i-1].startswith(f"HINT {index} {expected[step]} "),
                        f"visit {index}: wrong HUD at {step}")


def check_guest(lines, addons, delay, routes=False, homes=False, projection=False, workshop=False):
    probes = [[], [], []]
    clocks = []
    tick = -1
    visit = 0
    for line in lines:
        if line.startswith("MENU "):
            marker = re.fullmatch(r"MENU visit=(\d) before=(\d+) after=(\d+) ticks=(\d+)", line)
            require(marker and int(marker[1]) == visit < 3 and int(marker[3]) > int(marker[2])
                    and 13 <= int(marker[4]) <= 200 and probes[visit][-1:] == ["default-preferences"],
                    "online handbook clock")
            clocks.append(visit)
        if not line.startswith("GUEST visit="):
            continue
        match = re.fullmatch(r"GUEST visit=(\d) tick=(\d+) pass=([a-z0-9-]+)", line)
        require(match and int(match[2]) > tick and visit < 3, "guest event order")
        tick = int(match[2])
        # The disconnect callback increments the visit counter before logging.
        if match[3] == "disconnect":
            visit += 1
        else:
            probes[visit].append(match[3])
        require(int(match[1]) == visit, "guest visit mismatch")
    require(visit == 3 and lines[-1:] == [f"GUEST PASS projects={str(addons).lower()}"], "guest did not finish")
    require(clocks == ([0, 1, 2] if homes else []), "missing online handbook clock")
    for index, (names, actions) in enumerate(zip(probes, tasks(addons, routes))):
        actual = [p for p in names if p.startswith(("send-", "server-"))]
        require(actual == [prefix + a for a in actions for prefix in ("send-", "server-")],
                f"visit {index}: request or acknowledgment mismatch")
        required = ["tcp-pair", "default-preferences", "non-pausing-menu", "personal-goal"]
        if addons:
            required += ["project-isolation", "no-stale-site"]
            if routes:
                check_routes(lines, index, names, homes, projection, workshop)
        required += [["recipe-unknown", "recipe-restored", "eyes-recheck", "search-resumed",
                      "hide-death", "no-old-death"],
                     ["first-mark", "second-mark", "read-trail", "reduced-debug", "restored-debug", "no-old-trail"],
                     ["fresh-recipe", "original-drop"]][index]
        if index == 1 and addons:
            required += ["relative-site", "relative-block", "absolute-block", "mark-platform",
                         "read-tower-limit", "read-tower-edge", "read-tower-near", "read-tower-far",
                         "read-tower-reverse", "three-slots", "no-empty-slots", "full-stacks", "four-slots",
                         "chest-closed", "rules-rechecked", "resume-personal-goal"]
        for name in required:
            require(names.count(name) == 1, f"visit {index}: missing or repeated {name}")
    ack, = [int(line.split("=")[1]) for line in lines if line.startswith("chest_open_ms=")]
    require(ack >= 2 * delay, "chest acknowledgment preceded simulated round trip")
    hints = iter(line for line in lines if line.startswith("HINT "))
    for prefix, detail in (("0 wood.log", "0/3"), ("0 iron.place", ""), ("0 recipe.check.iron_ingot", ""),
                           ("0 iron.place", ""), ("0 eyes.trace", "16 颗"), ("0 eyes.recheck", "0/16"),
                           ("0 eyes.trace", "16 颗"), ("0 eyes.fill", "2 个空槽"), ("0 eyes.fill", "1 个空槽"),
                           ("0 eyes.verify", ""), ("0 recover.choose", ""), ("0 recover.travel", ""),
                           ("1 nether.land", ""), ("1 eyes.pearls", ""), ("2 iron.place", ""),
                           ("2 eyes.trace", "14 颗")):
        require(any(line.startswith("HINT " + prefix + " ") and detail in line for line in hints),
                "missing or out-of-order hint " + prefix)
    if addons:
        hints = [line for line in lines if line.startswith("HINT 1 work.natural.range ")]
        distances = ("24.0 格", "略大于 24 格", "26.0 格", "34.0 格", "46.0 格", "远离平台")
        require(len(hints) == len(distances) and all(a in b for a, b in zip(distances, hints)), "tower hints")
    return sum(map(len, probes)) + visit, ack


def verify(record, addons, local, delay):
    host, guest = record["host"], record["guest"]
    check_jars(host["mods"], guest["mods"], addons, local)
    for role in (host, guest):
        events = [e for e in role["events"] if e.startswith("incoming delay")]
        require(events == ([f"incoming delay_ms={delay}"] * 3 if delay else []), "delay at each connection")
    expanded = "mc-guide-0.4.0-beta.5.jar" not in guest["mods"]
    homes = expanded and "mc-guide-0.4.0-beta.6.jar" not in guest["mods"]
    samples = check_host(host["events"], addons, local, expanded, homes)
    projection = homes and "mc-guide-0.4.0-beta.7.jar" not in guest["mods"]
    workshop = "mc-guide-1.0.0.jar" in guest["mods"]
    count, ack = check_guest(guest["events"], addons, delay, expanded, homes, projection, workshop)
    require(record["guest_stats_a"] == {"used_eyes": 2, "deaths": 1, "picked_up_eyes": 14},
            "guest vanilla statistics on original world A")
    return dict(connections=3, host_checks=sum(map(len, tasks(addons, expanded))), guest_steps=count,
                local_checks=samples, chest_ms=ack)


def verify_bundled(path):
    hashes = {}
    for name, args in RUNS.items():
        trial = json.loads((path / (name + ".json")).read_text(encoding="utf-8"))
        result = verify(trial, *args)
        for jar, digest in trial["guest"]["mods"].items():
            require(hashes.setdefault(jar, digest) == digest, f"changed {jar} across runs")
        print("PASS", name, result)
    require(len(hashes) == 5, "different JAR names across runs")
    return hashes


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    group = parser.add_mutually_exclusive_group(required=True)
    group.add_argument("--bundled", action="store_true")
    group.add_argument("--run", choices=RUNS)
    parser.add_argument("directory", type=Path, nargs="?", help="loopback directory printed by test-network.py")
    parser.add_argument("--export", type=Path, help="save verified markers without game files")
    args = parser.parse_args()
    if args.bundled:
        if args.directory or args.export:
            parser.error("--bundled uses its own recordings")
        evidence = Path(__file__).resolve().parents[1] / "test-data/network"
        print("Beta.5 network results")
        verify_bundled(evidence)
        print("Beta.6 network results")
        verify_bundled(evidence / "beta.6")
        print("Beta.7 network results")
        verify_bundled(evidence / "beta.7")
        print("Beta.8 network results")
        verify_bundled(evidence / "beta.8")
        print("Beta.9 network results")
        verify_bundled(evidence / "beta.9")
        print("Workshop network results")
        verify_bundled(evidence / "1.0.0")
    else:
        if not args.directory:
            parser.error("supply a loopback directory")
        recording = capture(args.directory)
        report = verify(recording, *RUNS[args.run])
        if args.export:
            args.export.write_text(json.dumps(recording, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
        print("PASS", args.run, report)
