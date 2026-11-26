# Release checklist

Every item is a command and an expected result. The outputs shown were produced
on 2026-11-19 at `HEAD` = `d45c623` (v1.1.2 + the desktop-installers workflow),
on the maintainer's Windows 11 machine. Nothing in this list signs anything;
signing stays on the maintainer's machine (see `release-checksums.yml`).

Run from the repository root in Git Bash. Paths in this repository contain
Cyrillic and a space, so **always quote them**.

## 1. Clean Android build under F-Droid conditions

F-Droid builds from source with its own key and without `local.properties`,
keystore or `app/google-services.json`. Reproduce that in a worktree:

```bash
git worktree add /tmp/fdroid-check HEAD
cd /tmp/fdroid-check
export ANDROID_HOME="<path of your Android SDK>"   # no local.properties here, so say where the SDK is
./gradlew assembleFossRelease -PsubrosaAllowUnpinnedRelease=true
```

Expected: `BUILD SUCCESSFUL` and
`app/build/outputs/apk/foss/release/app-foss-release-unsigned.apk`.

Result on 2026-11-19: `BUILD SUCCESSFUL in 1m 54s`, `48 actionable tasks: 48 executed`.

Clean-up note (Windows): `git worktree remove` can fail with *Filename too long*
on the build tree. Empty the directory with `robocopy <empty-dir> <worktree> /MIR`
first, then remove it and run `git worktree prune`.

## 2. No leaked log strings in the release APK (S14-1)

The v1.1.0 release APK wrote "who messaged whom, when" to the device log
(`S14-1`); it was found by searching the *published artifact* for strings, not by
reading source. Repeat that search on every release candidate, and run the same
search on a debug build to prove the search can see anything:

```bash
python tools/check_apk_strings.py <release.apk> --absent "ОТПРАВЛЕНО" "ПОЛУЧЕНО" "соответствует отпечатку (получено"
python tools/check_apk_strings.py <debug.apk>   --present "ОТПРАВЛЕНО" "ПОЛУЧЕНО" "соответствует отпечатку (получено"
```

Tool choice: `tools/check_apk_strings.py` reads `classes*.dex` straight out of the
APK with Python's `zipfile`; it needs no Android tooling. (This machine also has
`dexdump.exe` in `build-tools/`, and no `strings`; the Python tool is the one that
was actually used.)

Result on 2026-11-19 (release = worktree build from step 1, debug =
`app-foss-debug.apk`):

```
release: 3 dex file(s)
  [OK] expected absent: 'ОТПРАВЛЕНО' -> 0 occurrence(s)
  [OK] expected absent: 'ПОЛУЧЕНО' -> 0 occurrence(s)
  [OK] expected absent: 'соответствует отпечатку (получено' -> 0 occurrence(s)
debug: 7 dex file(s)
  [OK] expected present: 'ОТПРАВЛЕНО' -> 3 occurrence(s)
  [OK] expected present: 'ПОЛУЧЕНО' -> 3 occurrence(s)
  [OK] expected present: 'соответствует отпечатку (получено' -> 1 occurrence(s)
```

Release and debug give different results, so the check works.

