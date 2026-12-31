package io.github.smallling.mcguide.projects;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;
import static io.github.smallling.mcguide.projects.Lessons.*;

/** Shared by the lesson text, model states and path overlay. Positions are in
 * the authored lab, before rotation, reflection and repetition. These are the
 * expected steady states and a slowed transition, not samples from the world. */
record DemoFrame(Lessons lab, boolean a, boolean b, boolean wasA, boolean wasB,
                 boolean cyclic, boolean pushed, double time) {
    boolean pulse() {
        return cyclic ? time%40<10 : wasA!=a && time<10;
    }

    double flight() { return a?(cyclic?time%260:Math.min(240,time)):0; }

    String result() {
        if(lab==FLY && flight()>=240) return "到达止挡 · 已停车";
        if(lab==OBSERVE) return lab.output(a,b,pulse()?0:1);
        if(lab==PUSH && !a && !pushed) return "待推动 · 两排原位";
        return lab.output(a,b,(int)(time/10)%4);
    }

    static double ease(double t) {
        double v=Math.clamp(t,0,1);
        return v*v*(3-2*v);
    }

    double clockSide() {
        if(a || b) return b?1:0;
        return .5-.5*Math.cos(time*Math.PI/20);
    }

    // In the ordinary row only the head returns. The wool stays put until reset.
    double slide(Pos pos,boolean piston) {
        boolean second=lab==SLIME && pos.z()>0;
        boolean on=second?b:lab==DOOR?!a:a;
        if(lab==PUSH && pos.z()==0 && !piston && pushed) return 1;
        int interval=second?80:40;
        boolean before=cyclic?(time>=interval?!on:lab==DOOR):second?wasB:lab==DOOR?!wasA:wasA;
        if(before==on) return on?1:0;
        double t=ease((cyclic?time%interval:time)/8);
        return on?t:1-t;
    }

    boolean lever(Pos p) {
        boolean second=switch(lab) {
            case SLIME,COMPARE -> p.z()>0;
            case ADD,GATE -> p.x()>0;
            case CLOCK -> p.x()==3;
            default -> false;
        };
        return second?b:a;
    }

    boolean lamp(Pos p) {
        return switch(lab) {
            case WIRE -> false;
            case COMPARE -> a && !b;
            case NOT -> !a;
            case GATE -> a || b;
            case ADD -> p.z()<0?a && b:a!=b;
            case OBSERVE -> pulse();
            default -> a;
        };
    }

    boolean torch(Pos p) {
        return switch(lab) {
            case SORT -> !a || b;
            case ADD -> p.x()==0?a && b:p.x()<0?!a:!b;
            default -> !a;
        };
    }

    boolean gate(Pos p) {
        return switch(lab) {
            case COMPARE -> p.z()>0?b:p.x()==1?a:a && !b;
            case GATE -> p.x()==0?a || b:p.x()<0?a:b;
            case ADD -> p.z()==0?p.x()<0?a:b:p.z()==1?a || b:
                    p.z()==2 && p.x()==0?a!=b:p.z()==-3?!(a && b):a && b;
            case CRAFT -> p.x()==1?a || b:a && b;
            case SORT -> p.x()==1 || a && !b;
            case CLOCK -> p.x()<3?clockSide()<.5:clockSide()>=.5;
            default -> a;
        };
    }

    int dust(Pos p) {
        int x=p.x(),z=p.z();
        int strength=switch(lab) {
            case WIRE,REPEAT -> !a?0:lab==REPEAT && x>14?30-x:16-x;
            case CLOCK -> gate(p)?15:0;
            case DOOR -> a?15-Math.abs(3-x):0;
            case COMPARE -> gate(p)?15:0;
            case GATE,ADD -> {
                int half=lab==ADD?2:1;
                if(z==0 && Math.abs(x)<=half) yield Math.max(a?15-half-x:0,b?15-half+x:0);
                if(z==-2 && x<=4) yield Math.max(a?0:11-x,b?0:11+x);
                if(!a || !b) yield 0;
                if(z==-5) yield 16-x;
                if(z<-1) yield 9-(z+5);
                yield 15-z-(7-x);
            }
            case SORT -> z==0?(a && !b?3:2)-(x-2):a && !b?15-(4-x):0;
            case CRAFT -> x==1?(a?8:0)+(b?1:0)-(z-2):a && b?15-(10-z):0;
            default -> a?15:0;
        };
        return Math.clamp(strength,0,15);
    }

    boolean cargo(Pos from,Pos to) {
        return switch(lab) {
            case SORT -> a && (b ? from.y()==3 && to.y()==3 : to.y()!=3);
            case CRAFT -> (a || b) && (from.y()>1 || a && b);
            case BIT -> from.x()==(a?0:1) && (cyclic || wasA!=a && time<16);
            case CLOCK -> !a && !b && (from.x()==2)==(time%40<20);
            default -> true;
        };
    }
}
