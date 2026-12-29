package com.liquid.launcher;

/** The three characters and their weapons, put together from simple shapes. Forward is +z. */
class Figure {
    static final String[] NAMES = {"Sand Guardian", "Silver Striker", "Night Agent"};
    private static final int SKIN = 0xFFD9A585, DARK = 0xFF17181D;
    /** What the next figure has on: face, hair, helmet and bag values from the shop, or null. */
    static final int[][] wear = new int[4][];

    static void draw(Scene s, int look, int[] outfit, int metal, int gun, float swing, boolean hurt,
                     int emote, float time) {
        draw(s, look, outfit, metal, gun, swing, hurt, emote, time, 0, 0);
    }

    /** stance: 0 standing, 1 crouching, 2 lying down. lean: -1, 0 or 1. */
    static void draw(Scene s, int look, int[] outfit, int metal, int gun, float swing, boolean hurt,
                     int emote, float time, int stance, int lean) {
        draw(s, look, outfit, metal, gun, swing, hurt, emote, time, stance, lean, 0, 0);
    }

    static final int GLACIER = 0xFF9BE4FF, FIRE = 0xFFFF5A0A;

    /** back1 and back2 are long guns carried slung across the back, or 0. */
    static void draw(Scene s, int look, int[] outfit, int metal, int gun, float swing, boolean hurt,
                     int emote, float time, int stance, int lean, int back1, int back2) {
        int skin = look == 0 ? 0xFFA9754F : look == 1 ? 0xFFF0C4AE : SKIN;
        int top = outfit[0], legs = outfit[1], trim = outfit[2], hair = outfit[3];
        int[] face = wear[0], style = wear[1], helmet = wear[2], pack = wear[3];
        if (face != null && face[0] != 0) skin = face[0];
        boolean ownHair = style == null || style[0] < 0;
        boolean capped = helmet != null && helmet[0] >= 0;
        if (emote == 9) lean = 0;
        if (hurt) skin = top = legs = 0xFFFF6A6A;
        if (stance == 2) {
            // Flat on the front, head forward.
            s.move(0, 12, -52);
            s.tip(0, 86, 0);
        }

        // Dances move the whole body, not only the arms.
        if (emote == 10) s.move((float) Math.sin(time * 6) * 9, (float) Math.abs(Math.sin(time * 6)) * 6, 0);
        if (emote == 11) s.tip(46, 0, (float) Math.sin(time * 8) * -11);

        // Square legs and boots swing from the hip.
        for (int side = -1; side <= 1; side += 2) {
            float lean2 = swing * side;
            float reach = (float) Math.sin(Math.toRadians(lean2)) * 20;
            if (stance == 1) {
                s.put(Scene.BOX, side * 8.5f, 22, 8 - reach * .5f, 13, 24, 13, -65 + lean2 * .5f, legs);
                s.put(Scene.BOX, side * 8.5f, 11, 8 - reach, 12, 24, 12, 40, legs);
                s.put(Scene.BOX, side * 8.5f, 4, 4 - 2 * reach, 13, 8, 18, 0, look == 0 ? trim : DARK);
            } else {
                s.put(Scene.BOX, side * 8.5f, 24, -reach, 13, 38, 13, lean2, legs);
                s.put(Scene.BOX, side * 8.5f, 4, -2 * reach + 3, 13.5f, 8, 19, 0, look == 0 ? trim : DARK);
            }
        }
        if (stance == 1) s.move(0, -20, 0);
        if (lean != 0) s.tip(45, 0, lean * 20);

        if (emote == 9) s.tip(46, 30 + 18 * (float) Math.sin(time * 3), 0);
        s.put(Scene.BOX, 0, 46, 0, 30, 9, 17, 0, legs);                 // hips
        s.put(Scene.BOX, 0, 65, 0, 31, 31, 18, 0, top);                 // body
        s.put(Scene.BOX, 0, 94, 0, 26, 25, 24, 0, skin);                // square head
        // A flat painted face.
        for (int side = -1; side <= 1; side += 2) {
            boolean own = face == null || face[0] == 0;
            if (!own) s.put(Scene.BOX, side * 6, 97, 12.2f, 7, 5, 1, 0, 0xFFF5F2EC);
            s.put(Scene.BOX, side * 6, 97, 12.3f, own ? 5 : 3.6f, own ? 5 : 4.4f, own ? 1 : 1.4f, 0, !own ? face[1] : look == 0 ? 0xFFFFFFFF : DARK);
            if (!own && face[2] == 2) s.put(Scene.BOX, side * 6, 101.5f, 12.3f, 8, 1.6f, 1, 0, side * 6, DARK);
        }
        int lips = face != null && face[0] != 0 ? 0xFF8A3D36 : look == 0 ? trim : 0xFF7A3B30;
        s.put(Scene.BOX, 0, 87.5f, 12.3f, face != null && face[2] == 1 ? 12 : 9, face != null && face[2] == 2 ? 3.4f : 2.2f, 1, 0, lips);

        if (look == 0) {
            // Bands of wrapping, a head cloth and hanging strips.
            for (int i = 0; i < 3; i++) s.put(Scene.BOX, 0, 55 + i * 10, 0, 32, 2.5f, 19, 0, trim);
            if (ownHair && !capped) {
                s.put(Scene.BOX, 0, 105, -1, 28, 7, 26, 0, hair);
                s.put(Scene.BOX, 0, 102, 0, 28.6f, 3, 26.6f, 0, 0xFFD4A017);
                s.put(Scene.BOX, 0, 90, -13, 28, 28, 3, 0, hair);
            }
            s.put(Scene.BOX, -8, 68, -15, 6, 22, 2, 14, top);
            s.put(Scene.BOX, 8, 71, -15, 6, 18, 2, 10, hair);
            s.put(Scene.BOX, 0, 70, -10, 8, 8, 3, 0, 0xFFD4A017);
        } else if (look == 1 && ownHair) {
            // Block hair with a fringe and two side tails.
            s.put(Scene.BOX, 0, 107, -1, 29, 6, 27, 0, hair);
            s.put(Scene.BOX, 0, 103.5f, 11.5f, 28, 5, 4, 0, hair);
            s.put(Scene.BOX, 0, 93, -12.5f, 28, 26, 4, 0, hair);
            for (int side = -1; side <= 1; side += 2) {
                s.put(Scene.BOX, side * 16.5f, 101, -3, 8, 8, 8, 0, trim);
                s.put(Scene.BOX, side * 17, 86, -4, 7, 24, 9, 0, hair);
            }
            s.put(Scene.BOX, 0, 80, 0, 22, 3, 19, 0, trim);
        } else if (look == 2) {
            // A long coat, a scarf and a high ponytail.
            s.put(Scene.BOX, 0, 37, -10, 31, 30, 4, 7, top);
            s.put(Scene.BOX, 0, 81, 0, 24, 6, 21, 0, trim);
            s.put(Scene.BOX, 7, 70, -12, 7, 24, 3, 14, trim);
            s.put(Scene.BOX, 0, 51, 0, 32, 4, 19, 0, trim);
            if (ownHair && !capped) {
                s.put(Scene.BOX, 0, 106, -1, 28, 7, 27, 0, hair);
                s.put(Scene.BOX, 0, 96, -12.5f, 27, 18, 4, 0, hair);
                s.put(Scene.BOX, 0, 91, -19, 9, 28, 8, 18, hair);
            }
        }
        if (!ownHair) haircut(s, style[0], style[1], capped);
        if (capped) helmet(s, helmet[0], helmet[1], helmet[2]);
        float deep = 0;
        if (pack != null && pack[0] >= 0) {
            bag(s, pack[0], pack[1], pack[2], time);
            deep = 11;
        }

        if (deep > 0) s.move(0, 0, -deep);
        if (back1 != 0) slung(s, back1, -1, metal);
        if (back2 != 0) slung(s, back2, 1, metal);
        if (deep > 0) s.move(0, 0, deep);

        int sleeve = look == 0 ? trim : top;
        if (emote < 0 && gun == Arena.FISTS && stance != 2) {
            // Empty hands hang by the sides and swing against the legs when moving.
            for (int side = -1; side <= 1; side += 2) {
                double a = Math.toRadians(-swing * side * 1.5);
                float cos = (float) Math.cos(a), sin = (float) Math.sin(a);
                s.put(Scene.BOX, side * 19.5f, 77 - cos * 13, -sin * 13, 8, 27, 9, (float) Math.toDegrees(a), sleeve);
                s.put(Scene.BOX, side * 19.5f, 77 - cos * 30, -sin * 30, 8.5f, 9, 9, (float) Math.toDegrees(a), skin);
            }
            return;
        }
        if (emote < 0) {
            // Hands and gun pump up and down and rock from side to side with each stride.
            s.keep();
            if (swing != 0 && stance != 2) {
                s.move(swing * .07f, Math.abs(swing) * .1f - 2, swing * .09f);
                s.tip(76, swing * .28f, swing * .2f);
            }
            // Arms reach forward to hold the weapon.
            for (int side = -1; side <= 1; side += 2) {
                s.put(Scene.BOX, side * 19, 69, 5, 8, 22, 9, -40, sleeve);
                s.put(Scene.BOX, side * 13, 63, 17, 7.5f, 20, 8, -82, sleeve);
                s.put(Scene.BOX, side * 8, 62, 27, 8, 8, 8, 0, skin);
            }
            if (gun != Arena.FISTS) {
                if (stance == 2) s.tip(64, -82, 0);
                weapon(s, gun, 4, 64, 29, metal);
            }
            s.restore();
            return;
        }
        for (int side = -1; side <= 1; side += 2) {
            // How far each arm is lifted: 0 hangs down, 180 points straight up.
            float lift = 8;
            if (emote == 0 && side == 1) lift = 150 + (float) Math.sin(time * 9) * 22;
            else if (emote == 1 && side == 1) lift = 125;
            else if (emote == 2) lift = 165;
            else if (emote == 3) lift = 90 + (float) Math.sin(time * 8) * 70 * side;
            else if (emote == 4) lift = 100 + (float) Math.sin(time * 14) * 8;
            else if (emote == 5) lift = ((int) (time * 3) % 2 == 0) == (side == 1) ? 90 : 20;
            else if (emote == 6) lift = 95;
            else if (emote == 7) lift = 100 + (float) Math.sin(time * 4) * 12;
            else if (emote == 8) lift = 150 + (float) Math.sin(time * 10 + side) * 25;
            else if (emote == 10) lift = 65 + (float) Math.sin(time * 6) * 55 * side;
            else if (emote == 11) lift = (float) Math.sin(time * 8) * 55 * side;
            else if (emote == 12) lift = side == 1 ? 172 + (float) Math.sin(time * 12) * 6 : 115;
            double turn = Math.toRadians(lift);
            float sx = side * 19, sy = 76;
            float out = side * (float) Math.sin(turn), down = -(float) Math.cos(turn);
            // A clap brings both hands together in front; a flex bends the forearms up.
            if (emote == 4) {
                float gap = 3 + 6 * (float) Math.abs(Math.sin(time * 10));
                s.put(Scene.BOX, side * 18, 72, 9, 8, 24, 9, -50, sleeve);
                s.put(Scene.BOX, side * (gap + 4), 68, 22, 10, 8, 8, side * 40, sleeve);
                s.put(Scene.BOX, side * gap, 68, 25, 6, 10, 9, 0, skin);
                continue;
            }
            if (emote == 7) {
                s.put(Scene.BOX, side * 30, 78, 0, 26, 10, 10, 0, sleeve);
                s.put(Scene.BOX, side * 41, 91, 0, 9, 24, 9, 0, side * (8 + 6 * (float) Math.sin(time * 4)), sleeve);
                s.put(Scene.BOX, side * 39, 106, 0, 10, 10, 10, 0, skin);
                continue;
            }
            s.put(Scene.BOX, sx + out * 13, sy + down * 13, 0, 8, 28, 9, 0, side * lift, sleeve);
            float hx = sx + out * 31, hy = sy + down * 31;
            // A salute brings the hand back to the brow.
            if (emote == 1 && side == 1) {
                s.put(Scene.BOX, 23, 93, 8, 7, 22, 8, 0, 55, sleeve);
                s.put(Scene.BOX, 13, 102, 13, 9, 5, 8, 0, skin);
            } else s.put(Scene.BOX, hx, hy, 0, 9, 9, 9, 0, side * lift, skin);
        }
    }

