#!/usr/bin/env python3
"""Takes the screenshots of the README and the stores on an Android emulator.

  flutter build apk --release --target-platform android-x64
  tool/take_screenshots.py [--serial emulator-5554] [--only 03 08]

Needs Python with Pillow, adb and a running emulator of a Pixel 9 (1080x2424)
with a "Google APIs" image: only those allow root, which sets the clock and the
stored data of the app. Never run it on a phone, it replaces the app's data.
Such an emulator, called "screenshots":
  avdmanager create avd -n screenshots -d pixel_9 \\
    -k "system-images;android-37.1;google_apis_ps16k;x86_64"
  emulator -avd screenshots
Its language has to be English, as the script uses the menus of the launcher.

The weather, the cities and the date are made up here, so the pictures look the
same with every run. Writes
  fastlane/metadata/android/<locale>/images/phoneScreenshots/*.png and
  docs/play-store-screenshots/<locale>/*.jpg.

The pictures of tablets, only for Google Play and without the one of the home
screen, need an emulator made with "-d pixel_tablet" (2560x1600):
  tool/take_screenshots.py --form tablet-7
  tool/take_screenshots.py --form tablet-10
They are written to docs/play-store-screenshots/<locale>/<form>/*.jpg.
"""

import argparse
import html
import io
import json
import re
import subprocess
import sys
import time
from datetime import datetime, timedelta, timezone
from pathlib import Path

from PIL import Image, ImageDraw

ROOT = Path(__file__).resolve().parent.parent
PACKAGE = "de.ericz.worldclockv2"
APK = ROOT / "build/app/outputs/flutter-apk/app-release.apk"
SCREEN = (1080, 2424)

# Tablets for Google Play, which wants 16:9 or 9:16: the size of the screen in
# pixels of 320 dpi and of the picture. The first is 600 dp wide, as on a 7 inch
# tablet, the second 1280 dp, where the lists are beside the clock and the map.
TABLET = (2560, 1600)
TABLETS = {
    "tablet-7": ((1200, 1920), (1440, 2560)),
    "tablet-10": ((2560, 1600), (2560, 1440)),
}

# 16:55 in Berlin, 10:55 in New York: day on both sides of the Atlantic.
NOW = datetime(2027, 5, 20, 14, 55, 40, tzinfo=timezone.utc)
TIME_ZONE = "Europe/Berlin"
CITIES = ["New York", "London", "Tokyo"]

LANGUAGES = {
    "en-US": {"arb": "en", "search": "United", "country": "Japan"},
    "de-DE": {"arb": "de", "search": "Vereinigte", "country": "Japan"},
}

# Condition code of wttr.in and its text in both languages.
SUNNY = (113, {"en": "Sunny", "de": "Sonnig"})
CLEAR = (113, {"en": "Clear", "de": "Klar"})
PARTLY = (116, {"en": "Partly cloudy", "de": "Leicht bewölkt"})
RAIN = (176, {"en": "Patchy rain nearby", "de": "Stellenweise Regen"})


