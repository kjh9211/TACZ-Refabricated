package cn.sh1rocu.tacz.client;

import net.minecraft.client.Minecraft;
import cn.sh1rocu.simplebedrockmodel.api.event.RenderFrameEvent;
import cn.sh1rocu.simplebedrockmodel.api.event.ViewportEvent;
import cn.sh1rocu.tacz.api.event.*;
import cn.sh1rocu.tacz.api.extension.IItem;
import cn.sh1rocu.tacz.client.render.LegacyItemModel;
import com.tacz.guns.client.renderer.item.AmmoStatueProperty;
import com.tacz.guns.api.client.event.BeforeRenderHandEvent;
import com.tacz.guns.api.client.event.RenderItemInHandBobEvent;
import com.tacz.guns.api.client.event.SwapItemWithOffHand;
import com.tacz.guns.api.event.common.EntityHurtByGunEvent;
import com.tacz.guns.api.event.common.EntityKillByGunEvent;
import com.tacz.guns.api.event.common.GunFireEvent;
import com.tacz.guns.client.animation.screen.RefitTransform;
import com.tacz.guns.client.event.*;
import com.tacz.guns.client.gui.overlay.DisplayCaseLockHintOverlay;
import com.tacz.guns.client.init.*;
import com.tacz.guns.client.input.AimKey;
import com.tacz.guns.client.input.GunInputHandler;
import com.tacz.guns.client.input.ReloadKey;
import com.tacz.guns.client.input.ShootKey;
import com.tacz.guns.client.renderer.item.ScreenItemVboContext;
import com.tacz.guns.client.renderer.scope.ScopeThermalRenderer;
import com.tacz.guns.client.sound.SoundPlayManager;
import com.tacz.guns.init.CommonRegistry;
import com.tacz.guns.network.NetworkHandler;
import com.tacz.guns.network.message.handshake.SyncedEntityDataMappingS2CPacket;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.networking.v1.ClientConfigurationNetworking;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.event.Event;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.phys.BlockHitResult;

import static cn.sh1rocu.tacz.TaCZFabric.*;