    private static void haircut(Scene s, int shape, int hair, boolean capped) {
        if (shape == 0) {
            if (!capped) s.put(Scene.BOX, 0, 107, -1, 27, 4, 25, 0, hair);
            s.put(Scene.BOX, 0, 99, -12.3f, 27, 12, 2.5f, 0, hair);
        } else if (shape == 1) {
            for (int side = -1; side <= 1; side += 2) {
                for (int k = 0; k < 4; k++) s.put(Scene.BALL, side * 15.5f, 104 - k * 8, -3 - (k % 2) * 4, 12, 12, 14, 0, hair);
            }
            for (int k = -1; k <= 1; k++) {
                s.put(Scene.BALL, k * 10, 90, -15, 14, 16, 12, 0, hair);
                if (!capped) s.put(Scene.BALL, k * 10, 110, -2, 16, 14, 24, 0, hair);
            }
        } else if (shape == 2) {
            if (!capped) for (int k = 0; k < 6; k++) s.put(Scene.BOX, 0, 111 + (k % 2) * 3, 9 - k * 4.4f, 6, 12, 4.4f, 0, hair);
        } else if (shape == 3) {
            if (!capped) s.put(Scene.BOX, 0, 107, -1, 28, 5, 26, 0, hair);
            for (int k = -3; k <= 3; k++) s.put(Scene.BOX, k * 4.2f, 83 - (k & 1) * 4, -13, 3, 36, 3, 4, hair);
            for (int side = -1; side <= 1; side += 2) s.put(Scene.BOX, side * 14.5f, 88, -5, 3.5f, 34, 4, 0, hair);
        } else {
            if (!capped) {
                s.put(Scene.BOX, 0, 107, -1, 28, 5, 26, 0, hair);
                s.put(Scene.BALL, 0, 115, -7, 17, 15, 17, 0, hair);
            }
            s.put(Scene.BOX, 0, 96, -12.4f, 27, 18, 3, 0, hair);
        }
    }

