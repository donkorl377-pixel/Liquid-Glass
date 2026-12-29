package com.liquid.launcher;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The ground of a match: towns of houses you can walk into, stairs, trees and rocks.
 * Built from a seed, so every phone in a Bluetooth match makes the same one. No drawing here.
 */
class World {
    static final float SMALL = 5200, BIG = 20800, CELL = 400, EDGE = 6000;
    static final float FLOOR = 160, STEP = 34, THICK = 14, RANGE = 3000, YARD = 2400, WET = 100;
    static final float ISLE = -3500, ISLE_R = 800;
    static final int WALL = 0, TRUNK = 1, ROCK = 2, FENCE = 3, TOWER = 4, CRATE = 5;
    static final int DESERT = 0, CITY = 1, FOREST = 2, COUNTRY = 3, VALLEY = 4, DUNES = 5,
            TRAINING = 6, ISLAND = 7, ARENA = 8;
    static final String[] MAPS = {"Desert ruins", "Night city", "Forest", "Countryside",
            "Great Valley 8\u00D78", "Dune Towns 8\u00D78", "Training ground",
            "Liquid Isle 8\u00D78", "Duel yard"};
    private static final String[] TOWNS = {"Liquid City", "Glass Harbor", "Silver Farm", "Sand Gate",
            "Night Yard", "Pine Camp", "River Town", "Old Mill", "Crystal Hill"};
    private static final int[] PAINTS = {0xFF2F8C93, 0xFFD9873F, 0xFFC9B48A, 0xFF4A6FA5, 0xFFB75D52,
            0xFFD8D4C6, 0xFF7E9A6B};

    /** Something solid. */
    static class Box {
        float x1, y1, x2, y2, z0, z1;
        int kind, paint, stamp;
    }

    /** Something to stand on: a floor, or a stair rising from z0 at y = y2 to z1 at y = y1. */
    static class Slab {
        float x1, y1, x2, y2, z0, z1;

        /** Which way a slope climbs: 0 east, 1 south, 2 west, 3 north. */
        int dir = 3;
        boolean built;

        float height(float x, float y) {
            if (z0 == z1) return z0;
            float part = dir == 0 ? (x - x1) / (x2 - x1) : dir == 1 ? (y - y1) / (y2 - y1)
                    : dir == 2 ? (x2 - x) / (x2 - x1) : (y2 - y) / (y2 - y1);
            return z0 + (z1 - z0) * Math.max(0, Math.min(1, part));
        }
    }

    static class House {
        float x, y, w, d;
        int floors, paint;
    }

    static class Spot {
        final float x, y, z;
        Spot(float x, float y, float z) { this.x = x; this.y = y; this.z = z; }
    }

    static class Town {
        float x, y, radius;
        String name;
    }

    final int map;
    final float size;
    final boolean big;
    final List<Box> boxes = new ArrayList<>();
    final List<Slab> slabs = new ArrayList<>();
    final List<House> houses = new ArrayList<>();
    final List<Town> towns = new ArrayList<>();
    /** Roads, as left, top, right, bottom. */
    final List<float[]> roads = new ArrayList<>();
    final List<Spot> lootSpots = new ArrayList<>(), carSpots = new ArrayList<>(), heliSpots = new ArrayList<>(),
            boatSpots = new ArrayList<>();
    /** On the island map, which squares are water; null elsewhere. */
    private boolean[] water;
    int waterAcross;
    private final int across;
    private final List<List<Box>> boxCells;
    private final List<List<Slab>> slabCells;
    private final Random random;
    private int stamp;

