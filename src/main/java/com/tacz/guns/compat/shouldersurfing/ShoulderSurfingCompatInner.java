package com.tacz.guns.compat.shouldersurfing;

import com.github.exopandora.shouldersurfing.api.client.IShoulderSurfing;

public class ShoulderSurfingCompatInner {
    public static boolean showCrosshair() {
        IShoulderSurfing instance = IShoulderSurfing.getInstance();
        return instance.isShoulderSurfing() && !instance.isFreeLooking();
    }
}
