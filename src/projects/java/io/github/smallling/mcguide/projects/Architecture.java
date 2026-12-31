package io.github.smallling.mcguide.projects;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import static io.github.smallling.mcguide.projects.Draft.*;
import static io.github.smallling.mcguide.projects.WorkshopBlocks.Palette;
import static io.github.smallling.mcguide.projects.WorkshopPlan.*;

enum Architecture {
    KEEP("中世纪","雪岭双塔堡","石砖围垛和双翼楼。中央留直通门道，塔顶可巡夜。", Palette.NORTH),
    INN("中世纪","十字路酒馆","下层吧台与炉灶，上层客房。沿后墙梯上楼。", Palette.NORTH),
    SMITH("中世纪","炭火铁匠铺","前棚修补、后屋熔炼。冷却槽与烟囱分开，室内不铺明火。", Palette.DESERT),
    WALL("中世纪","烽火城墙","沿横向连续拼接。外侧垛口，内侧梯和灯引导巡逻。", Palette.NORTH),
    SHRINE("和风","朱门山社","高台参道穿过鸟居，两侧灯柱照向门廊。", Palette.NIGHT),
    ZEN("和风","枯山水庭","砾石水纹、石组与借景窗。绕过踏石可到茶座。", Palette.NORTH),
    SPRING("和风","竹篱温泉","半露天双池，靠后更衣、岸边储物。先封池壁再放水。", Palette.TIDE),
    GOJU("和风","五重塔","五道渐收深檐，内梯贯穿。顶层望远，底层存物。", Palette.NIGHT),
    COURT("中式","雨巷四合院","正房、两厢和倒座围合。客房、炉房与储物分区，门朝院内。", Palette.NORTH),
    CANAL("中式","月洞水园","小桥连水榭与月门。菱花铺地，花木遮住两侧边界。", Palette.SPRING),
    GAZEBO("中式","听雨六角亭","六根朱柱托攒尖屋顶，环坐围桌，南北两端可穿行。", Palette.NIGHT),
    PAGODA("中式","望江宝塔","七级八角轮廓，层层灯窗，登顶俯瞰河谷。", Palette.DESERT),
    VILLA("现代","悬挑白宅","整面落地窗看花园。二层悬挑形成门廊，屋顶有露台。", Palette.SPRING),
    FLATS("现代","城市公寓","四套独立起居空间，共用后梯，错位色带和花槽标记楼层。", Palette.TIDE),
    POOL("现代","日光泳池","深浅双区、照明池底、遮阳棚与淋浴墙。逐层灌水。", Palette.TIDE),
    MALL("现代","玻璃拱廊商场","四间开放店铺围住中央通道，屋脊天窗兼夜间照明。", Palette.SPRING),
    FACTORY("蒸汽","锯齿顶工厂","连续北向采光窗，双烟囱。左侧熔炉线，右侧备料架。", Palette.DESERT),
    CLOCK("蒸汽","黄铜钟楼","钟盘是静态地标，底层放可敲响的钟，内梯通往观景层。", Palette.NORTH),
    SHOP("蒸汽","齿轮机械车间","铜管与齿轮形山墙。工作台、切石机与修理位围合装配区。", Palette.DESERT),
    MAGE("奇幻","紫晶法师塔","偏心塔帽、悬挂水晶和环窗。附魔与酿造分层。", Palette.NIGHT),
    TREE("奇幻","萤火树屋","枝桠托住木屋，环形护栏和树干梯相通，树冠用持久树叶。", Palette.SPRING),
    SKY("奇幻","云上浮岛","从下方石尖向上架设。先搭安全平台和返程梯，保留水梯落点。", Palette.TIDE),
    MINE("地下","拱券矿道","纵向拼接，矿车轨道居中，旁设检修步道。靠近岩壁先排险。", Palette.NORTH),
    VAULT("地下","岩芯地下基地","受保护天井通向工作层和储藏层，先挖净空再封顶。", Palette.NIGHT),
    DUNGEON("地下","地牢遗迹","铁栏和拱券分出两格密室。光源嵌顶，作战前检查暗角。", Palette.NIGHT),
    GROTTO("地下","洞穴居所","不规则岩壳包住开放木屋，侧边小田、萤石和叶簇补光。", Palette.NORTH),
    DOME("海洋","潮汐海底站","双层气闸和玻璃观察舱。围壳后从顶部用沙或海绵排水，带水肺。", Palette.TIDE),
    PORT("海洋","渔港码头","地板贴水面，桩脚向下。两侧泊船，中部仓棚存鱼和煤。", Palette.NORTH),
    SLOOP("海洋","远航帆船","水线在龙骨上两格，蓝白弧帆、船尾客舱与船头灯。静态建筑。", Palette.TIDE),
    ROOF("构件","屋顶生成器","以檐口中心为原点，宽深含挑檐，调好尺寸再升到墙顶。", Palette.NORTH),
    LIVING("构件","卧室与书桌","靠后墙放床头和灯，前侧留两格通路。", Palette.SPRING),
    KITCHEN("构件","炉台与餐区","将备料、烹饪、上菜按一条短线排开。", Palette.NORTH),
    STORAGE("构件","分类储藏架","用正面开口的木桶做高架，中央通道留出整理空间。", Palette.DESERT),
    FLOWER("构件","四季花境","低花在前、高树在后。花木间留出生长和修剪空间。", Palette.SPRING),
    POND("构件","睡莲小池","石岸高出水面半格。先封底再放源水，最后铺睡莲。", Palette.TIDE),
    PATH("构件","灯影小径","石板中线与碎石边带，灯柱隔段错开，沿纵向拼接。", Palette.NORTH);