class Device:
    def __init__(self, serial):
        self.serial = serial

    def adb(self, *args, binary=False):
        result = subprocess.run(
            ["adb", "-s", self.serial, *args], capture_output=True, timeout=120
        )
        if result.returncode != 0:
            raise RuntimeError(f"adb {args[0]} failed: {result.stderr.decode()}")
        return result.stdout if binary else result.stdout.decode()

    def sh(self, command):
        return self.adb("shell", command)

    def nodes(self):
        """What is on the screen: (label, class, bounds)."""
        dump = self.sh("uiautomator dump /sdcard/ui.xml >/dev/null; cat /sdcard/ui.xml")
        found = []
        for node in re.findall(r"<node [^>]*>", dump):
            values = {k: html.unescape(v) for k, v in re.findall(r'([\w-]+)="([^"]*)"', node)}
            bounds = tuple(map(int, re.findall(r"\d+", values.get("bounds", ""))))
            if len(bounds) == 4:
                label = values.get("text") or values.get("content-desc") or ""
                found.append((label, values.get("class", ""), bounds))
        return found

    def find(self, pattern, kind="", last=False, tries=10):
        """The middle of what matches [pattern]; waits until it is there."""
        for _ in range(tries):
            hits = [
                ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
                for label, cls, b in self.nodes()
                if re.search(pattern, label) and kind in cls
            ]
            if hits:
                return hits[-1 if last else 0]
            time.sleep(1)
        raise RuntimeError(f"Not on the screen: {pattern}")

    def tap(self, pattern, wait=1.5, **options):
        x, y = self.find(pattern, **options)
        self.sh(f"input tap {x} {y}")
        time.sleep(wait)

    def type(self, text):
        self.sh(f"input text '{text.replace(' ', '%s')}'")
        time.sleep(1.5)

    def back(self):
        self.sh("input keyevent BACK")
        time.sleep(1)

    def close_keyboard(self):
        if "mInputShown=true" in self.sh("dumpsys input_method"):
            self.back()

    def set_clock(self):
        self.sh(f"date -u {NOW:%m%d%H%M%Y.%S} >/dev/null")

    def screenshot(self):
        """The screen a few seconds after [NOW], always the same number."""
        self.set_clock()
        time.sleep(3.4)
        image = Image.open(io.BytesIO(self.adb("exec-out", "screencap -p", binary=True)))
        return image.convert("RGB")


def report(arb, place, city, temperature, now):
    """Weather as the app keeps it, see WeatherReport.toJson."""

    def fahrenheit(celsius):
        return round(celsius * 9 / 5 + 32)

    def hour(at, condition, celsius, rain):
        code, text = condition
        return {
            "hour": at, "code": code, "description": text[arb],
            "tempC": celsius, "tempF": fahrenheit(celsius),
            "chanceOfRain": rain, "chanceOfSnow": 0,
        }

    def day(offset, low, high, conditions, uv, moon, illumination):
        curve = [0, 0, 0.1, 0.5, 0.9, 1, 0.7, 0.3]
        rain = {176: 65, 116: 12}
        return {
            "date": (now + timedelta(days=offset)).strftime("%Y-%m-%dT00:00:00.000"),
            "minC": low, "maxC": high, "minF": fahrenheit(low), "maxF": fahrenheit(high),
            "hours": [
                hour(3 * i, condition, round(low + (high - low) * curve[i]), rain.get(condition[0], 3))
                for i, condition in enumerate(conditions)
            ],
            "uvIndex": uv, "moonPhase": moon, "moonIllumination": illumination,
        }

    t = temperature
    return {
        "current": {
            "code": SUNNY[0], "description": SUNNY[1][arb],
            "tempC": t, "tempF": fahrenheit(t),
            "feelsLikeC": t - 1, "feelsLikeF": fahrenheit(t - 1),
            "humidity": 52, "windKmph": 12, "windMph": 7, "uvIndex": 6,
            "latitude": city["latitude"], "longitude": city["longitude"],
        },
        "days": [
            day(0, t - 6, t + 3, [CLEAR] * 2 + [SUNNY] * 2 + [SUNNY, PARTLY, PARTLY, CLEAR], 7, "fullMoon", 100),
            day(1, t - 5, t + 1, [CLEAR, PARTLY, PARTLY, RAIN, RAIN, RAIN, PARTLY, CLEAR], 4, "waningGibbous", 99),
            day(2, t - 7, t + 4, [CLEAR] * 2 + [SUNNY] * 4 + [PARTLY, CLEAR], 8, "waningGibbous", 96),
        ],
        "fetchedAt": (now - timedelta(minutes=1)).strftime("%Y-%m-%dT%H:%M:%S.000Z"),
        "place": place,
    }


