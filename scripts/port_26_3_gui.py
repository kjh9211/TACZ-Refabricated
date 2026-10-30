"""Minecraft 1.21.1 -> 26.3 GUI pass (GuiGraphics -> GuiGraphicsExtractor).

Covers the mechanical part only: draw-call renames, blit argument reordering, the 2D
Matrix3x2fStack pose, render* override renames and screen/colour helpers. Input events
(MouseButtonEvent/KeyEvent), tooltip components and list entries changed shape and are
ported by hand.

Run after port_26_3_renames.py.  Usage: python scripts/port_26_3_gui.py [src_dir]
"""
import os
import re
import sys

# Variable names TACZ uses for the GuiGraphics parameter
GRAPHICS = r"(?:graphics|gui|guiGraphics|pGuiGraphics|pGraphics|g)"

DRAW_RENAMES = {
    "drawString": "text",
    "drawCenteredString": "centeredText",
    "drawWordWrap": "textWithWordWrap",
    "renderItem": "item",
    "renderFakeItem": "fakeItem",
    "renderItemDecorations": "itemDecorations",
    "renderTooltip": "setTooltipForNextFrame",
    "renderComponentTooltip": "setComponentTooltipForNextFrame",
    "renderOutline": "outline",
    "hLine": "horizontalLine",
    "vLine": "verticalLine",
}
# text-drawing methods whose colour argument index must become full ARGB
TEXT_COLOR_ARG = {"text": 4, "centeredText": 4, "textWithWordWrap": 5}

# overridden render hooks: (old declaration name, new name)
OVERRIDE_RENAMES = [
    ("renderWidget", "extractWidgetRenderState"),
    ("renderBackground", "extractBackground"),
    ("renderLabels", "extractLabels"),
    ("renderListBackground", "extractListBackground"),
    ("renderListItems", "extractListItems"),
    ("renderListSeparators", "extractListSeparators"),
]


def split_args(text, start):
    """text[start] == '(' ; returns (args list, index after ')')."""
    depth = 0
    args, cur = [], []
    i = start
    in_str = None
    while i < len(text):
        c = text[i]
        if in_str:
            cur.append(c)
            if c == '\\':
                cur.append(text[i + 1])
                i += 2
                continue
            if c == in_str:
                in_str = None
        elif c in '"\'':
            in_str = c
            cur.append(c)
        elif c in '([{':
            depth += 1
            if depth > 1:
                cur.append(c)
        elif c in ')]}':
            depth -= 1
            if depth == 0:
                args.append(''.join(cur).strip())
                return [a for a in args if a != ''] if args != [''] else [], i + 1
            cur.append(c)
        elif c == ',' and depth == 1:
            args.append(''.join(cur).strip())
            cur = []
        else:
            cur.append(c)
        i += 1
    raise ValueError("unbalanced call")


def rewrite_calls(text, pattern, fn):
    """For each regex match ending right before '(', replace name+args via fn(match, args) -> str or None."""
    out, pos = [], 0
    for m in re.finditer(pattern, text):
        if m.start() < pos:
            continue
        paren = m.end()
        if paren >= len(text) or text[paren] != '(':
            continue
        try:
            args, end = split_args(text, paren)
        except ValueError:
            continue
        new = fn(m, args)
        if new is None:
            continue
        out.append(text[pos:m.start()])
        out.append(new)
        pos = end
    out.append(text[pos:])
    return ''.join(out)


def blit(m, args):
    recv = m.group(1)
    if args and ('RenderPipeline' in args[0] or args[0].startswith('RenderPipelines.')):
        return None
    p = "RenderPipelines.GUI_TEXTURED"
    if len(args) == 7:  # loc, x, y, u, v, w, h  (256x256 texture)
        a = [p] + args + ["256", "256"]
    elif len(args) == 9:  # loc, x, y, u, v, w, h, texW, texH
        a = [p] + args
    elif len(args) == 10:  # loc, x, y, blitOffset, u, v, w, h, texW, texH
        a = [p] + args[:3] + args[4:]
    elif len(args) == 11:  # loc, x, y, w, h, u, v, uW, vH, texW, texH
        loc, x, y, w, h, u, v, uw, vh, tw, th = args
        a = [p, loc, x, y, u, v, w, h, uw, vh, tw, th]
    else:
        return None
    return f"{recv}.blit({', '.join(a)})"


