package com.liquid.launcher;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** The rules of Glass Strike: waiting island, plane, parachutes, loot, fighting and the closing circle. */
class Arena {
    static final float RADIUS = 22, GRAVITY = 900;
    static final int STAND = 0, CROUCH = 1, PRONE = 2;
    static final int GROUND = 0, PLANE = 1, FALL = 2, CHUTE = 3;
    static final int WAITING = 0, PLAY = 1;

    // What can be carried. The first seven are weapons.
    static final int FISTS = 0, PISTOL = 1, SMG = 2, RIFLE = 3, SHOTGUN = 4, MARKSMAN = 5, SNIPER = 6, LMG = 7;
    static final int AMMO = 10, BANDAGE = 20, FIRSTAID = 21, DRINK = 22, PILLS = 23, SCOPE = 30, VEST = 40, HELMET = 42,
            GRENADE = 50, MOLOTOV = 51, SMOKE = 52, REPAIR = 53, GRIP = 54, EXTMAG = 55, WOOD = 56;
    static final String[] GUNS = {"Fists", "Pistol", "SMG", "Rifle", "Shotgun", "Marksman", "Sniper", "LMG"};
    static final String[] AMMOS = {"9mm", "5.56mm", "7.62mm", "12 gauge"};
    static final int[] USES = {-1, 0, 0, 1, 3, 2, 2, 2};
    static final int[] MAG = {0, 15, 30, 30, 5, 15, 5, 75};
    private static final float[] WAIT = {.45f, .26f, .085f, .1f, .85f, .3f, 1.35f, .095f};
    private static final float[] DAMAGE = {18, 22, 17, 25, 9, 46, 90, 21};
    private static final float[] RANGE = {90, 3000, 3200, 7000, 1500, 10000, 14000, 5500};
    private static final float[] SPEED = {0, 6000, 6000, 9000, 5000, 9500, 11000, 8500};
    private static final float[] SPREAD = {0, .02f, .028f, .017f, .055f, .006f, .002f, .032f};
    private static final float[] RELOAD = {0, 1.4f, 2.1f, 2.4f, 2.8f, 2.8f, 3.4f, 5.2f};
    static final int[] SCOPES = {2, 3, 4, 6, 8};
    private static final int[] MOST = {1, 2, 3, 6, 1, 8, 8, 4};

    // Things a player asks for, beyond holding the sticks.
    static final int A_JUMP = 1, A_CROUCH = 2, A_PRONE = 3, A_SLIDE = 4, A_RELOAD = 5, A_SLOT = 6, A_PICK = 7,
            A_USE = 8, A_VEHICLE = 9, A_SCOPE = 10, A_CHUTE = 11,
            A_THROW = 12, A_REPAIR = 13, A_SWAP = 14, A_PING = 15, A_REVIVE = 16,
            A_GIVE = 17, A_BUILD = 18;
    static final float FUSE = 3.5f, TICK = 1 / 60f, THROW_SPEED = 1300, BLAST = 420, FIRE_RADIUS = 190;

    static class Fighter {
        int id, team, look, outfit, skin = 9, emote = -1;
        String name = "";
        boolean you, human;
        /** When they came down, and until when a fresh arrival cannot be hurt. */
        float landed, shield;
        Fighter lastBy;
        int lastCause;
        /** Seconds lying flat after a vehicle hit, and seconds since being put out. */
        float down, deadFor;
        /** A computer player's trip: the car it wants or drives, and how that is going. */
        Vehicle ride;
        float rideTime, rideRest, rideStuck, rideBack;
        int rideFails;
        /** Cosmetic choices, as numbers the screen understands: face, hair, helmet, bag, chute, ride. */
        int[] style;
        float x, y, z, vz, yaw, pitch, health = 100, boost;
        int stance, lean, air, kills;
        // What the player is holding down.
        float side, ahead, gas, turn, lift;
        boolean fire, sprint, scoped;
        // Carried: two long guns and a pistol, then ammunition, medicine, sights and armour.
        final int[] guns = new int[3], mags = new int[3], ammo = new int[4], meds = new int[4];
        int slot = -1, scopes, sight, vest, helmet;
        float cool, reload, heal, slide, hurt, loud, toss;
        /** Grenades and molotovs carried. */
        final int[] nades = new int[3];
        /** Repair kits carried, and the two attachments once found. */
        int repairs;
        boolean grip, extmag;
        /** Down but not out: health is then the time left to be helped up. */
        boolean knocked;
        /** Finished off while down, so not to be knocked again. */
        boolean gone;
        /** The teammate being helped up, and the seconds still to go. */
        Fighter reviving;
        float reviveLeft;
        /** Seconds a computer teammate keeps heading for a marked spot. */
        float pingLeft;
        /** Planks for walls and ramps. */
        int wood;
        float helpClock;
        /** Breath for the fast sprint, 0 to 1, and whether the RUN button is on. */
        float stamina = 1;
        boolean tactical;
        /** Seconds left of a climb over something low, and its two ends. */
        float vault, overX, overY, overZ, toX, toY;
        int healing;
        Vehicle vehicle;
        int seat;
        // Used by the computer players.
        float think, seen, stuck, wantX, wantY, dropX, dropY, jumpAt, lastPX, lastPY, noiseX, noiseY, alarm, hide;
        Fighter foe;
        final ArrayList<World.Spot> path = new ArrayList<>();
        Loot goal;
        int skip;
        // Used to draw them.
        float goalX, goalY, goalZ, walk, lastX, lastY;

        int gun() { return slot < 0 ? FISTS : guns[slot]; }
    }

    static final int SEDAN = 0, JEEP = 1, BIKE = 2, TRUCK = 3, ATV = 4;
    private static final float[] TOUGH = {140, 180, 70, 260, 90};
    static final float[] TOP = {950, 880, 1180, 760, 1060};
    private static final float[] PICKUP_RATE = {420, 370, 580, 300, 540}, TURNING = {2, 2, 2.6f, 1.7f, 2.5f};
    static final float[] WIDE = {55, 55, 30, 68, 38};

    static float maxHealth(Vehicle v) { return v.heli ? 170 : v.boat ? 150 : TOUGH[v.kind]; }

    static int seats(Vehicle v) { return !v.heli && !v.boat && (v.kind == BIKE || v.kind == ATV) ? 2 : 4; }

    /** Cloud from a smoke grenade: nobody can see through it. */
    static class Smoke {
        float x, y, z, left;

        float radius() { return 290 * Math.max(0, Math.min(1, Math.min((SMOKE_LASTS - left) / 1.5f, left / 2))); }
    }

    static final float SMOKE_LASTS = 16, HOT_LASTS = 100;

    /** A spot someone on your side is pointing out. */
    static class Ping {
        int kind, from, team, serial;
        float x, y, z, left;
    }

    static final String[] PINGS = {"Enemy here", "Loot here", "Go here", "Danger"};
    final List<Ping> pings = new ArrayList<>();
    private int pinged;

    /** Cover somebody has put up: a wall, a ramp or a low barrier. */
    static class Build {
        static final int WALL = 0, RAMP = 1, LOW = 2;
        int id, kind, dir;
        float x, y, z, health;
        World.Box box;
        World.Slab slab;
    }

    static final int MOST_BUILDS = 60;
    final List<Build> builds = new ArrayList<>();
    private int built;
    final List<Smoke> smokes = new ArrayList<>();
    /** A place where better things have just turned up. */
    float hotX, hotY, hotLeft;
    private float hotClock = 45;

    static class Vehicle {
        boolean heli;
        int kind;
        /** The finish its last driver brought, or 0 as found. */
        int paint;
        boolean boat;
        float health;
        float x, y, z, yaw, speed, vx, vy, spin, goalX, goalY, goalZ;
        final Fighter[] seats = new Fighter[4];

        boolean empty() {
            for (Fighter f : seats) if (f != null) return false;
            return true;
        }
    }

    static class Bullet {
        float x, y, z, vx, vy, vz, left, damage;
        boolean head2;
        Fighter from;
        int gun, fx;
    }

    static class Loot {
        int id, code, count;
        float x, y, z;
    }

    /** A grenade or molotov in the air. */
    static class Nade {
        float x, y, z, vx, vy, vz, fuse;
        int kind;
        Fighter from;
    }

    /** Burning ground. */
    static class Blaze {
        float x, y, z, left, tick;
        Fighter from;
    }

    /** One line of who stopped whom: cause is a weapon, or one of the BY_ numbers. */
    /** A recall tower: stand by it to bring back fallen teammates. */
    static class Tower {
        float x, y, charge, wait;
    }

    static final float CALL = 8, TOWER_REST = 75;
    /** The towers go dark once the circle has closed this many times. */
    static final int TOWERS_SHUT = 4;

    static class Feed {
        String killer, victim;
        int cause, victimId;
        float age;
    }

    static final int BY_GRENADE = 7, BY_FIRE = 8, BY_CAR = 9, BY_ZONE = 10, BY_FALL = 11;
    static final String[] CAUSES = {"Fists", "Pistol", "SMG", "Rifle", "Shotgun", "Marksman", "Sniper", "Grenade",
            "Molotov", "Vehicle", "Blue zone", "Fall"};
    private static final String[] BOT_NAMES = {"Kofi", "Viper", "Ama", "Ghost", "Kwame", "Blaze", "Yaw", "Rex",
            "Esi", "Nova", "Kojo", "Hawk", "Abena", "Zed", "Fiifi", "Luna", "Kwesi", "Storm", "Akua", "Jinx",
            "Mensah", "Wolf", "Adwoa", "Drift", "Nii", "Onyx", "Efua", "Pixel", "Sena", "Raven", "Dede", "Bolt",
            "Selasi", "Frost", "Araba", "Ace", "Elorm", "Comet", "Maame", "Tiger"};

    static class Boom {
        float x, y, z, age;
    }

    static class Crate {
        float x, y, z;
        boolean supply;
    }

    /** Things that happened in the last step, for the sounds. */
    static final int SHOT = 1, RIFLE_SHOT = 2, SCATTER_SHOT = 4, HURT = 8, KNOCK = 16, PICKUP = 32, SNIPER_SHOT = 64;
    int heard;

    final List<Fighter> fighters = new ArrayList<>();
    final List<Bullet> bullets = new ArrayList<>();
    final List<Loot> loot = new ArrayList<>();
    final List<Crate> crates = new ArrayList<>();
    final List<Vehicle> vehicles = new ArrayList<>();
    final List<Nade> nades = new ArrayList<>();
    final List<Blaze> blazes = new ArrayList<>();
    final List<Boom> booms = new ArrayList<>();
    final boolean training;
    /** The short matches in the yard: two sides, first to the target. */
    final boolean yard;
    final int[] score = new int[2];
    final int target;
    final List<Feed> feed = new ArrayList<>();
    final List<Tower> towers = new ArrayList<>();
    /** How you were stopped, for the end screen. */
    String death = "";
    private float nadeClock, restock;
    /** What lies on the practice racks: code, x, y. */
    private final List<float[]> racks = new ArrayList<>();
    final World world;
    final int map;
    final long seed;
    final boolean squad;
    Fighter you;
    int phase = WAITING, kills, alive, total;
    float clock = 20, time;
    // The plane's line across the map, and how far along it is.
    float fromX, fromY, toX, toY, flown, flightTime;
    boolean flying;
    // The circle: where it is, where it is going, and how long until it moves or while it moves.
    float zoneX, zoneY, zone, nextX, nextY, next, zoneClock;
    int ring;
    boolean closing;
    private float startX, startY, startR;
    private int lootId = 1, supplies;
    private final Random random;

    Arena(long seed, int map, int players, int humans, boolean squad) {
        this.seed = seed;
        this.map = map;
        this.squad = squad;
        world = new World(seed, map);
        training = map == World.TRAINING;
        yard = map == World.ARENA;
        target = players <= 2 ? 5 : players <= 4 ? 10 : 20;
        random = new Random(seed ^ 0x5151);
        float size = world.size;
        zoneX = nextX = size / 2;
        zoneY = nextY = size / 2;
        zone = next = size * .75f;
        // The plane crosses somewhere near the middle.
        double a = random.nextDouble() * Math.PI * 2;
        float ox = size / 2 + (random.nextFloat() - .5f) * size * .25f, oy = size / 2 + (random.nextFloat() - .5f) * size * .25f;
        fromX = ox - (float) Math.cos(a) * size * .55f;
        fromY = oy - (float) Math.sin(a) * size * .55f;
        toX = ox + (float) Math.cos(a) * size * .55f;
        toY = oy + (float) Math.sin(a) * size * .55f;
        flightTime = world.big ? 18 : 10;

        total = alive = Math.max(players, humans);
        for (int i = 0; i < total; i++) {
            Fighter f = new Fighter();
            f.id = i;
            f.human = i < humans;
            // In a squad match your side is four strong, computer players filling the gaps,
            // and everyone else comes in fours as well.
            boolean fours = squad && map != World.ARENA && map != World.TRAINING;
            f.team = !squad ? i + 10 : f.human ? 0 : !fours ? i + 10 : i < Math.max(4, humans) ? 0
                    : 10 + (i - Math.max(4, humans)) / 4;
            f.look = i % 3;
            f.outfit = f.look * 3;
            f.name = f.human ? "Player" : BOT_NAMES[i % BOT_NAMES.length];
            double turn = i * 2.39996;
            float far = 90 + (i * 37 % 300);
            f.x = World.ISLE + (float) Math.cos(turn) * far;
            f.y = World.ISLE + (float) Math.sin(turn) * far;
            f.yaw = random.nextFloat() * 6.28f;
            f.wantX = f.x;
            f.wantY = f.y;
            fighters.add(f);
        }
        you = fighters.get(0);
        you.you = true;

        for (World.Spot s : world.lootSpots) spawn(s);
        for (World.Spot s : world.carSpots) if (!world.wet(s.x, s.y) && !world.blocked(s.x, s.y, 0, 60, 80)) vehicle(false, s.x, s.y);
        for (World.Spot s : world.boatSpots) {
            vehicle(false, s.x, s.y);
            vehicles.get(vehicles.size() - 1).boat = true;
            vehicles.get(vehicles.size() - 1).kind = SEDAN;
            vehicles.get(vehicles.size() - 1).health = 150;
        }
        // Helicopters only where there is room for the whole machine.
        int helis = 0;
        for (World.Spot s : world.heliSpots) {
            if (helis >= (world.big ? 6 : 2)) break;
            if (world.wet(s.x, s.y) || world.blocked(s.x, s.y, 0, 180, 150)) continue;
            vehicle(true, s.x, s.y);
            helis++;
        }
        for (Fighter f : fighters) f.wood = 4;
        if (training) practice();
        if (yard) sides(humans);
        if (squad && !yard && !training) raiseTowers();
    }

    // ---- Recall towers ----

    /** A few towers beside the towns, in the same places on every phone. */
    private void raiseTowers() {
        int want = world.big ? 6 : 3, step = Math.max(1, world.towns.size() / want);
        for (int i = 0; i < world.towns.size() && towers.size() < want; i += step) {
            World.Town t = world.towns.get(i);
            for (int k = 0; k < 80; k++) {
                float far = 60 + k * 22;
                float x = t.x + (float) Math.cos(k * 2.4f) * far, y = t.y + (float) Math.sin(k * 2.4f) * far;
                if (x < 200 || y < 200 || x > world.size - 200 || y > world.size - 200) continue;
                if (world.wet(x, y) || world.houseAt(x, y) != null || world.blocked(x, y, 0, 90, 150)) continue;
                Tower tower = new Tower();
                tower.x = x;
                tower.y = y;
                towers.add(tower);
                break;
            }
        }
    }

    boolean towersOpen() { return !towers.isEmpty() && ring < TOWERS_SHUT && phase == PLAY; }

    /** Whether this one is out but may still be brought back. */
    boolean recallable(Fighter f) {
        if (f.health > 0 || f.team != 0 || !towersOpen() || f.deadFor > 100) return false;
        for (Fighter o : fighters) if (o.team == f.team && o.health > 0) return true;
        return false;
    }

    /** A teammate of yours who is out, or null. */
    Fighter fallen() {
        for (Fighter f : fighters) if (f.team == 0 && f.health <= 0 && f.slot == -9) return f;
        return null;
    }

    private void callBack(float dt) {
        for (Fighter f : fighters) if (f.health <= 0) f.deadFor += dt;
        for (Tower t : towers) {
            t.wait = Math.max(0, t.wait - dt);
            boolean calling = false;
            if (t.wait <= 0 && towersOpen() && fallen() != null) {
                for (Fighter f : fighters) {
                    if (f.team == 0 && f.health > 0 && f.air == GROUND && f.vehicle == null && f.down <= 0
                            && dist(f.x, f.y, t.x, t.y) < 170) calling = true;
                }
            }
            t.charge = calling ? t.charge + dt : Math.max(0, t.charge - dt * 2);
            if (t.charge < CALL) continue;
            t.charge = 0;
            t.wait = TOWER_REST;
            for (Fighter f : fighters) if (f.team == 0 && f.health <= 0 && f.slot == -9) revive(f, t);
        }
    }

