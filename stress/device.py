#!/usr/bin/env python3
"""Attacks the released app on an emulator, as root: kills, restarts, updates, full storage, clock changes.
Prints one RESULT line per scenario. Made-up data only."""
import json, os, re, sqlite3, subprocess, sys, tempfile, time, traceback, html
import xml.etree.ElementTree as ET

PKG = "com.stoicstrides.exercitium"
DATA = f"/data/data/{PKG}"
STOP = "com.stoicstrides.exercitium.TIMER_STOP"
APK = sys.argv[1]
OLD = sys.argv[2:]
T = tempfile.mkdtemp()

def adb(*a, t=90):
    try:
        r = subprocess.run(["adb", *a], capture_output=True, text=True, timeout=t, errors="replace")
        return (r.stdout + r.stderr).strip()
    except subprocess.TimeoutExpired:
        return "TIMEOUT"
def sh(c, t=90): return adb("shell", c, t=t)
def now(): return int(sh("date +%s%3N").split()[-1])
def pid(): return sh(f"pidof {PKG}").strip()
def result(name, ok, why=""): print(f"RESULT {name} | {'PASS' if ok is True else 'FAIL' if ok is False else 'INFO'} | {why}".replace('\n', ' ')[:2600], flush=True)

def wait_boot():
    adb("wait-for-device", t=300)
    for _ in range(120):
        if sh("getprop sys.boot_completed").endswith("1"): break
        time.sleep(2)
    adb("root"); time.sleep(3); adb("wait-for-device", t=60)
    for _ in range(60):
        if "package:" in sh("pm list packages android | head -1"): break
        time.sleep(2)
    sh("settings put global animator_duration_scale 0; settings put global window_animation_scale 0; settings put global transition_animation_scale 0")
    sh("svc power stayon false; settings put system screen_off_timeout 1800000; settings put global auto_time 0; settings put secure long_press_timeout 1500")
    wake()
def wake(): sh("input keyevent 224; wm dismiss-keyguard"); time.sleep(1)
def home(): sh("input keyevent 3"); time.sleep(1)
def launch():
    sh(f"monkey -p {PKG} -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1"); time.sleep(4)

def ui():
    for _ in range(4):
        out = sh("uiautomator dump /sdcard/u.xml", t=40)
        if "dumped" in out: break
        time.sleep(1)
    adb("pull", "/sdcard/u.xml", f"{T}/u.xml")
    try: root = ET.parse(f"{T}/u.xml").getroot()
    except Exception: return []
    res = []
    for n in root.iter("node"):
        s = n.get("text") or n.get("content-desc") or ""
        b = list(map(int, re.findall(r"-?\d+", n.get("bounds", "[0,0][0,0]"))))
        if s and b[3] > b[1]: res.append((s, b, n.get("package")))
    return res
def words(): return " | ".join(s for s, _, _ in ui())
def tap(label, part=False, last=False, tries=5):
    for _ in range(tries):
        hits = [b for s, b, _ in ui() if (label.lower() in s.lower() if part else s.lower() == label.lower())]
        if hits:
            b = hits[-1 if last else 0]
            sh(f"input tap {(b[0]+b[2])//2} {(b[1]+b[3])//2}"); time.sleep(1.5); return True
        time.sleep(1)
    return False
def scroll(n=1):
    for _ in range(n): sh("input swipe 540 1700 540 700 300"); time.sleep(.8)

# ---- Saved data, straight from the app's own files
def pull_db():
    for x in ("", "-wal", "-shm"):
        p = f"{T}/e.db{x}"
        if os.path.exists(p): os.remove(p)
        adb("pull", f"{DATA}/databases/exercitium.db{x}", p)
    return sqlite3.connect(f"{T}/e.db")
def count():
    c = pull_db()
    try: return {t: c.execute(f"select count(*) from {t}").fetchone()[0] for t in ("exercises", "routines", "workouts", "sets")}
    except Exception as e: return {"error": str(e)}
    finally: c.close()
def rows(q):
    c = pull_db()
    try: return c.execute(q).fetchall()
    except Exception as e: return [("error", str(e))]
    finally: c.close()
def push_db(c):
    c.commit(); c.execute("pragma wal_checkpoint(truncate)"); c.execute("pragma journal_mode=delete"); c.commit(); c.close()
    sh(f"rm -f {DATA}/databases/exercitium.db-wal {DATA}/databases/exercitium.db-shm")
    # Written into the app's own file, so its owner and labels stay exactly as Android made them.
    adb("push", f"{T}/e.db", "/data/local/tmp/seed.db"); sh(f"cat /data/local/tmp/seed.db > {DATA}/databases/exercitium.db; rm /data/local/tmp/seed.db")
