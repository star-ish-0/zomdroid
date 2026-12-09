package com.zomdroid.game;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * A direct render resolution: the size, in pixels, of the buffer the game draws into. It replaces
 * the old "resolution scale" percentage, which could only shrink the screen's own size and so
 * never produced a given aspect ratio.
 *
 * <p>The buffer is picked per {@link Aspect}: the screen's own shape ({@link Aspect#NATIVE}, where
 * only the height is stored and the width follows the screen), one of the fixed ratios with a list
 * of ready-made sizes, or a free {@link Aspect#CUSTOM} width and height.
 *
 * <p>Plain Java on purpose (no Android classes): the numbers are covered by unit tests.
 */
public final class Resolution {

    public enum Aspect {
        /** The screen's own proportions; {@link Resolution#height} 0 means the full screen size. */
        NATIVE("native", 0, 0),
        R16_9("16:9", 16, 9),
        R21_9("21:9", 21, 9),
        R4_3("4:3", 4, 3),
        R16_10("16:10", 16, 10),
        /** Any width and height the player types in. */
        CUSTOM("custom", 0, 0);

        public final String id;
        /** The ratio's terms; 0 for the two entries that have no fixed ratio. */
        public final int ratioW, ratioH;

        Aspect(String id, int ratioW, int ratioH) {
            this.id = id;
            this.ratioW = ratioW;
            this.ratioH = ratioH;
        }

        public boolean hasFixedRatio() {
            return ratioW > 0;
        }

        /** The aspect with this stored id, or null for an unknown or empty one. */
        public static Aspect fromId(String id) {
            if (id == null) return null;
            for (Aspect a : values()) if (a.id.equals(id)) return a;
            return null;
        }
    }

    /** Smallest and largest buffer side accepted. 4096 is the texture limit older GPUs share. */
    public static final int MIN_WIDTH = 320, MIN_HEIGHT = 200, MAX_SIDE = 4096;

    /**
     * Ready-made sizes (width, height) per ratio, small to large. The 21:9 ones follow what
     * monitors and phones actually sell under that name (7:3 and the 64:27 ultrawide).
     */
    private static final int[][] SIZES_16_9 = {
            {854, 480}, {1280, 720}, {1600, 900}, {1920, 1080}, {2560, 1440}};
    private static final int[][] SIZES_21_9 = {
            {1680, 720}, {2520, 1080}, {2560, 1080}, {3440, 1440}};
    private static final int[][] SIZES_4_3 = {
            {640, 480}, {1024, 768}, {1280, 960}, {1600, 1200}};
    private static final int[][] SIZES_16_10 = {
            {1280, 800}, {1680, 1050}, {1920, 1200}};

    /** Heights offered for the screen's own shape; only those below the screen's are listed. */
    private static final int[] NATIVE_HEIGHTS = {360, 480, 540, 720, 900, 1080, 1440};

    public final Aspect aspect;
    /** Buffer width; 0 for {@link Aspect#NATIVE}, whose width follows the screen. */
    public final int width;
    /** Buffer height; 0 for {@link Aspect#NATIVE} means the full screen height. */
    public final int height;
    /**
     * Stretch the picture over the whole screen. Off, the picture keeps its own proportions and
     * the leftover screen is black bars: 4:3 on a 20:9 phone is then 4:3, not a squashed 20:9.
     */
    public final boolean stretch;

    private Resolution(Aspect aspect, int width, int height, boolean stretch) {
        this.aspect = aspect;
        this.width = width;
        this.height = height;
        this.stretch = stretch;
    }

    /** The screen's own proportions at this height (0: the full screen). */
    public static Resolution nativeShape(int height, boolean stretch) {
        return new Resolution(Aspect.NATIVE, 0, height <= 0 ? 0 : clamp(height, MIN_HEIGHT, MAX_SIDE),
                stretch);
    }

    /** A fixed buffer size; both sides are kept inside the accepted range. */
    public static Resolution of(Aspect aspect, int width, int height, boolean stretch) {
        if (aspect == Aspect.NATIVE) return nativeShape(height, stretch);
        return new Resolution(aspect, clamp(width, MIN_WIDTH, MAX_SIDE),
                clamp(height, MIN_HEIGHT, MAX_SIDE), stretch);
    }

    public Resolution withStretch(boolean stretch) {
        return new Resolution(aspect, width, height, stretch);
    }

    /** Ready-made sizes for a ratio as {width, height} pairs; empty for NATIVE and CUSTOM. */
    public static int[][] presetsFor(Aspect aspect) {
        switch (aspect) {
            case R16_9: return SIZES_16_9;
            case R21_9: return SIZES_21_9;
            case R4_3: return SIZES_4_3;
            case R16_10: return SIZES_16_10;
            default: return new int[0][];
        }
    }

    /**
     * Heights to offer for the screen's own shape on a screen this tall: the ones below the
     * screen's own height. The full screen is always offered separately (height 0).
     */
    public static int[] nativeHeightsFor(int screenHeight) {
        List<Integer> out = new ArrayList<>();
        for (int h : NATIVE_HEIGHTS) if (h < screenHeight) out.add(h);
        int[] result = new int[out.size()];
        for (int i = 0; i < result.length; i++) result[i] = out.get(i);
        return result;
    }

    /**
     * The reduced "w:h" terms of a size, for example 1280x720 gives "16:9". A size whose reduced
     * terms are unwieldy (a screen of 2297x1080) is given as a decimal instead, "2.13:1".
     */
    public static String ratioLabel(int width, int height) {
        if (width <= 0 || height <= 0) return "";
        int g = gcd(width, height);
        int w = width / g, h = height / g;
        if (w > 64 || h > 64) return String.format(Locale.US, "%.2f:1", (double) width / height);
        return w + ":" + h;
    }

    /** "1280\u00d7720 (16:9)": a size with its ratio, the way the settings and the preset say it. */
    public static String describe(int width, int height) {
        String ratio = ratioLabel(width, height);
        return ratio.isEmpty() ? sizeLabel(width, height) : sizeLabel(width, height) + " (" + ratio + ")";
    }

    /** "1280×720" for a size. */
    public static String sizeLabel(int width, int height) {
        return String.format(Locale.US, "%d×%d", width, height);
    }

    private static int gcd(int a, int b) {
        while (b != 0) {
            int t = a % b;
            a = b;
            b = t;
        }
        return a;
    }

    private static int clamp(int v, int lo, int hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof Resolution)) return false;
        Resolution r = (Resolution) o;
        return aspect == r.aspect && width == r.width && height == r.height && stretch == r.stretch;
    }

    @Override
    public int hashCode() {
        return ((aspect.ordinal() * 31 + width) * 31 + height) * 31 + (stretch ? 1 : 0);
    }

    @Override
    public String toString() {
        return aspect.id + " " + width + "x" + height + (stretch ? " stretch" : " fit");
    }
}