    private static void helmet(Scene s, int shape, int shell, int trim) {
        s.put(Scene.BALL, 0, 108, -1, 33, 18, 32, 0, shell);
        s.put(Scene.BOX, 0, 104.5f, -1, 31, 4, 30, 0, trim);
        for (int side = -1; side <= 1; side += 2) s.put(Scene.BOX, side * 15, 96, -2, 2.5f, 14, 18, 0, shell);
        if (shape == 5) {
            for (int side = -1; side <= 1; side += 2) s.put(Scene.BOX, side * 10, 120, 9, 3, 20, 3, 0, -side * 35, trim);
            s.put(Scene.BALL, 0, 110, 15, 7, 7, 3, 0, trim);
            s.put(Scene.BOX, 0, 92, -15, 32, 14, 3, 14, shell);
        } else if (shape == 6) {
            s.put(Scene.BOX, 0, 97, 14.5f, 27, 13, 1.5f, 0, trim);
            s.put(Scene.BOX, 0, 85, 0, 32, 5, 30, 0, shell);
            s.put(Scene.BOX, 10, 122, -4, 1.5f, 12, 1.5f, 0, shell);
            s.put(Scene.BALL, 10, 129, -4, 5, 5, 5, 0, 0xFFE5322B);
        } else if (shape == 7) {
            for (int i = -4; i <= 4; i++) {
                s.put(Scene.BALL, i * 3.8f, 116 + Math.abs(i) * -1.2f, 9 - Math.abs(i) * 2.4f, 5, 9, 3, 0, -i * 9, i % 2 == 0 ? shell : trim);
            }
        }
        if (shape == 1) {
            s.put(Scene.BOX, 0, 119, -1, 3, 4, 24, 0, trim);
            s.put(Scene.BALL, 0, 123, -1, 6, 8, 6, 0, trim);
        } else if (shape == 2) {
            s.put(Scene.BOX, 0, 98, 15, 30, 10, 1.5f, 0, trim);
        } else if (shape == 3) {
            for (int side = -1; side <= 1; side += 2) {
                s.put(Scene.BALL, side * 8, 128, -3, 8, 26, 6, 0, -side * 9, shell);
                s.put(Scene.BALL, side * 8, 128, -.5f, 4, 19, 3, 0, -side * 9, trim);
            }
        } else if (shape == 4) {
            s.put(Scene.BOX, 0, 89, 13.4f, 22, 10, 3, 0, shell);
            s.put(Scene.BOX, 0, 89, 15.2f, 10, 5, 1, 0, trim);
            s.put(Scene.BOX, 0, 99, 13.6f, 27, 6, 2, 0, trim);
        }
    }

