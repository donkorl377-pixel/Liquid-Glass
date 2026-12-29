package com.liquid.launcher;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Draws Glass Strike. Scenery that never moves is baked into meshes, one per square of ground,
 * in detail close by and as plain blocks far off, so that the big maps stay smooth.
 */
class View3D {
    private static final float CHUNK = 1300;
    private static final int[] SKY = {0xFFE6CBA2, 0xFF27305A, 0xFFAFCBDA, 0xFF93C4EC, 0xFF9CCBF0, 0xFFEAC795, 0xFFA9D2F2, 0xFF9CCBF0, 0xFFA9C4E0};
    private static final int[] GROUND = {0xFFC6A366, 0xFF4A4E58, 0xFF4F7A3A, 0xFF6C8F42, 0xFF668C40, 0xFFC9A76C, 0xFF6E9350, 0xFF66893F, 0xFF70757F};
    private static final int[] TUFT = {0xFFB39252, 0xFF5E6470, 0xFF67964A, 0xFF86AA52, 0xFF7FA44E, 0xFFB7975A, 0xFF85AD5C, 0xFF7FA24E, 0xFF80858F};
    private static final int[] LEAVES = {0xFF7C8A3A, 0xFF2F5A40, 0xFF2C6432, 0xFF3C7A38, 0xFF37753A, 0xFF8A8F42, 0xFF38743C, 0xFF37753A, 0xFF38743C};
    private static final float[] NEAR = {2600, 3800, 5200}, FAR = {7500, 12000, 19000};

    final Scene scene = new Scene();
    int quality = 1;
    /** What the lobby is showing off: 0 the squad, 1 a face, 2 a back, 3 a parachute, 4 a ride. */
    int focus;
    /** Which vehicle stands in the lobby. */
    int showRide;
    /** The throw being aimed: 0 grenade, 1 molotov, or -1 for none. */
    int throwKind = -1;
    float throwYaw, throwPitch;
    private final float[] path = new float[3 * 100];
    /** Pressed so close that the player's own figure would fill the screen. */
    private boolean hideSelf;
    /** Where the camera is and the direction it faces. */
    float camX, camY, camZ, dirX = 1, dirY, dirZ;

    private static class Chunk {
        float x, y;
        final List<World.Box> boxes = new ArrayList<>();
        final List<World.Slab> slabs = new ArrayList<>();
        final List<World.House> houses = new ArrayList<>();
        final List<float[]> roads = new ArrayList<>();
        Scene.Mesh detail, far;
    }

    private final Map<Integer, Chunk> chunks = new HashMap<>();
    /** The island's shape, baked once. */
    private Scene.Mesh shore;
    private World built;

    /** The graphics surface was made anew, so every mesh must be too. */
    void create() {
        scene.create();
        chunks.clear();
        shore = null;
        built = null;
    }

    private Chunk chunk(float x, float y) {
        int i = (int) Math.floor(x / CHUNK), j = (int) Math.floor(y / CHUNK);
        Chunk c = chunks.get((j + 100) * 1000 + i + 100);
        if (c == null) {
            c = new Chunk();
            c.x = (i + .5f) * CHUNK;
            c.y = (j + .5f) * CHUNK;
            chunks.put((j + 100) * 1000 + i + 100, c);
        }
        return c;
    }

    private void sort(World w) {
        for (Chunk c : chunks.values()) {
            scene.free(c.detail);
            scene.free(c.far);
        }
        chunks.clear();
        built = w;
        for (World.Box b : w.boxes) if (b.kind != World.BUILT) chunk((b.x1 + b.x2) / 2, (b.y1 + b.y2) / 2).boxes.add(b);
        for (World.Slab s : w.slabs) if (!s.built) chunk((s.x1 + s.x2) / 2, (s.y1 + s.y2) / 2).slabs.add(s);
        for (World.House h : w.houses) chunk(h.x + h.w / 2, h.y + h.d / 2).houses.add(h);
        // Roads are cut into pieces so each square owns its own.
        for (float[] r : w.roads) {
            boolean wide = r[2] - r[0] > r[3] - r[1];
            float from = wide ? r[0] : r[1], to = wide ? r[2] : r[3];
            while (from < to - 1) {
                float end = Math.min(to, ((float) Math.floor(from / CHUNK) + 1) * CHUNK);
                float[] piece = wide ? new float[]{from, r[1], end, r[3]} : new float[]{r[0], from, r[2], end};
                chunk((piece[0] + piece[2]) / 2, (piece[1] + piece[3]) / 2).roads.add(piece);
                from = end;
            }
        }
        for (float x = CHUNK / 2; x < w.size; x += CHUNK) for (float y = CHUNK / 2; y < w.size; y += CHUNK) chunk(x, y);
    }

    private void block(float x1, float x2, float z0, float z1, float y1, float y2, int colour) {
        scene.put(Scene.BOX, (x1 + x2) / 2, (z0 + z1) / 2, (y1 + y2) / 2, x2 - x1, z1 - z0, y2 - y1, 0, colour);
    }