    final String group, title, description;
    final Palette recommended;
    Architecture(String group,String title,String description,Palette recommended) {
        this.group=group; this.title=title; this.description=description; this.recommended=recommended;
    }
    String id() { return "art:"+name().toLowerCase(Locale.ROOT); }
    static final List<String> GROUPS=Arrays.stream(values()).map(a -> a.group).distinct().toList();
    static List<Architecture> in(String group) { return Arrays.stream(values()).filter(a -> group.equals(a.group)).toList(); }
    enum Roof { GABLE("双坡"), HIP("四坡"), CURVE("飞檐"), DECK("日光露台");
        final String title;
        Roof(String name) { title=name; }
    }
    record Shape(Roof roof,int rx,int rz) {
        static final Shape DEFAULT=new Shape(Roof.GABLE,5,4);
        boolean valid() { return roof!=null && rx>=2 && rx<=16 && rz>=2 && rz<=16; }
        String size() { return (rx*2+1)+" × "+(rz*2+1); }
    }

    WorkshopPlan design(Shape shape) {
        Draft b=new Draft();
        switch (group) {
            case "中世纪" -> Landmarks.medieval(b, this);
            case "和风","中式" -> Courtyards.build(b, this);
            case "现代","蒸汽" -> Landmarks.city(b,this);
            case "奇幻","地下","海洋" -> Frontiers.build(b,this);
            default -> kit(b,shape);
        }
        if (b.notes.isEmpty()) b.check(0,1,0,"验收入户和照明",description);
        return b.finish(id(),title,description,true);
    }

    private void kit(Draft b,Shape shape) {
        switch (this) {
            case ROOF -> {
                int x=shape.rx,z=shape.rz;
                switch (shape.roof) {
                    case GABLE -> b.gable(0,0,0,x,z,"spruce","deepslate_tile",PAPER);
                    case HIP -> b.hip(0,0,0,x,z,false,"deepslate_tile");
                    case CURVE -> b.hip(0,0,0,x,z,true,"deepslate_tile");
                    case DECK -> {
                        b.floor(-x,-z,x,z,0,IVORY);
                        b.ring(-x,-z,x,z,1,"light_blue_stained_glass_pane");
                        for (int sign:new int[]{-1,1}) b.put(sign*x,1,z,LIGHT);
                        b.cut(0,0,1-z);
                    }
                }
                b.check(0,0,z,"核对挑檐","若墙宽比屋顶少两格，则两侧各挑出一格。检查门和邻屋。");
            }
            case LIVING -> {
                b.floor(-3,-2,3,2,0,OAK); b.bed(-2,1,-1,"green");
                b.barrel(-1,1,-1); b.lamp(-1,2,-1);
                b.fill(0,1,-2,3,3,-2,"bookshelf");
                b.fill(1,1,-1,3,1,-1,"spruce_slab[type=top]");
                b.stairs(2,1,0,"spruce","south");
                b.lamp(3,2,-1);
                b.floor(-2,1,0,1,1,"green_carpet");
            }
            case KITCHEN -> {
                b.floor(-3,-2,3,2,0,MASON);
                String[] line={"barrel","water_cauldron[level=3]","crafting_table","smoker[facing=south]",
                        "furnace[facing=south]","barrel","barrel"};
                for (int i=0;i<line.length;i++) b.put(i-3,1,-2,line[i]);
                b.floor(-3,-2,3,-2,3,"spruce_slab");
                b.put(0,3,-2,BOARD);
                for(int side:new int[]{-1,1}) {
                    b.put(3*side,2,-2,POST);
                    b.put(3*side,3,-2,BOARD);
                }
                b.hang(0,2,-2);
                b.fill(-1,1,1,1,1,1,"dark_oak_slab[type=top]");
                b.stairs(-2,1,1,"spruce","west"); b.stairs(2,1,1,"spruce","east");
            }
            case STORAGE -> {
                b.floor(-3,-2,3,2,0,BOARD);
                for (int i:new int[]{-1,1}) for (int z=-2;z<=2;z++) {
                    if (z%2==0) b.post(3*i,z,1,3,POST);
                    for (int j=1;j<=3;j++) b.put(2*i,j,z,"barrel[facing="+(i<0?"east":"west")+"]");
                }
                b.put(0,0,0,LIGHT);
                b.check(0,1,0,"摆放物品展示框","每列标注一类材料，把常用工具放在入口高度。");
            }
            case FLOWER -> {
                b.floor(-4,-2,4,2,0,"grass_block");
                b.tree(-2,1,-1,true); b.tree(2,1,-1,false);
                for (int i=-4;i<=4;i++) {
                    b.put(i,1,0,LEAF);
                    b.planting(i,0,1,i%2==0?"allium":"azure_bluet");
                    b.put(i,1,2,STONE);
                }
            }
            case POND -> {
                b.disk(0,0,0,4,"clay");
                b.disk(0,1,0,4,"water");
                b.round(0,1,0,4,MASON);
                b.round(0,2,0,4,STONE);
                b.put(1,2,1,"lily_pad"); b.put(-2,2,-1,"lily_pad"); b.put(-1,0,0,LIGHT);
            }
            case PATH -> {
                b.floor(-2,0,2,7,0,"cobblestone");
                b.floor(-2,0,2,7,1,"gravel");
                b.floor(-1,0,1,7,1,MASON);
                for(int z=0;z<8;z+=2) b.put(0,1,z,"andesite");
                b.pole(-2,2,1); b.pole(2,2,5);
            }
            default -> throw new IllegalArgumentException();
        }
    }
}
