package io.github.smallling.mcguide.projects;

import java.util.Map;

import static io.github.smallling.mcguide.projects.Blueprint.Face;
import static io.github.smallling.mcguide.projects.Blueprint.Face.*;
import static io.github.smallling.mcguide.projects.Tile.*;

/**
 * Walkable builds, including the furnishings. Doorstep is (0,0,0), front is south.
 * Build open interiors before the envelope. Temporary supports are local placement
 * aids, not a hidden second copy of the plan or material bill.
 */
final class HomePlans {
    static final Map<String,String> EXTRAS = Map.of(
            "cottage", "先备床、工具和火把，营火留到屋顶收尾。云杉木是六面树皮方块。另备脚手架。",
            "glasshouse", "另备锄头、一桶水、脚手架。用精准采集工具返工玻璃。单格水井不要取水。",
            "windmill", "另备脚手架、临时照明和分类标记。木桶可能被村民认作工位。帆叶只作装饰。",
            "boathouse", "另备船、临时支架和水下施工工具。先找平静水面。羊毛棚要远离火和熔岩。",
            "library", "另备青金石、可附魔物品、脚手架和经验等级。先读第三栏，再决定是否附魔。",
            "lighthouse", "另备脚手架、临时照明和防坠措施。常亮塔灯用于认路，不提供信标效果。");

    private static final int[] SIGNS = {-1, 1};
    private final BuildPlan.Builder b;
    private HomePlans(BuildPlan.Builder b) { this.b = b; }

    static void build(BuildPlan.Builder builder, String id) {
        var h = new HomePlans(builder);
        switch (id) {
            case "cottage" -> h.cottage();
            case "glasshouse" -> h.glasshouse();
            case "windmill" -> h.windmill();
            case "boathouse" -> h.boathouse();
            case "library" -> h.library();
            case "lighthouse" -> h.lighthouse();
            default -> throw new IllegalArgumentException("Unknown building " + id);
        }
    }

    private void start(String title, String tip) { b.begin(title, tip); }
    private void put(int x, int y, int z, Tile t) {
        switch (t) {
            case POST, HAY -> b.put(x,y,z,t,null,"点下方顶面，从下往上堆，端面朝上。");
            case BARREL -> b.put(x,y,z,t,null,"桶口朝向走道。连放时潜行点下方木桶。");
            case LAMP -> b.put(x,y,z,t,null,"点下方支撑的顶面立放。遇到容器要潜行。");
            case PENDANT -> b.put(x,y,z,t,null,"从下往上点正上方的底面，灯笼应悬挂。");
            case POPPY, YELLOW -> b.put(x,y,z,t,null,"点土的顶面种花。附近留草方块让草蔓延，也可直接用草方块作花池。");
            case FENCE -> b.put(x,y,z,t,null,"从底座向上接，栅栏自动连接相邻的实心块。");
            case PANE -> b.put(x,y,z,t,null,"点下方顶面接玻璃板，邻格装完后窗棂自动连接。");
            default -> b.put(x,y,z,t);
        }
    }
    private void post(int x, int z, int lo, int hi, Tile t) {
        for (int y=lo; y<=hi; y++) put(x,y,z,t);
    }
    private void row(int x0, int x1, int y, int z, Tile t) {
        for (int x=x0; x<=x1; x++) put(x,y,z,t);
    }
    private void door() {
        b.put(0,1,0,WOOD_DOOR,SOUTH,"先留两格高。从屋内面向@南点门槛顶面，放好后关门。");
        b.put(0,2,0,WOOD_TOP,SOUTH,"上半扇会自动生成，不要再消耗一扇门。");
    }
    private void stoop(int z) {
        b.put(0,0,z,STOOP,NORTH);
    }
    private void landing(int z) {
        stoop(z);
        for (int s:SIGNS) {
            put(s,0,z,DIRT);
            put(s,1,z,s<0?POPPY:YELLOW);
        }
    }

