package com.cloudhop.game;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/** Precompute the inverse of the camera rotation and letterbox transform once.
 * Each frame is sampled directly from NV21, without Bitmaps or JPEG encoding. */
final class MoveNetInput {
    private static final int SIZE = 192;
    private final int[] yOffsets = new int[SIZE * SIZE];
    private final int[] vuOffsets = new int[SIZE * SIZE];
    private final int stride;
    private final float sideX, sideY, padX, padY;
    private final byte[] rgb = new byte[SIZE * SIZE * 3];
    private final ByteBuffer input = ByteBuffer.allocateDirect(SIZE * SIZE * 3).order(ByteOrder.nativeOrder());

    MoveNetInput(int width, int height, int angle) {
        stride = width;
        int uprightWidth = angle % 180 == 0 ? width : height;
        int uprightHeight = angle % 180 == 0 ? height : width;
        float pixelsPerSample = (float) Math.max(width, height) / SIZE;
        sideX = uprightWidth / pixelsPerSample;
        sideY = uprightHeight / pixelsPerSample;
        padX = (SIZE - sideX) * .5f;
        padY = (SIZE - sideY) * .5f;
        for (int i = 0; i < yOffsets.length; i++) {
            int u = (int)Math.floor((i % SIZE + .5f - padX) * pixelsPerSample);
            int v = (int)Math.floor((i / SIZE + .5f - padY) * pixelsPerSample);
            if (u < 0 || u >= uprightWidth || v < 0 || v >= uprightHeight) {
                yOffsets[i] = -1;
                continue;
            }
            int x, y;
            switch (angle) {
                case 90: x = v; y = height - 1 - u; break;
                case 180: x = width - 1 - u; y = height - 1 - v; break;
                case 270: x = width - 1 - v; y = u; break;
                default: x = u; y = v; break;
            }
            x &= ~1;
            y &= ~1;
            yOffsets[i] = y * width + x;
            vuOffsets[i] = width * height + y / 2 * width + x;
        }
    }

    private static byte channel(int value) {
        return (byte)Math.min(255, Math.max(0, (value + 128) >> 8));
    }

    ByteBuffer convert(byte[] data) {
        for (int i = 0; i < yOffsets.length; i++) {
            int p = yOffsets[i];
            if (p < 0) continue;
            int q = vuOffsets[i];
            int v = (data[q] & 255) - 128, u = (data[q + 1] & 255) - 128;
            int y = ((data[p] & 255) + (data[p + 1] & 255)
                    + (data[p + stride] & 255) + (data[p + stride + 1] & 255) + 2) / 4;
            int luma = 298 * Math.max(0, y - 16);
            rgb[i * 3] = channel(luma + 409 * v);
            rgb[i * 3 + 1] = channel(luma - 100 * u - 208 * v);
            rgb[i * 3 + 2] = channel(luma + 516 * u);
        }
        input.rewind();
        input.put(rgb);
        input.rewind();
        return input;
    }

    void unpad(float[][] joints) {
        for (float[] p : joints) {
            p[0] = (p[0] * SIZE - padY) / sideY;
            p[1] = (p[1] * SIZE - padX) / sideX;
            if (p[0] < 0 || p[0] > 1 || p[1] < 0 || p[1] > 1) p[2] = 0;
        }
    }
}
