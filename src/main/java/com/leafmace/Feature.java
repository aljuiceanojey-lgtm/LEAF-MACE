package com.leafmace;

import com.mojang.blaze3d.platform.InputConstants;

/** Add a new line here and it appears in the Combo tab and gets saved. */
public enum Feature {
    EASY_SPEAR("EasySpear", true),
    PEARL_CATCH("Pearl Catch", true),
    STUN_SLAM("Auto Stun Slam", false),
    AUTO_MACE("Auto Mace", false),
    SPEAR_OPENER("Spear Opener", false);

    public final String label;
    public boolean enabled;
    public InputConstants.Key key = InputConstants.UNKNOWN;

    Feature(String label, boolean enabled) {
        this.label = label;
        this.enabled = enabled;
    }
}