def insert(c, table, **v):
    for _, col, typ, notnull, dflt, _ in c.execute(f"pragma table_info({table})").fetchall():
        if col not in v and notnull and dflt is None and col != "id": v[col] = "" if "TEXT" in typ else 0
    have = {r[1] for r in c.execute(f"pragma table_info({table})")}
    v = {k: x for k, x in v.items() if k in have}
    return c.execute(f"insert into {table} ({','.join(v)}) values ({','.join('?'*len(v))})", list(v.values())).lastrowid
def seed(active=True, big=0):
    """A finished workout from last week and, if asked, one in progress. Set ids: 1-3 done, 4-6 press, 7-9 plank."""
    launch(); time.sleep(2); home(); sh(f"am force-stop {PKG}")
    c = pull_db(); t = now(); day = t // 86400000
    for x in ("sets", "workout_exercises", "workouts", "routine_exercises", "routines", "exercises"): c.execute(f"delete from {x}")
    c.execute("delete from sqlite_sequence")
    insert(c, "exercises", id=1, name="Chest press", type="WEIGHT_REPS"); insert(c, "exercises", id=2, name="Plank", type="TIME")
    insert(c, "routines", id=1, name="Push day")
    for i in (1, 2): insert(c, "routine_exercises", routineId=1, exerciseId=i, position=i, targetSets=3)
    insert(c, "workouts", id=1, routineId=1, routineName="Push day", epochDay=day - 7, startedAt=t - 7*86400000, endedAt=t - 7*86400000 + 3600000)
    insert(c, "workout_exercises", id=1, workoutId=1, exerciseId=1, status="ACTIVE")
    for i in range(3): insert(c, "sets", id=1 + i, workoutExerciseId=1, position=i, weightKg=32.0, reps=8, durationSec=26, completedAt=t - 7*86400000)
    if active:
        insert(c, "workouts", id=2, routineId=1, routineName="Push day", epochDay=day, startedAt=t - 600000)
        insert(c, "workout_exercises", id=2, workoutId=2, exerciseId=1, position=0, status="ACTIVE"); insert(c, "workout_exercises", id=3, workoutId=2, exerciseId=2, position=1, status="ACTIVE")
        for i in range(3):
            insert(c, "sets", id=4 + i, workoutExerciseId=2, position=i, weightKg=32.0, reps=8); insert(c, "sets", id=7 + i, workoutExerciseId=3, position=i, durationSec=30)
    for w in range(big):
        insert(c, "workouts", id=100 + w, routineName="Old", epochDay=day - 10 - w, startedAt=t - w*86400000, endedAt=t - w*86400000 + 1)
        for e in range(6):
            we = insert(c, "workout_exercises", workoutId=100 + w, exerciseId=1 + e % 2, position=e, status="ACTIVE")
            for i in range(4): insert(c, "sets", workoutExerciseId=we, position=i, weightKg=30.0, reps=8, durationSec=30, completedAt=1)
    push_db(c); set_timer(None); sh(f"rm -f {DATA}/files/database-was-damaged")
def set_timer(state):
    f = f"{T}/timers.xml"
    body = "" if state is None else f'    <string name="state">{html.escape(json.dumps(state))}</string>\n'
    open(f, "w").write(f"<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n{body}</map>\n")
    adb("push", f, "/data/local/tmp/t.xml")
    if "No such" in sh(f"ls {DATA}/shared_prefs/timers.xml"):  # let the app make its own first
        uid = sh(f"stat -c %u {DATA}"); sh(f"mkdir -p {DATA}/shared_prefs; touch {DATA}/shared_prefs/timers.xml; chown -R {uid}:{uid} {DATA}/shared_prefs; chmod 771 {DATA}/shared_prefs; chmod 660 {DATA}/shared_prefs/timers.xml; chcon --reference={DATA}/databases {DATA}/shared_prefs {DATA}/shared_prefs/timers.xml")
    sh(f"cat /data/local/tmp/t.xml > {DATA}/shared_prefs/timers.xml")
def rest(sec, kind="REST", set_id=5, label="Rest"):
    end = now() + sec * 1000 + 6000
    set_timer({"countdown": {"kind": kind, "label": label, "totalMs": sec * 1000, "endAt": end, "setId": set_id, "workoutId": 2}})
    launch(); return end