    World(long seed, int map) {
        this.map = map;
        big = map == VALLEY || map == DUNES || map == ISLAND;
        size = big ? BIG : map == TRAINING ? RANGE : map == ARENA ? YARD : SMALL;
        random = new Random(seed * 31 + map);
        across = (int) ((size + EDGE) / CELL) + 2;
        boxCells = new ArrayList<>(across * across);
        slabCells = new ArrayList<>(across * across);
        for (int i = 0; i < across * across; i++) {
            boxCells.add(null);
            slabCells.add(null);
        }
        if (map == TRAINING) {
            practice();
        } else if (map == ARENA) {
            yard();
        } else if (map == ISLAND) {
            island();
        } else if (big) {
            for (int i = 0; i < 9; i++) {
                town(size * (.18f + .32f * (i % 3)) + random.nextInt(900) - 450,
                        size * (.18f + .32f * (i / 3)) + random.nextInt(900) - 450,
                        i == 4 ? 5 : 3, i == 4 ? 5 : 3, TOWNS[i]);
            }
            // Country roads joining the towns.
            for (int i = 0; i < 3; i++) {
                float y = towns.get(i * 3).y, x = towns.get(i).x;
                road(300, y - 80, size - 300, y + 80);
                road(x - 80, 300, x + 80, size - 300);
            }
            nature(map == DUNES ? 700 : 2600, 600);
        } else if (map == CITY) {
            town(size * .3f, size * .3f, 3, 3, "Downtown");
            town(size * .72f, size * .7f, 3, 3, "Old Quarter");
            town(size * .74f, size * .26f, 2, 3, "Uptown");
            town(size * .27f, size * .74f, 3, 2, "Docks");
        } else if (map == FOREST) {
            town(size * .5f, size * .5f, 2, 2, "Pine Camp");
            town(size * .22f, size * .25f, 2, 1, "Lodge");
            nature(720, 120);
        } else {
            town(size * .5f, size * .5f, 3, 3, map == DESERT ? "Sand Gate" : "Village");
            town(size * .2f, size * .22f, 2, 2, map == DESERT ? "Ruins" : "Farm");
            town(size * .8f, size * .78f, 2, 2, map == DESERT ? "Oasis" : "Mill");
            nature(map == DESERT ? 100 : 260, 110);
        }
        // Loose things out in the open, and crates on the waiting island.
        for (int i = 0; i < (map == TRAINING || map == ARENA ? 0 : big ? 260 : 50); i++) {
            float x = 200 + random.nextFloat() * (size - 400), y = 200 + random.nextFloat() * (size - 400);
            if (!blocked(x, y, 0, 40, 60) && !wet(x, y)) lootSpots.add(new Spot(x, y, floor(x, y, 0)));
        }
        for (int i = 0; i < 10; i++) {
            float a = i * .628f, x = ISLE + (float) Math.cos(a) * 430, y = ISLE + (float) Math.sin(a) * 430;
            add(x - 40, y - 40, x + 40, y + 40, 0, i % 2 == 0 ? 55 : 90, CRATE, 0xFF9A7B4A);
        }
    }

    /** A quiet place to try things: an open range, a house, cover, and something to drive and fly. */
    private void practice() {
        house(300, 2100, 460, 380, 2);
        lootSpots.clear();
        road(100, 2760, size - 100, 2900);
        carSpots.add(new Spot(2300, 2830, 0));
        heliSpots.add(new Spot(2600, 2250, 0));
        for (int i = 0; i < 4; i++) fence(700 + i * 420, 2050, 700 + i * 420 + 200, 2064);
        for (int i = 0; i < 3; i++) add(2250 + i * 130, 1500, 2330 + i * 130, 1560, 0, 90, CRATE, 0xFF9A7B4A);
        add(500, 1300, 800, 1314, 0, 170, WALL, 0xFF8A8F99);
        for (int i = 0; i < 6; i++) add(120, 250 + i * 320, 160, 290 + i * 320, 0, 240, TRUNK, 0xFF6B4A2E);
    }

