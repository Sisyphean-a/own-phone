# -*- coding: utf-8 -*-
"""从项目内的透明原稿生成启动图标，需要 Pillow。"""
from pathlib import Path
import math

from PIL import Image, ImageChops, ImageDraw


APP = Path(__file__).resolve().parents[1]
PAPER = "#F7F3EA"
DENSITIES = (("mdpi", 1), ("hdpi", 1.5), ("xhdpi", 2), ("xxhdpi", 3), ("xxxhdpi", 4))


def foreground(source, size):
    # 极低透明度的离散像素不参与主体尺寸计算，原稿与裁内透明度保持不变。
    box = source.getchannel("A").point(lambda value: 255 if value > 1 else 0).getbbox()
    if box is None:
        raise ValueError("图标原稿不能是空白透明图")
    mark = source.crop(box)
    # Rule：整幅笔触落在自适应图标中心 60dp 的圆内，适配不同桌面裁切形状。
    radius = math.hypot(mark.width / 2, mark.height / 2)
    scale = size * (30 / 108) / radius
    mark = mark.resize((max(1, round(mark.width * scale)), max(1, round(mark.height * scale))),
                       Image.Resampling.LANCZOS)
    layer = Image.new("RGBA", (size, size))
    layer.alpha_composite(mark, ((size - mark.width) // 2, (size - mark.height) // 2))
    return layer


def legacy_icon(layer, size, circular=False):
    # 自适应图标可见窗口为 72dp，旧式图标采用相同的主体比例。
    window = round(layer.width * 72 / 108)
    offset = (layer.width - window) // 2
    mark = layer.crop((offset, offset, offset + window, offset + window))
    mark = mark.resize((size, size), Image.Resampling.LANCZOS)
    tile = Image.new("RGBA", (size, size), PAPER)
    tile.alpha_composite(mark)
    mask = Image.new("L", (size, size))
    draw = ImageDraw.Draw(mask)
    if circular:
        draw.ellipse((0, 0, size - 1, size - 1), fill=255)
    else:
        draw.rounded_rectangle((0, 0, size - 1, size - 1), radius=round(size * 0.22), fill=255)
    tile.putalpha(ImageChops.multiply(tile.getchannel("A"), mask))
    return tile


def main():
    with Image.open(APP / "artwork/launcher-foreground.png") as image:
        source = image.convert("RGBA")
    for density, factor in DENSITIES:
        folder = APP / f"app/src/main/res/mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        size = round(108 * factor)
        layer = foreground(source, size)
        layer.save(folder / "ic_launcher_foreground.png", optimize=True)
        mono = Image.new("RGBA", layer.size, "white")
        mono.putalpha(layer.getchannel("A"))
        mono.save(folder / "ic_launcher_monochrome.png", optimize=True)
        for name, circular in (("ic_launcher", False), ("ic_launcher_round", True)):
            legacy_icon(layer, round(48 * factor), circular).save(folder / f"{name}.png", optimize=True)
    legacy_icon(foreground(source, 768), 512).save(APP / "artwork/launcher-preview.png", optimize=True)
    print("已生成五种密度的普通、圆形、自适应前景、单色图标及预览。")


if __name__ == "__main__":
    main()
