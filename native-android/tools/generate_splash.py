#!/usr/bin/env python3
"""Writes the splash screens for all colors the user can choose. They have the color of the clocks page, with the
icon in the color of its text:

    python3 native-android/tools/generate_splash.py

Android draws the splash before the app runs, so its colors have to be resources. Run it again after a change of
`seedColors` in Settings.kt or of the color schemes, that is of reference/colors.json.
"""
import json
import pathlib
import re

APP = pathlib.Path(__file__).resolve().parent.parent / "app/src"
SETTINGS = APP / "main/kotlin/de/ericz/worldclockv2/data/Settings.kt"
REFERENCE = APP / "test/resources/reference/colors.json"
HEADER = '<?xml version="1.0" encoding="utf-8"?>\n<!-- Made by tools/generate_splash.py. -->\n'

chosen = re.search(r"val seedColors.*?listOf\((.*?)\)", SETTINGS.read_text(), re.S).group(1)
seeds = [seed.lower() for seed in re.findall(r"0xFF([0-9A-F]{6})", chosen)]
colors = json.loads(REFERENCE.read_text())
page, text = (colors["roles"].index(role) for role in ("primaryContainer", "onPrimaryContainer"))


def style(name, background, content, is_light=None):
    bars = "" if is_light is None else (
        f'\n        <item name="android:windowLightStatusBar">{str(is_light).lower()}</item>'
    )
    since = ' tools:targetApi="s"' if content.startswith("@android:") else ""
    return f'''
    <style name="{name}" parent="LaunchTheme">
        <item name="android:windowSplashScreenBackground" tools:targetApi="s">{background}</item>
        <item name="splashContent"{since}>{content}</item>{bars}
    </style>'''


def write(folder, lines):
    path = APP / "main/res" / folder
    path.write_text(HEADER + "\n".join(lines) + "\n</resources>\n")


themes = ["LaunchTheme", "Splash.Device.Light", "Splash.Device.Dark"]
styles = [
    style(themes[1], "@android:color/system_accent1_100", "@android:color/system_accent1_900", True),
    style(themes[2], "@android:color/system_accent1_700", "@android:color/system_accent1_100", False),
]
fixed, light, dark = [], [], []
for seed in seeds:
    for mode, values in zip(("light", "dark"), colors["seeds"][f"ff{seed}"]):
        roles = values.split()
        fixed.append(f'    <color name="splash_{seed}_{mode}">#{roles[page][2:].upper()}</color>')
        fixed.append(f'    <color name="splash_{seed}_{mode}_content">#{roles[text][2:].upper()}</color>')
    for mode, lines in (("light", light), ("dark", dark)):
        lines.append(f'    <color name="splash_{seed}">@color/splash_{seed}_{mode}</color>')
        lines.append(f'    <color name="splash_{seed}_content">@color/splash_{seed}_{mode}_content</color>')
    name = f"Splash.{seed.upper()}"
    themes += [name, f"{name}.Light", f"{name}.Dark"]
    styles.append(style(name, f"@color/splash_{seed}", f"@color/splash_{seed}_content"))
    for mode in ("light", "dark"):
        color = f"@color/splash_{seed}_{mode}"
        styles.append(style(f"{name}.{mode.title()}", color, f"{color}_content", mode == "light"))

write("values/splash.xml", [
    '<resources xmlns:tools="http://schemas.android.com/tools">',
    "    <!-- The icon and the name of the app on the splash screen. -->",
    '    <attr name="splashContent" format="color" />',
    "",
    "    <!-- Three for each color, that of the device first and then those of the settings: in the mode of the",
    "         system, light and dark. -->",
    '    <array name="splash_themes">',
    *(f"        <item>@style/{theme}</item>" for theme in themes),
    "    </array>",
    *styles,
])
write("values/splash_colors.xml", ["<resources>", *fixed, "", *light])
write("values-night/splash_colors.xml", ["<resources>", *dark])