    /** Whether a ball of this radius would touch a wall, floor or stair; used to keep the camera out. */
    boolean solidNear(float x, float y, float z, float r) {
        // Leaves reach well past their trunk.
        for (int i = cell(x - r - 70); i <= cell(x + r + 70); i++) {
            for (int j = cell(y - r - 70); j <= cell(y + r + 70); j++) {
                List<Box> here = boxCells.get(j * across + i);
                if (here != null) for (Box b : here) {
                    if (b.kind != TRUNK || z < b.z1 * .76f - r || z > b.z1 * 1.45f + r) continue;
                    float dx = x - (b.x1 + b.x2) / 2, dy = y - (b.y1 + b.y2) / 2;
                    if (dx * dx + dy * dy < (62 + r) * (62 + r)) return true;
                }
            }
        }
        for (House h : houses) {
            if (Math.abs(x - h.x - h.w / 2) < 76 + r && y > h.y + h.d - r && y < h.y + h.d + 48 + r
                    && z > 134 - r && z < 142 + r) return true;
        }
        for (int i = cell(x - r); i <= cell(x + r); i++) {
            for (int j = cell(y - r); j <= cell(y + r); j++) {
                List<Box> here = boxCells.get(j * across + i);
                if (here != null) for (Box b : here) {
                    float dx = x - Math.max(b.x1, Math.min(x, b.x2)), dy = y - Math.max(b.y1, Math.min(y, b.y2)),
                            dz = z - Math.max(b.z0, Math.min(z, b.z1));
                    if (dx * dx + dy * dy + dz * dz < r * r) return true;
                }
                List<Slab> floors = slabCells.get(j * across + i);
                if (floors != null) for (Slab s : floors) {
                    if (x < s.x1 - r || x > s.x2 + r || y < s.y1 - r || y > s.y2 + r) continue;
                    float top = s.height(x, y), thick = s.z0 == s.z1 ? 9 : 22;
                    if (z > top - thick - r && z < top + r) return true;
                }
            }
        }
        return false;
    }

    /** Whether this spot is sea or lake. */
    boolean wet(float x, float y) {
        if (water == null) return false;
        if (x < 0 || y < 0 || x >= size || y >= size) return true;
        return water[(int) (y / WET) * waterAcross + (int) (x / WET)];
    }

    /** A lumpy round piece of land: centre, half sizes, all as shares of the map. */
    private boolean blob(float x, float y, float cx, float cy, float rx, float ry) {
        float dx = (x / size - cx) / rx, dy = (y / size - cy) / ry;
        double turn = Math.atan2(dy, dx);
        double edge = 1 + .12 * Math.sin(3 * turn + 1) + .08 * Math.sin(5 * turn + 2) + .05 * Math.sin(9 * turn);
        return Math.sqrt(dx * dx + dy * dy) < edge;
    }

    /** A big island and a small one across a strait, joined by two bridges, with a lake inland. */
    private void island() {
        waterAcross = (int) (size / WET);
        water = new boolean[waterAcross * waterAcross];
        for (int j = 0; j < waterAcross; j++) {
            for (int i = 0; i < waterAcross; i++) {
                float x = (i + .5f) * WET, y = (j + .5f) * WET;
                boolean land = blob(x, y, .5f, .42f, .39f, .33f) || blob(x, y, .52f, .9f, .17f, .085f);
                if (Math.hypot(x / size - .36f, y / size - .36f) < .045) land = false;
                if (y > size * .68f && y < size * .87f
                        && (Math.abs(x - size * .43f) < 150 || Math.abs(x - size * .61f) < 150)) land = true;
                water[j * waterAcross + i] = !land;
            }
        }
        String[] names = {"Coral Port", "North Point", "High Rise", "Old Fort", "Central City", "Silver Farm",
                "Salt Docks", "East Mill", "Navy Base"};
        float[][] at = {{.25f, .24f}, {.52f, .19f}, {.73f, .29f}, {.22f, .50f}, {.50f, .43f}, {.74f, .50f},
                {.35f, .62f}, {.62f, .62f}, {.52f, .90f}};
        for (int i = 0; i < 9; i++) {
            town(size * at[i][0], size * at[i][1], i == 4 ? 5 : 3, i == 4 ? 5 : i == 8 ? 2 : 3, names[i]);
        }
        for (float share : new float[]{.43f, .61f}) {
            float x = size * share;
            road(x - 90, size * .62f, x + 90, size * .89f);
            // Rails along the part over the water.
            for (float y = size * .68f; y < size * .87f; y += 240) {
                if (!wet(x - 260, y)) continue;
                fence(x - 150, y, x - 138, y + 180);
                fence(x + 138, y, x + 150, y + 180);
            }
        }
        road(size * .22f, size * .43f - 80, size * .76f, size * .43f + 80);
        road(size * .5f - 80, size * .17f, size * .5f + 80, size * .66f);
        nature(2200, 500);
        // Boats tied up off the beaches all round.
        for (int k = 0; k < 16; k++) {
            double turn = k * Math.PI / 8 + .2;
            float cx = size * (k < 12 ? .5f : .52f), cy = size * (k < 12 ? .42f : .9f);
            if (k >= 12) turn = (k - 12) * Math.PI / 2 + .4;
            for (float far = 400; far < size * .6f; far += WET) {
                float x = cx + (float) Math.cos(turn) * far, y = cy + (float) Math.sin(turn) * far;
                float beyond = far + 260, bx = cx + (float) Math.cos(turn) * beyond, by = cy + (float) Math.sin(turn) * beyond;
                if (wet(x, y) && wet(bx, by) && wet(bx + 120, by) && wet(bx - 120, by)) {
                    if (bx > 200 && by > 200 && bx < size - 200 && by < size - 200) boatSpots.add(new Spot(bx, by, 0));
                    break;
                }
            }
        }
    }