def timer():
    x = html.unescape(sh(f"cat {DATA}/shared_prefs/timers.xml")); m = re.search(r"\{.*\}", x, re.S)
    return json.loads(m.group(0)) if m else {}
def alarm():
    """Waiting now, not in Android's history of past ones."""
    return bool(re.search(r"(?:RTC_WAKEUP|RTC) #\d+: Alarm\{[^}]*" + re.escape(PKG), sh("dumpsys alarm")))
def shown():
    d = sh("dumpsys notification --noredact")
    out = []
    for rec in re.split(r"NotificationRecord\(", d)[1:]:
        if PKG in rec[:200]:
            m = re.search(r"android\.title=\w+ \(([^)]*)\)", rec)
            if m: out.append(m.group(1))
    return sorted(set(out))
def late(title, end, limit=60):
    """Seconds after [end] that the notification turned up, or None."""
    sleep_until(end)
    while now() < end + limit * 1000:
        if title in shown(): return (now() - end) / 1000
        time.sleep(.5)
def sleep_until(ms):
    while now() < ms: time.sleep(1)
def crashes(lines=26):
    d = sh("logcat -d -b crash -v brief")
    if PKG not in d: return ""
    keep = [re.sub(r"^E/AndroidRuntime\(\s*\d+\): ", "", l) for l in d.splitlines()]
    keep = [l for l in keep if "exercitium" in l or "Exception" in l or "Caused" in l or "Error" in l or l.startswith("\tat androidx.") ]
    return " / ".join(x.strip()[:150] for x in keep[:lines])
def theme(): return sh(f"grep -c CANDY_PINK {DATA}/files/datastore/settings.preferences_pb")
def clear_log(): sh("logcat -b all -c")
def cleanup():
    sh("rm -f /data/local/tmp/fill*; cmd deviceidle unforce; dumpsys battery reset; settings put global low_power 0; cmd notification set_dnd off")
    wake()

# ---------------------------------------------------------------- Scenarios
def killed_dark_doze():
    seed(); end = rest(25); a = alarm(); home(); sh(f"kill -9 {pid()}")
    sh("dumpsys battery unplug; settings put global low_power 1; input keyevent 223"); time.sleep(1); sh("cmd deviceidle force-idle")
    dead = pid() == ""; l = late("Rest over", end)
    result("rest alert: app killed, screen off, Doze, battery saver", l is not None and l < 6, f"seen {l} s after the end, killed={dead} alarm set={a} shown={shown()}")
def killed_hold():
    seed(); end = rest(25, "SET", 7, "Plank"); home(); sh(f"kill -9 {pid()}"); sleep_until(end + 4000)
    d = rows("select completedAt from sets where id=7"); result("timed set finishing with the app killed is ticked", d and d[0][0] is not None, f"set 7 completedAt={d} shown={shown()}")
def slow_wake():
    # The same, on a phone too busy to start the app for a few seconds.
    seed(); end = rest(20, "SET", 7, "Plank"); home(); p = pid(); sh(f"kill -STOP {p}"); sleep_until(end + 7000); sh(f"kill -9 {p}"); time.sleep(3); launch(); time.sleep(3)
    d = rows("select completedAt from sets where id=7"); result("Android kills the app just as a plank ends: ticked when it's opened", d and d[0][0] is not None, f"set 7 completedAt={d} shown={shown()} timer={timer()}")
def force_stopped():
    seed(); end = rest(60); had = alarm(); sh(f"am force-stop {PKG}"); gone = not alarm(); launch()
    result("force stop, then reopened mid-rest: rest carries on", alarm() and "countdown" in timer(), f"alarm before={had}, cancelled by Android={gone}, after reopening={alarm()}, notification={shown()}")
def updated():
    seed(); end = rest(45); home(); out = adb("install", "-r", APK, t=180); a = alarm(); sleep_until(end + 4000); s = shown()
    result("app updated mid-rest: alert still comes", "Rest over" in s, f"install={out.splitlines()[-1]} alarm kept={a} shown={s}")
