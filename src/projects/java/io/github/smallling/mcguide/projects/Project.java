package io.github.smallling.mcguide.projects;

import com.google.gson.Gson;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** A stage is not automatically accepted just because the previous instruction was shown. */
record Project(String id, String group, String name, String summary, String supplies,
               List<Stage> stages, List<Fault> faults) {
    record Stage(String action, String how, String test) {
        Stage { require(action, how, test); }
    }
    record Fault(String symptom, String action, String check) {
        Fault { require(symptom, action, check); }
    }

    Project {
        require(id, group, name, summary, supplies);
        if (!id.matches("[a-z_]+") || stages.size() < 3 || faults.isEmpty())
            throw new IllegalArgumentException("Invalid project " + id);
        stages = List.copyOf(stages);
        faults = List.copyOf(faults);
    }

    private static void require(String... fields) {
        for (String field : fields)
            if (field == null || field.isBlank()) throw new IllegalArgumentException("Missing project field");
    }

    static List<Project> load() {
        var entries = new ArrayList<>(List.of(read("projects.json", Project[].class)));
        entries.addAll(List.of(read("routes.json", Project[].class)));
        entries.addAll(List.of(read("homes.json", Project[].class)));
        var ids = new HashSet<String>();
        for (var entry : entries)
            if (!ids.add(entry.id())) throw new IllegalArgumentException("Duplicate project");
        return List.copyOf(entries);
    }

    static <T> T read(String name, Class<T> type) {
        var stream = Project.class.getResourceAsStream("/assets/mcguide_projects/" + name);
        if (stream == null) throw new IllegalStateException("Missing handbook " + name);
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return new Gson().fromJson(reader, type);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
    }

    boolean smelter() { return id.equals("smelter"); }
    boolean spawn() { return id.equals("natural") || id.equals("creeper") || spawner(); }
    boolean spawner() { return id.equals("spawner"); }
    boolean iron() { return id.equals("panic") || id.equals("social"); }
    boolean transport() { return group.equals("下界交通"); }
    boolean village() { return group.equals("村民交易"); }
    boolean home() { return group.equals("实用建筑"); }
    boolean clinic() { return id.equals("cure_clinic"); }
    boolean hostile() { return spawn() || id.equals("panic") || clinic(); }
}