    private void detail(Chunk c, int map) {
        scene.record();
        for (float[] r : c.roads) {
            boolean wide = r[2] - r[0] > r[3] - r[1];
            // The two directions sit at slightly different heights so crossings do not flicker.
            float top = wide ? 2.2f : 1.6f;
            block(r[0], r[2], 0, top, r[1], r[3], map == World.DESERT || map == World.DUNES ? 0xFF8E7F66 : 0xFF55585F);
            float from = wide ? r[0] : r[1], to = wide ? r[2] : r[3], mid = wide ? (r[1] + r[3]) / 2 : (r[0] + r[2]) / 2;
            for (float a = from + 30; a + 60 < to; a += 150) {
                if (wide) block(a, a + 60, top, top + .8f, mid - 4, mid + 4, 0xFFE9E3C8);
                else block(mid - 4, mid + 4, top, top + .8f, a, a + 60, 0xFFE9E3C8);
            }
        }
        for (World.House h : c.houses) {
            // Floor boards, a doorstep, a porch roof, a parapet and a chimney.
            block(h.x, h.x + h.w, 0, 2.6f, h.y, h.y + h.d, 0xFF8C6E4C);
            float mid = h.x + h.w / 2, roof = h.floors * World.FLOOR;
            block(mid - 70, mid + 70, 0, 7, h.y + h.d, h.y + h.d + 40, 0xFF9C9C96);
            block(mid - 76, mid + 76, 134, 142, h.y + h.d, h.y + h.d + 48, 0xFF4B525F);
            int trim = 0xFF4B525F;
            block(h.x - 10, h.x + h.w + 10, roof, roof + 18, h.y - 10, h.y + 4, trim);
            block(h.x - 10, h.x + h.w + 10, roof, roof + 18, h.y + h.d - 4, h.y + h.d + 10, trim);
            block(h.x - 10, h.x + 4, roof, roof + 18, h.y, h.y + h.d, trim);
            block(h.x + h.w - 4, h.x + h.w + 10, roof, roof + 18, h.y, h.y + h.d, trim);
            block(h.x + h.w - 90, h.x + h.w - 54, roof, roof + 70, h.y + 40, h.y + 76, 0xFF9A5A48);
            for (int k = 0; k < h.floors; k++) {
                float z = k * World.FLOOR;
                block(h.x - 4, h.x + h.w + 4, z + World.FLOOR - 9, z + World.FLOOR, h.y - 4, h.y, 0xFFE9E5DA);
                block(h.x - 4, h.x + h.w + 4, z + World.FLOOR - 9, z + World.FLOOR, h.y + h.d, h.y + h.d + 4, 0xFFE9E5DA);
            }
            // A table and a shelf downstairs.
            block(h.x + h.w - 130, h.x + h.w - 60, 34, 42, h.y + h.d * .42f, h.y + h.d * .42f + 70, 0xFF6B4A2E);
            block(h.x + h.w - 122, h.x + h.w - 112, 0, 34, h.y + h.d * .42f + 6, h.y + h.d * .42f + 16, 0xFF6B4A2E);
            block(h.x + h.w - 78, h.x + h.w - 68, 0, 34, h.y + h.d * .42f + 54, h.y + h.d * .42f + 64, 0xFF6B4A2E);
        }
        for (World.Box b : c.boxes) {
            float x = (b.x1 + b.x2) / 2, y = (b.y1 + b.y2) / 2, w = b.x2 - b.x1, d = b.y2 - b.y1;
            int shade = ((int) b.x1 & 3) * 0x060606;
            if (b.kind == World.TRUNK) {
                float h = b.z1;
                scene.put(Scene.LOW_TUBE, x, h * .46f, y, w, h * .94f, d, 0, b.paint);
                scene.put(Scene.BALL, x, h * 1.02f, y, w * 3.2f, h * .5f, d * 3.2f, 0, LEAVES[map] + shade);
                scene.put(Scene.LOW_BALL, x + 14, h * 1.24f, y - 10, w * 2.3f, h * .4f, d * 2.3f, 0, LEAVES[map] + shade + 0x0C1408);
            } else if (b.kind == World.ROCK) {
                scene.put(Scene.LOW_BALL, x, b.z1 * .18f, y, w * 1.25f, b.z1 * 1.7f, d * 1.25f, 0, b.paint + shade);
                scene.put(Scene.LOW_BALL, x + w * .34f, b.z1 * .1f, y + d * .3f, w * .5f, b.z1, d * .5f, 0, 0xFF6C7078);
            } else if (b.kind == World.FENCE) {
                boolean wide = w > d;
                for (float a = 0; a <= (wide ? w : d); a += 36) {
                    if (wide) block(b.x1 + a - 4, b.x1 + a + 4, 0, b.z1, b.y1, b.y2, b.paint);
                    else block(b.x1, b.x2, 0, b.z1, b.y1 + a - 4, b.y1 + a + 4, b.paint);
                }
                block(b.x1, b.x2, b.z1 - 16, b.z1 - 8, b.y1 + 3, b.y2 - 3, b.paint);
                block(b.x1, b.x2, 14, 22, b.y1 + 3, b.y2 - 3, b.paint);
            } else if (b.kind == World.CRATE) {
                block(b.x1, b.x2, b.z0, b.z1, b.y1, b.y2, b.paint);
                block(b.x1 - 2, b.x2 + 2, b.z1 - 8, b.z1 + 1, b.y1 - 2, b.y2 + 2, 0xFF6E5430);
                block(b.x1 - 2, b.x2 + 2, 0, 8, b.y1 - 2, b.y2 + 2, 0xFF6E5430);
            } else {
                block(b.x1, b.x2, b.z0, b.z1, b.y1, b.y2, b.paint);
                float tall = b.z1 - b.z0;
                // A low piece is a window sill: give it a white ledge.
                if (tall <= 52) block(b.x1 - 4, b.x2 + 4, b.z1 - 6, b.z1, b.y1 - 4, b.y2 + 4, 0xFFF0EDE4);
            }
        }
        for (World.Slab s : c.slabs) {
            if (s.z0 == s.z1) {
                if (s.z0 > 0) block(s.x1, s.x2, s.z0 - 9, s.z0 + .4f, s.y1, s.y2, (int) (s.z0 / World.FLOOR) % 1 == 0 ? 0xFFA07E56 : 0xFFA07E56);
            } else {
                for (int i = 0; i < 10; i++) {
                    float low = s.y2 - (s.y2 - s.y1) * i / 10, high = s.y2 - (s.y2 - s.y1) * (i + 1) / 10;
                    float top = s.z0 + (s.z1 - s.z0) * (i + 1) / 10;
                    block(s.x1, s.x2, top - 22, top, high, low, i % 2 == 0 ? 0xFF7A5C3C : 0xFF8C6C48);
                }
            }
        }
        // Grass, stones and dry patches, in the same places on every phone.
        int seed = (int) (c.x * 7 + c.y * 13);
        float size = built.size;
        for (int i = 0; i < 46; i++) {
            seed = seed * 1103515245 + 12345;
            float x = c.x - CHUNK / 2 + ((seed >>> 8) % 1300);
            seed = seed * 1103515245 + 12345;
            float y = c.y - CHUNK / 2 + ((seed >>> 8) % 1300);
            if (x < 20 || y < 20 || x > size - 20 || y > size - 20 || built.houseAt(x, y) != null || built.wet(x, y)) continue;
            if (i % 9 == 0) scene.put(Scene.LOW_TUBE, x, .4f, y, 120 + i, .8f, 90 + i, 0, TUFT[map]);
            else if (map >= World.FOREST && map != World.DUNES) {
                scene.put(Scene.BOX, x - 3, 7, y, 2.5f, 15, 2.5f, 0, 15, TUFT[map]);
                scene.put(Scene.BOX, x + 3, 6, y + 2, 2.5f, 13, 2.5f, 0, -17, TUFT[map]);
                scene.put(Scene.BOX, x, 8, y - 2, 2.5f, 17, 2.5f, 14, TUFT[map]);
            } else scene.put(Scene.LOW_BALL, x, 2, y, 10 + i % 7, 8, 9 + i % 5, 0, TUFT[map]);
        }
        c.detail = scene.finish();
    }

    private void distant(Chunk c, int map) {
        scene.record();
        for (float[] r : c.roads) block(r[0], r[2], 0, r[2] - r[0] > r[3] - r[1] ? 4 : 3, r[1], r[3], 0xFF66666A);
        for (World.House h : c.houses) {
            block(h.x, h.x + h.w, 0, h.floors * World.FLOOR, h.y, h.y + h.d, h.paint);
            block(h.x - 10, h.x + h.w + 10, h.floors * World.FLOOR, h.floors * World.FLOOR + 16, h.y - 10, h.y + h.d + 10, 0xFF4B525F);
        }
        for (World.Box b : c.boxes) {
            if (b.kind == World.TRUNK) {
                scene.put(Scene.LOW_BALL, (b.x1 + b.x2) / 2, b.z1 * .96f, (b.y1 + b.y2) / 2, 120, b.z1 * .8f, 120, 0, LEAVES[map]);
            } else if (b.kind == World.ROCK) {
                block(b.x1, b.x2, 0, b.z1 * .8f, b.y1, b.y2, b.paint);
            }
        }
        c.far = scene.finish();
    }

    /** Sand and then grass, row by row, wherever the map is not water. */
    private void coast(World w) {
        scene.record();
        float cell = World.WET;
        int across = w.waterAcross;
        for (int j = 0; j < across; j++) {
            float y = (j + .5f) * cell;
            int from = -1;
            for (int i = 0; i <= across; i++) {
                boolean land = i < across && !w.wet((i + .5f) * cell, y);
                if (land && from < 0) from = i;
                if (!land && from >= 0) {
                    float x1 = from * cell, x2 = i * cell;
                    block(x1 - 90, x2 + 90, -48, -4 - (j & 1), j * cell - 60, (j + 1) * cell + 60, 0xFFD2BC8A);
                    block(x1, x2, -12, 0, j * cell, (j + 1) * cell, GROUND[w.map]);
                    from = -1;
                }
            }
        }
        shore = scene.finish();
    }

    private void boat(Arena.Vehicle v) {
        scene.stand(v.x, v.z, v.y, 90 - (float) Math.toDegrees(v.yaw));
        int hull = 0xFFF2F4F7, deck = 0xFF8C6E4C;
        scene.put(Scene.BOX, 0, 14, -15, 100, 36, 180, 0, hull);
        scene.put(Scene.BOX, 0, 14, 90, 70, 36, 70, 0, 45, hull);
        scene.put(Scene.BOX, 0, 14, 82, 82, 34, 30, 0, hull);
        scene.put(Scene.BOX, 0, 0, -10, 104, 10, 196, 0, 0xFF2462C9);
        scene.put(Scene.BOX, 0, 33, -15, 80, 4, 170, 0, deck);
        scene.put(Scene.BOX, 0, 46, 36, 70, 24, 10, -20, 0xFF27466B);
        scene.put(Scene.BOX, 0, 40, -60, 70, 10, 24, 0, 0xFF4B525F);
        scene.put(Scene.BOX, 0, 40, -118, 26, 34, 24, 0, 0xFF1D2026);
        if (Math.abs(v.speed) > 120) {
            for (int i = 1; i <= 5; i++) {
                scene.put(Scene.BOX, -30 - i * 16, -4, -100 - i * 55, 20, 3, 40, 0, 0xAAFFFFFF);
                scene.put(Scene.BOX, 30 + i * 16, -4, -100 - i * 55, 20, 3, 40, 0, 0xAAFFFFFF);
            }
        }
    }

    /** Bakes what is missing near the camera and draws every square in sight. */
    private void scenery(World w) {
        float near = NEAR[quality], far = FAR[quality];
        int fresh = 0, plain = 0;
        for (Chunk c : chunks.values()) {
            float dx = c.x - camX, dy = c.y - camY, d = (float) Math.sqrt(dx * dx + dy * dy);
            if (c.detail != null && d > near + 1600) {
                scene.free(c.detail);
                c.detail = null;
            }
            if (d > far) continue;
            // Squares wholly behind the camera are skipped.
            if (d > 1500 && dx * dirX + dy * dirY < -.25f * d) continue;
            if (d < near && camZ < 1500) {
                if (c.detail == null && fresh < (d < 1400 ? 4 : 1)) {
                    fresh++;
                    detail(c, w.map);
                }
                if (c.detail != null) {
                    scene.draw(c.detail);
                    continue;
                }
            }
            if (c.far == null && plain < 6) {
                plain++;
                distant(c, w.map);
            }
            scene.draw(c.far);
        }
    }

