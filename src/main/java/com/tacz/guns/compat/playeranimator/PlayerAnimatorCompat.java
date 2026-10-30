package com.tacz.guns.compat.playeranimator;

import com.tacz.guns.GunMod;
import com.tacz.guns.api.item.IGun;
import com.tacz.guns.client.resource.GunDisplayInstance;
import net.fabricmc.fabric.api.resource.IdentifiableResourceReloadListener;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;

import java.io.File;
import java.util.function.Consumer;
import java.util.zip.ZipFile;

/**
 * TODO(26.3): KosmX playerAnimator 已停更，animation 子包暂不参与编译，等迁移到 Player Animation Library。
 * 在此之前保留对外接口，全部按“未安装”处理。
 */
public class PlayerAnimatorCompat {
    public static Identifier LOWER_ANIMATION = Identifier.fromNamespaceAndPath(GunMod.MOD_ID, "lower_animation");
    public static Identifier LOOP_UPPER_ANIMATION = Identifier.fromNamespaceAndPath(GunMod.MOD_ID, "loop_upper_animation");
    public static Identifier ONCE_UPPER_ANIMATION = Identifier.fromNamespaceAndPath(GunMod.MOD_ID, "once_upper_animation");
    public static Identifier ROTATION_ANIMATION = Identifier.fromNamespaceAndPath(GunMod.MOD_ID, "rotation");

    public static void init() {
    }

    public static boolean loadAnimationFromZip(ZipFile zipFile, String zipPath) {
        return false;
    }

    public static void loadAnimationFromFile(File file) {
    }

    public static void clearAllAnimationCache() {
    }

    public static boolean hasPlayerAnimator3rd(LivingEntity livingEntity, GunDisplayInstance display) {
        return false;
    }

    public static boolean canPlayAnimation(LivingEntity entity) {
        return IGun.getIGunOrNull(entity.getMainHandItem()) != null
                && entity.getPose() != Pose.SLEEPING && !entity.onClimbable()
                && !entity.isSwimming() && entity.getPose() != Pose.FALL_FLYING;
    }

    public static void stopAllAnimation(LivingEntity livingEntity) {
    }

    public static void stopAllAnimation(LivingEntity livingEntity, int fadeTime) {
    }

    public static void playAnimation(LivingEntity livingEntity, GunDisplayInstance display, float limbSwingAmount) {
    }

    public static boolean isInstalled() {
        return false;
    }

    public static Runnable captureModelState(PlayerModel model) {
        return () -> {
        };
    }

    public static void registerReloadListener(Consumer<IdentifiableResourceReloadListener> register) {
    }
}