    /** A small walled yard for one against one and four against four, the same from both ends. */
    private void yard() {
        float mid = size / 2;
        for (int k = 0; k < 2; k++) {
            float edge = k == 0 ? 0 : size - 24;
            add(0, edge, size, edge + 24, 0, 190, WALL, 0xFF8A8F99);
            add(edge, 0, edge + 24, size, 0, 190, WALL, 0xFF8A8F99);
        }
        house(mid - 220, mid - 190, 440, 380, 2);
        lootSpots.clear();
        for (int side = -1; side <= 1; side += 2) {
            float x = mid + side * 640;
            add(x - 14, mid - 260, x + 14, mid + 260, 0, 120, WALL, 0xFFB75D52);
            for (int up = -1; up <= 1; up += 2) {
                add(x - 60, mid + up * 620 - 60, x + 60, mid + up * 620 + 60, 0, 90, CRATE, 0xFF9A7B4A);
                add(mid - 70 + side * 110, mid + up * 560 - 40, mid + 70 + side * 110, mid + up * 560 + 40, 0, 56, CRATE, 0xFF9A7B4A);
                add(mid + side * 420 - 50, mid + up * 900 - 16, mid + side * 420 + 50, mid + up * 900 + 16, 0, 130, WALL, 0xFF4A6FA5);
            }
        }
    }

    private void road(float x1, float y1, float x2, float y2) {
        roads.add(new float[]{x1, y1, x2, y2});
    }

    private void town(float cx, float cy, int cols, int rows, String name) {
        Town t = new Town();
        t.x = cx;
        t.y = cy;
        t.radius = Math.max(cols, rows) * 420;
        t.name = name;
        towns.add(t);
        float gapX = 760, gapY = 700, left = cx - cols * gapX / 2, top = cy - rows * gapY / 2;
        for (int j = 0; j <= rows; j++) road(left - 60, top + j * gapY - 65, left + cols * gapX + 60, top + j * gapY + 65);
        for (int i = 0; i <= cols; i++) road(left + i * gapX - 65, top - 60, left + i * gapX + 65, top + rows * gapY + 60);
        for (int i = 0; i < cols; i++) {
            for (int j = 0; j < rows; j++) {
                float x = left + i * gapX + 150 + random.nextInt(40), y = top + j * gapY + 150 + random.nextInt(30);
                if (x < 100 || y < 100 || x > size - 600 || y > size - 600) continue;
                if (wet(x - 80, y - 80) || wet(x + 540, y - 80) || wet(x - 80, y + 450) || wet(x + 540, y + 450)) continue;
                int roll = random.nextInt(10);
                if (roll == 0) {
                    // An open yard: somewhere for a car or a helicopter.
                    if (heliSpots.size() < 6) heliSpots.add(new Spot(x + 220, y + 190, 0));
                    for (int f = 0; f < 3; f++) fence(x + f * 150, y - 10, x + f * 150 + 110, y + 4);
                } else {
                    int floors = map == CITY ? 2 + random.nextInt(3) : roll < 4 ? 1 : roll < 8 ? 2 : 3;
                    house(x, y, 430 + random.nextInt(50), 360 + random.nextInt(40), floors);
                    if (random.nextInt(3) == 0) fence(x - 60, y - 40, x - 46, y + 260);
                }
            }
        }
        carSpots.add(new Spot(left, top + gapY * .5f, 0));
        carSpots.add(new Spot(left + cols * gapX * .5f, top + rows * gapY, 0));
        if (heliSpots.size() < 2 || (big && towns.size() % 3 == 1)) heliSpots.add(new Spot(left - 420, top - 420, 0));
    }

