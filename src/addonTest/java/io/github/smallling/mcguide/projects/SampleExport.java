package io.github.smallling.mcguide.projects;

import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.nbt.NbtString;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Export only the single world created by a completed, isolated gallery trial. */
public final class SampleExport {
    private SampleExport() {}

    private static void file(ZipOutputStream out, String name, byte[] contents) throws IOException {
        var entry = new ZipEntry("SongwanVillage/" + name);
        entry.setTime(0L);
        out.putNextEntry(entry);
        out.write(contents);
        out.closeEntry();
    }

    private static byte[] icon() throws IOException {
        var cottage = Project.load().stream().filter(p -> p.id().equals("cottage")).findFirst().orElseThrow();
        var frame = new HomeDrawing(HomeModel.build(BuildPlan.create(cottage,false)), 64, 64, 0, 8, false);
        var icon = new BufferedImage(64,64,BufferedImage.TYPE_INT_RGB);
        for(int y=0;y<64;y++) for(int x=0;x<64;x++) {
            int c=frame.pixels[y*64+x];
            icon.setRGB(x,y,c==0 ? 0x193c36 : c);
        }
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(icon,"PNG",bytes);
        return bytes.toByteArray();
    }

    private static byte[] level(Path save) throws IOException {
        var tag = NbtIo.readCompressed(save.resolve("level.dat"), NbtSizeTracker.of(8_388_608));
        var data = tag.getCompound("Data");
        if (!data.getString("LevelName").equals(save.getFileName().toString())
                || !data.getCompound("Version").getString("Name").equals("1.21.1")
                || data.getCompound("WorldGenSettings").getLong("seed") != 918236L
                || data.getInt("SpawnX") != -4 || data.getInt("SpawnZ") != 3 || data.getInt("SpawnY") != -60)
            throw new IOException("Unexpected sample world");
        data.remove("Player");
        data.putString("LevelName", "松湾村 · 建筑示范");
        data.putInt("GameType", 0);
        data.putBoolean("allowCommands",false);
        // All blocks are vanilla. Do not make a reader install test-time data packs.
        var enabled = new NbtList();
        enabled.add(NbtString.of("vanilla"));
        data.getCompound("DataPacks").put("Enabled",enabled);
        var bytes = new ByteArrayOutputStream();
        NbtIo.writeCompressed(tag,bytes);
        return bytes.toByteArray();
    }

    public static void main(String[] args) throws IOException {
        var dir = Path.of(args[0]).toRealPath();
        if (!dir.endsWith("guide-smoke")) throw new IOException("Use the isolated sample task directory");
        var log = Files.readString(dir.resolve("test.log"));
        if (!log.contains("MCGUIDE HOMES PASS") || !log.contains("MCGUIDE HOME captured harbor")
                || !log.contains("All dimensions are saved") || log.contains("AssertionError"))
            throw new IOException("Finish the sample trial and its final save before exporting");
        Path save;
        try (var worlds=Files.list(dir.resolve("saves"))) {
            var list=worlds.filter(p -> Files.isDirectory(p, LinkOption.NOFOLLOW_LINKS)).toList();
            if (list.size()!=1 || !list.getFirst().getFileName().toString().matches("mcguide-qa-[a-f0-9-]{36}"))
                throw new IOException("Expected a single disposable gallery save");
            save=list.getFirst();
        }
        var output = Path.of(args[1]);
        Files.createDirectories(output.getParent());
        try (var out=new ZipOutputStream(Files.newOutputStream(output))) {
            file(out,"level.dat",level(save));
            file(out,"icon.png",icon());
            for (var folder:List.of("region","entities","poi")) {
                try (var entries=Files.list(save.resolve(folder))) {
                    for(var path:entries.sorted().toList()) {
                        if (Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)
                                && path.getFileName().toString().matches("r\\.-?\\d+\\.-?\\d+\\.mca"))
                            file(out,folder+"/"+path.getFileName(),Files.readAllBytes(path));
                    }
                }
            }
        }
        System.out.println("Created " + output);
    }
}
