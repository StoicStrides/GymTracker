# Installing and testing Exercitium

## Part 1: One-time setup (on the Windows PC, about 5 minutes)

GitHub builds the app, and it needs the app's signing key to do that. The key proves that each
update comes from the same source, so Android lets the update install over the old version
**without wiping your data**. If the key is ever lost, the only way to update is to uninstall,
which deletes the data on that phone (a backup file would still bring it back).

You'll have three key files:

- `exercitium-release.p12`: the key itself
- `keystore-base64.txt`: the same key as text, for pasting into GitHub
- `keystore-password.txt`: its password

### 1. Keep the key files safe

Save all three files somewhere private that isn't on either phone, such as a password manager
(as attachments) or an encrypted USB stick. Keep two copies. Don't email them or put them in
the repository.

### 2. Add the key to GitHub

1. Open https://github.com/StoicStrides/GymTracker in your browser and sign in.
2. Click **Settings** (the tab along the top of the repository, not your account settings).
3. In the left menu, click **Secrets and variables**, then **Actions**.
4. Click **New repository secret**.
   - Name: `EXERCITIUM_KEYSTORE_BASE64`
   - Secret: open `keystore-base64.txt` in Notepad, press **Ctrl+A** then **Ctrl+C**, and paste it here.
   - Click **Add secret**.
5. Click **New repository secret** again.
   - Name: `EXERCITIUM_KEYSTORE_PASSWORD`
   - Secret: open `keystore-password.txt` in Notepad and paste its contents.
   - Click **Add secret**.
6. Tell Claude it's done. The next build will be signed and published as a release.

## Part 2: Installing on each phone

Do this on both phones. The repository is private, so sign in to GitHub on the phone's browser.

1. On the phone, open https://github.com/StoicStrides/GymTracker/releases
2. Tap the newest release (for example **Exercitium 0.1.0**), then tap the `.apk` file under
   **Assets** to download it.
3. Open the download from the notification, or from **My Files** (Samsung) or
   **Files** (Oppo) → Downloads.
4. Android asks whether to allow installs from that app (your browser or file manager).
   Tap **Settings**, switch on **Allow from this source**, then go back.
5. Tap **Install**.
   - If **Google Play Protect** says it doesn't recognise the app, tap **More details**, then
     **Install anyway**. That warning appears because the app isn't from the Play Store.
   - On the **Oppo**, ColorOS may add its own security screens (a scan, or a request to
     confirm). Choose the option to continue installing.
6. Open **Exercitium** from the app drawer.

Alternatively, download the `.apk` on the PC and send it to the phone with Quick Share or a USB
cable, then carry on from step 3.

### Updating later

Install the newer `.apk` the same way. Android shows **Update** instead of **Install**, and your
data stays. Make a backup first anyway, out of habit, until we're confident.

### About Google's developer verification

Google is phasing in developer verification. A few countries started in September 2026 and the
global rollout begins in 2027. Before it reaches the UK, we'll register the app with a
free limited distribution account (up to 20 devices, no ID needed) so installs keep working.
Nothing to do yet.

## Part 3: Stage 1 checklist

Turn on **aeroplane mode** first. Everything should work without it.

**Appearance**
- [ ] Settings → Theme: switch between Dark academia and Candy pink.
- [ ] Settings → Mode: Phone, Light and Dark. "Phone" follows the phone's own dark mode setting.

**Units**
- [ ] Body tab → tap the weight → type 11 st 2.5 lb. It shows 11 st 2.5 lb.
- [ ] Settings → Body weight → kg. The Body tab shows 71 kg. Switch back: 11 st 2.5 lb again.
      The "Stored as" line never changes.
- [ ] Today tab → Feel check: switch gym weights between kg and lb in Settings; the weight converts.

**Feel**
- [ ] Feel check: tap + and −, then hold one down (it repeats and speeds up).
- [ ] Tap the weight or reps number to type it on the number pad.
- [ ] Tap **Tick set**: a row springs in with a firm buzz.
- [ ] Switch tabs: screens glide; the tab highlight slides.
- [ ] Turn on the phone's **Remove animations** setting (in Accessibility). Motion becomes
      simple fades. Turn it off again afterwards.

**Backup**
- [ ] Settings → **Back up now** → save to Downloads.
- [ ] Change the theme and units, then **Restore** → pick the file → **Restore**.
      The old settings come back.
- [ ] Fresh install: uninstall Exercitium, reinstall it, then restore the same file.
      Everything comes back.
- [ ] Settings → Reminder → Weekly. If no backup has been made, the Today tab shows a backup note.

### Feedback to send back

Note anything that feels off on either phone, for example:

- buttons that are too small, too big or out of thumb reach;
- press-in depth, spring bounce and animation speed (too slow, too fast, too much, too little);
- haptic strength on the Samsung versus the Oppo;
- text size and readability in each theme and mode;
- any stutter when switching tabs or scrolling.

## Stage 2 checklist

