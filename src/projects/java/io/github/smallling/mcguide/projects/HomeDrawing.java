package io.github.smallling.mcguide.projects;

import java.util.Arrays;
import java.util.List;

import static io.github.smallling.mcguide.projects.PlanModel.*;

/**
 * Orthographic cutaway. A depth buffer keeps the rear selectable through an open
 * doorway. Pixel IDs refer to the construction step, never a world coordinate.
 */
final class HomeDrawing {
    private record Point(double x,double y,double depth) {}
    final int w,h;
    final int[] pixels;
    private final int[] targets;
    private final float[] depths;
    private int[] walls;
    private final double sin,cos,up,forward;
    private double scale=1, dx, dy;

    HomeDrawing(List<int[]> boxes, int w, int h, int view, int cut, boolean overhead) {
        this.w=w;
        this.h=h;
        pixels=new int[w*h];
        targets=new int[w*h];
        depths=new float[w*h];
        Arrays.fill(targets,-1);
        Arrays.fill(depths,Float.NEGATIVE_INFINITY);
        double a=view*Math.PI/2 + (overhead?.22:.54), elevation=overhead?1.03:.43;
        sin=Math.sin(a); cos=Math.cos(a);
        up=Math.sin(elevation); forward=Math.cos(elevation);
        double x0=Double.POSITIVE_INFINITY,y0=x0,x1=-x0,y1=-x0;
        for (int[] b:boxes) if (b[2]<16*(cut+1)) {
            for (int bits=0;bits<8;bits++) {
                Point p=project(b[1]+(bits&1)*b[4], b[2]+(bits>>1&1)*b[5], b[3]+(bits>>2&1)*b[6]);
                x0=Math.min(x0,p.x); x1=Math.max(x1,p.x); y0=Math.min(y0,p.y); y1=Math.max(y1,p.y);
            }
        }
        scale=Math.min(w/(x1-x0+5), h/(y1-y0+5));
        dx=(w-(x1+x0)*scale)/2;
        dy=(h-(y1+y0)*scale)/2;
        for (int[] b:boxes) if (b[2]<16*(cut+1) && b[8]!=WINDOW) draw(b);
        // Tint against the opaque room only once, even behind a second row of glass.
        walls=pixels.clone();
        for (int[] b:boxes) if (b[2]<16*(cut+1) && b[8]==WINDOW) draw(b);
        walls=null;
    }

    int step(int x,int y) {
        return x<0 || y<0 || x>=w || y>=h?-1:targets[y*w+x];
    }

    private Point project(double x,double y,double z) {
        double along=x*sin+z*cos;
        return new Point(dx+scale*(x*cos-z*sin),dy+scale*(up*along-forward*y),forward*along+up*y);
    }

    private void draw(int[] b) {
        int x=b[1],y=b[2],z=b[3],u=x+b[4],v=y+b[5],w=z+b[6];
        int a=sin>=0?u:x,c=cos>=0?w:z;
        face(b,project(a,y,z),project(a,y,w),project(a,v,z),b[6],b[5],.73f,false);
        face(b,project(x,y,c),project(u,y,c),project(x,v,c),b[4],b[5],.97f,false);
        face(b,project(x,v,z),project(u,v,z),project(x,v,w),b[4],b[6],1.12f,true);
    }

    private void face(int[] b,Point a,Point u,Point v,int du,int dv,float light,boolean top) {
        double ux=u.x-a.x,uy=u.y-a.y,vx=v.x-a.x,vy=v.y-a.y;
        double det=ux*vy-uy*vx;
        if (Math.abs(det)<.00001) return;
        int minX=Math.max(0,(int)Math.floor(a.x+Math.min(0,ux)+Math.min(0,vx)));
        int minY=Math.max(0,(int)Math.floor(a.y+Math.min(0,uy)+Math.min(0,vy)));
        int maxX=Math.min(w-1,(int)Math.ceil(a.x+Math.max(0,ux)+Math.max(0,vx)));
        int maxY=Math.min(h-1,(int)Math.ceil(a.y+Math.max(0,uy)+Math.max(0,vy)));
        int type=b[8];
        for (int y=minY;y<=maxY;y++) for (int x=minX;x<=maxX;x++) {
            double rx=x+.5-a.x,ry=y+.5-a.y;
            double s=(rx*vy-ry*vx)/det,t=(ry*ux-rx*uy)/det;
            if (s<0 || t<0 || s>1 || t>1) continue;
            int i=y*w+x;
            float depth=(float)(a.depth+s*(u.depth-a.depth)+t*(v.depth-a.depth));
            if (depth<depths[i]) continue;
            int l=(int)(s*du),m=(int)(t*dv);
            boolean edge=l==0 || m==0 || l>=du-1 || m>=dv-1;
            float power=switch (type) {
                case WOOD -> (m%4==0?.82f:1f);
                case LOG -> top?1.14f:(l%3==0?.83f:1.04f);
                case ROCK -> (m%8==0 || (l+4*(m/8))%9==0?.79f:1f);
                case WINDOW -> edge?1.08f:1f;
                case LIT -> (l+m)%6<3?.93f:1.21f;
                case GREEN -> ((l/3*11+m/2*7+b[0])&3)<2?.85f:1.15f;
                case FABRIC -> (l+m)%4==0?.93f:1f;
                default -> 1f;
            };
            if (edge && type!=WINDOW) power*=top?.96f:.89f;
            int rgb=tone(b[7],power*(type==LIT?1.12f:light));
            if (type==WINDOW) {
                int back=walls[i]!=0?walls[i]:0xff345654;
                boolean shine=(l+m==6 || l+m==8) && du>=8 && dv>=8;
                rgb=mix(back,shine?0xffdef5ef:rgb,edge?154:shine?175:89);
            }
            pixels[i]=rgb;
            depths[i]=depth;
            targets[i]=b[0];
        }
    }

    private static int mix(int a,int b,int alpha) {
        int beta=256-alpha;
        int rb=(((a&0xff00ff)*beta+(b&0xff00ff)*alpha)>>>8)&0xff00ff;
        int green=(((a&0xff00)*beta+(b&0xff00)*alpha)>>>8)&0xff00;
        return 0xff000000 | rb | green;
    }
    private static int tone(int color,float f) {
        int r=Math.min(255,(int)((color>>16&255)*f));
        int g=Math.min(255,(int)((color>>8&255)*f));
        int b=Math.min(255,(int)((color&255)*f));
        return 0xff000000 | r<<16 | g<<8 | b;
    }
}
