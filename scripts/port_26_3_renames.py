"""Minecraft 1.21.1 -> 26.3 mechanical rename pass.

Only covers renames/moves with an unambiguous 1:1 replacement, verified against
the 26.3 game jar, Fabric API 0.165.0+26.3 and Forge Config API Port 26.3.1.
Semantic API changes (rendering, input, item models...) are handled by hand.

Usage: python scripts/port_26_3_renames.py [src_dir]
"""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(__file__))
from port_26_3_gui import rewrite_calls  # noqa: E402

# Fully qualified class moves: old -> new (also applied in slash form for mixin targets)
CLASS_MOVES = {
    # Minecraft
    "net.minecraft.resources.ResourceLocation": "net.minecraft.resources.Identifier",
    "net.minecraft.commands.arguments.ResourceLocationArgument": "net.minecraft.commands.arguments.IdentifierArgument",
    "net.minecraft.ResourceLocationException": "net.minecraft.IdentifierException",
    "net.minecraft.client.gui.GuiGraphics": "net.minecraft.client.gui.GuiGraphicsExtractor",
    "net.minecraft.client.renderer.RenderType": "net.minecraft.client.renderer.rendertype.RenderType",
    "com.mojang.blaze3d.platform.GlStateManager": "com.mojang.renderpearl.backend.opengl.GlStateManager",
    "com.mojang.blaze3d.vertex.VertexFormat": "com.mojang.renderpearl.api.vertex.VertexFormat",
    "net.minecraft.Util": "net.minecraft.util.Util",
    "net.minecraft.client.model.PlayerModel": "net.minecraft.client.model.player.PlayerModel",
    "net.minecraft.client.renderer.block.model.ItemTransforms": "net.minecraft.client.resources.model.cuboid.ItemTransforms",
    "net.minecraft.client.renderer.block.model.ItemTransform": "net.minecraft.client.resources.model.cuboid.ItemTransform",
    "net.minecraft.client.renderer.entity.player.PlayerRenderer": "net.minecraft.client.renderer.entity.player.AvatarRenderer",
    "net.minecraft.world.entity.vehicle.AbstractMinecart": "net.minecraft.world.entity.vehicle.minecart.AbstractMinecart",
    "net.minecraft.world.entity.animal.horse.AbstractHorse": "net.minecraft.world.entity.animal.equine.AbstractHorse",
    "net.minecraft.world.entity.animal.IronGolem": "net.minecraft.world.entity.animal.golem.IronGolem",
    "net.minecraft.world.level.GameRules": "net.minecraft.world.level.gamerules.GameRules",
    "net.minecraft.resources.HolderSetCodec": "net.minecraft.core.registries.codec.HolderSetCodec",
    "net.minecraft.advancements.CriterionTrigger": "net.minecraft.advancements.triggers.CriterionTrigger",
    "net.minecraft.advancements.critereon.SimpleCriterionTrigger": "net.minecraft.advancements.triggers.SimpleCriterionTrigger",
    "net.minecraft.advancements.critereon.EntityPredicate": "net.minecraft.advancements.predicates.entity.EntityPredicate",
    "net.minecraft.advancements.critereon.MinMaxBounds": "net.minecraft.advancements.predicates.MinMaxBounds",
    "net.minecraft.advancements.critereon.NbtPredicate": "net.minecraft.advancements.predicates.NbtPredicate",
    "net.minecraft.client.gui.components.toasts.ToastComponent": "net.minecraft.client.gui.components.toasts.ToastManager",
    "net.minecraft.client.particle.TextureSheetParticle": "net.minecraft.client.particle.SingleQuadParticle",
    "net.minecraft.util.FastColor": "net.minecraft.util.ARGB",
    "net.minecraft.world.ItemInteractionResult": "net.minecraft.world.InteractionResult",
    "net.minecraft.client.renderer.LightTexture": "net.minecraft.util.LightCoordsUtil",  # pack/block/sky only
    # removed in 26.3; TACZ keeps a getBuffer-style shim backed by SubmitNodeCollector
    "net.minecraft.client.renderer.MultiBufferSource": "cn.sh1rocu.tacz.client.render.MultiBufferSource",
    # Fabric API
    "net.fabricmc.fabric.api.entity.event.v1.ServerEntityWorldChangeEvents": "net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents",
    "net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper": "net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper",
    "net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerType": "net.fabricmc.fabric.api.menu.v1.ExtendedMenuType",
    "net.fabricmc.fabric.api.screenhandler.v1.ExtendedScreenHandlerFactory": "net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider",
    "net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup": "net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab",
    "net.fabricmc.fabric.api.client.particle.v1.ParticleFactoryRegistry": "net.fabricmc.fabric.api.client.particle.v1.ParticleProviderRegistry",
    # Forge Config API Port v4 -> v5
    "fuzs.forgeconfigapiport.fabric.api.neoforge.v4.NeoForgeConfigRegistry": "fuzs.forgeconfigapiport.fabric.api.v5.ConfigRegistry",
    "fuzs.forgeconfigapiport.fabric.api.neoforge.v4.NeoForgeModConfigEvents": "fuzs.forgeconfigapiport.fabric.api.v5.ModConfigEvents",
    "fuzs.forgeconfigapiport.fabric.api.forge.v4.ForgeConfigRegistry": "fuzs.forgeconfigapiport.fabric.api.v5.ConfigRegistry",
}

