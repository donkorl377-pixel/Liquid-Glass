package com.liquid.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.opengl.GLES20;
import android.opengl.GLSurfaceView;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import javax.microedition.khronos.egl.EGL10;
import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.egl.EGLDisplay;
import javax.microedition.khronos.opengles.GL10;

/**
 * Glass Strike 3D: lobby, matchmaking and the match itself, alone or with up to three friends
 * over Bluetooth. The host's phone works the match out; Arena holds the rules.
 */
public class Strike3DActivity extends Activity implements GLSurfaceView.Renderer, Link.Listener {
    static final int LOBBY = 0, MATCHING = 1, FOUND = 2, MATCH = 3;

    final Object lock = new Object();
    final View3D view = new View3D();
    private GLSurfaceView world;
    Hud hud;
    SharedPreferences prefs;
    Controls controls;

    // Everything below is guarded by lock.
    Arena arena;
    volatile int screen = LOBBY;
    int map, look, earned, place;
    /** 0 the big survival match, 1 one against one, 2 four against four. */
    int mode;
    /** The vehicle on show in the lobby. */
    int showRide;
    /** Rank points from the last match, and the rank it lifted you to, or -1. */
    int gained, rankUp = -1;
    /** Stopped waiting to be recalled. */
    boolean gaveUp;

    /** This month's rank points; a new month starts everyone from nothing. */
    int points() {
        int season = Rank.season(java.util.Calendar.getInstance());
        if (prefs.getInt("season", -1) != season) {
            int before = prefs.getInt("points", 0);
            android.content.SharedPreferences.Editor edit = prefs.edit().putInt("season", season);
            // Points earned before seasons existed count for this first month.
            if (prefs.contains("season")) {
                edit.putInt("points", 0).putInt("lastPoints", before);
                reward(edit, Rank.of(before));
            }
            edit.apply();
        }
        return prefs.getInt("points", 0);
    }

    /** What last month's rank wins: coins from Silver up, and things that cannot be bought. */
    private void reward(android.content.SharedPreferences.Editor edit, int tier) {
        if (tier < 1) return;
        java.util.Set<String> mine = new java.util.HashSet<>(prefs.getStringSet("owned", new java.util.HashSet<String>()));
        String words = tier * 100 + " coins";
        if (tier >= 2) { mine.add("helm8"); words += ", Gold laurel"; }
        if (tier >= 4) { mine.add("pack7"); words += ", Champion wings"; }
        if (tier >= 6) { mine.add("emote12"); words += ", Champion dance"; }
        edit.putStringSet("owned", mine).putInt("coins", prefs.getInt("coins", 0) + tier * 100)
                .putString("rewardNote", Rank.NAMES[tier] + " reward: " + words);
    }
    boolean squadMode, sound, autoPick, paid, accepted, holdPeek, holdScope;
    /** The throw being aimed, or -1. */
    int throwing = -1;
    float sensitivity, waited;
    int found, wanted;
    private int quality;
    private volatile boolean paused;
    float lobbyShift, lobbyTurn = 8, emoteFor, clock;
    int emote = -1;
    private long last;
    private int lastAir;
    private float aspect = 2f, since, picking;

    // What the thumbs are doing.
    float moveX, moveY, yaw, pitch, gas, steer, lift;
    boolean firing, scoped, running;
    int lean;

    // Playing with friends.
    private static final int HELLO = 1, INPUT = 2, START = 3, SNAP = 4, END = 5, ACT = 6, ROOM = 7,
            MATCHED = 8, READY = 9, VOICE = 10, VERSION = 11;

    static class Player {
        boolean here, ready;
        String name = "";
        int look, outfit, skin = 9, id = -1;
        int[] style = Shop.plain();
    }

    Link link;
    /** The friends, by the line they are on (on a joining phone: everyone in the room, host first). */
    final Player[] friends = {new Player(), new Player(), new Player(), new Player()};
    int roomSize, myPlace;
    String notice = "";

