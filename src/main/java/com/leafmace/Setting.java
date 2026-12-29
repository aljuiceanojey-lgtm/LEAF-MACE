package com.leafmace;

public enum Setting {
    FPS("FPS Display", false),
    COORDS("Coordinates", false),
    HIT_FLOW("Hit Flow", true),
    MACE_BURST("Mace Burst", true),
    NIGHT_VISION("Night Vision", false),
    BLACK_HOLE("Black Hole Sky", false),
    SOUNDS("Menu Sounds", true);

    public final String label;
    public boolean on;

    Setting(String label, boolean on) {
        this.label = label;
        this.on = on;
    }
}