    /** Back into the match by parachute over the tower, with a pistol and nothing else. */
    private void revive(Fighter f, Tower t) {
        f.knocked = f.gone = false;
        f.reviving = null;
        f.wood = 4;
        f.health = 100;
        f.x = t.x + (float) Math.cos(f.id * 2.1f) * 150;
        f.y = t.y + (float) Math.sin(f.id * 2.1f) * 150;
        f.z = 2500;
        f.vz = 0;
        f.air = FALL;
        f.stance = STAND;
        f.lean = 0;
        f.vehicle = null;
        f.ride = null;
        f.foe = null;
        f.goal = null;
        f.path.clear();
        f.reload = f.heal = f.boost = f.slide = f.alarm = f.hide = f.down = f.deadFor = 0;
        f.lastBy = null;
        f.vest = f.helmet = 0;
        f.scopes = 0;
        f.sight = 0;
        f.scoped = false;
        for (int i = 0; i < 3; i++) f.guns[i] = f.mags[i] = 0;
        for (int i = 0; i < 4; i++) f.ammo[i] = f.meds[i] = 0;
        f.nades[0] = f.nades[1] = f.nades[2] = 0;
        f.repairs = 0;
        f.grip = f.extmag = false;
        f.knocked = f.gone = false;
        f.reviving = null;
        f.wood = 4;
        f.stamina = 1;
        f.vault = 0;
        f.guns[2] = PISTOL;
        f.mags[2] = MAG[PISTOL];
        f.ammo[USES[PISTOL]] = 45;
        f.slot = 2;
        f.dropX = f.x;
        f.dropY = f.y;
    }

    // ---- Computer drivers ----

    private static boolean car(Vehicle v) { return !v.heli && !v.boat; }

    /** Somewhere far that is worth driving to: the next circle, or a town. */
    private boolean pickTrip(Fighter f) {
        if (dist(f.x, f.y, nextX, nextY) > next * .9f) {
            f.wantX = nextX;
            f.wantY = nextY;
            return dist(f.x, f.y, nextX, nextY) > (world.big ? 1800 : 900);
        }
        if (world.towns.isEmpty()) return false;
        World.Town t = world.towns.get(random.nextInt(world.towns.size()));
        f.wantX = t.x;
        f.wantY = t.y;
        return dist(f.x, f.y, t.x, t.y) > (world.big ? 2200 : 1100) && dist(t.x, t.y, nextX, nextY) < next;
    }

    /** Walking to a car. Returns false once there is no trip any more. */
    private boolean fetch(Fighter f, float dt) {
        Vehicle v = f.ride;
        f.rideTime -= dt;
        if (v == null) return false;
        if (!v.empty() || f.rideTime <= 0 || f.alarm > 0 || f.foe != null) {
            f.ride = null;
            f.rideRest = time + 15;
            return false;
        }
        if (nearVehicle(f) == v) {
            act(f, A_VEHICLE, 0);
            f.ride = null;
            if (f.vehicle == null) return false;
            f.rideTime = 45;
            f.rideFails = 0;
            f.rideStuck = f.rideBack = 0;
            return true;
        }
        if (f.path.isEmpty()) route(f, new World.Spot(v.x, v.y, 0));
        travel(f, dt);
        return true;
    }

    private void steer(Fighter f, float dt) {
        Vehicle v = f.vehicle;
        f.rideTime -= dt;
        float left = dist(v.x, v.y, f.wantX, f.wantY);
        if (left < 500 || f.rideTime <= 0 || f.rideFails >= 3 || f.alarm > 3.5f || f.health < 40) {
            if (Math.abs(v.speed) > 260 && f.alarm <= 3.5f) {
                f.gas = -1;
                f.turn = 0;
                return;
            }
            f.gas = f.turn = 0;
            act(f, A_VEHICLE, 0);
            f.rideRest = time + 30;
            f.path.clear();
            return;
        }
        float off = (float) Math.atan2(f.wantY - v.y, f.wantX - v.x) - v.yaw;
        off = (float) Math.atan2(Math.sin(off), Math.cos(off));
        // Feel ahead on both sides and lean away from whatever is in the way.
        boolean ahead = blockedWay(v, 0), leftWay = blockedWay(v, -.55f), rightWay = blockedWay(v, .55f);
        float turn = Math.max(-1, Math.min(1, off * 2));
        if (ahead) turn = !leftWay ? -1 : !rightWay ? 1 : turn >= 0 ? 1 : -1;
        else if (leftWay && turn < 0 || rightWay && turn > 0) turn = 0;
        if (f.rideBack > 0) {
            f.rideBack -= dt;
            f.gas = -1;
            f.turn = f.rideFails % 2 == 0 ? 1 : -1;
            return;
        }
        f.gas = ahead || Math.abs(off) > 1.4f ? (Math.abs(v.speed) > 300 ? -1 : .5f) : Math.abs(v.speed) < 700 ? 1 : 0;
        f.turn = turn;
        f.rideStuck = Math.abs(v.speed) < 90 ? f.rideStuck + dt : 0;
        if (f.rideStuck > 1.4f) {
            f.rideStuck = 0;
            f.rideBack = 1.1f;
            f.rideFails++;
        }
    }

    private boolean blockedWay(Vehicle v, float side) {
        float yaw = v.yaw + side;
        for (int far = 130; far <= 330; far += 100) {
            float x = v.x + (float) Math.cos(yaw) * far, y = v.y + (float) Math.sin(yaw) * far;
            if (x < 90 || y < 90 || x > world.size - 90 || y > world.size - 90) return true;
            if (world.wet(x, y) || world.blocked(x, y, v.z, 50, 80)) return true;
        }
        return false;
    }

    // ---- One against one, four against four ----

    private void sides(int humans) {
        phase = PLAY;
        zone = next = 1e7f;
        int friends = 0;
        for (Fighter f : fighters) {
            // With friends on your side they share a team, except in a duel, which needs two ends.
            if (squad && total > 2) f.team = f.id < Math.max(humans, total / 2) ? 0 : 1;
            else f.team = f.id % 2;
            if (f.team == 0) friends++;
            enterYard(f);
        }
    }

    private void enterYard(Fighter f) {
        int place = 0;
        for (Fighter o : fighters) if (o != f && o.team == f.team && o.id < f.id) place++;
        float mid = world.size / 2;
        f.x = f.team == 0 ? 200 : world.size - 200;
        f.y = mid + (place % 2 == 0 ? -1 : 1) * (140 + 260 * (place / 2)) + random.nextInt(60) - 30;
        f.z = f.vz = 0;
        f.yaw = f.team == 0 ? 0 : 3.14159f;
        f.pitch = 0;
        f.health = 100;
        f.air = GROUND;
        f.stance = STAND;
        f.lean = 0;
        f.boost = f.reload = f.heal = f.slide = f.hide = 0;
        f.foe = null;
        f.goal = null;
        f.alarm = 0;
        f.path.clear();
        f.guns[0] = RIFLE;
        f.guns[1] = f.id % 2 == 0 ? SHOTGUN : SMG;
        f.guns[2] = PISTOL;
        for (int i = 0; i < 3; i++) f.mags[i] = MAG[f.guns[i]];
        for (int i = 0; i < 4; i++) f.ammo[i] = 240;
        f.meds[0] = 3;
        f.nades[0] = f.nades[1] = f.human ? 1 : 0;
        f.scopes = 1;
        f.sight = 0;
        f.slot = 0;
        f.shield = time + 2;
    }

    /** The fallen come back at their own end after a moment. */
    private void rounds(float dt) {
        int left = 0;
        for (Fighter f : fighters) {
            if (f.health > 0) {
                left++;
                continue;
            }
            f.hide -= dt;
            if (f.hide <= -3) enterYard(f);
        }
        alive = left;
    }

    /** Notes a fall in the list everyone sees. */
    private void announce(Fighter f) {
        Feed line = new Feed();
        line.victim = f.name;
        line.victimId = f.id;
        line.killer = f.lastBy == null || f.lastBy == f ? "" : f.lastBy.name;
        line.cause = f.lastCause;
        feed.add(line);
        if (feed.size() > 5) feed.remove(0);
        if (f.you) noteDeath(line);
        if (yard) {
            int side = 1 - (f.team & 1);
            score[side]++;
        }
        f.hide = 0;
    }

    private void noteDeath(Feed line) {
        death = line.killer.isEmpty() ? "Lost to the " + CAUSES[line.cause].toLowerCase()
                : line.killer + " got you with " + CAUSES[line.cause];
    }

    // ---- The training ground ----

    private void practice() {
        phase = PLAY;
        zone = next = 1e7f;
        you.team = 0;
        you.x = 1500;
        you.y = 2620;
        you.guns[0] = RIFLE;
        you.guns[1] = SNIPER;
        you.guns[2] = PISTOL;
        for (int i = 0; i < 3; i++) you.mags[i] = MAG[you.guns[i]];
        you.slot = 0;
        you.scopes = 31;
        // Targets: most stand still at growing distances, some walk to and fro.
        float[][] spots = {{1500, 2150}, {1150, 1750}, {1850, 1450}, {1300, 1000}, {1700, 550}, {1500, 200},
                {1000, 1600}, {2000, 900}, {900, 700}};
        for (int i = 1; i < fighters.size(); i++) {
            Fighter f = fighters.get(i);
            float[] at = spots[(i - 1) % spots.length];
            f.name = "Target " + i;
            f.x = f.dropX = at[0];
            f.y = f.dropY = at[1];
            f.yaw = 1.5708f;
            f.wantX = at[0] + 300;
        }
        for (int gun = PISTOL; gun <= LMG; gun++) racks.add(new float[]{gun, 540 + gun * 130, 2540});
        for (int i = 0; i < 5; i++) racks.add(new float[]{SCOPE + i, 1720 + i * 90, 2540});
        int[] gear = {GRENADE, MOLOTOV, SMOKE, FIRSTAID, VEST + 1, HELMET + 1, REPAIR, GRIP, EXTMAG, WOOD};
        for (int i = 0; i < gear.length; i++) racks.add(new float[]{gear[i], 1720 + i * 90, 2410});
        restock();
    }

    private void restock() {
        for (float[] r : racks) {
            boolean there = false;
            for (Loot l : loot) if (l.code == (int) r[0] && dist(l.x, l.y, r[1], r[2]) < 10) there = true;
            if (!there) drop((int) r[0], 1, r[1], r[2], 0);
        }
    }

    /** Endless supplies, and everyone who falls gets up again. */
    private void drill(float dt) {
        for (int i = 0; i < 4; i++) you.ammo[i] = Math.max(you.ammo[i], 200);
        for (int i = 0; i < 3; i++) you.nades[i] = Math.max(you.nades[i], 3);
        you.wood = Math.max(you.wood, 10);
        restock -= dt;
        if (restock <= 0) {
            restock = 2;
            restock();
        }
        int left = 0;
        for (Fighter f : fighters) {
            if (f.health > 0) {
                left++;
                continue;
            }
            if (f == you) {
                if (f.vehicle != null) leave(f);
                f.health = 100;
                f.x = 1500;
                f.y = 2620;
                f.z = 0;
                f.air = GROUND;
                continue;
            }
            f.hide -= dt;
            if (f.hide <= -3) {
                f.health = 100;
                f.x = f.dropX;
                f.y = f.dropY;
                f.hide = 0;
            }
        }
        alive = left;
    }

    private void dummy(Fighter f, float dt) {
        f.fire = false;
        // The last three walk from side to side.
        if (f.id <= 6) return;
        if (Math.abs(f.x - f.wantX) < 40) f.wantX = f.wantX > f.dropX ? f.dropX - 300 : f.dropX + 300;
        walk(f, f.wantX, f.dropY, dt, false);
    }

    // ---- Grenades and molotovs ----

    /** A throw and its direction packed into one number, so it can be sent to the host. */
    static int throwArg(int kind, float yaw, float pitch) {
        double turn = yaw % (Math.PI * 2);
        if (turn < 0) turn += Math.PI * 2;
        int y = (int) (turn / (Math.PI * 2) * 4095);
        int p = (int) ((Math.max(-1.5f, Math.min(1.5f, pitch)) + 1.5f) / 3 * 4095);
        return (kind & 3) | y << 2 | p << 14;
    }

    private static float argYaw(int arg) { return ((arg >> 2) & 4095) / 4095f * 6.2831855f; }

    private static float argPitch(int arg) { return ((arg >>> 14) & 4095) / 4095f * 3 - 1.5f; }

    private Nade launch(Fighter f, int kind, float yaw, float pitch) {
        Nade n = new Nade();
        n.kind = kind;
        n.from = f;
        n.fuse = kind == 0 ? FUSE : kind == 1 ? 6 : 2.2f;
        float[] eye = {f.x, f.y};
        peek(f, eye);
        n.x = eye[0];
        n.y = eye[1];
        n.z = f.z + eye(f) - 6;
        float lift = Math.min(1.35f, pitch + .22f);
        float flat = (float) Math.cos(lift) * THROW_SPEED;
        n.vx = (float) Math.cos(yaw) * flat;
        n.vy = (float) Math.sin(yaw) * flat;
        n.vz = (float) Math.sin(lift) * THROW_SPEED;
        return n;
    }

    /** One small step of a throw; true if it struck something. */
    private boolean glideNade(Nade n) {
        n.vz -= GRAVITY * TICK;
        float x = n.x + n.vx * TICK, y = n.y + n.vy * TICK, z = n.z + n.vz * TICK;
        if (world.ray(n.x, n.y, n.z, x, y, z) < 1) {
            boolean ex = world.ray(n.x, n.y, n.z, x, n.y, n.z) < 1, ey = world.ray(n.x, n.y, n.z, n.x, y, n.z) < 1;
            boolean ez = world.ray(n.x, n.y, n.z, n.x, n.y, z) < 1;
            if (!ex && !ey && !ez) ex = ey = true;
            if (ex) n.vx *= -.4f;
            if (ey) n.vy *= -.4f;
            if (ez) n.vz *= -.35f;
            return true;
        }
        float ground = world.floor(x, y, n.z);
        n.x = x;
        n.y = y;
        if (z <= ground) {
            n.z = ground;
            n.vz = -n.vz * .35f;
            if (n.vz < 70) n.vz = 0;
            n.vx *= n.vz == 0 ? .93f : .6f;
            n.vy *= n.vz == 0 ? .93f : .6f;
            return true;
        }
        n.z = z;
        return false;
    }

    /** The path a throw would take, as x, y, z triples; returns how many points. */
    int trajectory(Fighter f, int kind, float yaw, float pitch, float[] out) {
        // Rounded exactly as the throw itself will be, so the line cannot part from the grenade.
        int same = throwArg(kind, yaw, pitch);
        Nade n = launch(f, kind, argYaw(same), argPitch(same));
        int count = 0, most = out.length / 3, ticks = (int) (n.fuse / TICK);
        for (int i = 0; i <= ticks && count < most; i++) {
            boolean hit = glideNade(n);
            boolean end = kind == 1 && hit || i == ticks || n.vz == 0 && Math.abs(n.vx) + Math.abs(n.vy) < 30;
            if (i % 4 == 0 || end) {
                out[count * 3] = n.x;
                out[count * 3 + 1] = n.y;
                out[count * 3 + 2] = n.z;
                count++;
            }
            if (end) break;
        }
        return count;
    }

    private void toss(Fighter f, int kind, float yaw, float pitch) {
        if (f.health <= 0 || f.air != GROUND || f.vehicle != null || swimming(f) || phase != PLAY || f.toss > 0 || f.nades[kind] <= 0) return;
        f.nades[kind]--;
        f.toss = 1;
        f.cool = .6f;
        f.reload = f.heal = 0;
        f.emote = -1;
        f.loud = 1;
        nades.add(launch(f, kind, yaw, pitch));
    }

    private void blasts(float dt) {
        for (int i = booms.size() - 1; i >= 0; i--) {
            booms.get(i).age += dt;
            if (booms.get(i).age > .7f) booms.remove(i);
        }
        nadeClock = Math.min(.2f, nadeClock + dt);
        while (nadeClock >= TICK) {
            nadeClock -= TICK;
            for (int i = nades.size() - 1; i >= 0; i--) {
                Nade n = nades.get(i);
                boolean hit = glideNade(n);
                n.fuse -= TICK;
                if (n.kind == 1 && (hit || n.fuse <= 0)) {
                    nades.remove(i);
                    ignite(n);
                } else if (n.kind == 0 && n.fuse <= 0) {
                    nades.remove(i);
                    explode(n);
                } else if (n.kind == 2 && n.fuse <= 0) {
                    nades.remove(i);
                    Smoke s = new Smoke();
                    s.x = n.x;
                    s.y = n.y;
                    s.z = world.floor(n.x, n.y, n.z);
                    s.left = SMOKE_LASTS;
                    smokes.add(s);
                }
            }
        }
        for (int i = smokes.size() - 1; i >= 0; i--) if ((smokes.get(i).left -= dt) <= 0) smokes.remove(i);
        for (int i = blazes.size() - 1; i >= 0; i--) {
            Blaze b = blazes.get(i);
            b.left -= dt;
            b.tick -= dt;
            if (b.left <= 0) {
                blazes.remove(i);
                continue;
            }
            if (b.tick > 0) continue;
            b.tick = .5f;
            for (Vehicle v : vehicles) if (dist(v.x, v.y, b.x, b.y) < FIRE_RADIUS && v.z - b.z < 90) damage(v, 12, b.from);
            for (Fighter f : fighters) {
                if (f.health <= 0 || f.air == PLANE || f != b.from && f.team == b.from.team) continue;
                if (dist(f.x, f.y, b.x, b.y) < FIRE_RADIUS && f.z - b.z > -60 && f.z - b.z < 90) hit(f, f.human && !b.from.human ? 6 : 9, b.from, BY_FIRE);
            }
        }
    }

