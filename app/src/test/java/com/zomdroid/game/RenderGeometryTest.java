package com.zomdroid.game;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RenderGeometryTest {

    // A typical 20:9 phone held in landscape.
    private static final int W = 2400, H = 1080;

    @Test
    public void noResolutionKeepsTheOldScaleBehaviour() {
        RenderGeometry g = RenderGeometry.compute(W, H, null, 0.65f);
        assertEquals(1560, g.bufWidth);
        assertEquals(702, g.bufHeight);
        assertEquals(W, g.viewWidth);
        assertEquals(H, g.viewHeight);
        assertEquals(0, g.viewLeft);
        assertEquals(0, g.viewTop);
        assertEquals(0.65f, g.scaleX, 0.001f);
        assertEquals(0.65f, g.scaleY, 0.001f);
        assertFalse(g.hasBars(W, H));
    }

    @Test
    public void sixteenNineIsPillarboxedOnATwentyNinePhone() {
        Resolution r = Resolution.of(Resolution.Aspect.R16_9, 1280, 720, false);
        RenderGeometry g = RenderGeometry.compute(W, H, r, 1f);
        assertEquals(1280, g.bufWidth);
        assertEquals(720, g.bufHeight);
        assertEquals(1920, g.viewWidth);
        assertEquals(1080, g.viewHeight);
        assertEquals(240, g.viewLeft);
        assertEquals(0, g.viewTop);
        // Proportions are kept: the same factor on both axes.
        assertEquals(g.scaleX, g.scaleY, 0.0001f);
        assertTrue(g.hasBars(W, H));
        // The surface's left edge is buffer 0 and its right edge is the buffer's width.
        assertEquals(0f, g.bufferX(240), 0.01f);
        assertEquals(1280f, g.bufferX(2160), 0.01f);
        assertEquals(360f, g.bufferY(540), 0.01f);
    }

    @Test
    public void fourThreeIsPillarboxedNarrowerStill() {
        Resolution r = Resolution.of(Resolution.Aspect.R4_3, 1024, 768, false);
        RenderGeometry g = RenderGeometry.compute(W, H, r, 1f);
        assertEquals(1440, g.viewWidth);
        assertEquals(1080, g.viewHeight);
        assertEquals(480, g.viewLeft);
        assertEquals(1024f, g.bufferX(480 + 1440), 0.01f);
    }

    @Test
    public void ultrawideIsLetterboxedOnASixteenNineScreen() {
        Resolution r = Resolution.of(Resolution.Aspect.R21_9, 2560, 1080, false);
        RenderGeometry g = RenderGeometry.compute(1920, 1080, r, 1f);
        assertEquals(1920, g.viewWidth);
        assertEquals(810, g.viewHeight);
        assertEquals(0, g.viewLeft);
        assertEquals(135, g.viewTop);
        assertEquals(g.scaleX, g.scaleY, 0.0001f);
        assertEquals(0f, g.bufferY(135), 0.01f);
        assertEquals(1080f, g.bufferY(135 + 810), 0.01f);
    }

    @Test
    public void stretchFillsTheScreenWithPerAxisFactors() {
        Resolution r = Resolution.of(Resolution.Aspect.R16_9, 1280, 720, true);
        RenderGeometry g = RenderGeometry.compute(W, H, r, 1f);
        assertEquals(W, g.viewWidth);
        assertEquals(H, g.viewHeight);
        assertEquals(0, g.viewLeft);
        assertEquals(1280f / W, g.scaleX, 0.0001f);
        assertEquals(720f / H, g.scaleY, 0.0001f);
        assertFalse(g.hasBars(W, H));
        assertEquals(1280f, g.bufferX(W), 0.01f);
        assertEquals(720f, g.bufferY(H), 0.01f);
    }

    @Test
    public void nativeShapeFollowsTheScreenAspect() {
        Resolution r = Resolution.nativeShape(720, false);
        RenderGeometry g = RenderGeometry.compute(W, H, r, 1f);
        assertEquals(720, g.bufHeight);
        assertEquals(1600, g.bufWidth);   // 720 * 2400 / 1080
        assertEquals(W, g.viewWidth);     // same shape as the screen: no bars
        assertEquals(H, g.viewHeight);
        assertEquals(0, g.viewLeft);
    }

    @Test
    public void nativeFullScreenAndOversizedHeightsAreCappedAtTheScreen() {
        RenderGeometry full = RenderGeometry.compute(W, H, Resolution.nativeShape(0, false), 1f);
        assertEquals(W, full.bufWidth);
        assertEquals(H, full.bufHeight);
        RenderGeometry big = RenderGeometry.compute(W, H, Resolution.nativeShape(2000, false), 1f);
        assertEquals(W, big.bufWidth);
        assertEquals(H, big.bufHeight);
    }

    @Test
    public void bufferNeverExceedsTheTextureLimitOrDropsToZero() {
        Resolution huge = Resolution.of(Resolution.Aspect.CUSTOM, 99999, 99999, true);
        RenderGeometry g = RenderGeometry.compute(W, H, huge, 1f);
        assertEquals(Resolution.MAX_SIDE, g.bufWidth);
        assertEquals(Resolution.MAX_SIDE, g.bufHeight);
        RenderGeometry tiny = RenderGeometry.compute(0, 0, null, 0.1f);
        assertTrue(tiny.bufWidth >= 1 && tiny.bufHeight >= 1);
        assertTrue(tiny.viewWidth >= 1 && tiny.viewHeight >= 1);
    }

    @Test
    public void aSurfaceTallerThanItIsWideGetsBarsAboveAndBelow() {
        Resolution r = Resolution.of(Resolution.Aspect.R16_9, 1280, 720, false);
        RenderGeometry g = RenderGeometry.compute(1000, 1000, r, 1f);
        assertEquals(1000, g.viewWidth);
        assertEquals(563, g.viewHeight);   // round(1000 * 720 / 1280)
        assertEquals(0, g.viewLeft);
        assertEquals(218, g.viewTop);      // (1000 - 563) / 2
    }

    @Test
    public void presetListsKeepTheirRatio() {
        assertRatio(Resolution.Aspect.R16_9, 16.0 / 9, 0.01);
        assertRatio(Resolution.Aspect.R4_3, 4.0 / 3, 0.01);
        assertRatio(Resolution.Aspect.R16_10, 16.0 / 10, 0.01);
        // Ultrawide is sold as 21:9 although the panels are 7:3 or 64:27.
        assertRatio(Resolution.Aspect.R21_9, 21.0 / 9, 0.04);
        assertEquals(0, Resolution.presetsFor(Resolution.Aspect.NATIVE).length);
        assertEquals(0, Resolution.presetsFor(Resolution.Aspect.CUSTOM).length);
    }

    private static void assertRatio(Resolution.Aspect a, double expected, double tolerance) {
        int[][] sizes = Resolution.presetsFor(a);
        assertTrue(sizes.length > 0);
        for (int[] s : sizes) {
            assertEquals(a.id + " " + s[0] + "x" + s[1], expected, (double) s[0] / s[1],
                    tolerance * expected);
        }
    }

    @Test
    public void nativeHeightsStayBelowTheScreen() {
        assertArrayEquals(new int[] {360, 480, 540, 720, 900}, Resolution.nativeHeightsFor(1080));
        assertArrayEquals(new int[] {360, 480, 540}, Resolution.nativeHeightsFor(720));
        assertArrayEquals(new int[] {}, Resolution.nativeHeightsFor(300));
    }

    @Test
    public void valuesAreClampedAndLabelled() {
        Resolution r = Resolution.of(Resolution.Aspect.CUSTOM, 10, 10, false);
        assertEquals(Resolution.MIN_WIDTH, r.width);
        assertEquals(Resolution.MIN_HEIGHT, r.height);
        assertEquals("16:9", Resolution.ratioLabel(1280, 720));
        assertEquals("4:3", Resolution.ratioLabel(1024, 768));
        assertEquals("", Resolution.ratioLabel(0, 720));
        assertEquals("64:27", Resolution.ratioLabel(2560, 1080));
        assertEquals("20:9", Resolution.ratioLabel(2400, 1080));
        assertEquals("2.13:1", Resolution.ratioLabel(2297, 1080));
        assertEquals("1560\u00d7702 (20:9)", Resolution.describe(1560, 702));
        assertEquals("1280×720", Resolution.sizeLabel(1280, 720));
    }

    @Test
    public void aspectIdsRoundTrip() {
        for (Resolution.Aspect a : Resolution.Aspect.values()) {
            assertEquals(a, Resolution.Aspect.fromId(a.id));
        }
        assertNull(Resolution.Aspect.fromId(""));
        assertNull(Resolution.Aspect.fromId(null));
        assertNull(Resolution.Aspect.fromId("5:4"));
    }

    @Test
    public void withStretchOnlyChangesTheFlag() {
        Resolution a = Resolution.of(Resolution.Aspect.R4_3, 1024, 768, false);
        Resolution b = a.withStretch(true);
        assertTrue(b.stretch);
        assertEquals(a.width, b.width);
        assertEquals(a.height, b.height);
        assertEquals(a.aspect, b.aspect);
        assertEquals(a, b.withStretch(false));
    }
}
