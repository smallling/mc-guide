package io.github.smallling.mcguide.projects;

import net.minecraft.SharedConstants;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.*;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.GZIPInputStream;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.WorkshopPlan.*;

/** Local exchange. Only block states and explicit plain-text tutorial notes cross this boundary.
 * Never deserialize entities, containers, rich text, commands or scheduled ticks into a world. */
final class PlanFiles {
    private static final int FILE_LIMIT = 4 * 1024 * 1024, RAW_LIMIT = 12 * 1024 * 1024;
    private static final int PALETTE_LIMIT = 8192, REGION_LIMIT = 64;
    private final Path directory;

    PlanFiles(Path folder) { this.directory=folder; }

    record Note(Pos pos, String text) {}
    record FilePlan(WorkshopPlan plan, List<Note> notes) {}

    private static boolean allowed(String name) {
        String lower=name.toLowerCase(Locale.ROOT);
        return !name.contains("/") && !name.contains("\\") && !name.startsWith(".")
                && name.length()<=150 && clean(name,150).equals(name)
                && (lower.endsWith(".schem") || lower.endsWith(".litematic"));
    }

    static String clean(String text, int length) {
        if (text==null) return "";
        StringBuilder s=new StringBuilder();
        text.codePoints().filter(c -> c!=167 && !Character.isISOControl(c) && Character.getType(c)!=Character.FORMAT
                && Character.getType(c)!=Character.SURROGATE).limit(length).forEach(s::appendCodePoint);
        return s.toString().strip();
    }

    List<String> list() throws IOException {
        Files.createDirectories(directory);
        if (Files.isSymbolicLink(directory)) throw new IOException("图纸目录不能是链接");
        try (var files=Files.list(directory)) {
            return files.filter(f -> Files.isRegularFile(f,LinkOption.NOFOLLOW_LINKS))
                    .map(f -> f.getFileName().toString()).filter(PlanFiles::allowed).limit(512).sorted().toList();
        }
    }

