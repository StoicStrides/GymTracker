import subprocess, sys, time
P = "com.stoicstrides.exercitium"
def run(c, t=120):
    try: r = subprocess.run(c, shell=True, capture_output=True, text=True, timeout=t); return (r.stdout + r.stderr).strip()
    except subprocess.TimeoutExpired: return "TIMEOUT"
def up(): return run("adb get-state") == "device"
def boot(gpu):
    run("adb emu kill; pkill -9 qemu-system; sleep 4; rm -f $HOME/avd/t.avd/*.lock")
    subprocess.Popen(f'nohup "$ANDROID_HOME/emulator/emulator" -avd t -no-window -gpu {gpu} -no-snapshot -noaudio -no-boot-anim -memory 3072 -cores 3 > /tmp/emu.log 2>&1 &', shell=True)
    run("adb wait-for-device", 200)
    for _ in range(100):
        if run("adb shell getprop sys.boot_completed") == "1": break
        time.sleep(2)
    time.sleep(12); run("adb shell input keyevent 224; adb shell wm dismiss-keyguard")
    if "Success" not in (o := run("adb install -r -g new.apk", 200)): print("install:", o)
gpu = sys.argv[1]
boot(gpu); print("GL", run("adb shell dumpsys SurfaceFlinger | grep -m1 GLES"), "| renderer", run("adb shell getprop debug.hwui.renderer"), run("adb shell getprop ro.hwui.use_vulkan"), flush=True)
for case in sys.argv[2:]:
    if not up(): boot(gpu)
    pkg = run(f"adb shell pm list packages {P}").splitlines()[0].split(":")[-1]
    t = time.time(); o = run(f"adb shell am start -S -n {pkg}/{P}.Scenes --es case {case}")
    while time.time() - t < 30 and up(): time.sleep(1)
    ok = up(); frames = run(f"adb shell dumpsys gfxinfo {pkg} | grep 'Total frames'") if ok else ""
    crash = run("adb logcat -d -b crash | tail -5") if ok else run("tail -c 600 /tmp/emu.log")
    print(f"RESULT {case} | {'PASS' if ok else 'FAIL'} | {time.time()-t:.0f} s {frames} {crash if not ok or P in crash else ''}".replace("\n", " / "), flush=True)
