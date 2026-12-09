package com.zomdroid.fragments;

import android.content.Context;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.TextView;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.zomdroid.R;
import com.zomdroid.game.InstanceSettings;
import com.zomdroid.game.RenderGeometry;
import com.zomdroid.game.Resolution;
import com.zomdroid.game.Resolution.Aspect;
import com.zomdroid.game.ScreenSize;

/**
 * The resolution part of the instance settings: pick the picture's shape (the screen's own, 16:9,
 * 21:9, 4:3, 16:10 or a custom size), then one of that shape's sizes, and say whether the picture
 * is stretched over the screen or keeps its proportions. It replaces the old percentage slider.
 *
 * <p>Every choice is written to the {@link InstanceSettings} at once, like the slider was. An
 * instance that has not picked a resolution yet still renders at its old scale; that is shown, and
 * nothing is written until the player picks something.
 *
 * <p>The views are looked up by id inside {@code root} (the {@code settings_resolution_section}
 * block of fragment_settings.xml), so the fragment only has to construct this and call
 * {@link #refresh()} when the settings change behind its back (a preset).
 */
public final class ResolutionSettingsUi {

    private final Context context;
    private final InstanceSettings settings;
    private final LayoutInflater inflater;

    /** The display, landscape: the sizes offered and the summary are worked out against it. */
    private final int screenW, screenH;

    private final ChipGroup aspectGroup;
    private final ChipGroup sizeGroup;
    private final TextView sizeLabel;
    private final View customRow;
    private final TextInputLayout widthLayout, heightLayout;
    private final TextInputEditText widthEdit, heightEdit;
    private final MaterialSwitch stretchSwitch;
    private final TextView summary;

    /** True while the views are being set from the settings, so that does not count as a choice. */
    private boolean updating;
    /** The shape whose sizes are listed (what the aspect chips show). */
    private Aspect shownAspect = Aspect.NATIVE;

