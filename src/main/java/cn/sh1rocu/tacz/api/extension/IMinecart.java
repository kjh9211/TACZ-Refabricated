package cn.sh1rocu.tacz.api.extension;

import net.minecraft.world.entity.vehicle.minecart.Minecart;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;

public interface IMinecart {
    default boolean tacz$canBeRidden() {
        return this instanceof Minecart;
    }
}