    // ---- A match ----

    /** Places the camera and clears the screen. */
    void camera(Arena a, float aspect, float yaw, float pitch, boolean scoped, int emote) {
        Arena.Fighter you = a.you;
        float cp = (float) Math.cos(pitch), sp = (float) Math.sin(pitch);
        float cos = (float) Math.cos(yaw), sin = (float) Math.sin(yaw);
        float fov = 62;
        float eyeZ = you.z + Arena.eye(you);
        float[] eye = {you.x, you.y};
        Arena.peek(you, eye);
        dirX = cos * cp;
        dirY = sin * cp;
        dirZ = sp;
        hideSelf = false;
        // Where the line to the camera starts must itself be in the open: not leaning into a wall
        // and not with the head poking through a floor.
        float sx = eye[0], sy = eye[1], sz = eyeZ;
        boolean indoors = you.air != Arena.PLANE;
        if (indoors && a.world.solidNear(sx, sy, sz, 18)) {
            sx = you.x;
            sy = you.y;
            for (int i = 0; i < 12 && a.world.solidNear(sx, sy, sz, 18); i++) sz -= 6;
        }
        if (scoped && you.air == Arena.GROUND && you.vehicle == null) {
            // Looking down the sight.
            float ahead = 22;
            while (ahead > 0 && a.world.solidNear(sx + cos * ahead, sy + sin * ahead, sz + 2, 14)) ahead -= 6;
            camX = sx + cos * ahead;
            camY = sy + sin * ahead;
            camZ = sz + 2;
            fov = (float) Math.toDegrees(2 * Math.atan(Math.tan(Math.toRadians(31)) / Arena.zoom(you)));
        } else {
            float back = 185, shoulder = 40, up = 26;
            if (you.air == Arena.PLANE) {
                back = 800;
                shoulder = 0;
                up = 160;
            } else if (you.air != Arena.GROUND) {
                back = 320;
                shoulder = 0;
                up = 80;
            } else if (you.vehicle != null) {
                back = you.vehicle.heli ? 560 : 370;
                shoulder = 0;
                up = you.vehicle.heli ? 130 : 80;
            }
            if (you.air == Arena.GROUND && you.vehicle == null && a.world.houseAt(you.x, you.y) != null) {
                back = 105;
                shoulder = 28;
                up = 16;
            }
            if (emote >= 0) {
                dirX = -dirX;
                dirY = -dirY;
                shoulder = 0;
            }
            float tx = eye[0] - dirX * back - sin * shoulder, ty = eye[1] - dirY * back + cos * shoulder;
            float tz = eyeZ + up - dirZ * back;
            // Never put the camera inside a wall or a floor: walk out from the head until just before one.
            float t = 1;
            if (indoors) {
                float far = (float) Math.sqrt((tx - sx) * (tx - sx) + (ty - sy) * (ty - sy) + (tz - sz) * (tz - sz));
                int steps = 1 + (int) (far / 9);
                t = 0;
                for (int i = 1; i <= steps; i++) {
                    float k = i / (float) steps;
                    if (a.world.solidNear(sx + (tx - sx) * k, sy + (ty - sy) * k, sz + (tz - sz) * k, 18)) break;
                    t = k;
                }
                hideSelf = t * far < 40 && you.air == Arena.GROUND && you.vehicle == null;
            }
            camX = indoors ? sx + (tx - sx) * t : tx;
            camY = indoors ? sy + (ty - sy) * t : ty;
            camZ = Math.max(8, indoors ? sz + (tz - sz) * t : tz);
        }
        scene.near = camZ > 600 ? 50 : 12;
        scene.far = FAR[quality] + 9000 + camZ;
        scene.hazeFrom = NEAR[quality] * .7f + camZ;
        scene.hazeOver = FAR[quality] * .9f;
        scene.begin(aspect, fov, camX, camZ, camY, camX + dirX * 1000, camZ + dirZ * 1000, camY + dirY * 1000,
                SKY[a.map]);
    }

    void match(Arena a, float dt, float clock, boolean scoped, int emote, float yaw) {
        World w = a.world;
        if (built != w) {
            sort(w);
            scene.free(shore);
            shore = null;
        }
        int map = a.map;
        scene.glow(false);
        float size = w.size, half = size / 2;
        // Sea all round, the land, and the waiting island.
        scene.stand(0, 0, 0, 0);
        boolean isle = map == World.ISLAND;
        // On the island the sea is at ground level, just under the land.
        scene.put(Scene.BOX, half, isle ? -26 : -60, half, size * 3, 20, size * 3, 0, map == 1 ? 0xFF1C2C48 : 0xFF3C77A8);
        if (isle) {
            if (shore == null) coast(w);
            scene.draw(shore);
        } else {
            scene.put(Scene.BOX, half, -26, half, size + 160, 48, size + 160, 0, 0xFFD2BC8A);
            scene.put(Scene.BOX, half, -6, half, size, 12, size, 0, GROUND[map]);
        }
        if (a.phase == Arena.WAITING) {
            scene.put(Scene.TUBE, World.ISLE, -26, World.ISLE, World.ISLE_R * 2 + 160, 48, World.ISLE_R * 2 + 160, 0, 0xFFD2BC8A);
            scene.put(Scene.TUBE, World.ISLE, -6, World.ISLE, World.ISLE_R * 2, 12.6f, World.ISLE_R * 2, 0, GROUND[map]);
        }
        // Far hills and clouds.
        for (int i = 0; i < 14; i++) {
            double turn = i * Math.PI / 7;
            float x = half + (float) Math.cos(turn) * size * .92f, y = half + (float) Math.sin(turn) * size * .92f;
            if (Arena.dist(x, y, World.ISLE, World.ISLE) > size * .17f + 1600)
                scene.put(Scene.BALL, x, -200, y, size * .34f, 900 + i % 3 * 420, size * .34f, 0, map == 0 || map == 5 ? 0xFFB99160 : 0xFF577C48);
            if (map != 1) {
                float cx = half + (float) Math.cos(turn + .3) * size * .55f, cy = half + (float) Math.sin(turn + .3) * size * .55f;
                scene.put(Scene.LOW_BALL, cx, 6500 + i % 4 * 500, cy, 1500, 250, 900, 0, 0xFFF6F9FF);
            }
        }
        scenery(w);

        for (int i = 0; i < a.vehicles.size(); i++) {
            Arena.Vehicle v = a.vehicles.get(i);
            if (!sighted(v.x, v.y, FAR[quality] * .6f)) continue;
            // Never draw a vehicle from the inside.
            float cx = v.x - camX, cy = v.y - camY, room = v.heli ? 120 : v.kind == Arena.BIKE ? 40 : v.kind == Arena.TRUCK ? 100 : 75;
            if (a.you.vehicle != v && cx * cx + cy * cy < room * room && camZ < v.z + (v.heli ? 170 : 105)) continue;
            if (v.seats[0] != null && v.seats[0].style != null) v.paint = v.seats[0].style[Shop.RIDE - Shop.FACE];
            if (v.health < Arena.maxHealth(v) * .4f) smoking(v, clock);
            if (v.heli) helicopter(v);
            else if (v.boat) boat(v);
            else {
                int[] finish = Shop.of(v.paint, Shop.RIDE).value;
                int paint = finish[0] != 0 ? finish[0] : new int[]{0xFFD9651F, 0xFF2462C9, 0xFF2E7D52, 0xFFB03038}[i % 4];
                if (v.health <= 0) paint = 0xFF26221F;
                if (v.kind == Arena.JEEP) jeep(v, v.health <= 0 || finish[0] != 0 ? paint : 0xFF55603F, finish[1]);
                else if (v.kind == Arena.TRUCK) truck(v, v.health <= 0 || finish[0] != 0 ? paint : 0xFF3F6B8E);
                else if (v.kind == Arena.ATV) atv(a, v, paint);
                else if (v.kind == Arena.BIKE) bike(a, v, finish[0] != 0 ? paint : 0xFF2B2E35, finish[1]);
                else car(v, paint);
                continue;
            }
        }
        for (Arena.Fighter f : a.fighters) {
            if (f.health > 0 && !(f.you && scoped) && a.hidden(f) && sighted(f.x, f.y, 3000)) grass(f.x, f.y);
        }
        builds(a);
        pings(a, clock);
        items(a, clock);
        towers(a, clock);
        fighters(a, dt, clock, scoped, emote, yaw);
        if (a.flying) plane(a, clock);
        explosives(a, clock);

        scene.glow(true);
        for (Arena.Bullet b : a.bullets) {
            float speed = (float) Math.sqrt(b.vx * b.vx + b.vy * b.vy + b.vz * b.vz);
            if (speed < 1 || !sighted(b.x, b.y, 5000)) continue;
            scene.stand(b.x, b.z, b.y, 90 - (float) Math.toDegrees(Math.atan2(b.vy, b.vx)));
            float tilt = -(float) Math.toDegrees(Math.asin(b.vz / speed));
            float wide = b.fx > 0 ? 3.4f : 1.8f;
            scene.put(Scene.BOX, 0, 0, -30, wide, wide, 60, tilt, b.fx == 1 ? 0xFF8FE9FF : b.fx == 2 ? 0xFFFF6A00 : 0xFFFFE27A);
        }
        // The closing circle, a wall of blue light where it is near.
        if (a.phase == Arena.PLAY && a.zone < size * .72f) {
            scene.stand(0, 0, 0, 0);
            int posts = (int) Math.min(900, Math.max(48, a.zone * 6.283f / 150));
            for (int i = 0; i < posts; i++) {
                double turn = i * Math.PI * 2 / posts;
                float x = a.zoneX + (float) Math.cos(turn) * a.zone, y = a.zoneY + (float) Math.sin(turn) * a.zone;
                if (!sighted(x, y, 4500)) continue;
                scene.put(Scene.BOX, x, 260, y, 9, 520, 9, 0, 0x665AC8FA);
                scene.put(Scene.BOX, x, 6, y, 40, 10, 40, 0, 0x995AC8FA);
            }
        }
        scene.glow(false);
    }