    // Octagons cut equal stair-steps from the four corners of a square.
    private static boolean inside(int x, int z, int r, int cut) {
        return Math.max(Math.abs(x),Math.abs(z))<=r && Math.abs(x)+Math.abs(z)<=2*r-cut;
    }
    private static boolean edge(int x, int z, int r, int cut) {
        return inside(x,z,r,cut) && (Math.max(Math.abs(x),Math.abs(z))==r || Math.abs(x)+Math.abs(z)==2*r-cut);
    }
    private void base(int r, int depth, int cut, Tile trim, Tile field) {
        put(0,0,0,trim);
        for (int z=0; z>=-depth; z--) {
            for (int i=-r; i<=r; i++) {
                int x=(z&1)==0?i:-i;
                if (z==0 && x==0 || Math.abs(x)+Math.abs(2*z+depth)/2 > r+depth/2-cut) continue;
                boolean outside=Math.abs(x)==r || z==0 || z==-depth ||
                        Math.abs(x)+Math.abs(2*z+depth)/2 == r+depth/2-cut;
                put(x,0,z,outside?trim:field);
            }
        }
    }

    private void cottage() {
        b.origin("瞄准地基顶面，上一格放门槛。门朝@南，前留 3 格。");
        start("门槛与木地板","先找平地。台基是 7×6 格，@南面留出门廊，@东面留出烟囱。");
        base(3,5,0,COBBLE,OAK);
        row(-1,1,0,1,FIR);
        landing(2);
        b.check(0,1,0,"试走入户路线","从@南面的石阶走进来。门洞和床边各留两格高，别在通道中间立柱。");

        start("床、工具与储物","从屋内操作，床边和箱子上面要留空。先安置必需品，再封墙。");
        b.put(-2,1,-2,BED,NORTH);
        b.put(-2,1,-3,HEAD,NORTH);
        b.put(-2,1,-4,CHEST,SOUTH);
        put(-1,1,-4,TABLE);
        b.put(2,1,-3,FURNACE,WEST);
        put(2,1,-4,BARREL);
        put(2,2,-4,LAMP);
        door();
        b.check(-1,1,-2,"确认床边与箱盖","站到床侧，试开箱子、熔炉和工作台。床仅在主世界试睡。");

        start("原木与窗洞","深色柱子围住浅木板。把相邻玻璃板接成窗，别堵住床侧。");
        for (int y=1; y<=3; y++) {
            for (int s:SIGNS) for (int z=-5; z<=0; z++) {
                boolean column=z==-5 || z==0 || z==-3;
                put(3*s,y,z,column?POST:y==2?PANE:OAK);
            }
            for (int x=-2; x<=2; x++) {
                put(x,y,-5,x==0?POST:y==2?PANE:OAK);
                if (x!=0 || y==3) put(x,y,0,y==3?FIR:Math.abs(x)==1?POST:y==2?PANE:OAK);
            }
        }
        start("门廊与花窗","檐口伸出一格给门口遮雨，花丛压低，不遮挡窗户。");
        for (int s:SIGNS) {
            post(s,1,1,2,FENCE);
            put(2*s,0,1,DIRT);
            put(2*s,1,1,s<0?YELLOW:POPPY);
            put(3*s,0,1,LEAVES);
            put(3*s,1,1,LEAVES);
            put(3*s,0,2,LEAVES);
        }
        row(-2,2,3,1,FIR);
        for (int x=-2; x<=2; x++) b.put(x,3,2,ROOF,NORTH);
        for (int s:SIGNS) put(s*2,2,1,PENDANT);

        start("横梁与山墙","沿两侧架梁，中间保留挑高。@南@北两端逐层内收，山尖各留一道窗。");
        b.rim(-3,3,4,-5,0,BEAM);
        row(-2,2,4,-2,FIR);
        put(0,3,-2,PENDANT);
        for (int z:new int[]{0,-5}) for (int y=5; y<=7; y++) {
            int r=7-y;
            for (int x=-r;x<=r;x++) put(x,y,z,x==0 && y==5?PANE:x==0 && y==6?GLASS:Math.abs(x)==r?FIR:OAK);
        }

        start("双坡屋顶","两坡高边相对。从低檐向上铺，用脚手架换层。山尖上的半砖收口。");
        for (int y=0; y<=5; y++) put(4,y,-3,y<3?COBBLE:BRICK);
        for (int x=4; x>=1; x--) for (int s:SIGNS) {
            for (int z=-6; z<=1; z++) {
                if (x*s==4 && z==-3) continue;
                b.put(x*s,8-x,z,ROOF,s<0?EAST:WEST);
            }
        }
        for (int z=-6; z<=1; z++) put(0,8,z,RIDGE);

        start("烟囱与入住","最后在室外屋顶点火，脚下搭安全平台，别站到火上。");
        put(4,6,-3,HEARTH);
        put(4,7,-3,FLUE);
        b.check(0,1,1,"关门检查照明","看烟从砖墙上方冒出。确认屋里没有暗角，箱盖能开，床旁有落脚点。");
    }

