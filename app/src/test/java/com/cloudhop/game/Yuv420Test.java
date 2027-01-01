package com.cloudhop.game;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Random;

/** Standalone Camera2 plane tests, including offset views of shared chroma. */
public final class Yuv420Test {
    private static final Random random = new Random(20270101L);

    private static final class Plane {
        final ByteBuffer data;
        final int start, limit, row, pixel;

        Plane(ByteBuffer storage, int start, int row, int pixel, int w, int h) {
            this.start = start;
            this.row = row;
            this.pixel = pixel;
            limit = start + (h - 1) * row + (w - 1) * pixel + 1;
            data = storage.duplicate();
            data.limit(limit);
            data.position(start);
            data.mark();
        }

        void verify() {
            if (start != data.position() || limit != data.limit() || data.reset().position() != start)
                throw new AssertionError("Changed source bounds or mark");
        }
    }

    private static ByteBuffer storage(int size, boolean direct) {
        byte[] raw = new byte[size + 32];
        random.nextBytes(raw);
        ByteBuffer b = direct ? ByteBuffer.allocateDirect(raw.length) : ByteBuffer.allocate(raw.length);
        b.put(raw);
        b.position(4);
        return b.slice().asReadOnlyBuffer();
    }

    // order = 0 for separate planes, 1 for shared UV and 2 for shared VU.
    private static void frame(int w, int h, int order, boolean direct, int yp, int pad) {
        int yr = w * yp + pad, cw = w / 2, ch = h / 2;
        int up = order == 0 ? 1 + random.nextInt(3) : 2;
        int vp = order == 0 ? 1 + random.nextInt(3) : 2;
        int ur = cw * up + pad, vr = cw * vp + (order == 0 ? pad / 2 : pad);
        Plane y = new Plane(storage(yr * h, direct), 3, yr, yp, w, h);
        ByteBuffer chroma = storage(ur * ch, direct);
        Plane u = new Plane(chroma, order == 2 ? 8 : 7, ur, up, cw, ch);
        Plane v = new Plane(order == 0 ? storage(vr * ch, direct) : chroma,
                order == 1 ? 8 : 7, vr, vp, cw, ch);
        int luma = w * h;
        byte[] out = new byte[luma + luma / 2 + 7];
        byte[] expected = new byte[out.length];
        Arrays.fill(expected, (byte) 29);
        for (int i = 0; i < luma; i++)
            expected[i] = y.data.get(y.start + i / w * yr + i % w * yp);
        for (int i = 0; i < luma / 4; i++) {
            expected[luma + 2 * i] = v.data.get(v.start + i / cw * vr + i % cw * vp);
            expected[luma + 2 * i + 1] = u.data.get(u.start + i / cw * ur + i % cw * up);
        }
        byte[] compact = new byte[luma];
        for (int pass = 0; pass < 2; pass++) {
            Arrays.fill(compact, (byte) 29);
            Yuv420.toLuma(w, h, y.data, yr, yp, compact);
            if (!Arrays.equals(Arrays.copyOf(expected, luma), compact))
                throw new AssertionError("Wrong packed luma samples");
            y.verify();
            Arrays.fill(out, (byte) 29);
            Yuv420.toNv21(w, h, y.data, yr, yp, u.data, ur, up, v.data, vr, vp, out);
            if (!Arrays.equals(expected, out)) throw new AssertionError("Wrong Y or VU samples");
            y.verify();
            u.verify();
            v.verify();
        }
    }

    private static void invalid(int w, int h, int yr, int up, int vr, int remaining, int capacity) {
        ByteBuffer y = ByteBuffer.allocate(16), u = ByteBuffer.allocate(4), v = ByteBuffer.allocate(22);
        v.position(22 - remaining);
        byte[] out = new byte[capacity];
        Arrays.fill(y.array(), (byte) 41);
        try {
            Yuv420.toNv21(w, h, y, yr, 1, u, 2, up, v, vr, 2, out);
            throw new AssertionError("Accepted invalid frame");
        } catch (IllegalArgumentException expected) {
            for (byte b : out) if (b != 0) throw new AssertionError("Partial write");
        }
    }

    private static void invalidLuma(int yr, int yp, int length, int capacity) {
        ByteBuffer y = ByteBuffer.allocate(length);
        Arrays.fill(y.array(), (byte) 42);
        byte[] out = new byte[capacity];
        try {
            Yuv420.toLuma(4, 4, y, yr, yp, out);
            throw new AssertionError("Accepted invalid luma plane");
        } catch (IllegalArgumentException ok) {
            for (byte b : out) if (b != 0) throw new AssertionError("Partial luma write");
        }
    }

    public static void main(String[] args) {
        invalidLuma(4, 1, 16, 15);
        invalidLuma(4, 1, 15, 16);
        invalidLuma(3, 1, 16, 16);
        invalidLuma(4, 0, 16, 16);
        invalidLuma(7, 2, 27, 16);
        invalidLuma(Integer.MAX_VALUE, 1, 16, 16);
        for (int order = 0; order < 3; order++) {
            for (boolean direct : new boolean[]{false, true}) {
                frame(2, 2, order, direct, 1, 0);
                frame(640, 480, order, direct, 1, 0);
                frame(1280, 720, order, direct, 1, 32);
                for (int i = 0; i < 40; i++) {
                    frame(2 + 2 * random.nextInt(40), 2 + 2 * random.nextInt(40),
                            order, direct, i % 3 + 1, random.nextInt(9));
                }
            }
        }
        invalid(0, 4, 4, 1, 4, 7, 24);
        invalid(3, 4, 4, 1, 4, 7, 24);
        invalid(4, 4, 4, 1, 4, 7, 23);
        invalid(4, 4, 3, 1, 4, 7, 24);
        invalid(4, 4, 4, 0, 4, 7, 24);
        invalid(4, 4, 4, 1, 4, 6, 24);
        invalid(4, 4, 4, 1, Integer.MAX_VALUE, 7, 24);
        invalid(65536, 65536, 4, 1, 4, 7, 24);
        System.out.println("YUV to luma and NV21 passed planar, UV/VU, padding, offsets, limits and reuse");
    }
}
