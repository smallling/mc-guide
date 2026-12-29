package io.github.smallling.mcguide.projects;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/** A small, versioned, relative-coordinate blueprint. Rotation is clockwise from above. */
record Blueprint(String id, String edition, String gameVersion, int revision, String front,
                 List<String> axes, List<Piece> steps) {
    record Pos(int x, int y, int z) {
        Pos plus(Pos p) { return new Pos(x + p.x, y + p.y, z + p.z); }
        Pos turn(int turns) {
            return switch (Math.floorMod(turns, 4)) {
                case 1 -> new Pos(-z, y, x);
                case 2 -> new Pos(-x, y, -z);
                case 3 -> new Pos(z, y, -x);
                default -> this;
            };
        }
        boolean valid() { return Math.abs((long)x) <= 30000000 && Math.abs((long)z) <= 30000000 && y >= -2048 && y < 2048; }
        double distance(double px, double py, double pz, double height) {
            double dx = x + .5 - px, dy = y + height - py, dz = z + .5 - pz;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
        String display() { return x + " " + y + " " + z; }
    }

    enum Face {
        SOUTH("南", 0, 0, 1), WEST("西", -1, 0, 0), NORTH("北", 0, 0, -1),
        EAST("东", 1, 0, 0), DOWN("下", 0, -1, 0);
        final String text;
        final Pos offset;
        Face(String text, int x, int y, int z) { this.text = text; offset = new Pos(x, y, z); }
        Face turn(int turns) { return this == DOWN ? this : values()[Math.floorMod(ordinal() + turns, 4)]; }
        static Face parse(String value) { return valueOf(value.toUpperCase(Locale.ROOT)); }
    }

    record Piece(String key, String block, List<Integer> pos, String facing, String feeds, String label) {
        Piece {
            pos = List.copyOf(pos);
            if (key.isBlank() || label.isBlank() || pos.size() != 3 || pos.stream().anyMatch(n -> n < -16 || n > 16)
                    || !List.of("minecraft:chest", "minecraft:hopper", "minecraft:furnace").contains(block))
                throw new IllegalArgumentException("Invalid piece " + key);
            Face.parse(facing);
        }
        Pos offset(int turns) { return new Pos(pos.get(0), pos.get(1), pos.get(2)).turn(turns); }
        Face face(int turns) { return Face.parse(facing).turn(turns); }
        String name() {
            return switch (key) {
                case "out" -> "成品箱";
                case "extract" -> "出料漏斗";
                case "fuel" -> "燃料漏斗";
                case "fuelBox" -> "燃料箱";
                case "input" -> "入料漏斗";
                case "inputBox" -> "原料箱";
                default -> "熔炉";
            };
        }
    }

    Blueprint {
        if (!"smelter.single".equals(id) || !"java".equals(edition) || !"1.21.1".equals(gameVersion)
                || revision != 1 || !"south".equals(front) || !axes.equals(List.of("east", "up", "south"))
                || steps.size() != 7) throw new IllegalArgumentException("Unsupported blueprint");
        steps = List.copyOf(steps);
        var known = new HashMap<String, Pos>();
        var occupied = new HashSet<Pos>();
        for (var piece : steps) {
            Pos pos = piece.offset(0);
            if (known.put(piece.key(), pos) != null || !occupied.add(pos))
                throw new IllegalArgumentException("Duplicate position or key");
            if (piece.block().equals("minecraft:hopper")
                    && !pos.plus(piece.face(0).offset).equals(known.get(piece.feeds())))
                throw new IllegalArgumentException("Discontinuous hopper " + piece.key());
        }
    }

    static Blueprint load() { return Project.read("auto-smelter.json", Blueprint.class); }
}
