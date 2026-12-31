package io.github.smallling.mcguide.projects;

import static io.github.smallling.mcguide.projects.Blueprint.Pos;

/**
 * Approximate open-air lighting for the full preview. Work only within the drawing
 * and one ring of air. No world light queries, placed lights or chunk updates.
 */
final class ProjectionLight {
    private final int x0, y0, z0, width, plane, height;
    private final byte[] block, sky, opacity, closed;
    private final int[] neighbors;
    private final boolean daylight;

    ProjectionLight(Pos first, Pos last, boolean daylight) {
        this.daylight = daylight;
        // The second ring is a sentinel. It avoids wrapping rows when flooding sideways.
        x0 = Math.min(first.x(),last.x()) - 2;
        y0 = Math.min(first.y(),last.y()) - 2;
        z0 = Math.min(first.z(),last.z()) - 2;
        width = Math.abs(last.x()-first.x()) + 5;
        height = Math.abs(last.y()-first.y()) + 5;
        plane = width * (Math.abs(last.z()-first.z()) + 5);
        // Direction IDs pair each face with its opposite, beginning with DOWN and UP.
        neighbors = new int[]{-plane,plane,-width,width,-1,1};
        int size = height * plane;
        block = new byte[size];
        sky = new byte[size];
        opacity = new byte[size];
        closed = new byte[size];
    }

    void source(int x, int y, int z, int emission, int obstacle, int faces) {
        int i = index(x,y,z);
        block[i] = (byte)emission;
        opacity[i] = (byte)obstacle;
        closed[i] = (byte)faces;
    }

    void calculate() {
        for (int col=0; col<plane; col++) {
            boolean edge = col < width || col >= plane-width || col%width == 0 || col%width == width-1;
            boolean sun = daylight && !edge;
            for (int y=height-1; y>=0; y--) {
                int i = col+y*plane;
                if (edge || y==0 || y==height-1) opacity[i] = 15;
                else if (sun) {
                    // A bottom slab gets sunlight on its tread and shades the cell below.
                    if (opacity[i]==0 && (closed[i]&2)==0) sky[i] = 15;
                    sun = sky[i]==15 && (closed[i]&1)==0;
                }
            }
        }
        spread(block);
        if (daylight) spread(sky);
    }

    // Each step loses at least one level. Descending levels therefore visit each
    // lit voxel once, even with many lamps. Use full faces for partial blocks.
    private void spread(byte[] light) {
        for (int level=15; level>1; level--) {
            for (int i=plane; i<light.length-plane; i++) {
                if (light[i] != level) continue;
                for (int side=0; side<neighbors.length; side++) {
                    int j = i + neighbors[side];
                    if (light[j]>=level-1 || (closed[i] & (1<<side))!=0 || (closed[j] & (1<<(side^1)))!=0)
                        continue;
                    int next = level - Math.max(1,opacity[j]);
                    if (next > light[j]) light[j] = (byte)next;
                }
            }
        }
    }

    private int index(int x, int y, int z) {
        int col = x-x0, row = z-z0, layer = y-y0;
        if (col<=0 || col>=width-1 || row<=0 || row>=plane/width-1 || layer<=0 || layer>=height-1) return -1;
        return col + row*width + layer*plane;
    }

    int level(boolean sun, int x, int y, int z) {
        int i = index(x,y,z);
        if (i<0) return sun && daylight ? 15 : 0;
        return sun ? sky[i] : block[i];
    }
}