    private static void bag(Scene s, int shape, int cloth, int trim, float time) {
        if (shape == 2) {
            for (int side = -1; side <= 1; side += 2) {
                s.put(Scene.TUBE, side * 7, 66, -16, 12, 32, 12, 0, cloth);
                s.put(Scene.BALL, side * 7, 83, -16, 12, 10, 12, 0, trim);
                s.put(Scene.BALL, side * 7, 47 - (float) Math.abs(Math.sin(time * 9 + side)) * 3, -16, 7, 10, 7, 0, 0xFFFFA62B);
            }
            return;
        }
        if (shape == 3) {
            s.put(Scene.BALL, 0, 62, -19, 26, 28, 17, 0, cloth);
            s.put(Scene.BALL, 0, 83, -19, 20, 19, 16, 0, cloth);
            for (int side = -1; side <= 1; side += 2) {
                s.put(Scene.BALL, side * 8, 94, -19, 9, 9, 6, 0, cloth);
                s.put(Scene.BALL, side * 13, 66, -19, 9, 15, 9, 0, trim);
                s.put(Scene.BALL, side * 8, 48, -19, 11, 11, 12, 0, trim);
            }
            s.put(Scene.BALL, 0, 81, -27, 9, 7, 5, 0, trim);
            return;
        }
        if (shape == 4) {
            for (int side = -1; side <= 1; side += 2) {
                s.put(Scene.BOX, side * 2, 68, -13 - side, 4, 62, 4, 0, side * 36, cloth);
                s.put(Scene.BOX, side * -20, 98, -13 - side, 5, 16, 5, 0, side * 36, trim);
            }
            return;
        }
        s.put(Scene.BOX, 0, 66, -15, 24, 28, 12, 0, cloth);
        s.put(Scene.BOX, 0, 60, -22, 18, 12, 4, 0, trim);
        s.put(Scene.BOX, 0, 82, -15, 22, 6, 10, 0, trim);
        if (shape == 1) {
            for (int side = -1; side <= 1; side += 2) {
                for (int k = 0; k < 3; k++) {
                    s.put(Scene.BOX, side * (18 + k * 8), 80 - k * 8, -18, 4, 26 - k * 4, 2, 0, -side * (40 + k * 14), k % 2 == 0 ? cloth : trim);
                }
            }
        }
    }

