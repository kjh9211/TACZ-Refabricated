"""Minecraft 1.21.1 -> 26.3 block pass.

  - Block codecs were removed: drop CODEC fields and codec() overrides
  - updateShape(state, dir, neighbourState, LevelAccessor, pos, neighbourPos)
      -> updateShape(state, LevelReader, ScheduledTickAccess, pos, dir, neighbourPos, neighbourState, RandomSource)
  - getCloneItemStack(level, pos, state) gained a boolean includeData
  - Level#blockUpdated(pos, block) -> updateNeighborsAt(pos, block, null)
  - ItemInteractionResult -> InteractionResult switches collapse to the result itself

onRemove (now BlockEntity#preRemoveSideEffects / affectNeighborsAfterRemoval) is ported by hand.
Usage: python scripts/port_26_3_blocks.py [src_dir]
"""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(__file__))
from port_26_3_gui import rewrite_calls, split_args  # noqa: E402


def drop_method(text, signature_re):
    """Remove an annotated method whose declaration matches signature_re (including its body)."""
    while True:
        m = re.search(r"(?:[ \t]*@Override[ \t]*\r?\n)?[ \t]*" + signature_re + r"[^{;]*\{", text)
        if not m:
            return text
        depth, i = 1, m.end()
        while depth:
            depth += {"{": 1, "}": -1}.get(text[i], 0)
            i += 1
        end = i
        # eat the trailing newline and one blank line
        nl = re.match(r"[ \t]*\r?\n(?:[ \t]*\r?\n)?", text[end:])
        if nl:
            end += nl.end()
        text = text[:m.start()] + text[end:]


def update_shape_decl(m):
    params = [p.strip() for p in m.group(2).split(",")]
    if len(params) != 6:
        return m.group(0)
    names = [p.split()[-1] for p in params]
    state, direction, neighbour_state, level, pos, neighbour_pos = names
    return (f"{m.group(1)}BlockState updateShape(BlockState {state}, LevelReader {level}, ScheduledTickAccess ticks, BlockPos {pos}, "
            f"Direction {direction}, BlockPos {neighbour_pos}, BlockState {neighbour_state}, RandomSource random)")


def super_update_shape(m, args):
    if len(args) != 6:
        return None
    state, direction, neighbour_state, level, pos, neighbour_pos = args
    return f"super.updateShape({state}, {level}, ticks, {pos}, {direction}, {neighbour_pos}, {neighbour_state}, random)"


def clone_stack(m, args):
    if len(args) != 3:
        return None
    return f"{m.group(1)}getCloneItemStack({', '.join(args)}, includeData)"


IMPORTS = {
    "ScheduledTickAccess": "import net.minecraft.world.level.ScheduledTickAccess;",
    "LevelReader": "import net.minecraft.world.level.LevelReader;",
    "RandomSource": "import net.minecraft.util.RandomSource;",
}


def transform(text):
    orig = text
    # only block classes lost their codecs; recipes, particles etc. keep theirs
    if not re.search(r"\bclass \w+ extends \w*Block\b", text):
        return None
    text = re.sub(r"^[ \t]*public static final MapCodec<[\w<>?, ]+> CODEC = [^;]*;[ \t]*\r?\n(?:[ \t]*\r?\n)?",
                  "", text, flags=re.M | re.S)
    text = drop_method(text, r"(?:protected|public) MapCodec<[^>]*> codec\(\)")
    text = re.sub(r"(public |protected )BlockState updateShape\(([^)]*)\)", update_shape_decl, text)
    text = rewrite_calls(text, r"\bsuper\.updateShape\b", super_update_shape)
    text = re.sub(r"(public |protected )ItemStack getCloneItemStack\((LevelReader \w+, BlockPos \w+, BlockState \w+)\)",
                  r"\1ItemStack getCloneItemStack(\2, boolean includeData)", text)
    text = rewrite_calls(text, r"\b(super\.)getCloneItemStack\b", clone_stack)
    text = re.sub(r"\.blockUpdated\(([^()]+),\s*([^()]+)\)", r".updateNeighborsAt(\1, \2, null)", text)
    # useItemOn used to translate ItemInteractionResult; both are InteractionResult now
    text = re.sub(r"return switch \((\w+)\) \{\s*case SUCCESS, SUCCESS_NO_ITEM_USED -> InteractionResult\.SUCCESS;"
                  r"\s*case CONSUME -> InteractionResult\.CONSUME;\s*case CONSUME_PARTIAL -> InteractionResult\.CONSUME_PARTIAL;"
                  r"\s*case FAIL -> InteractionResult\.FAIL;\s*default -> InteractionResult\.TRY_WITH_EMPTY_HAND;\s*\};",
                  r"return \1 == InteractionResult.PASS ? InteractionResult.TRY_WITH_EMPTY_HAND : \1;", text)
    if text == orig:
        return None
    for cls, imp in IMPORTS.items():
        if re.search(r"\b" + cls + r"\b", text) and imp not in text:
            text = re.sub(r"^(package [\w.]+;\r?\n)", lambda m: m.group(1) + "\n" + imp, text, count=1, flags=re.M)
    if "MapCodec" not in text.replace("import com.mojang.serialization.MapCodec;", ""):
        text = re.sub(r"^import com\.mojang\.serialization\.MapCodec;\r?\n", "", text, flags=re.M)
    if "RecordCodecBuilder" not in text.replace("import com.mojang.serialization.codecs.RecordCodecBuilder;", ""):
        text = re.sub(r"^import com\.mojang\.serialization\.codecs\.RecordCodecBuilder;\r?\n", "", text, flags=re.M)
    return text


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else "src/main/java"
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