    private SoundPool sounds;
    private final int[] ids = new int[9];
    private MediaPlayer music;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= 28) {
            WindowManager.LayoutParams full = getWindow().getAttributes();
            full.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            getWindow().setAttributes(full);
        }
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        prefs = getSharedPreferences("shooter", Context.MODE_PRIVATE);
        controls = new Controls(prefs);
        map = Math.max(0, Math.min(World.ISLAND, prefs.getInt("map", 3)));
        if (map == World.TRAINING) map = 3;
        mode = Math.max(0, Math.min(2, prefs.getInt("mode", 0)));
        showRide = Math.max(0, Math.min(2, prefs.getInt("showRide", 0)));
        look = Math.max(0, Math.min(2, prefs.getInt("look", 0)));
        sound = prefs.getBoolean("sound", true);
        squadMode = prefs.getBoolean("squad", true);
        autoPick = prefs.getBoolean("auto", true);
        holdPeek = prefs.getBoolean("holdPeek", false);
        holdScope = prefs.getBoolean("holdScope", false);
        sensitivity = prefs.getFloat("sens", 1);
        quality = prefs.getInt("quality", 1);
        view.quality = quality;
        arena = new Arena(1, 0, 1, 1, false);
        loadSounds();

        world = new GLSurfaceView(this);
        world.setEGLContextClientVersion(2);
        world.setEGLConfigChooser(this::config);
        world.setRenderer(this);
        hud = new Hud(this);
        FrameLayout all = new FrameLayout(this);
        all.addView(world);
        all.addView(hud);
        setContentView(all);
    }

    /** Deeper depth where the phone has it, so far-off roads and floors do not flicker. */
    private EGLConfig config(EGL10 egl, EGLDisplay display) {
        for (int depth : new int[]{24, 16}) {
            int[] want = {EGL10.EGL_RED_SIZE, 8, EGL10.EGL_GREEN_SIZE, 8, EGL10.EGL_BLUE_SIZE, 8,
                    EGL10.EGL_DEPTH_SIZE, depth, EGL10.EGL_RENDERABLE_TYPE, 4, EGL10.EGL_NONE};
            EGLConfig[] out = new EGLConfig[1];
            int[] count = new int[1];
            if (egl.eglChooseConfig(display, want, out, 1, count) && count[0] > 0) return out[0];
        }
        throw new IllegalStateException("No 3D surface");
    }

    int quality() { return quality; }

    void setQuality(int to) {
        quality = view.quality = to;
        prefs.edit().putInt("quality", to).apply();
    }

    static int index(Shop.Item item) {
        for (int i = 0; i < Shop.ITEMS.length; i++) if (Shop.ITEMS[i] == item) return i;
        return 0;
    }

    /** What is in use for a kind of item; the free one unless another was chosen. */
    Shop.Item worn(int kind, int who) {
        Shop.Item chosen = Shop.find(prefs.getString("wear" + kind + (kind == Shop.OUTFIT ? "_" + who : ""), ""));
        return chosen != null ? chosen : Shop.shelf(kind, who).get(0);
    }

    /** The numbers of the face, hair, helmet, bag, chute and ride in use. */
    int[] myStyle() {
        int[] style = new int[Shop.STYLES];
        for (int i = 0; i < Shop.STYLES; i++) style[i] = index(worn(Shop.FACE + i, look));
        return style;
    }

    private static void writeStyle(DataOutputStream out, int[] style) throws IOException {
        for (int v : style) out.writeByte(v);
    }

    private static int[] readStyle(DataInputStream in) throws IOException {
        int[] style = new int[Shop.STYLES];
        for (int i = 0; i < Shop.STYLES; i++) style[i] = index(Shop.of(in.readUnsignedByte(), Shop.FACE + i));
        return style;
    }

    /** Computer players get hair, helmets and bags too, the same on every phone. */
    private static void varied(Arena arena, int humans) {
        for (int i = humans; i < arena.fighters.size(); i++) {
            int[] style = Shop.plain();
            style[1] += i % 3 == 0 ? (i / 3) % 5 + 1 : 0;
            style[2] += i % 4 == 0 ? (i / 4) % 3 + 1 : 0;
            style[3] += i % 5 == 0 ? (i / 5) % 2 + 1 : 0;
            style[4] += i % 5;
            arena.fighters.get(i).style = style;
        }
    }

    String myName() {
        return prefs.getString("name", "Player");
    }

    boolean hosting() { return link != null && link.hosting && !link.closed; }

    boolean joined() { return link != null && !link.hosting && link.open(); }

    int friendCount() {
        if (joined()) return Math.max(0, roomSize - 1);
        return hosting() ? link.count() : 0;
    }

    // ---- Matchmaking ----

    int matchMap() { return mode == 0 ? map : World.ARENA; }

    private int crowd() {
        if (mode != 0) return mode == 1 ? 2 : 8;
        return map == World.VALLEY || map == World.DUNES || map == World.ISLAND ? 40 : 20;
    }

    void findMatch() {
        if (joined()) return;
        screen = MATCHING;
        waited = 0;
        found = 1 + friendCount();
        wanted = crowd();
        accepted = false;
    }

    void cancelMatch() {
        screen = LOBBY;
        if (hosting()) {
            link.sendAll(pack(END, null), false);
        }
    }

    private void matched() {
        screen = FOUND;
        waited = 0;
        accepted = false;
        for (Player p : friends) p.ready = false;
        sound(5);
        if (hosting()) link.sendAll(pack(MATCHED, out -> {
            out.writeByte(map);
            out.writeByte(mode);
        }), false);
    }

    void accept() {
        accepted = true;
        if (joined()) link.send(0, pack(READY, null), false);
    }

    private void waiting(float dt) {
        if (joined()) return;
        waited += dt;
        if (screen == MATCHING) {
            // The players fill in over a few seconds, quickly at first.
            found = Math.min(wanted, Math.max(found, (int) (wanted * Math.sqrt(waited / 4f))));
            if (waited > 4.4f) matched();
        } else {
            boolean everyone = accepted;
            if (hosting()) for (int i = 0; i < Link.FRIENDS; i++) if (link.has(i) && !friends[i].ready) everyone = false;
            if (everyone || accepted && waited > 10) begin();
            else if (waited > 10) cancelMatch();
        }
    }

    /** Makes the match and sends everyone to the waiting island. */
    private void begin() {
        int humans = 1;
        if (hosting()) {
            for (int i = 0; i < Link.FRIENDS; i++) if (link.has(i)) friends[i].id = humans++;
        }
        long seed = System.nanoTime();
        Arena next = new Arena(seed, matchMap(), Math.max(crowd(), humans), humans, squadMode);
        dress(next.fighters.get(0), myName(), look, index(worn(Shop.OUTFIT, look)), index(worn(Shop.SKIN, look)), myStyle());
        if (hosting()) {
            for (int i = 0; i < Link.FRIENDS; i++) {
                if (!link.has(i)) continue;
                Player p = friends[i];
                dress(next.fighters.get(p.id), p.name, p.look, p.outfit, p.skin, p.style);
            }
            for (int i = 0; i < Link.FRIENDS; i++) {
                if (!link.has(i)) continue;
                final int to = friends[i].id, people = humans;
                link.send(i, pack(START, out -> {
                    out.writeLong(seed);
                    out.writeByte(map);
                    out.writeByte(mode);
                    out.writeBoolean(squadMode);
                    out.writeByte(next.total);
                    out.writeByte(people);
                    out.writeByte(to);
                    for (int h = 0; h < people; h++) {
                        Arena.Fighter f = next.fighters.get(h);
                        out.writeUTF(f.name);
                        out.writeByte(f.look);
                        out.writeByte(f.outfit);
                        out.writeByte(f.skin);
                        writeStyle(out, f.style);
                    }
                }), false);
            }
        }
        varied(next, humans);
        enter(next);
    }

    /** Practice alone: every weapon to hand and targets that do not shoot back. */
    void startTraining() {
        if (hosting() || joined()) return;
        Arena next = new Arena(System.nanoTime(), World.TRAINING, 10, 1, false);
        dress(next.fighters.get(0), myName(), look, index(worn(Shop.OUTFIT, look)), index(worn(Shop.SKIN, look)), myStyle());
        for (int i = 1; i < next.fighters.size(); i++) {
            Arena.Fighter f = next.fighters.get(i);
            f.look = i % 3;
            f.outfit = f.look * 3;
        }
        varied(next, 1);
        enter(next);
        yaw = next.you.yaw = -1.5708f;
    }

    private static void dress(Arena.Fighter f, String name, int look, int outfit, int skin, int[] style) {
        f.style = style;
        f.name = name;
        f.look = look;
        f.outfit = outfit;
        f.skin = skin;
    }

    private void enter(Arena next) {
        gaveUp = false;
        arena = next;
        screen = MATCH;
        paid = scoped = firing = running = false;
        moveX = moveY = gas = steer = lift = 0;
        lean = 0;
        throwing = -1;
        lastAir = Arena.GROUND;
        emote = -1;
        emoteFor = 0;
        yaw = (float) Math.atan2(World.ISLE - next.you.y, World.ISLE - next.you.x);
        pitch = -.12f;
        next.you.yaw = yaw;
        hud.matchStarted();
    }

    void toLobby() {
        screen = LOBBY;
        arena = new Arena(1, 0, 1, 1, false);
        emote = -1;
    }

    /** Leaves a match part way through. */
    void leave() {
        if (hosting()) link.sendAll(pack(END, null), false);
        if (joined()) {
            disconnect();
            notice = "You left the match";
        }
        toLobby();
    }

    // ---- Messages between phones ----

    private interface Body {
        void write(DataOutputStream out) throws IOException;
    }

    private byte[] pack(int kind, Body body) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeByte(kind);
            if (body != null) body.write(out);
            return bytes.toByteArray();
        } catch (IOException e) {
            return new byte[]{0};
        }
    }

    /** Tells the host who has joined, and with which character. */
    void hello() {
        if (!joined()) return;
        String name = myName();
        int who = look, outfit = index(worn(Shop.OUTFIT, look)), skin = index(worn(Shop.SKIN, look));
        int[] style = myStyle();
        link.send(0, pack(HELLO, out -> {
            out.writeByte(VERSION);
            out.writeUTF(name);
            out.writeByte(who);
            out.writeByte(outfit);
            out.writeByte(skin);
            writeStyle(out, style);
        }), false);
    }

    /** Tells every friend who is in the room. */
    void room() {
        if (!hosting()) return;
        for (int to = 0; to < Link.FRIENDS; to++) {
            if (!link.has(to)) continue;
            final int me = to;
            link.send(to, pack(ROOM, out -> {
                out.writeByte(map);
                out.writeByte(mode);
                out.writeBoolean(squadMode);
                int size = 1;
                for (int i = 0; i < Link.FRIENDS; i++) if (link.has(i)) size++;
                out.writeByte(size);
                out.writeUTF(myName());
                out.writeByte(look);
                out.writeByte(index(worn(Shop.OUTFIT, look)));
                out.writeByte(index(worn(Shop.SKIN, look)));
                writeStyle(out, myStyle());
                int place = 1, mine = 1;
                for (int i = 0; i < Link.FRIENDS; i++) {
                    if (!link.has(i)) continue;
                    if (i == me) mine = place;
                    place++;
                    out.writeUTF(friends[i].name);
                    out.writeByte(friends[i].look);
                    out.writeByte(friends[i].outfit);
                    out.writeByte(friends[i].skin);
                    writeStyle(out, friends[i].style);
                }
                out.writeByte(mine);
            }), false);
        }
    }

    // ---- Voice chat ----

    final VoiceChat voice = new VoiceChat();
    /** Whether the player left the microphone on, so it comes back after the screen was away. */
    private boolean micWanted;

    void toggleMic() {
        if (voice.talking()) {
            micWanted = false;
            voice.stopMic();
            return;
        }
        if (Build.VERSION.SDK_INT >= 23 && checkSelfPermission(android.Manifest.permission.RECORD_AUDIO)
                != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            runOnUiThread(() -> requestPermissions(new String[]{android.Manifest.permission.RECORD_AUDIO}, 71));
            return;
        }
        micWanted = true;
        voice.startMic(this::speak);
    }

    /** Sends a piece of what was said: to every friend from the host, and to the host from a friend. */
    private void speak(byte[] piece) {
        synchronized (lock) {
            if (link == null) return;
            byte[] message = pack(VOICE, out -> {
                out.writeByte(0);
                out.write(piece);
            });
            if (link.hosting) link.sendAll(message, true);
            else link.send(0, message, true);
        }
    }

    void disconnect() {
        micWanted = false;
        voice.stopMic();
        if (link != null) link.close();
        link = null;
        roomSize = 0;
        for (Player p : friends) {
            p.here = p.ready = false;
            p.id = -1;
        }
    }

    @Override
    public void connected(int peer) {
        synchronized (lock) {
            if (link == null) return;
            if (link.hosting) {
                Player p = friends[peer];
                p.here = true;
                p.ready = false;
                p.name = "Friend";
                // Someone who arrives during a match waits for the next one.
                p.id = screen == MATCH ? -2 : -1;
                notice = "A friend joined";
            } else {
                notice = "Connected. Waiting for the host to start.";
                hello();
            }
        }
    }

    private static int within(int v, int low, int high) {
        return Math.max(low, Math.min(high, v));
    }

    private void readPlayer(DataInputStream in, Player p) throws IOException {
        p.name = in.readUTF();
        p.look = within(in.readByte(), 0, 2);
        p.outfit = within(in.readByte(), 0, Shop.ITEMS.length - 1);
        p.skin = within(in.readByte(), 9, 14);
        p.style = readStyle(in);
        p.here = true;
    }

    @Override
    public void message(int peer, byte[] data) throws IOException {
        DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
        synchronized (lock) {
            if (link == null) return;
            int kind = in.readByte();
            if (kind == VOICE) {
                int who = in.readByte();
                byte[] piece = new byte[in.available()];
                in.readFully(piece);
                if (link.hosting) {
                    who = peer + 1;
                    voice.play(who, piece);
                    // The host passes it on, so friends hear each other.
                    final int from = who;
                    byte[] on = pack(VOICE, out -> {
                        out.writeByte(from);
                        out.write(piece);
                    });
                    for (int i = 0; i < Link.FRIENDS; i++) if (i != peer) link.send(i, on, true);
                } else {
                    voice.play(who, piece);
                }
                return;
            }
            if (link.hosting) {
                Player p = friends[peer];
                if (kind == HELLO) {
                    if (in.readByte() != VERSION) {
                        notice = "Everyone needs the same app version";
                        return;
                    }
                    readPlayer(in, p);
                    if (p.name.length() > 14) p.name = p.name.substring(0, 14);
                    if (p.id == -2 && screen != MATCH) p.id = -1;
                    room();
                } else if (kind == READY) {
                    p.ready = true;
                } else if (screen == MATCH && p.id > 0 && p.id < arena.total) {
                    Arena.Fighter f = byId(p.id);
                    if (f == null) return;
                    if (kind == INPUT) {
                        f.ahead = limit(in.readFloat());
                        f.side = limit(in.readFloat());
                        float aim = in.readFloat(), tilt = in.readFloat();
                        f.yaw = aim;
                        f.pitch = Math.max(-1.4f, Math.min(1.4f, tilt));
                        int flags = in.readByte();
                        f.fire = (flags & 1) != 0;
                        f.sprint = (flags & 2) != 0;
                        f.tactical = (flags & 8) != 0;
                        f.scoped = (flags & 4) != 0;
                        f.lean = within(in.readByte(), -1, 1);
                        f.gas = limit(in.readFloat());
                        f.turn = limit(in.readFloat());
                        f.lift = limit(in.readFloat());
                        f.emote = within(in.readByte(), -1, 12);
                    } else if (kind == ACT) {
                        arena.act(f, in.readByte(), in.readInt());
                    }
                }
            } else if (kind == ROOM) {
                map = within(in.readByte(), 0, World.ISLAND);
                mode = within(in.readByte(), 0, 2);
                squadMode = in.readBoolean();
                roomSize = within(in.readByte(), 1, 4);
                for (Player p : friends) p.here = false;
                for (int i = 0; i < roomSize; i++) readPlayer(in, friends[i]);
                myPlace = in.readByte();
            } else if (kind == MATCHED) {
                map = within(in.readByte(), 0, World.ISLAND);
                mode = within(in.readByte(), 0, 2);
                screen = FOUND;
                waited = 0;
                accepted = false;
                sound(5);
            } else if (kind == START) {
                long seed = in.readLong();
                map = within(in.readByte(), 0, World.ISLAND);
                mode = within(in.readByte(), 0, 2);
                boolean squad = in.readBoolean();
                int total = in.readUnsignedByte(), humans = in.readUnsignedByte(), mine = in.readUnsignedByte();
                Arena next = new Arena(seed, matchMap(), total, humans, squad);
                for (int h = 0; h < humans; h++) {
                    Arena.Fighter f = next.fighters.get(h);
                    dress(f, in.readUTF(), within(in.readByte(), 0, 2), within(in.readByte(), 0, Shop.ITEMS.length - 1), within(in.readByte(), 9, 14), readStyle(in));
                }
                varied(next, humans);
                next.you.you = false;
                next.you = next.fighters.get(within(mine, 0, total - 1));
                next.you.you = true;
                enter(next);
            } else if (kind == SNAP && screen == MATCH) {
                arena.read(in);
            } else if (kind == END) {
                notice = screen == MATCH ? "The host left the match" : "The host cancelled";
                toLobby();
            }
        }
    }

    private static float limit(float v) {
        return Float.isNaN(v) ? 0 : Math.max(-1, Math.min(1, v));
    }

    private Arena.Fighter byId(int id) {
        for (Arena.Fighter f : arena.fighters) if (f.id == id) return f;
        return null;
    }

    @Override
    public void lost(int peer) {
        synchronized (lock) {
            if (link == null) return;
            if (peer < 0) {
                boolean guest = !link.hosting;
                String why = link.problem;
                boolean online = link.online;
                disconnect();
                notice = online ? why != null ? why : "Connection lost" : guest ? "Connection lost. Is your friend hosting?" : "Bluetooth stopped";
                if (guest && screen != LOBBY) toLobby();
                return;
            }
            // The host plays on; the computer takes over that friend's fighter.
            Player p = friends[peer];
            if (screen == MATCH && p.id > 0) {
                Arena.Fighter f = byId(p.id);
                if (f != null) f.human = false;
            }
            p.here = p.ready = false;
            p.id = -1;
            notice = p.name + " disconnected";
            room();
        }
    }

    /** Something pressed: done here, or asked of the host. */
    void act(int what, int arg) {
        Arena.Fighter you = arena.you;
        if (screen != MATCH || you.health <= 0) return;
        if (what == Arena.A_PRONE || what == Arena.A_CROUCH || what == Arena.A_JUMP || what == Arena.A_SLIDE) running = what == Arena.A_SLIDE && running;
        if (what == Arena.A_SLOT || what == Arena.A_VEHICLE || what == Arena.A_USE || what == Arena.A_THROW) scoped = false;
        if (joined()) {
            link.send(0, pack(ACT, out -> {
                out.writeByte(what);
                out.writeInt(arg);
            }), false);
        } else arena.act(you, what, arg);
    }

    void play(int which) {
        emote = which;
        emoteFor = 3.5f;
    }

    // ---- The game loop (on the graphics thread) ----

    @Override
    public void onSurfaceCreated(GL10 gl, EGLConfig config) {
        synchronized (lock) {
            view.create();
        }
    }

    @Override
    public void onSurfaceChanged(GL10 gl, int w, int h) {
        GLES20.glViewport(0, 0, w, h);
        aspect = w / (float) Math.max(1, h);
    }

    @Override
    public void onDrawFrame(GL10 gl) {
        synchronized (lock) {
            long now = System.nanoTime();
            float dt = last == 0 ? 0 : Math.min(.05f, (now - last) / 1e9f);
            last = now;
            clock += dt;
            if (emoteFor > 0) {
                emoteFor -= dt;
                if (emoteFor <= 0) emote = -1;
            }
            if (screen == MATCH) {
                if (!paused) match(dt);
                Arena.Fighter you = arena.you;
                view.camera(arena, aspect, yaw, pitch, scoped, emote);
                if (you.air != Arena.GROUND || you.vehicle != null || you.health <= 0) throwing = -1;
                view.throwKind = throwing;
                view.throwYaw = yaw;
                view.throwPitch = pitch;
                view.match(arena, dt, clock, scoped && you.air == Arena.GROUND && you.vehicle == null, emote, yaw);
                hud.sight(view);
            } else {
                if (!paused && screen != LOBBY) waiting(dt);
                if (screen != MATCH) drawLobby(dt);
            }
        }
        hud.postInvalidate();
    }

    private static int[] squadOf(Player p) {
        return new int[]{p.look, p.outfit, p.skin, p.style[0], p.style[1], p.style[2], p.style[3], p.style[4], p.style[5]};
    }

    private void drawLobby(float dt) {
        int[][] squad = new int[4][];
        int[] style = myStyle();
        int[] mine = {look, index(worn(Shop.OUTFIT, look)), index(worn(Shop.SKIN, look)),
                style[0], style[1], style[2], style[3], style[4], style[5]};
        // The shop shows what is being tried on.
        Shop.Item trying = hud.trying;
        if (trying != null && trying.kind == Shop.OUTFIT && trying.look == look) mine[1] = index(trying);
        if (trying != null && trying.kind == Shop.SKIN) mine[2] = index(trying);
        if (trying != null && trying.kind >= Shop.FACE) mine[3 + trying.kind - Shop.FACE] = index(trying);
        squad[0] = mine;
        int next = 1;
        if (hosting()) {
            for (int i = 0; i < Link.FRIENDS; i++) {
                if (link.has(i)) squad[next++] = squadOf(friends[i]);
            }
        } else if (joined()) {
            for (int i = 0; i < roomSize; i++) {
                if (i != myPlace && next < 4) squad[next++] = squadOf(friends[i]);
            }
        }
        lobbyShift += ((hud.panel == 1 || hud.panel == 2 ? 70 : 0) - lobbyShift) * Math.min(1, dt * 8);
        boolean browsing = hud.panel == 1 || hud.panel == 2;
        int shelf = browsing ? hud.shelf : -1;
        view.focus = shelf == Shop.FACE || shelf == Shop.HAIR || shelf == Shop.HELMET ? 1 : shelf == Shop.PACK ? 2
                : shelf == Shop.CHUTE ? 3 : shelf == Shop.RIDE ? 4 : 0;
        view.showRide = showRide;
        view.lobby(aspect, clock, squad, lobbyShift, lobbyTurn, emote);
        hud.places(view);
    }

    private void match(float dt) {
        Arena.Fighter you = arena.you;
        boolean active = you.health > 0;
        float ahead = active ? -moveY : 0, side = active ? moveX : 0;
        boolean fire = firing && active;
        if (emote >= 0 && (fire || ahead != 0 || side != 0 || you.vehicle != null)) {
            emote = -1;
            emoteFor = 0;
        }
        // Jumping looks down at the land; touching down looks ahead again.
        if (you.air != lastAir) {
            if (you.air == Arena.FALL) pitch = -.8f;
            else if (you.air == Arena.GROUND && lastAir != Arena.GROUND) pitch = -.1f;
            lastAir = you.air;
        }
        float[] aim = aim();
        you.ahead = ahead;
        you.side = side;
        you.sprint = running || ahead > .97f && Math.abs(side) < .3f;
        you.tactical = running;
        you.yaw = fire ? aim[0] : yaw;
        you.pitch = aim[1];
        you.fire = fire;
        you.scoped = scoped;
        you.lean = you.stance == Arena.PRONE || you.sprint && ahead > .5f ? 0 : lean;
        you.gas = gas;
        you.turn = steer;
        you.lift = lift;
        you.emote = emote;
        if (you.vehicle != null && !you.vehicle.heli && you.seat == 0) {
            // The view swings round behind the car.
            float off = (float) Math.atan2(Math.sin(you.vehicle.yaw - yaw), Math.cos(you.vehicle.yaw - yaw));
            if (!hud.looking()) yaw += off * Math.min(1, dt * 2.5f);
        }
        if (joined()) {
            arena.glide(dt);
            hear();
            arena.heard = 0;
        } else {
            arena.step(dt);
            hear();
        }
        share(dt);
        picking -= dt;
        if (autoPick && picking <= 0 && active && you.air == Arena.GROUND && you.vehicle == null) {
            picking = .3f;
            autoCollect(you);
        }
        boolean out = you.health <= 0 && (gaveUp || !arena.recallable(you));
        boolean over = joined() ? !arena.yard && out || arena.ended() : arena.over() || arena.finished() || !arena.yard && gaveUp && you.health <= 0;
        if (over && !paid) pay();
    }

    private void autoCollect(Arena.Fighter you) {
        for (Arena.Loot l : arena.loot) {
            if (!arena.near(you, l)) continue;
            int code = l.code;
            boolean take = false;
            if (code >= Arena.PISTOL && code <= Arena.LMG) {
                take = code != Arena.PISTOL ? you.guns[0] == 0 || you.guns[1] == 0 && you.guns[0] != code : you.guns[2] == 0;
            } else if (code >= Arena.AMMO && code < Arena.AMMO + 4) {
                for (int g : you.guns) if (g != 0 && Arena.USES[g] == code - Arena.AMMO && you.ammo[code - Arena.AMMO] < 180) take = true;
            } else if (code >= Arena.BANDAGE && code <= Arena.PILLS) {
                take = you.meds[code - Arena.BANDAGE] < 5;
            } else if (code >= Arena.SCOPE && code < Arena.SCOPE + 5) {
                take = (you.scopes & (1 << (code - Arena.SCOPE))) == 0;
            } else if (code == Arena.GRIP) {
                take = !you.grip;
            } else if (code == Arena.EXTMAG) {
                take = !you.extmag;
            } else if (code == Arena.REPAIR) {
                take = you.repairs < 3;
            } else if (code == Arena.WOOD) {
                take = you.wood < 20;
            } else if (code >= Arena.GRENADE && code <= Arena.SMOKE) {
                take = you.nades[code - Arena.GRENADE] < 5;
            } else if (code >= Arena.VEST && code < Arena.VEST + 2) {
                take = you.vest < code - Arena.VEST + 1;
            } else if (code >= Arena.HELMET) {
                take = you.helmet < code - Arena.HELMET + 1;
            }
            if (take) {
                act(Arena.A_PICK, l.id);
                return;
            }
        }
    }

    /** Which way the gun must point to hit what is under the cross-hair. */
    private float[] aim() {
        Arena.Fighter you = arena.you;
        float cp = (float) Math.cos(pitch), dx = (float) Math.cos(yaw) * cp, dy = (float) Math.sin(yaw) * cp,
                dz = (float) Math.sin(pitch);
        float cx = view.camX, cy = view.camY, cz = view.camZ, reach = 9000;
        float[] eye = {you.x, you.y};
        Arena.peek(you, eye);
        float ez = you.z + Arena.eye(you);
        // Start beside the player, so things behind them are not hit.
        float skip = Math.max(0, (eye[0] - cx) * dx + (eye[1] - cy) * dy + (ez - cz) * dz) + 20;
        float ax = cx + dx * skip, ay = cy + dy * skip, az = cz + dz * skip;
        float t = arena.world.ray(ax, ay, az, ax + dx * reach, ay + dy * reach, az + dz * reach) * reach;
        if (dz < -.001f) t = Math.min(t, -az / dz);
        float tx = ax + dx * t, ty = ay + dy * t, tz = az + dz * t;
        // A little help: an enemy almost under the cross-hair draws the aim to their chest.
        float best = .028f;
        for (Arena.Fighter f : arena.fighters) {
            if (f == you || f.health <= 0 || f.team == you.team || f.air == Arena.PLANE) continue;
            float fx = f.x - ax, fy = f.y - ay, fz = f.z + Arena.tall(f.stance) * .65f - az;
            float far = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
            if (far < 1 || far > t + 80) continue;
            float off = (float) Math.acos(Math.max(-1, Math.min(1, (fx * dx + fy * dy + fz * dz) / far)));
            if (off < best && arena.sees(you, f)) {
                best = off;
                tx = f.x;
                ty = f.y;
                tz = f.z + Arena.tall(f.stance) * .65f;
            }
        }
        float x = tx - eye[0], y = ty - eye[1], z = tz - ez;
        return new float[]{(float) Math.atan2(y, x), (float) Math.atan2(z, Math.sqrt(x * x + y * y))};
    }

    private void share(float dt) {
        since += dt;
        // Online rooms send less often, to spare mobile data.
        if (hosting() && since >= (link.online ? .1f : .066f)) {
            since = 0;
            for (int i = 0; i < Link.FRIENDS; i++) {
                if (!link.has(i) || friends[i].id <= 0) continue;
                Arena.Fighter theirs = null;
                for (Arena.Fighter f : arena.fighters) if (f.id == friends[i].id) theirs = f;
                final Arena.Fighter viewer = theirs;
                if (viewer != null) link.send(i, pack(SNAP, out -> arena.write(out, viewer)), true);
            }
        } else if (joined() && since >= (link.online ? .066f : .04f)) {
            since = 0;
            Arena.Fighter you = arena.you;
            link.send(0, pack(INPUT, out -> {
                out.writeFloat(you.ahead);
                out.writeFloat(you.side);
                out.writeFloat(you.yaw);
                out.writeFloat(you.pitch);
                out.writeByte((you.fire ? 1 : 0) | (you.sprint ? 2 : 0) | (you.scoped ? 4 : 0) | (you.tactical ? 8 : 0));
                out.writeByte(you.lean);
                out.writeFloat(you.gas);
                out.writeFloat(you.turn);
                out.writeFloat(you.lift);
                out.writeByte(you.emote);
            }), true);
        }
    }

    private void hear() {
        for (int i = 0; i < 7; i++) if ((arena.heard & (1 << i)) != 0) sound(i);
    }

    private void pay() {
        paid = true;
        boolean won = arena.won();
        if (won && arena.you.health > 0) {
            emote = worn(Shop.EMOTE, look).value[0];
            emoteFor = 30;
            scoped = firing = false;
            moveX = moveY = 0;
        }
        place = won ? 1 : arena.squad && !arena.yard ? Math.max(2, arena.teams() + (arena.squadAlive() ? 0 : 1))
                : Math.max(2, arena.alive + 1);
        // Only the survival match counts toward your rank.
        gained = 0;
        rankUp = -1;
        if (!arena.yard && !arena.training) {
            int before = points();
            gained = Rank.earned(place, arena.kills, won);
            prefs.edit().putInt("points", before + gained).apply();
            if (Rank.of(before + gained) > Rank.of(before)) rankUp = Rank.of(before + gained);
        }
        earned = Shop.reward(arena.kills, won);
        sound(won ? 7 : 8);
        prefs.edit().putInt("coins", prefs.getInt("coins", 100) + earned)
                .putInt("best", Math.max(prefs.getInt("best", 0), arena.kills))
                .putInt("wins", prefs.getInt("wins", 0) + (won ? 1 : 0)).apply();
    }

    private void loadSounds() {
        AudioAttributes kind = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
        sounds = new SoundPool.Builder().setMaxStreams(8).setAudioAttributes(kind).build();
        // In the order of the Arena's sound flags, then winning and losing.
        int[] files = {R.raw.shot, R.raw.rifle, R.raw.scatter, R.raw.hurt, R.raw.knock, R.raw.pickup,
                R.raw.scatter, R.raw.win, R.raw.lose};
        for (int i = 0; i < files.length; i++) ids[i] = sounds.load(this, files[i], 1);
        music = MediaPlayer.create(this, R.raw.music);
        if (music != null) {
            music.setLooping(true);
            music.setVolume(.3f, .3f);
        }
    }

    void sound(int which) {
        // The sniper uses the deep blast, played lower.
        if (sound) sounds.play(ids[which], .8f, .8f, 1, 0, which == 6 ? .65f : 1);
    }

    void tune() {
        if (music == null) return;
        boolean playing = sound && !paused;
        if (playing && !music.isPlaying()) music.start();
        else if (!playing && music.isPlaying()) music.pause();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        synchronized (lock) {
            if (hud.back()) return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onResume() {
        super.onResume();
        paused = false;
        last = 0;
        world.onResume();
        if (micWanted && link != null) voice.startMic(this::speak);
        sounds.autoResume();
        tune();
    }

    @Override
    protected void onPause() {
        paused = true;
        voice.stopMic();
        synchronized (lock) {
            hud.release();
        }
        sounds.autoPause();
        tune();
        world.onPause();
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        synchronized (lock) {
            disconnect();
        }
        voice.release();
        sounds.release();
        if (music != null) music.release();
        music = null;
        super.onDestroy();
    }

    @Override
    @SuppressWarnings("deprecation")
    public void onWindowFocusChanged(boolean focus) {
        super.onWindowFocusChanged(focus);
        if (focus) {
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        }
    }
}
