package io.github.smallling.mcguide.projects;

import java.util.HashSet;
import java.util.List;
import java.util.Map;

/** Static, top-down views of the independent mechanism fixtures. No world access. */
record Layouts(Map<String, Symbol> legend, List<Lab> examples) {
    record Symbol(String glyph, String meaning, String block, String facing, String edge, String style) {}
    record Layer(int y, List<String> rows, String how) {}
    record Lab(String id, int x, int z, List<Layer> layers) {}

    Layouts {
        legend = Map.copyOf(legend);
        examples = List.copyOf(examples);
        var ids = new HashSet<String>();
        for (var lab : examples) {
            if (!ids.add(lab.id()) || lab.layers().isEmpty()) throw new IllegalArgumentException("Invalid layout id");
            int width = lab.layers().getFirst().rows().getFirst().length();
            int depth = lab.layers().getFirst().rows().size();
            int last = Integer.MIN_VALUE;
            for (Layer layer : lab.layers()) {
                if (layer.y() <= last || layer.how().isEmpty() || layer.rows().size() != depth || depth > 5)
                    throw new IllegalArgumentException("Bad layer " + lab.id());
                last = layer.y();
                for (String row : layer.rows()) {
                    if (row.length() != width || width > 22) throw new IllegalArgumentException("Bad width " + lab.id());
                    for (char cell : row.toCharArray()) {
                        if (cell == '.') continue;
                        var symbol = legend.get(String.valueOf(cell));
                        if (symbol == null || symbol.meaning().isBlank() || symbol.glyph().isBlank())
                            throw new IllegalArgumentException("Unknown key " + cell);
                    }
                }
            }
        }
    }

    Lab get(Project project) {
        return examples.stream().filter(l -> l.id().equals(project.id())).findFirst().orElseThrow();
    }

    static Layouts load() { return Project.read("layouts.json", Layouts.class); }
}