def restarted():
    seed(); end = rest(240, "SET", 7, "Plank"); had = alarm(); adb("reboot"); time.sleep(15); wait_boot(); a = False
    for _ in range(50):
        a = alarm()
        if a: break
        time.sleep(2)
    left = (end - now()) // 1000
    result("phone restarted mid-timer: alarm is set again", a, f"before={had} after={a}, {left} s were left")
    sleep_until(end + 8000); s = shown(); launch(); d = rows("select completedAt from sets where id=7"); w = words()
    result("phone restarted mid-plank: the plank isn't lost without a word", bool(s) or (d and d[0][0] is not None) or "Plank" in w, f"shown={s} ticked={d} page={w[:200]}")
def notifications_off():
    seed(); rest(30); home(); at = sh("date +%H:%M:%S"); sh(f"pm revoke {PKG} android.permission.POST_NOTIFICATIONS"); end = now() + 30000; time.sleep(2); p = pid(); sleep_until(timer().get("countdown", {}).get("endAt", end) + 3000)
    v = sh("dumpsys vibrator_manager | grep -i exercitium | tail -1")[:18]; late = v[6:14] > at
    launch(); tap("Resume"); time.sleep(2); tap("Don", part=True, tries=2); time.sleep(1); w = words()
    if int(sh("getprop ro.build.version.sdk")) >= 33: result("notifications refused: the workout page says so", "Notifications are off" in w, f"page={w[:160]}")
    result("permission taken away mid-rest", None, f"process after revoke={p or 'killed'} shown={shown()} last vibration {v or 'none'}, permission taken away {at}")
    sh(f"pm grant {PKG} android.permission.POST_NOTIFICATIONS")
def do_not_disturb():
    seed(); end = rest(20); home(); sh("cmd notification set_dnd priority"); sleep_until(end + 3000)
    d = sh("dumpsys notification --noredact"); m = [r for r in re.split(r"NotificationRecord\(", d)[1:] if PKG in r[:200] and "Rest over" in r]
    result("Do Not Disturb on: rest alert is heard", None, "intercepted by Android=" + str(re.findall(r"mIntercept=\w+", m[0]) if m else "not posted"))
def clock_back():
    seed(); end = rest(20); home(); t = now(); sh(f"cmd alarm set-time {t - 3600000}"); moved = now(); time.sleep(34); s = shown()
    result("clock put back an hour mid-rest: rest still ends", "Rest over" in s, f"clock moved {(moved - t)//60000} min, shown={s}, timer={timer()}"); sh(f"cmd alarm set-time {now() + 3600000}")
def clock_forward():
    seed(); end = rest(40); home(); sh(f"kill -9 {pid()}"); t = now(); sh(f"cmd alarm set-time {t + 3600000}"); time.sleep(6); early = shown(); a = alarm(); time.sleep(46); s = shown()
    result("clock put on an hour mid-rest, app killed: no early alert, and it still ends", "Rest over" not in early and "Rest over" in s, f"after 6 s={early} alarm={a} at the end={s}"); sh(f"cmd alarm set-time {now() - 3600000}")
def stop_on_notification():
    seed(); rest(40, "SET", 7, "Plank"); time.sleep(12); home(); sh("am broadcast -n %s/.timers.TimerReceiver -a %s" % (PKG, STOP)); time.sleep(3); d = rows("select durationSec, completedAt from sets where id=7")
    result("Stop on a plank's notification keeps the time held", bool(d) and d[0][1] is not None and 5 < (d[0][0] or 0) < 30, f"seconds, ticked={d} shown={shown()}")
def reopened_after_damage():
    """The dialog offers the last backup's copy: take it."""
    seed(); sh(f"am force-stop {PKG}"); launch(); tap("Settings"); [scroll() for _ in range(16) if not any(x == "Back up now" for x, _, _ in ui())]; tap("Back up now"); time.sleep(3); a = tap("SAVE") or tap("Save"); time.sleep(4); w0 = words(); before = count()
    sh(f"am force-stop {PKG}"); sh(f"dd if=/dev/urandom of={DATA}/databases/exercitium.db bs=4096 count=2 conv=notrunc"); launch(); w = words(); b = tap("Use that copy"); time.sleep(3); q = words(); c = tap("Restore", last=True); time.sleep(5); sh(f"am force-stop {PKG}"); after = count()
    result("damaged database: the copy of the last backup brings everything back", before == after, f"saved={a} {w0[:80]} offered={b} question={q[:260]} before={before} after={after}")