def preferences(arb):
    bundled = json.loads((ROOT / "assets/data/cities.json").read_text())
    cities = [next(c for c in bundled if c["name"] == name) for name in CITIES]
    temperatures = dict(zip(CITIES, (18, 15, 21)))
    strings = {
        "favoriteCities": json.dumps([{**c, "isCustom": False} for c in cities]),
        "selectedOption": json.dumps({**cities[0], "isCustom": False}),
        "weatherCache": json.dumps({
            f"https://wttr.in|{c['weatherZone']}|{arb}":
                report(arb, c["name"], c, temperatures[c["name"]], NOW)
            for c in cities
        }),
        "themeMode": "System",
    }
    lines = [
        f'<string name="flutter.{key}">{html.escape(value)}</string>'
        for key, value in strings.items()
    ]
    # The first of materialColors in lib/theme/app_theme.dart, Colors.red.
    lines += [
        '<boolean name="flutter.useCustomColor" value="true" />',
        '<long name="flutter.colorIndex" value="0" />',
        f'<long name="flutter.customColor" value="{0xFFF44336}" />',
    ]
    return "<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n" + "\n".join(lines) + "\n</map>\n"


def framed(screen):
    """[screen] in a drawn phone, on a transparent 2:1 canvas."""
    scale = 2  # Drawn larger, so the edges are smooth.
    width, height = 1152 * scale, 2304 * scale
    canvas = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    draw = ImageDraw.Draw(canvas)

    def box(left, top, right, bottom):
        return [left * scale, top * scale, right * scale - 1, bottom * scale - 1]

    draw.rounded_rectangle(box(43, 0, 1103, 2304), 104 * scale, fill=(79, 80, 84, 255))
    draw.rounded_rectangle(box(48, 5, 1098, 2299), 99 * scale, fill=(13, 13, 15, 255))
    inner = (1000 * scale, 2244 * scale)
    mask = Image.new("L", inner, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, inner[0] - 1, inner[1] - 1], 74 * scale, fill=255)
    canvas.paste(screen.resize(inner, Image.LANCZOS), (73 * scale, 30 * scale), mask)
    x, y = 573 * scale, 64 * scale
    for radius, color in ((18, (32, 33, 36)), (16, (5, 5, 6)), (4, (36, 42, 52))):
        r = radius * scale
        draw.ellipse([x - r, y - r, x + r, y + r], fill=(*color, 255))
    return canvas


