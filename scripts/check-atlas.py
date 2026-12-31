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
            const rows = workList().text.split('\\r\\n').filter(line => line.startsWith('[ ] 第 '));
            if (rows.length !== d.steps.length) failed.push(d.id + ' export length');
            d.steps.forEach(([x,y,z,t,instruction], i) => {
                const [east,south] = [[x,z],[-z,x],[-x,-z],[z,-x]][r];
                const pos = '相对 X ' + east + '  Y ' + y + '  Z ' + south;
                const line = rows[i] || '';
                if (!line.startsWith('[ ] 第 ' + (i+1) + ' 步　') || !line.endsWith(pos)
                    || !line.includes(data.instructions[instruction].title[r]))
                    failed.push(d.id + ' turn=' + r + ' exported step=' + (i+1));
            });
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


# Assemble the plans actually opened by the route buttons, in world coordinates. Check all
# cells along both sides of a junction as well as the seams between successive sections.
CHECK_LINKS = """() => {
    load('rail_station');
    $('baseX').value = -120; $('baseY').value = 70; $('baseZ').value = 75;
    let checked = 0;
    for (const [dir, [dx, dz]] of [[0,1],[-1,0],[0,-1],[1,0]].entries())
    for (const n of [1, 2, 8]) for (const kind of ['station','fork','ice']) {
        const ice = kind === 'ice', fork = kind !== 'station';
        $('outbound').value = dir; $('blocks').value = n * 16; $('whichLine').value = 1;
        $('lineType').value = ice ? 'ice_line' : 'rail_line';
        $('endKind').value = fork ? 'fork' : 'station';
        lineCalc();
        const world = new Map(), totals = new Map(), key = kind + ' dir=' + dir + ' segments=' + n;
        function add(button) {
            button.click();
            const section = new Map();
            drawing.steps.forEach((step, i) => {
                if (step[3] === T.CHECK) return;
                const [x,y,z] = axes(i);
                const at = [(x+120)*dz-(z-75)*dx, y-70, (x+120)*dx+(z-75)*dz].join();
                if (world.has(at)) throw Error(key + ' overlap at ' + at);
                section.set(at, step[3]);
                const item = data.parts[step[3]].material;
                if (item) totals.set(item, (totals.get(item) || 0) + 1);
            });
            section.forEach((tile, at) => world.set(at, tile));
        }
        if (!ice) add($('pieces').firstChild);
        for (let i = 1; i <= n; ++i) {
            $('whichLine').value = i; lineCalc(); add($('pieces').children[ice ? 0 : 1]);
        }
        add($('pieces').lastChild);
        const bill = new Set([...$('routeBill').children].map(s => s.textContent));
        if (bill.size !== totals.size || [...totals].some(([k,v]) => !bill.has(k + ' × ' + v)))
            throw Error(key + ' combined materials');
        const end = 16*n + (ice ? 5 : fork ? 13 : 15);
        function check(x,y,z,...allowed) {
            const at = [x,y,z].join();
            if (!allowed.includes(world.get(at))) throw Error(key + ' gap or obstruction at ' + at);
        }
        function lane(x,z,side) {
            if (ice) check(x,0,z,T.BLUE_ICE);
            else if (z === end && !x && fork) check(x,1,z,T.JUNCTION);
            else if (z === 0 || (!fork && z === end)) check(x,1,z,T.STOP);
            else check(x,1,z,T.TRACK,T.BOOST,T.DETECTOR);
            for (let y = ice ? 1 : 2; y <= 3; ++y) check(x,y,z,T.AIR);
            if (ice) for (const d of [-1,1]) {
                const a = x+(side ? 0 : d), b = z+(side ? d : 0);
                check(a,0,b,T.BLUE_ICE);
                for (let y = 1; y <= 3; ++y) check(a,y,b,T.AIR);
            }
        }
        for (let z = 0; z <= end; ++z) lane(0,z,false);
        if (fork) for (let x = -5; x <= 5; ++x) lane(x,end,true);
        checked++;
    }
    return checked;
}"""