    private void ignite(Nade n) {
        Blaze b = new Blaze();
        b.x = n.x;
        b.y = n.y;
        b.z = world.floor(n.x, n.y, n.z);
        b.left = 8;
        b.from = n.from;
        blazes.add(b);
        if (dist(you.x, you.y, b.x, b.y) < 3000) heard |= SCATTER_SHOT;
    }

    private void explode(Nade n) {
        Boom boom = new Boom();
        boom.x = n.x;
        boom.y = n.y;
        boom.z = n.z;
        booms.add(boom);
        if (dist(you.x, you.y, n.x, n.y) < 4000) heard |= SNIPER_SHOT;
        for (int i = builds.size() - 1; i >= 0; i--) {
            Build b = builds.get(i);
            if (dist(b.x, b.y, n.x, n.y) < BLAST * .8f && (b.health -= 200) <= 0) unbuild(b);
        }
        for (Vehicle v : vehicles) {
            float d = dist(v.x, v.y, n.x, n.y);
            if (d < BLAST && Math.abs(v.z - n.z) < 200) damage(v, 220 * (1 - d / BLAST), n.from);
        }
        for (Fighter f : fighters) {
            if (f.health <= 0 || f.air == PLANE || f != n.from && f.team == n.from.team) continue;
            float dx = f.x - n.x, dy = f.y - n.y, dz = f.z + tall(f.stance) * .5f - n.z;
            float d = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (d >= BLAST) continue;
            // Walls and floors give cover.
            if (world.ray(n.x, n.y, n.z + 20, f.x, f.y, f.z + tall(f.stance) * .8f) < 1
                    && world.ray(n.x, n.y, n.z + 20, f.x, f.y, f.z + tall(f.stance) * .25f) < 1) continue;
            float damage = 135 * (1 - d / (BLAST + 20)) * (f.stance == PRONE ? .6f : 1) * (1 - .17f * f.vest);
            hit(f, f.human && !n.from.human ? damage * .6f : damage, n.from, BY_GRENADE);
        }
    }

    /** Computer players run from grenades and fire. */
    private boolean flee(Fighter f) {
        float fx = 0, fy = 0;
        boolean danger = false;
        for (Nade n : nades) {
            if (n.kind != 2 && dist(f.x, f.y, n.x, n.y) < BLAST && Math.abs(n.z - f.z) < 150) {
                fx = n.x;
                fy = n.y;
                danger = true;
            }
        }
        for (Blaze b : blazes) {
            if (dist(f.x, f.y, b.x, b.y) < FIRE_RADIUS + 60 && Math.abs(b.z - f.z) < 100) {
                fx = b.x;
                fy = b.y;
                danger = true;
            }
        }
        if (!danger) return false;
        f.yaw = (float) Math.atan2(f.y - fy, f.x - fx);
        f.ahead = 1;
        f.side = 0;
        f.lean = 0;
        f.stance = STAND;
        f.sprint = true;
        f.scoped = false;
        f.path.clear();
        return true;
    }

    /** Lobs something at an enemy who is at a middling distance. */
    private boolean lob(Fighter f, Fighter foe, float to) {
        int kind = f.nades[0] > 0 ? 0 : 1;
        float[] path = new float[3 * 100];
        for (float pitch = -.3f; pitch < .65f; pitch += .15f) {
            int n = trajectory(f, kind, to, pitch, path);
            if (n > 0 && dist(path[n * 3 - 3], path[n * 3 - 2], foe.x, foe.y) < 220) {
                toss(f, kind, to, pitch);
                return true;
            }
        }
        return false;
    }

    private void vehicle(boolean heli, float x, float y) {
        Vehicle v = new Vehicle();
        v.heli = heli;
        // Cars, jeeps and motorbikes take turns, the same on every phone.
        if (!heli) v.kind = vehicles.size() % 5;
        v.x = Math.max(150, Math.min(world.size - 150, x));
        v.y = Math.max(150, Math.min(world.size - 150, y));
        v.goalX = v.x;
        v.goalY = v.y;
        v.health = maxHealth(v);
        vehicles.add(v);
    }

    private Loot drop(int code, int count, float x, float y, float z) {
        Loot l = new Loot();
        l.id = lootId++;
        l.code = code;
        l.count = count;
        l.x = x;
        l.y = y;
        l.z = z;
        loot.add(l);
        return l;
    }

    /** A little pile: usually a gun with its ammunition, or medicine, or gear. */
    private void spawn(World.Spot s) {
        int roll = random.nextInt(100);
        float x = s.x, y = s.y, z = s.z;
        if (roll < 48) {
            int[] odds = {PISTOL, PISTOL, SMG, SMG, SMG, RIFLE, RIFLE, RIFLE, RIFLE, SHOTGUN, SHOTGUN, MARKSMAN, SNIPER, LMG};
            int gun = odds[random.nextInt(odds.length)];
            drop(gun, 1, x, y, z);
            drop(AMMO + USES[gun], gun == SHOTGUN ? 10 : gun == SNIPER ? 10 : 30, x + 30, y + 10, z);
            drop(AMMO + USES[gun], gun == SHOTGUN ? 10 : gun == SNIPER ? 10 : 30, x - 28, y + 14, z);
        } else if (roll < 66) {
            drop(random.nextInt(3) == 0 ? FIRSTAID : BANDAGE, random.nextInt(3) == 0 ? 1 : 3, x, y, z);
            if (random.nextBoolean()) drop(random.nextBoolean() ? DRINK : PILLS, 1, x + 30, y, z);
        } else if (roll < 76) {
            int[] sights = {0, 0, 0, 1, 1, 2, 2, 3, 4};
            drop(SCOPE + sights[random.nextInt(sights.length)], 1, x, y, z);
        } else if (roll < 82) {
            int[] extra = {REPAIR, GRIP, EXTMAG, WOOD, WOOD};
            int pick = extra[random.nextInt(5)];
            drop(pick, pick == WOOD ? 3 : 1, x, y, z);
        } else if (roll < 90) {
            drop((random.nextBoolean() ? VEST : HELMET) + random.nextInt(2), 1, x, y, z);
        } else {
            int[] thrown = {GRENADE, GRENADE, MOLOTOV, SMOKE};
            drop(thrown[random.nextInt(4)], 1 + random.nextInt(2), x, y, z);
        }
    }

    /** Sides in the match when it began. */
    int sides() {
        int count = 0;
        for (int i = 0; i < fighters.size(); i++) {
            boolean first = true;
            for (int j = 0; j < i; j++) if (fighters.get(j).team == fighters.get(i).team) first = false;
            if (first) count++;
        }
        return count;
    }

    /** The person a computer teammate sticks with, or null if it is not one or they are all out. */
    private Fighter leader(Fighter f) {
        if (!squad || yard || training || f.human || f.team != 0) return null;
        for (Fighter o : fighters) if (o.human && o.team == 0 && o.health > 0) return o;
        return null;
    }

    boolean squadAlive() {
        for (Fighter f : fighters) if (f.team == you.team && f.health > 0) return true;
        return false;
    }

    int teams() {
        int count = 0;
        for (int i = 0; i < fighters.size(); i++) {
            Fighter f = fighters.get(i);
            if (f.health <= 0) continue;
            boolean first = true;
            for (int j = 0; j < i; j++) if (fighters.get(j).health > 0 && fighters.get(j).team == f.team) first = false;
            if (first) count++;
        }
        return count;
    }

    boolean won() { return yard ? score[you.team & 1] >= target : onlyMine && (squad || you.health > 0 && alive > 0); }
    boolean onlyMine;
    boolean over() { return yard ? finished() : you.health <= 0 && !recallable(you) || onlyMine; }

    boolean finished() {
        if (training) return false;
        if (yard) return score[0] >= target || score[1] >= target;
        if (teams() <= 1) return true;
        for (Fighter f : fighters) if (f.human && (f.health > 0 || recallable(f))) return false;
        return true;
    }

    float planeX() { return fromX + (toX - fromX) * flown; }
    float planeY() { return fromY + (toY - fromY) * flown; }
    /** Twelve units of height read as one metre on the way down, so the jump starts at 1000 m. */
    static final float ALTITUDE = 12000, SKY_METRE = 12;

    float planeHeight() { return ALTITUDE; }

    static float eye(Fighter f) {
        return f.stance == PRONE ? 24 : f.stance == CROUCH ? 66 : 94;
    }

    static float tall(int stance) {
        return stance == PRONE ? 36 : stance == CROUCH ? 74 : 108;
    }

    /** Where someone's upper body is, which leaning moves to one side. out gets x and y. */
    static void peek(Fighter f, float[] out) {
        out[0] = f.x - (float) Math.sin(f.yaw) * f.lean * 30;
        out[1] = f.y + (float) Math.cos(f.yaw) * f.lean * 30;
    }

    // ---- What a player asks for ----

    void act(Fighter f, int what, int arg) {
        if (f.health <= 0 || f.knocked && what != A_PING) return;
        boolean onFoot = f.air == GROUND && f.vehicle == null;
        if (what == A_THROW) {
            toss(f, Math.min(2, arg & 3), argYaw(arg), argPitch(arg));
        } else if (what == A_JUMP) {
            if (f.air == PLANE) {
                f.air = FALL;
                f.x = planeX();
                f.y = planeY();
                f.z = planeHeight();
                f.vz = -100;
            } else if (onFoot && f.vault <= 0) {
                if (f.slide > 0) {
                    // A slide can be broken off with a jump.
                    f.slide = 0;
                    f.stance = STAND;
                    f.vz = 340;
                } else if (f.stance == STAND && f.z <= world.floor(f.x, f.y, f.z) + 2 && climb(f)) return;
                else if (f.stance != STAND) f.stance = STAND;
                else if (f.z <= world.floor(f.x, f.y, f.z) + 2) f.vz = 340;
            }
        } else if (what == A_CHUTE) {
            if (f.air == FALL) f.air = CHUTE;
        } else if (what == A_CROUCH && onFoot) {
            f.stance = f.stance == CROUCH ? STAND : CROUCH;
        } else if (what == A_PRONE && onFoot) {
            f.stance = f.stance == PRONE ? STAND : PRONE;
            f.slide = 0;
        } else if (what == A_SLIDE && onFoot && f.slide <= 0 && f.stance == STAND) {
            f.slide = .75f;
            f.stance = CROUCH;
        } else if (what == A_REPAIR && onFoot) {
            if (f.repairs > 0 && damaged(f) != null) {
                f.healing = REPAIR;
                f.heal = 4;
                f.reload = 0;
            }
        } else if (what == A_SWAP) {
            for (int i = 1; i <= 3; i++) {
                int next = (Math.max(0, f.slot) + i) % 3;
                if (next == f.slot || f.guns[next] == 0) continue;
                f.slot = next;
                f.reload = f.heal = 0;
                f.cool = .25f;
                f.scoped = false;
                break;
            }
        } else if (what == A_PING) {
            ping(f, arg);
        } else if (what == A_REVIVE && onFoot) {
            Fighter mate = downedNear(f);
            if (mate != null) {
                f.reviving = mate;
                f.reviveLeft = REVIVE;
                f.stance = CROUCH;
                f.reload = f.heal = f.slide = 0;
            }
        } else if (what == A_GIVE && onFoot) {
            give(f, takerNear(f));
        } else if (what == A_BUILD && onFoot) {
            place(f, arg);
        } else if (what == A_RELOAD) {
            reload(f);
        } else if (what == A_SLOT) {
            if (arg < 0 || (arg < 3 && f.guns[arg] != 0)) {
                f.slot = f.slot == arg ? -1 : arg;
                f.reload = f.heal = 0;
                f.cool = .35f;
                f.scoped = false;
            }
        } else if (what == A_PICK && f.air == GROUND) {
            for (int i = 0; i < loot.size(); i++) {
                Loot l = loot.get(i);
                if (l.id == arg && near(f, l)) {
                    take(f, l);
                    break;
                }
            }
        } else if (what == A_USE) {
            int med = arg - BANDAGE;
            if (med < 0 || med > 3 || f.meds[med] <= 0 || f.air != GROUND) return;
            if (med < 2 && f.health >= 100) return;
            f.healing = arg;
            f.heal = med == 0 ? 2.5f : med == 1 ? 5 : 3;
            f.reload = 0;
        } else if (what == A_VEHICLE) {
            if (f.vehicle != null) leave(f);
            else board(f);
        } else if (what == A_SCOPE) {
            // Step through the sights that fit the gun in hand.
            int most = MOST[f.gun()], now = f.sight;
            for (int i = 0; i < 6; i++) {
                now = (now + 1) % 6;
                if (now == 0 || ((f.scopes & (1 << (now - 1))) != 0 && SCOPES[now - 1] <= most)) break;
            }
            f.sight = now;
        }
    }

    /** How many times closer the gun's sight brings things. */
    static float zoom(Fighter f) {
        int gun = f.gun(), most = MOST[gun];
        if (f.sight > 0 && (f.scopes & (1 << (f.sight - 1))) != 0 && SCOPES[f.sight - 1] <= most) return SCOPES[f.sight - 1];
        return 1.4f;
    }

    private void reload(Fighter f) {
        int gun = f.gun();
        if (gun == FISTS || f.reload > 0 || f.mags[f.slot] >= mag(f, gun) || f.ammo[USES[gun]] <= 0) return;
        f.reload = RELOAD[gun];
        f.heal = 0;
    }

    boolean near(Fighter f, Loot l) {
        float dx = f.x - l.x, dy = f.y - l.y;
        return dx * dx + dy * dy < 130 * 130 && Math.abs(f.z - l.z) < 70;
    }

    private void take(Fighter f, Loot l) {
        int code = l.code;
        if (code >= PISTOL && code <= LMG) {
            int slot = code == PISTOL ? 2 : f.guns[0] == 0 ? 0 : f.guns[1] == 0 ? 1 : f.slot == 1 ? 1 : 0;
            if (f.guns[slot] != 0) {
                // Swap: what was held goes on the floor with its rounds kept.
                if (f.guns[slot] == code) return;
                drop(f.guns[slot], 1, f.x + 40, f.y + 20, f.z);
                f.ammo[USES[f.guns[slot]]] += f.mags[slot];
            }
            f.guns[slot] = code;
            int fill = Math.min(mag(f, code), f.ammo[USES[code]]);
            f.mags[slot] = fill;
            f.ammo[USES[code]] -= fill;
            if (f.slot < 0 || f.slot == 2) f.slot = slot;
        } else if (code >= AMMO && code < AMMO + 4) {
            f.ammo[code - AMMO] += l.count;
            for (int i = 0; i < 3; i++) {
                int gun = f.guns[i];
                if (gun == 0 || USES[gun] != code - AMMO || f.mags[i] > 0) continue;
                int fill = Math.min(mag(f, gun), f.ammo[code - AMMO]);
                f.mags[i] = fill;
                f.ammo[code - AMMO] -= fill;
            }
        } else if (code >= BANDAGE && code <= PILLS) {
            f.meds[code - BANDAGE] += l.count;
        } else if (code >= SCOPE && code < SCOPE + 5) {
            f.scopes |= 1 << (code - SCOPE);
            f.sight = code - SCOPE + 1;
        } else if (code >= VEST && code < VEST + 2) {
            if (f.vest >= code - VEST + 1) return;
            f.vest = code - VEST + 1;
        } else if (code == WOOD) {
            f.wood = Math.min(20, f.wood + l.count);
        } else if (code == REPAIR) {
            f.repairs += l.count;
        } else if (code == GRIP) {
            if (f.grip) return;
            f.grip = true;
        } else if (code == EXTMAG) {
            if (f.extmag) return;
            f.extmag = true;
        } else if (code >= GRENADE && code <= SMOKE) {
            f.nades[code - GRENADE] = Math.min(9, f.nades[code - GRENADE] + l.count);
        } else if (code >= HELMET && code < HELMET + 2) {
            if (f.helmet >= code - HELMET + 1) return;
            f.helmet = code - HELMET + 1;
        }
        if (f.you) heard |= PICKUP;
        loot.remove(l);
    }

    Vehicle nearVehicle(Fighter f) {
        for (Vehicle v : vehicles) {
            if (v.health <= 0) continue;
            float dx = v.x - f.x, dy = v.y - f.y;
            float reach = v.boat ? 260 : v.kind == TRUCK ? 175 : 150;
            if (dx * dx + dy * dy < reach * reach && Math.abs(v.z - f.z) < 100) return v;
        }
        return null;
    }