def blit_sprite(m, args):
    recv = m.group(1)
    if args and ('RenderPipeline' in args[0] or args[0].startswith('RenderPipelines.')):
        return None
    return f"{recv}.blitSprite({', '.join(['RenderPipelines.GUI_TEXTURED'] + args)})"


def draw_rename(m, args):
    recv, name = m.group(1), m.group(2)
    new = DRAW_RENAMES[name]
    idx = TEXT_COLOR_ARG.get(new)
    if idx is not None and len(args) > idx and 'textColor(' not in args[idx]:
        args = list(args)
        args[idx] = f"GuiCompat.textColor({args[idx]})"
    return f"{recv}.{new}({', '.join(args)})"


def pose_call(m, args):
    recv, name = m.group(1), m.group(2)
    if name in ("translate", "scale") and len(args) == 3:
        return f"{recv}.{name}({args[0]}, {args[1]})"
    if name == "mulPose" and len(args) == 1:
        rot = re.fullmatch(r"Axis\.ZP\.rotationDegrees\((.*)\)", args[0], re.S)
        if rot:
            return f"{recv}.rotate((float) Math.toRadians({rot.group(1)}))"
        rot = re.fullmatch(r"Axis\.ZN\.rotationDegrees\((.*)\)", args[0], re.S)
        if rot:
            return f"{recv}.rotate((float) -Math.toRadians({rot.group(1)}))"
    return None