    private static boolean crop(int x, int z) {
        return Math.abs(x)>=2 && Math.abs(x)<=3 && z>=-7 && z<=-2;
    }

    private void glasshouse() {
        b.origin("瞄准地基顶面，上一格放门槛。门朝@南，井底封实。");
        start("围边、田床和井口","先铺 9×9 格地基。水井和四周都要封底。两侧各铺 2×6 泥土。");
        put(0,0,0,MASONRY);
        for (int z=0; z>=-8; z--) for (int i=-4; i<=4; i++) {
            int x=(z&1)==0?i:-i;
            if (x==0 && (z==0 || z==-4)) continue;
            boolean rim=Math.abs(x)==4 || z==0 || z==-8;
            put(x,0,z,rim?MASONRY:crop(x,z)?DIRT:x==0?FIR:OAK);
        }
        landing(1);
        b.put(0,0,-4,WATER,null,"点中央井底放一桶水，水面与地板齐平。井的两边各留一条路。");
        b.check(0,1,-4,"看井口和走道","等水稳定再施工。井左右都能绕过，不会踩到两畦耕地。");

        start("侧墙与门厅","每隔四格立一根云杉柱。用整块玻璃做温室，接缝处加深色木条。");
        door();
        for (int y=1; y<=3; y++) {
            for (int s:SIGNS) for (int z=-8; z<=0; z++)
                put(4*s,y,z,z%4==0?POST:y==1?FIR:GLASS);
            for (int x=-3; x<=3; x++) {
                put(x,y,-8,x==0?POST:y==1?FIR:GLASS);
                if (x!=0 || y==3) put(x,y,0,Math.abs(x)==1?POST:x==0 || y==1?FIR:GLASS);
            }
        }
        for (int s:SIGNS) {
            put(3*s,0,1,LEAVES);
            put(4*s,0,1,LEAVES);
            put(4*s,1,1,LEAVES);
        }

        start("拱肋与采光顶","三道木拱对准下方立柱，拱间用玻璃补齐。从两侧逐步向中心收口。");
        for (int y=4; y<=6; y++) {
            int r=8-y;
            for (int z=-8; z<=0; z++) {
                for (int x=-r; x<=r; x++) {
                    if (y!=6 && z!=-8 && z!=0 && Math.abs(x)<r-1) continue;
                    boolean frame=z%4==0 && (y==6 || Math.abs(x)>=r-1) || y==4 && Math.abs(x)==4;
                    put(x,y,z,frame?FIR:GLASS);
                }
            }
        }
        for (int s:SIGNS) for (int z:new int[]{-2,-6}) put(s*2,4,z,PENDANT);
        for (int s:SIGNS) put(s*2,1,-1,s<0?COMPOSTER:BARREL);
        put(-3,1,-1,TABLE);
        put(3,1,-1,BARREL);
        start("从里向外播种","先等四盏灯照亮田床。站在木板路上逐格耕地、播种，别从高处落到田里。");
        for (int s:SIGNS) for (int z=-7; z<=-2; z++) {
            for (int i=3; i>=2; i--) {
                b.put(i*s,0,z,FARMLAND,null,"确认上方没有遮挡，拿锄头点泥土顶面。");
                b.put(i*s,1,z,WHEAT,null,"手持小麦种子点耕地，等方块同步。");
            }
        }
        b.check(0,1,-1,"巡查两畦小麦","两边各 12 株。等耕地变深，夜里看作物位置的亮度，收获后手动补种。");
    }