public class TaCZFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        ClientConfigurationNetworking.registerGlobalReceiver(SyncedEntityDataMappingS2CPacket.TYPE, SyncedEntityDataMappingS2CPacket::handle);
        NetworkHandler.registerClientReceivers();

        ClientSetupEvent.init();
        ModContainerScreen.registerScreens();
        ModEntitiesRender.registerEntityRenderers();
        ParticleFactories.registerParticles();
        // 26.3 物品渲染由 assets/tacz/items/*.json 声明；动态渲染器经 tacz:legacy_renderer 模型类型调用
        LegacyItemModel.registerType();
        AmmoStatueProperty.register();
        BuiltInRegistries.ITEM.stream().filter(item -> item instanceof IItem).forEach(clientEx ->
                LegacyItemModel.register(clientEx, ((IItem) clientEx).getCustomRenderer()));
        GunPegboardColors.blockColors();

        subscribeEvents();
    }

    private void subscribeEvents() {
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> CommonRegistry.onLoadComplete());

        RenderFrameEvent.EVENT.register(RefitTransform::tickInterpolation);

        ViewportEvent.CAMERA.register(CameraSetupEvent::applyLevelCameraAnimation);
        BeforeRenderHandEvent.CALLBACK.register(CameraSetupEvent::applyItemInHandCameraAnimation);
        ViewportEvent.FOV.register(CameraSetupEvent::applyScopeMagnification);
        ViewportEvent.FOV.register(CameraSetupEvent::applyGunModelFovModifying);
        GunFireEvent.CALLBACK.register(CameraSetupEvent::initialCameraRecoil);
        ViewportEvent.CAMERA.register(CameraSetupEvent::applyCameraRecoil);
        ComputeFovModifierEvent.CALLBACK.register(CameraSetupEvent::onComputeMovementFov);

        EntityHurtByGunEvent.POST.register(ClientHitMark::onEntityHurt);
        EntityKillByGunEvent.CALLBACK.register(ClientHitMark::onEntityKill);

        InputEvent.InteractionKeyMappingTriggered.EVENT.register(ClientPreventGunClick::onClickInput);

        ClientPlayConnectionEvents.JOIN.register(CommonNetworkCacheEvent::onClientPlayerLoggingIn);

        // RenderHandEvent.EVENT.register(FirstPersonRenderEvent::onRenderHand);

        RenderItemInHandBobEvent.VIEW.register(FirstPersonRenderGunEvent::cancelItemInHandViewBobbing);
        GunFireEvent.CALLBACK.register(FirstPersonRenderGunEvent::onGunFire);

        ClientTickEvents.START_CLIENT_TICK.register(client -> InventoryEvent.onPlayerChangeSelect(client, false));
        ClientTickEvents.END_CLIENT_TICK.register(client -> InventoryEvent.onPlayerChangeSelect(client, true));
        SwapItemWithOffHand.CALLBACK.register(InventoryEvent::onPlayerSwapMainHand);
        ClientPlayConnectionEvents.DISCONNECT.register(InventoryEvent::onPlayerLoggedOut);

        PlayerEvent.LOGGED_IN.register(PlayerEnterWorld::onPlayerEnterWorld);

        EntityHurtByGunEvent.POST.register(PlayerHurtByGunEvent::onPlayerHurtByGun);

        ClientPlayerNetworkEvent.CLONE.register(RefreshClonePlayerDataEvent::onClientPlayerClone);
        ClientTickEvents.START_CLIENT_TICK.register(RefreshClonePlayerDataEvent::onClientTick);

        TextureStitchEvent.POST.register(ReloadResourceEvent::onTextureStitchEventPost);

        RenderFrameEvent.EVENT.register(RenderCrosshairEvent::onRenderTick);

        LevelRenderEvents.COLLECT_SUBMITS.register(RenderHeadShotAABB::onCollectSubmits);

        ClientTickEvents.START_CLIENT_TICK.register(TickAnimationEvent::tickAnimation);
        ClientTickEvents.END_CLIENT_TICK.register(TickAnimationEvent::tickAnimation);
        RenderFrameEvent.EVENT.register(TickAnimationEvent::tickAnimation);

        ItemTooltipCallback.EVENT.register(TooltipEvent::onTooltip);

        ClientTickEvents.END_CLIENT_TICK.register(AimKey::cancelAim);
        ClientTickEvents.START_CLIENT_TICK.register(AimKey::onAimHoldingPreInput);
        ClientTickEvents.END_CLIENT_TICK.register(AimKey::onAimHoldingPreInput);

        PlayerTickEvent.START.register(ReloadKey::autoReload);

        ClientTickEvents.START_CLIENT_TICK.register(mc -> ShootKey.autoShoot(mc, false));
        ClientTickEvents.END_CLIENT_TICK.register(mc -> ShootKey.autoShoot(mc, true));

        InputEvent.Key.EVENT.register(GunInputHandler::onKeyPress);
        InputEvent.MouseButton.Post.EVENT.register(GunInputHandler::onMousePress);
        InputEvent.MouseButton.Pre.EVENT.register(GunInputHandler::onMousePressPre);

        ClientTickEvents.END_CLIENT_TICK.register(SoundPlayManager::onClientTick);

        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((ctx, outline) -> {
            if (Minecraft.getInstance().hitResult instanceof BlockHitResult blockHitResult) {
                return GunPegboardHighlightEvent.onRenderBlockHighlight(ctx, blockHitResult);
            }
            return true;
        });

        ClientTickEvents.END_CLIENT_TICK.register(DisplayCaseLockHintOverlay::onClientTick);


        ClientPlayConnectionEvents.DISCONNECT.addPhaseOrdering(HIGHEST, HIGH);
        ClientPlayConnectionEvents.DISCONNECT.addPhaseOrdering(HIGH, Event.DEFAULT_PHASE);
        ClientPlayConnectionEvents.DISCONNECT.addPhaseOrdering(Event.DEFAULT_PHASE, LOW);
        ClientPlayConnectionEvents.DISCONNECT.addPhaseOrdering(LOW, LOWEST);
        ClientPlayConnectionEvents.DISCONNECT.register(LOWEST, ClientGunTimeResetEvent::onLoggingOut);

        LevelRenderEvents.END_MAIN.register(ScopeThermalRenderer::onLevelEnd);

        InputEvent.Key.EVENT.register(GunDisplayCaseClientInteractionEvent::onUseKey);
        InputEvent.MouseButton.Post.EVENT.register(GunDisplayCaseClientInteractionEvent::onUseMouse);

        LevelRenderEvents.BEFORE_BLOCK_OUTLINE.register((ctx, outline) -> {
            if (Minecraft.getInstance().hitResult instanceof BlockHitResult blockHitResult) {
                return GunDisplayCaseHighlightEvent.onRenderBlockHighlight(ctx, blockHitResult);
            }
            return true;
        });

        ScreenEvents.BEFORE_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            var event = ScreenEvents.beforeExtract(screen);
            event.addPhaseOrdering(HIGHEST, HIGH);
            event.addPhaseOrdering(HIGH, Event.DEFAULT_PHASE);
            event.addPhaseOrdering(Event.DEFAULT_PHASE, LOW);
            event.addPhaseOrdering(LOW, LOWEST);
            event.register(HIGHEST, ScreenItemVboContext::beforeScreen);
        });
        ScreenEvents.BEFORE_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            var event = ScreenEvents.afterExtract(screen);
            event.addPhaseOrdering(HIGHEST, HIGH);
            event.addPhaseOrdering(HIGH, Event.DEFAULT_PHASE);
            event.addPhaseOrdering(Event.DEFAULT_PHASE, LOW);
            event.addPhaseOrdering(LOW, LOWEST);
            event.register(LOWEST, ScreenItemVboContext::afterScreen);
        });
    }
}
