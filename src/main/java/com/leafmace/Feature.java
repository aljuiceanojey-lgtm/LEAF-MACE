package com.leafmace;

import com.mojang.blaze3d.platform.InputConstants;

public enum Feature {
    EASY_SPEAR("EasySpear", true),
    PEARL_CATCH("Pearl Catch", true),
    STUN_SLAM("Auto Stun Slam", false),
    AUTO_MACE("Auto Mace", false),
    SPEAR_OPENER("Spear Opener", false),
    AIMBOT("Aimbot", false);

    public final String label;
    public boolean enabled;
    public InputConstants.Key key = InputConstants.UNKNOWN;

    Feature(String label, boolean enabled) {
        this.label = label;
        this.enabled = enabled;
    }
}
