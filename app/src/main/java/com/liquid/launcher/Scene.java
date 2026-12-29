package com.liquid.launcher;

import android.opengl.GLES20;
import android.opengl.Matrix;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;

/** A very small 3D engine: three shapes, sun and sky light, distance haze, and still scenery kept in meshes. */
class Scene {
    private static final String VERTEX =
            "uniform mat4 uAll; uniform mat4 uModel; attribute vec3 aPos; attribute vec3 aNormal;"
            + "attribute vec3 aTint; uniform vec3 uEye; uniform vec2 uHaze;"
            + "varying vec3 vLight; varying vec3 vTint; varying float vFar;"
            + "void main() {"
            + "  vec4 world = uModel * vec4(aPos, 1.0);"
            + "  vec3 n = normalize(mat3(uModel[0].xyz, uModel[1].xyz, uModel[2].xyz) * aNormal);"
            + "  float sun = max(dot(n, vec3(0.42, 0.80, 0.42)), 0.0);"
            // Cool light from the sky above, warm light bounced from the ground, and the sun.
            + "  vec3 around = mix(vec3(0.46, 0.41, 0.36), vec3(0.58, 0.63, 0.74), n.y * 0.5 + 0.5);"
            + "  vLight = around + vec3(0.62, 0.56, 0.44) * sun;"
            // Things darken a little where they meet the ground.
            + "  vLight *= 0.86 + 0.14 * clamp(world.y / 60.0, 0.0, 1.0);"
            + "  vTint = aTint;"
            + "  vFar = clamp((distance(world.xyz, uEye) - uHaze.x) / uHaze.y, 0.0, 0.85);"
            + "  gl_Position = uAll * world;"
            + "}";
    private static final String PIXEL =
            "precision mediump float; uniform vec4 uColour; uniform vec3 uSky; uniform float uGlow;"
            + "varying vec3 vLight; varying vec3 vTint; varying float vFar;"
            + "void main() {"
            + "  vec3 c = uColour.rgb * vTint * mix(vLight, vec3(1.0), uGlow);"
            + "  gl_FragColor = vec4(mix(c, uSky, vFar), uColour.a);"
            + "}";

    static final int BOX = 0, TUBE = 1, BALL = 2, LOW_TUBE = 3, LOW_BALL = 4;
    /** The plain shapes live on the graphics chip too, which is far quicker than sending them each time. */
    private final int[] shapes = new int[5];
    private int bound = -1;
    private final int[] counts = new int[5];
    private int program, aPos, aNormal, aTint, uAll, uModel, uColour, uSky, uGlow, uEye, uHaze;
    /** Where haze begins and how far it takes to thicken. */
    float hazeFrom = 2000, hazeOver = 5000, near = 14, far = 9000;
    // While a mesh is being recorded, shapes are collected instead of drawn.
    private float[] record;
    private int recorded;
    private final float[][] points = new float[5][];
    private static final float[] IDENTITY = {1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1, 0, 0, 0, 0, 1};

    /** Still scenery, kept on the graphics chip. */
    static class Mesh {
        int buffer, count;
    }
    private final float[] view = new float[16], lens = new float[16], all = new float[16],
            model = new float[16], base = new float[16], part = new float[16];

    void create() {
        program = GLES20.glCreateProgram();
        GLES20.glAttachShader(program, shader(GLES20.GL_VERTEX_SHADER, VERTEX));
        GLES20.glAttachShader(program, shader(GLES20.GL_FRAGMENT_SHADER, PIXEL));
        GLES20.glLinkProgram(program);
        aPos = GLES20.glGetAttribLocation(program, "aPos");
        aNormal = GLES20.glGetAttribLocation(program, "aNormal");
        uAll = GLES20.glGetUniformLocation(program, "uAll");
        uModel = GLES20.glGetUniformLocation(program, "uModel");
        uColour = GLES20.glGetUniformLocation(program, "uColour");
        uSky = GLES20.glGetUniformLocation(program, "uSky");
        uGlow = GLES20.glGetUniformLocation(program, "uGlow");
        uEye = GLES20.glGetUniformLocation(program, "uEye");
        uHaze = GLES20.glGetUniformLocation(program, "uHaze");
        aTint = GLES20.glGetAttribLocation(program, "aTint");
        shape(BOX, box());
        shape(TUBE, tube(10));
        shape(BALL, ball(10, 12));
        shape(LOW_TUBE, tube(6));
        shape(LOW_BALL, ball(4, 6));
    }