    private void board(Fighter f) {
        Vehicle v = nearVehicle(f);
        if (v == null || f.air != GROUND) return;
        // Enemies cannot climb into a car that is already taken.
        for (Fighter other : v.seats) if (other != null && other.team != f.team) return;
        for (int i = 0; i < seats(v); i++) {
            if (v.seats[i] != null) continue;
            v.seats[i] = f;
            f.vehicle = v;
            f.seat = i;
            f.stance = STAND;
            f.lean = 0;
            f.reload = f.heal = f.slide = 0;
            return;
        }
    }

    private void leave(Fighter f) {
        Vehicle v = f.vehicle;
        if (v == null) return;
        v.seats[f.seat] = null;
        f.vehicle = null;
        float side = f.seat % 2 == 0 ? 90 : -90;
        // Off a boat by a beach, step ashore.
        if (v.boat) {
            for (int k = 0; k < 16; k++) {
                float x = v.x + (float) Math.cos(k * .3927f) * 220, y = v.y + (float) Math.sin(k * .3927f) * 220;
                if (world.wet(x, y) || world.blocked(x, y, 0, RADIUS, tall(STAND))) continue;
                f.x = x;
                f.y = y;
                f.z = f.vz = 0;
                return;
            }
        }
        float[] at = {v.x - (float) Math.sin(v.yaw) * side, v.y + (float) Math.cos(v.yaw) * side};
        world.push(at, v.z, RADIUS, tall(STAND));
        f.x = at[0];
        f.y = at[1];
        f.z = v.z;
        f.vz = 0;
        if (v.heli && v.z - world.floor(f.x, f.y, v.z) > 250) f.air = CHUTE;
    }

    // ---- Each moment ----

    void step(float dt) {
        heard = 0;
        if (finished()) {
            onlyMine = yard ? won() : squadAlive() && teams() <= 1;
            return;
        }
        time += dt;
        for (int i = feed.size() - 1; i >= 0; i--) {
            feed.get(i).age += dt;
            if (feed.get(i).age > 7) feed.remove(i);
        }
        if (phase == WAITING) {
            clock -= dt;
            if (clock <= 0) takeOff();
        } else {
            if (flying) {
                flown += dt / flightTime;
                if (flown >= 1) {
                    flown = 1;
                    flying = false;
                    for (Fighter f : fighters) if (f.air == PLANE) act(f, A_JUMP, 0);
                }
            }
            if (!training && !yard) shrink(dt);
        }
        for (int i = 0; i < fighters.size(); i++) {
            Fighter f = fighters.get(i);
            if (f.health <= 0) continue;
            f.cool -= dt;
            f.hurt = Math.max(0, f.hurt - dt);
            f.loud = Math.max(0, f.loud - dt);
            f.toss = Math.max(0, f.toss - dt);
            if (!f.human) {
                if (training) dummy(f, dt);
                else think(f, dt);
            }
            control(f, dt);
        }
        squadStep(dt);
        for (Vehicle v : vehicles) drive(v, dt);
        fly(dt);
        blasts(dt);
        if (training) {
            drill(dt);
            return;
        }
        if (yard) {
            deaths();
            rounds(dt);
            return;
        }
        if (squad) callBack(dt);
        if (phase == PLAY && !flying) {
            for (Fighter f : fighters) {
                float dx = f.x - zoneX, dy = f.y - zoneY;
                if (f.health > 0 && dx * dx + dy * dy > zone * zone) {
                    f.health -= (.6f + ring) * dt;
                    f.lastBy = null;
                    f.lastCause = BY_ZONE;
                }
            }
        }
        deaths();
        if (supplies < 3 && phase == PLAY && ring > supplies) supply();
        if (phase == PLAY && !flying) hot(dt);
    }

    private void takeOff() {
        phase = PLAY;
        flying = true;
        zoneClock = world.big ? 120 : 80;
        for (Fighter f : fighters) {
            f.air = PLANE;
            f.health = 100;
            f.stance = STAND;
            f.emote = -1;
            f.vz = 0;
            f.x = fromX;
            f.y = fromY;
            f.z = planeHeight();
            if (!f.human) {
                f.jumpAt = .08f + random.nextFloat() * .84f;
                // Most head for a town they can reach from where they jump.
                float px = fromX + (toX - fromX) * f.jumpAt, py = fromY + (toY - fromY) * f.jumpAt, best = 1e9f;
                World.Town pick = null;
                for (World.Town t : world.towns) {
                    float d = dist(px, py, t.x, t.y) * (.4f + random.nextFloat());
                    if (d < best) {
                        best = d;
                        pick = t;
                    }
                }
                float reach = world.big ? 5000 : 3000;
                float tx = pick == null ? px : pick.x + random.nextInt(900) - 450;
                float ty = pick == null ? py : pick.y + random.nextInt(900) - 450;
                float d = dist(px, py, tx, ty);
                if (d > reach) {
                    tx = px + (tx - px) * reach / d;
                    ty = py + (ty - py) * reach / d;
                }
                f.dropX = Math.max(200, Math.min(world.size - 200, tx));
                f.dropY = Math.max(200, Math.min(world.size - 200, ty));
            }
        }
        for (Vehicle v : vehicles) for (int i = 0; i < 4; i++) if (v.seats[i] != null) {
            v.seats[i].vehicle = null;
            v.seats[i] = null;
        }
    }

    private static final float[] RINGS = {.42f, .24f, .13f, .06f, .025f, .003f};

    private void shrink(float dt) {
        if (flying || ring >= RINGS.length) return;
        zoneClock -= dt;
        float scale = world.big ? 1.2f : .9f;
        if (!closing) {
            if (next >= zone - 1) aim();
            if (zoneClock <= 0) {
                closing = true;
                zoneClock = Math.max(20, 55 - ring * 7) * scale;
                startX = zoneX;
                startY = zoneY;
                startR = zone;
            }
        } else {
            float left = Math.max(0, zoneClock), whole = Math.max(20, 55 - ring * 7) * scale, t = 1 - left / whole;
            zoneX = startX + (nextX - startX) * t;
            zoneY = startY + (nextY - startY) * t;
            zone = startR + (next - startR) * t;
            if (zoneClock <= 0) {
                closing = false;
                ring++;
                zoneClock = Math.max(15, 60 - ring * 10) * scale;
            }
        }
    }

    /** Chooses the next circle, inside this one. */
    private void aim() {
        next = world.size * RINGS[ring];
        float room = Math.max(0, Math.min(zone, world.size / 2) - next) * .8f;
        for (int tries = 0; tries < 20; tries++) {
            double a = random.nextDouble() * Math.PI * 2, r = random.nextDouble() * room;
            nextX = Math.max(next, Math.min(world.size - next, zoneX + (float) (Math.cos(a) * r)));
            nextY = Math.max(next, Math.min(world.size - next, zoneY + (float) (Math.sin(a) * r)));
            if (!world.wet(nextX, nextY)) break;
        }
        if (next > world.size / 2) nextX = nextY = world.size / 2;
    }

    private void supply() {
        supplies++;
        float[] at = {nextX + (random.nextFloat() - .5f) * next, nextY + (random.nextFloat() - .5f) * next};
        world.push(at, 0, 60, 108);
        if (world.wet(at[0], at[1])) {
            at[0] = nextX;
            at[1] = nextY;
        }
        Crate c = new Crate();
        c.x = at[0];
        c.y = at[1];
        c.supply = true;
        crates.add(c);
        drop(random.nextBoolean() ? SNIPER : RIFLE, 1, c.x + 50, c.y, 0);
        drop(LMG, 1, c.x + 50, c.y + 60, 0);
        drop(AMMO + 2, 150, c.x + 90, c.y + 60, 0);
        drop(EXTMAG, 1, c.x - 80, c.y - 60, 0);
        drop(GRIP, 1, c.x + 80, c.y - 60, 0);
        drop(SMOKE, 2, c.x - 90, c.y + 50, 0);
        drop(REPAIR, 1, c.x + 90, c.y - 10, 0);
        drop(AMMO + 1, 60, c.x - 50, c.y, 0);
        drop(AMMO + 2, 20, c.x, c.y + 50, 0);
        drop(SCOPE + 3 + random.nextInt(2), 1, c.x, c.y - 50, 0);
        drop(GRENADE, 2, c.x - 70, c.y, 0);
        drop(FIRSTAID, 2, c.x + 35, c.y + 35, 0);
        drop(VEST + 1, 1, c.x - 35, c.y + 35, 0);
        drop(HELMET + 1, 1, c.x - 35, c.y - 35, 0);
    }

    private void hot(float dt) {
        hotLeft = Math.max(0, hotLeft - dt);
        hotClock -= dt;
        if (hotClock > 0 || ring >= 4) return;
        hotClock = world.big ? 170 : 130;
        List<World.Town> inside = new ArrayList<>();
        for (World.Town t : world.towns) if (dist(t.x, t.y, zoneX, zoneY) < zone * .85f) inside.add(t);
        if (inside.isEmpty()) return;
        World.Town t = inside.get(random.nextInt(inside.size()));
        hotX = t.x;
        hotY = t.y;
        hotLeft = HOT_LASTS;
        int[] best = {LMG, SNIPER, RIFLE, MARKSMAN, AMMO + 1, AMMO + 2, AMMO + 2, VEST + 1, HELMET + 1, EXTMAG, GRIP, FIRSTAID, SMOKE, REPAIR};
        for (int code : best) {
            for (int tries = 0; tries < 30; tries++) {
                float x = t.x + random.nextInt(700) - 350, y = t.y + random.nextInt(700) - 350;
                if (world.blocked(x, y, 0, 40, 100) || world.wet(x, y) || world.houseAt(x, y) != null) continue;
                drop(code, code >= AMMO && code < AMMO + 4 ? 90 : 1, x, y, 0);
                break;
            }
        }
    }

    Fighter downedNear(Fighter f) {
        for (Fighter o : fighters) {
            if (o != f && o.team == f.team && o.knocked && o.health > 0 && Math.abs(o.z - f.z) < 70 && dist(o.x, o.y, f.x, f.y) < 130) return o;
        }
        return null;
    }

    /** A teammate close by who is short of something you can spare. */
    Fighter takerNear(Fighter f) {
        for (Fighter o : fighters) {
            if (o == f || o.team != f.team || o.health <= 0 || o.knocked || o.vehicle != null
                    || dist(o.x, o.y, f.x, f.y) > 150 || Math.abs(o.z - f.z) > 70) continue;
            if (spare(f, o, false)) return o;
        }
        return null;
    }

    private void give(Fighter f, Fighter to) {
        if (to != null && spare(f, to, true) && (f.you || to.you)) heard |= PICKUP;
    }

    /** Whether there is something to hand over, and with move set, hands it over. */
    private boolean spare(Fighter f, Fighter to, boolean move) {
        boolean any = false;
        for (int med : new int[]{FIRSTAID - BANDAGE, 0, PILLS - BANDAGE, DRINK - BANDAGE}) {
            if (f.meds[med] > to.meds[med] + 1 || f.meds[med] > 0 && to.meds[med] == 0 && to.health < 100) {
                if (move) {
                    f.meds[med]--;
                    to.meds[med]++;
                }
                any = true;
                break;
            }
        }
        for (int i = 0; i < 4; i++) {
            boolean uses = false;
            for (int gun : to.guns) if (gun != 0 && USES[gun] == i) uses = true;
            if (!uses || to.ammo[i] >= 30 || f.ammo[i] <= to.ammo[i] + 10) continue;
            if (move) {
                int part = Math.min(60, (f.ammo[i] - to.ammo[i]) / 2);
                f.ammo[i] -= part;
                to.ammo[i] += part;
            }
            any = true;
        }
        return any;
    }

    /** Marks what the player is looking at for the rest of the side. */
    private void ping(Fighter f, int arg) {
        int kind = arg & 3;
        float yaw = argYaw(arg), pitch = argPitch(arg);
        float cp = (float) Math.cos(pitch), dx = (float) Math.cos(yaw) * cp, dy = (float) Math.sin(yaw) * cp, dz = (float) Math.sin(pitch);
        float z = f.z + eye(f), far = 7000;
        float t = world.ray(f.x, f.y, z, f.x + dx * far, f.y + dy * far, z + dz * far) * far;
        if (dz < -.001f) t = Math.min(t, z / -dz);
        // Looking level or upward still means "over there".
        if (dz > -.03f) t = Math.min(t, 2500);
        for (int i = pings.size() - 1; i >= 0; i--) if (pings.get(i).from == f.id) pings.remove(i);
        Ping p = new Ping();
        p.kind = kind;
        p.from = f.id;
        p.team = f.team;
        p.serial = ++pinged & 255;
        p.x = Math.max(0, Math.min(world.size, f.x + dx * t));
        p.y = Math.max(0, Math.min(world.size, f.y + dy * t));
        p.z = world.floor(p.x, p.y, Math.max(0, z + dz * t));
        p.left = 12;
        pings.add(p);
        for (Fighter o : fighters) {
            if (o.human || o.team != f.team || o.health <= 0) continue;
            if (kind == 2 || kind == 1) {
                o.wantX = p.x;
                o.wantY = p.y;
                o.pingLeft = 25;
                o.path.clear();
            } else {
                o.alarm = 5;
                o.noiseX = p.x;
                o.noiseY = p.y;
                if (kind == 0) o.yaw = (float) Math.atan2(p.y - o.y, p.x - o.x);
            }
        }
    }

    /** Puts cover up just ahead, squared to the nearest side of the compass. */
    private void place(Fighter f, int kind) {
        if (f.wood <= 0 || f.cool > 0 || kind < 0 || kind > 2 || f.air != GROUND || f.vehicle != null || swimming(f) || phase != PLAY) return;
        int dir = (int) Math.floor((f.yaw + Math.PI / 4) / (Math.PI / 2)) & 3;
        float cx = dir == 0 ? 1 : dir == 2 ? -1 : 0, cy = dir == 1 ? 1 : dir == 3 ? -1 : 0;
        float out = kind == Build.RAMP ? 120 : 75, x = f.x + cx * out, y = f.y + cy * out;
        if (world.wet(x, y) || world.blocked(x, y, f.z, 24, 100)) return;
        for (Fighter o : fighters) if (o != f && o.health > 0 && Math.abs(o.z - f.z) < 90 && dist(o.x, o.y, x, y) < 60) return;
        for (Vehicle v : vehicles) if (Math.abs(v.z - f.z) < 90 && dist(v.x, v.y, x, y) < 110) return;
        for (Build b : builds) if (Math.abs(b.z - f.z) < 40 && dist(b.x, b.y, x, y) < 50) return;
        Build b = new Build();
        b.id = ++built & 0xFFFF;
        b.kind = kind;
        b.dir = dir;
        b.x = x;
        b.y = y;
        b.z = f.z;
        b.health = kind == Build.LOW ? 160 : 240;
        solid(b);
        builds.add(b);
        if (builds.size() > MOST_BUILDS) unbuild(builds.get(0));
        f.wood--;
        f.cool = .4f;
        f.reload = f.heal = 0;
        f.loud = Math.max(f.loud, .6f);
        if (f.you) heard |= PICKUP;
    }

    /** Gives a piece its place in the world. */
    private void solid(Build b) {
        if (b.kind == Build.RAMP) {
            b.slab = world.ramp(b.x - 80, b.y - 80, b.x + 80, b.y + 80, b.z, b.z + 125, b.dir);
        } else {
            float wide = b.dir % 2 == 0 ? 9 : 85, deep = b.dir % 2 == 0 ? 85 : 9;
            b.box = world.build(b.x - wide, b.y - deep, b.x + wide, b.y + deep, b.z, b.z + (b.kind == Build.LOW ? 58 : 130));
        }
    }

    private void unbuild(Build b) {
        world.remove(b.box, b.slab);
        builds.remove(b);
    }

    /** Harm to whatever cover stands at this spot. */
    private void splinter(float x, float y, float z, float amount) {
        for (int i = builds.size() - 1; i >= 0; i--) {
            Build b = builds.get(i);
            World.Box box = b.box;
            if (box == null || x < box.x1 - 3 || x > box.x2 + 3 || y < box.y1 - 3 || y > box.y2 + 3 || z < box.z0 - 3 || z > box.z1 + 3) continue;
            if ((b.health -= amount) <= 0) unbuild(b);
        }
    }

    private void squadStep(float dt) {
        for (int i = pings.size() - 1; i >= 0; i--) if ((pings.get(i).left -= dt) <= 0) pings.remove(i);
        for (Fighter f : fighters) {
            f.pingLeft = Math.max(0, f.pingLeft - dt);
            // Computer teammates hand over what you have run out of.
            if (f.human || !squad || f.team != 0 || f.health <= 0 || f.knocked || (f.helpClock -= dt) > 0) continue;
            f.helpClock = 6;
            for (Fighter o : fighters) {
                if (!o.human || o.team != 0 || o.health <= 0 || o.knocked || dist(o.x, o.y, f.x, f.y) > 150) continue;
                give(f, o);
            }
        }
    }