    FilePlan read(String file) throws IOException {
        if (!allowed(file) || Files.isSymbolicLink(directory)) throw new IOException("图纸路径不可用");
        Path path=directory.resolve(file);
        if (!Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS) || Files.size(path)>FILE_LIMIT)
            throw new IOException("图纸不存在或超过 4 MiB");
        try (var input=Files.newInputStream(path,LinkOption.NOFOLLOW_LINKS)) {
            byte[] raw=input.readNBytes(FILE_LIMIT+1);
            if (raw.length>FILE_LIMIT || raw.length<3) throw new IOException("文件尺寸异常");
            if (raw[0]==0x1f && raw[1]==(byte)0x8b) {
                try (var gzip=new GZIPInputStream(new ByteArrayInputStream(raw))) {
                    raw=gzip.readNBytes(RAW_LIMIT+1);
                }
            }
            if (raw.length>RAW_LIMIT) throw new IOException("解压后超过 12 MiB");
            var data = new DataInputStream(new ByteArrayInputStream(raw));
            NbtCompound root=NbtIo.readCompound(data,NbtSizeTracker.of(16*1024*1024));
            if (data.available()!=0) throw new IOException("文件末尾有额外数据");
            return decode(file, root);
        } catch (RuntimeException e) {
            throw new IOException("方块或格式不支持 · 需 Java 1.21.1 原版方块",e);
        }
    }

    String write(WorkshopPlan plan, String title, List<Note> notes, boolean lite) throws IOException {
        Files.createDirectories(directory);
        if (Files.isSymbolicLink(directory)) throw new IOException("图纸目录不能是链接");
        String name=clean(title,40).replaceAll("[^\\p{L}\\p{N}_ -]", "_");
        if (name.isBlank()) name="MC-Guide";
        var root=encode(plan,name,notes,lite);
        var out=new ByteArrayOutputStream();
        NbtIo.writeCompressed(root,out);
        if (out.size()>FILE_LIMIT) throw new IOException("图纸太大");
        for (int i=1;i<=1000;i++) {
            String file=name+(i>1?"-"+i:"")+(lite?".litematic":".schem");
            try {
                Files.write(directory.resolve(file),out.toByteArray(),StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);
                return file;
            } catch (FileAlreadyExistsException ignored) { /* Never overwrite existing drawings. */ }
        }
        throw new IOException("请更换图纸名");
    }

    // Map a note to its original cell and copy number, then apply the new layout.
    // Copies can have distinct notes. Growing an array clones the first copy's notes.
    static List<Note> relocate(List<Note> notes,WorkshopPlan before,Style old,WorkshopPlan after,Style style) {
        if(notes.isEmpty()) return List.of();
        Map<Pos,String> result=new LinkedHashMap<>();
        for(var note:notes) {
            Pos local=old.inverse(note.pos);
            for(int i=0;i<old.count();i++) {
                var shift=old.delta(before.box,i);
                var raw=new Pos(local.x()-shift.x(),local.y(),local.z()-shift.z());
                if(!before.box.contains(raw)) continue;
                var task=after.block(raw);
                if(i<style.count() && task!=null && !task.air()) {
                    result.put(style.transform(raw.plus(style.delta(after.box,i))),note.text);
                    if(i==0) for(int j=old.count();j<style.count();j++)
                        result.put(style.transform(raw.plus(style.delta(after.box,j))),note.text);
                }
                break;
            }
        }
        if(result.size()>128) throw new IllegalArgumentException("拼接后注释超过 128 条，请减少分段");
        return result.entrySet().stream().map(e->new Note(e.getKey(),e.getValue())).toList();
    }

    private static void require(boolean ok) {
        if (!ok) throw new IllegalArgumentException("图纸尺寸、版本或调色板异常");
    }
    private static int volume(int x,int y,int z) {
        require(x>=1 && y>=1 && z>=1 && x<=MAX_SIDE && y<=MAX_SIDE && z<=MAX_SIDE && x*y*z<=MAX_VOLUME);
        return x*y*z;
    }
    private static int bits(int count) { return Math.max(2,32-Integer.numberOfLeadingZeros(count-1)); }
    private static Pos vector(NbtCompound tag) {
        require(tag.contains("x",99) && tag.contains("y",99) && tag.contains("z",99));
        return new Pos(tag.getInt("x"),tag.getInt("y"),tag.getInt("z"));
    }
    private static NbtCompound vector(Pos p) {
        var v=new NbtCompound();
        v.putInt("x",p.x()); v.putInt("y",p.y()); v.putInt("z",p.z());
        return v;
    }

    static FilePlan decode(String file, NbtCompound root) {
        boolean lite=file.toLowerCase(Locale.ROOT).endsWith(".litematic");
        if (!lite && root.contains("Schematic",10)) root=root.getCompound("Schematic");
        var cells = new LinkedHashMap<Pos,BlockState>();
        if (lite) litematic(root,cells);
        else sponge(root,cells);
        require(!cells.isEmpty());
        var meta=root.getCompound("Metadata");
        String name=clean(meta.getString("Name"),48);
        if (name.isEmpty()) name=clean(file.substring(0,file.lastIndexOf('.')),48);
        String guide=clean(meta.getString("Description"),150);
        if (guide.isBlank()) guide="逐层架设，电源最后接。容器、实体和文字另行补齐。";
        List<Note> notes=new ArrayList<>();
        var tutorials=meta.getList("MCGuideNotes",10);
        require(tutorials.size()<=128);
        for (int i=0;i<tutorials.size();i++) {
            var t=tutorials.getCompound(i);
            var p=vector(t);
            String text=clean(t.getString("Text"),120);
            if (cells.containsKey(p) && !text.isEmpty()) notes.add(new Note(p,text));
        }
        return new FilePlan(drawing("file:"+file,name,guide,cells),List.copyOf(notes));
    }

    static WorkshopPlan drawing(String id,String title,String guide,Map<Pos,BlockState> cells) {
        List<Task> tasks=new ArrayList<>();
        for (var entry:cells.entrySet()) {
            var s=entry.getValue();
            var p=entry.getKey();
            if (s.isAir()) continue;
            String section=(WorkshopBlocks.circuit(s) ? "元件" : "建造")+" · Y"+p.y();
            tasks.add(new Task(p,s,section,"","",null));
        }
        tasks.add(Task.note(tasks.isEmpty()?ZERO:tasks.getLast().pos(),"验收","逐层复核再启用",
                "手动补齐容器、实体与文字。核对朝向、延时和液体，空载试机后再接入生产线。"));
        return new WorkshopPlan(id,title,guide,tasks,true);
    }

    // External offsets can be arbitrary. Preserve normal local anchors, refusing absolute
    // or malformed coordinates rather than allocating an enormous sparse drawing.
    private static void put(Map<Pos,BlockState> cells,Pos min,int i,int width,int depth,BlockState s) {
        require(s!=null);
        if (s.isAir() || s.isOf(Blocks.STRUCTURE_VOID)) return;
        Pos p=min.plus(new Pos(i%width, i/(width*depth), (i/width)%depth));
        require(Math.abs((long)p.x())<=MAX_SIDE && Math.abs((long)p.y())<=MAX_SIDE && Math.abs((long)p.z())<=MAX_SIDE);
        var previous=cells.putIfAbsent(p,s);
        require((previous==null || previous==s) && cells.size()<MAX_CELLS);
    }

    private static void sponge(NbtCompound root,Map<Pos,BlockState> cells) {
        int version=root.getInt("Version");
        require(version==2 || version==3);
        int w=root.getInt("Width"), h=root.getInt("Height"), d=root.getInt("Length"), n=volume(w,h,d);
        int[] offset=root.getIntArray("Offset");
        require(offset.length==0 || offset.length==3);
        Pos min=offset.length==0 ? ZERO : new Pos(offset[0],offset[1],offset[2]);
        var blocks=version==3?root.getCompound("Blocks"):root;
        var palette=blocks.getCompound("Palette");
        require(palette.getSize()>0 && palette.getSize()<=PALETTE_LIMIT);
        BlockState[] states=new BlockState[PALETTE_LIMIT];
        for (String key:palette.getKeys()) {
            int value=palette.getInt(key);
            require(value>=0 && value<states.length && states[value]==null && palette.contains(key,99));
            states[value]=WorkshopBlocks.parse(key);
        }
        byte[] bytes=blocks.getByteArray(version==3?"Data":"BlockData");
        int ptr=0;
        for (int i=0;i<n;i++) {
            int idx=0,shift=0,b;
            do {
                require(ptr<bytes.length && shift<=7);
                b=bytes[ptr++] & 255;
                idx |= (b & 127) << shift;
                shift+=7;
            } while ((b&128)!=0);
            require(idx<states.length);
            put(cells,min,i,w,d,states[idx]);
        }
        require(ptr==bytes.length);
    }

    private static void litematic(NbtCompound root,Map<Pos,BlockState> cells) {
        int version=root.getInt("Version");
        require(version>=4 && version<=7);
        var regions=root.getCompound("Regions");
        require(regions.getSize()>0 && regions.getSize()<=REGION_LIMIT);
        int remaining=MAX_VOLUME;
        for (String key:new TreeSet<>(regions.getKeys())) {
            var r=regions.getCompound(key);
            Pos pos=vector(r.getCompound("Position")), size=vector(r.getCompound("Size"));
            int w=Math.abs(size.x()),h=Math.abs(size.y()),d=Math.abs(size.z()),n=volume(w,h,d);
            remaining-=n;
            require(remaining>=0);
            // Litematica stores a signed extent but its bit array starts at the min corner.
            Pos min=pos.plus(new Pos(Math.min(0,size.x()+1),Math.min(0,size.y()+1),Math.min(0,size.z()+1)));
            var palette=r.getList("BlockStatePalette",10);
            require(!palette.isEmpty() && palette.size()<=PALETTE_LIMIT);
            BlockState[] states=new BlockState[palette.size()];
            for (int i=0;i<states.length;i++) {
                var tag=palette.getCompound(i);
                var props=tag.getCompound("Properties");
                StringBuilder name=new StringBuilder(tag.getString("Name"));
                if (!props.isEmpty()) {
                    var join=new StringJoiner(",","[","]");
                    for (var prop:props.getKeys()) join.add(prop+"="+props.getString(prop));
                    name.append(join);
                }
                states[i]=WorkshopBlocks.parse(name.toString());
            }
            long[] data=r.getLongArray("BlockStates");
            int bits=bits(states.length), mask=(1<<bits)-1;
            require(data.length==(n*bits+63)/64);
            for (int i=0;i<n;i++) {
                int index=i*bits/64, shift=i*bits%64;
                long value=data[index]>>>shift;
                if (shift+bits>64) value|=data[index+1]<<(64-shift);
                int id=(int)(value & mask);
                require(id<states.length);
                put(cells,min,i,w,d,states[id]);
            }
        }
    }

    static NbtCompound encode(WorkshopPlan plan,String title,List<Note> notes,boolean lite) {
        Bounds b=plan.box;
        int w=b.width(),h=b.height(),d=b.depth(),n=volume(w,h,d);
        int[] data=new int[n];
        Map<BlockState,Integer> palette=new LinkedHashMap<>();
        palette.put(Blocks.AIR.getDefaultState(),0);
        for (int i:plan.last.values()) {
            Task t=plan.at(i);
            if (t.air()) continue;
            Pos p=t.pos();
            int index=(p.y()-b.min().y())*w*d+(p.z()-b.min().z())*w+p.x()-b.min().x();
            data[index]=palette.computeIfAbsent(t.state(),s -> palette.size());
        }
        require(palette.size()<=PALETTE_LIMIT && notes.size()<=128);
        int game=SharedConstants.getGameVersion().getSaveVersion().getId();
        var root=new NbtCompound();
        var meta=new NbtCompound();
        meta.putString("Name",clean(title,48));
        meta.putString("Description",clean(plan.note,150));
        var list=new NbtList();
        for (Note note:notes) {
            if (!plan.last.containsKey(note.pos)) continue;
            var item=vector(note.pos);
            item.putString("Text",clean(note.text,120));
            list.add(item);
        }
        meta.put("MCGuideNotes",list);
        root.put("Metadata",meta);
        if (lite) {
            var size=vector(new Pos(w,h,d));
            root.putInt("Version",6);
            root.putInt("SubVersion",1);
            root.putInt("MinecraftDataVersion",game);
            meta.putInt("RegionCount",1);
            meta.putInt("TotalVolume",n);
            meta.putInt("TotalBlocks",plan.solids);
            meta.put("EnclosingSize",size);
            meta.putString("Author","MC Guide");
            meta.putLong("TimeCreated",System.currentTimeMillis());
            meta.putLong("TimeModified",meta.getLong("TimeCreated"));
            var region=new NbtCompound();
            var states=new NbtList();
            palette.keySet().forEach(s -> states.add(NbtHelper.fromBlockState(s)));
            int bits=bits(states.size());
            long[] packed=new long[(n*bits+63)/64];
            for (int i=0;i<n;i++) {
                int idx=i*bits/64,shift=i*bits%64;
                packed[idx]|=(long)data[i]<<shift;
                if (shift+bits>64) packed[idx+1]|=(long)data[i]>>>(64-shift);
            }
            region.put("BlockStatePalette",states);
            region.putLongArray("BlockStates",packed);
            region.put("Position",vector(b.min()));
            region.put("Size",size);
            for (String key:List.of("Entities","TileEntities","PendingBlockTicks","PendingFluidTicks"))
                region.put(key,new NbtList());
            var regions=new NbtCompound();
            regions.put("Build",region);
            root.put("Regions",regions);
            return root;
        }
        root.putInt("Version",3);
        root.putInt("DataVersion",game);
        root.putShort("Width",(short)w); root.putShort("Height",(short)h); root.putShort("Length",(short)d);
        root.putIntArray("Offset",new int[]{b.min().x(),b.min().y(),b.min().z()});
        var states=new NbtCompound();
        palette.forEach((s,i) -> states.putInt(WorkshopBlocks.encode(s),i));
        ByteArrayOutputStream bytes=new ByteArrayOutputStream(n);
        for (int i:data) {
            if (i>127) bytes.write(128 | (i & 127));
            bytes.write(i>127 ? i>>>7 : i);
        }
        var blocks=new NbtCompound();
        blocks.put("Palette",states);
        blocks.putByteArray("Data",bytes.toByteArray());
        blocks.put("BlockEntities",new NbtList());
        root.put("Blocks",blocks);
        var wrapper=new NbtCompound();
        wrapper.put("Schematic",root);
        return wrapper;
    }
}