def undo_restore():
    seed(active=False); before = count(); open(f"{T}/hers.json", "w").write('{"app":"Exercitium","formatVersion":6,"data":{"exercises":[{"id":1,"name":"Hers"}]}}'); adb("push", f"{T}/hers.json", "/sdcard/Download/hers.json")
    sh("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/hers.json"); launch(); tap("Settings"); [scroll() for _ in range(16) if not any(x == "Restore" for x, _, _ in ui())]; tap("Restore"); time.sleep(3); tap("hers.json", part=True); time.sleep(2); w = words(); tap("Restore", last=True); time.sleep(4); mid = count()
    u = tap("Undo the restore", part=True); time.sleep(2); tap("Restore", last=True); time.sleep(4); sh(f"am force-stop {PKG}"); after = count()
    result("a real restore can be undone from Settings", mid != before and after == before, f"question={w[:330]} before={before} restored={mid} undo tapped={u} after={after}")
def midnight():
    seed(active=False); t = now(); off = int(sh("date +%z")[:3]) * 3600000; day = (t + off) // 86400000
    sh(f"cmd alarm set-time {(day + 1) * 86400000 - off - 15000}"); sh(f"am force-stop {PKG}"); launch(); a = words()[:60]; time.sleep(25); home(); launch(); b = words()[:60]; real = sh("date '+%A %-d %B'")
    result("open over midnight: Today shows the new day", real in b, f"it is {real}; before: {a}; after: {b}"); sh(f"cmd alarm set-time {t + 90000}")
def storage_full():
    seed(); clear_log(); end = rest(25, "SET", 7, "Plank"); home()
    free = int(sh("df -k /data | tail -1").split()[3]); sh(f"fallocate -l {max(free - 200, 1)}K /data/local/tmp/fill || dd if=/dev/zero of=/data/local/tmp/fill bs=1M", t=400)
    sh("i=0; while dd if=/dev/zero of=/data/local/tmp/fill$i bs=4k count=64 2>/dev/null; do i=$((i+1)); [ $i -gt 900 ] && break; done", t=200)
    left = sh("df -k /data | tail -1").split()[3]; sleep_until(end + 5000); s = shown(); c = crashes(); launch(); w1 = words(); tap("Resume"); w2 = words()
    c2 = crashes(); sh("rm -f /data/local/tmp/fill*"); time.sleep(1); sh(f"am force-stop {PKG}"); d = rows("select completedAt from sets where id=7"); ok = rows("pragma integrity_check"); launch(); time.sleep(3); after = words(); d = rows("select completedAt from sets where id=7")
    result("storage full when a plank ends: no crash, and it's ticked once there's room", bool(d and d[0][0]) and not c and not c2, f"free={left} KB alert={s} ticked={d} crash={c} later crash={c2[:900]}")
    result("storage full: nothing damaged once there's room", ok == [("ok",)] and "Workout in progress" in after, f"integrity={ok} counts={count()} page={after[:80]} while full: {w1[:60]} / {w2[:60]}")
def damaged_db():
    seed(); before = count(); sh(f"am force-stop {PKG}"); sh(f"dd if=/dev/urandom of={DATA}/databases/exercitium.db bs=4096 count=2 conv=notrunc"); clear_log(); launch(); w = words(); fs = sh(f"ls -la {DATA}/databases | cut -c1-120"); sh(f"am force-stop {PKG}")
    result("damaged database is kept or reported, not replaced with an empty one", "damaged" in fs and "couldn't be read" in w, f"files={fs[-300:]} before={before} after={count()} page={w[:120]} log={sh('logcat -d | grep -i -E corrupt.*exercitium | head -2')[:200]}")
def reps_question():
    seed(); t = now(); set_timer({"stopwatch": {"setId": 4, "workoutId": 2, "startedAt": t - 20000}}); launch(); tap("Resume"); a = tap("STOP", part=True); w1 = words(); home(); sh(f"kill -9 {pid()}"); time.sleep(1); launch(); w2 = words()
    if "Resume" in w2: tap("Resume"); w2 = words()
    result("closed by Android at 'How many reps?': still asks", "How many reps" in w2, f"asked before={'How many reps' in w1} after: {w2[:200]}")