def transform(text, path):
    orig = text
    if 'GuiGraphicsExtractor' not in text and 'Screen' not in text:
        return None

    if 'GuiGraphicsExtractor' in text:
        text = rewrite_calls(text, r"\b(" + GRAPHICS + r")\.blit\b", blit)
        text = rewrite_calls(text, r"\b(" + GRAPHICS + r")\.blitSprite\b", blit_sprite)
        text = rewrite_calls(text, r"\b(" + GRAPHICS + r")\.(" + "|".join(DRAW_RENAMES) + r")\b", draw_rename)

        # 2D pose stack: graphics.pose() and locals assigned from it
        pose_vars = set(re.findall(r"\b(?:PoseStack|var)\s+(\w+)\s*=\s*" + GRAPHICS + r"\.pose\(\)", text))
        text = re.sub(r"\bPoseStack(\s+\w+\s*=\s*" + GRAPHICS + r"\.pose\(\))", r"Matrix3x2fStack\1", text)
        receivers = r"(" + GRAPHICS + r"\.pose\(\)" + "".join("|" + re.escape(v) for v in pose_vars) + r")"
        text = re.sub(receivers + r"\.pushPose\(\)", r"\1.pushMatrix()", text)
        text = re.sub(receivers + r"\.popPose\(\)", r"\1.popMatrix()", text)
        text = rewrite_calls(text, receivers + r"\.(translate|scale|mulPose)\b", pose_call)
        if "Matrix3x2fStack" in text and "import org.joml.Matrix3x2fStack;" not in text:
            text = re.sub(r"^(package [\w.]+;\r?\n)", r"\1\nimport org.joml.Matrix3x2fStack;", text, count=1, flags=re.M)

        # overridden hooks + super calls
        text = re.sub(r"\bvoid render\((\s*(?:@\w+\s+)*(?:final\s+)?GuiGraphicsExtractor\b)", r"void extractRenderState(\1", text)
        text = re.sub(r"\bsuper\.render\((" + GRAPHICS + r"\s*,)", r"super.extractRenderState(\1", text)
        text = re.sub(r"(\b\w+)\.render\((" + GRAPHICS + r"\s*,\s*\w+\s*,\s*\w+\s*,\s*\w+\s*\))", r"\1.extractRenderState(\2", text)
        # Screen#renderBlurredBackground(float) -> extractBlurredBackground(GuiGraphicsExtractor)
        text = re.sub(r"\bvoid renderBlurredBackground\(float \w+\)",
                      "void extractBlurredBackground(GuiGraphicsExtractor graphics)", text)
        for old, new in OVERRIDE_RENAMES:
            text = re.sub(r"\b" + old + r"\(", new + "(", text)

        # GUI code no longer owns blend/depth state
        text = re.sub(r"^[ \t]*RenderSystem\.(enableBlend|disableBlend|defaultBlendFunc|enableDepthTest|disableDepthTest)\(\);[ \t]*\r?\n",
                      "", text, flags=re.M)

    # screens / input helpers
    text = re.sub(r"(?<![\w.])(?:Screen\.)?hasShiftDown\(\)", "Minecraft.getInstance().hasShiftDown()", text)
    text = re.sub(r"(?<![\w.])(?:Screen\.)?hasControlDown\(\)", "Minecraft.getInstance().hasControlDown()", text)
    text = re.sub(r"\b(minecraft|mc|Minecraft\.getInstance\(\)|getMinecraft\(\)|Screens\.getMinecraft\(\w+\))\.setScreen\(",
                  r"\1.gui.setScreen(", text)
    # AbstractButton#onPress() now receives the triggering input (anonymous Button subclasses included)
    if re.search(r"\b(?:Abstract)?Button\b", text) and re.search(r"\bpublic void onPress\(\)", text):
        text = re.sub(r"\bpublic void onPress\(\)", "public void onPress(InputWithModifiers input)", text)
        text = re.sub(r"\bsuper\.onPress\(\)", "super.onPress(input)", text)
        if "import net.minecraft.client.input.InputWithModifiers;" not in text:
            text = re.sub(r"^(package [\w.]+;\r?\n)", r"\1\nimport net.minecraft.client.input.InputWithModifiers;",
                          text, count=1, flags=re.M)
    text = re.sub(r"\b(minecraft|mc|Minecraft\.getInstance\(\)|getMinecraft\(\))\.screen\b(?!\()", r"\1.gui.screen()", text)
    text = text.replace("Screens.getClient(", "Screens.getMinecraft(")
    text = re.sub(r"\b(ChatFormatting\.[A-Z_]+)\.getColor\(\)", r"GuiCompat.legacyColor(\1)", text)

    if text == orig:
        return None
    imports = []
    if "RenderPipelines." in text and "import net.minecraft.client.renderer.RenderPipelines;" not in text:
        imports.append("import net.minecraft.client.renderer.RenderPipelines;")
    if "GuiCompat." in text and "import com.tacz.guns.client.gui.GuiCompat;" not in text \
            and not path.replace(os.sep, '/').endswith("com/tacz/guns/client/gui/GuiCompat.java") \
            and not re.search(r"^package com\.tacz\.guns\.client\.gui;", text, re.M):
        imports.append("import com.tacz.guns.client.gui.GuiCompat;")
    if "Minecraft.getInstance()" in text and "import net.minecraft.client.Minecraft;" not in text:
        imports.append("import net.minecraft.client.Minecraft;")
    if imports:
        nl = "\r\n" if "\r\n" in text else "\n"
        text = re.sub(r"^(package [\w.]+;\r?\n)", lambda m: m.group(1) + nl + nl.join(imports) + nl, text, count=1, flags=re.M)
    return text


def main():
    root = sys.argv[1] if len(sys.argv) > 1 else "src"
    changed = 0
    for dp, _, fs in os.walk(root):
        for f in fs:
            if not f.endswith(".java") or f == "GuiCompat.java":
                continue
            p = os.path.join(dp, f)
            with open(p, encoding="utf-8", newline="") as fh:
                text = fh.read()
            new = transform(text, p)
            if new is not None:
                with open(p, "w", encoding="utf-8", newline="") as fh:
                    fh.write(new)
                changed += 1
    print(f"changed {changed} files")


if __name__ == "__main__":
    main()