    /** A gun upright on the back, leaning one way or the other. */
    private static void slung(Scene s, int gun, int side, int metal) {
        s.keep();
        s.move(side * 6, 68, -15 - (side + 1) * 2.5f);
        s.tip(0, 0, side * 32);
        s.tip(0, -90, 0);
        s.tip(0, 0, 90);
        weapon(s, gun, 0, 0, -6, metal);
        s.restore();
    }

    /** The moving shine of the two special skins. */
    private static void finish(Scene s, float x, float y, float z, int metal) {
        float t = (System.currentTimeMillis() % 100000) / 1000f;
        s.glow(true);
        for (int i = 0; i < 6; i++) {
            float along = z - 10 + i * 8;
            if (metal == GLACIER) {
                float tall = 4 + (i % 3) * 2;
                s.put(Scene.BOX, x, y + 5 + tall / 2, along, 2.6f, tall, 2.6f, 25, 45, (i & 1) == 0 ? 0xFFE8FBFF : 0xFF6FD3FF);
                float up = (t * 9 + i * 5) % 14;
                s.put(Scene.BOX, x + (i % 3 - 1) * 4, y + 4 + up, along + 3, 1.3f, 1.3f, 1.3f, 45, 45, 0xFFFFFFFF);
            } else {
                float flick = (float) Math.abs(Math.sin(t * 11 + i * 1.7f));
                float tall = 4 + flick * 9;
                s.put(Scene.BOX, x, y + 4 + tall / 2, along, 3, tall, 3, 0, 45, (i & 1) == 0 ? 0xFFFF8A00 : 0xFFFF3B00);
                s.put(Scene.BOX, x + (i % 3 - 1) * 3, y + 8 + (t * 22 + i * 7) % 18, along, 1.6f, 1.6f, 1.6f, 45, 45, 0xFFFFD34E);
            }
        }
        s.glow(false);
    }

