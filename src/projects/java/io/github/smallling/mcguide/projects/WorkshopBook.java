package io.github.smallling.mcguide.projects;

import com.google.gson.Gson;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.WorkshopPlan.Style;

/** Workshop-only progress. No server IDs, inventory snapshots, entities or diagnostic results. */
final class WorkshopBook {
    record Config(String id,boolean xp,int slot,Style style,Architecture.Shape shape,int gap,boolean reserve) {
        static Config of(String id) { return new Config(id,false,0,Style.DEFAULT,Architecture.Shape.DEFAULT,0,true); }
        boolean valid() {
            return id!=null && !id.isBlank() && id.length()<180 && slot>=0 && slot<SiteBook.SITES &&
                    style!=null && style.valid() && shape!=null && shape.valid() && gap>=0 && gap<=8;
        }
        Config pose(Style next) { return new Config(id,xp,slot,next,shape,gap,reserve); }
        Config roof(Architecture.Shape next) { return new Config(id,xp,slot,style,next,gap,reserve); }
        Config campus(int value,boolean area) { return new Config(id,xp,slot,style,shape,value,area); }
        Config version(boolean experience,int site) { return new Config(id,experience,site,style,shape,gap,reserve); }
    }

    record Bookmark(Config config,Pos origin,int index,int size,long signature,String name,
                    List<Pos> scaffolds,List<PlanFiles.Note> notes,boolean accepted) {
        boolean valid() {
            if(config==null || !config.valid() || origin==null || !origin.valid() || size<1 ||
                    size>WorkshopPlan.MAX_CELLS || index<0 || index>=size || accepted && index!=size-1 || name==null || name.length()>128
                    || scaffolds==null || scaffolds.size()>96 || notes==null || notes.size()>128) return false;
            for(Pos p:scaffolds) if(p==null || !p.valid() || p.distance(origin.x(),origin.y(),origin.z(),.5)>500) return false;
            for(var note:notes) if(note==null || note.pos()==null || !note.pos().valid()
                    || note.text()==null || note.text().length()>256) return false;
            return true;
        }
    }
    private record Data(int format,List<Bookmark> recent,Set<String> repaired,Set<String> practiced) {}
    private static final int MAX=16, LIMIT=2*1024*1024;
    private static final Gson JSON=new Gson();
    private final Path path;
    final List<Bookmark> recent=new ArrayList<>();
    final Set<String> repaired=new HashSet<>(), practiced=new HashSet<>();
    private boolean blocked;

    WorkshopBook(Path site) {
        path=site==null?null:site.resolveSibling("workshop").resolve(site.getFileName());
        if(path==null || !Files.exists(path)) return;
        try {
            if(Files.size(path)>LIMIT || !Files.isRegularFile(path,LinkOption.NOFOLLOW_LINKS)) throw new IOException();
            var data=JSON.fromJson(Files.readString(path),Data.class);
            if(data.format!=1 || data.recent.size()>MAX || data.recent.stream().anyMatch(b -> !b.valid())) throw new IOException();
            for (var ids:List.of(data.repaired,data.practiced)) for(String id:ids) Lessons.valueOf(id);
            recent.addAll(data.recent); repaired.addAll(data.repaired); practiced.addAll(data.practiced);
        } catch (IOException | RuntimeException error) { blocked=true; }
    }
    String status() { return blocked?"记录异常 · 本次临时":path==null?"仅本次连接":"本地自动保存"; }
    void mark(Bookmark entry) {
        if(!entry.valid()) return;
        recent.removeIf(m -> m.config.id.equals(entry.config.id) && m.origin.equals(entry.origin)
                && entry.config.slot==m.config.slot);
        recent.addFirst(entry);
        if(recent.size()>MAX) recent.removeLast();
        save();
    }
    void save() {
        if(path==null || blocked) return;
        try {
            Files.createDirectories(path.getParent());
            String payload=JSON.toJson(new Data(1,recent,repaired,practiced))+"\n";
            if(payload.getBytes(java.nio.charset.StandardCharsets.UTF_8).length>LIMIT) throw new IOException();
            Path tmp=Files.createTempFile(path.getParent(),"workshop-",".tmp");
            try {
                Files.writeString(tmp,payload);
                try { Files.move(tmp,path,StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING); }
                catch(AtomicMoveNotSupportedException ex) { Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING); }
            } finally { Files.deleteIfExists(tmp); }
        } catch(IOException | RuntimeException e) { blocked=true; }
    }
}