Update by installing the 0.2.0 APK over the top (your settings stay). Aeroplane mode on.

**Exercises and routines**
- [ ] Routines tab → New exercise: make one of each type (weight and reps, reps only, time, distance and time). Add a note to one.
- [ ] New routine: name it, add exercises, change sets per exercise, move them up and down, remove one.

**A workout**
- [ ] Start the routine (from Today or the routine page). The screen stays on.
- [ ] Use the bottom panel: steppers, hold to repeat, tap a number to type it, then **Tick set**. It moves on to the next set.
- [ ] Tap a ticked set's tick to untick it.
- [ ] Swipe a set away, then tap **Undo**. Long-press a set for the same options.
- [ ] Exercise menu (⋮): swap one exercise, skip one, add a set, edit the note. Check the routine itself is unchanged.
- [ ] Leave the workout with Back, then **Resume** it from Today.
- [ ] Finish: unticked sets are left out.

**History**
- [ ] Start the same routine again: sets start from last time's numbers, and "Last time" shows them.
- [ ] Today → Recent workouts: open a finished workout, change a set, add one, delete one.
- [ ] Switch gym units in Settings: past workouts show converted values; nothing changes when you switch back.

**Backup**
- [ ] Back up, uninstall, reinstall, restore: routines, exercises and workouts all return.

## Stage 3 checklist: timers

Install 0.3.0 over the top. Android asks to allow notifications the first time you open a
workout: tap **Allow**, because timer alerts need it.

**Lock-screen alert test (do this first, on each phone)**
- [ ] Settings → Timers → **Test alert in 10 seconds**, then lock the phone straight away.
      After 10 seconds it should buzz (and make a sound if Alert is "Sound and vibrate").
- [ ] Repeat with the phone left locked for a few minutes first (start a 5-minute custom timer).
- [ ] Repeat after swiping Exercitium away from the recent apps list.

If any of those stay silent, change the battery setting below and test again.

**Battery settings, if alerts are late or missing**
- Samsung (One UI): Settings → Apps → Exercitium → Battery → **Unrestricted**. Also check
  Settings → Battery → Background usage limits, and make sure Exercitium isn't in
  "Sleeping apps" or "Deep sleeping apps".
- Oppo (ColorOS): Settings → Apps → App management → Exercitium → Battery usage → turn on
  **Allow background activity** (and **Allow auto launch** if shown). Menu names vary
  slightly between ColorOS versions; Settings → Timers → **Open app settings** goes straight there.

**In a workout**
- [ ] Tick a set: the rest timer starts above the editor panel, and the ring drains smoothly.
- [ ] −15, +15 and Skip work, in the app and on the lock-screen notification.
- [ ] No rest starts after the very last set.
- [ ] A timed exercise (such as a plank): **Start** counts down, then ticks the set and starts rest.
- [ ] A distance and time exercise: **Stopwatch** → pause → go → **Finish** fills in the set's time.
- [ ] Timer icon in the editor panel: change the rest length, turn auto-start off and on,
      add and remove a custom timer, start one.
- [ ] Tap the alert notification: it opens the workout.

## Focused workout checklist (0.4.0)

Make a backup first (Settings → Back up now). This version upgrades the database.

- [ ] After installing, your routines, exercises and past workouts are all still there.
- [ ] Today → **Start workout** → pick a routine → pick the first exercise.
- [ ] Set screen: only the weight box and the big timer. Change the weight, tap **START**,
      then tap **STOP**.
- [ ] "How many reps?": enter reps. The set time and seconds per rep show. Tap **Save set**, then
      try **Undo** on the snackbar.
- [ ] Rest fills the big ring. When it ends (or you tap Skip), the next set appears by itself.
- [ ] After the last set: "What's next?" with that exercise ticked. Pick the next one.
- [ ] ⋮ on the set screen → **Edit name, note or pace**: set a target such as 3 seconds per rep.
      Do a fast set and check the warning appears.
- [ ] Timed exercise: START counts down, then the set ticks and rest starts. Tapping STOP early keeps
      the time actually held.
- [ ] Overview button (list icon): the full list still works. Back returns to the focused screen.
- [ ] Leave mid-set with Back, then Resume from Today: you're back where you were.

## Stage 4 checklist (0.5.0)

Back up first. This version upgrades the database again.

- [ ] A running timer ripples gently; with Remove animations on, it doesn't.
- [ ] Routines tab → tap an exercise: personal bests, graph, recent sets.
- [ ] Graph: switch what's shown and the range, then tap and drag to read points.
- [ ] Set a goal and check the dashed line; change it, then remove it.
- [ ] Open a past workout, raise a set's weight above your best, and the record updates. Change it
      back and it goes back.
- [ ] Today calendar: gym days are filled in, and the "this week" count is right. Tap one to open it.
- [ ] Tap an empty past day → pick a routine. A finished workout for that day opens, ready to adjust.
- [ ] Switch units in Settings: records, graph labels and goals all convert.