def framed_tablet(screen, size):
    """[screen] in a drawn tablet, as large as fits on a white canvas."""
    scale, bezel = 2, 44
    ratio = min((size[0] - 2 * bezel) / screen.width, (size[1] - 2 * bezel) / screen.height)
    inner = [round(side * ratio) * scale for side in screen.size]
    canvas = Image.new("RGB", [side * scale for side in size], "white")
    draw = ImageDraw.Draw(canvas)
    left, top = ((whole - part) // 2 for whole, part in zip(canvas.size, inner))

    def box(margin):
        margin *= scale
        return [left - margin, top - margin, left + inner[0] + margin - 1, top + inner[1] + margin - 1]

    draw.rounded_rectangle(box(bezel), 72 * scale, fill=(79, 80, 84))
    draw.rounded_rectangle(box(bezel - 5), 67 * scale, fill=(13, 13, 15))
    mask = Image.new("L", inner, 0)
    ImageDraw.Draw(mask).rounded_rectangle([0, 0, inner[0] - 1, inner[1] - 1], 30 * scale, fill=255)
    canvas.paste(screen.resize(inner, Image.LANCZOS), (left, top), mask)
    return canvas.resize(size, Image.LANCZOS)


def save(screen, locale, name, form):
    if form in TABLETS:
        jpg = ROOT / f"docs/play-store-screenshots/{locale}/{form}/{name}.jpg"
        jpg.parent.mkdir(exist_ok=True)
        framed_tablet(screen, TABLETS[form][1]).save(jpg, quality=92, optimize=True)
        print(f"  {locale} {form} {name}", flush=True)
        return
    image = framed(screen)
    png = ROOT / f"fastlane/metadata/android/{locale}/images/phoneScreenshots/{name}.png"
    small = image.resize((829, 1658), Image.LANCZOS)
    # 256 colors keep the repository small.
    small.quantize(256, method=Image.Quantize.FASTOCTREE, dither=Image.Dither.FLOYDSTEINBERG).save(png, optimize=True)
    jpg = ROOT / f"docs/play-store-screenshots/{locale}/{name}.jpg"
    white = Image.new("RGB", image.size, "white")
    white.paste(image, mask=image.getchannel("A"))
    white.resize((1152, 2304), Image.LANCZOS).save(jpg, quality=92, optimize=True)
    print(f"  {locale} {name}", flush=True)


def half_dark(light, dark):
    """The dark theme on the left, the light one on the right."""
    width, height = light.size
    mask = Image.new("L", (width * 2, height * 2), 0)
    ImageDraw.Draw(mask).polygon(
        [(0, 0), (width * 1.16, 0), (width * 0.26, height * 2), (0, height * 2)], fill=255
    )
    return Image.composite(dark, light, mask.resize(light.size, Image.LANCZOS))


class Session:
    """The app in one language, started anew with the data from above."""

    def __init__(self, device, locale, form):
        self.device = device
        self.form = form
        self.locale = locale
        self.language = LANGUAGES[locale]
        arb = self.language["arb"]
        self.texts = json.loads((ROOT / f"lib/l10n/app_{arb}.arb").read_text())
        self.start()

    def text(self, key):
        return "^" + re.escape(self.texts[key])

    def start(self):
        device = self.device
        device.sh(f"am force-stop {PACKAGE}; cmd uimode night no >/dev/null")
        device.sh(f"cmd locale set-app-locales {PACKAGE} --user 0 --locales {self.locale}")
        folder = f"/data/data/{PACKAGE}/shared_prefs"
        file = ROOT / "build/screenshot_preferences.xml"
        file.write_text(preferences(self.language["arb"]))
        device.adb("push", str(file), "/data/local/tmp/preferences.xml")
        file.unlink()
        device.sh(
            f"owner=$(stat -c %u:%g /data/data/{PACKAGE}); mkdir -p {folder};"
            f"cp /data/local/tmp/preferences.xml {folder}/FlutterSharedPreferences.xml;"
            f"chown -R $owner {folder}; chmod 660 {folder}/*.xml; restorecon -R {folder}"
        )
        device.set_clock()
        self.open()

    def open(self):
        self.device.sh(f"am start -W -n {PACKAGE}/.MainActivity >/dev/null")
        self.device.find(self.text("navClocks"))
        time.sleep(2)

    def tab(self, key):
        self.device.tap(self.text(key), last=True, wait=2)

    def typed(self):
        """A screenshot after typing. On tablets the keyboard hides too much."""
        if self.form in TABLETS:
            self.device.close_keyboard()
        return self.device.screenshot()

    def shot_01_light_dark(self):
        light = self.device.screenshot()
        self.device.sh("cmd uimode night yes >/dev/null")
        time.sleep(2)
        dark = self.device.screenshot()
        self.device.sh("cmd uimode night no >/dev/null")
        time.sleep(2)
        return half_dark(light, dark)

    def shot_02_forecast(self):
        self.device.tap(r"\+18°C", wait=2)
        image = self.device.screenshot()
        self.device.back()
        return image

    def shot_03_world_map(self):
        self.tab("navMap")
        return self.device.screenshot()

    def shot_04_city_search(self):
        self.tab("navCities")
        self.device.tap("", kind="EditText")
        self.device.type(self.language["search"])
        image = self.typed()
        self.device.sh("input keyevent MOVE_END " + "DEL " * 20)
        self.device.close_keyboard()
        return image

    def shot_05_custom_city(self):
        self.tab("navCities")
        self.device.tap(self.text("addCustomCity"), wait=2)
        self.device.tap("", kind="EditText")
        self.device.type("Kyoto")
        fields = [b for _, cls, b in self.device.nodes() if "EditText" in cls]
        box = fields[1]
        self.device.sh(f"input tap {(box[0] + box[2]) // 2} {(box[1] + box[3]) // 2}")
        time.sleep(1.5)
        self.device.type(self.language["country"])
        self.device.tap(f"^{self.language['country']}$", kind="ImageView")
        image = self.typed()
        self.device.close_keyboard()
        self.device.back()
        return image

    def shot_06_settings(self):
        self.tab("navSettings")
        return self.device.screenshot()

    def shot_07_widget_settings(self):
        self.tab("navSettings")
        self.device.tap(self.text("widgetSettings"), wait=2)
        image = self.device.screenshot()
        self.device.back()
        return image

    def shot_08_widget(self):
        # Leaving the app hands the widgets its cities, colors and weather.
        self.device.sh("input keyevent HOME")
        time.sleep(3)
        return self.device.screenshot()


def add_widgets(device):
    """Puts both widgets on the home screen, by the picker of the launcher."""
    device.sh("input keyevent HOME; input keyevent HOME")
    time.sleep(1.5)
    shown = device.sh("dumpsys appwidget").split("Widgets:")[-1]
    for provider, label in (
        ("WorldClockWidgetProvider", "^Time and weather of your city$"),
        ("WorldClockListWidgetProvider", "^Time in up to five of your cities$"),
    ):
        if re.search(rf"[./]{provider}\b", shown):
            continue
        device.sh("input swipe 540 1000 540 1000 900")
        time.sleep(1.5)
        device.tap("^Widgets$", wait=3)
        device.tap("^Search$")
        device.type("World Clock v2")
        device.tap("^World Clock v2, Your cities$", wait=2)
        # The button shows up with a tap on the preview above the description.
        x, y = device.find(label)
        device.sh(f"input tap {x} {y - 210}")
        time.sleep(1.5)
        device.tap(r"^Add\b", wait=3)
        device.sh("input keyevent HOME")
        time.sleep(1.5)


def prepare(device, form):
    if not device.sh("getprop ro.kernel.qemu").strip() == "1":
        sys.exit("This is no emulator. The script replaces the data of the app.")
    device.adb("root")
    time.sleep(2)
    device.adb("wait-for-device")
    size = tuple(map(int, re.findall(r"\d+", device.sh("wm size"))[:2]))
    expected = TABLET if form in TABLETS else SCREEN
    if size != expected:
        sys.exit(f"The screen is {size}, the frame is made for {expected}.")
    if form in TABLETS:
        width, height = TABLETS[form][0]
        device.sh("settings put system accelerometer_rotation 0; settings put system user_rotation 0")
        device.sh(f"wm size {width}x{height}")
        time.sleep(3)
    if not APK.exists():
        sys.exit(f"{APK} is missing, see the top of this script.")
    device.adb("install", "-r", str(APK))
    device.sh("settings put global auto_time 0; settings put global auto_time_zone 0")
    device.sh(f"cmd alarm set-timezone {TIME_ZONE} >/dev/null")
    device.sh("settings put system time_12_24 24; settings put system screen_off_timeout 1800000")
    # Android tells about the clock change that lies between today and [NOW].
    device.set_clock()
    time.sleep(3)
    device.sh("service call notification 1 >/dev/null")
    demo = "am broadcast -a com.android.systemui.demo -e command"
    device.sh("settings put global sysui_demo_allowed 1")
    device.sh(
        f"({demo} enter; {demo} clock -e hhmm 1655;"
        f"{demo} battery -e level 100 -e plugged false;"
        f"{demo} network -e wifi show -e level 4 -e fully true -e mobile hide;"
        f"{demo} notifications -e visible false) >/dev/null"
    )


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--serial", default="emulator-5554")
    parser.add_argument("--only", nargs="*", help="numbers of the screenshots, such as 03 08")
    parser.add_argument("--locale", choices=LANGUAGES, action="append")
    parser.add_argument("--form", choices=["phone", *TABLETS], default="phone")
    options = parser.parse_args()

    device = Device(options.serial)
    prepare(device, options.form)
    shots = [name for name in sorted(dir(Session)) if name.startswith("shot_")]
    if options.form in TABLETS:
        # The steps in the widget picker only fit the launcher of a phone.
        shots.remove("shot_08_widget")
    if options.only:
        shots = [name for name in shots if name.split("_")[1] in options.only]
    for locale in options.locale or LANGUAGES:
        session = Session(device, locale, options.form)
        for name in shots:
            if "widget" == name.split("_", 2)[2]:
                add_widgets(device)
                session.open()
            save(getattr(session, name)(), locale, "screenshot_" + name.removeprefix("shot_"), options.form)
    device.sh("am broadcast -a com.android.systemui.demo -e command exit >/dev/null")
    if options.form in TABLETS:
        device.sh("wm size reset")


if __name__ == "__main__":
    main()
