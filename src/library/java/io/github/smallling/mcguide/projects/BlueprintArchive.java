package io.github.smallling.mcguide.projects;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtSizeTracker;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.LocalDateTime;
import java.util.*;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static io.github.smallling.mcguide.projects.WorkshopPlan.Style;

/** Optional documentation build. Does not read a world or initialize the in-game workshop. */
public final class BlueprintArchive implements ClientModInitializer {
    private final StringBuilder index = new StringBuilder("编号,分组,名称,宽,深,高,成品方块数,文件名\r\n");
    private int drawings, blocks;

    @Override public void onInitializeClient() {
        String destination = System.getProperty("mcguide.exportArchive");
        if (destination == null) return;
        try {
            write(Path.of(destination));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        // The first asset reload can still be populating the texture manager at CLIENT_STARTED.
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (client.isFinishedLoading() && client.getOverlay() == null) client.scheduleStop();
        });
    }

    private void write(Path file) throws IOException {
        var projects = Project.load();
        Files.createDirectories(file.getParent());
        Path temp = Files.createTempFile(file.getParent(), "blueprints-", ".tmp");
        try {
            try (var zip = new ZipOutputStream(Files.newOutputStream(temp))) {
                for (var art : Architecture.values()) add(zip, art.group, art.design(Architecture.Shape.DEFAULT));
                for (var district : District.values()) add(zip, "基地", district.design(projects, 0, true));
                for (var lesson : Lessons.values()) add(zip, "红石 " + lesson.level, lesson.design(projects));
                if (drawings != 56) throw new IOException("Incomplete blueprint set");
                pack(zip, "图纸目录.csv", utf8(index.toString()));
                pack(zip, "使用说明.txt", utf8("""
                        MC Guide 工程图纸  ·  Minecraft Java 版 1.21.1

                        本包有 56 种设计，每种提供两份文件。选择一种格式即可。
                        打开图纸目录.csv 可按编号、名称和尺寸找图。尺寸顺序为宽、深、高。
                        建筑与构件位于 01–36，基地位于 37–41，红石实验位于 42–56。

                        在 MC Guide 中打开
                        1. 安装同版本的核心、工程包与适配的 Fabric API。
                        2. 把 litematic 或 schem 目录内选中的文件直接放在游戏目录下的
                           config/mcguide-projects/blueprints/ 里，遇到同名文件请先备份。
                        3. 进入生存模式，瞄准地基顶面按 J，选择「本地图纸 → 载入文件」。
                           标记原点、试摆全息，再核对高度、材料和净空。

                        文件为默认姿态和材质的成品方块，格式为 Litematica v6 与 Sponge v3。
                        不含玩家、容器物品、实体、指定施工顺序和试机步骤。导入时会重排步骤。
                        需要完整分区、调试或实操课程，请直接在 J 选择对应的内置图纸。
                        建造机器先隔离电源和水流，复核方向、滤料、工作站和止挡，再逐段试机。
                        """.replace("\n","\r\n")));
            }
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temp);
        }
        System.out.printf(Locale.ROOT, "Blueprints verified: %d designs x 2 formats, %,d blocks per set%n", drawings, blocks);
    }

    private void add(ZipOutputStream zip, String group, WorkshopPlan source) throws IOException {
        var plan = source.styled(Style.DEFAULT);
        var b = plan.box;
        blocks += plan.solids;
        var name = String.format(Locale.ROOT, "%02d-%s", ++drawings, plan.name);
        if (!name.matches("[\\p{L}\\p{N} ·×+、（）_-]+")) throw new IOException("Unexpected title " + name);
        index.append(drawings).append(',').append(group).append(',').append(plan.name).append(',')
                .append(b.width()).append(',').append(b.depth()).append(',').append(b.height()).append(',')
                .append(plan.solids).append(',').append(name).append("\r\n");
        for (boolean lite : new boolean[]{false, true}) {
            String kind = lite ? "litematic" : "schem";
            String entry = name + "." + kind;
            var root = PlanFiles.encode(plan, plan.name, List.of(), lite);
            // No player timestamps in generated reference drawings. Keep byte-identical rebuilds.
            if (lite) {
                root.getCompound("Metadata").putLong("TimeCreated", 0);
                root.getCompound("Metadata").putLong("TimeModified", 0);
            }
            var out = new ByteArrayOutputStream();
            NbtIo.writeCompressed(root, out);
            var bytes = out.toByteArray();
            var decoded = NbtIo.readCompressed(new ByteArrayInputStream(bytes), NbtSizeTracker.of(16 * 1024 * 1024));
            var copy = PlanFiles.decode(entry, decoded).plan();
            if (copy.solids != plan.solids) throw new IOException("Count mismatch " + entry);
            for (var pos : plan.last.keySet()) {
                var expected = plan.block(pos);
                if (expected.air()) continue;
                var actual = copy.block(pos);
                if (actual == null || actual.state() != expected.state()) throw new IOException(entry + " at " + pos);
            }
            pack(zip, kind + "/" + entry, bytes);
        }
    }

    private static byte[] utf8(String text) {
        return ("\uFEFF" + text).getBytes(StandardCharsets.UTF_8);
    }

    private static void pack(ZipOutputStream zip, String name, byte[] payload) throws IOException {
        var entry = new ZipEntry(name);
        entry.setTimeLocal(LocalDateTime.of(1980, 1, 2, 0, 0));
        zip.putNextEntry(entry);
        zip.write(payload);
        zip.closeEntry();
    }
}
