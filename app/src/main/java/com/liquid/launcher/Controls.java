package com.liquid.launcher;

import android.content.SharedPreferences;

/** Where each button sits. x and y are fractions of the screen; r is a fraction of its height. */
class Controls {
    static final int FOOT = 0, CAR = 1, HELI = 2;
    static final String[] SETS = {"On foot", "Car", "Helicopter"};

    static class Button {
        final String id, label;
        final float baseX, baseY, baseR;
        float x, y, r;

        Button(String id, String label, float x, float y, float r) {
            this.id = id;
            this.label = label;
            this.x = baseX = x;
            this.y = baseY = y;
            this.r = baseR = r;
        }
    }

    final Button[][] sets = {
            {
                    new Button("move", "MOVE", .14f, .70f, .15f),
                    new Button("fire", "FIRE", .875f, .66f, .115f),
                    new Button("fire2", "FIRE", .185f, .27f, .085f),
                    new Button("scope", "SCOPE", .955f, .45f, .065f),
                    new Button("jump", "JUMP", .955f, .66f, .065f),
                    new Button("crouch", "CROUCH", .815f, .88f, .065f),
                    new Button("prone", "PRONE", .915f, .89f, .065f),
                    new Button("slide", "SLIDE", .755f, .74f, .060f),
                    new Button("peekl", "PEEK L", .705f, .47f, .062f),
                    new Button("peekr", "PEEK R", .775f, .36f, .062f),
                    new Button("reload", "RELOAD", .715f, .90f, .052f),
                    new Button("sprint", "RUN", .085f, .36f, .050f),
                    new Button("heal", "HEAL", .305f, .89f, .060f),
                    new Button("bag", "BAG", .235f, .89f, .060f),
                    new Button("emote", "EMOTE", .665f, .19f, .045f),
                    new Button("drive", "DRIVE", .62f, .60f, .072f),
                    new Button("nade", "GRENADE", .622f, .725f, .052f),
                    new Button("molo", "MOLOTOV", .690f, .725f, .052f),
                    new Button("smoke", "SMOKE", .556f, .725f, .052f),
                    new Button("swap", "SWAP", .865f, .47f, .046f),
                    new Button("repair", "REPAIR", .535f, .60f, .060f),
                    new Button("build", "BUILD", .735f, .19f, .045f),
                    new Button("ping", "PING", .595f, .19f, .045f),
                    new Button("revive", "REVIVE", .555f, .47f, .062f),
                    new Button("share", "SHARE", .555f, .34f, .055f),
            },
            {
                    new Button("left", "\u25C0", .095f, .74f, .115f),
                    new Button("right", "\u25B6", .235f, .74f, .115f),
                    new Button("gas", "GAS", .90f, .70f, .125f),
                    new Button("brake", "BRAKE", .755f, .82f, .095f),
                    new Button("exit", "GET OUT", .91f, .40f, .070f),
                    new Button("fire", "FIRE", .775f, .53f, .085f),
                    new Button("swap", "SWAP", .655f, .60f, .055f),
            },
            {
                    new Button("move", "MOVE", .15f, .70f, .16f),
                    new Button("up", "UP", .895f, .52f, .095f),
                    new Button("down", "DOWN", .895f, .78f, .095f),
                    new Button("exit", "GET OUT", .76f, .82f, .070f),
                    new Button("fire", "FIRE", .755f, .55f, .085f),
                    new Button("swap", "SWAP", .63f, .60f, .055f),
            },
    };

    private final SharedPreferences prefs;

    Controls(SharedPreferences prefs) {
        this.prefs = prefs;
        for (int s = 0; s < sets.length; s++) {
            for (Button b : sets[s]) {
                String[] saved = prefs.getString("key" + s + b.id, "").split(",");
                if (saved.length != 3) continue;
                try {
                    // The old place for Emote sat over the map.
                    if (b.id.equals("emote") && Float.parseFloat(saved[0]) == .965f && Float.parseFloat(saved[1]) == .29f) continue;
                    b.x = Float.parseFloat(saved[0]);
                    b.y = Float.parseFloat(saved[1]);
                    b.r = Float.parseFloat(saved[2]);
                } catch (NumberFormatException ignored) {}
            }
        }
    }

    Button get(int set, String id) {
        for (Button b : sets[set]) if (b.id.equals(id)) return b;
        return sets[set][0];
    }

    void save() {
        SharedPreferences.Editor edit = prefs.edit();
        for (int s = 0; s < sets.length; s++) {
            for (Button b : sets[s]) edit.putString("key" + s + b.id, b.x + "," + b.y + "," + b.r);
        }
        edit.apply();
    }

    void reset(int set) {
        for (Button b : sets[set]) {
            b.x = b.baseX;
            b.y = b.baseY;
            b.r = b.baseR;
        }
        save();
    }
}
