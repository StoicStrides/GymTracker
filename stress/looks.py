#!/usr/bin/env python3
"""Does a set in every theme, plain and in liquid glass, on a real Android system, and takes pictures.
Shares its tools with device.py. Made-up data only."""
import os, sys
src = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "device.py")).read()
exec(src.split("def killed_dark_doze")[0])

OUT = "looks"
os.makedirs(OUT, exist_ok=True)
api = int(sh("getprop ro.build.version.sdk") or 0) if "device" in adb("devices") else 0

def shot(name):
    png = f"{OUT}/{api}-{name}.png"
    sh("screencap -p /data/local/tmp/s.png"); adb("pull", "/data/local/tmp/s.png", png)

wait_boot()
api = int(sh("getprop ro.build.version.sdk"))
result("installs", "Success" in adb("install", "-r", APK, t=180))
sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
# Movement on, since that's what's being looked at.
sh("settings put global animator_duration_scale 1; settings put global window_animation_scale 1; settings put global transition_animation_scale 1")
clear_log()
glass_on = False
for glass in (False, True):
    if glass and api < 33: break
    for theme_name in ("Dark academia", "Candy pink", "Abyss", "Ribbon"):
        name = theme_name.split()[0].lower() + ("-glass" if glass else "")
        try:
            seed(active=True); launch()
            tap("Settings"); time.sleep(1)
            ok = tap(theme_name); time.sleep(1.5)
            if glass and not glass_on:
                glass_on = tap("Liquid glass"); time.sleep(2)
            shot(f"{name}-1-settings")
            tap("Today"); time.sleep(1.5); shot(f"{name}-2-today")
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
bad = crashes()
result("nothing crashed", not bad, str(bad)[:1500])
result("the glass was drawn, not refused", "RuntimeShader" not in sh("logcat -d | grep -i 'RuntimeShader\\|sksl' | head -5"), sh("logcat -d | grep -i 'RuntimeShader\\|sksl' | head -5"))
if api < 33:
    launch(); tap("Settings"); time.sleep(1)
    result("says why there's no glass here", "Android 13" in words(), words()[:400])
result("frames", None, " ".join(sh(f"dumpsys gfxinfo {PKG} | grep -iE 'Total frames|Janky|percentile' | head -8").split()))
