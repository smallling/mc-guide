"""Check an exported offline guide using Python Playwright and Chromium. No game instance needed."""
import argparse
from pathlib import Path

from playwright.sync_api import sync_playwright

GUIDE = Path(__file__).resolve().parents[1] / "build/generated/guide/MC-Guide.html"
SCREENS = [(800, 760, 1), (1340, 900, 1), (375, 820, 2)]

# Walk through the rendered plans. Check the active cell is hit-testable, not just present in the data.
CHECK_PLANS = """() => {
    let count = 0;
    const failed = [];
    for (const d of data.drawings) {
        load(d.id);
        for (let r = 0; r < 4; r++) {
            turns = r;
            changedGeometry();
            for (const i of [0, Math.floor(d.steps.length / 2), d.steps.length - 1]) {
                navigate(i);
                const key = d.id + ' turn=' + r + ' step=' + (i + 1);
                if (!hitAreas.some(a => a.i === i)) failed.push(key + ' cursor');
                if (document.body.scrollWidth > innerWidth) failed.push(key + ' horizontal overflow');
                if (!$('action').textContent || $('note').textContent.includes('@')) failed.push(key + ' text');
                count++;
            }
            if (innerWidth > 1000) {
                isometric = true;
                render();
                if (!selectedAt) failed.push(d.id + ' isometric cursor');
                isometric = false;
            }
        }
    }
    return [count, failed.slice(0, 10)];
}"""

# Deliberately aim near the edge. A change in caption height must not move the map under the pointer.
CLICK_POINT = """() => {
    const cell = hitAreas.find(a => a.i !== step);
    const scale = board.width / board.clientWidth;
    for (let x = 0; x < board.width; x += 2)
        for (let y = 0; y < board.height; y += 2)
            if (ctx.isPointInPath(cell.path, x, y)) return [cell.i, x / scale + 2, y / scale + 2];
}"""


# Sum each segment from its last step backwards. This is independent of the phase start offsets.
CHECK_SEGMENTS = """() => {
    let checked = 0;
    for (const plan of data.drawings) {
        load(plan.id);
        const balance = new Map();
        for (let i = plan.steps.length - 1; i >= 0; --i) {
            const item = plan.steps[i];
            if (item[5] !== plan.steps[i+1]?.[5]) balance.clear();
            const key = data.parts[item[3]].material;
            if (key) balance.set(key, (balance.get(key) || 0) + 1);
            step = i;
            bill();
            const rows = $('parts').children;
            if (rows.length !== balance.size || !$('range').textContent.includes(plan.phases[item[5]].title))
                throw Error(plan.id + ' segment at step ' + (i + 1));
            for (const row of rows) {
                const material = row.firstChild.textContent;
                if (row.querySelector('b').textContent !== '× ' + balance.get(material))
                    throw Error(plan.id + ' ' + material + ' at step ' + (i + 1));
            }
            checked++;
        }
    }
    return checked;
}"""


def segment_bill(page):
    page.select_option("#projects", "natural")
    page.click("#all")
    items = page.locator("#parts")
    assert "25 组 ＋ 48（每组 64）" in items.inner_text()
    assert "2 组（每组 16）" in items.inner_text()
    page.click("#segment")
    assert page.locator("#segment").get_attribute("aria-pressed") == "true"
    assert "没有需要放置的材料" in items.inner_text()
    page.click("#nextPhase")
    assert "先测收集层" in page.locator("#range").inner_text()
    assert "箱子" in items.inner_text() and "× 32" in items.inner_text()
    page.click("#next")
    assert "箱子" not in items.inner_text()
    page.click("#rotate")
    assert "× 32" in items.inner_text()
    page.click("#next")
    assert "× 31" in items.inner_text()
    page.click("#rest")
    assert "发射器" in items.inner_text() and "箱子" not in items.inner_text()
    page.click("#segment")
    assert "发射器" not in items.inner_text()
    total = page.evaluate(CHECK_SEGMENTS)
    assert total == 8789, total
    page.click("#all")
    return total


def exercise(page):
    assert page.locator("#projects option").count() == 18
    page.click("#iso")
    page.evaluate("layer(9)")
    assert page.evaluate("Boolean(isometric && selectedAt)")
    page.click("#flat")
    page.select_option("#projects", "sorter")
    page.evaluate("navigate(19)")
    page.click("#origin summary")
    for axis, value in zip(("ox", "oy", "oz"), ("-3465", "65", "8964")):
        page.fill("#" + axis, value)
    before = page.locator("#position").inner_text()
    page.click("#rotate")
    assert page.locator("#position").inner_text() != before
    canvas = page.locator("#board")
    canvas.scroll_into_view_if_needed()
    page.evaluate("render()")
    bounds = canvas.bounding_box()
    target, dx, dy = page.evaluate(CLICK_POINT)
    point = (bounds["x"] + dx, bounds["y"] + dy)
    page.mouse.move(*point)
    page.evaluate("new Promise(done => requestAnimationFrame(() => requestAnimationFrame(done)))")
    assert canvas.bounding_box() == bounds, "Hover text changed the size of the map"
    page.mouse.click(*point)
    assert page.evaluate("step") == target
    page.click("#clear")
    assert page.evaluate("origin === null")
    page.click("#rest")
    assert page.locator("#rest").get_attribute("aria-pressed") == "true"
    page.click("#all")
    page.evaluate("navigate(drawing.steps.length-2)")
    page.click("#next")
    assert page.locator("#next").is_disabled()
    page.click("#prev")
    page.click("#prevPhase")
    page.click("#nextPhase")
    page.select_option("#projects", "natural")
    page.click("#up")
    page.click("#down")
    assert page.evaluate("drawing.steps[step][1]") == 0
    return page.evaluate(CHECK_PLANS)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--chromium", help="Use an existing Chromium executable")
    parser.add_argument("guide", nargs="?", type=Path, default=GUIDE)
    args = parser.parse_args()
    html = args.guide.read_text(encoding="utf-8")
    with sync_playwright() as playwright:
        browser = playwright.chromium.launch(executable_path=args.chromium, timeout=150_000)
        for width, height, scale in SCREENS:
            errors = []
            page = browser.new_page(viewport={"width": width, "height": height},
                                    device_scale_factor=scale, offline=True)
            page.on("pageerror", lambda error: errors.append(str(error)))
            page.on("request", lambda request: errors.append(request.url))
            page.set_default_timeout(120_000)
            page.set_content(html, wait_until="load")
            count, failures = exercise(page)
            bills = segment_bill(page)
            assert count == 216 and not failures and not errors, (width, count, failures, errors)
            print(f"PASS {width}x{height} scale={scale} checks={count} segment-bills={bills} requests=0", flush=True)
            page.close()
        browser.close()


if __name__ == "__main__":
    main()
