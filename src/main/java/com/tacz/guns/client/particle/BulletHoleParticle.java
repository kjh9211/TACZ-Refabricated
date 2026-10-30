package com.tacz.guns.client.particle;

import net.minecraft.util.RandomSource;
import net.minecraft.util.ARGB;
import net.minecraft.client.renderer.state.level.QuadParticleRenderState;
import net.minecraft.client.renderer.block.BlockStateModelSet;
import com.tacz.guns.api.TimelessAPI;
import com.tacz.guns.config.client.RenderConfig;
import com.tacz.guns.init.ModBlocks;
import com.tacz.guns.particles.BulletHoleOption;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.ParticleProvider;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.NotNull;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Author: Forked from MrCrayfish, continued by Timeless devs
 */
public class BulletHoleParticle extends SingleQuadParticle {
    private final Direction direction;
    private final BlockPos pos;
    private int uOffset;
    private int vOffset;
    private float textureDensity;
    private boolean validAttachment = true;

    public BulletHoleParticle(ClientLevel world, double x, double y, double z, Direction direction, BlockPos pos, String ammoId, String gunId, String gunDisplayId, boolean incendiary) {
        super(world, x, y, z, getSprite(pos));
        this.setSprite(this.sprite);
        this.direction = direction;
        this.pos = pos;
        this.lifetime = this.getLifetimeFromConfig(world);
        this.hasPhysics = false;
        this.gravity = 0.0F;
        this.quadSize = 0.05F;

        BlockState state = world.getBlockState(pos);
        if (state.is(ModBlocks.TARGET) || shouldRemove() || !isBulletHoleEnabled(ammoId, gunId, gunDisplayId)) {
            this.validAttachment = false;
            this.lifetime = 1;
            this.alpha = 0.0F;
        }
        TimelessAPI.getGunDisplay(Identifier.parse(gunDisplayId), Identifier.parse(gunId)).ifPresent(gunIndex -> {
            float[] gunTracerColor = gunIndex.getTracerColor();
            if (gunTracerColor != null) {
                this.rCol = gunTracerColor[0];
                this.gCol = gunTracerColor[1];
                this.bCol = gunTracerColor[2];
            } else {
                TimelessAPI.getClientAmmoIndex(Identifier.parse(ammoId)).ifPresent(ammoIndex -> {
                    float[] ammoTracerColor = ammoIndex.getTracerColor();
                    this.rCol = ammoTracerColor[0];
                    this.gCol = ammoTracerColor[1];
                    this.bCol = ammoTracerColor[2];
                });
            }
        });
        this.alpha = 0.9F;
    }

    public static boolean isBulletHoleEnabled(String ammoId, String gunId, String gunDisplayId) {
        try {
            var gunDisplay = TimelessAPI.getGunDisplay(Identifier.tryParse(gunDisplayId), Identifier.tryParse(gunId));
            if (gunDisplay.isPresent() && gunDisplay.get().getBulletHoleEnabled() != null) {
                return gunDisplay.get().getBulletHoleEnabled();
            }
            return TimelessAPI.getClientAmmoIndex(Identifier.tryParse(ammoId))
                    .map(ammoIndex -> ammoIndex.isBulletHoleEnabled())
                    .orElse(true);
        } catch (Exception ignored) {
            return true;
        }
    }

    private int getLifetimeFromConfig(ClientLevel world) {
        int configLife = RenderConfig.BULLET_HOLE_PARTICLE_LIFE.get();
        if (configLife <= 1) {
            return configLife;
        }
        return configLife + world.getRandom().nextInt(configLife / 2);
    }

    @Override
    protected void setSprite(TextureAtlasSprite sprite) {
        super.setSprite(sprite);
        this.uOffset = this.random.nextInt(16);
        this.vOffset = this.random.nextInt(16);
        // 材质应该都是方形
        this.textureDensity = (sprite.getU1() - sprite.getU0()) / 16.0F;
    }

    private static TextureAtlasSprite getSprite(BlockPos pos) {
        Minecraft minecraft = Minecraft.getInstance();
        BlockStateModelSet models = minecraft.getModelManager().getBlockStateModelSet();
        Level world = minecraft.level;
        if (world != null) {
            return models.getParticleMaterial(world.getBlockState(pos)).sprite();
        }
        return models.missingModel().particleMaterial().sprite();
    }