    private void windmill() {
        b.origin("瞄准地基顶面，上一格是仓门地板。@南面留 3 格给帆。");
        start("石脚与通道","在开阔地铺八角形仓底。四角各让出一格，门口留出装卸通道。");
        base(4,8,1,MASONRY,OAK);
        stoop(1);
        for (int s:SIGNS) {
            put(s,0,1,MASONRY);
            put(2*s,0,1,DIRT);
            put(2*s,1,1,s<0?YELLOW:POPPY);
        }
        start("对开储物架","两侧各四列两层。近门放常用物，后排放作物和建材。站在中间横向取放。");
        for (int s:SIGNS) for (int y=1; y<=2; y++) for (int z=-5; z<=-2; z++)
            b.put(3*s,y,z,BARREL,null,"站在走道内，平视向桶架放。放上层时潜行，避免打开下层。");
        put(-2,1,-7,TABLE);
        put(-1,1,-7,STONECUTTER);
        put(1,1,-7,SMITHING);
        b.put(2,1,-7,FURNACE,SOUTH);
        door();
        b.check(0,1,-4,"试存试取","上下两层各存取一次。16 个木桶共 432 个格子，注意避开村民的求职范围。");

        start("红陶墙和木骨架","切角用木柱。仓门上方用长梁稳住立面。侧墙高窗留在储物架上方。");
        for (int y=1; y<=3; y++) for (int z=-4; z<=4; z++) for (int x=-4; x<=4; x++) {
            if (!edge(x,z,4,1) || x==0 && z==4 && y<=2) continue;
            int u=Math.abs(x), v=Math.abs(z);
            boolean post=u+v==7 || v==4 && u==1 || u==4 && z==0;
            boolean window=v==4 && u==2 && y==2 || u==4 && y==3 && v>0;
            put(x,y,z-4,post?POST:window?PANE:y==3?FIR:OXIDE);
        }
        for (int s:SIGNS) {
            post(s,1,1,2,FENCE);
            put(3*s,0,1,HAY);
            put(3*s,1,1,HAY);
            put(4*s,0,1,HAY);
        }
        row(-1,1,3,1,FIR);
        for (int x=-1; x<=1; x++) b.put(x,3,2,ROOF,NORTH);
        for (int x=-4; x<=4; x++) for (int z=-4; z<=4; z++)
            if (inside(x,z,4,1)) put(x,4,z-4,edge(x,z,4,1)?BEAM:FIR);
        for (int s:SIGNS) for (int a:SIGNS) put(2*s,3,-4+2*a,PENDANT);
        start("磨坊塔身","搭好外脚手架再收分。塔内随施工补光，帆轴在@南面。");
        hip(4,5,-4,ROOF);
        for (int y=5; y<=11; y++) {
            int r=y<=7?3:2;
            for (int z=-r; z<=r; z++) for (int x=-r; x<=r; x++) {
                if (Math.max(Math.abs(x),Math.abs(z))!=r) continue;
                boolean corner=Math.abs(x)==r && Math.abs(z)==r;
                boolean window=(x==0 || z==0) && (y==6 || y==9);
                put(x,y,z-4,corner?POST:y==7 || y==11?FIR:window?PANE:IVORY);
            }
            if (y==5) put(0,y,-4,LAMP);
            if (y==7) {
                b.floor(-2,2,y,-6,-2,FIR);
                hip(3,8,-4,ROOF);
            }
            if (y==8) put(0,y,-4,LAMP);
        }
        start("塔帽与檐口","塔顶四面向中间收，先砌中心托座，再在外圈排瓦。");
        for (int r=3; r>0; r--) {
            int y=15-r;
            b.floor(1-r,r-1,y,-3-r,-5+r,SHALE);
            hip(r,y,-4,EAVE);
        }
        put(0,15,-4,CAP);
        start("十字帆架","固定的装饰帆不会旋转。先伸出木轴，围着轴心按图依次拼四片帆。");
        for (int z=-1; z<=2; z++) put(0,10,z,BEAM);
        for (int k=0; k<4; k++) {
            for (int i=1; i<=5; i++) {
                blade(k,i,i-1,BEAM);
                blade(k,i,i,BEAM);
                if (i>=2) blade(k,i,i-2,SAIL);
                if (i>=3) blade(k,i,i-3,i==5?OXIDE:SAIL);
            }
        }
        put(0,10,3,BRICK);
        b.check(0,1,1,"退到广场看四片帆","从正面看四片帆同向偏转，最低点不碰雨棚。确认仓门、16 个桶和四种工作方块均可用。");
    }

