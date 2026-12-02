# 几枝应用图标

图标沿用应用的米白纸色与墨色，以枝条和三枚朱红花苞呼应“几枝”。

- [launcher-foreground.png](launcher-foreground.png)：生成的透明 PNG 原稿，1254 × 1254，保留原始像素。
- [launcher-preview.png](launcher-preview.png)：512 × 512 预览，由原稿生成。
- [`../app/src/main/res/`](../app/src/main/res/)：五档密度的普通图标、圆形图标、自适应前景和单色图标；API 26 起使用自适应图标，API 33 起提供主题单色图标。
- [Manifest](../app/src/main/AndroidManifest.xml)：通过 `android:icon` 和 `android:roundIcon` 引用启动图标。

原稿通过 Pi 的 Codex 图像工具生成，使用 `responses` 通道与原生透明背景。正式资源均在项目内，应用构建直接使用已生成的资源，不依赖 Python、图像工具或本机临时目录。

## 重新生成 Android 资源

在应用目录执行：

```powershell
python -m pip install pillow
python tools/build_icons.py
```

[生成脚本](../tools/build_icons.py)从原稿缩放并生成 `mdpi` 至 `xxxhdpi` 资源。主体放在自适应前景中心 60dp 圆形范围内，背景由现有 `paper` 颜色提供；单色图标使用相同轮廓的透明度，由系统着色。普通和圆形图标分别提供给相应桌面。

## 原稿提示词

以下为本次发送给图像工具的完整提示词；原始输出另由工具保存，项目原稿是其逐字节副本。

```text
Use case: logo-brand. Asset type: transparent foreground artwork for the Android launcher icon of 几枝, a quiet Chinese poetry reading application. Create one original, exceptionally simple Chinese ink brush plum sprig emblem: a bold elegant gently diagonal dark ink branch splitting into two short twigs, with exactly three small restrained cinnabar-red plum buds. Colors: warm near-black ink #1F1B16 and muted vermilion #A94336 only. A literary, calm emblem with a few confident brushstrokes, subtle organic edges, and a strong readable silhouette at 48 pixels. One compact balanced mark centered in a square canvas, generous transparent padding on every side, complete artwork visible. No text, no Chinese characters, no lettering, no border, no badge, no app tile, no background, no drop shadow, no mockup, no extra leaves or decorative objects. True transparent alpha background. A single emblem only, not alternatives. Intended final background is warm ivory #F7F3EA, added separately by the app.
```