    private void fence(float x1, float y1, float x2, float y2) {
        add(x1, y1, x2, y2, 0, 52, FENCE, 0xFF8A6B45);
    }

    /** A house with doors front and back, windows all round, stairs between floors and a flat roof. */
    private void house(float x, float y, float w, float d, int floors) {
        House h = new House();
        h.x = x;
        h.y = y;
        h.w = w;
        h.d = d;
        h.floors = floors;
        h.paint = PAINTS[random.nextInt(PAINTS.length)];
        houses.add(h);
        for (int k = 0; k < floors; k++) {
            float z = k * FLOOR;
            int paint = k == 0 ? h.paint : shade(h.paint, k * 10);
            // Openings as start, end, bottom, top along a side.
            float[][] front = k == 0 ? new float[][]{{40, 120, 50, 122}, {w / 2 - 52, w / 2 + 52, 0, 128}, {w - 120, w - 40, 50, 122}}
                    : new float[][]{{60, 160, 50, 122}, {w - 160, w - 60, 50, 122}};
            float[][] flank = {{d / 2 - 55, d / 2 + 55, 50, 122}};
            side(x, y + d - THICK, true, w, z, front, paint);
            side(x, y, true, w, z, front, paint);
            side(x, y + THICK, false, d - THICK * 2, z, flank, paint);
            side(x + w - THICK, y + THICK, false, d - THICK * 2, z, flank, paint);

            // Stairs run along the left wall on even floors and the right wall on odd ones.
            float sx = k % 2 == 0 ? x + THICK : x + w - THICK - 96, low = y + d - 75, high = y + 75;
            if (k < floors - 1) {
                slab(sx, high, sx + 96, low, z, z + FLOOR);
                // The floor above, with a hole where the stairs come up.
                float up = z + FLOOR;
                if (k % 2 == 0) slab(sx + 96, y, x + w, y + d, up, up);
                else slab(x, y, sx, y + d, up, up);
                slab(sx, y, sx + 96, high, up, up);
                slab(sx, low, sx + 96, y + d, up, up);
                lootSpots.add(new Spot(x + w / 2 + random.nextInt(60) - 30, y + 80 + random.nextInt((int) d - 160), up));
            }
        }
        slab(x, y, x + w, y + d, floors * FLOOR, floors * FLOOR);
        lootSpots.add(new Spot(x + w * .5f + random.nextInt(80) - 40, y + d * .35f, 0));
        if (random.nextBoolean()) lootSpots.add(new Spot(x + w * .65f, y + d * .65f, 0));
    }