    /** Grenades in the air, burning ground, blasts and the line a throw will follow. */
    private void explosives(Arena a, float clock) {
        for (Arena.Nade n : a.nades) {
            if (!sighted(n.x, n.y, 5000)) continue;
            scene.stand(n.x, n.z, n.y, clock * 500 % 360);
            grenade(n.kind, 3, clock);
        }
        for (Arena.Smoke s : a.smokes) {
            if (!sighted(s.x, s.y, 8000)) continue;
            float r = s.radius();
            scene.stand(s.x, s.z, s.y, clock * 6 % 360);
            for (int i = 0; i < 26; i++) {
                float way = i * 2.4f, out = r * .75f * (float) Math.sqrt((i + .5f) / 26), size = r * (.7f + i % 3 * .12f);
                scene.put(Scene.LOW_BALL, (float) Math.cos(way) * out, 40 + i % 4 * r * .16f, (float) Math.sin(way) * out,
                        size, size * .8f, size, 0, i % 2 == 0 ? 0xFFB9BEC6 : 0xFFA7ADB6);
            }
        }
        scene.glow(true);
        for (Arena.Blaze b : a.blazes) {
            if (!sighted(b.x, b.y, 6000)) continue;
            scene.stand(b.x, b.z, b.y, 0);
            float dying = Math.min(1, b.left / 1.5f);
            scene.put(Scene.TUBE, 0, 3.5f, 0, Arena.FIRE_RADIUS * 1.8f, 1, Arena.FIRE_RADIUS * 1.8f, 0, 0x66FF5A1F);
            for (int i = 0; i < 22; i++) {
                float t = (clock * 1.7f + i * .37f) % 1, r = (i * 37 % 100) / 100f * Arena.FIRE_RADIUS * .85f;
                float x = (float) Math.cos(i * 2.4f) * r, z = (float) Math.sin(i * 2.4f) * r;
                float size = (34 - t * 26) * dying;
                scene.put(Scene.LOW_BALL, x, 8 + t * 70 * dying, z, size, size * 1.7f, size, 0,
                        i % 3 == 0 ? 0xDDFFD23F : 0xCCFF6A1A);
            }
        }
        for (Arena.Boom b : a.booms) {
            float t = Math.min(1, b.age / .7f), size = 80 + Arena.BLAST * 1.3f * (float) Math.sqrt(t);
            int fade = (int) (220 * (1 - t));
            scene.stand(b.x, b.z, b.y, 0);
            scene.put(Scene.BALL, 0, 30, 0, size, size * .7f, size, 0, fade << 24 | 0xFF8A20);
            scene.put(Scene.BALL, 0, 40, 0, size * .5f, size * .45f, size * .5f, 0, fade << 24 | 0xFFE27A);
            for (int i = 0; i < 14; i++) {
                float way = i * .449f, out = size * .75f;
                scene.put(Scene.BOX, (float) Math.cos(way) * out, 20 + t * 220 * (1 - t) * (1 + i % 3),
                        (float) Math.sin(way) * out, 9, 9, 9, t * 500, fade << 24 | 0x3A3530);
            }
        }
        if (throwKind >= 0 && a.you.nades[throwKind] > 0) {
            int n = a.trajectory(a.you, throwKind, throwYaw, throwPitch, path);
            int colour = throwKind == 1 ? 0xFFFF9A3C : 0xFFFFFFFF;
            for (int i = 0; i + 1 < n; i++) {
                float ax = path[i * 3], ay = path[i * 3 + 1], az = path[i * 3 + 2];
                float dx = path[i * 3 + 3] - ax, dy = path[i * 3 + 4] - ay, dz = path[i * 3 + 5] - az;
                float long3 = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (long3 < 1) continue;
                scene.stand(ax + dx / 2, az + dz / 2, ay + dy / 2, 90 - (float) Math.toDegrees(Math.atan2(dy, dx)));
                scene.put(Scene.BOX, 0, 0, 0, 2.4f, 2.4f, long3 * .8f, -(float) Math.toDegrees(Math.asin(dz / long3)), colour);
            }
            if (n > 0) {
                // A ring where it will land, as wide as what it will catch.
                float reach = throwKind == 0 ? Arena.BLAST * .6f : throwKind == 1 ? Arena.FIRE_RADIUS : 260;
                scene.stand(path[n * 3 - 3], path[n * 3 - 1], path[n * 3 - 2], 0);
                for (int i = 0; i < 28; i++) {
                    float way = i * .2244f;
                    scene.put(Scene.BOX, (float) Math.cos(way) * reach, 4, (float) Math.sin(way) * reach, 9, 3, 9, 0,
                            throwKind == 0 ? 0xFFFF453A : throwKind == 1 ? 0xFFFF9A3C : 0xFFD5DAE2);
                }
                scene.put(Scene.LOW_BALL, 0, 6, 0, 14, 14, 14, 0, colour);
            }
        }
        scene.glow(false);
    }

    private void grenade(int kind, float lift, float clock) {
        if (kind == 2) {
            scene.put(Scene.TUBE, 0, 11 + lift, 0, 11, 20, 11, 0, 0xFF8A9099);
            scene.put(Scene.BOX, 0, 23 + lift, 0, 6, 5, 6, 0, 0xFFC9CDD4);
        } else if (kind == 0) {
            scene.put(Scene.BALL, 0, 7 + lift, 0, 14, 16, 14, 0, 0xFF4A5A38);
            scene.put(Scene.BOX, 0, 17 + lift, 0, 6, 5, 6, 0, 0xFFC9CDD4);
        } else {
            scene.put(Scene.TUBE, 0, 9 + lift, 0, 11, 18, 11, 0, 0xFF3E7D4C);
            scene.put(Scene.TUBE, 0, 22 + lift, 0, 5, 9, 5, 0, 0xFF3E7D4C);
            scene.put(Scene.BOX, 0, 29 + lift, 0, 4, 8, 4, 0, 0xFFE8E0CC);
            scene.put(Scene.LOW_BALL, 0, 34 + lift, 0, 7, 9 + (float) Math.sin(clock * 20) * 2, 7, 0, 0xFFFF9A2A);
        }
    }

    /** Close enough to matter and not behind the camera. */
    private boolean sighted(float x, float y, float range) {
        float dx = x - camX, dy = y - camY, d2 = dx * dx + dy * dy;
        return d2 < range * range && (d2 < 500 * 500 || dx * dirX + dy * dirY > 0 || Math.abs(dirZ) > .7f);
    }

    private void items(Arena a, float clock) {
        for (Arena.Loot l : a.loot) {
            if (!sighted(l.x, l.y, 1500) || Math.abs(l.z + 10 - camZ) > 700) continue;
            scene.stand(l.x, l.z, l.y, (l.id * 47) % 360);
            item(l.code, 0);
        }
        for (Arena.Crate c : a.crates) {
            if (!sighted(c.x, c.y, c.supply ? 9000 : 2000)) continue;
            scene.stand(c.x, c.z, c.y, 20);
            if (c.supply) {
                scene.put(Scene.BOX, 0, 30, 0, 70, 60, 70, 0, 0xFFC8242B);
                scene.put(Scene.BOX, 0, 30, 0, 72, 10, 72, 0, 0xFFF2F4F7);
                for (int puff = 0; puff < 9; puff++) {
                    float t = (clock * .3f + puff / 9f) % 1;
                    scene.put(Scene.LOW_BALL, (float) Math.sin(puff * 2.4f) * 40 * t, 90 + t * 700,
                            (float) Math.cos(puff * 1.7f) * 40 * t, 30 + t * 90, 30 + t * 90, 30 + t * 90,
                            0, (int) (210 * (1 - t)) << 24 | 0xE5322B);
                }
            } else {
                scene.put(Scene.BOX, 0, 13, 0, 58, 26, 38, 0, 0xFF8A6A44);
                scene.put(Scene.BOX, 0, 28, 0, 62, 5, 42, 0, 0xFF5E4628);
            }
        }
    }

