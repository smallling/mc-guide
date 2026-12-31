package io.github.smallling.mcguide.projects;

import com.google.gson.Gson;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Documentation build only. The offline viewer reads the same plans, including temporary operations. */
public final class PlanExport {
    private PlanExport() {}

    record Part(String glyph, String material) {}
    record Phase(int start, String title) {}
    record Instruction(List<String> title, List<String> note, List<String> placement) {}
    record Counter(int tile, int instruction) {}
    record Home(Project guide, List<int[]> boxes) {}
    record Drawing(String id, String group, String name, List<String> anchor, String extras,
                   List<Phase> phases, List<int[]> steps) {}
    record Atlas(List<Part> parts, List<Drawing> drawings, Map<String, Integer> tile,
                 List<Instruction> instructions, List<Project> routes, List<TradeGuide.Job> jobs,
                 Map<String, Counter> counters, Map<String, Home> homes) {}

    private static int instruction(BuildPlan.Cell cell, Map<Instruction, Integer> instructions) {
        var rotations = List.of(0, 1, 2, 3);
        var description = new Instruction(rotations.stream().map(cell::title).toList(),
                rotations.stream().map(cell::how).toList(), rotations.stream().map(cell::placement).toList());
        return instructions.computeIfAbsent(description, d -> instructions.size());
    }

    static String export() {
        var parts = new ArrayList<Part>();
        for (var tile : Tile.values()) parts.add(new Part(tile.glyph(), tile.material));
        var instructions = new LinkedHashMap<Instruction, Integer>();
        var drawings = new ArrayList<Drawing>();
        var homes = new LinkedHashMap<String, Home>();
        var rotations = List.of(0, 1, 2, 3);
        var catalog = Project.load();
        for (var p : catalog) {
            for (int v = 0; v < (p.id().equals("natural") ? 2 : 1); v++) {
                var plan = BuildPlan.create(p, v == 1);
                if (p.home()) homes.put(p.id(), new Home(p, PlanModel.build(plan)));
                var steps = new ArrayList<int[]>();
                var phases = new ArrayList<Phase>();
                BuildPlan.Section last = null;
                for (var cell : plan.steps()) {
                    if (last != cell.section()) {
                        last = cell.section();
                        phases.add(new Phase(steps.size(), last.title()));
                    }
                    int key = instruction(cell, instructions);
                    var pos = cell.at();
                    steps.add(new int[]{pos.x(), pos.y(), pos.z(), cell.tile().ordinal(), key, phases.size() - 1});
                }
                String suffix = !p.id().equals("natural") ? "" : v == 1 ? " · 补刀" : " · 掉落";
                drawings.add(new Drawing(p.id() + (v == 1 ? "_xp" : ""), p.group(), p.name() + suffix,
                        rotations.stream().map(r -> BuildPlan.rotate(plan.anchor(), r)).toList(),
                        plan.extras(), phases, steps));
            }
        }
        var tiles = new LinkedHashMap<String, Integer>();
        for (var t : Tile.values()) tiles.put(t.name(), t.ordinal());
        var routes = catalog.stream().filter(p -> p.transport() || p.village()).toList();
        var hall = routes.stream().filter(p -> p.id().equals("trade_hall")).findFirst().orElseThrow();
        var counters = new LinkedHashMap<String, Counter>();
        for (var job : TradeGuide.JOBS) {
            var site = new Progress();
            site.assign(0, job);
            var cell = BuildPlan.create(hall, false, site).steps().stream()
                    .filter(c -> c.tile() == job.tile()).findFirst().orElseThrow();
            counters.put(job.id(), new Counter(cell.tile().ordinal(), instruction(cell, instructions)));
        }
        return new Gson().toJson(new Atlas(parts, drawings, tiles, List.copyOf(instructions.keySet()), routes,
                TradeGuide.JOBS, counters, homes));
    }

    public static void main(String[] args) throws IOException {
        Path output = Path.of(args[1]);
        Files.createDirectories(output.getParent());
        var template = Files.readString(Path.of(args[0]));
        if (!template.contains("/*PLANS*/") || !template.contains("<!--HOMES-->"))
            throw new IOException("Missing plan or gallery insertion point");
        var gallery = Files.readString(Path.of(args[0]).resolveSibling("atlas-homes.html"))
                .replace("<!--VILLAGE-->", Files.readString(Path.of(args[0]).resolveSibling("atlas-village.html")));
        var page = template.replace("<!--HOMES-->", gallery).replace("/*PLANS*/", export());
        Files.writeString(output, page);
        Files.writeString(output.resolveSibling("MC-Guide-Homes.html"), page
                .replace("<body>", "<body data-start=\"homes\">")
                .replace("<title>MC Guide · 逐格建造图册", "<title>MC Guide · 松湾村建筑图鉴"));
    }
}
