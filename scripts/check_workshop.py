"""Check an embedded workshop catalog without starting Java or opening the document."""
import base64
import hashlib
import json
import re
import struct

from check_routes import CORE, DRIVER, PROJECTS, QUESTIONS, VERSION, require


UI = ("workshop", "plan", "cut", "projection-controls", "night", "explode", "lesson",
      "motion", "build", "step-detail", "bill", "audit", "rate")


def validate(index, sizes):
    require(isinstance(index, list) and all(isinstance(item, dict) for item in index), "Invalid catalog")
    require([item.get("id") for item in index] == list(sizes), "Catalog and trial differ")
    for item in index:
        require(set(item) == {"id", "title", "family", "description", "check", "width", "height", "depth",
                               "steps", "blocks", "components", "supplies", "zones", "observations"}, "Unexpected fields")
        metrics = ("blocks", "steps", "width", "height", "depth", "components")
        require(all(type(item[k]) is int for k in metrics), "Invalid metric")
        require(item["blocks"] == sizes[item["id"]] and 1 <= item["blocks"] <= item["steps"] <= 8191,
                "Count mismatch")
        require(0 <= item["components"] <= item["blocks"], "Invalid component count")
        require(all(1 <= item[k] <= 192 for k in ("width", "depth", "height")), "Invalid footprint")
        require(all(isinstance(item[k], str) and item[k].strip() for k in ("description", "title", "family", "check")),
                "Incomplete description")
        for field, prefix in [("observations", "lesson-"), ("zones", "base-")]:
            values = item[field]
            require(isinstance(values, list) and all(isinstance(v, str) and v.strip() for v in values)
                    and bool(values) == item["id"].startswith(prefix), f"Invalid {field}")
        supplies = item["supplies"]
        require(isinstance(supplies, list) and supplies, "No supplies")
        keys = set()
        for supply in supplies:
            require(set(supply) == {"key", "label", "count", "hint"}
                    and type(supply["count"]) is int and 0 < supply["count"] <= 8191 * 8
                    and isinstance(supply["key"], str) and re.fullmatch("[a-z0-9_]+", supply["key"])
                    and supply["key"] not in keys
                    and all(isinstance(supply[k], str) and supply[k].strip() for k in ("label", "hint")),
                    "Invalid budget")
            keys.add(supply["key"])


def verify_guide(html, sizes, hashes):
    begin = '<script id="dataset" type="application/json">'
    require(html.count(begin) == 1, "Missing or duplicate workshop catalog")
    data, end, _ = html.split(begin, 1)[1].partition("</script>")
    require(end and "<" not in data, "Unexpected content inside catalog")
    doc = json.loads(data)
    require(isinstance(doc, dict) and set(doc) == {"version", "mods", "entries", "photos"}
            and doc["version"] == VERSION, "Wrong workshop edition")
    require(doc["mods"] == {k: hashes[k] for k in (CORE, DRIVER, PROJECTS, QUESTIONS)}, "Mixed workshop builds")
    validate(doc["entries"], sizes)
    pictures = doc["photos"]
    keys = set(sizes) | set(UI) | {key + suffix for key in sizes if key.startswith("lesson-")
                                   for suffix in ("-a", "-b")}
    require(isinstance(pictures, dict) and keys == set(pictures), "Incomplete workshop illustrations")
    digests = set()
    for key, picture in pictures.items():
        menu = key in UI
        prefix = "data:image/png;base64," if menu else "data:image/jpeg;base64,"
        require(isinstance(picture, str) and picture.startswith(prefix), f"{key}: expected local capture")
        raw = base64.b64decode(picture[len(prefix):], validate=True)
        require(len(raw) > 10_000, f"{key}: truncated frame")
        if menu:
            require(raw.startswith(b"\x89PNG\r\n\x1a\n") and raw[16:24] == struct.pack(">II", 1440, 936)
                    and raw.endswith(b"IEND\xaeB\x60\x82"), f"{key}: invalid menu PNG")
        else:
            require(raw.startswith(b"\xff\xd8") and raw.endswith(b"\xff\xd9"), f"{key}: invalid model JPEG")
        digests.add(hashlib.sha256(raw).digest())
    require(len(digests) == len(keys), "Duplicate frame")