    boolean swimming(Fighter f) {
        return f.air == GROUND && f.vehicle == null && f.z < 20 && world.wet(f.x, f.y);
    }

    /** People and vehicles are solid: nobody stands inside another. */
    private void bump(Fighter f, float[] at) {
        for (Fighter o : fighters) {
            if (o == f || o.health <= 0 || o.air != GROUND || o.vehicle != null || Math.abs(o.z - f.z) > 80) continue;
            shove(at, o.x, o.y, RADIUS * 2, f.id);
        }
        for (Vehicle v : vehicles) if (Math.abs(v.z - f.z) < 80) shove(at, v.x, v.y, 70, f.id);
    }

    private void shove(float[] at, float x, float y, float room, int id) {
        float dx = at[0] - x, dy = at[1] - y, d = dx * dx + dy * dy;
        if (d >= room * room) return;
        if (d < 1) {
            dx = (float) Math.cos(id);
            dy = (float) Math.sin(id);
            d = 1;
        }
        float by = room / (float) Math.sqrt(d);
        at[0] = x + dx * by;
        at[1] = y + dy * by;
    }

    private void control(Fighter f, float dt) {
        if (f.air == PLANE) {
            f.x = planeX();
            f.y = planeY();
            f.z = planeHeight();
            return;
        }
        if (f.down > 0) {
            // Flat on the ground for a moment: no moving, no shooting.
            f.down -= dt;
            f.ahead = f.side = 0;
            f.fire = false;
            f.stance = f.down > 0 ? PRONE : STAND;
        }
        if (f.knocked) {
            f.fire = f.scoped = false;
            f.stance = PRONE;
            f.lean = 0;
            f.slide = f.heal = f.reload = f.boost = 0;
            boolean helped = false;
            for (Fighter o : fighters) if (o.reviving == f && o.health > 0 && !o.knocked) helped = true;
            if (!helped) f.health -= BLEED * dt;
        }
        if (f.reviving != null) {
            Fighter mate = f.reviving;
            if (f.knocked || f.fire || f.vehicle != null || Math.abs(f.ahead) + Math.abs(f.side) > .3f
                    || !mate.knocked || mate.health <= 0 || dist(f.x, f.y, mate.x, mate.y) > 160) {
                f.reviving = null;
            } else {
                f.stance = CROUCH;
                f.reviveLeft -= dt;
                if (f.reviveLeft <= 0) {
                    mate.knocked = false;
                    mate.health = 30;
                    mate.stance = CROUCH;
                    f.reviving = null;
                    if (f.you || mate.you) heard |= PICKUP;
                }
            }
        }
        float cos = (float) Math.cos(f.yaw), sin = (float) Math.sin(f.yaw);
        float mx = cos * f.ahead - sin * f.side, my = sin * f.ahead + cos * f.side;
        float push = (float) Math.sqrt(mx * mx + my * my);
        if (push > 1) {
            mx /= push;
            my /= push;
            push = 1;
        }
        if (f.air == FALL || f.air == CHUTE) {
            boolean dive = f.air == FALL && f.ahead > .7f;
            float speed = f.air == CHUTE ? 380 : dive ? 800 : 500;
            f.x = Math.max(50, Math.min(world.size - 50, f.x + mx * speed * dt));
            f.y = Math.max(50, Math.min(world.size - 50, f.y + my * speed * dt));
            float fall = f.air == CHUTE ? 420 : dive ? 1100 : 750;
            float ground = world.floor(f.x, f.y, f.z);
            f.z -= fall * dt;
            if (f.air == FALL && f.z - ground < 2400) f.air = CHUTE;
            if (f.z <= ground) {
                f.z = ground;
                f.air = GROUND;
                f.landed = time;
                f.vz = 0;
                float[] at = {f.x, f.y};
                world.push(at, f.z, RADIUS, tall(STAND));
                f.x = at[0];
                f.y = at[1];
            }
            return;
        }
        if (f.vehicle != null) {
            reloading(f, dt);
            if (f.fire && canShoot(f)) fire(f);
            return;
        }
        if (f.vault > 0) {
            f.vault -= dt;
            float t = Math.min(1, 1 - f.vault / VAULT);
            f.x = f.overX + (f.toX - f.overX) * t;
            f.y = f.overY + (f.toY - f.overY) * t;
            f.z = f.overZ + (float) Math.sin(t * Math.PI) * 85;
            f.vz = 0;
            if (f.vault <= 0) f.z = world.floor(f.x, f.y, f.overZ);
            return;
        }
        reloading(f, dt);
        if (f.heal > 0) {
            f.heal -= dt;
            if (f.fire) f.heal = 0;
            else if (f.heal <= 0 && f.healing == REPAIR) {
                Vehicle v = damaged(f);
                if (v != null && f.repairs > 0) {
                    v.health = maxHealth(v);
                    f.repairs--;
                    if (f.you) heard |= PICKUP;
                }
            } else if (f.heal <= 0 && f.meds[f.healing - BANDAGE] > 0) {
                f.meds[f.healing - BANDAGE]--;
                if (f.healing == BANDAGE) f.health = Math.min(100, f.health + 25);
                else if (f.healing == FIRSTAID) f.health = 100;
                else f.boost = Math.min(60, f.boost + (f.healing == DRINK ? 30 : 45));
                if (f.you) heard |= PICKUP;
            }
        }
        if (f.boost > 0) {
            f.boost -= dt * 2;
            f.health = Math.min(100, f.health + dt * 1.6f);
        }

        float speed = f.stance == PRONE ? 75 : f.stance == CROUCH ? 160 : f.sprint && f.ahead > .5f ? 390 : 270;
        if (f.tactical && f.sprint && f.ahead > .5f && f.stance == STAND && f.stamina > 0 && f.heal <= 0 && !swimming(f)) {
            speed = 500;
            f.stamina = Math.max(0, f.stamina - dt / 4);
        } else f.stamina = Math.min(1, f.stamina + dt / 8);
        if (f.gun() == LMG) speed *= .9f;
        if (f.knocked) speed = 40;
        if (f.heal > 0) speed *= .4f;
        if (f.scoped) speed *= .6f;
        if (f.slide > 0) {
            f.slide -= dt;
            mx = cos;
            my = sin;
            speed = 250 + f.slide * 420;
            push = 1;
            if (f.slide <= 0) speed = 160;
        }
        boolean swim = swimming(f);
        if (swim) {
            speed = 140;
            f.stance = STAND;
            f.slide = 0;
            f.lean = 0;
        }
        float tall = tall(f.stance);
        if (push > .05f) {
            float[] at = {f.x, f.y};
            // Small steps, so nobody slips through a thin wall.
            int parts = 1 + (int) (speed * dt / 10);
            for (int i = 0; i < parts; i++) {
                at[0] += mx * speed * dt / parts;
                at[1] += my * speed * dt / parts;
                world.push(at, f.z, RADIUS, tall);
            }
            f.x = at[0];
            f.y = at[1];
        }
        if (phase == WAITING) {
            float dx = f.x - World.ISLE, dy = f.y - World.ISLE, d = (float) Math.sqrt(dx * dx + dy * dy);
            if (d > World.ISLE_R) {
                f.x = World.ISLE + dx * World.ISLE_R / d;
                f.y = World.ISLE + dy * World.ISLE_R / d;
            }
        } else {
            f.x = Math.max(RADIUS, Math.min(world.size - RADIUS, f.x));
            f.y = Math.max(RADIUS, Math.min(world.size - RADIUS, f.y));
        }
        // Anyone standing still inside something is eased out of it too.
        float[] free = {f.x, f.y};
        bump(f, free);
        world.push(free, f.z, RADIUS, tall);
        f.x = free[0];
        f.y = free[1];
        // Up stairs, off ledges and through jumps.
        float ground = world.floor(f.x, f.y, f.z);
        if (f.vz > 0 || f.z > ground + 6) {
            f.vz -= GRAVITY * dt;
            f.z += f.vz * dt;
            if (f.z <= ground && f.vz <= 0) {
                if (f.vz < -620) {
                    f.health -= (-f.vz - 620) * .12f;
                    f.lastBy = null;
                    f.lastCause = BY_FALL;
                }
                f.z = ground;
                f.vz = 0;
            }
        } else {
            f.z = ground;
            f.vz = 0;
        }
        if (f.fire && !swimming(f)) fire(f);
    }

    private void reloading(Fighter f, float dt) {
        if (f.reload <= 0) return;
        f.reload -= dt;
        if (f.reload <= 0 && f.slot >= 0) {
            int gun = f.gun(), kind = USES[gun], fill = Math.min(mag(f, gun) - f.mags[f.slot], f.ammo[kind]);
            f.mags[f.slot] += fill;
            f.ammo[kind] -= fill;
        }
    }

    /** Rounds the gun holds for this person. */
    static int mag(Fighter f, int gun) { return f.extmag ? MAG[gun] * 3 / 2 : MAG[gun]; }

    /** Passengers may use any gun; a driver only one that works in one hand, and a pilot none. */
    boolean canShoot(Fighter f) {
        if (f.vehicle == null || f.seat > 0) return true;
        int gun = f.gun();
        return !f.vehicle.heli && (gun == PISTOL || gun == SMG);
    }

    /** A hurt vehicle close enough to mend, or null. */
    Vehicle damaged(Fighter f) {
        Vehicle v = nearVehicle(f);
        return v != null && v.health < maxHealth(v) ? v : null;
    }

    private void damage(Vehicle v, float amount, Fighter from) {
        if (v.health <= 0) return;
        v.health -= amount;
        if (v.health > 0) return;
        v.health = 0;
        v.speed = v.vx = v.vy = 0;
        Boom boom = new Boom();
        boom.x = v.x;
        boom.y = v.y;
        boom.z = v.z + 40;
        booms.add(boom);
        if (dist(you.x, you.y, v.x, v.y) < 4000) heard |= SNIPER_SHOT;
        for (int i = 0; i < 4; i++) {
            Fighter f = v.seats[i];
            if (f == null) continue;
            leave(f);
            hit(f, 45, from, BY_CAR);
        }
        for (Fighter f : fighters) {
            float d = dist(f.x, f.y, v.x, v.y);
            if (f.health > 0 && f.vehicle == null && f.air == GROUND && d < 260 && Math.abs(f.z - v.z) < 150) hit(f, 50 * (1 - d / 300), from, BY_CAR);
        }
    }

    private static final float VAULT = .45f;

    /** Starts a climb over a fence, crate, rock or window sill just ahead, if there is one. */
    private boolean climb(Fighter f) {
        float c = (float) Math.cos(f.yaw), s = (float) Math.sin(f.yaw);
        if (!world.blocked(f.x + c * 45, f.y + s * 45, f.z, RADIUS, tall(STAND))) return false;
        for (float d = 60; d <= 240; d += 15) {
            float x = f.x + c * d, y = f.y + s * d;
            // Nothing in the way may be taller than the hands can reach.
            if (world.blocked(x, y, f.z + 110 - World.STEP, RADIUS * .5f, 20)) return false;
            if (d >= 90 && !world.blocked(x, y, f.z, RADIUS, tall(STAND)) && !world.wet(x, y)) {
                f.vault = VAULT;
                f.overX = f.x;
                f.overY = f.y;
                f.overZ = f.z;
                f.toX = x;
                f.toY = y;
                f.reload = f.heal = 0;
                return true;
            }
        }
        return false;
    }

    /** Lying still or crawling in long grass, and not shooting. */
    boolean hidden(Fighter o) {
        return o.stance == PRONE && o.air == GROUND && o.vehicle == null && o.loud <= 0 && o.z < 5 && grassy(o.x, o.y);
    }

    boolean grassy(float x, float y) {
        return world.map != World.DESERT && world.map != World.DUNES && !world.wet(x, y) && world.houseAt(x, y) == null;
    }

    private void drive(Vehicle v, float dt) {
        Fighter d = v.seats[0];
        float size = world.size;
        if (v.heli) {
            float lift = 0, ahead = 0, side = 0;
            if (d != null) {
                lift = d.lift;
                ahead = d.ahead;
                side = d.side;
                float off = (float) Math.atan2(Math.sin(d.yaw - v.yaw), Math.cos(d.yaw - v.yaw));
                v.yaw += Math.max(-2.2f * dt, Math.min(2.2f * dt, off));
            }
            float cos = (float) Math.cos(v.yaw), sin = (float) Math.sin(v.yaw);
            float ground = world.floor(v.x, v.y, v.z);
            boolean up = v.z > ground + 20;
            float wantX = up ? (cos * ahead - sin * side) * 1000 : 0, wantY = up ? (sin * ahead + cos * side) * 1000 : 0;
            v.vx += (wantX - v.vx) * Math.min(1, dt * 1.6f);
            v.vy += (wantY - v.vy) * Math.min(1, dt * 1.6f);
            float nx = Math.max(100, Math.min(size - 100, v.x + v.vx * dt));
            float ny = Math.max(100, Math.min(size - 100, v.y + v.vy * dt));
            if (world.blocked(nx, ny, v.z + 40, 90, 90)) v.vx = v.vy = 0;
            else {
                v.x = nx;
                v.y = ny;
            }
            v.z += (d == null ? -350 : lift * 420) * dt;
            v.z = Math.max(world.floor(v.x, v.y, v.z), Math.min(2400, v.z));
            v.spin += dt * (d != null || v.z > ground + 5 ? 22 : 0);
            v.speed = (float) Math.hypot(v.vx, v.vy);
        } else {
            float gas = d == null ? 0 : d.gas, turn = d == null ? 0 : d.turn;
            if (v.health <= 0) v.speed = 0;
            else if (gas > 0) v.speed = Math.min(v.boat ? 1100 : TOP[v.kind], v.speed + (v.boat ? 480 : PICKUP_RATE[v.kind]) * dt);
            else if (gas < 0) v.speed = Math.max(-320, v.speed - 800 * dt);
            else v.speed *= Math.max(0, 1 - dt * 1.4f);
            v.yaw += turn * (v.boat ? 2 : TURNING[v.kind]) * dt * Math.max(-1, Math.min(1, v.speed / 260));
            if (Math.abs(v.speed) > 5) {
                float step = v.speed * dt;
                int parts = 1 + (int) (Math.abs(step) / 20);
                for (int i = 0; i < parts; i++) {
                    float nx = v.x + (float) Math.cos(v.yaw) * step / parts;
                    float ny = v.y + (float) Math.sin(v.yaw) * step / parts;
                    if (nx < 80 || ny < 80 || nx > size - 80 || ny > size - 80 || world.blocked(nx, ny, v.z, v.boat ? 55 : WIDE[v.kind], 80)
                            || world.wet(nx, ny) != v.boat) {
                        v.speed *= -.2f;
                        break;
                    }
                    v.x = nx;
                    v.y = ny;
                }
            }
            v.z = 0;
            if (d != null && Math.abs(v.speed) > 280) {
                for (Fighter o : fighters) {
                    if (o.health <= 0 || o.vehicle != null || o.air != GROUND || o.team == d.team || o.z > 60) continue;
                    if (o.down > 0 || dist(o.x, o.y, v.x, v.y) >= 85) continue;
                    hit(o, Math.min(85, (12 + Math.abs(v.speed) * .055f) * (v.kind == TRUCK ? 1.35f : 1)), d, BY_CAR);
                    o.down = 2;
                    o.stance = PRONE;
                    o.slide = 0;
                    // Thrown clear to the side.
                    float side = (o.x - v.x) * -(float) Math.sin(v.yaw) + (o.y - v.y) * (float) Math.cos(v.yaw) >= 0 ? 1 : -1;
                    float[] at = {o.x - (float) Math.sin(v.yaw) * side * 110, o.y + (float) Math.cos(v.yaw) * side * 110};
                    world.push(at, o.z, RADIUS, tall(PRONE));
                    if (!world.wet(at[0], at[1])) {
                        o.x = at[0];
                        o.y = at[1];
                    }
                    v.speed *= .8f;
                }
            }
        }
        for (Fighter f : v.seats) {
            if (f == null) continue;
            f.x = v.x;
            f.y = v.y;
            f.z = v.z;
            if (f.seat == 0 && !v.heli) f.yaw = f.human ? f.yaw : v.yaw;
        }
    }

    private void hit(Fighter f, float damage, Fighter from, int cause) {
        if (f.health <= 0 || phase == WAITING || time < f.shield) return;
        f.lastBy = from;
        f.lastCause = cause;
        f.health -= damage;
        f.hurt = .2f;
        f.alarm = 4;
        f.noiseX = from.x;
        f.noiseY = from.y;
        if (f.you) heard |= HURT;
        if (f.health <= 0 && knock(f)) return;
        if (f.health <= 0 && f.knocked) {
            f.knocked = false;
            f.gone = true;
        }
        if (f.health <= 0 && f != from) {
            from.kills++;
            if (from.you) {
                kills++;
                heard |= KNOCK;
            }
        }
    }

