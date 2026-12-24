"""Exercise the installed app with synthetic device configurations."""
import os
import re
import subprocess
import time
import xml.etree.ElementTree as ET

PACKAGE = "com.unione.poc.campusnext"
ACTIVITY = f"{PACKAGE}/com.unione.poc.MainActivity"


def adb(*args):
    return subprocess.check_output(["adb", *args], timeout=25)


def find(value, attribute="text"):
    for _ in range(5):
        adb("shell", "uiautomator", "dump", "/sdcard/unione.xml")
        xml = ET.fromstring(adb("shell", "cat", "/sdcard/unione.xml"))
        for node in xml.iter("node"):
            if node.get(attribute) == value:
                return node
        time.sleep(1)
    raise AssertionError(f"Missing {attribute} {value!r}")


def tap(value, attribute="text"):
    node = find(value, attribute)
    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
    adb("shell", "input", "tap", str((left + right) // 2), str((top + bottom) // 2))


def screenshot(name):
    with open(f"ui-results/{name}.png", "wb") as image:
        image.write(adb("exec-out", "screencap", "-p"))


os.makedirs("ui-results", exist_ok=True)
adb("install", "-r", "app/build/outputs/apk/debug/app-debug.apk")
adb("shell", "wm", "density", "320")
try:
    for name, size, font in (("compact", "640x1280", "1.3"), ("wide", "1080x1920", "1.0")):
        adb("shell", "wm", "size", size)
        adb("shell", "settings", "put", "system", "font_scale", font)
        adb("shell", "am", "force-stop", PACKAGE)
        adb("shell", "am", "start", "-W", "-n", ACTIVITY)
        find("等待首次同步")
        screenshot(f"{name}-home")
        tap("连接", "content-desc")
        find("一网畅学")
        find("学习通")
        screenshot(f"{name}-connections")
        tap("设置", "content-desc")
        find("允许本地只读同步")
        screenshot(f"{name}-settings")
        tap("连接", "content-desc")
        tap("登录学习通", "content-desc")
        find("学习通登录")
        screenshot(f"{name}-login-shell")
        adb("shell", "input", "keyevent", "4")
        find("一网畅学")
        print(f"PASS {name}: home, connections, settings, login shell, back", flush=True)
finally:
    adb("shell", "wm", "size", "reset")
    adb("shell", "wm", "density", "reset")
    adb("shell", "settings", "delete", "system", "font_scale")