    @Override
    protected float getU0() {
        return this.sprite.getU0() + this.uOffset * this.textureDensity;
    }

    @Override
    protected float getV0() {
        return this.sprite.getV0() + this.vOffset * this.textureDensity;
    }

    @Override
    protected float getU1() {
        return this.getU0() + this.textureDensity;
    }

    @Override
    protected float getV1() {
        return this.getV0() + this.textureDensity;
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.validAttachment) {
            this.remove();
            return;
        }
        if (shouldRemove()) {
            this.remove();
        }
    }

    /**
     * 26.3 的粒子先提取为四边形渲染状态再统一绘制；弹孔贴在方块表面，
     * 用朝向旋转加绕 X 轴 90° 把默认面向相机的 XY 平面四边形放到方块表面的 XZ 平面上。
     */
    @Override
    public void extract(QuadParticleRenderState state, Camera camera, float partialTicks) {
        if (!this.validAttachment) {
            return;
        }
        Vec3 view = camera.position();
        float scale = this.getQuadSize(partialTicks);
        Quaternionf rotation = new Quaternionf(this.direction.getRotation()).rotateX((float) (Math.PI / 2));
        // Y 值稍微大一点点，防止 z-fight
        Vector3f lift = new Vector3f(0.0F, 0.01F * scale, 0.0F).rotate(this.direction.getRotation());
        float particleX = (float) (Mth.lerp(partialTicks, this.xo, this.x) - view.x()) + lift.x();
        float particleY = (float) (Mth.lerp(partialTicks, this.yo, this.y) - view.y()) + lift.y();
        float particleZ = (float) (Mth.lerp(partialTicks, this.zo, this.z) - view.z()) + lift.z();

        // 0 - 30 tick 内，从 15 亮度到 0 亮度
        int light = Math.max(15 - this.age / 2, 0);
        int lightColor = LightCoordsUtil.pack(light, light);

        // 颜色，逐渐渐变到 0 0 0，也就是黑色
        float colorPercent = light / 15.0f;
        float red = this.rCol * colorPercent;
        float green = this.gCol * colorPercent;
        float blue = this.bCol * colorPercent;

        // 透明度，逐渐变成 0，也就是透明
        double threshold = RenderConfig.BULLET_HOLE_PARTICLE_FADE_THRESHOLD.get() * this.lifetime;
        float fade = 1.0f - (float) (Math.max(this.age - threshold, 0) / (this.lifetime - threshold));
        float alphaFade = this.alpha * fade;

        state.add(this.getLayer(), particleX, particleY, particleZ, rotation.x, rotation.y, rotation.z, rotation.w, scale,
                this.getU0(), this.getU1(), this.getV0(), this.getV1(), ARGB.colorFromFloat(alphaFade, red, green, blue), lightColor);
    }

    @Override
    protected SingleQuadParticle.Layer getLayer() {
        return SingleQuadParticle.Layer.TRANSLUCENT_TERRAIN;
    }

    private boolean shouldRemove() {
        final BlockState blockState = this.level.getBlockState(this.pos);
        if (blockState.isAir()) {
            return true;
        } else {
            // 阻止弹孔在与方块不构成有效附着时继续渲染
            VoxelShape shape = blockState.getCollisionShape(this.level, this.pos);
            if (shape.isEmpty()) {
                return true;
            }
            AABB baseBlockBoundingBox = shape.bounds();
            AABB blockBoundingBox = baseBlockBoundingBox.move(this.pos);
            boolean intersects = blockBoundingBox.intersects(
                    this.x - 0.1, this.y - 0.1, this.z - 0.1,
                    this.x + 0.1, this.y + 0.1, this.z + 0.1);
            return !intersects;
        }
    }

    @Environment(EnvType.CLIENT)
    public static class Provider implements ParticleProvider<BulletHoleOption> {
        public Provider() {
        }

        @Override
        public BulletHoleParticle createParticle(@NotNull BulletHoleOption option, @NotNull ClientLevel world, double x, double y, double z, double pXSpeed, double pYSpeed, double pZSpeed, RandomSource random) {
            BulletHoleParticle particle = new BulletHoleParticle(world, x, y, z, option.getDirection(), option.getPos(), option.getAmmoId(), option.getGunId(), option.getGunDisplayId(), option.isIncendiary());
            return particle;
        }
    }

}