    /** A thing lying on the floor. */
    private void item(int code, float lift) {
        if (code >= Arena.PISTOL && code <= Arena.LMG) {
            Figure.weapon(scene, code, 0, 7 + lift, -6, 0xFF2B2E35);
        } else if (code >= Arena.AMMO && code < Arena.AMMO + 4) {
            int[] paint = {0xFFD9B13B, 0xFF3E8E4E, 0xFF9A5B33, 0xFFC0392B};
            scene.put(Scene.BOX, 0, 9, 0, 22, 17, 16, 0, paint[code - Arena.AMMO]);
        } else if (code == Arena.BANDAGE) {
            scene.put(Scene.LOW_TUBE, 0, 8, 0, 18, 16, 18, 0, 0xFFF1EBDD);
        } else if (code == Arena.FIRSTAID) {
            scene.put(Scene.BOX, 0, 10, 0, 30, 18, 24, 0, 0xFFF2F4F7);
            scene.put(Scene.BOX, 0, 20, 0, 6, 2, 18, 0, 0xFFE5322B);
            scene.put(Scene.BOX, 0, 20, 0, 18, 2.2f, 6, 0, 0xFFE5322B);
        } else if (code == Arena.DRINK) {
            scene.put(Scene.LOW_TUBE, 0, 13, 0, 13, 26, 13, 0, 0xFF2F6BD8);
        } else if (code == Arena.PILLS) {
            scene.put(Scene.LOW_TUBE, 0, 10, 0, 14, 20, 14, 0, 0xFFE8892B);
        } else if (code >= Arena.SCOPE && code < Arena.SCOPE + 5) {
            scene.put(Scene.TUBE, 0, 9, 0, 12, 30, 12, 90, 0xFF17181D);
            scene.put(Scene.BOX, 0, 3, 0, 8, 6, 14, 0, 0xFF2B2E35);
        } else if (code >= Arena.VEST && code < Arena.VEST + 2) {
            scene.put(Scene.BOX, 0, 8, 0, 34, 14, 40, 0, code == Arena.VEST ? 0xFF5C6B4A : 0xFF2E3440);
        } else if (code >= Arena.GRENADE && code <= Arena.SMOKE) {
            grenade(code - Arena.GRENADE, lift, 0);
        } else if (code == Arena.REPAIR) {
            scene.put(Scene.BOX, 0, 11, 0, 30, 20, 20, 0, 0xFFD9463A);
            scene.put(Scene.BOX, 0, 24, 0, 16, 4, 4, 0, 0xFF2B2E35);
        } else if (code == Arena.WOOD) {
            for (int i = 0; i < 3; i++) scene.put(Scene.BOX, 0, 5 + i * 7, (i - 1) * 3, 44, 6, 14, 0, i == 1 ? 0xFF8C6234 : 0xFFA9793F);
        } else if (code == Arena.GRIP) {
            scene.put(Scene.BOX, 0, 8, 0, 8, 16, 8, 15, 0xFF2B2E35);
            scene.put(Scene.BOX, 0, 17, 0, 10, 5, 22, 0, 0xFF6A7078);
        } else if (code == Arena.EXTMAG) {
            scene.put(Scene.BOX, 0, 13, 0, 10, 26, 14, 12, 0xFF3A3F4A);
        } else {
            scene.put(Scene.BALL, 0, 8, 0, 26, 22, 28, 0, code == Arena.HELMET ? 0xFF5C6B4A : 0xFF2E3440);
        }
    }

    private void fighters(Arena a, float dt, float clock, boolean scoped, int emote, float yaw) {
        float zoom = scoped ? Arena.zoom(a.you) : 1;
        for (Arena.Fighter f : a.fighters) {
            float moved = Math.abs(f.x - f.lastX) + Math.abs(f.y - f.lastY);
            f.lastX = f.x;
            f.lastY = f.y;
            if (moved > .2f) f.walk += dt * (f.sprint ? 14 : 11);
            float swing = moved > .2f && f.stance != Arena.PRONE && f.slide <= 0 ? (float) Math.sin(f.walk) * (f.sprint ? 44 : 30) : 0;
            if (f.air == Arena.PLANE || f.vehicle != null || f.health <= 0) continue;
            if (f.you && (scoped || hideSelf)) continue;
            if (!f.you && !sighted(f.x, f.y, 9000 * zoom)) continue;
            // Someone the camera is standing inside would fill the whole screen.
            float cx = f.x - camX, cy = f.y - camY;
            if (!f.you && cx * cx + cy * cy < 42 * 42 && camZ > f.z - 10 && camZ < f.z + Arena.tall(f.stance) + 22) continue;
            boolean swim = a.swimming(f);
            Shop.Item outfit = Shop.of(f.outfit, Shop.OUTFIT);
            float away = Arena.dist(f.x, f.y, camX, camY) / zoom;
            int act = f.you ? emote : Math.max(-1, Math.min(12, f.emote));
            float jump = act == 2 ? Math.abs((float) Math.sin(clock * 6)) * 14
                    : act == 3 ? Math.abs((float) Math.sin(clock * 8)) * 6
                    : act == 12 ? Math.abs((float) Math.sin(clock * 5)) * 24 : 0;
            float face = f.you && act < 0 ? yaw : f.yaw;
            scene.stand(f.x, f.z + jump - (swim ? 66 : 0), f.y, 90 - (float) Math.toDegrees(face));
            if (away > (quality == 0 ? 1500 : quality == 1 ? 2400 : 3400)) {
                // Too far to make out: a simple shape.
                float tall = Arena.tall(f.stance);
                scene.put(Scene.BOX, 0, tall * .4f, 0, 26, tall * .8f, 18, 0, outfit.value[0]);
                scene.put(Scene.BOX, 0, tall * .9f, 0, 22, 22, 22, 0, 0xFFD9A585);
                continue;
            }
            int metal = Shop.ITEMS[Math.max(9, Math.min(14, f.skin))].value[0];
            dress(f.style);
            if (f.air != Arena.GROUND) {
                if (f.air == Arena.CHUTE) {
                    canopy(Shop.of(f.style == null ? -1 : f.style[Shop.CHUTE - Shop.FACE], Shop.CHUTE).value);
                } else scene.tip(60, 75, 0);
            }
            if (f.slide > 0) scene.tip(10, -35, 0);
            Figure.draw(scene, f.look, outfit.value, metal, f.gun(), swing, f.hurt > 0, act, clock, f.stance, f.lean,
                    f.slot == 0 ? 0 : f.guns[0], f.slot == 1 ? 0 : f.guns[1]);
            boolean capped = Figure.wear[2] != null && Figure.wear[2][0] >= 0;
            dress(null);
            // Armour shows on the body.
            if (f.vest > 0 && f.stance == Arena.STAND) scene.put(Scene.BOX, 0, 67, 0, 33, 22, 20.5f, 0, 0xFF3A4236);
            if (f.helmet > 0 && f.stance == Arena.STAND && !capped) scene.put(Scene.BOX, 0, 110, -1, 31, 9, 29, 0, 0xFF47523C);
            if (f.team == a.you.team && !f.you && f.air == Arena.GROUND) {
                scene.stand(f.x, f.z, f.y, clock * 90);
                scene.glow(true);
                scene.put(Scene.BOX, 0, 150, 0, 9, 9, 9, 45, 45, 0xFF30D158);
                scene.glow(false);
            }
            // A soft shadow.
            if (f.air == Arena.GROUND && !swim) {
                scene.stand(f.x, f.z, f.y, 0);
                scene.put(Scene.TUBE, 0, 3, 0, 48, 1, 48, 0, 0x44000000);
            }
        }
    }