    private void fire(Fighter f) {
        if (f.cool > 0 || f.air != GROUND || f.vault > 0 || !canShoot(f)) return;
        int gun = f.gun();
        if (gun == FISTS) {
            if (f.vehicle != null) return;
            f.cool = WAIT[0];
            f.loud = .3f;
            for (Fighter o : fighters) {
                if (o == f || o.health <= 0 || o.team == f.team || Math.abs(o.z - f.z) > 70) continue;
                float to = (float) Math.atan2(o.y - f.y, o.x - f.x);
                if (dist(o.x, o.y, f.x, f.y) < RANGE[0] && Math.cos(to - f.yaw) > .6) {
                    hit(o, f.human ? DAMAGE[0] : DAMAGE[0] * .5f, f, FISTS);
                    break;
                }
            }
            return;
        }
        if (f.reload > 0) return;
        if (f.mags[f.slot] <= 0) {
            reload(f);
            return;
        }
        f.mags[f.slot]--;
        f.cool = WAIT[gun];
        f.loud = 2.5f;
        f.emote = -1;
        if (f.you || dist(you.x, you.y, f.x, f.y) < 2600) {
            heard |= gun == PISTOL ? SHOT : gun == SMG || gun == RIFLE || gun == LMG ? RIFLE_SHOT
                    : gun == SHOTGUN ? SCATTER_SHOT : SNIPER_SHOT;
        }
        float spread = SPREAD[gun];
        if (f.stance == PRONE) spread *= .45f;
        else if (f.stance == CROUCH) spread *= .7f;
        if (f.scoped) spread *= .5f;
        if (f.grip && gun != PISTOL && gun != SHOTGUN) spread *= .65f;
        if (f.vehicle != null && f.seat == 0) spread *= 1.8f;
        if (Math.abs(f.ahead) + Math.abs(f.side) > .3f) spread *= 1.7f;
        if (f.vz != 0 || f.slide > 0) spread *= 2.5f;
        float[] eye = {f.x, f.y};
        peek(f, eye);
        int count = gun == SHOTGUN ? 8 : 1;
        for (int i = 0; i < count; i++) {
            Bullet b = new Bullet();
            b.x = eye[0];
            b.y = eye[1];
            b.z = f.z + eye(f);
            float yaw = f.yaw + (random.nextFloat() - .5f) * spread * 2;
            float pitch = f.pitch + (random.nextFloat() - .5f) * spread * 2;
            float flat = (float) Math.cos(pitch) * SPEED[gun];
            b.vx = (float) Math.cos(yaw) * flat;
            b.vy = (float) Math.sin(yaw) * flat;
            b.vz = (float) Math.sin(pitch) * SPEED[gun];
            b.left = RANGE[gun] / SPEED[gun];
            b.damage = f.human ? DAMAGE[gun] : DAMAGE[gun] * (yard ? .5f : .36f);
            b.gun = gun;
            b.fx = f.skin - 12;
            b.head2 = gun == MARKSMAN || gun == SNIPER;
            b.from = f;
            bullets.add(b);
        }
    }

    private void fly(float dt) {
        float[] up = new float[2];
        for (int i = bullets.size() - 1; i >= 0; i--) {
            Bullet b = bullets.get(i);
            float nx = b.x + b.vx * dt, ny = b.y + b.vy * dt, nz = b.z + b.vz * dt;
            float wall = world.ray(b.x, b.y, b.z, nx, ny, nz), best = wall;
            Fighter struck = null;
            boolean head = false;
            float dx = nx - b.x, dy = ny - b.y, long2 = dx * dx + dy * dy;
            for (Fighter f : fighters) {
                if (f == b.from || f.health <= 0 || f.team == b.from.team || f.air == PLANE) continue;
                peek(f, up);
                float t = long2 < 1 ? 0 : Math.max(0, Math.min(1, ((up[0] - b.x) * dx + (up[1] - b.y) * dy) / long2));
                if (t >= best) continue;
                float ox = b.x + dx * t - up[0], oy = b.y + dy * t - up[1];
                float wide = f.vehicle != null ? 70 : f.stance == PRONE ? 34 : RADIUS + 3;
                if (ox * ox + oy * oy > wide * wide) continue;
                float z = b.z + (nz - b.z) * t - f.z, tall = tall(f.stance);
                if (z < 0 || z > tall + 6) continue;
                best = t;
                struck = f;
                head = f.stance != PRONE && z > tall - 24;
            }
            if (struck != null) {
                float damage = b.damage;
                if (struck.vehicle != null) damage *= .5f;
                if (head) damage *= (b.head2 ? 2.2f : 1.8f) * (1 - .18f * struck.helmet);
                else damage *= 1 - .17f * struck.vest;
                // Computer players wear each other down slowly, so there is still a match when you arrive.
                if (!struck.human && !b.from.human) damage *= .3f;
                if (struck.vehicle != null) damage(struck.vehicle, b.damage * .5f, b.from);
                hit(struck, damage, b.from, b.gun);
            } else {
                for (Vehicle v : vehicles) {
                    if (v.health <= 0 || long2 < 1) continue;
                    boolean own = false;
                    for (Fighter f : v.seats) if (f != null && f.team == b.from.team) own = true;
                    if (own) continue;
                    float t = Math.max(0, Math.min(1, ((v.x - b.x) * dx + (v.y - b.y) * dy) / long2));
                    if (t >= best) continue;
                    float ox = b.x + dx * t - v.x, oy = b.y + dy * t - v.y, wide = v.heli ? 100 : v.boat ? 75 : WIDE[v.kind] + 12;
                    float z = b.z + (nz - b.z) * t - v.z;
                    if (ox * ox + oy * oy > wide * wide || z < 0 || z > 115) continue;
                    damage(v, b.damage, b.from);
                    best = t;
                    wall = t;
                }
            }
            if (struck == null && wall < 1 && !builds.isEmpty()) {
                splinter(b.x + (nx - b.x) * wall, b.y + (ny - b.y) * wall, b.z + (nz - b.z) * wall, b.damage);
            }
            b.x = nx;
            b.y = ny;
            b.z = nz;
            b.left -= dt;
            if (struck != null || wall < 1 || nz < 0 || b.left <= 0) bullets.remove(i);
        }
    }

    /** The fallen leave the match, and their things stay where they fell. */
    private void deaths() {
        int left = 0;
        for (Fighter f : fighters) {
            if (f.health <= 0 && !f.knocked) knock(f);
            if (f.knocked && (f.health <= 0 || !standingMate(f))) {
                if (f.lastBy != null && f.lastBy != f) {
                    f.lastBy.kills++;
                    if (f.lastBy.you) {
                        kills++;
                        heard |= KNOCK;
                    }
                }
                f.health = 0;
                f.knocked = false;
                // Out for good: nothing should knock them a second time.
                f.reviving = null;
                announce(f);
                bury(f);
                continue;
            }
            if (f.health > 0) {
                left++;
                continue;
            }
            if (f.air == PLANE) continue;
            if (f.slot != -9) {
                announce(f);
                bury(f);
            }
        }
        alive = left;
        onlyMine = !yard && squadAlive() && teams() <= 1;
    }

    private static final float REVIVE = 5, BLEED = 2.8f;

    private boolean standingMate(Fighter f) {
        for (Fighter o : fighters) if (o != f && o.team == f.team && o.health > 0 && !o.knocked) return true;
        return false;
    }

    /** In a squad match, whoever still has a friend standing goes down before going out. */
    private boolean knock(Fighter f) {
        if (!squad || yard || training || f.knocked || f.gone || f.slot == -9 || f.air != GROUND || f.vehicle != null || swimming(f) || !standingMate(f)) return false;
        f.knocked = true;
        f.health = 100;
        f.stance = PRONE;
        f.slide = f.reload = f.heal = 0;
        f.reviving = null;
        if (f.lastBy != null && f.lastBy.you) heard |= KNOCK;
        return true;
    }

    /** Leaves a fallen fighter's things on the ground, once. */
    private void bury(Fighter f) {
        if (f.slot == -9) return;
                f.deadFor = f.down = 0;
                f.ride = null;
                if (f.vehicle != null) {
                    f.vehicle.seats[f.seat] = null;
                    f.vehicle = null;
                }
                if (yard) {
                    f.slot = -9;
                    f.fire = false;
                    return;
                }
                float z = world.floor(f.x, f.y, f.z);
                Crate c = new Crate();
                c.x = f.x;
                c.y = f.y;
                c.z = z;
                crates.add(c);
                int n = 0;
                for (int i = 0; i < 3; i++) {
                    if (f.guns[i] == 0) continue;
                    spill(f.guns[i], 1, c, n++);
                    f.ammo[USES[f.guns[i]]] += f.mags[i];
                }
                for (int i = 0; i < 4; i++) if (f.ammo[i] > 0) spill(AMMO + i, f.ammo[i], c, n++);
                for (int i = 0; i < 4; i++) if (f.meds[i] > 0) spill(BANDAGE + i, f.meds[i], c, n++);
                for (int i = 0; i < 5; i++) if ((f.scopes & (1 << i)) != 0) spill(SCOPE + i, 1, c, n++);
                for (int i = 0; i < 3; i++) if (f.nades[i] > 0) spill(GRENADE + i, f.nades[i], c, n++);
                if (f.repairs > 0) spill(REPAIR, f.repairs, c, n++);
                if (f.grip) spill(GRIP, 1, c, n++);
                if (f.extmag) spill(EXTMAG, 1, c, n++);
                if (f.vest > 0) spill(VEST + f.vest - 1, 1, c, n++);
                if (f.helmet > 0) spill(HELMET + f.helmet - 1, 1, c, n++);
                // Marks that this one's things have been dropped.
                f.slot = -9;
                f.fire = false;
    }

    private void spill(int code, int count, Crate c, int n) {
        float a = n * 2.4f, r = 34 + n * 3;
        drop(code, count, c.x + (float) Math.cos(a) * r, c.y + (float) Math.sin(a) * r, c.z);
    }

    // ---- The computer players ----

    /** Whether one fighter can see another: nothing solid between eye and body. */
    boolean sees(Fighter a, Fighter b) {
        float[] to = {b.x, b.y};
        peek(b, to);
        float z = a.z + eye(a);
        for (Smoke s : smokes) {
            float dx = to[0] - a.x, dy = to[1] - a.y, long2 = dx * dx + dy * dy, r = s.radius();
            float t = long2 < 1 ? 0 : Math.max(0, Math.min(1, ((s.x - a.x) * dx + (s.y - a.y) * dy) / long2));
            float ox = a.x + dx * t - s.x, oy = a.y + dy * t - s.y;
            if (ox * ox + oy * oy < r * r && z - s.z < 260) return false;
        }
        return world.ray(a.x, a.y, z, to[0], to[1], b.z + tall(b.stance) * .85f) >= 1
                || world.ray(a.x, a.y, z, to[0], to[1], b.z + tall(b.stance) * .45f) >= 1;
    }

    private void think(Fighter f, float dt) {
        f.fire = false;
        f.think -= dt;
        f.alarm -= dt;
        f.hide -= dt;
        if (phase == WAITING) {
            if (f.think <= 0) {
                f.think = 1 + random.nextFloat() * 3;
                f.wantX = World.ISLE + random.nextInt(700) - 350;
                f.wantY = World.ISLE + random.nextInt(700) - 350;
                if (random.nextInt(5) == 0) act(f, A_JUMP, 0);
            }
            walk(f, f.wantX, f.wantY, dt, false);
            return;
        }
        Fighter boss = leader(f);
        if (f.knocked) {
            // Crawl towards a friend.
            f.fire = false;
            f.ahead = f.side = 0;
            for (Fighter o : fighters) {
                if (o == f || o.team != f.team || o.health <= 0 || o.knocked) continue;
                if (dist(o.x, o.y, f.x, f.y) > 90) walk(f, o.x, o.y, dt, false);
                break;
            }
            return;
        }
        if (f.air == PLANE) {
            // Teammates jump when you do.
            if (boss != null ? boss.air != PLANE : flown >= f.jumpAt) act(f, A_JUMP, 0);
            return;
        }
        if (f.air != GROUND) {
            if (boss != null) {
                f.dropX = boss.x + (float) Math.cos(f.id * 2.1f) * 260;
                f.dropY = boss.y + (float) Math.sin(f.id * 2.1f) * 260;
            }
            f.yaw = (float) Math.atan2(f.dropY - f.y, f.dropX - f.x);
            f.ahead = dist(f.x, f.y, f.dropX, f.dropY) > 100 ? 1 : 0;
            f.side = 0;
            f.wantX = f.x;
            f.wantY = f.y;
            return;
        }
        if (f.slot == -1 && f.guns[0] == 0 && f.guns[2] == 0 && time < clock + flightTime + 80 && f.id % 5 == 0) {
            // Some land with a sidearm, so early fights are not only fists.
            f.guns[2] = PISTOL;
            f.mags[2] = MAG[PISTOL];
            f.ammo[0] += 45;
            f.slot = 2;
        }
        // And some carry a sniper rifle, to watch from far off.
        if (!yard && f.guns[0] == 0 && f.id % 9 == 3 && time < clock + flightTime + 80) {
            f.guns[0] = SNIPER;
            f.mags[0] = MAG[SNIPER];
            f.ammo[USES[SNIPER]] += 25;
            f.scopes |= 1;
            f.slot = 0;
        }
        if (boss != null) {
            // Ride along when you drive, and get out when you do.
            if (f.vehicle != null) {
                if (boss.vehicle == f.vehicle) return;
                act(f, A_VEHICLE, 0);
            } else if (boss.vehicle != null && nearVehicle(f) == boss.vehicle) {
                act(f, A_VEHICLE, 0);
                if (f.vehicle != null) return;
            }
        } else if (f.vehicle != null) {
            if (f.seat == 0) steer(f, dt);
            else act(f, A_VEHICLE, 0);
            return;
        }
        if (f.down > 0) return;
        if (flee(f)) return;
        if (rescue(f, dt)) return;
        if (f.wood > 0 && f.hurt > 0 && f.lastBy != null && f.z < 5 && random.nextFloat() < dt * 2.5f
                && dist(f.x, f.y, f.lastBy.x, f.lastBy.y) > 600) {
            f.yaw = (float) Math.atan2(f.lastBy.y - f.y, f.lastBy.x - f.x);
            f.cool = 0;
            place(f, Build.WALL);
        }
        if (f.pingLeft > 0 && f.foe == null && f.alarm <= 0) {
            if (f.think <= 0) {
                f.think = .3f;
                choose(f);
            }
            walk(f, f.wantX, f.wantY, dt, true);
            return;
        }
        if (boss == null && !yard && f.ride != null && fetch(f, dt)) {
            if (f.think <= 0) {
                f.think = .3f;
                choose(f);
            }
            return;
        }
        if (boss == null && !yard && f.foe == null && f.alarm <= 0 && time > f.rideRest && f.think <= 0) {
            f.rideRest = time + 6 + f.id % 5;
            if (pickTrip(f)) {
                float best = world.big ? 1800 : 2600;
                for (Vehicle v : vehicles) {
                    float d = dist(f.x, f.y, v.x, v.y);
                    if (car(v) && v.empty() && v.health > 0 && d < best) {
                        best = d;
                        f.ride = v;
                    }
                }
                if (f.ride != null) {
                    f.rideTime = 22;
                    f.path.clear();
                }
            }
        }

        // Look about. Only a few times a second, which is also their reaction time.
        if (f.think <= 0) {
            f.think = .22f + random.nextFloat() * .16f;
            choose(f);
        }
        Fighter foe = f.foe;
        if (foe != null && (foe.health <= 0 || foe.air == PLANE)) f.foe = foe = null;
        // Left far behind, a teammate gives up a distant fight to catch up.
        if (foe != null && boss != null && dist(f.x, f.y, boss.x, boss.y) > 2500 && dist(f.x, f.y, foe.x, foe.y) > 1500) f.foe = foe = null;
        if (foe == null) {
            f.lean = 0;
            f.scoped = false;
            f.seen = 0;
            if (boss != null && dist(f.x, f.y, boss.x, boss.y) > 450 && (f.path.isEmpty() || f.think > .3f)) {
                route(f, new World.Spot(boss.x + (float) Math.cos(f.id * 2.1f) * 200,
                        boss.y + (float) Math.sin(f.id * 2.1f) * 200, boss.z));
            }
            // With every person on your side out, teammates make for a tower.
            if (boss == null && squad && !yard && f.team == 0 && towersOpen() && fallen() != null) {
                Tower pick = null;
                for (Tower t : towers) if (t.wait <= 8 && (pick == null || dist(f.x, f.y, t.x, t.y) < dist(f.x, f.y, pick.x, pick.y))) pick = t;
                if (pick != null) {
                    if (dist(f.x, f.y, pick.x, pick.y) < 130) {
                        f.ahead = f.side = 0;
                        f.path.clear();
                        return;
                    }
                    if (f.path.isEmpty()) route(f, new World.Spot(pick.x, pick.y, 0));
                }
            }
            travel(f, dt);
            return;
        }

        f.seen += dt;
        float d = dist(f.x, f.y, foe.x, foe.y), dz = foe.z + tall(foe.stance) * .6f - (f.z + eye(f));
        float to = (float) Math.atan2(foe.y - f.y, foe.x - f.x);
        // Turn to the enemy; aim is never perfect and settles the longer they watch.
        float error = (foe.human ? Math.max(f.gun() == SNIPER ? .011f : .024f, .12f - f.seen * .025f) : Math.max(.008f, .09f - f.seen * .03f)) * (foe.stance == PRONE ? 1.5f : 1)
                * (Math.abs(foe.ahead) + Math.abs(foe.side) > .3f ? 1.5f : 1);
        f.yaw = to + (float) Math.sin(time * 3.1f + f.id) * error;
        f.pitch = (float) Math.atan2(dz, d) + (float) Math.cos(time * 2.3f + f.id) * error * .5f;
        int gun = f.gun();
        boolean longGun = gun == MARKSMAN || gun == SNIPER || gun == LMG || gun == RIFLE && f.scopes != 0;
        f.scoped = d > 1200 && gun != FISTS;
        if (f.scoped && f.sight == 0 && f.scopes != 0) act(f, A_SCOPE, 0);

        if (d > 500 && d < 1400 && f.seen > 1.2f && f.toss <= 0 && f.nades[0] + f.nades[1] > 0
                && random.nextFloat() < dt * (foe.human ? .08f : .25f) && lob(f, foe, to)) return;

        if (f.hide > 0) {
            // Getting behind something, then down and patching up.
            if (dist(f.x, f.y, f.wantX, f.wantY) > 40) walk(f, f.wantX, f.wantY, dt, true);
            else {
                f.ahead = f.side = 0;
                if (f.stance == STAND) act(f, A_CROUCH, 0);
                if (f.heal <= 0 && f.meds[1] > 0) act(f, A_USE, FIRSTAID);
                else if (f.heal <= 0 && f.meds[0] > 0) act(f, A_USE, BANDAGE);
            }
            return;
        }
        if (gun == FISTS) {
            walk(f, foe.x, foe.y, dt, true);
            f.yaw = to;
            f.fire = d < 85;
            return;
        }
        boolean far = d > 1800, mid = d > 600;
        if (far && longGun) {
            // Lie down or crouch and take careful shots.
            f.ahead = f.side = 0;
            int want = (f.id % 2 == 0) ? PRONE : CROUCH;
            if (f.stance != want) {
                f.stance = want;
                if (!sees(f, foe)) f.stance = CROUCH;
            }
        } else if (mid) {
            if (world.blocked(f.x + (float) Math.cos(to) * 70, f.y + (float) Math.sin(to) * 70, f.z, 26, 90)) {
                // Behind cover: lean out to one side to shoot.
                f.ahead = f.side = 0;
                f.lean = (time + f.id) % 3 < 1.9f ? (f.id % 2 == 0 ? 1 : -1) : 0;
                if (f.stance == PRONE) f.stance = CROUCH;
            } else {
                f.lean = 0;
                if (f.stance == STAND && f.id % 3 == 0) act(f, A_CROUCH, 0);
                f.ahead = d > 1200 && !longGun ? .8f : 0;
                f.side = (float) Math.sin(time * 1.3f + f.id * 2) > 0 ? .7f : -.7f;
            }
        } else {
            if (f.stance == PRONE) f.stance = STAND;
            f.lean = 0;
            f.ahead = d > 300 ? .5f : d < 140 ? -.6f : 0;
            f.side = (float) Math.sin(time * 2.4f + f.id) > 0 ? 1 : -1;
            if (random.nextFloat() < dt * .5f) act(f, A_JUMP, 0);
            if (f.ahead > 0 && random.nextFloat() < dt * .3f) act(f, A_SLIDE, 0);
        }
        // Fire in bursts once they have had time to react.
        if (f.seen > (foe.human ? gun == SNIPER ? 2.2f : 1.1f : .55f) + (f.id % 5) * .12f && sees(f, foe)) {
            f.fire = far ? (time + f.id * .7f) % 1.6f < .5f : (time + f.id) % 1.2f < .75f;
        }
        if (f.health < 45 && f.hide <= -6 && (f.meds[0] > 0 || f.meds[1] > 0)) {
            f.hide = 7;
            cover(f, to);
        }
    }