    private static int shade(int colour, int by) {
        int r = Math.min(255, (colour >> 16 & 255) + by), g = Math.min(255, (colour >> 8 & 255) + by),
                b = Math.min(255, (colour & 255) + by);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    /** One side of one floor, leaving its openings. */
    private void side(float x, float y, boolean alongX, float length, float z, float[][] openings, int paint) {
        float from = 0;
        for (float[] o : openings) {
            piece(x, y, alongX, from, o[0], z, z + FLOOR, paint);
            if (o[2] > 0) piece(x, y, alongX, o[0], o[1], z, z + o[2], paint);
            piece(x, y, alongX, o[0], o[1], z + o[3], z + FLOOR, paint);
            from = o[1];
        }
        piece(x, y, alongX, from, length, z, z + FLOOR, paint);
    }

    private void piece(float x, float y, boolean alongX, float a, float b, float z0, float z1, int paint) {
        if (alongX) add(x + a, y, x + b, y + THICK, z0, z1, WALL, paint);
        else add(x, y + a, x + THICK, y + b, z0, z1, WALL, paint);
    }

    private void nature(int trees, int rocks) {
        for (int i = 0; i < trees + rocks; i++) {
            float x = 150 + random.nextFloat() * (size - 300), y = 150 + random.nextFloat() * (size - 300);
            boolean clear = true;
            for (Town t : towns) if (Math.abs(x - t.x) < t.radius + 100 && Math.abs(y - t.y) < t.radius + 100) clear = false;
            for (float[] r : roads) if (x > r[0] - 70 && x < r[2] + 70 && y > r[1] - 70 && y < r[3] + 70) clear = false;
            if (!clear || wet(x, y) || wet(x + 90, y) || wet(x - 90, y)) continue;
            if (i < trees) add(x - 18, y - 18, x + 18, y + 18, 0, 200 + random.nextInt(90), TRUNK, 0xFF6B4A2E);
            else {
                float r = 36 + random.nextInt(46);
                add(x - r, y - r, x + r, y + r * .7f, 0, 45 + random.nextInt(75), ROCK, 0xFF7C8088);
            }
        }
    }

    private void add(float x1, float y1, float x2, float y2, float z0, float z1, int kind, int paint) {
        if (x2 - x1 < 1 || y2 - y1 < 1 || z1 - z0 < 1) return;
        Box b = new Box();
        b.x1 = x1;
        b.y1 = y1;
        b.x2 = x2;
        b.y2 = y2;
        b.z0 = z0;
        b.z1 = z1;
        b.kind = kind;
        b.paint = paint;
        boxes.add(b);
        for (int i = cell(x1); i <= cell(x2); i++) {
            for (int j = cell(y1); j <= cell(y2); j++) {
                if (boxCells.get(j * across + i) == null) boxCells.set(j * across + i, new ArrayList<>());
                boxCells.get(j * across + i).add(b);
            }
        }
    }

    private void slab(float x1, float y1, float x2, float y2, float z0, float z1) {
        if (x2 - x1 < 1 || y2 - y1 < 1) return;
        Slab s = new Slab();
        s.x1 = x1;
        s.y1 = y1;
        s.x2 = x2;
        s.y2 = y2;
        s.z0 = z0;
        s.z1 = z1;
        slabs.add(s);
        for (int i = cell(x1); i <= cell(x2); i++) {
            for (int j = cell(y1); j <= cell(y2); j++) {
                if (slabCells.get(j * across + i) == null) slabCells.set(j * across + i, new ArrayList<>());
                slabCells.get(j * across + i).add(s);
            }
        }
    }

    static final int BUILT = 6;

    /** Cover put up during a match. */
    Box build(float x1, float y1, float x2, float y2, float z0, float z1) {
        add(x1, y1, x2, y2, z0, z1, BUILT, 0xFFA9793F);
        return boxes.get(boxes.size() - 1);
    }

    Slab ramp(float x1, float y1, float x2, float y2, float z0, float z1, int dir) {
        slab(x1, y1, x2, y2, z0, z1);
        Slab s = slabs.get(slabs.size() - 1);
        s.dir = dir;
        s.built = true;
        return s;
    }

    void remove(Box b, Slab s) {
        if (b != null) {
            boxes.remove(b);
            for (List<Box> here : boxCells) if (here != null) here.remove(b);
        }
        if (s != null) {
            slabs.remove(s);
            for (List<Slab> here : slabCells) if (here != null) here.remove(s);
        }
    }

    private int cell(float v) {
        return Math.max(0, Math.min(across - 1, (int) ((v + EDGE) / CELL)));
    }

    /** The height of whatever is underfoot, for someone whose feet are at z. */
    float floor(float x, float y, float z) {
        float best = 0;
        List<Slab> here = slabCells.get(cell(y) * across + cell(x));
        if (here == null) return 0;
        for (Slab s : here) {
            if (x < s.x1 || x > s.x2 || y < s.y1 || y > s.y2) continue;
            float h = s.height(x, y);
            if (h <= z + STEP && h > best) best = h;
        }
        return best;
    }

    /** Whether a round body of this radius and height would be inside something solid. */
    boolean blocked(float x, float y, float z, float radius, float tall) {
        for (int i = cell(x - radius); i <= cell(x + radius); i++) {
            for (int j = cell(y - radius); j <= cell(y + radius); j++) {
                List<Box> here = boxCells.get(j * across + i);
                if (here == null) continue;
                for (Box b : here) {
                    if (b.z1 <= z + STEP || b.z0 >= z + tall) continue;
                    float dx = x - Math.max(b.x1, Math.min(x, b.x2)), dy = y - Math.max(b.y1, Math.min(y, b.y2));
                    if (dx * dx + dy * dy < radius * radius) return true;
                }
            }
        }
        return false;
    }

    /** Moves a body out of anything solid; out[0], out[1] hold its position. */
    void push(float[] out, float z, float radius, float tall) {
        float x = out[0], y = out[1];
        for (int i = cell(x - radius); i <= cell(x + radius); i++) {
            for (int j = cell(y - radius); j <= cell(y + radius); j++) {
                List<Box> here = boxCells.get(j * across + i);
                if (here == null) continue;
                for (Box b : here) {
                    if (b.z1 <= z + STEP || b.z0 >= z + tall) continue;
                    float nx = Math.max(b.x1, Math.min(x, b.x2)), ny = Math.max(b.y1, Math.min(y, b.y2));
                    float dx = x - nx, dy = y - ny, d = dx * dx + dy * dy;
                    if (d >= radius * radius) continue;
                    if (d > .0001f) {
                        float by = radius / (float) Math.sqrt(d);
                        x = nx + dx * by;
                        y = ny + dy * by;
                    } else {
                        // Right inside: leave by the nearest side.
                        float l = x - b.x1, r = b.x2 - x, u = y - b.y1, v = b.y2 - y;
                        float least = Math.min(Math.min(l, r), Math.min(u, v));
                        if (least == l) x = b.x1 - radius;
                        else if (least == r) x = b.x2 + radius;
                        else if (least == u) y = b.y1 - radius;
                        else y = b.y2 + radius;
                    }
                }
            }
        }
        out[0] = x;
        out[1] = y;
    }

    /** How far along the line from a to b, from 0 to 1, the first solid thing is; 1 if nothing is. */
    float ray(float ax, float ay, float az, float bx, float by, float bz) {
        float dx = bx - ax, dy = by - ay, dz = bz - az, best = 1;
        stamp++;
        int parts = 1 + (int) (Math.max(Math.abs(dx), Math.abs(dy)) / (CELL * .5f));
        for (int p = 0; p < parts; p++) {
            // Every cell touched by this stretch of the line.
            float x0 = ax + dx * p / parts, y0 = ay + dy * p / parts;
            float x1 = ax + dx * (p + 1) / parts, y1 = ay + dy * (p + 1) / parts;
            for (int i = cell(Math.min(x0, x1)); i <= cell(Math.max(x0, x1)); i++) {
                for (int j = cell(Math.min(y0, y1)); j <= cell(Math.max(y0, y1)); j++) {
                    List<Box> here = boxCells.get(j * across + i);
                    if (here == null) continue;
                    for (Box b : here) {
                        if (b.stamp == stamp) continue;
                        b.stamp = stamp;
                        float near = 0, far = best;
                        if (dx != 0) {
                            float t0 = (b.x1 - ax) / dx, t1 = (b.x2 - ax) / dx;
                            near = Math.max(near, Math.min(t0, t1));
                            far = Math.min(far, Math.max(t0, t1));
                        } else if (ax < b.x1 || ax > b.x2) continue;
                        if (dy != 0) {
                            float t0 = (b.y1 - ay) / dy, t1 = (b.y2 - ay) / dy;
                            near = Math.max(near, Math.min(t0, t1));
                            far = Math.min(far, Math.max(t0, t1));
                        } else if (ay < b.y1 || ay > b.y2) continue;
                        if (dz != 0) {
                            float t0 = (b.z0 - az) / dz, t1 = (b.z1 - az) / dz;
                            near = Math.max(near, Math.min(t0, t1));
                            far = Math.min(far, Math.max(t0, t1));
                        } else if (az < b.z0 || az > b.z1) continue;
                        if (near <= far) best = near;
                    }
                }
            }
        }
        // Floors stop bullets and sight too.
        if (dz != 0) {
            for (int p = 0; p <= parts; p++) {
                List<Slab> here = slabCells.get(cell(ay + dy * p / parts) * across + cell(ax + dx * p / parts));
                if (here == null) continue;
                for (Slab s : here) {
                    if (s.z0 != s.z1) continue;
                    float t = (s.z0 - az) / dz;
                    if (t <= 0 || t >= best) continue;
                    float x = ax + dx * t, y = ay + dy * t;
                    if (x >= s.x1 && x <= s.x2 && y >= s.y1 && y <= s.y2) best = t;
                }
            }
        }
        return best;
    }

    House houseAt(float x, float y) {
        for (House h : houses) {
            if (x > h.x && x < h.x + h.w && y > h.y && y < h.y + h.d) return h;
        }
        return null;
    }
}