    private void builds(Arena a) {
        for (Arena.Build b : a.builds) {
            if (!sighted(b.x, b.y, 7000)) continue;
            scene.stand(b.x, b.z, b.y, 90 - b.dir * 90);
            // Facing +z from here: planks across for walls, a stepped slope for ramps.
            if (b.kind == Arena.Build.RAMP) {
                for (int i = 0; i < 8; i++) {
                    float top = 125f * (i + 1) / 8;
                    scene.put(Scene.BOX, 0, top - 8, -80 + 20 * i + 10, 160, 16, 20, 0, i % 2 == 0 ? 0xFF8C6234 : 0xFFA9793F);
                }
                for (int side = -1; side <= 1; side += 2) scene.put(Scene.BOX, side * 74, 52, 72, 12, 104, 12, 0, 0xFF6E4C28);
            } else {
                int planks = b.kind == Arena.Build.LOW ? 2 : 5;
                float each = (b.kind == Arena.Build.LOW ? 58f : 130f) / planks;
                for (int i = 0; i < planks; i++) {
                    scene.put(Scene.BOX, 0, each * (i + .5f), 0, 170, each - 2, 14, 0, i % 2 == 0 ? 0xFF8C6234 : 0xFFA9793F);
                }
                for (int side = -1; side <= 1; side += 2) scene.put(Scene.BOX, side * 70, each * planks / 2, 0, 12, each * planks, 18, 0, 0xFF6E4C28);
            }
        }
    }

    private void pings(Arena a, float clock) {
        int[] colours = {0xAAFF453A, 0xAAFFD34E, 0xAA30D158, 0xAAFF9F0A};
        scene.glow(true);
        for (Arena.Ping p : a.pings) {
            if (p.team != a.you.team) continue;
            scene.stand(p.x, p.z, p.y, clock * 90 % 360);
            scene.put(Scene.BOX, 0, 200, 0, 7, 400, 7, 0, colours[p.kind & 3]);
            scene.put(Scene.BOX, 0, 420 + (float) Math.sin(clock * 5) * 14, 0, 30, 30, 30, 45, colours[p.kind & 3] | 0xFF000000);
        }
        // Green crosses rise over anyone being helped up.
        for (Arena.Fighter f : a.fighters) {
            if (!f.knocked || f.health <= 0 || !sighted(f.x, f.y, 3000)) continue;
            boolean helped = false;
            for (Arena.Fighter o : a.fighters) {
                if (o.team == f.team && o.reviving != null && Arena.dist(o.x, o.y, f.x, f.y) < 180) helped = true;
            }
            scene.stand(f.x, f.z, f.y, 0);
            float rise = helped ? clock * 1.2f % 1 * 60 : 0;
            int colour = helped ? 0xEE30D158 : 0xEEFF453A;
            scene.put(Scene.BOX, 0, 70 + rise, 0, 8, 28, 8, 0, colour);
            scene.put(Scene.BOX, 0, 70 + rise, 0, 28, 8, 8, 0, colour);
        }
        scene.glow(false);
    }

    /** Tufts round someone lying low. */
    private void grass(float x, float y) {
        scene.stand(x, 0, y, 0);
        for (int i = 0; i < 46; i++) {
            float way = i * 2.4f, out = 14 + i * 37 % 80, tall = 20 + i * 13 % 18;
            scene.put(Scene.BOX, (float) Math.cos(way) * out, tall / 2, (float) Math.sin(way) * out, 2.6f, tall, 2.6f,
                    i * 29 % 30 - 15, i % 3 == 0 ? 0xFF7FA04A : 0xFF5F8A3A);
        }
    }

    private void smoking(Arena.Vehicle v, float clock) {
        scene.stand(v.x, v.z, v.y, 0);
        for (int i = 0; i < 6; i++) {
            float t = (clock * .8f + i / 6f) % 1, size = 16 + t * 46;
            scene.put(Scene.LOW_BALL, (float) Math.sin(i * 2.1f) * 16, 90 + t * 170, (float) Math.cos(i * 2.1f) * 16,
                    size, size, size, 0, v.health <= 0 ? 0xFF2A2A2C : 0xFF77797F);
        }
    }

    private void truck(Arena.Vehicle v, int paint) {
        scene.stand(v.x, v.z, v.y, 90 - (float) Math.toDegrees(v.yaw));
        int dark = 0xFF1D2026;
        scene.put(Scene.TUBE, 0, 2, 0, 160, 1, 250, 0, 0x44000000);
        scene.put(Scene.BOX, 0, 50, -10, 104, 18, 236, 0, dark);
        scene.put(Scene.BOX, 0, 96, 66, 108, 76, 82, 0, paint);
        scene.put(Scene.BOX, 0, 112, 108, 90, 30, 3, 0, 0xFF2B3A4A);
        scene.put(Scene.BOX, 0, 66, -62, 106, 8, 134, 0, paint);
        for (int side = -1; side <= 1; side += 2) {
            scene.put(Scene.BOX, side * 52, 88, -62, 6, 42, 134, 0, paint);
            scene.put(Scene.BOX, side * 36, 70, 108, 18, 12, 3, 0, 0xFFFFF2B0);
            scene.put(Scene.BOX, side * 40, 66, -128, 12, 12, 3, 0, 0xFFE5322B);
            for (int end = -1; end <= 1; end++) {
                scene.put(Scene.TUBE, side * 56, 34, end * 80, 68, 26, 68, 0, 90, 0xFF15161A);
                scene.put(Scene.TUBE, side * 70, 34, end * 80, 28, 4, 28, 0, 90, 0xFF9AA0AA);
            }
        }
        scene.put(Scene.BOX, 0, 88, -128, 108, 42, 6, 0, paint);
    }

    private void atv(Arena a, Arena.Vehicle v, int paint) {
        float turn = 90 - (float) Math.toDegrees(v.yaw);
        scene.stand(v.x, v.z, v.y, turn);
        scene.put(Scene.TUBE, 0, 2, 0, 90, 1, 130, 0, 0x44000000);
        scene.put(Scene.BOX, 0, 40, 0, 36, 18, 96, 0, 0xFF2B2E35);
        scene.put(Scene.BOX, 0, 54, 34, 58, 14, 40, 8, paint);
        scene.put(Scene.BOX, 0, 52, -38, 58, 12, 36, 0, paint);
        scene.put(Scene.BOX, 0, 56, -6, 24, 10, 46, 0, 0xFF15161A);
        scene.put(Scene.BOX, 0, 76, 24, 52, 6, 6, 0, 0xFFC9D2DE);
        for (int side = -1; side <= 1; side += 2) {
            for (int end = -1; end <= 1; end += 2) scene.put(Scene.TUBE, side * 34, 24, end * 42, 48, 24, 48, 0, 90, 0xFF15161A);
        }
        for (int k = 1; k >= 0; k--) {
            Arena.Fighter f = v.seats[k];
            if (f == null || f.health <= 0) continue;
            scene.stand(v.x, v.z, v.y, turn);
            scene.move(0, 24, -4 - k * 32);
            dress(f.style);
            Figure.draw(scene, f.look, Shop.of(f.outfit, Shop.OUTFIT).value,
                    Shop.of(f.skin, Shop.SKIN).value[0], Arena.FISTS, 0, false, -1, 0, 1, 0);
            dress(null);
        }
    }

    private void car(Arena.Vehicle v, int paint) {
        scene.stand(v.x, v.z, v.y, 90 - (float) Math.toDegrees(v.yaw));
        scene.put(Scene.TUBE, 0, 2, 0, 120, 1, 190, 0, 0x44000000);
        scene.put(Scene.BOX, 0, 40, 0, 86, 30, 176, 0, paint);
        scene.put(Scene.BOX, 0, 58, 66, 80, 8, 44, 6, paint);
        scene.put(Scene.BOX, 0, 72, -14, 78, 34, 86, 0, 0xFF1D2733);
        scene.put(Scene.BOX, 0, 92, -18, 80, 7, 70, 0, paint);
        scene.put(Scene.BOX, 0, 30, 90, 90, 14, 8, 0, 0xFF2B2E35);
        scene.put(Scene.BOX, 0, 30, -90, 90, 14, 8, 0, 0xFF2B2E35);
        for (int side = -1; side <= 1; side += 2) {
            for (int end = -1; end <= 1; end += 2) {
                scene.put(Scene.TUBE, side * 46, 24, end * 58, 48, 20, 48, 0, 90, 0xFF15161A);
                scene.put(Scene.TUBE, side * 55, 24, end * 58, 22, 5, 22, 0, 90, 0xFFB9BEC8);
            }
            scene.put(Scene.BOX, side * 28, 44, 89, 18, 10, 3, 0, 0xFFFFF2B0);
            scene.put(Scene.BOX, side * 28, 44, -89, 18, 10, 3, 0, 0xFFE5322B);
        }
    }

    private void jeep(Arena.Vehicle v, int paint, int trim) {
        scene.stand(v.x, v.z, v.y, 90 - (float) Math.toDegrees(v.yaw));
        jeepBody(paint, trim);
    }

