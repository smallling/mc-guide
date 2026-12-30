"""Launch the actual remapped artifacts in disposable clients, using Loom's local offline assets."""
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import time

BUILD = Path(__file__).resolve().parents[1] / "build"


def fresh(prefix):
    return Path(tempfile.mkdtemp(prefix=prefix + "-", dir=BUILD))


def launch(directory, username, components, properties, size=(900, 560), cpus=2):
    cfg = json.loads((BUILD / "guide-runtime.json").read_text(encoding="utf-8"))
    version = cfg["version"]
    sources = {
        "core": BUILD / "libs" / f"mc-guide-{version}.jar",
        "projects": BUILD / "libs" / f"mc-guide-projects-{version}.jar",
        "questions": BUILD / "libs" / f"mc-guide-questions-{version}.jar",
        "network": BUILD / "smoke-jars" / f"mc-guide-{version}-network-test.jar",
        "smoke": BUILD / "smoke-jars" / f"mc-guide-{version}-test.jar",
        "fabric": Path(cfg["fabric"]),
    }
    mods = directory / "mods"
    mods.mkdir(parents=True)
    hashes = {}
    for component in ["fabric", *components]:
        path = sources[component]
        dst = mods / path.name
        shutil.copyfile(path, dst)
        hashes[dst.name] = hashlib.sha256(dst.read_bytes()).hexdigest()
    (directory / "mods.json").write_text(json.dumps(hashes, indent=2) + "\n", encoding="utf-8")
    args = [cfg["java"], "-Xmx3G", f"-XX:ActiveProcessorCount={cpus}"]
    # Keep simultaneous JVM compiler threads from starving the vanilla login/keepalive deadlines on CI.
    if "network" in components:
        args += ["-XX:TieredStopAtLevel=1"]
    args += [f"-Dmcguide.{k}={v}" for k, v in properties.items()]
    args += ["-cp", os.pathsep.join(cfg["libraries"]), "net.fabricmc.loader.impl.launch.knot.KnotClient",
             "--version", "1.21.1", "--username", username, "--accessToken", "0",
             "--gameDir", str(directory), "--assetIndex", cfg["assetIndex"], "--assetsDir", cfg["assets"],
             "--width", str(size[0]), "--height", str(size[1])]
    with (directory / "test.log").open("w", encoding="utf-8") as log:
        return subprocess.Popen(args, cwd=directory, stdout=log, stderr=subprocess.STDOUT)


def check(clients, timeout):
    deadline = time.monotonic() + timeout
    pending = dict(clients)
    while pending:
        for path, (proc, marker) in list(pending.items()):
            if proc.poll() is None:
                continue
            log = (path / "test.log").read_text(encoding="utf-8", errors="replace")
            if proc.returncode or marker not in log:
                raise SystemExit(f"Client failed ({proc.returncode}), see {path / 'test.log'}")
            print(marker, flush=True)
            del pending[path]
        if time.monotonic() >= deadline:
            raise SystemExit(f"Timed out in {next(iter(pending))}")
        if pending:
            time.sleep(1)


def stop(clients):
    for proc, _ in clients.values():
        if proc.poll() is None:
            proc.terminate()
            try:
                proc.wait(timeout=30)
            except subprocess.TimeoutExpired:
                proc.kill()
                proc.wait()
