Mibby 0.1.0 bug, edge-case and improvement checklist
====================================================

Found by reading the full source on 2026-12-26.

Status on 2026-12-27: items 1-38 are fixed in source. `assembleDebug`,
`testDebugUnitTest` and the unsigned `assembleRelease` build passed. Nothing is
device-tested yet.
All text is now in `strings.xml`. Release now uses R8 and resource shrinking,
so check the release APK on a device. The direct battery-exemption permission
was removed; the button now opens the system battery optimization list.

Service and engine
------------------
[x] 1. `startForeground()` failure can crash the service.
       `AudioEngineService.startEngine()` sets `isForeground = true` and calls
       `startForeground()` with no try/catch. Android 12+ foreground-service
       restrictions, a revoked permission or a bad service type can throw
       `ForegroundServiceStartNotAllowedException`, `SecurityException` or
       `IllegalStateException`. The exception is uncaught and the app crashes.
       Fix: catch start failures, reset `isForeground`, publish an error state,
       and stop the service. Also catch `ContextCompat.startForegroundService`
       failures in `AudioEngineService.start()`.

[x] 2. `onStartCommand` returns the wrong restart value for a null intent.
       The `else` branch launches a coroutine to read `masterEnabled`, then
       returns `START_NOT_STICKY` because `isForeground` is still false. If the
       process dies before the coroutine starts the engine, Android will not
       restart it. Fix: return `START_STICKY` when the stored master flag is
       enabled, or decide synchronously before returning.

[x] 3. The engine does not auto-start after a bind or a cold app launch.
       `MibbyApp` binds the service with `BIND_AUTO_CREATE`, but `onStartCommand`
       is not called. If DataStore has `masterEnabled = true` (after a restore
       or a service teardown), the UI shows the switch off and the effects do
       not run. `engineState.running` also ignores `settings.masterEnabled`.
       Fix: decide one source of truth. Either start the engine from the
       activity when `masterEnabled` is true, or clear the flag when the
       service stops unexpectedly.

[x] 4. `startEngine()` applies effects twice on every start.
       It launches `repository.update { masterEnabled = true }` and then calls
       `applyAndNotify(repository.settings.first())`. The `settings.collect`
       collector also sees the update and calls `applyAndNotify` again. Fix:
       let one path apply the settings, or compare the new audio settings with
       the last applied values.

[x] 5. Every setting change re-applies all audio effects and updates the notification.
       `settings.collect` applies effects for theme, accent and dynamic color
       changes too. `repository.update` always writes every key. Fix: keep UI
       preferences separate from audio preferences, or only apply when an
       audio field changes.

[x] 6. `onDestroy()` leaves `masterEnabled` true after a system teardown.
       Release of the effect manager does not write the master flag back.
       Combined with item 3, a later launch can show "off" with a stored "on"
       value. Fix: update the flag in `onDestroy` when the engine was running,
       or make state recovery explicit.

[x] 7. Audio effects and the device monitor start when the app only binds.
       `AudioEngineService.onCreate()` constructs all four effects and starts
       `AudioDeviceMonitor` on the main thread. `MibbyApp` binds on every
       launch, so Mibby attaches to session 0 even when the master switch is
       off. This can conflict with other equalizer apps and adds startup work.
       Fix: initialize effects lazily when the engine starts (on a background
       dispatcher), and stop the monitor when it is not needed.

[x] 8. Effects are never retried after an init failure.
       `unavailableReasons` is filled once in `AudioEffectManager.init`.
       A failed effect stays unavailable until the process restarts, even if
       the output device or audio server changes. Fix: retry failed effects on
       engine start and after a device route change.

[x] 9. No `AudioEffect` control/status listeners.
       If another app takes control of session 0 or the platform disables an
       effect, `engineState.activeEffects` stays stale and the UI still shows
       the effect as active. Fix: register `OnControlStatusChangeListener` and
       `OnEnableStatusChangeListener`, then refresh the state.

[x] 10. Notification content intent has no single-top behavior.
        `PendingIntent.getActivity` opens `MainActivity` without
        `FLAG_ACTIVITY_SINGLE_TOP` or a `singleTop` launch mode. Tapping the
        notification while the app is open can create a second activity.
        Fix: add the flags or set `android:launchMode="singleTop"` on the
        activity.

[x] 11. Notification action has a zero icon resource.
        `.addAction(0, "Turn off", stopIntent)` passes `0` as the icon. Some
        versions do not show a proper action icon. Fix: use `ic_stat_mibby` or
        remove the action icon in a supported way.

[x] 12. `AudioEngineService.stop(context)` uses `startService()`.
        Starting a background service from a future background caller (tile,
        receiver) can throw `IllegalStateException` on Android 8+. Fix: guard
        and fall back to `stopService()`, or send an explicit intent from a
        foreground context only.

