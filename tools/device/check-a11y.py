#!/usr/bin/env python3
"""Checks one screen of the app for accessibility: every control has a label and is at least 48 dp in both directions.

  adb shell uiautomator dump /sdcard/ui.xml && adb pull /sdcard/ui.xml . && python tools/device/check-a11y.py ui.xml 420

The second argument is the screen's density (adb shell wm density). Exit 1 if something is wrong. Controls cut off by the
edge of a scrolling list are skipped. It does not replace listening to the app with TalkBack.
Part of "UPR ZX for Android (unofficial)", GPLv3.
"""
import re
import sys
import xml.etree.ElementTree as ET


def box(n):
    return tuple(map(int, re.findall(r"-?\d+", n.get("bounds"))))


def words(n):
    own = [n.get("text") or "", n.get("content-desc") or ""]
    return " ".join(own + [words(c) for c in n]).strip()


def main():
    px = 48 * int(sys.argv[2]) / 160
    bad = count = 0
    def visit(n, area):
        nonlocal bad, count
        if n.get("scrollable") == "true":
            area = box(n)
        if n.get("clickable") == "true" and n.get("package") == "com.joshuamootoo.uprzx":
            x0, y0, x1, y1 = box(n)
            count += 1
            cut = area and (y0 <= area[1] or y1 >= area[3])
            text = words(n)
            if not text and not cut:
                bad += 1
                print("NO LABEL", n.get("class"), n.get("bounds"))
            if not cut and (x1 - x0 < px - 1 or y1 - y0 < px - 1):
                bad += 1
                print("SMALL", text[:40], n.get("bounds"), "needs", round(px))
        for c in n:
            visit(c, area)
    visit(ET.parse(sys.argv[1]).getroot(), None)
    print(f"{count} controls, {bad} problems")
    sys.exit(1 if bad else 0)


main()
