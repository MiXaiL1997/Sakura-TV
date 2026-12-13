package com.sakuratv.launcher;

import android.content.SharedPreferences;
import android.graphics.Color;

final class LauncherAppearance {
    static final int SOLID_BACKGROUND = 0xff101622;

    private static final String WALLPAPER = "appearance_wallpaper";
    private static final String DIMMING = "appearance_dimming";
    private static final String AUTOMATIC = "appearance_automatic_accent";
    private static final String MANUAL_ACCENT = "appearance_manual_accent";

    enum Accent {
        PINK(R.string.accent_pink, 0xffffc8d9),
        ICE_BLUE(R.string.accent_ice_blue, 0xffb6d7ff),
        AMBER(R.string.accent_amber, 0xffffd09b),
        MINT(R.string.accent_mint, 0xffa4eed1);

        final int label;
        final int color;
        private final float hue;

        Accent(int label, int color) {
            this.label = label;
            this.color = color;
            float[] components = new float[3];
            Color.colorToHSV(color, components);
            hue = components[0];
        }

        int tint(int original) {
            if (this == PINK || Color.alpha(original) == 0) return original;
            float[] components = new float[3];
            Color.colorToHSV(original, components);
            components[0] = hue;
            return Color.HSVToColor(Color.alpha(original), components);
        }
    }

    enum Wallpaper {
        SAKURA(R.string.wallpaper_sakura, R.drawable.sakura_wallpaper, Accent.PINK),
        ALPINE_LAKE(R.string.wallpaper_alpine_lake, R.drawable.wallpaper_alpine_lake, Accent.ICE_BLUE),
        SAND_DUNES(R.string.wallpaper_sand_dunes, R.drawable.wallpaper_sand_dunes, Accent.AMBER),
        NORTHERN_LIGHTS(R.string.wallpaper_northern_lights, R.drawable.wallpaper_northern_lights, Accent.MINT),
        SOLID(R.string.wallpaper_solid, 0, Accent.PINK);

        final int label;
        final int drawable;
        final Accent accent;

        Wallpaper(int label, int drawable, Accent accent) {
            this.label = label;
            this.drawable = drawable;
            this.accent = accent;
        }
    }

    enum Dimming {
        WEAK(R.string.dimming_weak, R.drawable.menu_dimming, 0x160a1220, 0x040a1220, 0x500b101b),
        STANDARD(R.string.dimming_standard, R.drawable.menu_dimming_half, 0x220a1220, 0x080a1220, 0x980b101b),
        STRONG(R.string.dimming_strong, R.drawable.menu_dimming_moon, 0x660a1220, 0x400a1220, 0xc80b101b);

        final int label;
        final int icon;
        final int[] colors;

        Dimming(int label, int icon, int... colors) {
            this.label = label;
            this.icon = icon;
            this.colors = colors;
        }
    }

    private final SharedPreferences preferences;
    private Wallpaper wallpaper;
    private Dimming dimming;
    private Accent manualAccent;
    private boolean automatic;

    LauncherAppearance(SharedPreferences preferences) {
        this.preferences = preferences;
        wallpaper = readOption(WALLPAPER, Wallpaper.SAKURA);
        dimming = readOption(DIMMING, Dimming.STANDARD);
        manualAccent = readOption(MANUAL_ACCENT, wallpaper.accent);
        automatic = preferences.getBoolean(AUTOMATIC, true);
    }

    Wallpaper wallpaper() {
        return wallpaper;
    }

    Dimming dimming() {
        return dimming;
    }

    boolean automatic() {
        return automatic;
    }

    Accent accent() {
        return automatic ? wallpaper.accent : manualAccent;
    }

    void setWallpaper(Wallpaper value) {
        wallpaper = value;
        preferences.edit().putString(WALLPAPER, value.name()).apply();
    }

    void setDimming(Dimming value) {
        dimming = value;
        preferences.edit().putString(DIMMING, value.name()).apply();
    }

    void setAutomatic(boolean value) {
        automatic = value;
        SharedPreferences.Editor change = preferences.edit().putBoolean(AUTOMATIC, value);
        if (!value && !preferences.contains(MANUAL_ACCENT)) {
            manualAccent = wallpaper.accent;
            change.putString(MANUAL_ACCENT, manualAccent.name());
        }
        change.apply();
    }

    void setManualAccent(Accent value) {
        manualAccent = value;
        preferences.edit().putString(MANUAL_ACCENT, value.name()).apply();
    }

    private <T extends Enum<T>> T readOption(String key, T defaultValue) {
        try {
            String value = preferences.getString(key, defaultValue.name());
            return Enum.valueOf(defaultValue.getDeclaringClass(), value);
        } catch (IllegalArgumentException | ClassCastException ignored) {
            return defaultValue;
        }
    }
}
