package com.cloudhop.game;

import java.nio.ByteBuffer;

/** Pack a full, even-sized Camera2 YUV_420_888 frame for MoveNetInput.
 * Each plane starts at its current position. The caller owns and reuses out. */
final class Yuv420 {
    private Yuv420() {}

    static void toNv21(int width, int height,
                       ByteBuffer y, int yr, int yp,
                       ByteBuffer u, int ur, int up,
                       ByteBuffer v, int vr, int vp, byte[] out) {
        long pixels = (long) width * height;
        if (width <= 0 || height <= 0 || ((width | height) & 1) != 0
                || out == null || pixels + pixels / 2 > out.length) {
            throw new IllegalArgumentException("Invalid NV21 dimensions or destination");
        }
        int cw = width / 2, ch = height / 2;
        // Check all planes before changing the destination. The final row may
        // end exactly at its last sample, without trailing stride padding.
        check(y, yr, yp, width, height);
        check(u, ur, up, cw, ch);
        check(v, vr, vp, cw, ch);

        copyY(width, height, y, yr, yp, out);
        // Even if U and V overlap, reading the two planes independently also
        // handles UV order, planar storage and a short last interleaved row.
        copy(v, vr, vp, cw, ch, out, (int) pixels, 2);
        copy(u, ur, up, cw, ch, out, (int) pixels + 1, 2);
    }

    /** The racing tracker only reads packed luminance. No chroma access or allocation. */
    static void toLuma(int width, int height, ByteBuffer y, int yr, int yp, byte[] out) {
        if (width <= 0 || height <= 0 || out == null || (long) width * height > out.length)
            throw new IllegalArgumentException("Invalid luma dimensions or destination");
        check(y, yr, yp, width, height);
        copyY(width, height, y, yr, yp, out);
    }

    private static void copyY(int width, int height, ByteBuffer y, int yr, int yp, byte[] out) {
        int start = y.position();
        if (yp == 1) {
            try {
                if (yr == width) {
                    y.get(out, 0, width * height);
                } else {
                    for (int row = 0; row < height; row++) {
                        y.position(start + row * yr);
                        y.get(out, row * width, width);
                    }
                }
            } finally {
                y.position(start);
            }
        } else {
            copy(y, yr, yp, width, height, out, 0, 1);
        }
    }

    private static void check(ByteBuffer plane, int row, int pixel, int width, int height) {
        long span = (long) (width - 1) * pixel + 1;
        if (plane == null || pixel <= 0 || row < span
                || (long) (height - 1) * row + span > plane.remaining()) {
            throw new IllegalArgumentException("Invalid YUV plane strides or bounds");
        }
    }

    private static void copy(ByteBuffer plane, int row, int pixel, int width, int height,
                             byte[] out, int dest, int step) {
        int start = plane.position();
        for (int line = 0; line < height; line++) {
            int source = start + line * row;
            for (int x = 0; x < width; x++) {
                out[dest] = plane.get(source);
                source += pixel;
                dest += step;
            }
        }
    }
}