**Two strings are deliberately NOT in the search list.** An earlier version of
this task also listed `anon_token` and `отпечат`. In the release APK they match
legitimate content, so they would fail every release:
`anon_token` occurs in the SharedPreferences key `anon_token_store` and the JSON
field `anon_tokens`; `отпечат` occurs in UI text ("Ваш отпечаток", "сравните
отпечаток при личной встрече…"). They appear in debug and release alike
(`anon_token`: 2 and 2), so they cannot distinguish the two. A check that fails
on every build gets ignored, which is worse than not having it.

Not a discriminator either: `Landroid/util/Log;` is present in the release dex
(2 occurrences, library code), so "no `Log` class" cannot be asserted.

## 3. Version numbers agree

```bash
grep -nE 'versionCode = |versionName = ' app/build.gradle.kts
grep -nE 'versionName:|versionCode:|commit:|CurrentVersion' fdroid/com.subrosa.messenger.yml
git rev-parse 'v1.1.2^{commit}'
git show "$(git rev-parse 'v1.1.2^{commit}')":app/build.gradle.kts | grep -nE 'versionCode = |versionName = '
```

Result on 2026-11-19: `versionCode = 6`, `versionName = "1.1.2"` in
`app/build.gradle.kts:156-157`; the recipe says `versionName: 1.1.2`,
`versionCode: 6`, `commit: f2fd0fef695eaf27d174e91d23cc8d6e1a694db4`,
`CurrentVersion: 1.1.2`, `CurrentVersionCode: 6`; and
`git rev-parse 'v1.1.2^{commit}'` is `f2fd0fef695eaf27d174e91d23cc8d6e1a694db4`,
the same commit, whose `app/build.gradle.kts` also says 6 / 1.1.2.

For the next release: bump `versionCode`/`versionName`, tag, then point the
recipe's `commit:` at the tag's commit. The recipe is checked against the tag by
the `git rev-parse` line above.

## 4. foss has no Google code, gms has

```bash
python tools/check_apk_strings.py <foss-release.apk> --absent com/google/firebase com/google/android/gms
python tools/check_apk_strings.py <gms-release.apk>  --present com/google/firebase com/google/android/gms
```

Result on 2026-11-19: foss worktree build: both absent (0 and 0). gms:
`com/google/firebase` 503, `com/google/android/gms` 939. (The gms APK here is the
existing `app-gms-release.apk` from 2026-11-11, not rebuilt at this `HEAD`;
rebuild it for a real release.)

## 5. Desktop installers

On a machine of the target OS, or via the workflow
`.github/workflows/desktop-installers.yml` (`workflow_dispatch` or a `v*` tag;
unsigned; artifacts are uploaded with a `SHA256SUMS`):

```bash
cd desktop && ./gradlew packageDistributionForCurrentOS
grep -n '^version = ' desktop/build.gradle.kts
```

Result on 2026-11-19, Windows, local run: `BUILD SUCCESSFUL in 58s`;
`Subrosa-1.0.2.exe` (329 394 176 bytes) and `Subrosa-1.0.2.msi` (328 778 376 bytes)
written to `C:\subrosa_desktop_build\compose\binaries\main\{exe,msi}\`;
`desktop/build.gradle.kts` says `version = "1.0.2"`, matching both file names.
`packageDeb` and `packageDmg` are skipped on Windows by design.

The installer's version is the **desktop** version (`1.0.2` today), which is a
separate number from the Android `versionName`.

Known: the Windows build declares the WebRTC native only for `windows-x86_64`
(`desktop/build.gradle.kts`); Linux and macOS installers are built from the same
code but this has never been run on those systems, so **calls on Linux/macOS are
unverified**.

## 5a. Per-ABI APKs (optional, and off unless asked for)

Native WebRTC ships for four ABIs while any one device runs one, which is 41 MB
of a 62 MB APK. Measured on the published 1.1.4 `foss` APK: `x86_64` 12.3 MB,
`x86` 11.8, `arm64-v8a` 11.0, `armeabi-v7a` 6.3, everything else 20.1.

Splitting is **off by default**, deliberately: a day-to-day debug build would
otherwise produce five APKs for no benefit, and F-Droid's builders pass no such
property, so what they build stays the single APK with version code 8 that the
pinned recipe expects. Turn it on for a release:

```bash
./gradlew assembleFossRelease -PsubrosaAllowUnpinnedRelease=true -PsubrosaAbiSplits=true
```

Result on 2026-11-22, measured with `aapt2 dump badging`:

| File | Size | versionCode |
|---|---|---|
| `app-foss-universal-release.apk` | 61.7 MB | 8 |
| `app-foss-arm64-v8a-release.apk` | 31.3 MB | 2008 |
| `app-foss-armeabi-v7a-release.apk` | 26.5 MB | 1008 |
| `app-foss-x86-release.apk` | 32.0 MB | 3008 |
| `app-foss-x86_64-release.apk` | 32.5 MB | 4008 |

Without the flag the output is one `app-foss-release.apk`, version code 8,
carrying all four ABIs — identical to what is published today.

**The version-code scheme.** The universal APK keeps the plain version code, so
the F-Droid recipe and the human-readable numbering never move. Each ABI adds a
fixed thousand, so the next release is 9, 1009, 2009, 3009, 4009. Within one ABI
the number always increases and no two releases can collide; an offset of +1..+4
would collide at the tenth release.

**Installing one ABI's APK over another is a downgrade** under this scheme and
Android refuses it. That is deliberate — a device on the arm64 build keeps
getting arm64 builds — but it means switching between them is an uninstall, and
anyone who publishes these has to say so.

Where each file goes:

- **F-Droid**: the universal APK, built without the flag. `fdroidserver` produces
  one APK per metadata entry, so a recipe cannot express a split.
- **The website** (`subrosa.apk`): the universal APK. One link that works on
  every device is worth more there than 30 MB saved, and the download page has
  no way to ask what ABI the visitor has.
- **GitHub release**: all five, named as above. Someone who knows their device
  can take half the download.

## 6. Checksums before upload

```bash
sha256sum <every artifact you are about to upload> > SHA256SUMS
```

Result on 2026-11-19:

```
58fbe3a1a6bfc849dfc32cd3fc60566d87edaa9a4e1eeea49f947f82cf30597f  app-foss-release-unsigned.apk
a25da3cd7855c64d294b7da7d9000e94ee7b9df7bd46fc7ac0d8e001b9057520  Subrosa-1.0.2.exe
7a4ec34e2dd1559b83fa2e5ccba9cfe7075b2bde9d1ee910f732b58fcf98d74f  Subrosa-1.0.2.msi
```

`release-checksums.yml` attaches `checksums.txt` after publishing; computing it
before upload means you can compare. These hashes are of this one build only:
the project does not claim reproducible builds, and a second build is not
expected to produce the same bytes.

## 7. Manual device check: disappearing messages keep their age (S13-1)

Not automatable here. On a device with the release build:

1. In a chat, set a short disappearing-message timer (e.g. 1 hour), send a message.
2. Open and close the chat every few minutes, and note the displayed time of
   the **older** messages.
3. The timestamps of older messages must stay different from each other and must
   not change when the chat is reopened; the message must disappear on schedule
   even though the chat was opened many times meanwhile.

The regression: `storedToMessage()` did not pass `timestamp`, so the default
`System.currentTimeMillis()` restarted every message's timer on every open.

Status: **not performed** as part of this checklist run (no device attached).

## Run record — 2026-11-26, v1.1.5 (Android versionCode 9, desktop 1.0.4)

Published to <https://subrosamessenger.com/>. Everything below was done on the
maintainer's Windows machine; the GitHub account is suspended, so no CI ran and
no GitHub release exists for this version.

| Step | Result |
|---|---|
| 1. Clean F-Droid-conditions build | **Not run.** The recipe entry for 1.1.5 is pinned to the tag; F-Droid's own builder is the next thing to exercise it. |
| 2. No leaked log strings | **Pass.** Release APK: `ОТПРАВЛЕНО` 0, `ПОЛУЧЕНО` 0, `соответствует отпечатку (получено` 0, across 3 dex files. Control on `app-foss-debug.apk`: 3, 3 — so the search can see them. |
| 3. Version numbers agree | **Pass.** `versionCode = 9` / `versionName = "1.1.5"`; the APK's own `output-metadata.json` says 9 / 1.1.5; the recipe says `versionName: 1.1.5`, `versionCode: 9`, `CurrentVersionCode: 9`, `commit: 6972e4dd264f30134c92ee9f7606af8b31407b87` = `git rev-list -n 1 v1.1.5`. |
| 4. foss carries no Google code | **Pass.** `com/google/firebase` 0, `com/google/android/gms` 0. The gms variant was not built for this release and is not published. |
| 5. Desktop installers | **Pass.** `packageDistributionForCurrentOS`, BUILD SUCCESSFUL in 46 s: `Subrosa-1.0.4.exe` 160 737 280 B and `Subrosa-1.0.4.msi` 160 121 288 B. Half the size of 1.0.2 because only the building OS's ffmpeg is bundled. Linux/macOS not built. |
| 5a. Per-ABI APKs | Not built; the website and F-Droid both take the universal APK. |
| 6. Checksums before upload | Computed locally, then re-computed on the server after upload and compared — identical for all four artifacts. |
| 7. Manual device check (S13-1) | **Not performed** — no device attached. |

Signing: `apksigner verify --print-certs` gives signer SHA-256
`21f0e8f3b8f587dfea8fad0a6a65843f5c930a741847bfbf6e5bd62e89c08deb`, the same
certificate as the published 1.1.4 APK, so 1.1.4 upgrades in place rather than
asking for an uninstall. The build needed
`-PsubrosaAllowUnpinnedRelease=true`: nothing sets `SUBROSA_CERT_PINS`, so
every release so far has shipped without certificate pinning. That is a real
gap, not a formality — it is listed here rather than buried in a build log.

Published artifacts, checksums as served:

```
96eb64f1920ed3c0331bf5a32706540a72770f651b60906f826bb3e18c901cf2  subrosa.apk / subrosa-1.1.5.apk
3be3e339b4068f1a0229d02b493338606c3ae673785a6e7860e080d81bcc22e4  Subrosa-1.0.4.exe
c00bd0d689e91fb7af8a8e374edd5776a9373c54cc4bd6e8037773acc770e547  Subrosa-1.0.4.msi
cbbf75b048e51591667c7aa8ca0da68be3169f4800032e84618db89bb0480bcd  subrosa-src-1.1.5.tar.gz
```

Post-publication verification, done the way a visitor would rather than by
trusting the upload: each file was downloaded back through Cloudflare and
hashed. The installer and the APK both matched, including `/subrosa.apk` with
no query string — the `max-age=300` rule added on 2026-11-20 did its job, and
the four-hour stale window that once served the previous APK under the new
hash did not reappear. Every checksum published before this release is
unchanged; `SHA256SUMS` is regenerated on the server from the files themselves
rather than hand-edited.

`subrosa.apk` necessarily changes hash on every release because the name is
stable. The identical bytes are therefore also published as
`subrosa-1.1.5.apk`, a name whose checksum will never change, for anyone who
wants to cite one.

## What is not solved, and the customer must be told

- **The Windows installer is not code-signed.** Without a code-signing
  certificate SmartScreen will warn the user at install time ("Windows protected
  your PC" / unknown publisher). A certificate costs on the order of $200–400 a
  year and is the owner's decision. Tell the customer before they install; do
  not describe the warning as normal for all software.
- **The build is not reproducible**, and CI builds are unsigned.
- **No external security audit has been done.** An F-Droid listing is not one.