Audio effects and DSP
---------------------
[x] 13. Effects are hardcoded to two channels.
        `CHANNEL_COUNT = 2` in `AudioEffectManager` builds a stereo
        `DynamicsProcessing` config for every output. On a mono route or a
        device that rejects the variant, construction fails and Dynamics is
        marked unavailable. Fix: build the config from the output device
        channel count, and fall back to a mono config if construction fails.

[x] 14. Slider moves write DataStore and re-apply all bands on every event.
        Each `onValueChange` calls `onUpdateSettings`, which writes all
        preferences to disk and runs `AudioEffectManager.apply` (all EQ bands)
        for every pointer event. This can cause jank, disk writes and audio
        zipper noise. Fix: keep a local value while dragging, write and apply
        on `onValueChangeFinished` (or debounce), and apply only changed
        effects.

[x] 15. Equalizer is disabled after writing band levels.
        `applyEqualizer()` calls `setBandLevel` for every band even when
        `eqEnabled` is false, then disables the effect. This is wasted work on
        every settings update. Fix: skip band writes when the equalizer is
        off, or only write when values changed.

[x] 16. Only one error string is kept.
        `lastError` is overwritten by any effect failure and is cleared at the
        start of `apply()`. If two effects fail, the user only sees the last
        one; if an effect fails while disabled, no error is shown. Fix: keep a
        per-effect error map and show it next to the affected control.

[x] 17. `disableAll()` does not clear active effect state or listeners.
        After the master switch is turned off, `_engineState` is rebuilt with
        an empty active list, which is correct, but any future effect status
        listener approach (item 9) must also clear its cached state. Minor now,
        but check it when item 9 is fixed.

[x] 18. `releaseQuietly()` catches only `Exception`.
        Init and runtime paths catch `Throwable`, but release catches
        `Exception` only. An `Error` from `release()` would leak and crash
        during `onDestroy`. Fix: catch `Throwable` for consistency.

Device monitor
--------------
[x] 19. The "active" output device is guessed by priority, not by the real route.
        `AudioDeviceMonitor.readCurrentDevice()` takes the minimum priority
        from all connected outputs. The current route is not available from
        `getDevices()` alone. During a call, for example, the speaker is still
        connected while audio uses the earpiece, so the card can show the
        speaker. Fix: document this limit, or use routing APIs where possible
        (for example `AudioManager.getCommunicationDevice()` when in
        communication mode) and re-check on route changes.

[x] 20. `eqInfo` is not refreshed after device or effect changes.
        `_eqInfo` is set once in `onCreate()`. `deviceInfo.drop(1)` re-applies
        effects but does not update the equalizer band info. If the band list
        changes, sliders stay on the old frequencies. Fix: update `_eqInfo`
        after device changes and after any effect re-initialization.

Settings and persistence
------------------------
[x] 21. Stored values are not clamped or checked for NaN on load.
        `SettingsRepository.toSettings()` trusts saved values.
        `bassStrength`, `loudnessGainMb`, `dynamicsInputGainDb` and
        `eqBandLevels` can be out of range or `NaN` from a tampered or old
        preferences file. Sliders use these values directly. Fix: clamp and
        finite-check every value in `toSettings()`.

[x] 22. `updateSettings()` calls are dropped while the service is not bound.
        `MibbyApp.updateSettings` does `service?.updateSettings(transform)`.
        During the first frames after launch, or if binding fails, all UI
        changes are lost with no feedback. Fix: write through a repository
        instance held by the activity/ViewModel, or queue changes until the
        service connects.

[x] 23. The initial UI frame shows default settings, not stored settings.
        `settings.stateIn(..., SharingStarted.Eagerly, MibbySettings())` emits
        defaults first. The UI can briefly show defaults before DataStore
        emits. Fix: use a loading state or the stored values as the initial
        value.

[x] 24. `SettingsScreen` hardcodes version and package name.
        About shows `"Version" -> "0.1.0"` and
        `"Package" -> "com.trizon.mibby"`. These can drift from Gradle.
        Fix: read `versionName` and `packageName` from `PackageManager` or
        enable `BuildConfig`.

[x] 25. Battery optimization exemption is a Play policy risk.
        `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` and
        `ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` are used for an audio
        effects app. Google Play restricts this permission to specific use
        cases. Fix: confirm the policy, or use
        `ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS` to send the user to the
        list without the direct request.

UI
--
[x] 26. System bar icons can have the wrong contrast with a forced theme.
        `enableEdgeToEdge()` in `MainActivity` picks light/dark icons from the
        system, while the app can force Light or Dark in `MibbyTheme`. If the
        app theme differs from the system, status bar icons can be invisible.
        Fix: update `WindowInsetsControllerCompat.isAppearanceLightStatusBars`
        and `isAppearanceLightNavigationBars` from the chosen theme.