# Member/expression renames (regex -> replacement), applied after class moves
MEMBER_RENAMES = [
    (r"\bARGB\.ARGB32\.", "ARGB."),  # FastColor.ARGB32.x -> ARGB.x
    (r"\bInteractionResult\.PASS_TO_DEFAULT_BLOCK_INTERACTION\b", "InteractionResult.TRY_WITH_EMPTY_HAND"),
    (r"\bAFTER_PLAYER_CHANGE_WORLD\b", "AFTER_PLAYER_CHANGE_LEVEL"),
    (r"\bAFTER_ENTITY_CHANGE_WORLD\b", "AFTER_ENTITY_CHANGE_LEVEL"),
    (r"\bKeyMappingHelper\.registerKeyBinding\b", "KeyMappingHelper.registerKeyMapping"),
    (r"\.readResourceLocation\(", ".readIdentifier("),  # FriendlyByteBuf
    (r"\.writeResourceLocation\(", ".writeIdentifier("),
    (r"\.mulPose\((Axis\.[A-Z]+\.rotation)", r".rotate(\g<1>"),  # PoseStack.mulPose(Quaternion) -> rotate
    (r"Minecraft\.getInstance\(\)\.getTimer\(\)", "Minecraft.getInstance().getDeltaTracker()"),
    (r"\.gameRenderer\.getMainCamera\(\)", ".gameRenderer.mainCamera()"),
    (r"\bgetGameRenderer\(\)\.getMainCamera\(\)", "getGameRenderer().mainCamera()"),
    # Inventory.selected became private (reads only; TACZ never assigns it)
    (r"\b(getInventory\(\)|inventory)\.selected\b(?!\s*=[^=])", r"\1.getSelectedSlot()"),
    # Level fields became private/protected
    (r"\.isClientSide\b(?!\s*\()", ".isClientSide()"),
    (r"\b(level|world|serverLevel|clientLevel|level\(\)|getLevel\(\))\.random\b(?!\s*\()", r"\1.getRandom()"),
    (r"\bPushReaction\.DESTROY\b", "PushReaction.POPPED"),
    (r"\bInteractionResult\.sidedSuccess\((?:[^()]|\([^()]*\))*\)", "InteractionResult.SUCCESS"),
    (r"\bRenderShape\.ENTITYBLOCK_ANIMATED\b", "RenderShape.INVISIBLE"),
    (r"\bDirectionProperty\b", "EnumProperty<Direction>"),
    (r"import net\.minecraft\.world\.level\.block\.state\.properties\.EnumProperty<Direction>;",
     "import net.minecraft.world.level.block.state.properties.EnumProperty;"),
    # Fabric networking: payload registries and lookups follow Mojang direction/level naming
    (r"\bPayloadTypeRegistry\.playC2S\(\)", "PayloadTypeRegistry.serverboundPlay()"),
    (r"\bPayloadTypeRegistry\.playS2C\(\)", "PayloadTypeRegistry.clientboundPlay()"),
    (r"\bPayloadTypeRegistry\.configurationC2S\(\)", "PayloadTypeRegistry.serverboundConfiguration()"),
    (r"\bPayloadTypeRegistry\.configurationS2C\(\)", "PayloadTypeRegistry.clientboundConfiguration()"),
    (r"\bPlayerLookup\.world\(", "PlayerLookup.level("),
    (r"\bFabricServerConfigurationNetworkHandler\b", "FabricServerConfigurationPacketListenerImpl"),
    # input: GLFW is gone (SDL backend); InputConstants carries the key/mouse/action constants
    (r"\bGLFW\.GLFW_KEY_(\w+)", r"InputConstants.KEY_\1"),
    (r"\bGLFW\.GLFW_MOUSE_BUTTON_(\w+)", r"InputConstants.MOUSE_BUTTON_\1"),
    (r"\bGLFW\.GLFW_(PRESS|RELEASE)\b", r"InputConstants.\1"),
    (r"import org\.lwjgl\.glfw\.GLFW;\r?\n", ""),
    (r"\bInputConstants\.Type\.KEYSYM\b", "InputConstants.Type.KEYBOARD"),
    (r'"key\.category\.tacz"\)', "TaczKeyCategory.CATEGORY)"),
    (r"\b(mc|minecraft|Minecraft\.getInstance\(\))\.getOverlay\(\)", r"\1.gui.overlay()"),
    (r"\b(mc|minecraft|Minecraft\.getInstance\(\))\.screen\b(?!\s*\()", r"\1.gui.screen()"),
    # Camera accessors became record-style
    (r"\b(camera|renderInfo|mainCamera\(\)|getCamera\(\))\.getPosition\(\)", r"\1.position()"),
    (r"\b(camera|renderInfo|mainCamera\(\)|getCamera\(\))\.get([XY])Rot\(\)", lambda m: f"{m.group(1)}.{m.group(2).lower()}Rot()"),
    (r"\b(camera|renderInfo|mainCamera\(\)|getCamera\(\))\.getEntity\(\)", r"\1.entity()"),
    (r"\.getAllKeys\(\)", ".keySet()"),  # CompoundTag
    (r"\.registryOrThrow\(", ".lookupOrThrow("),
    (r"\.invulnerableTime = ([^;=]+);", r".setInvulnerableTime(\1);"),
    # removed ItemStack NBT helpers -> NbtCompat (see com.tacz.guns.util.NbtCompat)
    (r"\b([\w.]+(?:\(\))?)\.saveOptional\((\w+(?:\.\w+\(\))?)\)", r"NbtCompat.saveItem(\1, \2)"),
    (r"\bItemStack\.parseOptional\(", "NbtCompat.parseItem("),
    # advancement triggers: player predicate is a loot condition holder now
    (r"\bOptional<ContextAwarePredicate>", "Optional<Holder<LootItemCondition>>"),
    (r"\bEntityPredicate\.ADVANCEMENT_CODEC\b", "LootItemCondition.CODEC"),
    (r"import net\.minecraft\.advancements\.critereon\.ContextAwarePredicate;",
     "import net.minecraft.core.Holder;\nimport net.minecraft.world.level.storage.loot.predicates.LootItemCondition;"),
]