    public ResolutionSettingsUi(View root, InstanceSettings settings) {
        this.context = root.getContext();
        this.settings = settings;
        this.inflater = LayoutInflater.from(context);
        int[] screen = ScreenSize.landscape(context);
        this.screenW = screen[0];
        this.screenH = screen[1];

        aspectGroup = root.findViewById(R.id.settings_resolution_aspect_cg);
        sizeGroup = root.findViewById(R.id.settings_resolution_sizes_cg);
        sizeLabel = root.findViewById(R.id.settings_resolution_size_label_tv);
        customRow = root.findViewById(R.id.settings_resolution_custom_row);
        widthLayout = root.findViewById(R.id.settings_resolution_width_til);
        heightLayout = root.findViewById(R.id.settings_resolution_height_til);
        widthEdit = root.findViewById(R.id.settings_resolution_width_et);
        heightEdit = root.findViewById(R.id.settings_resolution_height_et);
        stretchSwitch = root.findViewById(R.id.settings_resolution_stretch_switch);
        summary = root.findViewById(R.id.settings_resolution_summary_tv);

        aspectGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (updating || checkedIds.isEmpty()) return;
            Aspect chosen = aspectForChip(checkedIds.get(0));
            if (chosen != null) onAspectChosen(chosen);
        });
        sizeGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (updating || checkedIds.isEmpty()) return;
            Chip chip = group.findViewById(checkedIds.get(0));
            if (chip == null || !(chip.getTag() instanceof int[])) return;
            int[] size = (int[]) chip.getTag();
            writeResolution(Resolution.of(shownAspect, size[0], size[1], currentStretch()));
            refresh();
        });
        stretchSwitch.setOnCheckedChangeListener((button, checked) -> {
            if (updating) return;
            Resolution current = settings.getResolution();
            if (current == null) return;
            writeResolution(current.withStretch(checked));
            updateSummary();
        });
        TextWatcher customWatcher = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {}
            @Override public void afterTextChanged(Editable s) {
                if (!updating) onCustomEdited();
            }
        };
        widthEdit.addTextChangedListener(customWatcher);
        heightEdit.addTextChangedListener(customWatcher);

        refresh();
    }

    /** Shows what the settings hold now. Writes nothing. */
    public void refresh() {
        updating = true;
        try {
            Resolution res = settings.getResolution();
            // An instance on the old scale keeps the screen's own shape, which is what a scale does.
            shownAspect = res != null ? res.aspect : Aspect.NATIVE;
            aspectGroup.check(chipFor(shownAspect));
            rebuildSizes(res);

            stretchSwitch.setEnabled(res != null);
            stretchSwitch.setChecked(res != null && res.stretch);

            if (shownAspect == Aspect.CUSTOM) {
                setTextIfDifferent(widthEdit, String.valueOf(res.width));
                setTextIfDifferent(heightEdit, String.valueOf(res.height));
                widthLayout.setError(null);
                heightLayout.setError(null);
            }
            updateSummary();
        } finally {
            updating = false;
        }
    }

    // ---- choices ----

    private void onAspectChosen(Aspect aspect) {
        // Keep roughly the same amount of detail when the shape changes: the size of the new shape
        // whose height is nearest to what is rendered now.
        Resolution current = settings.getResolution();
        RenderGeometry now = RenderGeometry.compute(screenW, screenH, current, settings.getRenderScale());
        boolean stretch = currentStretch();
        Resolution next;
        if (aspect == Aspect.CUSTOM) {
            next = Resolution.of(Aspect.CUSTOM, now.bufWidth, now.bufHeight, stretch);
        } else if (aspect == Aspect.NATIVE) {
            next = Resolution.nativeShape(nearestNativeHeight(now.bufHeight), stretch);
        } else {
            int[] best = null;
            for (int[] size : Resolution.presetsFor(aspect)) {
                if (best == null || Math.abs(size[1] - now.bufHeight) < Math.abs(best[1] - now.bufHeight)) {
                    best = size;
                }
            }
            next = Resolution.of(aspect, best[0], best[1], stretch);
        }
        writeResolution(next);
        refresh();
    }

    private void onCustomEdited() {
        Integer w = parseInRange(widthEdit, Resolution.MIN_WIDTH);
        Integer h = parseInRange(heightEdit, Resolution.MIN_HEIGHT);
        widthLayout.setError(w == null ? rangeError(Resolution.MIN_WIDTH) : null);
        heightLayout.setError(h == null ? rangeError(Resolution.MIN_HEIGHT) : null);
        if (w == null || h == null) return;   // nothing is written until both are valid
        writeResolution(Resolution.of(Aspect.CUSTOM, w, h, currentStretch()));
        updating = true;
        try {
            stretchSwitch.setEnabled(true);
            updateSummary();
        } finally {
            updating = false;
        }
    }

    private void writeResolution(Resolution resolution) {
        settings.setResolution(resolution);
    }

    private boolean currentStretch() {
        Resolution current = settings.getResolution();
        return current != null && current.stretch;
    }

    // ---- views ----

    /** Lists the sizes of the shown shape and checks the one the settings hold, if any. */
    private void rebuildSizes(Resolution res) {
        sizeGroup.removeAllViews();
        boolean custom = shownAspect == Aspect.CUSTOM;
        customRow.setVisibility(custom ? View.VISIBLE : View.GONE);
        sizeGroup.setVisibility(custom ? View.GONE : View.VISIBLE);
        sizeLabel.setVisibility(custom ? View.GONE : View.VISIBLE);
        if (custom) return;

        if (shownAspect == Aspect.NATIVE) {
            // The screen's own shape: smaller heights below the screen's, then the screen itself.
            for (int h : Resolution.nativeHeightsFor(screenH)) {
                int w = RenderGeometry.compute(screenW, screenH, Resolution.nativeShape(h, false), 1f).bufWidth;
                addSizeChip(Resolution.sizeLabel(w, h), 0, h, res != null && res.aspect == Aspect.NATIVE && res.height == h);
            }
            addSizeChip(context.getString(R.string.settings_resolution_full, Resolution.sizeLabel(screenW, screenH)),
                    0, 0, res != null && res.aspect == Aspect.NATIVE && res.height == 0);
        } else {
            for (int[] size : Resolution.presetsFor(shownAspect)) {
                addSizeChip(Resolution.sizeLabel(size[0], size[1]), size[0], size[1],
                        res != null && res.aspect == shownAspect && res.width == size[0] && res.height == size[1]);
            }
        }
    }

    private void addSizeChip(String text, int width, int height, boolean checked) {
        Chip chip = (Chip) inflater.inflate(R.layout.item_resolution_chip, sizeGroup, false);
        chip.setId(View.generateViewId());
        chip.setText(text);
        chip.setTag(new int[] {width, height});
        sizeGroup.addView(chip);
        if (checked) sizeGroup.check(chip.getId());
    }

    private void updateSummary() {
        Resolution res = settings.getResolution();
        RenderGeometry g = RenderGeometry.compute(screenW, screenH, res, settings.getRenderScale());
        String buffer = Resolution.describe(g.bufWidth, g.bufHeight);
        StringBuilder text = new StringBuilder();
        if (res == null) {
            text.append(context.getString(R.string.settings_resolution_summary_legacy,
                    Math.round(settings.getRenderScale() * 100), buffer));
        } else if (g.hasBars(screenW, screenH)) {
            text.append(context.getString(R.string.settings_resolution_summary_bars, buffer,
                    Resolution.describe(g.viewWidth, g.viewHeight)));
        } else {
            text.append(context.getString(R.string.settings_resolution_summary, buffer));
        }
        if (g.bufWidth > screenW || g.bufHeight > screenH) {
            text.append(' ').append(context.getString(R.string.settings_resolution_oversize));
        }
        summary.setText(text);
    }

    // ---- helpers ----

    private int nearestNativeHeight(int target) {
        int best = 0;   // 0 is the full screen
        int bestDistance = Math.abs(screenH - target);
        for (int h : Resolution.nativeHeightsFor(screenH)) {
            int distance = Math.abs(h - target);
            if (distance < bestDistance) {
                best = h;
                bestDistance = distance;
            }
        }
        return best;
    }

    private String rangeError(int min) {
        return context.getString(R.string.settings_resolution_custom_range, min, Resolution.MAX_SIDE);
    }

    /** The number in a field if it is within [min, MAX_SIDE], else null. */
    private static Integer parseInRange(TextInputEditText edit, int min) {
        CharSequence text = edit.getText();
        if (text == null || text.length() == 0) return null;
        try {
            int value = Integer.parseInt(text.toString().trim());
            return value >= min && value <= Resolution.MAX_SIDE ? value : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static void setTextIfDifferent(TextInputEditText edit, String value) {
        CharSequence now = edit.getText();
        if (now == null || !value.contentEquals(now)) edit.setText(value);
    }

    private int chipFor(Aspect aspect) {
        switch (aspect) {
            case R16_9: return R.id.settings_aspect_16_9_chip;
            case R21_9: return R.id.settings_aspect_21_9_chip;
            case R4_3: return R.id.settings_aspect_4_3_chip;
            case R16_10: return R.id.settings_aspect_16_10_chip;
            case CUSTOM: return R.id.settings_aspect_custom_chip;
            default: return R.id.settings_aspect_native_chip;
        }
    }

    private Aspect aspectForChip(int chipId) {
        if (chipId == R.id.settings_aspect_native_chip) return Aspect.NATIVE;
        if (chipId == R.id.settings_aspect_16_9_chip) return Aspect.R16_9;
        if (chipId == R.id.settings_aspect_21_9_chip) return Aspect.R21_9;
        if (chipId == R.id.settings_aspect_4_3_chip) return Aspect.R4_3;
        if (chipId == R.id.settings_aspect_16_10_chip) return Aspect.R16_10;
        if (chipId == R.id.settings_aspect_custom_chip) return Aspect.CUSTOM;
        return null;
    }
}
