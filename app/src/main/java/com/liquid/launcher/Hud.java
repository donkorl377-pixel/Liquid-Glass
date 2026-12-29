package com.liquid.launcher;

import android.Manifest;
import android.app.AlertDialog;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.os.Build;
import android.provider.Settings;
import android.text.InputFilter;
import android.view.MotionEvent;
import android.view.View;
import android.widget.EditText;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Everything drawn flat over the game, and every touch. Each thing drawn says what tapping it does,
 * so the screen and the touches can never disagree.
 */
class Hud extends View {
    // Lobby panels.
    private static final int NONE = 0, STORE = 1, BAG = 2, FRIENDS = 3, SETTINGS = 4, LAYOUT = 5;

    private final Strike3DActivity game;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private float w, h, u;
    int panel;
    int shelf;
    /** The emote wheel is up. */
    boolean wheel;
    private int set, page;
    Shop.Item trying;
    private boolean bagOpen, mapOpen, menuOpen, hidePick, layoutFromMatch;
    private int pickPage;
    private final List<BluetoothDevice> paired = new ArrayList<>();

    /** Something that can be tapped, as drawn in the last frame. */
    private static class Hit {
        final RectF area = new RectF();
        Runnable run;
    }

    private final List<Hit> hits = new ArrayList<>(), next = new ArrayList<>();

    // Fingers: what each is doing.
    private static final int FREE = 0, STICK = 1, LOOK = 2, FIRE = 3, LEFT = 4, RIGHT = 5, GAS = 6,
            BRAKE = 7, UP = 8, DOWN = 9, TURN = 10, DRAG = 11, SLIDER = 12, PINCH = 13,
            HOLDSCOPE = 14, HOLDLEFT = 15, HOLDRIGHT = 16, THROW = 17;
    /** Where a finger may be let go to call off a throw. */
    private final RectF calloff = new RectF();
    private static final float SMALLEST = .035f, LARGEST = .24f;
    private float pinchSpan, pinchSize;
    private final RectF track = new RectF();
    private final int[] role = new int[24];
    private final float[] lastX = new float[24], lastY = new float[24];
    private float touchX, touchY;
    private float fromX, fromY, markX = -1, markY, hurtShown, toast;
    private String toastText = "";
    private boolean building, pinging;
    private int lastPing = -1;
    private int shownKills;
    private Controls.Button chosen;
    /** Where the lobby characters' feet and the match's spots land on screen. */
    private final float[][] feet = new float[4][2];
    private final float[] spot = new float[2];
    private boolean markSeen;
    private float markSX, markSY;

    Hud(Strike3DActivity game) {
        super(game);
        this.game = game;
    }

    boolean looking() {
        for (int r : role) if (r == LOOK || r == FIRE || r >= HOLDSCOPE) return true;
        return false;
    }

    void release() {
        for (int i = 0; i < role.length; i++) {
            if (role[i] == HOLDSCOPE) game.scoped = false;
            if (role[i] == HOLDLEFT || role[i] == HOLDRIGHT) game.lean = 0;
            if (role[i] == THROW) game.throwing = -1;
            role[i] = FREE;
        }
        game.moveX = game.moveY = game.gas = game.steer = game.lift = 0;
        game.firing = false;
    }

    void matchStarted() {
        release();
        bagOpen = mapOpen = menuOpen = hidePick = wheel = false;
        panel = NONE;
        trying = null;
        markX = -1;
        shownKills = 0;
        toast = 0;
    }

    /** Back button: closes what is open. False lets the game close. */
    boolean back() {
        if (bagOpen || mapOpen || wheel) {
            bagOpen = mapOpen = wheel = false;
        } else if (panel == LAYOUT) {
            closeLayout();
        } else if (game.screen == Strike3DActivity.MATCH) {
            menuOpen = !menuOpen;
        } else if (game.screen != Strike3DActivity.LOBBY) {
            game.cancelMatch();
        } else if (panel != NONE) {
            panel = NONE;
            trying = null;
        } else return false;
        return true;
    }

    /** Called on the graphics thread after the lobby is drawn. */
    void places(View3D view) {
        for (int i = 0; i < 4; i++) {
            if (view.scene.project(View3D.STAGE[i][0], 0, View3D.STAGE[i][1], spot)) {
                feet[i][0] = spot[0];
                feet[i][1] = spot[1];
            }
        }
    }

    /** Called on the graphics thread after a match frame: where the map marker is. */
    void sight(View3D view) {
        markSeen = markX >= 0 && view.scene.project(markX, 120, markY, spot);
        if (markSeen) {
            markSX = spot[0];
            markSY = spot[1];
        }
    }

    // ---- Touches ----

    private void tap(float left, float top, float right, float bottom, Runnable run) {
        Hit hit = new Hit();
        hit.area.set(left, top, right, bottom);
        hit.run = run;
        next.add(hit);
    }

    private void tap(RectF r, Runnable run) {
        tap(r.left, r.top, r.right, r.bottom, run);
    }

