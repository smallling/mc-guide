"""Run two independent Fabric clients. See docs/network.md for build and display requirements."""
import argparse

from qa_clients import check, fresh, launch, stop


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--addons", action="store_true", help="Also install the optional add-ons on the guest")
    parser.add_argument("--host-guide", action="store_true",
                        help="Install the core on the host too and verify two independent player guides")
    parser.add_argument("--latency-ms", type=int, default=0, help="extra inbound delay at each end, 0..250 ms")
    args = parser.parse_args()
    if not 0 <= args.latency_ms <= 250:
        parser.error("--latency-ms must be between 0 and 250")
    root = fresh("loopback")
    print(root, flush=True)
    (root / "coord").mkdir()
    host, guest = root / "host", root / "guest"
    mods = ["network", "core"] + (["projects", "questions"] if args.addons else [])
    clients = {}
    try:
        host_props = {"loopback": "host", "latency": args.latency_ms}
        host_mods = ["network"]
        if args.host_guide:
            host_mods.append("core")
            host_props["hostGuide"] = "true"
        host_size = (900, 560) if args.host_guide else (420, 280)
        clients[host] = (launch(host, "GuideHost", host_mods, host_props, host_size),
                         "MCGUIDE NETWORK HOST PASS")
        clients[guest] = (launch(guest, "GuideGuest", mods, {"loopback": "guest", "latency": args.latency_ms}),
                          f"MCGUIDE NETWORK GUEST PASS projects={str(args.addons).lower()}")
        check(clients, 1800)
    finally:
        stop(clients)


if __name__ == "__main__":
    main()