    private void cover(Fighter f, float enemyWay) {
        for (int i = 0; i < 12; i++) {
            float a = enemyWay + 1.6f + random.nextFloat() * 3.1f, r = 120 + random.nextInt(280);
            float x = f.x + (float) Math.cos(a) * r, y = f.y + (float) Math.sin(a) * r;
            if (world.blocked(x, y, f.z, 26, 90)) continue;
            f.wantX = x;
            f.wantY = y;
            if (world.ray(x, y, f.z + 60, x + (float) Math.cos(enemyWay) * 500, y + (float) Math.sin(enemyWay) * 500, f.z + 60) < 1) return;
        }
    }

    /** Goes to a knocked teammate and helps them up, unless a fight is too close. */
    private boolean rescue(Fighter f, float dt) {
        if (!squad || yard) return false;
        if (f.reviving != null) {
            f.ahead = f.side = 0;
            f.fire = false;
            return true;
        }
        if (f.foe != null && f.foe.health > 0 && !f.foe.knocked && dist(f.x, f.y, f.foe.x, f.foe.y) < 900) return false;
        Fighter mate = null;
        for (Fighter o : fighters) {
            if (o.team != f.team || !o.knocked || o.health <= 0 || dist(f.x, f.y, o.x, o.y) > 1800) continue;
            boolean taken = false;
            for (Fighter other : fighters) if (other != f && other.reviving == o) taken = true;
            if (!taken) mate = o;
        }
        if (mate == null) return false;
        if (dist(f.x, f.y, mate.x, mate.y) > 90) walk(f, mate.x, mate.y, dt, true);
        else {
            f.ahead = f.side = 0;
            act(f, A_REVIVE, 0);
        }
        return true;
    }

    /** Picks who to fight: the nearest they can see, or have heard. */
    private void choose(Fighter f) {
        Fighter best = null;
        int gun = f.gun();
        float reach = gun == SNIPER ? 7800 : gun == MARKSMAN || gun == LMG ? 5200 : gun == RIFLE && f.scopes != 0 ? 3800 : gun == FISTS ? 700 : 2000;
        float near = reach;
        for (Fighter o : fighters) {
            if (o == f || o.health <= 0 || o.team == f.team || o.air == PLANE) continue;
            // The knocked are left for last.
            float d = dist(f.x, f.y, o.x, o.y) * (o.knocked ? 3 : 1);
            // A short calm after landing, unless you start it.
            if (!yard && o.human && o.loud <= 0 && f.lastBy != o && time < o.landed + (gun == SNIPER ? 90 : 40)) continue;
            // The quiet and low are harder to spot.
            float shows = o.loud > 0 ? 1.4f : o.stance == PRONE ? .3f : o.stance == CROUCH ? .65f : 1;
            if (d >= near || d > reach * shows) continue;
            if (d > 260 && f.lastBy != o && hidden(o)) continue;
            float to = (float) Math.atan2(o.y - f.y, o.x - f.x);
            boolean ahead = Math.cos(to - f.yaw) > .25 || d < 300 || o == f.foe || o.loud > 0 || f.alarm > 0;
            if (!ahead || !sees(f, o)) continue;
            near = d;
            best = o;
        }
        if (best == null) {
            for (Fighter o : fighters) {
                if (o == f || o.team == f.team || o.loud <= 0 || o.health <= 0) continue;
                if (dist(f.x, f.y, o.x, o.y) < 2200 && f.alarm <= 0) {
                    f.alarm = 3;
                    f.noiseX = o.x;
                    f.noiseY = o.y;
                }
            }
        }
        if (best != f.foe) f.seen = 0;
        f.foe = best;
    }

    private void travel(Fighter f, float dt) {
        int gun = f.gun();
        if (gun != FISTS && f.mags[f.slot] < mag(f, gun) / 2 && f.reload <= 0) act(f, A_RELOAD, 0);
        if (f.health < 75 && f.heal <= 0 && f.meds[0] + f.meds[1] > 0 && f.alarm <= 0) act(f, A_USE, f.meds[1] > 0 ? FIRSTAID : BANDAGE);
        if (f.heal > 0) {
            f.ahead = f.side = 0;
            return;
        }
        if (f.stance != STAND && f.alarm <= 0) f.stance = STAND;
        // Take what is underfoot.
        for (int i = loot.size() - 1; i >= 0; i--) {
            Loot l = loot.get(i);
            float dx = f.x - l.x, dy = f.y - l.y;
            if (dx * dx + dy * dy < 80 * 80 && Math.abs(f.z - l.z) < 60 && wants(f, l)) take(f, l);
        }
        boolean danger = dist(f.x, f.y, nextX, nextY) > next * .9f && (closing || zoneClock < 30);
        if (danger) {
            f.goal = null;
            if (f.path.isEmpty()) route(f, new World.Spot(nextX + random.nextInt(300) - 150, nextY + random.nextInt(300) - 150, 0));
        } else if (f.alarm > 0 && gun != FISTS) {
            if (f.path.isEmpty()) route(f, new World.Spot(f.noiseX, f.noiseY, 0));
            if (f.alarm > 2.5f && f.stance == STAND) act(f, A_CROUCH, 0);
        } else if (f.path.isEmpty() && yard) {
            Fighter prey = null;
            for (Fighter o : fighters) {
                if (o.health > 0 && o.team != f.team && (prey == null || dist(f.x, f.y, o.x, o.y) < dist(f.x, f.y, prey.x, prey.y))) prey = o;
            }
            if (prey != null) route(f, new World.Spot(prey.x + random.nextInt(500) - 250, prey.y + random.nextInt(500) - 250, prey.z));
        } else if (f.path.isEmpty()) {
            f.goal = null;
            float best = 2200;
            for (Loot l : loot) {
                if (l.id == f.skip || !wants(f, l)) continue;
                float d = dist(f.x, f.y, l.x, l.y) + Math.abs(l.z - f.z) * 3;
                if (d < best) {
                    best = d;
                    f.goal = l;
                }
            }
            if (f.goal != null) route(f, new World.Spot(f.goal.x, f.goal.y, f.goal.z));
            else {
                double a = random.nextDouble() * Math.PI * 2, r = random.nextDouble() * Math.min(next, 2000) * .8;
                float cx = dist(f.x, f.y, nextX, nextY) > 2500 ? f.x + (nextX - f.x) * .3f : f.x;
                float cy = dist(f.x, f.y, nextX, nextY) > 2500 ? f.y + (nextY - f.y) * .3f : f.y;
                float px = cx + (float) (Math.cos(a) * r), py = cy + (float) (Math.sin(a) * r);
                if (world.wet(px, py)) {
                    px = nextX;
                    py = nextY;
                }
                route(f, new World.Spot(px, py, 0));
            }
        }
        if (f.path.isEmpty()) return;
        World.Spot s = f.path.get(0);
        walk(f, s.x, s.y, dt, f.alarm <= 0);
        if (dist(f.x, f.y, s.x, s.y) < 40) f.path.remove(0);
        // Not getting anywhere: hop, sidestep, or give up on this goal.
        f.stuck += dt;
        if (f.stuck > .6f) {
            if (dist(f.x, f.y, f.lastPX, f.lastPY) < 50) {
                act(f, A_JUMP, 0);
                f.path.clear();
                if (f.goal != null) f.skip = f.goal.id;
                route(f, new World.Spot(f.x + random.nextInt(700) - 350, f.y + random.nextInt(700) - 350, 0));
            }
            f.lastPX = f.x;
            f.lastPY = f.y;
            f.stuck = 0;
        }
    }

    private boolean wants(Fighter f, Loot l) {
        int code = l.code;
        if (code >= PISTOL && code <= LMG) {
            if (code == PISTOL) return f.guns[2] == 0 && f.guns[0] == 0;
            return f.guns[0] == 0 || f.guns[1] == 0 && f.guns[0] != code;
        }
        if (code >= AMMO && code < AMMO + 4) {
            for (int g : f.guns) if (g != 0 && USES[g] == code - AMMO) return f.ammo[code - AMMO] < 90;
            return false;
        }
        if (code >= BANDAGE && code <= PILLS) return f.meds[code - BANDAGE] < 3;
        if (code >= SCOPE && code < SCOPE + 5) return f.guns[0] != 0 && (f.scopes & (1 << (code - SCOPE))) == 0;
        if (code >= VEST && code < VEST + 2) return f.vest < code - VEST + 1;
        if (code == GRENADE || code == MOLOTOV) return f.nades[code - GRENADE] < 2;
        if (code == GRIP) return !f.grip;
        if (code == EXTMAG) return !f.extmag;
        if (code == SMOKE || code == REPAIR) return false;
        if (code == WOOD) return f.wood < 6;
        return f.helmet < code - HELMET + 1;
    }

    /** Way points to a place, going through doors and up stairs where it is in a house. */
    private void route(Fighter f, World.Spot to) {
        f.path.clear();
        World.House in = world.houseAt(f.x, f.y), goal = world.houseAt(to.x, to.y);
        if (in != null && in != goal) {
            if (f.z > World.STEP) {
                for (int k = (int) ((f.z + 20) / World.FLOOR) - 1; k >= 0; k--) stairs(f.path, in, k, false);
            }
            door(f.path, in, to.y > in.y + in.d / 2, false);
        }
        if (goal != null) {
            if (in != goal) door(f.path, goal, f.y > goal.y + goal.d / 2, true);
            int level = (int) ((to.z + 20) / World.FLOOR), now = in == goal ? (int) ((f.z + 20) / World.FLOOR) : 0;
            for (int k = now; k < level && k < goal.floors - 1; k++) stairs(f.path, goal, k, true);
            for (int k = now - 1; k >= level; k--) stairs(f.path, goal, k, false);
        }
        f.path.add(to);
    }

    private void door(List<World.Spot> path, World.House h, boolean south, boolean entering) {
        float x = h.x + h.w / 2, out = south ? h.y + h.d + 50 : h.y - 50, inside = south ? h.y + h.d - 60 : h.y + 60;
        path.add(new World.Spot(x, entering ? out : inside, 0));
        path.add(new World.Spot(x, entering ? inside : out, 0));
    }

    private void stairs(List<World.Spot> path, World.House h, int level, boolean up) {
        float x = level % 2 == 0 ? h.x + World.THICK + 48 : h.x + h.w - World.THICK - 48;
        float low = h.y + h.d - 50, high = h.y + 48;
        path.add(new World.Spot(x, up ? low : high, 0));
        path.add(new World.Spot(x, up ? high : low, 0));
    }

    private void walk(Fighter f, float x, float y, float dt, boolean run) {
        float d = dist(f.x, f.y, x, y);
        if (d < 30) {
            f.ahead = f.side = 0;
            return;
        }
        float to = (float) Math.atan2(y - f.y, x - f.x);
        f.yaw = to;
        f.pitch = 0;
        f.ahead = 1;
        f.side = 0;
        f.sprint = run && d > 400;
    }

    static float dist(float ax, float ay, float bx, float by) {
        float x = ax - bx, y = ay - by;
        return (float) Math.sqrt(x * x + y * y);
    }

    /** Whether the small map may show this fighter: a team mate, someone shooting, or running close by. */
    boolean shows(Fighter f) {
        if (f.team == you.team || training) return true;
        if (f.air != GROUND) return false;
        if (f.loud > 0 && f.gun() != FISTS && dist(f.x, f.y, you.x, you.y) < 5000) return true;
        boolean moving = Math.abs(f.ahead) + Math.abs(f.side) > .3f || f.vehicle != null && Math.abs(f.vehicle.speed) > 100;
        return moving && f.stance == STAND && dist(f.x, f.y, you.x, you.y) < 800;
    }

    // ---- Sharing a match between phones ----