    private void blade(int quarter, int x, int y, Tile t) {
        for (int i=0; i<quarter; i++) {
            int a=x; x=-y; y=a;
        }
        put(x,10+y,2,t);
    }

    private void hip(int r,int y,int z,Tile tile) {
        for (int i=1-r;i<r;i++) {
            b.put(i,y,z+r,tile,NORTH);
            b.put(i,y,z-r,tile,SOUTH);
            b.put(-r,y,z+i,tile,EAST);
            b.put(r,y,z+i,tile,WEST);
        }
        for (int a:SIGNS) for (int s:SIGNS) put(a*r,y,z+s*r,tile==EAVE?SHALE:FIR);
    }

    private void boathouse() {
        b.origin("瞄准岸边地基顶面，上一格铺与水同高的地板。船道向@南。");
        start("量水深和留船道","原点在岸边。地板顶与水面齐平。岸外脚手架只垫栈桥，不要填船道。");
        b.check(0,0,0,"确定岸线","@南面需要至少 5 格宽的通航水域。确认水面平稳、船道下至少两格水深且没有水下障碍。");
        put(0,0,0,FIR);
        for (int z=0; z<=2; z++) for (int x=-4; x<=4; x++) {
            if (x==0 && z==0) continue;
            put(x,0,z,Math.abs(x)==4 || z==0 || z==2?FIR:OAK);
        }
        start("两条栈桥","栈桥均为两格宽。沿上一步地板侧面向水上延伸，先照明再夜间施工。");
        for (int s:SIGNS) for (int z=3; z<=10; z++) {
            put(3*s,0,z,z==3 || z==9?BEAM:FIR);
            put(4*s,0,z,OAK);
        }
        for (int z=3; z<=10; z++)
            for (int x=-2; x<=2; x++) put(x,1,z,AIR);
        b.check(0,1,3,"先空船进出一次","中间五格应全是水面，上方无障碍。慢速靠边，下船后能直接踏上栈桥。");

        start("系船柱与鱼货台","靠岸布置烟熏炉和储物桶，两侧留出上下船的位置。");
        for (int s:SIGNS) {
            // A column on the inner strip and a fence beside it would close the pier.
            post(4*s,3,1,4,POST);
            post(4*s,9,1,4,POST);
            put(s*4,1,10,FENCE);
            put(s*4,2,10,LAMP);
            for (int z=4;z<=8;z++) put(s*4,1,z,FENCE);
            put(4*s,1,0,BARREL);
            put(4*s,1,1,BARREL);
            put(4*s,2,0,LAMP);
        }
        put(-3,1,0,SMOKER);
        put(-2,1,0,TABLE);
        put(3,1,0,BARREL);
        put(2,1,0,BARREL);

        start("挑梁与码头灯","在船道两端架高梁。只在外侧挂灯，中间的水上净空不放横杆。");
        for (int s:SIGNS) for (int z=3;z<=9;z++) put(3*s,4,z,FIR);
        for (int z:new int[]{3,9}) {
            row(-2,2,4,z,BEAM);
            for (int s:SIGNS) put(2*s,3,z,PENDANT);
        }
        start("蓝白条篷","每两排换色。沿船道搭阶梯形篷顶，接缝收边。远离明火，雷雨多的地方另设避雷设施。");
        for (int z=2;z<=10;z++) {
            Tile stripe=((z-2)/2)%2==0?STRIPE:SAIL;
            for (int s:SIGNS) {
                put(s*4,5,z,stripe);
                put(s*3,5,z,stripe);
                put(s*2,6,z,stripe);
            }
            row(-1,1,7,z,stripe);
        }
        b.check(0,1,2,"入坞、下船、卸货","从@南侧低速驶入，船中心离岸约一格时停下。试走两条栈桥和取放物品，转身时留意横梁。");
    }