RENDER_TYPES_FACTORIES = [
    "entityTranslucent", "entityTranslucentCull", "entityTranslucentEmissive", "entityCutout", "entityCutoutCull",
    "entitySolid", "eyes", "energySwirl", "lines", "text",
]

# Minecraft's nullness annotations were removed; javax ParametersAreNonnullByDefault stays
REMOVED_ANNOTATIONS = ["MethodsReturnNonnullByDefault", "FieldsAreNonnullByDefault"]


def display_message(m, args):
    if len(args) != 2 or args[1] not in ("true", "false"):
        return None
    return f".{'sendOverlayMessage' if args[1] == 'true' else 'sendSystemMessage'}({args[0]})"


def simple(fq):
    return fq.rsplit(".", 1)[1]


def transform(text):
    orig = text
    for old, new in CLASS_MOVES.items():
        # qualified references (imports, fully qualified usages, mixin target strings)
        text = re.sub(r"\b" + re.escape(old) + r"\b", new, text)
        text = re.sub(r"\b" + re.escape(old.replace(".", "/")) + r"\b", new.replace(".", "/"), text)
    for old, new in CLASS_MOVES.items():
        so, sn = simple(old), simple(new)
        if so != sn:
            # simple-name usages, but not when part of a longer identifier or a package path
            text = re.sub(r"(?<![\w.$/])" + so + r"\b", sn, text)
    for pat, rep in MEMBER_RENAMES:
        text = re.sub(pat, rep, text)
    # Player#displayClientMessage(msg, overlay) split into sendOverlayMessage / sendSystemMessage
    text = rewrite_calls(text, r"\.displayClientMessage\b", display_message)
    # vanilla RenderType factories moved to RenderTypes
    text, n = re.subn(r"(?<![\w.])RenderType\.(" + "|".join(RENDER_TYPES_FACTORIES) + r")\(", r"RenderTypes.\1(", text)
    if n and "import net.minecraft.client.renderer.rendertype.RenderTypes;" not in text:
        text = re.sub(r"^(import net\.minecraft\.client\.renderer\.rendertype\.RenderType;)",
                      r"\1\nimport net.minecraft.client.renderer.rendertype.RenderTypes;", text, count=1, flags=re.M)
    for ann in REMOVED_ANNOTATIONS:
        text = re.sub(r"^import net\.minecraft\." + ann + r";\r?\n", "", text, flags=re.M)
        text = re.sub(r"^[ \t]*@" + ann + r"[ \t]*\r?\n", "", text, flags=re.M)
        text = re.sub(r"@" + ann + r"\s+", "", text)
    # drop duplicate imports produced by merging two classes into one
    seen = set()
    out = []
    for line in text.splitlines(keepends=True):
        s = line.strip()
        if s.startswith("import "):
            if s in seen:
                continue
            seen.add(s)
        out.append(line)
    text = "".join(out)
    return text if text != orig else None


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else "src"
    changed = 0
    for dp, _, fs in os.walk(root):
        for f in fs:
            if not f.endswith(".java"):
                continue
            p = os.path.join(dp, f)
            with open(p, encoding="utf-8", newline="") as fh:
                text = fh.read()
            new = transform(text)
            if new is not None:
                with open(p, "w", encoding="utf-8", newline="") as fh:
                    fh.write(new)
                changed += 1
    print(f"changed {changed} files")


if __name__ == "__main__":
    main()
