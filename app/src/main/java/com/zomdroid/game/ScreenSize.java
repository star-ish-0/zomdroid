package com.zomdroid.game;

import android.content.Context;
import android.graphics.Rect;
import android.view.WindowManager;

/** The size of the device's display, the base every render resolution is measured against. */
public final class ScreenSize {
    private ScreenSize() {}

    /**
     * The whole display in landscape, {width, height} with width the longer side: the game is
     * always landscape and runs full screen, so system bars do not take anything off it. The
     * maximum window metrics are the display itself, unlike {@code DisplayMetrics} of a context,
     * which leaves out the bars while they are showing, as they are in the settings screen.
     */
    public static int[] landscape(Context context) {
        WindowManager wm = context.getSystemService(WindowManager.class);
        Rect bounds = wm.getMaximumWindowMetrics().getBounds();
        return new int[] {Math.max(bounds.width(), bounds.height()),
                Math.min(bounds.width(), bounds.height())};
    }
}
