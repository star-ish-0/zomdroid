package com.zomdroid.game;

/**
 * Where the game's surface sits on the screen and how big its buffer is, worked out from the
 * screen (container) size and the instance's resolution setting.
 *
 * <p>Three cases:
 * <ul>
 *   <li>No {@link Resolution} chosen (an instance from before the resolution list, or one that
 *       took the suggested preset): the old behaviour, the buffer is the screen times a scale.</li>
 *   <li>A resolution with <b>stretch</b>: the surface fills the screen and the picture is stretched
 *       to it, each axis by its own factor.</li>
 *   <li>A resolution without stretch: the surface is the biggest rectangle of the picture's own
 *       proportions that fits the screen, centred; the rest of the screen stays black.</li>
 * </ul>
 *
 * <p>Touch input arrives in screen pixels and the game wants buffer pixels, so {@link #bufferX} and
 * {@link #bufferY} do that conversion, including the offset of the centred surface.
 *
 * <p>Plain Java: no Android classes, so the maths is covered by unit tests.
 */
public final class RenderGeometry {

    /** Where the surface sits inside the container, in container pixels. */
    public final int viewLeft, viewTop, viewWidth, viewHeight;
    /** The size of the buffer the game draws into. */
    public final int bufWidth, bufHeight;
    /** Buffer pixels per surface pixel on each axis; equal unless the picture is stretched. */
    public final float scaleX, scaleY;

    private RenderGeometry(int viewLeft, int viewTop, int viewWidth, int viewHeight,
                           int bufWidth, int bufHeight) {
        this.viewLeft = viewLeft;
        this.viewTop = viewTop;
        this.viewWidth = viewWidth;
        this.viewHeight = viewHeight;
        this.bufWidth = bufWidth;
        this.bufHeight = bufHeight;
        this.scaleX = (float) bufWidth / viewWidth;
        this.scaleY = (float) bufHeight / viewHeight;
    }

    /**
     * @param containerW   width of the area the surface may use (the whole screen)
     * @param containerH   its height
     * @param resolution   the chosen resolution, or null to use {@code legacyScale}
     * @param legacyScale  the old percentage as a fraction (0.65 = 65 %); used when resolution is null
     */
    public static RenderGeometry compute(int containerW, int containerH, Resolution resolution,
                                         float legacyScale) {
        containerW = Math.max(1, containerW);
        containerH = Math.max(1, containerH);

        if (resolution == null) {
            // Exactly what GameActivity did before: the surface is the whole view, the buffer the
            // view times the scale (and never zero).
            float s = legacyScale > 0f ? legacyScale : 1f;
            int bw = Math.max(1, (int) (containerW * s));
            int bh = Math.max(1, (int) (containerH * s));
            return new RenderGeometry(0, 0, containerW, containerH, bw, bh);
        }

        int bw, bh;
        if (resolution.aspect == Resolution.Aspect.NATIVE) {
            // The screen's own shape at the chosen height; 0 is the full screen. Never above the
            // screen: a native-shape picture bigger than the screen only costs speed.
            bh = resolution.height <= 0 ? containerH : Math.min(resolution.height, containerH);
            bw = even(Math.round((float) bh * containerW / containerH));
        } else {
            bw = resolution.width;
            bh = resolution.height;
        }
        bw = Math.max(1, Math.min(bw, Resolution.MAX_SIDE));
        bh = Math.max(1, Math.min(bh, Resolution.MAX_SIDE));

        if (resolution.stretch) {
            return new RenderGeometry(0, 0, containerW, containerH, bw, bh);
        }

        // Fit: the largest rectangle with the buffer's proportions that the screen can hold.
        int vw, vh;
        if ((long) containerW * bh >= (long) containerH * bw) {
            // The screen is wider than the picture: bars at the sides.
            vh = containerH;
            vw = Math.min(containerW, Math.max(1, Math.round((float) containerH * bw / bh)));
        } else {
            vw = containerW;
            vh = Math.min(containerH, Math.max(1, Math.round((float) containerW * bh / bw)));
        }
        return new RenderGeometry((containerW - vw) / 2, (containerH - vh) / 2, vw, vh, bw, bh);
    }

    /** A screen x (relative to the container) as a buffer x. */
    public float bufferX(float containerX) {
        return (containerX - viewLeft) * scaleX;
    }

    /** A screen y (relative to the container) as a buffer y. */
    public float bufferY(float containerY) {
        return (containerY - viewTop) * scaleY;
    }

    /** True when the surface does not cover the whole container (black bars are showing). */
    public boolean hasBars(int containerW, int containerH) {
        return viewWidth != containerW || viewHeight != containerH;
    }

    private static int even(int v) {
        return Math.max(2, v & ~1);
    }

    @Override
    public String toString() {
        return "buffer " + bufWidth + "x" + bufHeight + " in view " + viewWidth + "x" + viewHeight
                + " at (" + viewLeft + "," + viewTop + ")";
    }
}
