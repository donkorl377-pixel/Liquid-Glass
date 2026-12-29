package com.liquid.launcher;

/** Squeezes speech to a quarter of its size. Each piece stands alone, so a lost one does no harm to the next. */
class Adpcm {
    private static final int[] MOVE = {-1, -1, -1, -1, 2, 4, 6, 8};
    private static final int[] STEP = {
            7, 8, 9, 10, 11, 12, 13, 14, 16, 17, 19, 21, 23, 25, 28, 31, 34, 37, 41, 45, 50, 55, 60, 66, 73, 80, 88, 97, 107,
            118, 130, 143, 157, 173, 190, 209, 230, 253, 279, 307, 337, 371, 408, 449, 494, 544, 598, 658, 724, 796, 876, 963,
            1060, 1166, 1282, 1411, 1552, 1707, 1878, 2066, 2272, 2499, 2749, 3024, 3327, 3660, 4026, 4428, 4871, 5358, 5894,
            6484, 7132, 7845, 8630, 9493, 10442, 11487, 12635, 13899, 15289, 16818, 18500, 20350, 22385, 24623, 27086, 29794,
            32767};

    /** Three bytes saying where to start, then two sounds to a byte. The count must be even. */
    static byte[] encode(short[] sound, int count) {
        byte[] out = new byte[3 + count / 2];
        int value = sound[0], index = 0;
        // Start with a step that fits how fast this piece begins to move.
        int first = count > 1 ? Math.abs(sound[1] - sound[0]) : 0;
        while (index < 88 && STEP[index] < first) index++;
        out[0] = (byte) (value >> 8);
        out[1] = (byte) value;
        out[2] = (byte) index;
        for (int i = 0; i < count / 2 * 2; i++) {
            int step = STEP[index], gap = sound[i] - value, code = 0;
            if (gap < 0) {
                code = 8;
                gap = -gap;
            }
            code |= Math.min(7, gap * 4 / step);
            value = next(value, step, code);
            index = Math.max(0, Math.min(88, index + MOVE[code & 7]));
            out[3 + i / 2] |= (byte) ((i & 1) == 0 ? code : code << 4);
        }
        return out;
    }

    static short[] decode(byte[] data) {
        if (data.length < 3) return new short[0];
        short[] sound = new short[(data.length - 3) * 2];
        int value = (short) ((data[0] & 255) << 8 | data[1] & 255);
        int index = Math.max(0, Math.min(88, data[2] & 255));
        for (int i = 0; i < sound.length; i++) {
            int code = data[3 + i / 2] >> ((i & 1) * 4) & 15;
            value = next(value, STEP[index], code);
            index = Math.max(0, Math.min(88, index + MOVE[code & 7]));
            sound[i] = (short) value;
        }
        return sound;
    }

    private static int next(int value, int step, int code) {
        int change = step >> 3;
        if ((code & 4) != 0) change += step;
        if ((code & 2) != 0) change += step >> 1;
        if ((code & 1) != 0) change += step >> 2;
        return Math.max(-32768, Math.min(32767, (code & 8) != 0 ? value - change : value + change));
    }
}