# Each slot allows a generic workstation and all thirteen specific jobs, including duplicates.
CHECK_BOOTHS = """() => {
    load('trade_hall');
    const options = [{id:'',station:data.parts[T.JOB].material}, ...data.jobs];
    const slots = drawing.steps.map((s,i) => s[3] === T.JOB ? i : -1).filter(i => i >= 0);
    if (slots.length !== 3) throw Error('Expected three counters');
    let checked = 0;
    for (const a of options) for (const b of options) for (const c of options) {
        const jobs = [a,b,c];
        jobs.forEach((job,i) => $('booth'+i).value = job.id);
        assignBooths();
        const bill = needsFor(drawing, 0, drawing.steps.length);
        jobs.forEach((job,i) => {
            const [x,y,z,tile] = drawing.steps[slots[i]];
            const amount = jobs.filter(other => other === job).length;
            if (x !== i*2 || y !== 1 || z !== 1 || data.parts[tile].material !== job.station ||
                bill.get(job.station) !== amount) throw Error('Counter ' + i + ' ' + job.id);
        });
        checked++;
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
    assert total == 14956, total
    page.click("#all")
    return total


def assembly(page):
    page.click("#assembly summary")
    assert "16 的正整数倍" in page.inner_text("#linkResult")
    page.fill("#blocks", "16")
    assert "相距 31 格" in page.inner_text("#linkResult")
    bill = page.inner_text("#routeBill")
    assert all(term in bill for term in ("铁轨 × 24", "动力铁轨 × 6", "探测铁轨 × 2", "中继器 × 10"))
    page.fill("#baseX", "-80")
    page.fill("#baseZ", "17")
    for turn, (dx, dz) in enumerate(((0, 1), (-1, 0), (0, -1), (1, 0))):
        page.select_option("#outbound", str(turn))
        for index, name, distance, rotation in ((1, "rail_station", 0, turn), (2, "rail_line", 8, turn),
                                                 (3, "rail_station", 31, (turn + 2) % 4)):
            page.click(f"#pieces button:nth-child({index})")
            point = [-80 + distance * dx, 70, 17 + distance * dz]
            assert page.evaluate("[drawing.id,turns,origin,axes(0)]") == [name, rotation, point, point]
            assert page.locator("#projects").input_value() == name
            assert page.evaluate("document.body.scrollWidth <= innerWidth")
    page.fill("#blocks", "32")
    page.fill("#whichLine", "3")
    assert not page.locator("#pieces button").count()
    page.fill("#whichLine", "2")
    page.click("#pieces button:nth-child(2)")
    assert page.evaluate("origin") == [-56, 70, 17]
    page.select_option("#endKind", "fork")
    page.click("#pieces button:last-child")
    assert page.evaluate("[drawing.id,turns,origin]") == ["rail_switch", 3, [-35, 70, 17]]
    assert "北支 X -35" in page.inner_text("#branchOffsets") and "Z 11" in page.inner_text("#branchOffsets")
    assert "南支 X -35" in page.inner_text("#branchOffsets") and "Z 23" in page.inner_text("#branchOffsets")
    page.select_option("#lineType", "ice_line")
    assert page.locator("#endSetting").is_hidden() and "蓝冰 × 148" in page.inner_text("#routeBill")
    page.click("#pieces button:last-child")
    assert page.evaluate("[drawing.id,turns,origin]") == ["ice_junction", 3, [-43, 70, 17]]
    page.fill("#baseY", "124")
    assert "范围" in page.inner_text("#linkResult") and not page.locator("#pieces button").count()
    page.fill("#baseY", "70")
    page.fill("#baseX", "29999980")
    assert "范围" in page.inner_text("#linkResult")
    page.fill("#baseX", "0")
    page.fill("#whichLine", "1")
    page.fill("#blocks", "34")
    page.click("#assembly summary")


def routes(page):
    page.select_option("#projects", "portal_hub")
    assert page.locator("#portalCalc").is_visible() and page.locator("#careers").is_hidden()
    page.fill("#portalX", "-9")
    page.fill("#portalZ", "327")
    result = page.locator("#portalResult")
    assert "X -2" in result.inner_text() and "Z 40" in result.inner_text()
    page.select_option("#fromRealm", "nether")
    assert "X -72" in result.inner_text() and "Z 2616" in result.inner_text()
    page.fill("#portalZ", "4000000")
    assert "边界" in result.inner_text()
    page.fill("#blocks", "34")
    assert "2 个整段" in page.inner_text("#lineResult") and "另有 2" in page.inner_text("#lineResult")
    assert "铁轨 × 28" in page.inner_text("#lineBill") and "动力铁轨 × 4" in page.inner_text("#lineBill")
    assembly(page)
    page.select_option("#projects", "ice_line")
    assert "蓝冰 × 96" in page.inner_text("#lineBill")
    page.fill("#blocks", "-2")
    assert not page.inner_text("#lineBill")
    page.select_option("#projects", "librarian")
    assert page.locator("#portalCalc").is_hidden() and page.locator("#careers").is_visible()
    assert "经验修补" in page.inner_text("#careerInfo")
    assert page.locator("#career option").count() == 13
    for job in page.evaluate("data.jobs"):
        page.select_option("#career", job["id"])
        assert job["station"] in page.inner_text("#careerInfo")
        assert job["buys"] in page.inner_text("#careerInfo")
        assert job["sells"] in page.inner_text("#careerInfo")
    page.select_option("#projects", "trade_hall")
    page.select_option("#booth0", "librarian")
    page.select_option("#booth1", "cleric")
    page.select_option("#booth2", "armorer")
    assert all(item in page.inner_text("#parts") for item in ("讲台", "酿造台", "高炉"))
    page.evaluate("navigate(drawing.steps.findIndex(s=>s[3]===T.LECTERN))")
    assert "朝南" in page.inner_text("#action")
    page.click("#rotate")
    assert "朝西" in page.inner_text("#action")
    for bay in range(3):
        page.select_option("#booth" + str(bay), "")
    assert "职业方块" in page.inner_text("#parts")
    for project in page.evaluate("data.routes"):
        page.select_option("#projects", project["id"])
        assert page.locator("#stages details").count() == len(project["stages"])
        assert page.locator("#faults details").count() == len(project["faults"])
        assert page.evaluate("document.body.scrollWidth <= innerWidth"), project["id"]
    page.select_option("#projects", "panic")
    assert page.locator("#route").is_hidden()


def download_file(page, selector, name):
    with page.expect_download() as result:
        page.click(selector)
    file = result.value
    assert file.suggested_filename == "MC-Guide-" + name + ".txt"
    raw = file.path().read_bytes()
    assert raw.startswith(b"\xef\xbb\xbf") and b"\r\n" in raw
    return raw.decode("utf-8-sig")


def work_sheets(page):
    """Test actual offline downloads, including a rotated and customised first booth."""
    def download(name):
        return download_file(page, "#saveList", name)

    page.select_option("#projects", "trade_hall")
    page.click("#all")
    assert page.locator("#worldChoice").is_hidden()
    for bay, job in enumerate(("librarian", "cleric", "armorer")):
        page.select_option(f"#booth{bay}", job)
    page.click("#rotate")
    page.eval_on_selector("#origin", "e => e.open = true")
    for axis, value in zip(("ox", "oy", "oz"), ("-3856", "72", "16395")):
        page.fill("#" + axis, value)
    assert not page.is_checked("#includeWorld")
    whole = download("trade_hall-r90-1-120")
    assert "-3856" not in whole and "16395" not in whole and whole.count("[ ] 第 ") == 120
    assert all(x + " × 1" in whole for x in ("讲台", "酿造台", "高炉"))
    page.evaluate("navigate(111)")
    page.click("#segment")
    page.check("#includeWorld")
    small = download("trade_hall-r90-112-113-world")
    assert "原点　X -3856  Y 72  Z 16395" in small and "书面朝西" in small and "站在西侧" in small
    assert "相对 X -1  Y 1  Z 0　世界 X -3857  Y 73  Z 16395" in small
    assert "讲台 × 1" in small and "酿造台 ×" not in small and "高炉 ×" not in small
    assert small.count("[ ] 第 ") == 2 and "第 113 步　现场确认" in small
    page.fill("#oy", "68")
    assert not page.is_checked("#includeWorld")
    page.click("#rest")
    rest = download("trade_hall-r90-112-120")
    assert rest.count("[ ] 第 ") == 9 and "-3856" not in rest and "第 120 步" in rest
    page.check("#includeWorld")
    page.select_option("#projects", "rail_station")
    assert page.locator("#worldChoice").is_hidden() and not page.is_checked("#includeWorld")
    page.click("#all")
    page.fill("#oy", "124")
    page.click("#next")
    assert "三个整数" in page.inner_text("#coordNote")
    page.fill("#ox", "0")
    page.fill("#oz", "0")
    assert "下界线路规划范围" in page.inner_text("#coordNote")
    page.fill("#oy", "123")
    assert "超出" not in page.inner_text("#coordNote")
    page.fill("#ox", "-29999981")
    assert "边界" not in page.inner_text("#coordNote")
    page.fill("#ox", "-29999982")
    assert "边界" in page.inner_text("#coordNote")
    page.fill("#ox", "29999981")
    assert "边界" in page.inner_text("#coordNote")
    page.fill("#ox", "12316")
    page.click("#rotate")
    page.evaluate("navigate(73)")
    page.click("#rest")
    page.check("#includeWorld")
    rail = download("rail_station-r90-74-257-world")
    assert rail.count("[ ] 第 ") == 184 and "世界 X 12316  Y 124  Z 0" in rail and "铺制动动力铁轨" in rail
    page.click("#clear")
    page.click("#all")
    assert page.locator("#worldChoice").is_hidden()
    # Switching plans keeps the custom booths in this tab. Restore the base plan for the full matrix.
    page.select_option("#projects", "trade_hall")
    assert all(item in page.inner_text("#parts") for item in ("讲台", "酿造台", "高炉"))
    for bay in range(3):
        page.select_option(f"#booth{bay}", "")
    assert "职业方块" in page.inner_text("#parts")


def exercise(page):
    assert page.locator("#projects option").count() == 36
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


def houses(page, cover=None):
    """Operate the rendered gallery with the pointer. Do not read renderer hit buffers."""
    if not page.is_visible("#homesIndex"):
        page.click("#galleryToggle")
    ids = page.evaluate("Object.keys(data.homes)")
    assert ids == ["cottage", "glasshouse", "windmill", "boathouse", "library", "lighthouse"]
    assert page.locator("#homeCards button").count() == 6
    assert page.evaluate("document.body.scrollWidth <= innerWidth")
    if cover:
        page.mouse.move(1, 1)
        page.locator("#homeCards").screenshot(path=str(cover))
    for name in ids:
        page.click("#open-" + name)
        page.wait_for_function("() => $('modelFocus').innerText.length > 0 && $('modelBoard').width > 200")
        assert page.evaluate("drawing.id") == name
        assert page.locator("#materialsView span").count() == 3
        assert page.evaluate("document.body.scrollWidth <= innerWidth")
        assert page.locator("#homeStages details").count() >= 4
        assert page.locator("#homeFaults details").count() >= 3
        page.click("#rotate")
        page.click("#inside")
        page.click("#orbitR")
        page.wait_for_function("() => $('cutValue').textContent === 'Y 2'")
        assert page.evaluate("turns === 1 && step === 0")
        page.click("#above")
        page.wait_for_function("() => $('viewInfo').textContent.includes('俯看')")
        page.focus("#cut")
        page.keyboard.press("Home")
        page.wait_for_function("() => $('cutValue').textContent === 'Y 0'")
        assert page.evaluate("turns === 1 && step === 0")
        page.click("#exterior")
        page.wait_for_function("() => $('viewInfo').textContent.includes('完整外观')")
        canvas = page.locator("#modelBoard")
        canvas.scroll_into_view_if_needed()
        point = canvas.evaluate("""el => {
            const r=el.getBoundingClientRect(), w=el.width, h=el.height;
            const buf=el.getContext('2d').getImageData(0,0,w,h).data;
            for(let y=Math.floor(h*.25);y<h*.8;y+=6) for(let x=Math.floor(w*.45);x<w*.65;x+=6){
                if([0,4,-4,4*w,-4*w].every(k=>buf[(y*w+x+k)*4+3]>240))
                    return [r.left+(x+.5)*r.width/w,r.top+(y+.5)*r.height/h]
            }
        }""")
        assert point, name
        page.mouse.move(*point)
        page.wait_for_function("() => $('modelFocus').textContent.startsWith('第 ')")
        caption = page.inner_text("#modelFocus")
        if page.viewport_size["width"] < 500:
            page.touchscreen.tap(*point)
        else:
            page.mouse.click(*point)
        assert page.evaluate("turns") == 1
        assert page.input_value("#step") == caption.split()[1], (name, caption)
        assert page.inner_text("#action") in caption
        assert page.evaluate("document.body.scrollWidth <= innerWidth")
        page.click("#review")
        assert page.evaluate("() => $('homeChecks').getBoundingClientRect().top < innerHeight")
        page.click("#indexReturn")
    page.click("#galleryToggle")
    assert page.is_visible("#plans")
    page.select_option("#projects", "panic")
    assert not page.is_visible("#homeDetail") and not page.is_visible("#homeChecks")


def village(page, screenshot=None):
    """Travel from the site layout to each construction plan, including negative world coordinates."""
    page.click("#galleryToggle")
    page.click("#planVillage")
    assert page.locator("#villageMap .siteSpot").count() == 6
    assert page.evaluate("document.body.scrollWidth <= innerWidth")
    assert page.inner_text("#siteSize") == "建筑范围　X 61 × Z 42 格"
    if screenshot:
        page.mouse.move(1, 1)
        page.locator("#villagePanel").screenshot(path=str(screenshot))
    assert page.evaluate("""() => {
      const c = $('villageMap').querySelector('canvas');
      return c.getContext('2d').getImageData(580,80,4,4).data[3] === 255;
    }""")
    page.locator("#villageMap button").nth(4).click()
    assert page.evaluate("[drawing.id,origin,turns]") == ["library", [11, -60, -10], 0]
    page.click("#nextHome")
    assert page.evaluate("[drawing.id,origin]") == ["lighthouse", [22, -60, 11]]
    page.click("#indexReturn")
    for selector, value in [("siteX", "-4321"), ("siteY", "62"), ("siteZ", "9876")]:
        page.fill("#" + selector, value)
    # Offsets are independently derived from the six fixed door locations in Harbor.
    assert page.evaluate("""() => {
        const expected = {cottage:[-15,-7],glasshouse:[-30,-17],windmill:[-9,-23],
                          boathouse:[0,0],library:[10,-18],lighthouse:[21,3]};
        let runs=0;
        for(let r=0;r<4;r++){
          $('shore').selectedIndex=r;
          $('shore').dispatchEvent(new Event('input'));
          const occupied=new Set();
          for(const [id,[x,z]] of Object.entries(expected)){
            const [dx,dz]=[[x,z],[-z,x],[-x,-z],[z,-x]][r];
            $('plot-'+id).click();
            const point=[-4321+dx,62,9876+dz];
            if(origin.join()!==point.join() || turns!==r || drawing.id!==id || step!==0 ||
               $('includeWorld').checked || !$('origin').open) throw Error('village '+id+' '+r);
            const cells = new Set();
            for(let i=0;i<drawing.steps.length;i++){
              const p=axes(i).join();
              if(occupied.has(p))throw Error(id+' overlaps '+p);
              cells.add(p);
            }
            for(const pos of cells)occupied.add(pos);
            $('indexReturn').click();
            if($('villagePanel').hidden) throw Error('lost layout');
            runs++;
          }
        }
        return runs;
    }""") == 24
    assert page.inner_text("#siteSize") == "建筑范围　X 42 × Z 61 格"
    assert "图上为西" in page.inner_text("#siteHeading")
    sheet = download_file(page, "#siteSave", "village-r270")
    assert "世界 X" not in sheet and "9876" not in sheet and "-4321" not in sheet
    assert "附魔书阁　相对 X -18  Y 0  Z -10" in sheet and sheet.count("终点　相对") == 9
    bill = page.evaluate("""() => {
        const result={};
        for(const d of data.drawings.filter(d=>d.group==='实用建筑')){
          for(const s of d.steps){
            const item=data.parts[s[3]].material;
            if(item)result[item]=(result[item]||0)+1;
          }
        }
        return result;
    }""")
    assert len(bill) > 30
    rows = [s for s in sheet.splitlines() if s.startswith("[ ] ") and " × " in s]
    assert sorted(rows) == sorted(f"[ ] {item} × {count}" for item, count in bill.items())
    page.check("#siteWorld")
    personal = download_file(page, "#siteSave", "village-r270-world")
    assert "世界 X -4339  Y 62  Z 9866" in personal and personal.count("世界 X") == 24
    for axis, bad in (("Y", "298"), ("Y", "-63"), ("X", "-29999983"), ("Z", "29999983"),
                      ("Z", ""), ("X", "1.1")):
        page.click("#siteReset")
        page.fill("#site"+axis, bad)
        assert page.is_visible("#siteWarning") and page.is_disabled("#siteSave")
        assert not page.is_checked("#siteWorld") and page.is_disabled("#plot-windmill")
    page.click("#siteReset")
    for height in ("-62", "297"):
        page.fill("#siteY", height)
        assert page.is_enabled("#siteSave")
    for back in ("#planVillage", "#galleryToggle"):
        if not page.is_visible("#villagePanel"):
            page.click("#galleryToggle")
            page.click("#planVillage")
        assert not page.is_checked("#siteWorld")
        page.fill("#siteY", "62")
        page.select_option("#shore", index=1)
        page.check("#siteWorld")
        page.click("#plot-cottage")
        assert page.evaluate("turns===1 && origin[1]===62")
        page.check("#includeWorld")
        page.click("#indexReturn")
        page.click(back)
        if back == "#planVillage":
            page.click("#open-cottage")
        assert page.evaluate("drawing.id==='cottage' && origin===null && turns===0 && !$('includeWorld').checked")
        assert "世界 X" not in page.evaluate("workList().text")
    page.select_option("#projects", "panic")
    assert page.evaluate("origin===null && turns===0 && $('homeDetail').hidden")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--chromium", help="Use an existing Chromium executable")
    parser.add_argument("--cover", type=Path, help="Save a desktop gallery screenshot for the building guide")
    parser.add_argument("--layout", type=Path, help="Save the interactive village layout for the building guide")
    parser.add_argument("guide", nargs="?", type=Path, default=GUIDE)
    args = parser.parse_args()
    html = args.guide.read_text(encoding="utf-8")
    with sync_playwright() as playwright:
        browser = playwright.chromium.launch(executable_path=args.chromium, timeout=150_000)
        for width, height, scale in SCREENS:
            errors = []
            page = browser.new_page(viewport={"width": width, "height": height},
                                    device_scale_factor=scale, offline=True, has_touch=width < 500)
            page.on("pageerror", lambda error: errors.append(str(error)))
            page.on("request", lambda request: errors.append(request.url))
            page.set_default_timeout(120_000)
            page.set_content(html, wait_until="load")
            if page.is_visible("#homesIndex"):
                page.click("#galleryToggle")
            count, failures = exercise(page)
            routes(page)
            work_sheets(page)
            bills = segment_bill(page)
            links = page.evaluate(CHECK_LINKS)
            booths = page.evaluate(CHECK_BOOTHS)
            houses(page, args.cover if width == 1340 else None)
            village(page, args.layout if width == 1340 else None)
            assert (links, booths) == (36, 2744)
            assert count == 432 and not failures and not errors, (width, count, failures, errors)
            print(f"PASS {width}x{height} scale={scale} checks={count} segment-bills={bills} "
                  f"routes={links} halls={booths} homes=6 village=24 downloads=6 requests=0", flush=True)
            page.close()
        browser.close()


if __name__ == "__main__":
    main()