def lock_screen():
    seed(); sh("locksettings set-pin 1234"); launch(); tap("Resume"); sh("input keyevent 223"); time.sleep(2); sh("input keyevent 224"); time.sleep(3); w = words(); l = sh("dumpsys window | grep -E 'mDreamingLockscreen|isKeyguardShowing|mKeyguardOccluded' | head -3")
    leaks = [x for x in ("Settings", "Routines", "Body") if x in w.split(" | ")]
    result("locked mid-workout: only the workout shows", not leaks, f"page={w[:200]} {l}"); sh("input keyevent 4"); time.sleep(2); w = words()
    result("locked: Back returns to the lock screen, not into the app", not any(x in w.split(" | ") for x in ("Settings", "Routines")), w[:160])
    sh("am start -n %s/.MainActivity --el open_workout 1" % PKG); time.sleep(3); w = words(); result("locked: another app can't open old workouts", "32 kg" not in w or "Chest press" not in w, w[:200])
    sh("locksettings clear --old 1234"); wake()
def icon_switch():
    seed(); rest(40); tap("Settings"); a = tap("Candy pink"); home(); time.sleep(3); q = sh(f"cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.LAUNCHER | grep {PKG}"); p = pid(); al = alarm(); r = sh(f"dumpsys activity recents | grep -c {PKG}"); launch(); w = words()
    result("theme switched mid-rest: one icon, timer and app survive", q.count("/") == 1 and al and bool(w), f"tapped={a} icons={q.split()} alarm={al} process={p or 'killed'} recents={r} page={w[:80]}")
def ten_years():
    seed(big=2500); sh(f"am force-stop {PKG}"); o = sh(f"am start -W -n {PKG}/.MainActivity"); m = re.search(r"TotalTime: (\d+)", o); a = m and int(m.group(1)); time.sleep(3); tap("Resume"); t = time.time(); tap("Chest press"); w = words()
    result("60,000 sets: opens and shows the set page", "START" in w.upper(), f"cold start {a} ms, counts={count()} page={w[:100]}")
def wrong_file():
    seed(active=False); before = count(); open(f"{T}/notes.json", "w").write('{"name":"some-app","version":"1.0"}'); adb("push", f"{T}/notes.json", "/sdcard/Download/notes.json")
    sh("am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/notes.json"); launch(); tap("Settings"); [scroll() for _ in range(16) if not any(x == "Restore" for x, _, _ in ui())]; a = tap("Restore"); time.sleep(3); b = tap("notes.json", part=True); time.sleep(2); w = words(); c = b; time.sleep(3); sh(f"am force-stop {PKG}")
    after = count(); result("Restore, wrong .json chosen by hand: data survives", after == before if c else None, f"picker={a} file={b} question={w[:220]} before={before} after={after}")
def upgrades():
    for old in OLD:
        v = re.search(r"\d+\.\d+\.\d+", old).group(0); sh(f"am force-stop {PKG}"); adb("uninstall", PKG); o = adb("install", "-g", old, t=180); clear_log(); seed(); launch(); tap("Settings"); candy = tap("Candy pink"); home(); time.sleep(1); sh(f"am force-stop {PKG}"); before = count(); early = crashes(); clear_log(); ver = rows("pragma user_version"); u = adb("install", "-r", APK, t=180); launch(); w = words(); sh(f"am force-stop {PKG}"); after = count(); keep = rows("select weightKg, reps, durationSec from sets where id=1")
        result(f"update {v} to this version keeps everything", before == after and "error" not in after and keep == [(32.0, 8, 26)] and "Workout in progress" in w, f"theme chosen={candy} kept={theme()} db version {ver}->{rows('pragma user_version')} old app crashed first={bool(early)} {early[:500]} before={before} after={after} set 1={keep} page={w[:70]} crash={crashes()[:2000]}")

wait_boot()
print("DEVICE", sh("getprop ro.build.version.release"), "API", sh("getprop ro.build.version.sdk"), sh("getprop ro.product.cpu.abilist"), flush=True)
print("INSTALL", adb("install", "-r", "-g", APK, t=240).splitlines()[-1], flush=True)
only = open("stress/only.txt").read().split() if os.path.exists("stress/only.txt") else []
for f in [killed_dark_doze, killed_hold, slow_wake, force_stopped, updated, notifications_off, do_not_disturb, clock_back, clock_forward, stop_on_notification, midnight, reps_question, icon_switch, wrong_file, undo_restore, damaged_db, reopened_after_damage, storage_full, ten_years, lock_screen, restarted, upgrades]:
    if only and f.__name__ not in only: continue
    t = time.time()
    try: f()
    except Exception: result(f.__name__, None, "script fault: " + traceback.format_exc().replace("\n", " / ")[-500:])
    try: cleanup()
    except Exception: pass
    print(f"  ({f.__name__} {time.time() - t:.0f} s)", flush=True)