    private void library() {
        b.origin("瞄准地基顶面，上一格放门槛。门朝@南，台在@北 4 格。");
        start("回廊与门阶","先铺石台和木地板，正中留给附魔台。建筑四面各留一格出檐空间。");
        base(4,8,0,MASONRY,FIR);
        landing(1);
        start("附魔内厅","台与普通书架之间隔一格空气。开口留在@南面，普通书架不要换成雕纹书架。");
        put(0,1,-4,MAGIC);
        for (int z=-6; z<=-2; z++) for (int x=-2; x<=2; x++) {
            if (Math.max(Math.abs(x),Math.abs(z+4))==2 && !(z==-2 && x==0)) put(x,1,z,BOOKS);
        }
        for (int x=-1;x<=1;x++) for (int z=-5;z<=-3;z++)
            if (x!=0 || z!=-4) put(x,1,z,AIR);
        b.check(0,1,-4,"放入未附魔的书","核对第三栏的等级要求应为 30。只查看即可，先取回物品。没到 30 时先找遮挡和缺架。");
        start("修理和存书","把铁砧、砂轮和木桶并排嵌在前窗下。外面补青木背板，屋内留出绕书架的整圈走道。");
        put(-3,1,0,ANVIL);
        put(3,1,0,GRINDSTONE);
        for (int s:SIGNS) put(2*s,1,0,BARREL);
        door();

        start("青木窗格","深柱、青色窗台和白墙交替。窗边照明全部放在书架外侧。");
        for (int y=1; y<=4; y++) for (int z=-4; z<=4; z++) for (int x=-4; x<=4; x++) {
            int u=Math.abs(x), v=Math.abs(z);
            if (Math.max(u,v)!=4 || x==0 && z==4 && y<=2) continue;
            if (z==4 && y==1 && (u==2 || u==3)) continue; // workbench recesses
            int t=Math.min(u,v);
            boolean column=t==4 || t==1;
            Tile tile=column?POST:y==1 || y==4?TEAL:t==2 || t==3?PANE:IVORY;
            put(x,y,z-4,tile);
        }
        for (int s:SIGNS) {
            put(3*s,0,1,TEAL);
            put(3*s,1,1,TEAL);
            post(4*s,1,0,1,LEAVES);
            put(2*s,0,1,MASONRY);
            put(2*s,1,1,LAMP);
        }
        start("飞檐和采光带","外圈铺深色瓦，四角稍高。梁底挂灯，窗带避开书架。");
        for (int z=-4;z<=4;z++) for (int x=-4;x<=4;x++) {
            int m=Math.max(Math.abs(x),Math.abs(z));
            if (m>=2) put(x,5,z-4,m==4?BEAM:m==2?TEAL:FIR);
        }
        for (int a:SIGNS) for (int s:SIGNS) put(2*a,4,-4+2*s,PENDANT);
        hip(5,5,-4,EAVE);
        for (int a:SIGNS) for (int s:SIGNS) put(5*a,6,-4+5*s,CAP);
        hip(4,6,-4,EAVE);
        for (int y=6; y<=8; y++) for (int z=-2; z<=2; z++) for (int x=-2; x<=2; x++) {
            if (Math.max(Math.abs(x),Math.abs(z))!=2) continue;
            put(x,y,z-4,y<8?TEAL:Math.abs(x)==2 && Math.abs(z)==2?BEAM:GLASS);
        }
        hip(3,7,-4,EAVE);
        start("重檐灯顶","上层用较小的四坡瓦。中央灯芯兼作定位点。施工结束后拆掉外脚手架。");
        b.floor(-2,2,9,-6,-2,TEAL);
        put(0,8,-4,PENDANT);
        hip(3,9,-4,EAVE);
        hip(2,10,-4,EAVE);
        b.floor(-1,1,10,-5,-3,SHALE);
        hip(1,11,-4,EAVE);
        put(0,11,-4,SHALE);
        put(0,12,-4,GLOWSTONE);
        put(0,13,-4,CAP);
        b.check(0,1,-3,"复查 30 级选项","在完工后再次查看第三栏，测铁砧和砂轮能否打开。书架之间不要加地毯、火把或雪层。");
    }

