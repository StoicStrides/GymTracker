#!/usr/bin/env python3
"""Does a set in every theme, plain and in liquid glass, on a real Android system, and takes pictures.
Shares its tools with device.py. Made-up data only."""
import os, re, sys
src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "device.py")).read()
exec(src.split("def killed_dark_doze")[0])

OUT = "looks"
os.makedirs(OUT, exist_ok=True)

import struct
seen = {}

def shot(name):
    """Keeps the picture, and a coarse grid of its colours to check what was really drawn."""
    png = f"{OUT}/{api}-{name}.png"
    sh("screencap -p /data/local/tmp/s.png; screencap /data/local/tmp/s.raw"); adb("pull", "/data/local/tmp/s.png", png); adb("pull", "/data/local/tmp/s.raw", f"{T}/s.raw")
    raw = open(f"{T}/s.raw", "rb").read()
    w, h = struct.unpack("<II", raw[:8]); start = len(raw) - w * h * 4
    # Leaves out the phone's own bars, and takes every 9th pixel each way.
    seen[name] = [raw[(o := start + (y * w + x) * 4):o + 3] for y in range(h // 12, h - h // 12, 9) for x in range(4, w, 9)]

def drawn():
    """Reads the pictures back: nothing blank, and the glass really is different from the plain look."""
    for name, px in seen.items():
        kinds = {}
        for p in px: kinds[p] = kinds.get(p, 0) + 1
        top, n = max(kinds.items(), key=lambda k: k[1])
        share = n / len(px)
        light = sum(sum(p) for p in px) / len(px) / 3
        white = kinds.get(b"\xff\xff\xff", 0) / len(px)
        looks = f"colours {len(kinds)}, commonest {top.hex()} {share:.0%}, pure white {white:.0%}, brightness {light:.0f}"
        result(f"{name} is drawn", len(kinds) > 60 and white < 0.5 and share < 0.93, looks)
        plain = seen.get(name.replace("-glass", ""))
        if "-glass" in name and plain and name.split("-")[2] in ("2", "3", "7"):
            apart = sum(max(abs(a - b) for a, b in zip(p, q)) > 6 for p, q in zip(px, plain)) / len(px)
            result(f"{name} differs from the plain look", apart > 0.3, f"{apart:.0%} of it")

wait_boot()
api = int(sh("getprop ro.build.version.sdk"))
result("installs", "Success" in adb("install", "-r", APK, t=180))
sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
# Movement on, since that's what's being looked at.
sh("settings put global animator_duration_scale 1; settings put global window_animation_scale 1; settings put global transition_animation_scale 1")
clear_log()
# The first launch makes the database, which can take a while on a slow machine.
launch()
for _ in range(20):
    if rows("select count(*) from sets")[0][0] != "error": break
    time.sleep(4)
glass_on = False
THEMES = (os.environ.get("LOOKS") or "Dark academia,Candy pink,Abyss,Ribbon,Lava,Toadstool,Sorbet").split(",")

def alive(where):
    """An emulator that has gone away says why, in its own log and the machine's."""
    if adb("get-state") == "device": return True
    result(f"the emulator is still there after {where}", False, "see below")
    for c in ("tail -c 1800 /tmp/emu.log", "free -m", "sudo dmesg | grep -iE 'oom|killed|segfault|trap' | tail -8", "ps aux | grep -c '[q]emu-system'"):
        print("$", c); print(subprocess.run(c, shell=True, capture_output=True, text=True).stdout, flush=True)
    drawn(); sys.exit(1)

for glass in (False, True):
    if glass and api < 33: break
    for theme_name in THEMES:
        name = theme_name.split()[0].lower() + ("-glass" if glass else "")
        try:
            seed(active=True); launch()
            tap("Settings"); time.sleep(1)
            ok = tap(theme_name); time.sleep(1.5)
            if glass and not glass_on:
                glass_on = tap("Liquid glass"); time.sleep(2)
            shot(f"{name}-1-settings"); alive(f"{name} in Settings")
            tap("Today"); time.sleep(1.5); alive(f"{name} on Today"); shot(f"{name}-2-today")
            tap("Resume"); time.sleep(1.5); tap("Chest press"); time.sleep(2)
            here = words()
            ok = ok and "START" in here
            shot(f"{name}-3-ready")
            tap("START"); time.sleep(6); shot(f"{name}-4-lifting")
            # The clock on the ring changes each second, so go by where the ring is.
            tap("STOP"); time.sleep(1.5); shot(f"{name}-5-reps")
            tap("Heavier"); saved = tap("Save set"); time.sleep(.6); shot(f"{name}-6-saved")
            time.sleep(7); shot(f"{name}-7-rest")
            tap("Exercise options"); time.sleep(1.5); shot(f"{name}-8-sheet")
            sh("input keyevent 4"); time.sleep(1.5)
            tap("Workout options"); time.sleep(1); shot(f"{name}-9-menu"); tap("Finish workout"); time.sleep(1.5); shot(f"{name}-10-question")
            if tap("Finish"):
                time.sleep(.8); shot(f"{name}-11-finish"); time.sleep(1.2); shot(f"{name}-12-finish-later"); time.sleep(4)
            done = rows("select count(*) from sets where workoutExerciseId=2 and completedAt is not null")[0][0]
            result(f"{name}: a set, saved", ok and saved and done == 1, f"sets done {done}, seen: {here[:300]}")
        except Exception as e:
            result(name, False, repr(e))
        alive(name)
        if crashes(): result(f"{name}: no crash", False, str(crashes())[:1500])
        slow = sh("logcat -d | grep -E 'ANR in|Input dispatching timed out|am_kill|has died' | grep -i exercitium | tail -3")
        if slow: print("NOTE", name, slow[:600], flush=True)
# Renaming, the colour boxes, and the app icon that follows the colours.
try:
    launch(); tap("Settings"); time.sleep(1); tap("Storm"); time.sleep(1)
    for _ in range(4):
        if tap("Change", tries=1): break
        sh("input swipe 540 1700 540 1100 300"); time.sleep(1)
    tap("Rename"); time.sleep(1)
    sh(f"dumpsys gfxinfo {PKG} reset"); time.sleep(6)
    drawn_idle = int((re.findall(r"Total frames rendered: (\d+)", sh(f"dumpsys gfxinfo {PKG}")) or ["0"])[0])
    result("the rename box rests when it's left alone", drawn_idle < 60, f"{drawn_idle} frames in 6 s")
    sh("input text Thunder"); time.sleep(1); tap("Save"); time.sleep(1); w = words(); shot("renamed")
    result("a theme can be renamed", "Thunder" in w and "Was Storm" in w, w[:300])
    tap("Background"); time.sleep(1); w = words(); shot("colour-box")
    result("a colour box is headed with its own name", "Accent colour" not in w and "#0F141B" in w, w[:300])
    tap("Cancel"); time.sleep(1); home(); time.sleep(3)
    icons = sh(f"cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER {PKG}")
    on = re.findall(r"\.?Launcher\w+", icons)
    result("one app icon, in the theme's colours", len(on) == 1 and on[0].endswith("LauncherDarkBlue"), icons[-300:])
    launch(); result("and it opens the app", "Settings" in words(), "")
except Exception as e:
    result("renaming and icon", False, repr(e))
drawn()
bad = crashes()
result("nothing crashed", not bad, str(bad)[:1500])
result("the glass was drawn, not refused", "RuntimeShader" not in sh("logcat -d | grep -i 'RuntimeShader\\|sksl' | head -5"), sh("logcat -d | grep -i 'RuntimeShader\\|sksl' | head -5"))
if api < 33:
    launch(); tap("Settings"); time.sleep(1)
    result("says why there's no glass here", "Android 13" in words(), words()[:400])
result("frames", None, " ".join(sh(f"dumpsys gfxinfo {PKG} | grep -iE 'Total frames|Janky|percentile' | head -8").split()))
# Leaves things as it found them for the tests that follow.
launch(); tap("Settings"); time.sleep(1); tap("Dark academia"); time.sleep(1)
if glass_on: tap("Liquid glass")
time.sleep(1); shot("last"); home()