    @Override
    public boolean onTouchEvent(MotionEvent e) {
        int action = e.getActionMasked(), index = e.getActionIndex();
        synchronized (game.lock) {
            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_POINTER_DOWN) {
                int id = e.getPointerId(index);
                if (id < role.length) press(id, e.getX(index), e.getY(index));
            } else if (action == MotionEvent.ACTION_MOVE) {
                for (int i = 0; i < e.getPointerCount(); i++) {
                    int id = e.getPointerId(i);
                    if (id < role.length) drag(id, e.getX(i), e.getY(i));
                }
            } else if (action == MotionEvent.ACTION_CANCEL) {
                release();
            } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_POINTER_UP) {
                int id = e.getPointerId(index);
                if (id < role.length) lift(id);
            }
        }
        return true;
    }

    private void press(int id, float x, float y) {
        lastX[id] = touchX = x;
        lastY[id] = touchY = y;
        role[id] = FREE;
        if (panel == LAYOUT) {
            // A second finger while one holds a button pinches it bigger or smaller.
            for (int i = 0; i < role.length; i++) {
                if (i != id && role[i] == DRAG && chosen != null) {
                    role[id] = PINCH;
                    pinchSpan = Math.max(u * 5, (float) Math.hypot(x - lastX[i], y - lastY[i]));
                    pinchSize = chosen.r;
                    return;
                }
            }
            if (chosen != null && track.contains(x, y)) {
                role[id] = SLIDER;
                drag(id, x, y);
                return;
            }
            chosen = under(set, x, y);
            if (chosen != null) {
                role[id] = DRAG;
                return;
            }
        }
        // The newest drawn is on top.
        for (int i = hits.size() - 1; i >= 0; i--) {
            if (hits.get(i).area.contains(x, y)) {
                hits.get(i).run.run();
                invalidate();
                return;
            }
        }
        if (panel == LAYOUT) return;
        if (game.screen == Strike3DActivity.MATCH) matchPress(id, x, y);
        else if (game.screen == Strike3DActivity.LOBBY && panel == NONE) role[id] = TURN;
    }

    private boolean on(Controls.Button b, float x, float y, float slack) {
        float dx = x - b.x * w, dy = y - b.y * h, r = b.r * h * slack;
        return dx * dx + dy * dy < r * r;
    }

    private Controls.Button under(int which, float x, float y) {
        Controls.Button best = null;
        float near = 1e9f;
        for (Controls.Button b : game.controls.sets[which]) {
            float dx = x - b.x * w, dy = y - b.y * h, d = (float) Math.hypot(dx, dy) - b.r * h;
            if (d < u && d < near) {
                near = d;
                best = b;
            }
        }
        return best;
    }

    private int mode() {
        Arena.Vehicle v = game.arena.you.vehicle;
        return v == null ? Controls.FOOT : v.heli ? Controls.HELI : Controls.CAR;
    }

    private void matchPress(int id, float x, float y) {
        Arena.Fighter you = game.arena.you;
        if (you.health <= 0 || menuOpen || bagOpen || mapOpen) return;
        int mode = mode();
        Controls c = game.controls;
        if (mode == Controls.CAR && you.seat == 0) {
            if (on(c.get(mode, "left"), x, y, 1.15f)) role[id] = LEFT;
            else if (on(c.get(mode, "right"), x, y, 1.15f)) role[id] = RIGHT;
            else if (on(c.get(mode, "gas"), x, y, 1.15f)) role[id] = GAS;
            else if (on(c.get(mode, "brake"), x, y, 1.1f)) role[id] = BRAKE;
        }
        if (mode == Controls.HELI && you.seat == 0) {
            if (on(c.get(mode, "up"), x, y, 1.15f)) role[id] = UP;
            else if (on(c.get(mode, "down"), x, y, 1.15f)) role[id] = DOWN;
        }
        if (mode != Controls.FOOT && role[id] == FREE && on(c.get(mode, "exit"), x, y, 1.1f)) {
            game.act(Arena.A_VEHICLE, 0);
            return;
        }
        if (mode != Controls.FOOT && role[id] == FREE) {
            if (on(c.get(mode, "swap"), x, y, 1.1f)) {
                game.act(Arena.A_SWAP, 0);
                return;
            }
            if (game.arena.canShoot(you) && you.gun() != Arena.FISTS && on(c.get(mode, "fire"), x, y, 1.05f)) {
                role[id] = FIRE;
                game.firing = true;
            }
        }
        if (role[id] == FREE && mode == Controls.FOOT) {
            boolean ground = you.air == Arena.GROUND;
            if (ground && (on(c.get(0, "fire"), x, y, 1.05f) || on(c.get(0, "fire2"), x, y, 1.05f))) {
                role[id] = FIRE;
                game.firing = true;
            } else {
                Controls.Button b = under(0, x, y);
                if (b != null && ground && !b.id.equals("move") && (held(id, b) || button(b))) return;
            }
        }
        if (role[id] == FREE) {
            boolean stick = x < w * .42f && y > h * .3f && (mode == Controls.FOOT || mode == Controls.HELI && you.seat == 0);
            if (stick && !stickHeld()) {
                role[id] = STICK;
                Controls.Button b = c.get(mode, "move");
                // Touching near the stick uses its centre; anywhere else starts where the thumb is.
                boolean near = on(b, x, y, 1.3f);
                fromX = near ? b.x * w : x;
                fromY = near ? b.y * h : y;
                drag(id, x, y);
            } else role[id] = LOOK;
        }
        drive();
    }

    /** Buttons that last only while the finger stays down; true if this was one. */
    private boolean held(int id, Controls.Button b) {
        Arena.Fighter you = game.arena.you;
        if (b.id.equals("scope") && game.holdScope && you.gun() != Arena.FISTS) {
            role[id] = HOLDSCOPE;
            game.scoped = true;
        } else if ((b.id.equals("peekl") || b.id.equals("peekr")) && game.holdPeek) {
            boolean left = b.id.equals("peekl");
            role[id] = left ? HOLDLEFT : HOLDRIGHT;
            game.lean = left ? -1 : 1;
        } else if (nade(b) >= 0 && you.nades[nade(b)] > 0) {
            role[id] = THROW;
            game.throwing = nade(b);
            game.scoped = false;
            game.running = false;
        } else return false;
        return true;
    }

    private static int nade(Controls.Button b) {
        return b.id.equals("nade") ? 0 : b.id.equals("molo") ? 1 : b.id.equals("smoke") ? 2 : -1;
    }

    private boolean pinching() {
        for (int r : role) if (r == PINCH) return true;
        return false;
    }

    private boolean stickHeld() {
        for (int r : role) if (r == STICK) return true;
        return false;
    }

    /** A button on foot; false if it is not being shown just now. */
    private boolean button(Controls.Button b) {
        Arena.Fighter you = game.arena.you;
        switch (b.id) {
            case "scope":
                if (you.gun() == Arena.FISTS) return false;
                game.scoped = !game.scoped;
                break;
            case "jump": game.act(Arena.A_JUMP, 0); break;
            case "crouch": game.act(Arena.A_CROUCH, 0); break;
            case "prone": game.act(Arena.A_PRONE, 0); break;
            case "slide": game.act(Arena.A_SLIDE, 0); break;
            case "peekl": game.lean = game.lean == -1 ? 0 : -1; break;
            case "peekr": game.lean = game.lean == 1 ? 0 : 1; break;
            case "reload": game.act(Arena.A_RELOAD, 0); break;
            case "swap": game.act(Arena.A_SWAP, 0); break;
            case "build":
                if (you.wood <= 0) say("No wood yet. Find planks to build.");
                building = !building && you.wood > 0;
                pinging = false;
                break;
            case "ping": pinging = !pinging; building = false; break;
            case "revive":
                if (game.arena.downedNear(you) == null) return false;
                release();
                game.act(Arena.A_REVIVE, 0);
                break;
            case "share":
                if (game.arena.takerNear(you) == null) return false;
                game.act(Arena.A_GIVE, 0);
                break;
            case "repair":
                if (you.repairs <= 0 || game.arena.damaged(you) == null) return false;
                game.act(Arena.A_REPAIR, 0);
                break;
            case "sprint": game.running = !game.running; break;
            case "heal":
                if (you.meds[1] > 0 && you.health < 75) game.act(Arena.A_USE, Arena.FIRSTAID);
                else if (you.meds[0] > 0 && you.health < 100) game.act(Arena.A_USE, Arena.BANDAGE);
                else if (you.meds[2] > 0) game.act(Arena.A_USE, Arena.DRINK);
                else if (you.meds[3] > 0) game.act(Arena.A_USE, Arena.PILLS);
                else if (you.meds[1] > 0 && you.health < 100) game.act(Arena.A_USE, Arena.FIRSTAID);
                else say(you.health >= 100 ? "Health is full" : "No medicine yet");
                break;
            case "bag": bagOpen = true; release(); break;
            case "emote": wheel = !wheel; break;
            case "drive":
                if (game.arena.nearVehicle(you) == null) return false;
                release();
                game.act(Arena.A_VEHICLE, 0);
                break;
            default: return false;
        }
        return true;
    }

    private void drive() {
        game.steer = game.gas = game.lift = 0;
        for (int r : role) {
            if (r == LEFT) game.steer -= 1;
            if (r == RIGHT) game.steer += 1;
            if (r == GAS) game.gas = 1;
            if (r == BRAKE) game.gas = -1;
            if (r == UP) game.lift = 1;
            if (r == DOWN) game.lift = -1;
        }
    }

    private void drag(int id, float x, float y) {
        int what = role[id];
        if (what == STICK) {
            float reach = game.controls.get(mode() == Controls.HELI ? 2 : 0, "move").r * h;
            float dx = (x - fromX) / reach, dy = (y - fromY) / reach, far = (float) Math.max(1, Math.hypot(dx, dy));
            game.moveX = dx / far;
            game.moveY = dy / far;
        } else if (what == LOOK || what == FIRE || what >= HOLDSCOPE) {
            Arena.Fighter you = game.arena.you;
            float slow = game.scoped ? 1 / Arena.zoom(you) : 1;
            game.yaw += (x - lastX[id]) / w * 4.6f * game.sensitivity * slow;
            game.pitch = Math.max(-1.25f, Math.min(1.1f, game.pitch - (y - lastY[id]) / h * 2.2f * game.sensitivity * slow));
        } else if (what == TURN) {
            game.lobbyTurn += (x - lastX[id]) / w * 360;
        } else if (what == SLIDER && chosen != null) {
            float part = Math.max(0, Math.min(1, (x - track.left - u * 4) / (track.width() - u * 8)));
            chosen.r = SMALLEST + (LARGEST - SMALLEST) * part;
        } else if (what == PINCH && chosen != null) {
            for (int i = 0; i < role.length; i++) {
                if (role[i] != DRAG) continue;
                float span = (float) Math.hypot(x - lastX[i], y - lastY[i]);
                chosen.r = Math.max(SMALLEST, Math.min(LARGEST, pinchSize * span / pinchSpan));
            }
        } else if (what == DRAG && chosen != null && !pinching()) {
            chosen.x = Math.max(.02f, Math.min(.98f, chosen.x + (x - lastX[id]) / w));
            chosen.y = Math.max(.05f, Math.min(.95f, chosen.y + (y - lastY[id]) / h));
        }
        lastX[id] = x;
        lastY[id] = y;
    }

    private void lift(int id) {
        int what = role[id];
        role[id] = FREE;
        if (what == STICK) game.moveX = game.moveY = 0;
        if (what == HOLDSCOPE) game.scoped = false;
        if (what == HOLDLEFT && game.lean == -1 || what == HOLDRIGHT && game.lean == 1) game.lean = 0;
        if (what == THROW && game.throwing >= 0) {
            if (!calloff.contains(lastX[id], lastY[id])) {
                game.act(Arena.A_THROW, Arena.throwArg(game.throwing, game.yaw, game.pitch));
            }
            game.throwing = -1;
        }
        if (what == FIRE) {
            boolean still = false;
            for (int r : role) if (r == FIRE) still = true;
            game.firing = still;
        }
        if (what >= LEFT && what <= DOWN) drive();
        if (what == DRAG || what == SLIDER || what == PINCH) game.controls.save();
    }

    // ---- Drawing ----

    private void say(String words) {
        toastText = words;
        toast = 150;
    }

    @Override
    protected void onDraw(Canvas c) {
        w = getWidth();
        h = getHeight();
        u = h / 100;
        next.clear();
        synchronized (game.lock) {
            if (panel == LAYOUT) layout(c);
            else if (game.screen == Strike3DActivity.MATCH) match(c);
            else {
                lobby(c);
                if (game.screen == Strike3DActivity.MATCHING) matching(c);
                else if (game.screen == Strike3DActivity.FOUND) found(c);
            }
            hits.clear();
            hits.addAll(next);
        }
    }

    // ---- Glass pieces ----

    private void glass(Canvas c, float left, float top, float right, float bottom, float round, int colour) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(colour);
        c.drawRoundRect(left, top, right, bottom, round, round, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(u * .25f);
        paint.setColor(0x66FFFFFF);
        c.drawRoundRect(left, top, right, bottom, round, round, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    private void text(Canvas c, String words, float x, float y, float size, Paint.Align align, int colour) {
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(colour);
        paint.setTextSize(size);
        paint.setTextAlign(align);
        paint.setShadowLayer(u * .5f, 0, u * .25f, 0xAA000000);
        c.drawText(words, x, y, paint);
        paint.clearShadowLayer();
    }

    private void text(Canvas c, String words, float x, float y, float size, Paint.Align align) {
        text(c, words, x, y, size, align, 0xFFFFFFFF);
    }

    /** A rounded button that does something when tapped. */
    private void key(Canvas c, float left, float top, float right, float bottom, String words, float size,
            int colour, Runnable run) {
        glass(c, left, top, right, bottom, Math.min((bottom - top) / 2, u * 4), colour);
        text(c, words, (left + right) / 2, (top + bottom) / 2 + size * .35f, size, Paint.Align.CENTER);
        if (run != null) tap(left, top, right, bottom, run);
    }

    private void line(Canvas c, float x1, float y1, float x2, float y2, float thick, int colour) {
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(thick);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(colour);
        c.drawLine(x1, y1, x2, y2, paint);
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStyle(Paint.Style.FILL);
    }

    /** A round control with its picture, as in battle games. */
    private void round(Canvas c, Controls.Button b, boolean lit, String label) {
        float x = b.x * w, y = b.y * h, r = b.r * h;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(lit ? 0x8832D7FF : 0x42101820);
        c.drawCircle(x, y, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(u * .35f);
        paint.setColor(0x88FFFFFF);
        c.drawCircle(x, y, r, paint);
        paint.setStyle(Paint.Style.FILL);
        if (!icon(c, b.id, x, y, r)) {
            float size = Math.min(r * .5f, r * 2.5f / Math.max(3, label.length()));
            text(c, label, x, y + size * .35f, size, Paint.Align.CENTER, 0xEEFFFFFF);
        }
    }

    private void man(Canvas c, float x, float y, float s, float... p) {
        // p: head x, head y, then limb lines as x1, y1, x2, y2, all in fractions of s.
        paint.setColor(0xEEFFFFFF);
        c.drawCircle(x + p[0] * s, y + p[1] * s, s * .16f, paint);
        for (int i = 2; i + 3 < p.length; i += 4) {
            line(c, x + p[i] * s, y + p[i + 1] * s, x + p[i + 2] * s, y + p[i + 3] * s, s * .17f, 0xEEFFFFFF);
        }
    }

    private boolean icon(Canvas c, String id, float x, float y, float r) {
        float s = r * .9f;
        switch (id) {
            case "fire": case "fire2":
                if (game.arena.you.gun() == Arena.FISTS) {
                    paint.setColor(0xEEFFFFFF);
                    for (int i = 0; i < 4; i++) c.drawRoundRect(x - s * .5f + i * s * .26f, y - s * .45f, x - s * .28f + i * s * .26f, y + s * .1f, s * .11f, s * .11f, paint);
                    c.drawRoundRect(x - s * .5f, y - s * .05f, x + s * .52f, y + s * .5f, s * .2f, s * .2f, paint);
                } else {
                    // A bullet.
                    paint.setColor(0xEEFFFFFF);
                    path.reset();
                    path.moveTo(x - s * .5f, y + s * .25f);
                    path.lineTo(x + s * .15f, y - s * .4f);
                    path.quadTo(x + s * .6f, y - s * .65f, x + s * .4f, y - s * .15f);
                    path.lineTo(x - s * .25f, y + s * .5f);
                    path.close();
                    c.drawPath(path, paint);
                }
                return true;
            case "jump":
                man(c, x, y, s, .05f, -.6f, 0, -.35f, -.1f, .1f, -.1f, .1f, .35f, .2f, .3f, .3f, .2f, .65f,
                        -.1f, .1f, -.5f, .3f, -.5f, .3f, -.2f, .55f, 0, -.25f, .5f, -.45f, 0, -.25f, -.45f, -.15f);
                return true;
            case "crouch":
                man(c, x, y, s, -.05f, -.55f, -.1f, -.3f, -.25f, .15f, -.25f, .15f, .3f, .15f, .3f, .15f, .25f, .65f,
                        -.25f, .15f, -.15f, .6f, -.15f, .6f, -.55f, .65f, -.1f, -.2f, .45f, -.05f);
                return true;
            case "prone":
                man(c, x, y, s, -.6f, -.05f, -.4f, .15f, .15f, .25f, .15f, .25f, .7f, .3f, -.3f, .15f, -.45f, .45f,
                        -.3f, .1f, -.75f, .25f);
                return true;
            case "slide":
                man(c, x, y, s, -.45f, -.35f, -.35f, -.1f, -.05f, .3f, -.05f, .3f, .65f, .4f, -.05f, .3f, .2f, -.05f,
                        .2f, -.05f, .4f, .2f, -.75f, .55f, .7f, .65f);
                return true;
            case "peekl": case "peekr": {
                float d = id.equals("peekl") ? -1 : 1;
                man(c, x, y, s, .42f * d, -.5f, .3f * d, -.28f, 0, .15f, 0, .15f, -.05f * d, .65f, .2f * d, -.15f, .6f * d, -.05f);
                line(c, x - .45f * s * d, y - s * .5f, x - .45f * s * d, y + s * .65f, s * .13f, 0x99FFFFFF);
                return true;
            }
            case "sprint":
                man(c, x, y, s, .25f, -.55f, .15f, -.3f, -.1f, .1f, -.1f, .1f, .3f, .3f, .3f, .3f, .2f, .65f,
                        -.1f, .1f, -.55f, .45f, .1f, -.2f, .55f, -.1f, .1f, -.2f, -.4f, -.2f);
                return true;
            case "nade":
                paint.setColor(0xEEFFFFFF);
                c.drawOval(x - s * .38f, y - s * .25f, x + s * .38f, y + s * .62f, paint);
                c.drawRect(x - s * .17f, y - s * .48f, x + s * .17f, y - s * .2f, paint);
                line(c, x + s * .1f, y - s * .5f, x + s * .48f, y - s * .15f, s * .12f, 0xEEFFFFFF);
                return true;
            case "smoke":
                paint.setColor(0xEEFFFFFF);
                c.drawCircle(x - s * .25f, y + s * .15f, s * .3f, paint);
                c.drawCircle(x + s * .22f, y + s * .18f, s * .34f, paint);
                c.drawCircle(x, y - s * .2f, s * .34f, paint);
                return true;
            case "repair":
                line(c, x - s * .4f, y + s * .45f, x + s * .2f, y - s * .15f, s * .2f, 0xEEFFFFFF);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(s * .17f);
                paint.setColor(0xEEFFFFFF);
                c.drawArc(x + s * .02f, y - s * .62f, x + s * .58f, y - s * .06f, 10, 290, false, paint);
                paint.setStyle(Paint.Style.FILL);
                return true;
            case "build":
                for (int i = 0; i < 3; i++) {
                    float top = y - s * .5f + i * s * .36f;
                    paint.setColor(0xEEFFFFFF);
                    c.drawRect(x - s * .55f, top, x - s * .03f, top + s * .28f, paint);
                    c.drawRect(x + s * .05f, top, x + s * .55f, top + s * .28f, paint);
                }
                return true;
            case "ping":
                paint.setColor(0xEEFFFFFF);
                c.drawCircle(x, y - s * .2f, s * .36f, paint);
                line(c, x, y, x, y + s * .6f, s * .16f, 0xEEFFFFFF);
                return true;
            case "revive":
                line(c, x, y - s * .5f, x, y + s * .5f, s * .26f, 0xEE7CE38B);
                line(c, x - s * .5f, y, x + s * .5f, y, s * .26f, 0xEE7CE38B);
                return true;
            case "share":
                paint.setColor(0xEEFFFFFF);
                c.drawCircle(x - s * .42f, y, s * .2f, paint);
                c.drawCircle(x + s * .36f, y - s * .38f, s * .2f, paint);
                c.drawCircle(x + s * .36f, y + s * .38f, s * .2f, paint);
                line(c, x - s * .42f, y, x + s * .36f, y - s * .38f, s * .09f, 0xEEFFFFFF);
                line(c, x - s * .42f, y, x + s * .36f, y + s * .38f, s * .09f, 0xEEFFFFFF);
                return true;
            case "swap":
                line(c, x - s * .5f, y - s * .2f, x + s * .5f, y - s * .2f, s * .13f, 0xEEFFFFFF);
                line(c, x + s * .2f, y - s * .48f, x + s * .5f, y - s * .2f, s * .13f, 0xEEFFFFFF);
                line(c, x - s * .5f, y + s * .25f, x + s * .5f, y + s * .25f, s * .13f, 0xEEFFFFFF);
                line(c, x - s * .2f, y + s * .53f, x - s * .5f, y + s * .25f, s * .13f, 0xEEFFFFFF);
                return true;
            case "molo":
                paint.setColor(0xEEFFFFFF);
                c.drawRoundRect(x - s * .28f, y - s * .05f, x + s * .28f, y + s * .68f, s * .12f, s * .12f, paint);
                c.drawRect(x - s * .11f, y - s * .32f, x + s * .11f, y, paint);
                paint.setColor(0xFFFF9A2A);
                c.drawOval(x - s * .2f, y - s * .75f, x + s * .2f, y - s * .28f, paint);
                return true;
            case "scope":
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(s * .12f);
                paint.setColor(0xEEFFFFFF);
                c.drawCircle(x, y, s * .45f, paint);
                c.drawLine(x - s * .75f, y, x + s * .75f, y, paint);
                c.drawLine(x, y - s * .75f, x, y + s * .75f, paint);
                paint.setStyle(Paint.Style.FILL);
                return true;
            case "bag":
                paint.setColor(0xEEFFFFFF);
                c.drawRoundRect(x - s * .45f, y - s * .35f, x + s * .45f, y + s * .6f, s * .2f, s * .2f, paint);
                line(c, x - s * .18f, y - s * .5f, x + s * .18f, y - s * .5f, s * .13f, 0xEEFFFFFF);
                line(c, x - s * .25f, y + s * .15f, x + s * .25f, y + s * .15f, s * .1f, 0x99000000);
                return true;
            case "heal":
                paint.setColor(0xEEFFFFFF);
                c.drawRoundRect(x - s * .55f, y - s * .4f, x + s * .55f, y + s * .5f, s * .15f, s * .15f, paint);
                line(c, x, y - s * .2f, x, y + s * .3f, s * .18f, 0xFFE5322B);
                line(c, x - s * .25f, y + s * .05f, x + s * .25f, y + s * .05f, s * .18f, 0xFFE5322B);
                return true;
            default:
                return false;
        }
    }

    private static String clock(float seconds) {
        int s = Math.max(0, (int) seconds);
        return (s / 60 < 10 ? "0" : "") + s / 60 + ":" + (s % 60 < 10 ? "0" : "") + s % 60;
    }

    static String name(int code, int count) {
        String n;
        if (code >= Arena.PISTOL && code <= Arena.LMG) n = Arena.GUNS[code];
        else if (code >= Arena.AMMO && code < Arena.AMMO + 4) n = Arena.AMMOS[code - Arena.AMMO];
        else if (code == Arena.BANDAGE) n = "Bandages";
        else if (code == Arena.FIRSTAID) n = "First Aid Kit";
        else if (code == Arena.DRINK) n = "Energy Drink";
        else if (code == Arena.PILLS) n = "Painkillers";
        else if (code >= Arena.SCOPE && code < Arena.SCOPE + 5) n = Arena.SCOPES[code - Arena.SCOPE] + "x Scope";
        else if (code == Arena.GRENADE) n = "Grenade";
        else if (code == Arena.MOLOTOV) n = "Molotov";
        else if (code == Arena.SMOKE) n = "Smoke";
        else if (code == Arena.REPAIR) n = "Repair Kit";
        else if (code == Arena.GRIP) n = "Grip";
        else if (code == Arena.EXTMAG) n = "Big Magazine";
        else if (code == Arena.WOOD) n = "Wood";
        else if (code >= Arena.VEST && code < Arena.VEST + 2) n = "Vest Lv." + (code - Arena.VEST + 1);
        else n = "Helmet Lv." + (code - Arena.HELMET + 1);
        return n + (count > 1 ? "  \u00D7" + count : "");
    }

    /** A small picture of a carried thing. */
    private void thing(Canvas c, int code, float x, float y, float s) {
        paint.setStyle(Paint.Style.FILL);
        if (code >= Arena.PISTOL && code <= Arena.LMG) {
            float len = code == Arena.PISTOL ? .5f : code == Arena.SMG ? .7f : 1;
            paint.setColor(0xFFE8ECF2);
            c.drawRect(x - s * len, y - s * .18f, x + s * len * .6f, y + s * .12f, paint);
            c.drawRect(x + s * len * .6f, y - s * .12f, x + s * len * 1.1f, y, paint);
            c.drawRect(x - s * .1f, y + s * .1f, x + s * .1f, y + s * .5f, paint);
            if (code != Arena.PISTOL) c.drawRect(x - s * len * 1.1f, y - s * .18f, x - s * len * .75f, y + s * .34f, paint);
            if (code == Arena.LMG) c.drawRect(x - s * .3f, y + s * .12f, x + s * .25f, y + s * .62f, paint);
            if (code == Arena.MARKSMAN || code == Arena.SNIPER) c.drawRect(x - s * .4f, y - s * .42f, x + s * .25f, y - s * .24f, paint);
        } else if (code >= Arena.AMMO && code < Arena.AMMO + 4) {
            int[] colour = {0xFFD9B13B, 0xFF4CAF62, 0xFFC07A40, 0xFFD9463A};
            paint.setColor(colour[code - Arena.AMMO]);
            for (int i = -1; i <= 1; i++) c.drawRoundRect(x + i * s * .42f - s * .15f, y - s * .5f, x + i * s * .42f + s * .15f, y + s * .5f, s * .15f, s * .15f, paint);
        } else if (code == Arena.BANDAGE || code == Arena.FIRSTAID) {
            paint.setColor(code == Arena.FIRSTAID ? 0xFFF2F4F7 : 0xFFEDE4CE);
            c.drawRoundRect(x - s * .65f, y - s * .5f, x + s * .65f, y + s * .5f, s * .2f, s * .2f, paint);
            line(c, x, y - s * .28f, x, y + s * .28f, s * .18f, 0xFFD9463A);
            line(c, x - s * .28f, y, x + s * .28f, y, s * .18f, 0xFFD9463A);
        } else if (code == Arena.DRINK || code == Arena.PILLS) {
            paint.setColor(code == Arena.DRINK ? 0xFF3D7BEA : 0xFFEC9336);
            c.drawRoundRect(x - s * .32f, y - s * .55f, x + s * .32f, y + s * .55f, s * .14f, s * .14f, paint);
            paint.setColor(0xFFF2F4F7);
            c.drawRect(x - s * .32f, y - s * .15f, x + s * .32f, y + s * .15f, paint);
        } else if (code >= Arena.SCOPE && code < Arena.SCOPE + 5) {
            paint.setColor(0xFFBFC6D2);
            c.drawRoundRect(x - s * .75f, y - s * .25f, x + s * .75f, y + s * .15f, s * .2f, s * .2f, paint);
            c.drawRect(x - s * .2f, y + s * .1f, x + s * .2f, y + s * .45f, paint);
            text(c, Arena.SCOPES[code - Arena.SCOPE] + "x", x, y - s * .35f, s * .5f, Paint.Align.CENTER);
        } else if (code >= Arena.GRENADE && code <= Arena.SMOKE) {
            icon(c, code == Arena.GRENADE ? "nade" : code == Arena.MOLOTOV ? "molo" : "smoke", x, y, s);
        } else if (code == Arena.REPAIR) {
            icon(c, "repair", x, y, s);
        } else if (code == Arena.WOOD) {
            icon(c, "build", x, y, s);
        } else if (code == Arena.GRIP) {
            line(c, x - s * .5f, y - s * .3f, x + s * .5f, y - s * .3f, s * .22f, 0xFFE8ECF2);
            line(c, x, y - s * .2f, x - s * .15f, y + s * .5f, s * .3f, 0xFFE8ECF2);
        } else if (code == Arena.EXTMAG) {
            paint.setColor(0xFFE8ECF2);
            c.drawRoundRect(x - s * .25f, y - s * .6f, x + s * .25f, y + s * .6f, s * .1f, s * .1f, paint);
            line(c, x - s * .25f, y + s * .25f, x + s * .25f, y + s * .25f, s * .08f, 0x99000000);
        } else if (code >= Arena.VEST && code < Arena.VEST + 2) {
            paint.setColor(code == Arena.VEST ? 0xFF8A9A6A : 0xFF7B86A0);
            c.drawRoundRect(x - s * .5f, y - s * .5f, x + s * .5f, y + s * .55f, s * .18f, s * .18f, paint);
            line(c, x, y - s * .5f, x, y + s * .5f, s * .08f, 0x88000000);
        } else {
            paint.setColor(code == Arena.HELMET ? 0xFF8A9A6A : 0xFF7B86A0);
            c.drawArc(x - s * .6f, y - s * .5f, x + s * .6f, y + s * .7f, 180, 180, true, paint);
            c.drawRect(x - s * .7f, y + s * .08f, x + s * .7f, y + s * .22f, paint);
        }
    }

    // ---- The match ----

    private void match(Canvas c) {
        Arena a = game.arena;
        Arena.Fighter you = a.you;
        boolean over = game.paid;
        int mode = mode();
        if (game.scoped && you.air == Arena.GROUND && you.vehicle == null && !over) sightGlass(c);
        if (you.hurt > 0) hurtShown = 14;
        if (hurtShown > 0) {
            hurtShown--;
            paint.setColor((int) (hurtShown * 5) << 24 | 0xFF0000);
            c.drawRect(0, 0, w, h, paint);
        }
        if (a.kills > shownKills) say("Eliminated an enemy  \u00B7  " + a.kills);
        shownKills = a.kills;
        float dx = you.x - a.zoneX, dy = you.y - a.zoneY;
        if (a.phase == Arena.PLAY && !a.flying && you.air == Arena.GROUND && dx * dx + dy * dy > a.zone * a.zone) {
            paint.setColor(0x223A7BD5);
            c.drawRect(0, 0, w, h, paint);
            float away = (float) Math.hypot(dx, dy);
            text(c, "Outside the safe zone: " + (int) Math.ceil((away - a.zone) / 60) + " m to safety", w / 2, h * .2f, u * 4.2f,
                    Paint.Align.CENTER, 0xFF9FD0FF);
            float loses = .6f + a.ring;
            text(c, "Losing " + (loses == (int) loses ? "" + (int) loses : String.format(java.util.Locale.US, "%.1f", loses))
                    + " health a second", w / 2, h * .2f + u * 5, u * 3.2f, Paint.Align.CENTER, 0xFFFFB4AB);
        }
        if (over) {
            result(c);
            return;
        }
        float nx = you.x - a.nextX, ny = you.y - a.nextY, gap = (float) Math.hypot(nx, ny) - a.next;
        if (a.phase == Arena.PLAY && !a.flying && !a.training && !a.yard && you.air == Arena.GROUND && a.next < a.world.size * .7f
                && gap > 0 && dx * dx + dy * dy <= a.zone * a.zone) {
            text(c, "Next safe zone " + (int) Math.ceil(gap / 60) + " m away" + (a.closing ? ", closing now" : ""), w / 2, h * .12f,
                    u * 3, Paint.Align.CENTER, 0xFFFFFFFF);
        }
        for (Arena.Ping p : a.pings) {
            if (p.team != you.team || p.from == you.id || p.serial == lastPing) continue;
            lastPing = p.serial;
            for (Arena.Fighter f : a.fighters) if (f.id == p.from) say(f.name + ": " + Arena.PINGS[p.kind & 3]);
        }
        team(c);
        compass(c);
        miniMap(c);
        feed(c);
        if (you.health <= 0 && a.yard) {
            text(c, a.death, w / 2, h * .36f, u * 4.4f, Paint.Align.CENTER, 0xFFFF8A80);
            text(c, "Back in a moment\u2026", w / 2, h * .43f, u * 3.6f, Paint.Align.CENTER);
        }
        if (you.health <= 0 && a.recallable(you)) {
            text(c, a.death, w / 2, h * .3f, u * 4, Paint.Align.CENTER, 0xFFFF8A80);
            text(c, "Your squad can recall you at a green tower", w / 2, h * .37f, u * 3.6f, Paint.Align.CENTER);
            key(c, w / 2 - u * 16, h * .62f, w / 2 + u * 16, h * .73f, "GIVE UP", u * 4.6f, 0xCC99303A, () -> game.gaveUp = true);
        }
        for (Arena.Tower t : a.towers) {
            if (you.health <= 0 || Arena.dist(you.x, you.y, t.x, t.y) > 420) continue;
            String words = !a.towersOpen() ? "Recall tower closed" : t.wait > 0 ? "Tower recharging " + (int) Math.ceil(t.wait) + " s"
                    : a.fallen() == null ? "Recall tower: nobody to bring back"
                    : t.charge > 0 ? "Recalling your squad " + (int) (t.charge * 100 / Arena.CALL) + "%" : "Step up to the tower to recall";
            text(c, words, w / 2, h * .26f, u * 4, Paint.Align.CENTER, 0xFF7CFF9B);
            if (t.charge > 0) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0x55FFFFFF);
                c.drawRect(w / 2 - u * 25, h * .29f, w / 2 + u * 25, h * .31f, paint);
                paint.setColor(0xFF30D158);
                c.drawRect(w / 2 - u * 25, h * .29f, w / 2 - u * 25 + u * 50 * t.charge / Arena.CALL, h * .31f, paint);
            }
        }
        if (you.down > 0 && you.health > 0) text(c, "Knocked down!", w / 2, h * .42f, u * 5, Paint.Align.CENTER, 0xFFFFB340);
        if (a.swimming(you)) text(c, "Swimming  \u00B7  find a boat or get ashore", w / 2, h * .28f, u * 3.4f, Paint.Align.CENTER, 0xFF9FD0FF);
        if (markSeen) {
            float x = markSX * w, y = markSY * h;
            paint.setColor(0xFFFFD34E);
            c.drawCircle(x, y, u * 1.4f, paint);
            line(c, x, y, x, y + u * 4, u * .4f, 0xFFFFD34E);
            text(c, (int) (Arena.dist(you.x, you.y, markX, markY) / 60) + " m", x, y - u * 2.5f, u * 2.8f, Paint.Align.CENTER);
        }

        if (a.phase == Arena.WAITING) {
            text(c, "SPAWN ISLAND", w / 2, h * .2f, u * 5, Paint.Align.CENTER);
            text(c, "Plane takes off in " + (int) Math.ceil(a.clock) + " s", w / 2, h * .26f, u * 4, Paint.Align.CENTER);
        } else if (you.air == Arena.PLANE) {
            text(c, "Tap JUMP over the place you want", w / 2, h * .22f, u * 4.4f, Paint.Align.CENTER);
            key(c, w * .5f - u * 24, h * .72f, w * .5f + u * 24, h * .86f, "JUMP", u * 7, 0xDD0A84FF,
                    () -> game.act(Arena.A_JUMP, 0));
        } else if (you.air != Arena.GROUND) {
            float ground = a.world.floor(you.x, you.y, you.z);
            text(c, Math.round((you.z - ground) / Arena.SKY_METRE) + " m", w / 2, h * .22f, u * 6, Paint.Align.CENTER);
            text(c, "Move with the left thumb. Push forward to dive.", w / 2, h * .28f, u * 3.2f, Paint.Align.CENTER);
            if (you.air == Arena.FALL) {
                key(c, w * .5f - u * 26, h * .72f, w * .5f + u * 26, h * .85f, "OPEN CHUTE", u * 5, 0xDD0A84FF,
                        () -> game.act(Arena.A_CHUTE, 0));
            }
        }

        if (mode == Controls.FOOT && you.air == Arena.GROUND) onFoot(c);
        else if (mode != Controls.FOOT) riding(c, mode);
        if (mode == Controls.FOOT && you.air != Arena.PLANE || mode == Controls.HELI && you.seat == 0) stick(c, mode);

        // Health, with the boost above it.
        float health = Math.max(0, you.health), left = w * .34f, right = w * .66f;
        glass(c, left, h * .945f, right, h * .975f, u, 0x66000000);
        paint.setColor(health > 60 ? 0xFFEDEFF2 : health > 30 ? 0xFFFFB340 : 0xFFFF453A);
        c.drawRect(left + u * .3f, h * .948f, left + (right - left - u * .3f) * health / 100, h * .972f, paint);
        paint.setColor(0xFFFFA62B);
        c.drawRect(left, h * .93f, left + (right - left) * you.boost / 60, h * .94f, paint);

        if (toast > 0) {
            toast--;
            text(c, toastText, w / 2, h * .34f, u * 4, Paint.Align.CENTER, 0xFFFFD34E);
        }
        // Settings and leaving.
        key(c, w * .755f, h * .02f, w * .755f + u * 9, h * .02f + u * 9, "\u2699", u * 6, 0x55000000,
                () -> { menuOpen = !menuOpen; release(); });
        voiceKeys(c, w * .755f, h * .02f + u * 10, u * 7);
        if (bagOpen) backpack(c);
        if (mapOpen) fullMap(c);
        if (wheel) wheel(c);
        if (menuOpen) menu(c);
    }

    private void sightGlass(Canvas c) {
        float zoom = Arena.zoom(game.arena.you), x = w / 2, y = h / 2, r = h * (zoom > 2 ? .46f : .3f);
        if (zoom > 2) {
            paint.setStyle(Paint.Style.STROKE);
            float wide = Math.max(w, h);
            paint.setStrokeWidth(wide);
            paint.setColor(0xF0000000);
            c.drawCircle(x, y, r + wide / 2, paint);
            paint.setStrokeWidth(u);
            paint.setColor(0xFF15171C);
            c.drawCircle(x, y, r, paint);
            paint.setStyle(Paint.Style.FILL);
            line(c, x - r, y, x - u * 2, y, u * .3f, 0xCC000000);
            line(c, x + u * 2, y, x + r, y, u * .3f, 0xCC000000);
            line(c, x, y + u * 2, x, y + r, u * .3f, 0xCC000000);
            line(c, x, y - r, x, y - u * 2, u * .3f, 0xCC000000);
        }
        paint.setColor(0xFFFF453A);
        c.drawCircle(x, y, u * .45f, paint);
        text(c, (zoom < 2 ? "1x" : (int) zoom + "x"), x + r * .5f, y + r * .7f, u * 3.6f, Paint.Align.CENTER);
    }

    private void stick(Canvas c, int mode) {
        Controls.Button b = game.controls.get(mode, "move");
        boolean held = stickHeld();
        float x = held ? fromX : b.x * w, y = held ? fromY : b.y * h, r = b.r * h;
        paint.setColor(0x33101820);
        c.drawCircle(x, y, r, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(u * .35f);
        paint.setColor(0x77FFFFFF);
        c.drawCircle(x, y, r, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xAAFFFFFF);
        c.drawCircle(x + game.moveX * r, y + game.moveY * r, r * .38f, paint);
    }

    private void onFoot(Canvas c) {
        Arena a = game.arena;
        Arena.Fighter you = a.you;
        // Cross-hair.
        if (!game.scoped) {
            float x = w / 2, y = h / 2, gap = u * 1.6f;
            paint.setColor(0xDDFFFFFF);
            c.drawCircle(x, y, u * .35f, paint);
            line(c, x - gap - u * 2, y, x - gap, y, u * .35f, 0xDDFFFFFF);
            line(c, x + gap, y, x + gap + u * 2, y, u * .35f, 0xDDFFFFFF);
            line(c, x, y - gap - u * 2, x, y - gap, u * .35f, 0xDDFFFFFF);
            line(c, x, y + gap, x, y + gap + u * 2, u * .35f, 0xDDFFFFFF);
        }
        for (Controls.Button b : game.controls.sets[0]) {
            if (b.id.equals("move")) continue;
            if (b.id.equals("drive") && a.nearVehicle(you) == null) continue;
            if (b.id.equals("scope") && you.gun() == Arena.FISTS) continue;
            int nade = nade(b);
            if (nade >= 0 && you.nades[nade] <= 0) continue;
            if (b.id.equals("repair") && (you.repairs <= 0 || a.damaged(you) == null)) continue;
            if (b.id.equals("swap") && you.guns[0] == 0 && you.guns[1] == 0) continue;
            if (b.id.equals("revive") && (you.reviving != null || a.downedNear(you) == null)) continue;
            if (b.id.equals("share") && a.takerNear(you) == null) continue;
            if (b.id.equals("ping") && !a.squad) continue;
            if (you.knocked && !b.id.equals("ping")) continue;
            boolean lit = b.id.startsWith("fire") && game.firing || b.id.equals("crouch") && you.stance == Arena.CROUCH
                    || b.id.equals("prone") && you.stance == Arena.PRONE || b.id.equals("peekl") && game.lean == -1
                    || b.id.equals("peekr") && game.lean == 1 || b.id.equals("scope") && game.scoped
                    || b.id.equals("sprint") && game.running || b.id.equals("drive")
                    || nade >= 0 && game.throwing == nade
                    || b.id.equals("build") && building || b.id.equals("ping") && pinging;
            String label = b.label;
            if (b.id.equals("drive")) label = a.nearVehicle(you).heli ? "FLY" : a.nearVehicle(you).boat ? "BOAT" : "DRIVE";
            round(c, b, lit, label);
            if (nade >= 0) {
                text(c, String.valueOf(you.nades[nade]), b.x * w + b.r * h * .7f, b.y * h - b.r * h * .6f, u * 3,
                        Paint.Align.CENTER);
            }
            if (b.id.equals("build")) {
                text(c, String.valueOf(you.wood), b.x * w + b.r * h * .7f, b.y * h - b.r * h * .6f, u * 3, Paint.Align.CENTER);
            }
            if (b.id.equals("heal")) {
                text(c, String.valueOf(you.meds[0] + you.meds[1] + you.meds[2] + you.meds[3]), b.x * w + b.r * h * .7f,
                        b.y * h - b.r * h * .6f, u * 3, Paint.Align.CENTER);
            }
        }
        if (game.throwing >= 0) {
            calloff.set(w / 2 - u * 17, h * .15f, w / 2 + u * 17, h * .15f + u * 11);
            glass(c, calloff.left, calloff.top, calloff.right, calloff.bottom, u * 5, 0xAAFF453A);
            text(c, "Slide here to cancel", w / 2, calloff.centerY() + u * 1.2f, u * 3.2f, Paint.Align.CENTER);
            text(c, "Drag to aim, let go to throw", w / 2, calloff.bottom + u * 4.5f, u * 3, Paint.Align.CENTER);
        } else calloff.setEmpty();
        // Sights to choose from.
        if (you.scopes != 0 && you.gun() != Arena.FISTS) {
            Controls.Button b = game.controls.get(0, "scope");
            float x = b.x * w - b.r * h - u * 13, y = b.y * h;
            float zoom = Arena.zoom(you);
            key(c, x, y - u * 4, x + u * 11, y + u * 4, zoom < 2 ? "1x" : (int) zoom + "x", u * 4, 0x66000000,
                    () -> game.act(Arena.A_SCOPE, 0));
        }
        // The guns in the belt.
        float[][] places = {{.385f, .12f}, {.51f, .12f}, {.635f, .065f}};
        for (int i = 0; i < 3; i++) {
            float left = places[i][0] * w, right = left + places[i][1] * w - u, top = h * .81f, bottom = h * .915f;
            glass(c, left, top, right, bottom, u * 2, you.slot == i ? 0x8832A0FF : 0x44101820);
            final int slot = i;
            tap(left, top, right, bottom, () -> game.act(Arena.A_SLOT, slot));
            int gun = you.guns[i];
            if (gun == 0) {
                text(c, i == 2 ? "Pistol" : "Empty", (left + right) / 2, top + u * 6.5f, u * 2.6f, Paint.Align.CENTER, 0x88FFFFFF);
                continue;
            }
            thing(c, gun, (left + right) / 2, top + u * 3.6f, u * 3.2f);
            text(c, you.mags[i] + " / " + you.ammo[Arena.USES[gun]], (left + right) / 2, bottom - u * 1.2f, u * 2.9f, Paint.Align.CENTER);
            if (you.slot == i && (you.grip || you.extmag)) {
                text(c, you.grip && you.extmag ? "GRIP \u00B7 BIG MAG" : you.grip ? "GRIP" : "BIG MAG", (left + right) / 2,
                        top - u * .8f, u * 2.1f, Paint.Align.CENTER, 0xFFFFD34E);
            }
        }
        float busy = Math.max(you.reload, you.heal);
        if (busy > 0) {
            key(c, w * .5f - u * 18, h * .58f, w * .5f + u * 18, h * .65f,
                    (you.reload > 0 ? "Reloading " : you.healing == Arena.REPAIR ? "Repairing " : "Using ") + (int) Math.ceil(busy) + " s", u * 3.4f, 0x77000000, null);
        }
        if (you.stamina < 1) {
            glass(c, w * .5f - u * 12, h * .775f, w * .5f + u * 12, h * .79f, u, 0x55000000);
            paint.setColor(0xFF5AC8FA);
            c.drawRect(w * .5f - u * 12, h * .775f, w * .5f - u * 12 + u * 24 * you.stamina, h * .79f, paint);
        }
        if (a.hidden(you)) text(c, "Hidden in grass", w / 2, h * .755f, u * 3, Paint.Align.CENTER, 0xFF7CE38B);
        if (building) {
            String[] names = {"Wall", "Ramp", "Cover"};
            for (int i = 0; i < 3; i++) {
                final int kind = i;
                float left = w / 2 - u * 20 + i * u * 14;
                key(c, left, h * .66f, left + u * 12, h * .66f + u * 8, names[i], u * 3.2f, 0xCC7A5A2E,
                        () -> game.act(Arena.A_BUILD, kind));
            }
        }
        if (pinging) {
            int[] colours = {0xCCD93A30, 0xCCB58A00, 0xCC248A45, 0xCCC96A00};
            for (int i = 0; i < 4; i++) {
                final int kind = i;
                float left = w / 2 - u * 34 + i * u * 17;
                key(c, left, h * .25f, left + u * 16, h * .25f + u * 8, Arena.PINGS[i], u * 2.7f, colours[i], () -> {
                    game.act(Arena.A_PING, Arena.throwArg(kind, game.yaw, game.pitch));
                    pinging = false;
                });
            }
        }
        if (you.knocked) {
            text(c, "Knocked down! A teammate can revive you.", w / 2, h * .32f, u * 4, Paint.Align.CENTER, 0xFFFF8A80);
        }
        if (you.reviving != null) {
            key(c, w * .5f - u * 18, h * .58f, w * .5f + u * 18, h * .65f, "Reviving " + (int) Math.ceil(you.reviveLeft)
                    + " s. Moving cancels.", u * 3, 0xAA1E6B3A, null);
        }
        if (a.hotLeft > Arena.HOT_LASTS - 9) {
            text(c, "HOT ZONE: better loot, see the orange ring on the map", w / 2, h * .22f, u * 3.2f, Paint.Align.CENTER, 0xFFFF9F0A);
        }
        pickup(c);
    }

    /** What lies within reach, as a list to choose from. */
    private void pickup(Canvas c) {
        Arena a = game.arena;
        Arena.Fighter you = a.you;
        List<Arena.Loot> near = new ArrayList<>();
        for (Arena.Loot l : a.loot) if (a.near(you, l)) near.add(l);
        if (near.isEmpty()) {
            hidePick = false;
            pickPage = 0;
            return;
        }
        float left = w * .195f, top = h * .50f, cell = w * .095f, tall = u * 12;
        if (hidePick) {
            key(c, left, top, left + u * 26, top + u * 7, "Items here: " + near.size(), u * 3, 0x77000000,
                    () -> hidePick = false);
            return;
        }
        if (pickPage * 6 >= near.size()) pickPage = 0;
        float right = left + cell * 3;
        glass(c, left, top - u * 6, right, top + tall * 2 + u, u * 1.5f, 0x77202830);
        // Swallows touches on the panel itself, so they do not move the view.
        tap(left, top - u * 6, right, top + tall * 2 + u, () -> {});
        text(c, "NEARBY", left + u * 2, top - u * 1.8f, u * 3, Paint.Align.LEFT);
        key(c, right - u * 8, top - u * 5.6f, right - u, top - u * .6f, "\u2715", u * 3, 0x55000000, () -> hidePick = true);
        if (near.size() > 6) {
            key(c, right - u * 22, top - u * 5.6f, right - u * 10, top - u * .6f, "More", u * 2.6f, 0x55000000, () -> pickPage++);
        }
        for (int i = 0; i < 6 && pickPage * 6 + i < near.size(); i++) {
            Arena.Loot l = near.get(pickPage * 6 + i);
            float x = left + (i % 3) * cell, y = top + (i / 3) * tall;
            glass(c, x + u * .4f, y + u * .4f, x + cell - u * .4f, y + tall - u * .4f, u, 0x66C8D4E0);
            thing(c, l.code, x + cell / 2, y + u * 4.4f, u * 3.2f);
            String words = name(l.code, l.count);
            text(c, words, x + cell / 2, y + u * 10.4f, Math.min(u * 2.4f, cell * 1.7f / Math.max(8, words.length())), Paint.Align.CENTER);
            final int id = l.id;
            tap(x, y, x + cell, y + tall, () -> game.act(Arena.A_PICK, id));
        }
    }

    private void riding(Canvas c, int mode) {
        Arena.Fighter you = game.arena.you;
        for (Controls.Button b : game.controls.sets[mode]) {
            if (b.id.equals("move")) continue;
            boolean gunning = b.id.equals("fire") || b.id.equals("swap");
            if (you.seat != 0 && !b.id.equals("exit") && !gunning) continue;
            if (b.id.equals("fire") && (!game.arena.canShoot(you) || you.gun() == Arena.FISTS)) continue;
            boolean lit = b.id.equals("gas") && game.gas > 0 || b.id.equals("brake") && game.gas < 0
                    || b.id.equals("left") && game.steer < 0 || b.id.equals("right") && game.steer > 0
                    || b.id.equals("up") && game.lift > 0 || b.id.equals("down") && game.lift < 0
                    || b.id.equals("fire") && game.firing;
            round(c, b, lit, b.label);
        }
        Arena.Vehicle v = you.vehicle;
        int gun = you.gun();
        if (gun != Arena.FISTS) {
            if (!game.scoped) {
                line(c, w / 2 - u * 2.5f, h / 2, w / 2 + u * 2.5f, h / 2, u * .35f, 0xDDFFFFFF);
                line(c, w / 2, h / 2 - u * 2.5f, w / 2, h / 2 + u * 2.5f, u * .35f, 0xDDFFFFFF);
            }
            text(c, Arena.GUNS[gun] + "  " + (you.reload > 0 ? "reloading" : you.mags[you.slot] + " / " + you.ammo[Arena.USES[gun]]),
                    w / 2, h * .89f, u * 3, Paint.Align.CENTER);
        }
        float part = v.health / Arena.maxHealth(v);
        glass(c, w / 2 - u * 14, h * .775f, w / 2 + u * 14, h * .795f, u, 0x66000000);
        paint.setColor(part > .5f ? 0xFF30D158 : part > .25f ? 0xFFFFD34E : 0xFFFF453A);
        c.drawRect(w / 2 - u * 14, h * .775f, w / 2 - u * 14 + u * 28 * part, h * .795f, paint);
        String text = (int) (Math.abs(v.speed) / 60 * 3.6f) + " km/h";
        if (v.heli) text += "   \u00B7   height " + (int) (v.z / 60) + " m";
        text(c, you.seat == 0 ? text : "Passenger  \u00B7  " + text, w / 2, h * .84f, u * 4, Paint.Align.CENTER);
    }

    /** Who got whom, newest at the bottom, under the map. */
    private void feed(Canvas c) {
        Arena a = game.arena;
        float y = u * 38;
        for (Arena.Feed line : a.feed) {
            String words = line.killer.isEmpty() ? line.victim + "  \u2620  " + Arena.CAUSES[line.cause]
                    : line.killer + "  [" + Arena.CAUSES[line.cause] + "]  " + line.victim;
            boolean mine = line.victimId == a.you.id || line.killer.equals(a.you.name);
            paint.setTextSize(u * 2.7f);
            float wide = paint.measureText(words) + u * 4;
            glass(c, w - u * 2 - wide, y, w - u * 2, y + u * 4.4f, u, mine ? 0xAA8A5A00 : 0x77000000);
            text(c, words, w - u * 4, y + u * 3.2f, u * 2.7f, Paint.Align.RIGHT);
            y += u * 5;
        }
    }

    private void team(Canvas c) {
        Arena a = game.arena;
        int side = a.you.team & 1;
        key(c, u * 2, u * 2, u * 27, u * 9, a.training ? "Practice" : a.yard ? "You " + a.score[side] + "  :  " + a.score[1 - side] + " Them"
                : "Alive  " + a.alive, u * (a.yard ? 3.1f : 3.6f), 0x88000000, null);
        key(c, u * 28, u * 2, u * 56, u * 9, "Eliminations  " + a.kills, u * 3.3f, 0x88000000, null);
        if (!a.squad) return;
        float y = u * 11;
        int number = 1;
        for (Arena.Fighter f : a.fighters) {
            if (f.team != a.you.team) continue;
            glass(c, u * 2, y, u * 27, y + u * 5.4f, u, 0x66000000);
            paint.setColor(f.knocked ? 0xFFFF453A : f.you ? 0xFFFFD34E : 0xFF30D158);
            c.drawRect(u * 2, y, u * 5.6f, y + u * 5.4f, paint);
            text(c, String.valueOf(number++), u * 3.8f, y + u * 4, u * 3.2f, Paint.Align.CENTER, 0xFF101010);
            text(c, f.name, u * 7, y + u * 3.6f, u * 2.7f, Paint.Align.LEFT);
            paint.setColor(f.health > 30 ? 0xFFEDEFF2 : 0xFFFF453A);
            c.drawRect(u * 7, y + u * 4.4f, u * 7 + u * 19 * Math.max(0, f.health) / 100, y + u * 5, paint);
            y += u * 6.2f;
        }
    }

    private void compass(Canvas c) {
        float mid = w / 2, half = u * 42;
        double heading = (Math.toDegrees(game.yaw) + 90) % 360;
        if (heading < 0) heading += 360;
        String[] names = {"N", "NE", "E", "SE", "S", "SW", "W", "NW"};
        for (int i = 0; i < 24; i++) {
            double off = ((i * 15 - heading) % 360 + 540) % 360 - 180;
            if (Math.abs(off) > 62) continue;
            float x = mid + (float) off / 62 * half;
            line(c, x, u * 1.5f, x, u * 2.8f, u * .25f, 0xAAFFFFFF);
            text(c, i % 3 == 0 ? names[i / 3] : String.valueOf(i * 15), x, u * 6.4f, i % 3 == 0 ? u * 3.8f : u * 2.6f, Paint.Align.CENTER);
        }
        paint.setColor(0xFFFFFFFF);
        path.reset();
        path.moveTo(mid - u, u * .2f);
        path.lineTo(mid + u, u * .2f);
        path.lineTo(mid, u * 1.8f);
        path.close();
        c.drawPath(path, paint);
        text(c, String.valueOf((int) heading), mid, u * 10.6f, u * 3.4f, Paint.Align.CENTER);
    }

    /** Draws the land into a square: k is pixels per unit, and ox, oy where the world's corner lands. */
    private void land(Canvas c, float ox, float oy, float k, boolean detail) {
        World world = game.arena.world;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(world.map == World.DESERT || world.map == World.DUNES ? 0xCCB89A62 : world.map == World.CITY ? 0xCC3C4250 : 0xCC55763C);
        if (world.map == World.ISLAND) {
            // Land only, row by row, over the blue.
            for (int j = 0; j < world.waterAcross; j++) {
                int from = -1;
                for (int i = 0; i <= world.waterAcross; i++) {
                    boolean dry = i < world.waterAcross && !world.wet((i + .5f) * World.WET, (j + .5f) * World.WET);
                    if (dry && from < 0) from = i;
                    if (!dry && from >= 0) {
                        c.drawRect(ox + from * World.WET * k, oy + j * World.WET * k, ox + i * World.WET * k,
                                oy + (j + 1) * World.WET * k + 1, paint);
                        from = -1;
                    }
                }
            }
        } else c.drawRect(ox, oy, ox + world.size * k, oy + world.size * k, paint);
        paint.setColor(0xFF8B8D92);
        for (float[] r : world.roads) c.drawRect(ox + r[0] * k, oy + r[1] * k, ox + r[2] * k, oy + r[3] * k, paint);
        paint.setColor(0xFFE9E2D0);
        for (World.House house : world.houses) {
            c.drawRect(ox + house.x * k, oy + house.y * k, ox + (house.x + house.w) * k, oy + (house.y + house.d) * k, paint);
        }
        if (detail) for (World.Town t : world.towns) text(c, t.name, ox + t.x * k, oy + (t.y - t.radius * .7f) * k, u * 2.8f, Paint.Align.CENTER);
    }

    private static final int[] PING_COLOURS = {0xFFFF453A, 0xFFFFD34E, 0xFF30D158, 0xFFFF9F0A};

    private void marks(Canvas c, float ox, float oy, float k) {
        Arena a = game.arena;
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(u * .4f);
        if (a.phase == Arena.PLAY && !a.training && !a.yard) {
            paint.setColor(0xFF2E9BFF);
            c.drawCircle(ox + a.zoneX * k, oy + a.zoneY * k, a.zone * k, paint);
            paint.setColor(0xFFFFFFFF);
            if (a.next < a.world.size * .7f) c.drawCircle(ox + a.nextX * k, oy + a.nextY * k, a.next * k, paint);
        }
        if (a.hotLeft > 0) {
            paint.setColor(0xFFFF9F0A);
            c.drawCircle(ox + a.hotX * k, oy + a.hotY * k, Math.max(u * 1.6f, 420 * k), paint);
        }
        paint.setStyle(Paint.Style.FILL);
        if (a.phase == Arena.PLAY && a.flying || a.phase == Arena.WAITING) {
            line(c, ox + a.fromX * k, oy + a.fromY * k, ox + a.toX * k, oy + a.toY * k, u * .5f, 0xCCFFD34E);
            paint.setColor(0xFFFFFFFF);
            if (a.flying) c.drawCircle(ox + a.planeX() * k, oy + a.planeY() * k, u * 1.1f, paint);
        }
        // Vehicles standing free, or with your own side aboard.
        for (Arena.Vehicle v : a.vehicles) {
            if (v.health <= 0) continue;
            boolean theirs = false;
            for (Arena.Fighter f : v.seats) if (f != null && f.team != a.you.team) theirs = true;
            if (theirs) continue;
            float x = ox + v.x * k, y = oy + v.y * k, half = u * (v.heli ? .9f : .6f);
            paint.setColor(v.heli ? 0xFFBFA7FF : v.boat ? 0xFF7FE3FF : 0xFFE8ECF2);
            c.drawRect(x - half, y - half * .7f, x + half, y + half * .7f, paint);
        }
        for (Arena.Crate crate : a.crates) {
            if (!crate.supply) continue;
            float x = ox + crate.x * k, y = oy + crate.y * k;
            paint.setColor(0xFFFF7A1A);
            c.drawRect(x - u * .9f, y - u * .1f, x + u * .9f, y + u * 1.2f, paint);
            c.drawArc(x - u * 1.3f, y - u * 1.9f, x + u * 1.3f, y + u * .3f, 180, 180, true, paint);
        }
        if (a.phase == Arena.PLAY && !a.flying && !a.training && !a.yard && a.next < a.world.size * .7f) {
            float dx = a.you.x - a.nextX, dy = a.you.y - a.nextY, far = (float) Math.hypot(dx, dy);
            if (far > a.next) {
                line(c, ox + a.you.x * k, oy + a.you.y * k, ox + (a.nextX + dx / far * a.next) * k, oy + (a.nextY + dy / far * a.next) * k,
                        u * .3f, 0xAAFFFFFF);
            }
        }
        for (Arena.Ping p : a.pings) {
            if (p.team != a.you.team) continue;
            paint.setColor(PING_COLOURS[p.kind & 3]);
            c.drawCircle(ox + p.x * k, oy + p.y * k, u * 1.3f, paint);
        }
        for (Arena.Tower t : a.towers) {
            float x = ox + t.x * k, y = oy + t.y * k;
            paint.setColor(!a.towersOpen() && a.phase == Arena.PLAY || t.wait > 0 ? 0xFF888888 : 0xFF30D158);
            c.drawRect(x - u * .35f, y - u * 2, x + u * .35f, y + u, paint);
            c.drawCircle(x, y - u * 2.2f, u * .9f, paint);
        }
        if (markX >= 0) {
            paint.setColor(0xFFFFD34E);
            c.drawCircle(ox + markX * k, oy + markY * k, u * 1.1f, paint);
        }
        for (Arena.Fighter f : a.fighters) {
            if (f.you || f.health <= 0 || !a.shows(f)) continue;
            paint.setColor(f.team == a.you.team ? 0xFF30D158 : 0xFFFF453A);
            c.drawCircle(ox + f.x * k, oy + f.y * k, u * .9f, paint);
            // A ring round an enemy who has just fired.
            if (f.team != a.you.team && f.loud > 0) {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(u * .3f);
                c.drawCircle(ox + f.x * k, oy + f.y * k, u * 1.8f, paint);
                paint.setStyle(Paint.Style.FILL);
            }
        }
        // You, as an arrow.
        float x = ox + a.you.x * k, y = oy + a.you.y * k, cos = (float) Math.cos(game.yaw), sin = (float) Math.sin(game.yaw);
        paint.setColor(0xFFFFD34E);
        path.reset();
        path.moveTo(x + cos * u * 2.2f, y + sin * u * 2.2f);
        path.lineTo(x - cos * u * 1.4f - sin * u * 1.3f, y - sin * u * 1.4f + cos * u * 1.3f);
        path.lineTo(x - cos * u * 1.4f + sin * u * 1.3f, y - sin * u * 1.4f - cos * u * 1.3f);
        path.close();
        c.drawPath(path, paint);
    }

    private void miniMap(Canvas c) {
        Arena a = game.arena;
        float size = u * 27, left = w - size - u * 2, top = u * 2;
        // The whole map from the air; the streets around you on foot.
        boolean whole = a.phase == Arena.WAITING || a.you.air != Arena.GROUND;
        float span = whole ? a.world.size : 3600, k = size / span;
        float ox = whole ? left : left + size / 2 - a.you.x * k, oy = whole ? top : top + size / 2 - a.you.y * k;
        c.save();
        c.clipRect(left, top, left + size, top + size);
        paint.setColor(0xCC2C5F86);
        c.drawRect(left, top, left + size, top + size, paint);
        land(c, ox, oy, k, false);
        marks(c, ox, oy, k);
        c.restore();
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(u * .3f);
        paint.setColor(0x88FFFFFF);
        c.drawRect(left, top, left + size, top + size, paint);
        paint.setStyle(Paint.Style.FILL);
        tap(left, top, left + size, top + size, () -> { mapOpen = true; release(); });
        if (a.phase == Arena.PLAY && !a.training && !a.yard) {
            String words = a.flying ? "In flight" : a.closing ? "Zone closing " + clock(a.zoneClock)
                    : a.ring >= 6 ? "Final zone" : "Zone moves " + clock(a.zoneClock);
            key(c, left, top + size + u * .6f, left + size, top + size + u * 6, words, u * 2.8f,
                    a.closing ? 0xAAC0392B : 0x88000000, null);
        }
    }

    private void fullMap(Canvas c) {
        Arena a = game.arena;
        paint.setColor(0xDD0A0F1C);
        c.drawRect(0, 0, w, h, paint);
        float size = h * .94f, left = w / 2 - size / 2, top = h * .03f, k = size / a.world.size;
        tap(0, 0, w, h, () -> {});
        c.save();
        c.clipRect(left, top, left + size, top + size);
        land(c, left, top, k, true);
        marks(c, left, top, k);
        c.restore();
        // Tapping the map places a marker there.
        Hit hit = new Hit();
        hit.area.set(left, top, left + size, top + size);
        hit.run = () -> {
            markX = (touchX - left) / k;
            markY = (touchY - top) / k;
        };
        next.add(hit);
        key(c, left + size + u * 3, top, left + size + u * 22, top + u * 9, "Close", u * 3.8f, 0xCC0A84FF, () -> mapOpen = false);
        key(c, left + size + u * 3, top + u * 12, left + size + u * 22, top + u * 21, "Clear mark", u * 3, 0x55FFFFFF, () -> markX = -1);
        text(c, World.MAPS[a.map], left - u * 2, top + u * 6, u * 3.6f, Paint.Align.RIGHT);
        text(c, "Tap to mark", left - u * 2, top + u * 12, u * 3, Paint.Align.RIGHT);
    }

    private void backpack(Canvas c) {
        Arena.Fighter you = game.arena.you;
        tap(0, 0, w, h, () -> bagOpen = false);
        float left = w * .16f, right = w * .84f, top = h * .08f, bottom = h * .92f;
        glass(c, left, top, right, bottom, u * 4, 0xE0182036);
        tap(left, top, right, bottom, () -> {});
        text(c, "BACKPACK", left + u * 4, top + u * 8, u * 5, Paint.Align.LEFT);
        text(c, "Vest " + (you.vest == 0 ? "none" : "Lv." + you.vest) + "   Helmet " + (you.helmet == 0 ? "none" : "Lv." + you.helmet),
                right - u * 16, top + u * 8, u * 3, Paint.Align.RIGHT);
        key(c, right - u * 11, top + u * 2, right - u * 2, top + u * 10, "\u2715", u * 4, 0x55FFFFFF, () -> bagOpen = false);
        float wide = (right - left - u * 8) / 3;
        for (int i = 0; i < 3; i++) {
            float x = left + u * 2 + i * (wide + u * 2);
            glass(c, x, top + u * 13, x + wide, top + u * 33, u * 2, you.slot == i ? 0x7732A0FF : 0x33FFFFFF);
            int gun = you.guns[i];
            final int slot = i;
            if (gun != 0) {
                thing(c, gun, x + wide / 2, top + u * 21, u * 5);
                text(c, Arena.GUNS[gun] + "  " + you.mags[i] + "/" + Arena.mag(you, gun), x + wide / 2, top + u * 31, u * 3, Paint.Align.CENTER);
                tap(x, top + u * 13, x + wide, top + u * 33, () -> { game.act(Arena.A_SLOT, slot); bagOpen = false; });
            } else text(c, i == 2 ? "No pistol" : "Empty slot", x + wide / 2, top + u * 25, u * 3, Paint.Align.CENTER, 0x88FFFFFF);
        }
        List<int[]> carried = new ArrayList<>();
        for (int i = 0; i < 4; i++) if (you.meds[i] > 0) carried.add(new int[]{Arena.BANDAGE + i, you.meds[i]});
        for (int i = 0; i < 3; i++) if (you.nades[i] > 0) carried.add(new int[]{Arena.GRENADE + i, you.nades[i]});
        for (int i = 0; i < 4; i++) if (you.ammo[i] > 0) carried.add(new int[]{Arena.AMMO + i, you.ammo[i]});
        for (int i = 0; i < 5; i++) if ((you.scopes & (1 << i)) != 0) carried.add(new int[]{Arena.SCOPE + i, 1});
        float cell = (right - left - u * 4) / 5, tall = u * 17;
        for (int i = 0; i < carried.size() && i < 15; i++) {
            int code = carried.get(i)[0], count = carried.get(i)[1];
            float x = left + u * 2 + (i % 5) * cell, y = top + u * 36 + (i / 5) * tall;
            glass(c, x + u * .5f, y, x + cell - u * .5f, y + tall - u, u * 1.5f, 0x44C8D4E0);
            thing(c, code, x + cell / 2, y + u * 6, u * 4);
            text(c, name(code, count), x + cell / 2, y + u * 14, u * 2.5f, Paint.Align.CENTER);
            if (code >= Arena.BANDAGE && code <= Arena.PILLS) {
                tap(x, y, x + cell, y + tall, () -> { game.act(Arena.A_USE, code); bagOpen = false; });
            }
        }
        if (carried.isEmpty()) text(c, "Nothing yet. Walk into houses to find things.", w / 2, top + u * 48, u * 3.4f, Paint.Align.CENTER);
        text(c, "Tap a gun to hold it, or medicine to use it.", w / 2, bottom - u * 3, u * 2.8f, Paint.Align.CENTER, 0xAAFFFFFF);
    }

    private void menu(Canvas c) {
        tap(0, 0, w, h, () -> menuOpen = false);
        float left = w * .5f - u * 36, right = w * .5f + u * 36;
        glass(c, left, h * .14f, right, h * .86f, u * 4, 0xEA182036);
        tap(left, h * .14f, right, h * .86f, () -> {});
        text(c, "Settings", w / 2, h * .14f + u * 8, u * 5, Paint.Align.CENTER);
        settings(c, left + u * 4, h * .14f + u * 12, right - u * 4, true);
        key(c, left + u * 4, h * .86f - u * 11, w / 2 - u, h * .86f - u * 3, "Resume", u * 3.6f, 0xCC0A84FF, () -> menuOpen = false);
        key(c, w / 2 + u, h * .86f - u * 11, right - u * 4, h * .86f - u * 3, game.arena.training ? "Leave" : "Leave match", u * 3.6f, 0x99FF453A,
                () -> { menuOpen = false; game.leave(); });
    }

    private void result(Canvas c) {
        Arena a = game.arena;
        boolean won = a.won();
        float left = w / 2 - u * 58, right = w / 2 + u * 58;
        glass(c, left, u * 10, right, u * 62, u * 5, 0xD0182444);
        text(c, won ? (a.yard ? "YOUR SIDE WINS!" : "WINNER WINNER!") : a.yard ? "DEFEAT" : "ELIMINATED", w / 2, u * 24, u * 9, Paint.Align.CENTER, won ? 0xFFFFD34E : 0xFFFFFFFF);
        text(c, a.yard ? "Score " + a.score[a.you.team & 1] + " : " + a.score[1 - (a.you.team & 1)]
                : "#" + game.place + " of " + (a.squad ? a.sides() + " squads" : String.valueOf(a.total)), w / 2, u * 35, u * 6, Paint.Align.CENTER);
        if (!a.yard && a.you.health <= 0) text(c, a.death, w / 2, u * 50.5f, u * 3.2f, Paint.Align.CENTER, 0xFFFF8A80);
        text(c, "Eliminations " + a.kills + "   Best " + game.prefs.getInt("best", 0) + "   Wins " + game.prefs.getInt("wins", 0),
                w / 2, u * 45, u * 4, Paint.Align.CENTER);
        text(c, "+" + game.earned + " coins" + (game.gained > 0 ? "   +" + game.gained + " rank points" : ""),
                w / 2, u * 56, u * 4.6f, Paint.Align.CENTER, 0xFFFFD34E);
        if (game.rankUp >= 0) text(c, "RANK UP!  " + Rank.NAMES[game.rankUp], w / 2, u * 68, u * 5.5f,
                Paint.Align.CENTER, Rank.COLOURS[game.rankUp]);
        if (!game.joined()) {
            key(c, w / 2 - u * 50, h - u * 24, w / 2 - u * 3, h - u * 8, "PLAY AGAIN", u * 4.6f, 0xDD0A84FF,
                    () -> { game.toLobby(); game.findMatch(); });
            key(c, w / 2 + u * 3, h - u * 24, w / 2 + u * 50, h - u * 8, "LOBBY", u * 5, 0x99182444, game::leave);
        } else {
            key(c, w / 2 - u * 25, h - u * 24, w / 2 + u * 25, h - u * 8, "LOBBY", u * 5, 0x99182444, game::toLobby);
        }
    }

    // ---- The lobby ----

    private Set<String> owned() {
        return new HashSet<>(game.prefs.getStringSet("owned", new HashSet<String>()));
    }

    private int coins() {
        return game.prefs.getInt("coins", 100);
    }

    private void choose(Shop.Item item) {
        if (!Shop.owns(owned(), item)) {
            if (item.price < 0) {
                say("Reach " + (item.id.equals("helm8") ? "Gold" : item.id.equals("pack7") ? "Diamond" : "Ace") + " by the month's end");
                return;
            }
            if (coins() < item.price) {
                say("Not enough coins yet");
                return;
            }
            Set<String> mine = owned();
            mine.add(item.id);
            game.prefs.edit().putStringSet("owned", mine).putInt("coins", coins() - item.price).apply();
            game.sound(5);
        }
        game.prefs.edit().putString("wear" + item.kind + (item.kind == Shop.OUTFIT ? "_" + item.look : ""), item.id).apply();
        trying = item;
        if (item.kind == Shop.EMOTE) game.play(item.value[0]);
        game.hello();
        game.room();
    }

    private void open(int which) {
        panel = which;
        wheel = false;
        page = 0;
        trying = null;
        if (which == FRIENDS && (Build.VERSION.SDK_INT < 31
                || getContext().checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED)) {
            findPaired();
        }
    }

    private void lobby(Canvas c) {
        boolean idle = game.screen == Strike3DActivity.LOBBY;
        // Name card and coins along the top.
        glass(c, u * 2, u * 2, u * 46, u * 15, u * 2, 0x88101426);
        paint.setColor(0xFF32A0E8);
        c.drawCircle(u * 9, u * 8.5f, u * 5, paint);
        String name = game.myName();
        text(c, name.isEmpty() ? "?" : name.substring(0, 1).toUpperCase(), u * 9, u * 10.6f, u * 6, Paint.Align.CENTER);
        text(c, name, u * 17, u * 7, u * 3.8f, Paint.Align.LEFT);
        int points = game.points(), tier = Rank.of(points);
        text(c, Rank.NAMES[tier] + "  \u00B7  " + points + "  \u00B7  " + Rank.daysLeft(java.util.Calendar.getInstance()) + "d left", u * 17, u * 11.2f, u * 2.8f, Paint.Align.LEFT, Rank.COLOURS[tier]);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x44FFFFFF);
        c.drawRect(u * 17, u * 12.4f, u * 43, u * 13.4f, paint);
        paint.setColor(Rank.COLOURS[tier]);
        c.drawRect(u * 17, u * 12.4f, u * 17 + u * 26 * Rank.progress(points), u * 13.4f, paint);
        if (idle) tap(u * 2, u * 2, u * 46, u * 15, this::rename);
        key(c, w - u * 30, u * 2.5f, w - u * 3, u * 10, "\u25C9 " + coins(), u * 3.8f, 0x99705818, null);
        if (!idle) return;
        String note = game.prefs.getString("rewardNote", "");
        if (!note.isEmpty()) {
            say(note);
            toast = 400;
            game.prefs.edit().remove("rewardNote").apply();
        }

        if (panel == NONE) {
            plates(c);
            voiceKeys(c, u * 48, u * 2.5f, u * 9);
            // Cards down the right.
            key(c, w - u * 30, u * 15, w - u * 3, u * 30, "STORE", u * 5, 0xBBD9A21B, () -> open(STORE));
            key(c, w - u * 30, u * 32, w - u * 3, u * 43, Figure.NAMES[game.look] + " \u203A", u * 2.8f, 0x99301848, () -> {
                game.look = (game.look + 1) % 3;
                game.prefs.edit().putInt("look", game.look).apply();
                game.hello();
                game.room();
            });
            // Mode, map and the start button, bottom left.
            boolean guest = game.joined();
            key(c, u * 3, h - u * 49, u * 47, h - u * 41, game.mode != 0 ? "Friends " + (game.squadMode ? "on your side" : "against you")
                    : game.squadMode ? "Squad of 4  \u00B7  computer fills gaps" : "Solo  \u00B7  everyone for themselves", u * 2.7f, 0x99101426, guest ? null : () -> {
                game.squadMode = !game.squadMode;
                game.prefs.edit().putBoolean("squad", game.squadMode).apply();
                game.room();
            });
            if (!guest && !game.hosting()) {
                key(c, u * 25.5f, h - u * 58, u * 47, h - u * 50.5f, "\u25CE TRAINING", u * 3, 0xCC1E7A52,
                        game::startTraining);
            }
            String[] modes = {"SURVIVAL", "1 v 1 DUEL", "4 v 4"};
            key(c, u * 3, h - u * 58, guest || game.hosting() ? u * 47 : u * 24.5f, h - u * 50.5f,
                    modes[game.mode] + " \u203A", u * 3, 0xCC7A3FB0, guest ? null : () -> {
                game.mode = (game.mode + 1) % 3;
                game.prefs.edit().putInt("mode", game.mode).apply();
                game.room();
            });
            float top = h - u * 40, bottom = h - u * 27;
            key(c, u * 3, top, u * 47, bottom, World.MAPS[game.matchMap()] + (game.mode == 0 ? " \u203A" : ""), u * 3.8f, 0xBB24476B, guest || game.mode != 0 ? null : () -> {
                game.map = game.map == World.DUNES ? World.ISLAND : game.map == World.ISLAND ? 0 : game.map + 1;
                game.prefs.edit().putInt("map", game.map).apply();
                game.room();
            });
            text(c, game.mode == 1 ? "First to 5" : game.mode == 2 ? "First team to 20"
                    : game.map == World.VALLEY || game.map == World.DUNES || game.map == World.ISLAND ? "Big map \u00B7 40 players" : "20 players", u * 25, bottom - u * 1.4f, u * 2.4f, Paint.Align.CENTER, 0xCCFFFFFF);
            key(c, u * 3, h - u * 25, u * 47, h - u * 9, guest ? "WAITING" : "START", u * 9,
                    guest ? 0x99555B66 : 0xEEF0B400, guest ? null : game::findMatch);
            // The menu along the bottom.
            String[] menu = {"SETTINGS", "EMOTE", "FRIENDS", "STORE", "INVENTORY"};
            float x = u * 52, each = (w - u * 3 - x) / menu.length;
            glass(c, x, h - u * 9, w - u * 3, h - u * 1.5f, u * 2, 0x77101426);
            for (int i = 0; i < menu.length; i++) {
                final int which = i;
                text(c, menu[i], x + each * (i + .5f), h - u * 4, u * 3.2f, Paint.Align.CENTER,
                        i == 2 && game.friendCount() > 0 ? 0xFF30D158 : 0xFFFFFFFF);
                tap(x + each * i, h - u * 10, x + each * (i + 1), h, () -> {
                    if (which == 0) open(SETTINGS);
                    else if (which == 1) wheel = !wheel;
                    else open(which == 2 ? FRIENDS : which == 3 ? STORE : BAG);
                });
            }
        } else if (panel == STORE || panel == BAG) shelves(c);
        else if (panel == FRIENDS) friendsPanel(c);
        else if (panel == SETTINGS) {
            float left = w - u * 90, right = w - u * 3;
            glass(c, left, u * 3, right, h - u * 3, u * 5, 0xE0182444);
            tap(left, u * 3, right, h - u * 3, () -> {});
            text(c, "Settings", left + u * 4, u * 12, u * 5.5f, Paint.Align.LEFT);
            close(c, right);
            settings(c, left + u * 4, u * 18, right - u * 4, false);
        }
        if (wheel) wheel(c);
        if (toast > 0) {
            toast--;
            text(c, toastText, w / 2, h * .2f, u * 4, Paint.Align.CENTER, 0xFFFFD34E);
        }
    }

    /** A ring of the emotes you own; the chosen one comes first. */
    private void wheel(Canvas c) {
        Set<String> mine = owned();
        List<Shop.Item> have = new ArrayList<>(Shop.shelf(Shop.EMOTE, game.look));
        for (int i = have.size() - 1; i >= 0; i--) if (!Shop.owns(mine, have.get(i))) have.remove(i);
        Shop.Item first = game.worn(Shop.EMOTE, game.look);
        if (have.remove(first)) have.add(0, first);
        float cx = w / 2, cy = h / 2, ring = u * 29, r = u * 9;
        tap(0, 0, w, h, () -> wheel = false);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0x88000000);
        c.drawCircle(cx, cy, ring + r + u * 3, paint);
        for (int i = 0; i < have.size(); i++) {
            double a = -Math.PI / 2 + i * Math.PI * 2 / have.size();
            float x = cx + (float) Math.cos(a) * ring, y = cy + (float) Math.sin(a) * ring;
            final int which = have.get(i).value[0];
            key(c, x - r, y - r * .8f, x + r, y + r * .8f, have.get(i).name, u * 2.6f, i == 0 ? 0xDD7A3FB0 : 0xCC28304A, () -> {
                game.play(which);
                wheel = false;
            });
        }
        key(c, cx - u * 9, cy - u * 6, cx + u * 9, cy + u * 6, "Close", u * 3.6f, 0x99FF453A, () -> wheel = false);
    }

    /** Names under the characters, with places for friends to join. */
    private void plates(Canvas c) {
        List<String> names = new ArrayList<>();
        names.add(game.myName());
        if (game.hosting()) {
            for (int i = 0; i < Link.FRIENDS; i++) if (game.link.has(i)) names.add(game.friends[i].name);
        } else if (game.joined()) {
            for (int i = 0; i < game.roomSize; i++) if (i != game.myPlace) names.add(game.friends[i].name);
        }
        for (int i = 0; i < 4; i++) {
            float x = feet[i][0] * w, y = Math.min(h - u * 13, feet[i][1] * h + u * (i % 2 == 0 ? 2 : 1));
            if (x < u * 50 || x > w - u * 12) x = Math.max(u * 56 + i * u * 4, Math.min(x, w - u * 14));
            if (i < names.size()) {
                glass(c, x - u * 11, y, x + u * 11, y + u * 6.4f, u, 0xAA101426);
                text(c, "\u2713 " + names.get(i), x, y + u * 4.4f, u * 3, Paint.Align.CENTER, i == 0 ? 0xFFFFD34E : 0xFFFFFFFF);
            } else {
                float cy = h * .42f;
                key(c, x - u * 5, cy - u * 5, x + u * 5, cy + u * 5, "+", u * 6, 0x44FFFFFF, () -> open(FRIENDS));
            }
        }
    }

    private void close(Canvas c, float right) {
        key(c, right - u * 14, u * 5, right - u * 3, u * 15, "\u2715", u * 5, 0x44FFFFFF, () -> {
            panel = NONE;
            trying = null;
        });
    }

    /** The store and the inventory: kinds down the edge, a grid of cards beside them, the preview to the left. */
    private void shelves(Canvas c) {
        float right = w - u * 2, edge = right - u * 17, left = edge - u * 68;
        glass(c, left, u * 2, right, h - u * 2, u * 3, 0xD0141B30);
        tap(left, u * 2, right, h - u * 2, () -> {});
        for (int i = 0; i < Shop.KINDS.length; i++) {
            final int which = i;
            float top = u * 3 + i * u * 10.5f;
            key(c, edge, top, right - u, top + u * 9.6f, Shop.KINDS[i], u * 2.9f, shelf == i ? 0xEEE0A11B : 0x33FFFFFF,
                    () -> { shelf = which; page = 0; trying = null; wheel = false; });
        }
        text(c, panel == STORE ? "Store" : "Inventory", left + u * 3, u * 11, u * 5, Paint.Align.LEFT);
        key(c, edge - u * 12, u * 4, edge - u * 2, u * 13, "\u2715", u * 4.4f, 0x44FFFFFF, () -> {
            panel = NONE;
            trying = null;
        });
        text(c, "\u25C9 " + coins(), edge - u * 15, u * 10.8f, u * 3.8f, Paint.Align.RIGHT, 0xFFFFD34E);
        List<Shop.Item> items = Shop.shelf(shelf, game.look);
        Set<String> mine = owned();
        if (panel == BAG) for (int i = items.size() - 1; i >= 0; i--) if (!Shop.owns(mine, items.get(i))) items.remove(i);
        float wide = u * 21.5f, tall = u * 19.5f;
        int pages = Math.max(1, (items.size() + 11) / 12), from = page % pages * 12;
        if (pages > 1) {
            key(c, left + u * 2, h - u * 7, left + u * 30, h - u * 1, "More \u203A  " + (page % pages + 1) + "/" + pages, u * 3,
                    0x990A84FF, () -> page = (page + 1) % pages);
        }
        for (int i = 0; i + from < items.size() && i < 12; i++) {
            Shop.Item item = items.get(from + i);
            float x = left + u * 1.5f + (i % 3) * u * 22, y = u * 16 + (i / 3) * u * 20.3f;
            boolean has = Shop.owns(mine, item), using = game.worn(item.kind, game.look) == item;
            glass(c, x, y, x + wide, y + tall, u * 2, trying == item ? 0x6632D7FF : using ? 0x55E0A11B : 0x2AFFFFFF);
            // Try before you buy.
            tap(x, y, x + wide, y + tall, () -> {
                trying = item;
                if (item.kind == Shop.EMOTE) game.play(item.value[0]);
            });
            icon(c, item, x + wide / 2, y + u * 5.2f);
            text(c, item.name, x + wide / 2, y + u * 12, u * 2.6f, Paint.Align.CENTER);
            key(c, x + u, y + u * 13.2f, x + wide - u, y + tall - u, using ? "In use" : has ? "Use" : item.price < 0 ? "Rank reward" : "\u25C9 " + item.price,
                    u * 3, using ? 0x6630D158 : has ? 0x770A84FF : coins() >= item.price ? 0xBBC08A14 : 0x44888888,
                    () -> choose(item));
        }
        if (shelf == Shop.RIDE) {
            String[] rides = {"Sedan", "Jeep", "Motorbike"};
            key(c, u * 3, h - u * 15, u * 34, h - u * 5, rides[game.showRide] + " \u203A", u * 3.8f, 0xCC24476B, () -> {
                game.showRide = (game.showRide + 1) % 3;
                game.prefs.edit().putInt("showRide", game.showRide).apply();
            });
        }
    }

    /** A small picture of what is for sale. */
    private void icon(Canvas c, Shop.Item item, float x, float y) {
        paint.setStyle(Paint.Style.FILL);
        int[] v = item.value;
        float s = u;
        if (item.kind == Shop.FACE) {
            paint.setColor(v[0] == 0 ? 0xFFD9A585 : v[0]);
            c.drawRoundRect(x - s * 4, y - s * 4, x + s * 4, y + s * 4, s, s, paint);
            paint.setColor(v[1]);
            c.drawRect(x - s * 2.6f, y - s * 1.4f, x - s * 1.2f, y, paint);
            c.drawRect(x + s * 1.2f, y - s * 1.4f, x + s * 2.6f, y, paint);
            paint.setColor(0xFF7A3B30);
            c.drawRect(x - s * 1.6f, y + s * 1.8f, x + s * 1.6f, y + s * 2.6f, paint);
        } else if (item.kind == Shop.HAIR || item.kind == Shop.HELMET) {
            boolean none = v[0] < 0;
            paint.setColor(none ? 0x55FFFFFF : v[1]);
            c.drawArc(x - s * 4.4f, y - s * 4, x + s * 4.4f, y + s * 5, 180, 180, true, paint);
            if (item.kind == Shop.HELMET && !none) {
                paint.setColor(v[2]);
                c.drawRect(x - s * 4.8f, y + s * .5f, x + s * 4.8f, y + s * 1.7f, paint);
                if (v[0] == 3) {
                    c.drawRect(x - s * 2.6f, y - s * 5, x - s * 1.2f, y - s * 2.6f, paint);
                    c.drawRect(x + s * 1.2f, y - s * 5, x + s * 2.6f, y - s * 2.6f, paint);
                }
            } else if (item.kind == Shop.HAIR && (v[0] == 1 || v[0] == 3)) {
                c.drawRect(x - s * 4.4f, y, x - s * 2.6f, y + s * 4, paint);
                c.drawRect(x + s * 2.6f, y, x + s * 4.4f, y + s * 4, paint);
            }
        } else if (item.kind == Shop.PACK) {
            paint.setColor(v[0] < 0 ? 0x55FFFFFF : v[1]);
            c.drawRoundRect(x - s * 3, y - s * 4, x + s * 3, y + s * 4, s * 2, s * 2, paint);
            paint.setColor(v[0] < 0 ? 0x55FFFFFF : v[2]);
            c.drawRect(x - s * 2, y, x + s * 2, y + s * 2.6f, paint);
        } else if (item.kind == Shop.CHUTE) {
            int[] rainbow = {0xFFE5322B, 0xFFFFD34E, 0xFF30D158, 0xFF32D7FF, 0xFFBF5AF2};
            for (int i = 0; i < 5; i++) {
                paint.setColor(v[2] == 1 ? rainbow[i] : i % 2 == 0 ? v[0] : v[1]);
                c.drawArc(x - s * 6, y - s * 4, x + s * 6, y + s * 6, 180 + i * 36, 36, true, paint);
            }
        } else if (item.kind == Shop.RIDE) {
            paint.setColor(v[0] == 0 ? 0xFF9AA0AA : v[0]);
            c.drawRoundRect(x - s * 6, y - s, x + s * 6, y + s * 2.4f, s, s, paint);
            c.drawRoundRect(x - s * 3, y - s * 3.4f, x + s * 2.6f, y, s, s, paint);
            paint.setColor(0xFF15161A);
            c.drawCircle(x - s * 3.6f, y + s * 2.6f, s * 1.5f, paint);
            c.drawCircle(x + s * 3.6f, y + s * 2.6f, s * 1.5f, paint);
        } else if (item.kind == Shop.EMOTE) {
            paint.setColor(0xFFBF5AF2);
            c.drawCircle(x, y, s * 4.2f, paint);
            text(c, "\u25B6", x, y + s * 1.4f, s * 4, Paint.Align.CENTER);
        } else {
            paint.setColor(v[0]);
            c.drawCircle(x, y, s * 4, paint);
        }
    }

    private void settings(Canvas c, float left, float top, float right, boolean inMatch) {
        float tall = u * 7.1f, gap = u * 1.2f, y = top, half = (left + right) / 2;
        key(c, left, y, right, y + tall, "Move and resize controls \u203A", u * 3.4f, 0x990A84FF, () -> {
            layoutFromMatch = inMatch;
            menuOpen = false;
            panel = LAYOUT;
            chosen = null;
            set = 0;
            release();
        });
        y += tall + gap;
        text(c, "Look speed  " + Math.round(game.sensitivity * 100) + "%", left + u * 2, y + u * 5.6f, u * 3.4f, Paint.Align.LEFT);
        key(c, right - u * 24, y, right - u * 13, y + tall, "\u2212", u * 5, 0x55FFFFFF, () -> speed(-.1f));
        key(c, right - u * 11, y, right, y + tall, "+", u * 5, 0x55FFFFFF, () -> speed(.1f));
        y += tall + gap;
        key(c, left, y, half - u * .6f, y + tall, "Peek: " + (game.holdPeek ? "Hold" : "Tap"), u * 3.4f, 0x66BF5AF2, () -> {
            game.holdPeek = !game.holdPeek;
            game.lean = 0;
            game.prefs.edit().putBoolean("holdPeek", game.holdPeek).apply();
        });
        key(c, half + u * .6f, y, right, y + tall, "Scope: " + (game.holdScope ? "Hold" : "Tap"), u * 3.4f, 0x66BF5AF2, () -> {
            game.holdScope = !game.holdScope;
            game.scoped = false;
            game.prefs.edit().putBoolean("holdScope", game.holdScope).apply();
        });
        y += tall + gap;
        String[] looks = {"Smoothest", "Balanced", "See furthest"};
        key(c, left, y, right, y + tall, "Graphics: " + looks[game.quality()] + " \u203A", u * 3.4f, 0x44FFFFFF,
                () -> game.setQuality((game.quality() + 1) % 3));
        y += tall + gap;
        key(c, left, y, right, y + tall, "Pick up automatically: " + (game.autoPick ? "On" : "Off"), u * 3.4f, 0x44FFFFFF, () -> {
            game.autoPick = !game.autoPick;
            game.prefs.edit().putBoolean("auto", game.autoPick).apply();
        });
        y += tall + gap;
        key(c, left, y, right, y + tall, "\u266B Sound and music: " + (game.sound ? "On" : "Off"), u * 3.4f, 0x44FFFFFF, () -> {
            game.sound = !game.sound;
            game.prefs.edit().putBoolean("sound", game.sound).apply();
            game.tune();
        });
        if (!inMatch) {
            y += tall + gap;
            key(c, left, y, right, y + tall, "Change your name \u203A", u * 3.4f, 0x44FFFFFF, this::rename);
        }
    }

    private void speed(float by) {
        game.sensitivity = Math.max(.4f, Math.min(2.5f, game.sensitivity + by));
        game.prefs.edit().putFloat("sens", game.sensitivity).apply();
    }

    private void rename() {
        post(() -> {
            EditText field = new EditText(getContext());
            field.setSingleLine(true);
            field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(14)});
            field.setText(game.myName());
            new AlertDialog.Builder(getContext()).setTitle("Your player name").setView(field)
                    .setPositiveButton("Save", (d, b) -> {
                        String name = field.getText().toString().trim();
                        if (name.isEmpty()) return;
                        synchronized (game.lock) {
                            game.prefs.edit().putString("name", name).apply();
                            game.hello();
                            game.room();
                        }
                    }).setNegativeButton("Cancel", null).show();
        });
    }

    private void closeLayout() {
        game.controls.save();
        panel = NONE;
        if (layoutFromMatch && game.screen == Strike3DActivity.MATCH) menuOpen = false;
    }

    /** The control editor: drag any button; the chosen one can be made bigger or smaller. */
    private void layout(Canvas c) {
        paint.setColor(game.screen == Strike3DActivity.MATCH ? 0x99000000 : 0xE60E1426);
        c.drawRect(0, 0, w, h, paint);
        for (Controls.Button b : game.controls.sets[set]) round(c, b, b == chosen, b.label);
        text(c, chosen == null ? "Tap a button, then drag it or change its size" : chosen.label + ": drag, pinch, or use the slider",
                w / 2, h * .2f, u * 3.6f, Paint.Align.CENTER);
        for (int i = 0; i < 3; i++) {
            final int which = i;
            float left = w / 2 - u * 45 + i * u * 30;
            key(c, left, u * 3, left + u * 28, u * 11, Controls.SETS[i], u * 3.4f, set == i ? 0xCC0A84FF : 0x55FFFFFF,
                    () -> { set = which; chosen = null; });
        }
        float y = h * .25f;
        key(c, w / 2 - u * 34, y, w / 2 - u * 22, y + u * 10, "\u2212", u * 6, 0x66FFFFFF, () -> resize(.9f));
        key(c, w / 2 - u * 20, y, w / 2 - u * 8, y + u * 10, "+", u * 6, 0x66FFFFFF, () -> resize(1.11f));
        key(c, w / 2 - u * 4, y, w / 2 + u * 16, y + u * 10, "Reset", u * 3.6f, 0x88FF453A, () -> {
            game.controls.reset(set);
            chosen = null;
        });
        key(c, w / 2 + u * 20, y, w / 2 + u * 38, y + u * 10, "Done", u * 4, 0xDD0A84FF, this::closeLayout);
        if (chosen == null) {
            track.setEmpty();
            return;
        }
        track.set(w / 2 - u * 34, h * .38f, w / 2 + u * 34, h * .38f + u * 12);
        glass(c, track.left, track.top, track.right, track.bottom, u * 6, 0xAA101828);
        float from = track.left + u * 6, to = track.right - u * 6, mid = track.centerY();
        line(c, from, mid, to, mid, u * 1.2f, 0x66FFFFFF);
        float knob = from + (to - from) * (chosen.r - SMALLEST) / (LARGEST - SMALLEST);
        line(c, from, mid, knob, mid, u * 1.2f, 0xFF32A0FF);
        paint.setColor(0xFFFFFFFF);
        c.drawCircle(knob, mid, u * 4, paint);
    }

    private void resize(float by) {
        if (chosen == null) return;
        chosen.r = Math.max(SMALLEST, Math.min(LARGEST, chosen.r * by));
        game.controls.save();
    }

    private void matching(Canvas c) {
        float left = w / 2 - u * 34, right = w / 2 + u * 34;
        glass(c, left, h * .12f, right, h * .12f + u * 24, u * 4, 0xE0101828);
        text(c, "Finding a match" + "...".substring(0, 1 + (int) (game.clock * 3) % 3), w / 2, h * .12f + u * 9, u * 4.6f, Paint.Align.CENTER);
        text(c, game.found + " / " + game.wanted + " players", w / 2, h * .12f + u * 17, u * 4, Paint.Align.CENTER, 0xFFFFD34E);
        paint.setColor(0xFFFFC21A);
        c.drawRect(left + u * 4, h * .12f + u * 20, left + u * 4 + (right - left - u * 8) * game.found / Math.max(1, game.wanted), h * .12f + u * 21, paint);
        key(c, u * 3, h - u * 25, u * 47, h - u * 9, "CANCEL", u * 9, 0xEEB7BFCC, game::cancelMatch);
    }

    private void found(Canvas c) {
        paint.setColor(0x99000000);
        c.drawRect(0, 0, w, h, paint);
        tap(0, 0, w, h, () -> {});
        float left = w / 2 - u * 45, right = w / 2 + u * 45;
        glass(c, left, h * .18f, right, h * .82f, u * 5, 0xF0182036);
        text(c, "MATCH FOUND", w / 2, h * .18f + u * 13, u * 7, Paint.Align.CENTER, 0xFFFFD34E);
        text(c, World.MAPS[game.matchMap()], w / 2, h * .18f + u * 22, u * 4, Paint.Align.CENTER);
        int seconds = Math.max(0, (int) Math.ceil(10 - game.waited));
        if (game.joined()) seconds = 0;
        if (game.accepted) {
            text(c, "Ready. Waiting for the others...", w / 2, h * .18f + u * 37, u * 4, Paint.Align.CENTER, 0xFF30D158);
        } else {
            key(c, w / 2 - u * 28, h * .18f + u * 29, w / 2 + u * 28, h * .18f + u * 44,
                    "ACCEPT" + (seconds > 0 ? "  " + seconds : ""), u * 6, 0xEE1E9E55, game::accept);
        }
        if (!game.joined()) {
            key(c, w / 2 - u * 14, h * .82f - u * 11, w / 2 + u * 14, h * .82f - u * 3, "Cancel", u * 3.4f, 0x55FFFFFF, game::cancelMatch);
        }
    }

    // ---- Friends over Bluetooth ----

    /** True once Bluetooth may be used and is on; otherwise asks for what is missing. */
    private boolean bluetooth() {
        if (Build.VERSION.SDK_INT >= 31 && getContext().checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                != PackageManager.PERMISSION_GRANTED) {
            game.requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT}, 5);
            game.notice = "Allow Nearby devices, then tap again";
            return false;
        }
        BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
        if (adapter == null) {
            game.notice = "This phone has no Bluetooth";
            return false;
        }
        if (!adapter.isEnabled()) {
            game.startActivity(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE));
            game.notice = "Turn Bluetooth on, then tap again";
            return false;
        }
        return true;
    }

    private void findPaired() {
        paired.clear();
        try {
            paired.addAll(BluetoothAdapter.getDefaultAdapter().getBondedDevices());
        } catch (Exception ignored) {}
    }

    private String nameOf(BluetoothDevice d) {
        try {
            String name = d.getName();
            if (name != null) return name.length() > 20 ? name.substring(0, 20) : name;
        } catch (SecurityException ignored) {}
        return "Phone";
    }

    private boolean online;

    private void onlinePanel(Canvas c, float left, float right) {
        String server = server();
        key(c, left + u * 3, u * 28, right - u * 3, u * 40,
                server.equals(SERVER) ? "Server: ready (tap to change)" : "Server: " + (server.length() > 34 ? server.substring(0, 34) : server),
                u * 3.4f, 0x44FFFFFF, () -> ask("Server address", server(), 120,
                        typed -> game.prefs.edit().putString("server", typed).apply()));
        key(c, left + u * 3, u * 43, right - u * 3, u * 57, "CREATE ONLINE ROOM", u * 4.4f, 0xCC0A84FF, () -> {
            game.notice = "Share your room code with friends.";
            game.link = Link.hostOnline(server(), game);
        });
        key(c, left + u * 3, u * 60, right - u * 3, u * 74, "JOIN WITH CODE", u * 4.4f, 0xCC248A45, () -> {
            ask("Room code", "", 5, typed -> {
                String code = typed.toUpperCase(java.util.Locale.US).replaceAll("[^A-Z0-9]", "");
                synchronized (game.lock) {
                    if (code.length() != 5) game.notice = "A room code has 5 letters or numbers";
                    else if (game.link == null) {
                        game.notice = "Joining room " + code + "...";
                        game.link = Link.joinOnline(server(), code, game);
                    }
                }
            });
        });
        key(c, left + u * 3, h - u * 13, right - u * 3, h - u * 5, "\u2039 Bluetooth", u * 3.4f, 0x33FFFFFF, () -> {
            online = false;
            game.notice = "";
        });
    }

    private static final String SERVER = "liquid-glass-6r3n.onrender.com";

    /** The address typed in by the player, or the game's own server when there is none. */
    private String server() {
        String typed = game.prefs.getString("server", "");
        return typed.isEmpty() ? SERVER : typed;
    }

    private interface Typed {
        void done(String text);
    }

    private void ask(String title, String now, int longest, Typed then) {
        post(() -> {
            EditText field = new EditText(getContext());
            field.setSingleLine(true);
            field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(longest)});
            field.setText(now);
            new android.app.AlertDialog.Builder(getContext()).setTitle(title).setView(field)
                    .setPositiveButton("OK", (d, which) -> then.done(field.getText().toString().trim()))
                    .setNegativeButton("Cancel", null).show();
        });
    }

    /** Microphone and speaker keys, side by side from the given corner. */
    private void voiceKeys(Canvas c, float x, float y, float size) {
        if (game.link == null) return;
        key(c, x, y, x + size, y + size, "MIC", size * .3f, game.voice.talking() ? 0xDD248A45 : 0x99555B66, game::toggleMic);
        key(c, x + size * 1.15f, y, x + size * 2.15f, y + size, "SPK", size * .3f,
                game.voice.hearing() ? 0xDDC79100 : game.voice.muted ? 0x99555B66 : 0xDD24476B,
                () -> game.voice.muted = !game.voice.muted);
    }

    private void friendsPanel(Canvas c) {
        float left = w - u * 90, right = w - u * 3;
        glass(c, left, u * 3, right, h - u * 3, u * 5, 0xD0182444);
        tap(left, u * 3, right, h - u * 3, () -> {});
        text(c, "Play with friends (up to 4)", left + u * 4, u * 12, u * 5, Paint.Align.LEFT);
        close(c, right);
        text(c, game.notice.isEmpty() ? online ? "One person creates a room and shares the code." : "Pair the phones first, then one person hosts." : game.notice,
                left + u * 4, u * 23, u * 3.2f, Paint.Align.LEFT);
        if (game.link != null) {
            String words = game.hosting() ? game.link.count() + " of 3 friends joined. Close this and press START."
                    : game.joined() ? "You are in. The host presses START."
                    : game.link.online ? "Connecting. A sleeping server takes a minute." : "Connecting. Keep the phones close.";
            if (game.hosting() && game.link.online) {
                text(c, !game.link.code.isEmpty() ? "Room code:  " + game.link.code
                                : game.link.problem != null ? "New friends cannot join now." : "Opening your room. This can take a minute.",
                        left + u * 4, u * 64, game.link.code.isEmpty() ? u * 3.4f : u * 7, Paint.Align.LEFT, 0xFFFFD34E);
            }
            text(c, words, left + u * 4, u * 33, u * 3.4f, Paint.Align.LEFT);
            key(c, left + u * 3, u * 42, right - u * 3, u * 56, game.hosting() ? "Stop hosting" : "Leave", u * 4.4f, 0x66FF453A, () -> {
                game.disconnect();
                game.notice = "";
            });
            text(c, "Voice chat (green means your mic is on)", left + u * 4, u * 74, u * 3, Paint.Align.LEFT);
            voiceKeys(c, left + u * 3, u * 78, u * 12);
            return;
        }
        float middle = (left + right) / 2;
        if (online) {
            onlinePanel(c, left, right);
            return;
        }
        key(c, middle + u, h - u * 13, right - u * 3, h - u * 5, "Play online \u203A", u * 3.4f, 0xCC248A45, () -> {
            online = true;
            game.notice = "";
        });
        key(c, left + u * 3, u * 28, right - u * 3, u * 41, "HOST A MATCH", u * 4.6f, 0xCC0A84FF, () -> {
            if (!bluetooth()) return;
            game.notice = "Waiting for friends to join...";
            game.link = Link.host(game);
        });
        key(c, left + u * 3, u * 44, right - u * 3, u * 54, paired.size() > 3 ? "More paired phones" : "Show paired phones",
                u * 3.6f, 0x44FFFFFF, () -> {
            if (!bluetooth()) return;
            findPaired();
            page = paired.size() > 3 ? (page + 1) % ((paired.size() + 2) / 3) : 0;
            game.notice = paired.isEmpty() ? "No paired phones yet" : "";
        });
        for (int i = 0; i < 3 && page * 3 + i < paired.size(); i++) {
            float top = u * 56 + i * u * 10;
            BluetoothDevice device = paired.get(page * 3 + i);
            key(c, left + u * 3, top, right - u * 3, top + u * 9, "Join " + nameOf(device), u * 3.6f, 0x55BF5AF2, () -> {
                if (!bluetooth()) return;
                game.notice = "Connecting to " + nameOf(device) + "...";
                game.link = Link.join(device, game);
            });
        }
        key(c, left + u * 3, h - u * 13, middle - u, h - u * 5, "Pair a new phone", u * 3.4f, 0x33FFFFFF,
                () -> game.startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS)));
    }
}
