package com.leafmace;

import com.mojang.blaze3d.platform.InputConstants;

public enum Feature {
    EASY_SPEAR("EasySpear", true),
    PEARL_CATCH("Pearl Catch", true),
    PEARL_V2("Pearl Catch V2", false),
    STUN_SLAM("Auto Stun Slam", false),
    AUTO_MACE("Auto Mace", false),
    SPEAR_DIVE("Spear Dive", false),
    SPEAR_BOOST("Spear Boost", false),
    AUTO_SWORD("Auto Sword", false),
    AIMBOT("Aimbot", false),
    PREDICTION("Aim Prediction", true),
    FLICK_HIT("Flick Hit Right", false);

    public final String label;
    public boolean enabled;
    public InputConstants.Key key = InputConstants.UNKNOWN;

    static {
        Flick.register();
        PearlCatchV2.register();
        SpearBoost.register();
    }

    Feature(String label, boolean enabled) {
        this.label = label;
        this.enabled = enabled;
    }
}