    /** A tall, square off-roader, facing +z from where the scene stands. */
    private void jeepBody(int paint, int trim) {
        int dark = 0xFF1D2026, glass = 0xFF2B3A4A;
        scene.put(Scene.TUBE, 0, 2, 0, 130, 1, 190, 0, 0x44000000);
        scene.put(Scene.BOX, 0, 52, 0, 90, 34, 170, 0, paint);
        scene.put(Scene.BOX, 0, 66, 58, 76, 12, 58, 0, paint);
        scene.put(Scene.BOX, 0, 92, -28, 88, 46, 104, 0, paint);
        scene.put(Scene.BOX, 0, 118, -28, 92, 7, 110, 0, trim);
        scene.put(Scene.BOX, 0, 94, 25, 78, 32, 3, -12, glass);
        scene.put(Scene.BOX, 0, 95, -81, 70, 28, 3, 0, glass);
        for (int side = -1; side <= 1; side += 2) {
            scene.put(Scene.BOX, side * 45, 95, -6, 2, 28, 40, 0, glass);
            scene.put(Scene.BOX, side * 45, 95, -56, 2, 28, 38, 0, glass);
            scene.put(Scene.BOX, side * 46, 58, -20, 2, 5, 110, 0, trim);
            scene.put(Scene.BALL, side * 26, 62, 88, 18, 18, 8, 0, 0xFFFFF2B0);
            scene.put(Scene.BOX, side * 34, 58, -86, 10, 14, 3, 0, 0xFFE5322B);
            for (int end = -1; end <= 1; end += 2) {
                scene.put(Scene.TUBE, side * 50, 30, end * 60, 60, 24, 60, 0, 90, dark);
                scene.put(Scene.TUBE, side * 63, 30, end * 60, 26, 4, 26, 0, 90, 0xFF9AA0AA);
                scene.put(Scene.BOX, side * 50, 63, end * 60, 22, 8, 62, 0, dark);
            }
        }
        for (int i = -2; i <= 2; i++) scene.put(Scene.BOX, i * 9, 56, 87, 3, 18, 3, 0, dark);
        scene.put(Scene.BOX, 0, 36, 92, 94, 10, 10, 0, dark);
        scene.put(Scene.TUBE, 0, 70, -92, 46, 14, 46, 90, dark);
    }

    private void bike(Arena a, Arena.Vehicle v, int paint, int trim) {
        float turn = 90 - (float) Math.toDegrees(v.yaw);
        scene.stand(v.x, v.z, v.y, turn);
        bikeBody(paint, trim);
        // Riders sit in the open where everyone can see them.
        for (int k = 1; k >= 0; k--) {
            Arena.Fighter f = v.seats[k];
            if (f == null || f.health <= 0) continue;
            scene.stand(v.x, v.z, v.y, turn);
            scene.move(0, 26, -6 - k * 34);
            dress(f.style);
            Figure.draw(scene, f.look, Shop.of(f.outfit, Shop.OUTFIT).value,
                    Shop.of(f.skin, Shop.SKIN).value[0], Arena.FISTS, 0, false, -1, 0, 1, 0);
            dress(null);
        }
    }

    private void bikeBody(int paint, int trim) {
        int dark = 0xFF15161A, chrome = 0xFFC9D2DE;
        scene.put(Scene.TUBE, 0, 2, 0, 50, 1, 150, 0, 0x44000000);
        for (int end = -1; end <= 1; end += 2) {
            scene.put(Scene.TUBE, 0, 28, end * 58, 56, 14, 56, 0, 90, dark);
            scene.put(Scene.TUBE, 0, 28, end * 58, 24, 16, 24, 0, 90, chrome);
        }
        scene.put(Scene.BOX, 0, 40, -4, 16, 24, 74, 0, 0xFF3A3F4A);
        scene.put(Scene.BALL, 0, 62, 14, 34, 26, 52, 0, paint);
        scene.put(Scene.BOX, 0, 58, -34, 22, 10, 54, 0, dark);
        scene.put(Scene.BOX, 0, 58, -68, 18, 10, 24, 18, paint);
        scene.put(Scene.BOX, 0, 58, 52, 8, 66, 8, -24, chrome);
        scene.put(Scene.BOX, 0, 90, 38, 62, 5, 5, 0, chrome);
        scene.put(Scene.BOX, 0, 74, 48, 18, 16, 12, 0, paint);
        scene.put(Scene.BALL, 0, 74, 56, 13, 13, 6, 0, 0xFFFFF2B0);
        scene.put(Scene.TUBE, 12, 34, -38, 10, 66, 10, 80, chrome);
        scene.put(Scene.BOX, 0, 66, 14, 35, 4, 30, 0, trim);
    }

    /** Puts a player's face, hair, helmet and bag on the next figure drawn; null takes them off. */
    private static void dress(int[] style) {
        for (int i = 0; i < 4; i++) Figure.wear[i] = style == null ? null : Shop.of(style[i], Shop.FACE + i).value;
    }

    private void canopy(int[] chute) {
        int[] rainbow = {0xFFE5322B, 0xFFFF9F1C, 0xFFFFD34E, 0xFF30D158, 0xFF32D7FF, 0xFF5E5CE6, 0xFFBF5AF2};
        for (int i = -3; i <= 3; i++) {
            scene.put(Scene.BOX, i * 34, 250 - Math.abs(i) * Math.abs(i) * 5, 0, 36, 6, 110, 0, -i * 11,
                    chute[2] == 1 ? rainbow[i + 3] : (i & 1) == 0 ? chute[0] : chute[1]);
        }
        scene.put(Scene.BOX, -45, 160, 0, 1.5f, 185, 1.5f, 0, 32, 0xFFDDDDDD);
        scene.put(Scene.BOX, 45, 160, 0, 1.5f, 185, 1.5f, 0, -32, 0xFFDDDDDD);
    }

    private void towers(Arena a, float clock) {
        for (Arena.Tower t : a.towers) {
            if (!sighted(t.x, t.y, FAR[quality] * .7f)) continue;
            boolean ready = t.wait <= 0 && (a.ring < Arena.TOWERS_SHUT);
            int light = ready ? 0xFF30D158 : 0xFF8A8F99;
            scene.stand(t.x, 0, t.y, 0);
            scene.put(Scene.TUBE, 0, 4, 0, 150, 8, 150, 0, 0xFF3A4048);
            for (int side = -1; side <= 1; side += 2) {
                scene.put(Scene.BOX, side * 26, 170, 0, 8, 340, 8, 0, side * 5, 0xFF5A616B);
                scene.put(Scene.BOX, 0, 170, side * 26, 8, 340, 8, -side * 5, 0xFF5A616B);
            }
            for (int i = 1; i < 6; i++) scene.put(Scene.BOX, 0, i * 58, 0, 56 - i * 6, 4, 56 - i * 6, 0, 0xFF5A616B);
            scene.glow(true);
            scene.put(Scene.BALL, 0, 356 + (float) Math.sin(clock * 3) * 4, 0, 36, 36, 36, 0, light);
            if (ready) {
                scene.put(Scene.BOX, 0, 900, 0, 5, 1060, 5, 0, 0x5530D158);
                float turn = clock * 60 % 360;
                for (int i = 0; i < 8; i++) {
                    double r = Math.toRadians(turn + i * 45);
                    scene.put(Scene.BOX, (float) Math.cos(r) * 150, 6, (float) Math.sin(r) * 150, 14, 6, 14, 0, light);
                }
            }
            if (t.charge > 0) scene.put(Scene.TUBE, 0, 200, 0, 60 + t.charge * 8, 400, 60 + t.charge * 8, 0, 0x3330D158);
            scene.glow(false);
        }
    }

    private void helicopter(Arena.Vehicle v) {
        scene.stand(v.x, v.z, v.y, 90 - (float) Math.toDegrees(v.yaw));
        int body = 0xFF4D5A44, glass = 0xFF2B4A66, dark = 0xFF1D2026;
        scene.put(Scene.BALL, 0, 78, 14, 108, 100, 190, 0, body);
        scene.put(Scene.BALL, 0, 86, 74, 88, 74, 78, 0, glass);
        scene.put(Scene.BOX, 0, 88, -150, 26, 30, 190, 0, body);
        scene.put(Scene.BOX, 0, 118, -238, 8, 66, 34, -18, body);
        scene.put(Scene.BOX, 0, 92, -228, 90, 5, 24, 0, body);
        scene.put(Scene.TUBE, 0, 140, 0, 16, 34, 16, 0, dark);
        for (int side = -1; side <= 1; side += 2) {
            scene.put(Scene.BOX, side * 50, 8, 10, 10, 10, 190, 0, dark);
            scene.put(Scene.BOX, side * 40, 30, 50, 7, 46, 7, 0, side * 22, dark);
            scene.put(Scene.BOX, side * 40, 30, -40, 7, 46, 7, 0, side * 22, dark);
        }
        float turn = v.spin * 57;
        scene.stand(v.x, v.z, v.y, turn);
        scene.put(Scene.BOX, 0, 160, 0, 430, 4, 22, 0, dark);
        scene.put(Scene.BOX, 0, 160, 0, 22, 4, 430, 0, dark);
        scene.stand(v.x, v.z, v.y, 90 - (float) Math.toDegrees(v.yaw));
        scene.put(Scene.BOX, 18, 118, -238, 3, 84, 8, turn * 2, dark);
    }