    /** Everything one joining phone needs to draw this moment. */
    void write(DataOutputStream out, Fighter viewer) throws IOException {
        out.writeByte(phase);
        out.writeFloat(clock);
        out.writeFloat(time);
        out.writeBoolean(flying);
        out.writeFloat(flown);
        out.writeFloat(zoneX);
        out.writeFloat(zoneY);
        out.writeFloat(zone);
        out.writeFloat(nextX);
        out.writeFloat(nextY);
        out.writeFloat(next);
        out.writeFloat(zoneClock);
        out.writeByte(ring);
        out.writeBoolean(closing);
        out.writeByte(alive);
        out.writeBoolean(finished());

        List<Fighter> send = new ArrayList<>();
        for (Fighter f : fighters) {
            if (f.human || f.health <= 0 || f.team == viewer.team || dist(f.x, f.y, viewer.x, viewer.y) < (f.loud > 0 ? 8000 : 5000)) send.add(f);
        }
        out.writeByte(send.size());
        for (Fighter f : send) {
            out.writeByte(f.id);
            out.writeFloat(f.x);
            out.writeFloat(f.y);
            out.writeFloat(f.z);
            out.writeFloat(f.yaw);
            out.writeFloat(f.health);
            out.writeByte(f.stance);
            out.writeByte(f.lean);
            out.writeByte(f.air);
            out.writeByte(f.guns[0]);
            out.writeByte(f.guns[1]);
            out.writeByte(f.guns[2]);
            out.writeByte(f.slot);
            out.writeByte(f.look);
            out.writeByte(f.outfit);
            out.writeByte(f.skin);
            out.writeByte(f.emote);
            out.writeByte(f.kills);
            out.writeByte((f.hurt > 0 ? 1 : 0) | (f.loud > 0 ? 2 : 0) | (Math.abs(f.ahead) + Math.abs(f.side) > .3f ? 4 : 0)
                    | (f.knocked ? 8 : 0) | (f.reviving != null ? 16 : 0));
            out.writeByte(f.vehicle == null ? -1 : vehicles.indexOf(f.vehicle));
            out.writeByte(f.seat);
        }
        for (int i = 0; i < 3; i++) {
            out.writeByte(viewer.guns[i]);
            out.writeShort(viewer.mags[i]);
        }
        for (int i = 0; i < 4; i++) {
            out.writeShort(viewer.ammo[i]);
            out.writeByte(viewer.meds[i]);
        }
        out.writeByte(viewer.slot);
        out.writeByte(viewer.scopes);
        out.writeByte(viewer.sight);
        out.writeByte(viewer.vest);
        out.writeByte(viewer.helmet);
        out.writeFloat(viewer.boost);
        out.writeFloat(viewer.heal);
        out.writeFloat(viewer.reload);
        out.writeByte(viewer.nades[0]);
        out.writeByte(viewer.nades[1]);
        out.writeByte(viewer.nades[2]);
        out.writeByte(viewer.repairs);
        out.writeByte((viewer.grip ? 1 : 0) | (viewer.extmag ? 2 : 0));
        out.writeFloat(viewer.stamina);
        out.writeByte(viewer.wood);
        out.writeByte((int) Math.ceil(viewer.reviving != null ? viewer.reviveLeft * 10 : 0));
        int shown = 0;
        for (Ping p : pings) if (p.team == viewer.team) shown++;
        out.writeByte(shown);
        for (Ping p : pings) {
            if (p.team != viewer.team) continue;
            out.writeByte(p.kind);
            out.writeByte(p.from);
            out.writeByte(p.serial);
            out.writeFloat(p.x);
            out.writeFloat(p.y);
            out.writeFloat(p.z);
            out.writeFloat(p.left);
        }
        out.writeByte(builds.size());
        for (Build b : builds) {
            out.writeShort(b.id);
            out.writeByte(b.kind);
            out.writeByte(b.dir);
            out.writeFloat(b.x);
            out.writeFloat(b.y);
            out.writeFloat(b.z);
        }
        out.writeFloat(hotX);
        out.writeFloat(hotY);
        out.writeFloat(hotLeft);
        out.writeByte(Math.min(10, smokes.size()));
        for (int i = 0; i < Math.min(10, smokes.size()); i++) {
            Smoke s = smokes.get(i);
            out.writeFloat(s.x);
            out.writeFloat(s.y);
            out.writeFloat(s.z);
            out.writeFloat(s.left);
        }
        int flying = Math.min(20, nades.size()), burning = Math.min(12, blazes.size()), bangs = Math.min(8, booms.size());
        out.writeByte(towers.size());
        for (Tower t : towers) {
            out.writeByte((int) (t.charge * 10));
            out.writeByte((int) Math.ceil(t.wait));
        }
        out.writeByte((int) Math.min(127, viewer.deadFor));
        out.writeByte((int) Math.ceil(Math.max(0, viewer.down) * 10));
        out.writeByte(score[0]);
        out.writeByte(score[1]);
        out.writeByte(feed.size());
        for (Feed line : feed) {
            out.writeUTF(line.killer);
            out.writeUTF(line.victim);
            out.writeByte(line.cause);
            out.writeByte(line.victimId);
            out.writeFloat(line.age);
        }
        out.writeByte(flying);
        for (int i = 0; i < flying; i++) {
            Nade n = nades.get(i);
            out.writeByte(n.kind);
            out.writeFloat(n.x);
            out.writeFloat(n.y);
            out.writeFloat(n.z);
            out.writeFloat(n.vx);
            out.writeFloat(n.vy);
            out.writeFloat(n.vz);
        }
        out.writeByte(burning);
        for (int i = 0; i < burning; i++) {
            out.writeFloat(blazes.get(i).x);
            out.writeFloat(blazes.get(i).y);
            out.writeFloat(blazes.get(i).z);
            out.writeFloat(blazes.get(i).left);
        }
        out.writeByte(bangs);
        for (int i = 0; i < bangs; i++) {
            out.writeFloat(booms.get(i).x);
            out.writeFloat(booms.get(i).y);
            out.writeFloat(booms.get(i).z);
            out.writeFloat(booms.get(i).age);
        }

        for (Vehicle v : vehicles) {
            out.writeFloat(v.x);
            out.writeFloat(v.y);
            out.writeFloat(v.z);
            out.writeFloat(v.yaw);
            out.writeFloat(v.speed);
            out.writeFloat(v.spin);
            out.writeShort((int) Math.ceil(v.health));
        }
        List<Loot> close = new ArrayList<>();
        for (Loot l : loot) {
            if (close.size() < 90 && dist(l.x, l.y, viewer.x, viewer.y) < 900) close.add(l);
        }
        out.writeShort(close.size());
        for (Loot l : close) {
            out.writeInt(l.id);
            out.writeByte(l.code);
            out.writeShort(l.count);
            out.writeFloat(l.x);
            out.writeFloat(l.y);
            out.writeFloat(l.z);
        }
        int from = Math.max(0, crates.size() - 40);
        out.writeByte(crates.size() - from);
        for (int i = from; i < crates.size(); i++) {
            out.writeFloat(crates.get(i).x);
            out.writeFloat(crates.get(i).y);
            out.writeFloat(crates.get(i).z);
            out.writeBoolean(crates.get(i).supply);
        }
        List<Bullet> seen = new ArrayList<>();
        for (Bullet b : bullets) if (seen.size() < 60 && dist(b.x, b.y, viewer.x, viewer.y) < 5000) seen.add(b);
        out.writeByte(seen.size());
        for (Bullet b : seen) {
            out.writeFloat(b.x);
            out.writeFloat(b.y);
            out.writeFloat(b.z);
            out.writeFloat(b.vx);
            out.writeFloat(b.vy);
            out.writeFloat(b.vz);
            out.writeByte(b.fx);
        }
    }

    private boolean done;
    private final List<Fighter> everyone = new ArrayList<>();

    boolean ended() { return done; }

    /** The joining phone takes the host's word for where everything is. Notes what to play in heard. */
    void read(DataInputStream in) throws IOException {
        if (everyone.isEmpty()) everyone.addAll(fighters);
        float health = you.health;
        int downed = you.kills, shots = bullets.size(), held = carried(you);
        int was = phase;
        phase = in.readByte();
        clock = in.readFloat();
        time = in.readFloat();
        flying = in.readBoolean();
        flown = in.readFloat();
        zoneX = in.readFloat();
        zoneY = in.readFloat();
        zone = in.readFloat();
        nextX = in.readFloat();
        nextY = in.readFloat();
        next = in.readFloat();
        zoneClock = in.readFloat();
        ring = in.readByte();
        closing = in.readBoolean();
        alive = in.readUnsignedByte();
        done = in.readBoolean();

        List<Fighter> now = new ArrayList<>();
        for (int n = in.readUnsignedByte(); n > 0; n--) {
            Fighter f = everyone.get(Math.min(everyone.size() - 1, in.readUnsignedByte()));
            boolean fresh = !fighters.contains(f) || was != phase;
            f.goalX = in.readFloat();
            f.goalY = in.readFloat();
            f.goalZ = in.readFloat();
            float yaw = in.readFloat();
            if (!f.you) f.yaw = yaw;
            f.health = in.readFloat();
            f.stance = in.readByte();
            int lean = in.readByte();
            if (!f.you) f.lean = lean;
            int air = in.readByte();
            if (fresh || air != f.air || f.you && dist(f.x, f.y, f.goalX, f.goalY) > 600) {
                f.x = f.goalX;
                f.y = f.goalY;
                f.z = f.goalZ;
            }
            f.air = air;
            int one = in.readByte(), two = in.readByte(), side = in.readByte(), slot = in.readByte();
            if (!f.you) {
                f.guns[0] = one;
                f.guns[1] = two;
                f.guns[2] = side;
                f.slot = slot < 0 || slot > 2 ? -1 : slot;
            }
            f.look = in.readByte();
            f.outfit = in.readByte();
            f.skin = in.readByte();
            f.emote = in.readByte();
            f.kills = in.readUnsignedByte();
            int flags = in.readByte();
            f.hurt = (flags & 1) != 0 ? .15f : 0;
            f.loud = (flags & 2) != 0 ? 1 : 0;
            if (!f.you) f.ahead = (flags & 4) != 0 ? 1 : 0;
            f.knocked = (flags & 8) != 0;
            f.reviving = (flags & 16) != 0 ? f : null;
            int ride = in.readByte();
            f.seat = in.readByte();
            f.vehicle = ride < 0 || ride >= vehicles.size() ? null : vehicles.get(ride);
            now.add(f);
        }
        fighters.clear();
        fighters.addAll(now);
        for (int i = 0; i < 3; i++) {
            you.guns[i] = in.readByte();
            you.mags[i] = in.readShort();
        }
        for (int i = 0; i < 4; i++) {
            you.ammo[i] = in.readShort();
            you.meds[i] = in.readByte();
        }
        you.slot = in.readByte();
        you.scopes = in.readByte();
        you.sight = in.readByte();
        you.vest = in.readByte();
        you.helmet = in.readByte();
        you.boost = in.readFloat();
        you.heal = in.readFloat();
        you.reload = in.readFloat();
        you.nades[0] = in.readByte();
        you.nades[1] = in.readByte();
        you.nades[2] = in.readByte();
        you.repairs = in.readByte();
        int extras = in.readByte();
        you.grip = (extras & 1) != 0;
        you.extmag = (extras & 2) != 0;
        you.stamina = in.readFloat();
        you.wood = in.readByte();
        you.reviveLeft = in.readByte() / 10f;
        pings.clear();
        for (int n = in.readUnsignedByte(); n > 0; n--) {
            Ping p = new Ping();
            p.kind = in.readByte();
            p.from = in.readUnsignedByte();
            p.serial = in.readUnsignedByte();
            p.team = you.team;
            p.x = in.readFloat();
            p.y = in.readFloat();
            p.z = in.readFloat();
            p.left = in.readFloat();
            pings.add(p);
        }
        List<Build> standing = new ArrayList<>();
        for (int n = in.readUnsignedByte(); n > 0; n--) {
            Build b = new Build();
            b.id = in.readUnsignedShort();
            b.kind = in.readByte();
            b.dir = in.readByte();
            b.x = in.readFloat();
            b.y = in.readFloat();
            b.z = in.readFloat();
            Build had = null;
            for (Build o : builds) if (o.id == b.id) had = o;
            if (had == null) solid(b);
            standing.add(had == null ? b : had);
        }
        for (Build o : new ArrayList<>(builds)) if (!standing.contains(o)) unbuild(o);
        builds.clear();
        builds.addAll(standing);
        hotX = in.readFloat();
        hotY = in.readFloat();
        hotLeft = in.readFloat();
        smokes.clear();
        for (int n = in.readUnsignedByte(); n > 0; n--) {
            Smoke s = new Smoke();
            s.x = in.readFloat();
            s.y = in.readFloat();
            s.z = in.readFloat();
            s.left = in.readFloat();
            smokes.add(s);
        }
        for (int i = 0, n = in.readUnsignedByte(); i < n; i++) {
            float charge = in.readUnsignedByte() / 10f, wait = in.readUnsignedByte();
            if (i < towers.size()) {
                towers.get(i).charge = charge;
                towers.get(i).wait = wait;
            }
        }
        you.deadFor = in.readByte();
        you.down = in.readByte() / 10f;
        score[0] = in.readByte();
        score[1] = in.readByte();
        feed.clear();
        for (int n = in.readUnsignedByte(); n > 0; n--) {
            Feed line = new Feed();
            line.killer = in.readUTF();
            line.victim = in.readUTF();
            line.cause = Math.max(0, Math.min(CAUSES.length - 1, in.readByte()));
            line.victimId = in.readUnsignedByte();
            line.age = in.readFloat();
            feed.add(line);
            if (line.victimId == you.id) noteDeath(line);
        }
        nades.clear();
        for (int n = in.readUnsignedByte(); n > 0; n--) {
            Nade g = new Nade();
            g.kind = in.readByte();
            g.x = in.readFloat();
            g.y = in.readFloat();
            g.z = in.readFloat();
            g.vx = in.readFloat();
            g.vy = in.readFloat();
            g.vz = in.readFloat();
            nades.add(g);
        }
        blazes.clear();
        for (int n = in.readUnsignedByte(); n > 0; n--) {
            Blaze b = new Blaze();
            b.x = in.readFloat();
            b.y = in.readFloat();
            b.z = in.readFloat();
            b.left = in.readFloat();
            blazes.add(b);
        }
        int before = booms.size();
        booms.clear();
        for (int n = in.readUnsignedByte(); n > 0; n--) {
            Boom b = new Boom();
            b.x = in.readFloat();
            b.y = in.readFloat();
            b.z = in.readFloat();
            b.age = in.readFloat();
            booms.add(b);
        }
        if (booms.size() > before) heard |= SNIPER_SHOT;
        kills = you.kills;

        for (int i = 0; i < vehicles.size(); i++) {
            Vehicle v = vehicles.get(i);
            v.goalX = in.readFloat();
            v.goalY = in.readFloat();
            v.goalZ = in.readFloat();
            v.yaw = in.readFloat();
            v.speed = in.readFloat();
            v.spin = in.readFloat();
            v.health = in.readShort();
            for (int s = 0; s < 4; s++) v.seats[s] = null;
        }
        for (Fighter f : fighters) if (f.vehicle != null && f.seat >= 0 && f.seat < 4) f.vehicle.seats[f.seat] = f;
        loot.clear();
        for (int n = in.readShort(); n > 0; n--) {
            Loot l = new Loot();
            l.id = in.readInt();
            l.code = in.readByte();
            l.count = in.readShort();
            l.x = in.readFloat();
            l.y = in.readFloat();
            l.z = in.readFloat();
            loot.add(l);
        }
        crates.clear();
        for (int n = in.readUnsignedByte(); n > 0; n--) {
            Crate c = new Crate();
            c.x = in.readFloat();
            c.y = in.readFloat();
            c.z = in.readFloat();
            c.supply = in.readBoolean();
            crates.add(c);
        }
        bullets.clear();
        for (int n = in.readUnsignedByte(); n > 0; n--) {
            Bullet b = new Bullet();
            b.x = in.readFloat();
            b.y = in.readFloat();
            b.z = in.readFloat();
            b.vx = in.readFloat();
            b.vy = in.readFloat();
            b.vz = in.readFloat();
            b.fx = in.readByte();
            bullets.add(b);
        }
        boolean mates = false, others = false;
        for (Fighter f : fighters) {
            if (f.health <= 0) continue;
            if (f.team == you.team) mates = true;
        }
        onlyMine = yard ? done && won() : done && mates;
        if (you.health < health - .5f) heard |= HURT;
        if (carried(you) > held || you.health > health + 3) heard |= PICKUP;
        if (you.kills > downed) heard |= KNOCK;
        if (bullets.size() > shots) heard |= RIFLE_SHOT;
    }

    private static int carried(Fighter f) {
        int sum = f.scopes + f.vest + f.helmet + f.nades[0] + f.nades[1] + f.nades[2] + f.repairs + (f.grip ? 1 : 0) + (f.extmag ? 1 : 0);
        for (int m : f.meds) sum += m;
        for (int a : f.ammo) sum += a;
        for (int i = 0; i < 3; i++) sum += f.guns[i] * 100 + f.mags[i];
        return sum;
    }

    /** Smooths the joining phone's picture between messages from the host. */
    void glide(float dt) {
        float part = Math.min(1, dt * 14);
        for (Fighter f : fighters) {
            f.x += (f.goalX - f.x) * part;
            f.y += (f.goalY - f.y) * part;
            f.z += (f.goalZ - f.z) * part;
        }
        for (Vehicle v : vehicles) {
            v.x += (v.goalX - v.x) * part;
            v.y += (v.goalY - v.y) * part;
            v.z += (v.goalZ - v.z) * part;
            if (v.heli) v.spin += dt * 20;
        }
        for (Bullet b : bullets) {
            b.x += b.vx * dt;
            b.y += b.vy * dt;
            b.z += b.vz * dt;
        }
        for (Nade n : nades) {
            n.x += n.vx * dt;
            n.y += n.vy * dt;
            n.z = Math.max(0, n.z + n.vz * dt);
        }
        for (Boom b : booms) b.age += dt;
    }
}