[x] 27. The XML window background is dark in light mode.
        `values/themes.xml` sets `windowBackground` to `#17130F` for both
        modes. A light-theme launch can flash dark before Compose draws.
        Fix: add `values-night/themes.xml` or use a mode-aware window
        background.

[x] 28. `ControlSlider` local state can desync.
        `sliderValue` is remembered without a key. If the value range or the
        list of sliders changes (equalizer band count, device change), a
        remembered value can be outside the new range. If the slider becomes
        disabled while dragging, `dragging` can stay true and block external
        updates. Fix: key the state, coerce to the current range, and reset
        `dragging` when `enabled` becomes false.

[x] 29. Equalizer message is wrong when the effect is unavailable.
        `EqualizerControls()` shows "Turn on Equalizer to adjust bands." even
        when the equalizer is unavailable and its chip is disabled. It also
        shows a list of unavailable effects above. Fix: show a specific
        "Equalizer is not available on this device" message when
        `available == false`.

[x] 30. Equalizer sliders are positional.
        `freqs.forEachIndexed` has no `key(frequencyHz)`. If the band list
        changes, Compose can reuse a slider's state for a different band.
        Fix: wrap each slider in `key(frequencyHz)`.

[x] 31. Accessibility and icons.
        Bottom navigation uses text glyphs `"♫"` and `"⚙"` as icons, and
        sliders have no merged semantics label. TalkBack may not announce the
        slider name, and glyph rendering depends on the font. Fix: use
        Material icons and add `semantics { contentDescription = ... }` or
        `Modifier.semantics` to sliders.

[x] 32. All UI text is hardcoded in Kotlin.
        Only `app_name` is in `strings.xml`. The notification and all screens
        use English literals. Fix: move user-visible text to string resources
        for translation and consistency.

[x] 33. Unavailable-effect note can be long.
        The "Not available on this device" text joins every reason on one
        column with no ordering or wrapping control. On a small screen with
        all four effects unavailable it takes a lot of space. Consider a
        compact summary or a dialog. Low priority.

Build, CI and release
---------------------
[x] 34. Release build is not minified.
        `build.gradle.kts` has `isMinifyEnabled = false` and no resource
        shrinking. Sui enables R8 and `isShrinkResources` for release. Turning
        this on needs a release-build and on-device check first.

[x] 35. No dependency verification or wrapper checksum.
        The wrapper has `distributionSha256Sum` (same Gradle 9.9.3 hash as Sui).
        `gradle/verification-metadata.xml` is generated with all 374 components
        from a full release and unit-test build.

[x] 36. No tests.
        There are no unit tests for `SettingsRepository.encodeBands`/`decodeBands`,
        `EqualizerPresets.gainsMb`, `ThemeMode`/`AccentColor` parsing, or the
        device priority order. Add plain JVM unit tests for these pure
        functions.

[x] 37. `.gitignore` misses `.kotlin/` and `dist/`.
        A local release-copy folder or Kotlin build cache could be committed.
        Fix: add both entries.

[x] 38. `values/colors.xml` has an unused `mibby_accent` color. Minor cleanup.

Already good
------------
- No network permission and no exported service. `MainActivity` is the only
  exported component and is launcher-only.
- PendingIntents are explicit and immutable.
- `allowBackup=true` only backs up preferences; no secrets are stored.
- DataStore band encoding skips malformed entries safely.
- Effect init/runtime failures are caught as `Throwable` and shown in the UI.
- Slider `ControlSlider` keeps local drag state so async DataStore updates do
  not move the thumb during a drag.

Signing and APK naming ported from Sui (done)
---------------------------------------------
[x] 39. `app/build.gradle.kts` now has a `release` signing config that reads
        `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`
        from the environment, like Sui. If `KEYSTORE_FILE` is not set, the
        release build is unsigned.
[x] 40. `.github/workflows/android.yml` now mirrors Sui:
        - builds `assembleRelease` with JDK 21 and API 37.1;
        - decodes `secrets.ANDROID_KEYSTORE_BASE64` to a temporary keystore on
          non-PR events, and leaves PR builds unsigned;
        - passes the signing secret variables from GitHub secrets;
        - writes Gradle output to `gradle-build.log`, and on failure emits
          readable annotations and uploads the log;
        - reads `versionName` from `app/build.gradle.kts`, copies the APK to
          `dist/Mibby-<version>.apk`, and uploads it as the `Mibby-<version>`
          artifact.
[x] 41. `.gitignore` now ignores `.kotlin/`, `dist/` and `*.log`.

Required GitHub secrets for signed CI builds:
`ANDROID_KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.
Without them, push builds fail at the "Decode keystore" step and PR builds are
unsigned, same as Sui.

Not checked: no Gradle build, lint or CI run was done for the signing change.
Run a release build after adding the secrets, and confirm the release APK
installs and applies effects.
