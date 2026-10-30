"""Minecraft 1.21.1 -> 26.3 item pass.

  - appendHoverText(stack, ctx, List<Component> l, flag) -> (stack, ctx, TooltipDisplay display, Consumer<Component> l, flag)
    and l.add(...) -> l.accept(...) inside those methods
  - inventoryTick(stack, Level, entity, int slot, boolean selected) -> (stack, ServerLevel, entity, EquipmentSlot slot)
  - Item#verifyComponentsAfterLoad is gone: items implement IComponentVerifier (called from ItemStackMixin)
  - new DyedItemColor(rgb, showInTooltip) -> new DyedItemColor(rgb)
  - Registry#getHolder(Identifier) -> get(Identifier)

Usage: python scripts/port_26_3_items.py [src_dir]
"""
import os
import re
import sys

sys.path.insert(0, os.path.dirname(__file__))
from port_26_3_gui import rewrite_calls  # noqa: E402

HOVER_DECL = re.compile(r"void appendHoverText\(((?:@\w+ )?ItemStack \w+), ((?:Item\.)?TooltipContext \w+), List<Component> (\w+), ((?:@\w+ )?TooltipFlag \w+)\) \{")


def body_end(text, open_brace):
    depth, i = 1, open_brace + 1
    while depth:
        depth += {"{": 1, "}": -1}.get(text[i], 0)
        i += 1
    return i


def port_hover(text):
    out, pos = [], 0
    for m in HOVER_DECL.finditer(text):
        end = body_end(text, m.end() - 1)
        lst = m.group(3)
        body = text[m.end():end]
        body = re.sub(r"\b" + lst + r"\.add\(", lst + ".accept(", body)
        body = re.sub(r"super\.appendHoverText\((\w+), (\w+), " + lst + r", (\w+)\)",
                      r"super.appendHoverText(\1, \2, display, " + lst + r", \3)", body)
        out.append(text[pos:m.start()])
        out.append(f"void appendHoverText({m.group(1)}, {m.group(2)}, TooltipDisplay display, Consumer<Component> {lst}, {m.group(4)}) {{")
        out.append(body)
        pos = end
    out.append(text[pos:])
    return "".join(out)


def transform(text):
    orig = text
    text = port_hover(text)
    text = re.sub(r"void inventoryTick\(ItemStack (\w+), Level (\w+), Entity (\w+), int (\w+), boolean \w+\)",
                  r"void inventoryTick(ItemStack \1, ServerLevel \2, Entity \3, @Nullable EquipmentSlot \4)", text)
    text = re.sub(r"super\.inventoryTick\((\w+), (\w+), (\w+), (\w+), \w+\)", r"super.inventoryTick(\1, \2, \3, \4)", text)
    if re.search(r"public void verifyComponentsAfterLoad\(", text):
        text = re.sub(r"[ \t]*@Override\r?\n([ \t]*public void verifyComponentsAfterLoad\()", r"\1", text)
        text = re.sub(r"[ \t]*super\.verifyComponentsAfterLoad\(\w+\);\r?\n", "", text)
        text = re.sub(r"(public class \w+(?:<[^>]*>)? extends [\w.<>]+)( implements )", r"\1\2IComponentVerifier, ", text, count=1)
        if "IComponentVerifier, " not in text:
            text = re.sub(r"(public class \w+(?:<[^>]*>)? extends [\w.<>]+)( \{)", r"\1 implements IComponentVerifier\2", text, count=1)
    text = re.sub(r"new (net\.minecraft\.world\.item\.component\.)?DyedItemColor\(([^,()]+), (?:true|false)\)", r"new \1DyedItemColor(\2)", text)
    text = re.sub(r"\.getHolder\((\w+(?:\.\w+\(\))?)\)", r".get(\1)", text)
    if text == orig:
        return None
    imports = {
        "TooltipDisplay display": "import net.minecraft.world.item.component.TooltipDisplay;",
        "Consumer<Component>": "import java.util.function.Consumer;",
        "ServerLevel ": "import net.minecraft.server.level.ServerLevel;",
        "EquipmentSlot ": "import net.minecraft.world.entity.EquipmentSlot;",
        "IComponentVerifier": "import cn.sh1rocu.tacz.api.item.IComponentVerifier;",
        "@Nullable EquipmentSlot": "import org.jspecify.annotations.Nullable;",
    }
    for key, imp in imports.items():
        if key in text and imp not in text:
            if imp.endswith("Nullable;") and re.search(r"^import [\w.]+\.Nullable;", text, re.M):
                continue
            text = re.sub(r"^(package [\w.]+;\r?\n)", lambda m: m.group(1) + "\n" + imp, text, count=1, flags=re.M)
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