    private void plane(Arena a, float clock) {
        float yaw = (float) Math.atan2(a.toY - a.fromY, a.toX - a.fromX);
        scene.stand(a.planeX(), a.planeHeight() + 40, a.planeY(), 90 - (float) Math.toDegrees(yaw));
        int body = 0xFFC9D2DE, dark = 0xFF4B5563;
        scene.put(Scene.BALL, 0, 0, 0, 150, 150, 640, 0, body);
        scene.put(Scene.BALL, 0, 16, 262, 96, 70, 110, 0, 0xFF27466B);
        scene.put(Scene.BOX, 0, 40, 0, 860, 16, 120, 0, dark);
        scene.put(Scene.BOX, 0, 30, -300, 330, 10, 70, 0, dark);
        scene.put(Scene.BOX, 0, 95, -310, 12, 160, 80, -20, body);
        for (int i = -2; i <= 2; i++) {
            if (i == 0) continue;
            scene.put(Scene.TUBE, i * 165, 14, 40, 56, 110, 56, 90, body);
            scene.put(Scene.BOX, i * 165, 14, 102, 120, 9, 5, 0, clock * 1400 % 360, 0xFF22252B);
        }
    }

    // ---- The lobby ----

    /** A stadium stage with room for four. outfits holds an outfit and skin for each, or null. */
    void lobby(float aspect, float clock, int[][] squad, float shift, float turn, int emote) {
        scene.near = 10;
        scene.far = 3000;
        scene.hazeFrom = 500;
        scene.hazeOver = 2200;
        float first = STAGE[0][0];
        if (focus == 1) scene.begin(aspect, 36, first + 40, 100, 178, first + 40, 90, 28, 0xFF5A4A72);
        else if (focus == 2) scene.begin(aspect, 36, first + 52, 90, 220, first + 52, 66, 28, 0xFF5A4A72);
        else if (focus == 3) scene.begin(aspect, 36, first + 140, 160, 540, first + 140, 135, 28, 0xFF5A4A72);
        else if (focus == 4) scene.begin(aspect, 36, 110, 130, 430, 110, 46, 0, 0xFF5A4A72);
        else scene.begin(aspect, 36, shift, 92, 318, shift, 62, 0, 0xFF5A4A72);
        scene.glow(false);
        scene.put(Scene.BOX, 0, -8, -300, 2400, 12, 1200, 0, 0xFF7A4E4A);
        scene.put(Scene.TUBE, 0, -1.6f, -10, 390, 2, 190, 0, 0xFFD99A6C);
        scene.put(Scene.TUBE, 0, -.8f, -10, 350, 2, 160, 0, 0xFFB57462);
        // Terraces curving round behind, dotted with a crowd.
        for (int i = -9; i <= 9; i++) {
            double a = i * .17;
            float x = (float) Math.sin(a) * 780, z = -(float) Math.cos(a) * 560 - 40;
            scene.stand(x, 0, z, -(float) Math.toDegrees(a));
            for (int tier = 0; tier < 4; tier++) {
                scene.put(Scene.BOX, 0, 16 + tier * 34, -tier * 30, 138, 30, 30, 0, tier % 2 == 0 ? 0xFF46406A : 0xFF524B78);
                for (int k = -3; k <= 3; k++) {
                    int c = (i * 31 + tier * 7 + k * 13) & 3;
                    scene.put(Scene.BOX, k * 19, 36 + tier * 34, -tier * 30 + 6, 7, 9, 5, 0,
                            new int[]{0xFFE8B4A0, 0xFF8FD0F0, 0xFFF0E0A0, 0xFFC8A0E8}[c]);
                }
            }
        }
        scene.stand(0, 0, 0, 0);
        // Golden arches and a mast, balloons and drifting confetti.
        for (int side = -1; side <= 1; side += 2) {
            for (int i = 0; i < 10; i++) {
                float t = i / 9f;
                scene.put(Scene.BOX, side * (70 + 170 * t * t), 225 - 205 * t * t, -230, 9, 36, 9, 0, side * t * 62, 0xFFE0B35A);
            }
            scene.put(Scene.BALL, side * 265, 205 + (float) Math.sin(clock + side) * 8, -300, 46, 56, 46, 0, side < 0 ? 0xFFE5604A : 0xFF4AA8E5);
            scene.put(Scene.BOX, side * 190, 90, -250, 34, 92, 4, 0, side < 0 ? 0xFFB0304A : 0xFF2F5FA8);
        }
        scene.put(Scene.BOX, 0, 140, -240, 120, 250, 8, 0, 0xFFF0D9B8);
        scene.put(Scene.BOX, 0, 140, -234, 96, 226, 6, 0, 0xFFC99A78);
        scene.glow(true);
        scene.put(Scene.TUBE, 0, .6f, -10, 200, 1, 90, 0, 0x33FFE9B0);
        for (int i = 0; i < 40; i++) {
            float x = (i * 97 % 520) - 260, y = 210 - ((clock * 14 + i * 37) % 220);
            scene.put(Scene.BOX, x, y, -80 - i % 7 * 20, 3, 5, 1, 0, (clock * 90 + i * 40) % 360,
                    new int[]{0xCCFFD34E, 0xCC7FD8FF, 0xCCFF8FB0}[i % 3]);
        }
        scene.glow(false);
        Shop.Item finish = Shop.of(squad[0] == null ? -1 : squad[0][8], Shop.RIDE);
        if (focus == 4) {
            // The ride alone, turned by dragging.
            parked(0, 0, (float) Math.toRadians(turn + clock * 14), finish.value);
            return;
        }
        parked(-236, -90, .25f, finish.value);
        if (focus == 0 && squad[0] != null) rack(Shop.of(squad[0][2], Shop.SKIN).value[0]);
        for (int i = 0; i < (focus == 0 ? 4 : 1); i++) {
            if (squad[i] == null) continue;
            int[] s = squad[i];
            Shop.Item outfit = Shop.ITEMS[s[1]];
            int act = i == 0 ? emote : -1;
            float jump = act == 2 || act == 8 ? Math.abs((float) Math.sin(clock * 6)) * 14
                    : act == 3 ? Math.abs((float) Math.sin(clock * 8)) * 6
                    : act == 12 ? Math.abs((float) Math.sin(clock * 5)) * 24 : 0;
            float spin = act == 3 ? (float) Math.sin(clock * 4) * 35 : act == 6 ? clock * 400 % 360 : 0;
            if (focus == 2) spin += 180;
            scene.stand(STAGE[i][0], jump, STAGE[i][1], (i == 0 ? turn : turnOf[i]) + spin);
            dress(new int[]{s[3], s[4], s[5], s[6]});
            Figure.draw(scene, s[0], outfit.value, Shop.ITEMS[s[2]].value[0],
                    focus == 2 ? Arena.FISTS : i % 2 == 0 ? Arena.RIFLE : Arena.MARKSMAN, 0, false, act, clock);
            dress(null);
            if (focus == 3 && i == 0) canopy(Shop.of(s[7], Shop.CHUTE).value);
            scene.stand(STAGE[i][0], 0, STAGE[i][1], 0);
            scene.put(Scene.TUBE, 0, 1.4f, 0, 46, 1, 46, 0, 0x55000000);
        }
    }

    private void parked(float x, float y, float yaw, int[] finish) {
        Arena.Vehicle v = new Arena.Vehicle();
        v.x = x;
        v.y = y;
        v.yaw = yaw;
        int paint = finish[0] != 0 ? finish[0] : 0xFFD8D4C6;
        if (showRide == Arena.JEEP) jeep(v, finish[0] != 0 ? paint : 0xFF55603F, finish[1]);
        else if (showRide == Arena.BIKE) bike(null, v, paint, finish[1]);
        else car(v, paint);
    }

    /** Guns on a stand, wearing the chosen skin. */
    private void rack(int metal) {
        scene.stand(130, 0, -100, -18);
        scene.put(Scene.BOX, 0, 58, -8, 96, 108, 6, 0, 0xFF2A2F42);
        int[] guns = {Arena.RIFLE, Arena.SNIPER, Arena.SHOTGUN};
        for (int i = 0; i < 3; i++) {
            scene.stand(130, 0, -100, -18);
            scene.move(-6, 90 - i * 30, 0);
            scene.put(Scene.BOX, 0, -12, -1, 90, 3, 10, 0, 0xFFE0B35A);
            scene.stand(130, 90 - i * 30, -100, 72);
            Figure.weapon(scene, guns[i], 0, 0, 0, metal);
        }
    }

    static final float[][] STAGE = {{-72, 28}, {2, -14}, {66, 16}, {128, -24}};
    private static final float[] turnOf = {0, -8, 10, -14};
}
