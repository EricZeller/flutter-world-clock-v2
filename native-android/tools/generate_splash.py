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
RESOURCES = '<resources xmlns:tools="http://schemas.android.com/tools">'

chosen = re.search(r"val seedColors.*?listOf\((.*?)\)", SETTINGS.read_text(), re.S).group(1)
seeds = [seed.lower() for seed in re.findall(r"0xFF([0-9A-F]{6})", chosen)]
colors = json.loads(REFERENCE.read_text())
page, text = (colors["roles"].index(role) for role in ("primaryContainer", "onPrimaryContainer"))


def write(folder, lines):
    path = APP / "main/res" / folder
    path.write_text(HEADER + "\n".join([RESOURCES, *lines, "</resources>"]) + "\n")


for folder, mode in (("values", 0), ("values-night", 1)):
    lines = []
    for seed in seeds:
        roles = colors["seeds"][f"ff{seed}"][mode].split()
        lines.append(f'    <color name="splash_{seed}">#{roles[page][2:].upper()}</color>')
        lines.append(f'    <color name="splash_{seed}_content">#{roles[text][2:].upper()}</color>')
    write(f"{folder}/splash_colors.xml", lines)

write("values/splash.xml", [
    "    <!-- The icon and the name of the app on the splash screen. -->",
    '    <attr name="splashContent" format="color" />',
    "",
    "    <!-- That for the colors of the device first and then one for each color of the settings. -->",
    '    <array name="splash_themes">',
    "        <item>@style/LaunchTheme</item>",
    *(f"        <item>@style/Splash.{seed.upper()}</item>" for seed in seeds),
    "    </array>",
    *(f"""
    <style name="Splash.{seed.upper()}" parent="LaunchTheme">
        <item name="android:windowSplashScreenBackground" tools:targetApi="s">@color/splash_{seed}</item>
        <item name="splashContent">@color/splash_{seed}_content</item>
    </style>""" for seed in seeds),
])
