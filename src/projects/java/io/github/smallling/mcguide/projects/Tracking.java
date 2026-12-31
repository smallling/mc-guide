package io.github.smallling.mcguide.projects;

import io.github.smallling.mcguide.guide.GuideOverlay;
import io.github.smallling.mcguide.guide.Observation;
import io.github.smallling.mcguide.guide.Step;
import net.minecraft.client.MinecraftClient;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.Survey.Status;

/** Created only by the player. References one specific site, never the catalog selection. */
final class Tracking implements GuideOverlay {
    private final ProjectsClient owner;
    final Project project;
    final int number;
    final Progress site;
    private final SleepLog sleep = new SleepLog();
    String slept = "";
    Project.Fault fault;
    boolean gathering;
    Survey survey;
    Survey.Bill bill;
    int marker = -1;
    String reading = "", restriction = "", distance = "";
    Double near, far, exit;
    Step hint;
    BuildRun build;

    Tracking(ProjectsClient owner, Project project, int number, Progress site, Project.Fault fault) {
        this.owner = owner;
        this.project = project;
        this.number = number;
        this.site = site;
        this.fault = fault;
    }

    @Override public void openDetails() { owner.open(this); }
    @Override public void detached() {
        marker = -1;
        if (build != null) build.save();
        if (owner.tracking == this) owner.tracking = null;
    }

    @Override public Step update(Observation obs) {
        marker = -1;
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null || build == null && site.complete(project) && fault == null) return null;
        restriction = Checks.difficulty(project, obs.peaceful(), obs.overworld());
        if (restriction.isEmpty() && (project.transport() || project.village() || project.home())) {
            restriction = Checks.site(project, obs.overworld(), mc.world.getRegistryKey().equals(net.minecraft.world.World.NETHER),
                    mc.world.getDimension().ultrawarm());
        }
        if (build != null) {
            hint = build.update(mc, project, restriction);
            if (build.reading.outlined()) marker = build.mark().index();
            return hint;
        }
        reading = "";
        if (project.smelter()) {
            if (site.origin == null) survey = Survey.uniform(owner.plan(), Status.EMPTY);
            else if (!gathering || survey == null) survey = SiteReader.scan(mc, owner.plan(), site);
            bill = survey.bill(SiteReader.stock(mc, obs));
        }
        if (!gathering) {
            reading = project.home() ? HomeReader.focus(mc, project)
                    : project.transport() || project.village() ? RouteReader.focus(mc, project) : SiteReader.focus(mc);
            if (project.spawn()) measure(mc);
            if (project.iron()) {
                int count = sleep.sample(site.origin, mc.world.getTime(), SiteReader.sleepingAdult(mc, site.origin));
                slept = site.origin == null ? "先标记村民区，或自行确认睡眠"
                        : SleepLog.status(count, project.id().equals("panic") ? 3 : 5);
            }
        }
        hint = suggest();
        return hint;
    }

    private void measure(MinecraftClient mc) {
        near = distance(mc, site.origin, project.spawner() ? .5 : 1);
        far = distance(mc, site.far, 1);
        exit = distance(mc, site.exit, 1);
        // The player list indicates a shared world, never the other players' positions or game modes.
        boolean shared = mc.getNetworkHandler() != null && mc.getNetworkHandler().getPlayerList().size() > 1;
        distance = near == null ? "" : Checks.distance(project.spawner(), near, far, exit, shared);
        if (!project.spawner()) {
            String light = SiteReader.localLight(mc, site.origin);
            if (!light.isEmpty()) reading = light;
        }
    }

    private static Double distance(MinecraftClient mc, Pos point, double height) {
        return point == null ? null : point.distance(mc.player.getX(), mc.player.getY(), mc.player.getZ(), height);
    }

    static Project.Stage stage(Project p, Progress site) {
        if (p.id().equals("natural") && site.xp && site.phase == p.stages().size() - 1)
            return new Project.Stage("留出安全补刀口并试收经验", "安全隔开玩家和怪物，防幼年怪钻出。先用较短落差试验，再逐次调整，别让目标提前摔死。",
                    "玩家可以安全补刀，亲眼见到经验球和新增掉落。");
        return p.stages().get(site.phase);
    }

    private Step suggest() {
        var stage = stage(project, site);
        String count = (site.phase + 1) + "/" + project.stages().size();
        if (!restriction.isEmpty()) return step("rules", restriction, "环境限制", project.summary(), stage.how(), stage.test());
        if (fault != null) return step("check", fault.action(), "排错", fault.symptom(), fault.check(), "排除故障后回到原步骤。");
        if ((project.transport() || project.village() || project.home()) && !reading.isEmpty())
            return step("site", reading, count, stage.action(), stage.how(), stage.test());
        if (project.iron() && site.phase == 1 && site.origin != null)
            return step("sleep", slept, "近期观察", stage.action(), stage.how(), stage.test());
        if (project.smelter()) {
            if (gathering) return step("stock", bill.next(), "备料", project.supplies(),
                    "按上次可见部件估算。未确认的格子不计入已知缺口。", "回工地后再检查。");
            if (site.phase == 0) return build(stage);
        }
        if (project.spawn() && near != null && (site.phase == 0 || site.phase == project.stages().size() - 1))
            return step("range", distance, Checks.format(near), project.summary(), stage.how(), stage.test());
        if (project.id().equals("wheat") && reading.startsWith("投掷器"))
            return step("device", "换成发射器操作水桶", count, reading, stage.how(), stage.test());
        if (project.id().equals("repeater") && reading.startsWith("红石粉"))
            return step("signal", reading, count, stage.action(), stage.how(), stage.test());
        if (project.id().equals("clock") && reading.startsWith("漏斗"))
            return step("lock", reading, count, stage.action(), stage.how(), stage.test());
        return step("stage", stage.action(), count, project.summary(), stage.how(), stage.test());
    }

    private Step build(Project.Stage stage) {
        if (site.origin == null) return step("anchor", "对准成品箱或地面，设置原点", "图纸",
                project.summary(), stage.how(), stage.test());
        String count = survey.fit() + "/7";
        var mc = MinecraftClient.getInstance();
        if (distance(mc, site.origin, .5) > 11)
            return step("away", "离开工地，可切到备料模式", "已暂停定位", project.summary(), stage.how(), stage.test());
        int index = survey.next();
        if (index < 0) return step("aligned", "部件已对齐，确认后试烧", count,
                "可见的七个部件与图纸相符。", "先检查开箱空间和处理通路。", "需另外验证入料、烧炼与收集。");
        var part = survey.plan().steps().get(index);
        Status state = survey.cells().get(index);
        if (state != Status.UNKNOWN) marker = index;
        String text = switch (state) {
            case FACING -> "调整" + part.name() + "，朝" + part.face(site.turns).text;
            case LOCKED -> "检查" + part.name() + "旁的红石锁定";
            case BLOCKED -> "检查" + part.name() + "位置的占用";
            case UNKNOWN -> "换个角度核对" + part.name();
            default -> "放置" + part.name() + "，朝" + part.face(site.turns).text;
        };
        var offset = part.offset(site.turns);
        String location = mc.hasReducedDebugInfo() ? "相对原点 " + offset.display()
                : "图纸位置 " + site.origin.plus(offset).display();
        return step("piece." + part.key(), text, count, part.label(),
                location + "。只检查视线可达处。", stage.test());
    }

    private Step step(String id, String action, String count, String why, String how, String next) {
        return Step.of("work." + project.id() + "." + id, project.name(), action, count, why, how, next);
    }
}