    private void lighthouse() {
        b.origin("瞄准地基顶面，上一格是塔门地板。门朝@南，高处搭外架。");
        start("八角塔基","找岸边完整岩地。岛礁先填空洞。石阶在@南侧，塔中心在门槛@北 4 格。");
        base(4,8,2,MASONRY,COBBLE);
        landing(1);
        door();
        put(2,1,-3,BARREL);
        put(-2,1,-3,TABLE);
        for (int s:SIGNS) {
            put(s*2,1,-5,MASONRY);
            put(s*2,2,-5,LAMP);
        }
        start("塔座与门窗","底层用厚石脚，上方切换白墙。先建可靠的外架和临时护栏再爬高。");
        for (int y=1;y<=4;y++) for (int z=-4;z<=4;z++) for (int x=-4;x<=4;x++) {
            if (!edge(x,z,4,2) || z==4 && x==0 && y<3) continue;
            boolean window=(x==0 || z==0) && z!=4 && y==2;
            put(x,y,z-4,y==1 || y==4?MASONRY:window?PANE:IVORY);
        }
        // Horizontal lip bridges the smaller shaft onto the hollow base.
        for (int z=-3;z<=3;z++) for (int x=-3;x<=3;x++)
            if (edge(x,z,3,1)) put(x,4,z-4,z==-3 && Math.abs(x)==1?GLOWSTONE:MASONRY);

        start("红白塔身","向内收一格，红白色带交替。塔身靠@北一侧预留内梯。");
        for (int y=5;y<=13;y++) for (int z=-3;z<=3;z++) for (int x=-3;x<=3;x++) {
            if (!edge(x,z,3,1)) continue;
            boolean window=(y==8 || y==12) && (x==0 || z==0) && z!=-3;
            put(x,y,z-4,window?GLASS:y==6 || y==7 || y==10 || y==11?OXIDE:IVORY);
        }
        start("内梯和登塔口","梯面朝@南。梯子要连续伸出平台一格。爬上来从左右离开梯口。");
        // The north wall above the base is the ladder's backing, including the ledge at y=4.
        for (int y=1; y<=3; y++) put(0,y,-7,MASONRY);
        for (int y=1; y<=13; y++) b.put(0,y,-6,LADDER,SOUTH);
        for (int s:SIGNS) {
            put(s,9,-6,GLOWSTONE);
        }
        start("观景廊和护栏","铺平台时保留梯口，边做边加临时防护。最外圈连续装栅栏。");
        for (int z=-5;z<=5;z++) for (int x=-5;x<=5;x++) {
            if (!inside(x,z,5,2) || x==0 && z==-2) continue;
            put(x,14,z-4,edge(x,z,5,2)?SHALE:MASONRY);
        }
        put(0,15,-7,MASONRY);
        b.put(0,14,-6,LADDER,SOUTH);
        b.put(0,15,-6,LADDER,SOUTH);
        for (int z=-5;z<=5;z++) for (int x=-5;x<=5;x++) {
            // Fence posts meeting only diagonally do not connect. Fill the inside elbows too.
            if (!edge(x,z,5,2) && !(Math.abs(x)+Math.abs(z)==7 && Math.max(Math.abs(x),Math.abs(z))<=4))
                continue;
            put(x,15,z-4,FENCE);
            if (x==0 || z==0) put(x,16,z-4,LAMP);
        }
        b.check(1,15,-6,"检查登塔口","确认梯顶两侧可站立，外圈有连续护栏。确认安全后沿内梯上下复查一次。");
        start("玻璃灯室","灯室向门口偏一格，让出梯口。灯芯常亮，不需要红石。外沿留一圈步道。");
        for (int y=15;y<=17;y++) {
            for (int z=-2;z<=2;z++) for (int x=-2;x<=2;x++) {
                if (!inside(x,z,2,1)) continue;
                if (x==0 && z==0) put(x,y,z-3,GLOWSTONE);
                else if (edge(x,z,2,1)) put(x,y,z-3,Math.abs(x)+Math.abs(z)==3 && Math.abs(x)==2?BEAM:GLASS);
            }
        }
        start("深瓦灯帽","搭瓦前核对灯室完整，最后沿外脚手架自上而下拆除临时材料。");
        b.floor(-2,2,18,-5,-1,SHALE);
        hip(3,18,-3,EAVE);
        hip(2,19,-3,EAVE);
        b.floor(-1,1,19,-4,-2,SHALE);
        hip(1,20,-3,EAVE);
        put(0,20,-3,SHALE);
        put(0,21,-3,FENCE);
        put(0,22,-3,LAMP);
        b.check(0,15,0,"夜航辨认塔灯","在地面和水面各回望一次。确认灯室可见，内梯通畅，平台边缘没有缺口。");
    }
}