    static void weapon(Scene s, int gun, float x, float y, float z, int metal) {
        if (metal == GLACIER || metal == FIRE) finish(s, x, y, z, metal);
        int wood = 0xFF7A4A27, olive = 0xFF44523A;
        if (gun == Arena.PISTOL) {
            s.put(Scene.BOX, x, y, z + 4, 5, 6, 18, 0, metal);
            s.put(Scene.BOX, x, y - 6, z - 1, 4.5f, 10, 6, 15, metal);
        } else if (gun == Arena.SMG) {
            s.put(Scene.BOX, x, y, z + 3, 6, 9, 24, 0, metal);
            s.put(Scene.TUBE, x, y + 1, z + 20, 3.5f, 12, 3.5f, 90, DARK);
            s.put(Scene.BOX, x, y - 12, z + 5, 4, 18, 6, -6, DARK);
            s.put(Scene.BOX, x, y - 1, z - 13, 3, 7, 12, 0, DARK);
        } else if (gun == Arena.RIFLE) {
            s.put(Scene.BOX, x, y, z + 4, 6, 9, 30, 0, metal);
            s.put(Scene.BOX, x, y + 1, z + 23, 5, 6, 12, 0, DARK);
            s.put(Scene.TUBE, x, y + 1, z + 34, 3, 14, 3, 90, metal);
            s.put(Scene.BOX, x, y - 9, z + 7, 4.5f, 13, 7, -18, DARK);
            s.put(Scene.BOX, x, y - 2, z - 17, 5, 9, 15, 0, metal);
            s.put(Scene.BOX, x, y + 7, z + 2, 3, 4, 14, 0, DARK);
        } else if (gun == Arena.SHOTGUN) {
            s.put(Scene.TUBE, x, y + 2, z + 20, 5.5f, 36, 5.5f, 90, metal);
            s.put(Scene.TUBE, x, y - 3, z + 17, 6.5f, 14, 6.5f, 90, wood);
            s.put(Scene.BOX, x, y, z - 2, 6, 9, 14, 0, metal);
            s.put(Scene.BOX, x, y - 3, z - 15, 5, 8, 15, 10, wood);
        } else if (gun == Arena.MARKSMAN) {
            s.put(Scene.BOX, x, y, z + 4, 6, 8, 34, 0, metal);
            s.put(Scene.TUBE, x, y + 1, z + 36, 3, 30, 3, 90, metal);
            s.put(Scene.BOX, x, y - 9, z + 6, 4.5f, 12, 8, -10, DARK);
            s.put(Scene.TUBE, x, y + 9, z + 3, 5.5f, 18, 5.5f, 90, DARK);
            s.put(Scene.BOX, x, y - 2, z - 19, 5, 9, 18, 0, wood);
        } else if (gun == Arena.LMG) {
            s.put(Scene.BOX, x, y, z + 4, 8, 11, 34, 0, metal);
            s.put(Scene.TUBE, x, y + 1, z + 36, 4, 30, 4, 90, DARK);
            s.put(Scene.BOX, x, y - 11, z + 6, 10, 14, 15, 0, olive);
            s.put(Scene.BOX, x, y - 2, z - 19, 6, 10, 17, 0, metal);
            s.put(Scene.BOX, x - 4, y - 8, z + 42, 2, 14, 2, 0, DARK);
            s.put(Scene.BOX, x + 4, y - 8, z + 42, 2, 14, 2, 0, DARK);
        } else if (gun == Arena.SNIPER) {
            s.put(Scene.BOX, x, y, z + 4, 6, 8, 30, 0, olive);
            s.put(Scene.TUBE, x, y + 1, z + 38, 3, 44, 3, 90, metal);
            s.put(Scene.TUBE, x, y + 9, z + 3, 6.5f, 24, 6.5f, 90, DARK);
            s.put(Scene.BOX, x, y - 2, z - 18, 5, 10, 17, 0, olive);
        }
    }
}