    private static int shader(int kind, String code) {
        int s = GLES20.glCreateShader(kind);
        GLES20.glShaderSource(s, code);
        GLES20.glCompileShader(s);
        return s;
    }

    private void shape(int which, float[] points) {
        this.points[which] = points;
        counts[which] = points.length / 6;
        FloatBuffer data = ByteBuffer.allocateDirect(points.length * 4)
                .order(ByteOrder.nativeOrder()).asFloatBuffer();
        data.put(points).position(0);
        int[] id = new int[1];
        GLES20.glGenBuffers(1, id, 0);
        shapes[which] = id[0];
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, id[0]);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, points.length * 4, data, GLES20.GL_STATIC_DRAW);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
    }

    void begin(float aspect, float fov, float ex, float ey, float ez, float tx, float ty, float tz, int sky) {
        float r = (sky >> 16 & 255) / 255f, g = (sky >> 8 & 255) / 255f, b = (sky & 255) / 255f;
        GLES20.glClearColor(r, g, b, 1);
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT | GLES20.GL_DEPTH_BUFFER_BIT);
        GLES20.glEnable(GLES20.GL_DEPTH_TEST);
        GLES20.glEnable(GLES20.GL_BLEND);
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA);
        GLES20.glUseProgram(program);
        Matrix.perspectiveM(lens, 0, fov, aspect, near, far);
        Matrix.setLookAtM(view, 0, ex, ey, ez, tx, ty, tz, 0, 1, 0);
        Matrix.multiplyMM(all, 0, lens, 0, view, 0);
        GLES20.glUniformMatrix4fv(uAll, 1, false, all, 0);
        GLES20.glUniform3f(uSky, r, g, b);
        GLES20.glUniform3f(uEye, ex, ey, ez);
        GLES20.glEnableVertexAttribArray(aPos);
        GLES20.glEnableVertexAttribArray(aNormal);
        GLES20.glUniform2f(uHaze, hazeFrom, hazeOver);
        GLES20.glDisableVertexAttribArray(aTint);
        GLES20.glVertexAttrib3f(aTint, 1, 1, 1);
        bound = -1;
        stand(0, 0, 0, 0);
    }

    /** Turns what follows about a point, for leaning, lying down and tumbling. */
    void tip(float pivotY, float forward, float sideways) {
        Matrix.translateM(base, 0, 0, pivotY, 0);
        if (forward != 0) Matrix.rotateM(base, 0, forward, 1, 0, 0);
        if (sideways != 0) Matrix.rotateM(base, 0, sideways, 0, 0, 1);
        Matrix.translateM(base, 0, 0, -pivotY, 0);
    }

    void move(float x, float y, float z) {
        Matrix.translateM(base, 0, x, y, z);
    }

    private final float[] saved = new float[16];

    void keep() { System.arraycopy(base, 0, saved, 0, 16); }

    void restore() { System.arraycopy(saved, 0, base, 0, 16); }

    /** Where a spot in the world lands on screen, as fractions; false if behind the camera. */
    boolean project(float x, float y, float z, float[] out) {
        float w = all[3] * x + all[7] * y + all[11] * z + all[15];
        if (w <= 1) return false;
        out[0] = ((all[0] * x + all[4] * y + all[8] * z + all[12]) / w + 1) / 2;
        out[1] = (1 - (all[1] * x + all[5] * y + all[9] * z + all[13]) / w) / 2;
        return true;
    }

    void record() {
        record = new float[9 * 2048];
        recorded = 0;
        stand(0, 0, 0, 0);
    }

    /** Ends recording and keeps what was drawn as one mesh; null if nothing was. */
    Mesh finish() {
        float[] data = record;
        record = null;
        if (recorded == 0) return null;
        Mesh mesh = new Mesh();
        mesh.count = recorded / 9;
        int[] id = new int[1];
        GLES20.glGenBuffers(1, id, 0);
        mesh.buffer = id[0];
        FloatBuffer bytes = ByteBuffer.allocateDirect(recorded * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        bytes.put(data, 0, recorded).position(0);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, mesh.buffer);
        GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, recorded * 4, bytes, GLES20.GL_STATIC_DRAW);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
        return mesh;
    }

    void draw(Mesh mesh) {
        if (mesh == null) return;
        bound = -1;
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, mesh.buffer);
        GLES20.glEnableVertexAttribArray(aTint);
        GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 36, 0);
        GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, 36, 12);
        GLES20.glVertexAttribPointer(aTint, 3, GLES20.GL_FLOAT, false, 36, 24);
        GLES20.glUniformMatrix4fv(uModel, 1, false, IDENTITY, 0);
        GLES20.glUniform4f(uColour, 1, 1, 1, 1);
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.count);
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0);
        GLES20.glDisableVertexAttribArray(aTint);
        GLES20.glVertexAttrib3f(aTint, 1, 1, 1);
    }

    void free(Mesh mesh) {
        if (mesh != null) GLES20.glDeleteBuffers(1, new int[]{mesh.buffer}, 0);
    }

    private void collect(int which, int colour) {
        float[] shape = points[which];
        int need = recorded + counts[which] * 9;
        if (need > record.length) record = java.util.Arrays.copyOf(record, Math.max(need, record.length * 2));
        float r = (colour >> 16 & 255) / 255f, g = (colour >> 8 & 255) / 255f, b = (colour & 255) / 255f;
        float[] m = model;
        for (int i = 0; i < shape.length; i += 6) {
            float x = shape[i], y = shape[i + 1], z = shape[i + 2];
            record[recorded++] = m[0] * x + m[4] * y + m[8] * z + m[12];
            record[recorded++] = m[1] * x + m[5] * y + m[9] * z + m[13];
            record[recorded++] = m[2] * x + m[6] * y + m[10] * z + m[14];
            float nx = shape[i + 3], ny = shape[i + 4], nz = shape[i + 5];
            float tx = m[0] * nx + m[4] * ny + m[8] * nz, ty = m[1] * nx + m[5] * ny + m[9] * nz,
                    tz = m[2] * nx + m[6] * ny + m[10] * nz;
            float len = (float) Math.sqrt(tx * tx + ty * ty + tz * tz);
            if (len < 1e-6f) len = 1;
            record[recorded++] = tx / len;
            record[recorded++] = ty / len;
            record[recorded++] = tz / len;
            record[recorded++] = r;
            record[recorded++] = g;
            record[recorded++] = b;
        }
    }

    /** Where the next shapes are measured from: a spot on the ground, turned by an angle. */
    void stand(float x, float y, float z, float turn) {
        Matrix.setIdentityM(base, 0);
        Matrix.translateM(base, 0, x, y, z);
        Matrix.rotateM(base, 0, turn, 0, 1, 0);
    }

    /** A shape centred at x, y, z of the given size, tipped forward or back by lean degrees. */
    void put(int which, float x, float y, float z, float w, float h, float d, float lean, int colour) {
        put(which, x, y, z, w, h, d, lean, 0, colour);
    }

    /** As above, also tilted sideways by roll degrees. */
    void put(int which, float x, float y, float z, float w, float h, float d, float lean, float roll,
             int colour) {
        Matrix.setIdentityM(part, 0);
        Matrix.translateM(part, 0, x, y, z);
        if (roll != 0) Matrix.rotateM(part, 0, roll, 0, 0, 1);
        if (lean != 0) Matrix.rotateM(part, 0, lean, 1, 0, 0);
        Matrix.scaleM(part, 0, w, h, d);
        Matrix.multiplyMM(model, 0, base, 0, part, 0);
        if (record != null) {
            collect(which, colour);
            return;
        }
        GLES20.glUniformMatrix4fv(uModel, 1, false, model, 0);
        GLES20.glUniform4f(uColour, (colour >> 16 & 255) / 255f, (colour >> 8 & 255) / 255f,
                (colour & 255) / 255f, (colour >>> 24) / 255f);
        if (bound != which) {
            bound = which;
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, shapes[which]);
            GLES20.glVertexAttribPointer(aPos, 3, GLES20.GL_FLOAT, false, 24, 0);
            GLES20.glVertexAttribPointer(aNormal, 3, GLES20.GL_FLOAT, false, 24, 12);
        }
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, counts[which]);
    }

    /** Shapes that shine by themselves ignore the light. */
    void glow(boolean on) {
        GLES20.glUniform1f(uGlow, on ? 1 : 0);
    }

    private static float[] box() {
        float[][] faces = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
        float[] out = new float[36 * 6];
        int n = 0;
        for (float[] f : faces) {
            float[] u = {f[1], f[2], f[0]}, v = {f[2], f[0], f[1]};
            int[][] corners = {{-1, -1}, {1, -1}, {1, 1}, {-1, -1}, {1, 1}, {-1, 1}};
            for (int[] c : corners) {
                for (int i = 0; i < 3; i++) out[n++] = (f[i] + u[i] * c[0] + v[i] * c[1]) / 2;
                for (int i = 0; i < 3; i++) out[n++] = f[i];
            }
        }
        return out;
    }

    private static float[] tube(int sides) {
        float[] out = new float[sides * 12 * 6];
        int n = 0;
        for (int i = 0; i < sides; i++) {
            double a = Math.PI * 2 * i / sides, b = Math.PI * 2 * (i + 1) / sides;
            float ax = (float) Math.cos(a) / 2, az = (float) Math.sin(a) / 2;
            float bx = (float) Math.cos(b) / 2, bz = (float) Math.sin(b) / 2;
            float[][] side = {{ax, -.5f, az}, {bx, -.5f, bz}, {bx, .5f, bz},
                    {ax, -.5f, az}, {bx, .5f, bz}, {ax, .5f, az}};
            for (float[] p : side) {
                for (float q : p) out[n++] = q;
                out[n++] = p[0] * 2; out[n++] = 0; out[n++] = p[2] * 2;
            }
            for (int end = -1; end <= 1; end += 2) {
                float[][] cap = {{0, end * .5f, 0}, {ax, end * .5f, az}, {bx, end * .5f, bz}};
                for (float[] p : cap) {
                    for (float q : p) out[n++] = q;
                    out[n++] = 0; out[n++] = end; out[n++] = 0;
                }
            }
        }
        return out;
    }

    private static float[] ball(int rows, int sides) {
        float[] out = new float[rows * sides * 6 * 6];
        int n = 0;
        int[][] corners = {{0, 0}, {1, 0}, {1, 1}, {0, 0}, {1, 1}, {0, 1}};
        for (int r = 0; r < rows; r++) {
            for (int s = 0; s < sides; s++) {
                for (int[] c : corners) {
                    double up = Math.PI * (r + c[0]) / rows, round = Math.PI * 2 * (s + c[1]) / sides;
                    float x = (float) (Math.sin(up) * Math.cos(round)), y = (float) Math.cos(up),
                            z = (float) (Math.sin(up) * Math.sin(round));
                    out[n++] = x / 2; out[n++] = y / 2; out[n++] = z / 2;
                    out[n++] = x; out[n++] = y; out[n++] = z;
                }
            }
        }
        return out;
    }
}