## Stage 5 checklist (0.6.0)

Back up first (database upgrade).

- [ ] Body tab → **Add reading**: enter the sample sheet (71 kg, muscle 46%, fat 20%, hydration 59%),
      dated 8 Nov 2026 via **Change date**. Save.
- [ ] Add a second reading with a different date. "Latest" shows the change since the first.
- [ ] Graphs: one small graph per reading. Hide one, change the range, set a goal weight, then remove it.
- [ ] Tap a history entry: change a value, save, and check the graph updates. Delete an entry.
- [ ] Manage readings: add "Bone mass" (mass), rename Hydration, hide one, then show it again.
- [ ] Switch body weight between st & lb and kg: values and goals convert; nothing else changes.
- [ ] Back up, restore: body readings come back.

## Result sheet import checklist (0.7.0)

- [ ] Aeroplane mode on. Body tab → **Import result sheet** → choose the sample screenshot.
      Weight 71 kg (11 st 2.5 lb), muscle 46%, fat 20%, hydration 59%, dated 8 Nov 2026, all filled in.
- [ ] Nothing appears in History until you tap **Save**. Back out instead and check nothing was saved.
- [ ] **Take a photo** of a real sheet (or the screen). Check the values, correct any that are wrong, and save.
- [ ] A photo with no readings shows a message, and you can still type the values in.

## Themes checklist (0.8.0)

- [ ] Settings → Theme: switch between Dark academia and Candy pink, each in Light and Dark.
- [ ] Candy pink → Pattern: try all eight. Text stays easy to read on each.
- [ ] Accent colour → Change: drag in the square and along the hue bar, type a hex code such as #2E9E8F,
      then **Theme colour** to reset.
- [ ] Buttons: Candy pink ones sink onto their edge when pressed. Dark academia ones dip slightly.
- [ ] Look through every screen (workout, rest, graphs, body, calendar) in each theme for anything
      hard to read, and send screenshots of anything that looks off.

## Colours and icon checklist (0.8.1)

- [ ] After installing, find Exercitium in the app drawer (re-add it to the home screen if the old icon has gone).
      The icon is a plain dumbbell.
- [ ] Settings → Colours: change the background, text and icons. Changes show straight away.
- [ ] Switch to the other mode (light or dark): its colours are unchanged. Switch back: your changes are still there.
- [ ] Make the text nearly the same as the background: the "Hard to read" warning appears. **Reset all colours** fixes it.
- [ ] Switch theme, leave the app (Home), and the icon changes to match. Switch back and it changes back.

## Feels alive checklist (0.9.0)

Make a backup first (Settings → Back up now). This version upgrades the database.

- [ ] Vibrations feel right on each phone. If one feels nothing, turn on touch vibration in the phone's own
      sound and vibration settings, then try Settings → Effects and vibration → Light, Full and Heavy.
- [ ] Drag the pin on the weight stack, then type a weight that isn't on it. It slots in as a gold plate.
      Log the set, come back to the exercise later: the plate is still there.
- [ ] ⋮ on an exercise → try Stack, Dial and Buttons. The others keep their own.
- [ ] While resting, drag the ring's rim. The rest changes, and the notification changes with it.
- [ ] Beat a personal best, and finish a workout. Then turn effects off and check you get short messages instead.
- [ ] Candy pink: the new lights and plates are off to begin with, and confetti and hearts are as they were.
- [ ] Swipe between exercises, and swipe a set left in the overview to delete it, then Undo.
- [ ] A one-minute rest with the light on: check it isn't distracting, and that the phone doesn't get warm.

## After the stress test (0.9.1)

- [ ] Oppo only: Settings → Apps → Exercitium → allow auto-launch, so a timer can carry on after a restart.
- [ ] Start a rest, swipe the app away and lock the phone. Does it alert on time?
- [ ] The same, after leaving the phone untouched for an hour first.
- [ ] Start a four-minute timer and restart the phone. After unlocking, does it still end?
- [ ] Back up to where you normally save. It should say "Backup saved".
- [ ] Start a plank, lock the phone, press Stop on the notification. The set is ticked with the time held.
- [ ] Rest for two minutes with the edge light on. Does the phone get warm?
- [ ] Photograph a real result sheet and check every value.

## Themes and liquid glass checklist (0.10.0)

1. Settings, Appearance: pick each of the four themes. The app icon changes to match.
2. In Abyss and Ribbon, open a workout and slide the weight up and down. Do a set, then wind the rest round with a finger.
3. Turn on Liquid glass. Tilt the phone: the light on the edges should move. Slide the weights, switch tabs and press the buttons.
4. Leave a workout open with glass on for ten minutes. Note whether the phone gets warm or movement stutters.
5. Turn off "All effects" (Settings, Effects and vibration). The jellyfish and ribbon should hold still.
6. Turn Liquid glass off again: Dark academia and Candy pink should look as they did in 0.9.2.
