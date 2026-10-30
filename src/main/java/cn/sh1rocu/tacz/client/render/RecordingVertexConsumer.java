package cn.sh1rocu.tacz.client.render;

import com.mojang.blaze3d.vertex.VertexConsumer;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

import java.util.Arrays;

/**
 * 记录顶点的全部属性，稍后原样写入真正的缓冲。目标格式没有的属性由目标缓冲自行忽略。
 */
@Environment(EnvType.CLIENT)
public final class RecordingVertexConsumer implements VertexConsumer {
    // 浮点：x y z | u v | u3 v3 | nx ny nz | lineWidth
    private static final int FLOATS = 11;
    // 整数：color | uv1 | uv2 | 已设置属性位
    private static final int INTS = 4;
    private static final int COLOR = 1, UV = 1 << 1, UV1 = 1 << 2, UV2 = 1 << 3, UV3 = 1 << 4, NORMAL = 1 << 5, LINE_WIDTH = 1 << 6;

    private float[] floats = new float[FLOATS * 64];
    private int[] ints = new int[INTS * 64];
    private int vertices;

    @Override
    public VertexConsumer addVertex(float x, float y, float z) {
        if ((vertices + 1) * FLOATS > floats.length) {
            floats = Arrays.copyOf(floats, floats.length * 2);
            ints = Arrays.copyOf(ints, ints.length * 2);
        }
        int f = vertices * FLOATS;
        int n = vertices * INTS;
        vertices++;
        floats[f] = x;
        floats[f + 1] = y;
        floats[f + 2] = z;
        ints[n + 3] = 0;
        return this;
    }

    private int lastVertex() {
        if (vertices == 0) {
            throw new IllegalStateException("Not building a vertex");
        }
        return vertices - 1;
    }

    private int floatIndex(int flag) {
        int v = lastVertex();
        ints[v * INTS + 3] |= flag;
        return v * FLOATS;
    }

    private int intIndex(int flag) {
        int v = lastVertex();
        ints[v * INTS + 3] |= flag;
        return v * INTS;
    }

    @Override
    public VertexConsumer setColor(int r, int g, int b, int a) {
        return setColor((a & 0xFF) << 24 | (r & 0xFF) << 16 | (g & 0xFF) << 8 | b & 0xFF);
    }

    @Override
    public VertexConsumer setColor(int color) {
        ints[intIndex(COLOR)] = color;
        return this;
    }

    @Override
    public VertexConsumer setUv(float u, float v) {
        int i = floatIndex(UV);
        floats[i + 3] = u;
        floats[i + 4] = v;
        return this;
    }

    @Override
    public VertexConsumer setUv1(int u, int v) {
        ints[intIndex(UV1) + 1] = u & 0xFFFF | v << 16;
        return this;
    }

    @Override
    public VertexConsumer setUv2(int u, int v) {
        ints[intIndex(UV2) + 2] = u & 0xFFFF | v << 16;
        return this;
    }

    @Override
    public VertexConsumer setUv3(float u, float v) {
        int i = floatIndex(UV3);
        floats[i + 5] = u;
        floats[i + 6] = v;
        return this;
    }

    @Override
    public VertexConsumer setNormal(float x, float y, float z) {
        int i = floatIndex(NORMAL);
        floats[i + 7] = x;
        floats[i + 8] = y;
        floats[i + 9] = z;
        return this;
    }

    @Override
    public VertexConsumer setLineWidth(float width) {
        floats[floatIndex(LINE_WIDTH) + 10] = width;
        return this;
    }

    public void replay(VertexConsumer target) {
        for (int v = 0; v < vertices; v++) {
            int f = v * FLOATS;
            int n = v * INTS;
            int set = ints[n + 3];
            target.addVertex(floats[f], floats[f + 1], floats[f + 2]);
            if ((set & COLOR) != 0) target.setColor(ints[n]);
            if ((set & UV) != 0) target.setUv(floats[f + 3], floats[f + 4]);
            if ((set & UV1) != 0) target.setUv1(ints[n + 1] & 0xFFFF, ints[n + 1] >>> 16);
            if ((set & UV2) != 0) target.setUv2(ints[n + 2] & 0xFFFF, ints[n + 2] >>> 16);
            if ((set & UV3) != 0) target.setUv3(floats[f + 5], floats[f + 6]);
            if ((set & NORMAL) != 0) target.setNormal(floats[f + 7], floats[f + 8], floats[f + 9]);
            if ((set & LINE_WIDTH) != 0) target.setLineWidth(floats[f + 10]);
        }
    }

    public void clear() {
        vertices = 0;
    }
}
