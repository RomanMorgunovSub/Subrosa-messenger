# Audit Target

*The frozen reference point for the first external audit. If you're reviewing this project later
than the date below, ask for a fresh `AUDIT_TARGET.md` rather than assuming `main` still matches
this — the whole point of this file is to stop the target from moving mid-review.*

**Tag immutability policy (external review 2026-08-27, DOC-06):** this tag was moved twice during
internal prep — first to include `AUDIT_SETUP.md`/`KNOWN_SECURITY_ISSUES.md`, then again to
include a real security fix (recovery-code entropy, see Known Issues below) found by a
documentation-level review before this package was ever handed to an actual external auditor.
Both moves happened before external handoff, which is the only reason they're acceptable — moving
a tag *after* an auditor has started reviewing it is not okay. **Going forward: once this tag is
actually sent to an external reviewer, it does not move again.** Anything found after that point
gets a new tag (`audit-2026-08-rc2`, or `audit-2026-09` for a later full re-review), never a
rewrite of this one.

| Field | Value |
|---|---|
| Source | Browse: https://subrosamessenger.com/code/subrosa/ — clone: `git clone https://subrosamessenger.com/git/subrosa.git` (read-only mirror, self-hosted since 2026-11-26; the GitHub account is suspended and under appeal). The audit target itself is published as an archive: https://subrosamessenger.com/subrosa-src-audit-2026-08.tar.gz (SHA-256 `fd3d2c37caa5ca85bf773a6ee23a42f7f798caa30170435a1e6cb1f28833264b`), which is `git archive` of the tag below. Release `v1.1.4` and the later deployment fixes are separate archives and are *not* the audit target. |
| Commit | see `git rev-list -n 1 audit-2026-08` at handoff time — intentionally not hardcoded here to avoid the self-referential chicken-and-egg problem of a file needing to name the commit it's part of. |
| Tag | `audit-2026-08` |
| Android `versionCode` / `versionName` | 3 / 1.0 |
| Server version | not independently versioned — tracked by commit hash above (`Server/server.py`) |
| Dependencies lock state | `Server/requirements-lock.txt` — exact pinned versions, verified against both a clean local install and the actual production VPS. `Server/requirements.txt` (the deployment-facing file) still uses `>=` ranges deliberately; use the lock file when reproducibility matters, per [AUDIT_SETUP.md](AUDIT_SETUP.md). Android dependencies are exact-pinned in `app/build.gradle.kts` / `gradle/libs.versions.toml` already. |
| CI status at this commit | All required checks were green when the tag was cut (Build, Semgrep SAST, CodeQL × 2, Server syntax check, Server security regression tests, Gitleaks). **A third party cannot currently verify that.** The run logs lived in GitHub Actions, and the account holding them was suspended on 2026-11-22; the appeal is open. CodeQL and OpenSSF Scorecard are GitHub-only and are not running anywhere at present. Treat this row as an unverified claim until the account is restored or the checks are re-run elsewhere. |
| Date | 2026-08-27 |

## What's included at this commit

- Android client (`app/`) — Kotlin/Compose, AGP 9.1.1, compileSdk 37.
- Server (`Server/server.py`) — Python/asyncio/websockets 17.x.
- CI/SAST pipeline — see `docs/CI_SAST_PLAN.md` for what's configured and why.
- Security regression tests — `Server/tests/test_security_invariants.py` (8 protocol-level
  invariants) and `app/src/test/java/com/subrosa/messenger/GroupManagerTest.kt` (9 group-authorization/
  rotation invariants, Robolectric-backed).
- `docs/SECURITY_MODEL.md`, `docs/THREAT_MODEL.md`, `docs/SCOPE.md`, `docs/AUDIT_SETUP.md`,
  `docs/KNOWN_SECURITY_ISSUES.md` — written same session as this tag, cross-checked against the
  actual code rather than summarized from prose. Revised once already after an external
  documentation-level review (2026-08-27) found real issues — see
  `docs/KNOWN_SECURITY_ISSUES.md`'s "This session" section for what changed, including one actual
  code fix (recovery-code entropy, 40→80 bits) that review surfaced, not just a wording issue.
- `Server/requirements-lock.txt` — exact dependency versions, added after the same review flagged
  that `>=`-ranged `requirements.txt` alone doesn't make a tagged commit's dependency graph
  reproducible.

## Explicitly not included / known-incomplete at this commit

- Desktop client — not published in this repository (`/desktop/` gitignored).
- Protocol-level attack scripting (fuzzing / negative-input test suite) — see `docs/TODO.md`,
  "Протокольное тестирование сервера" — not started.
- `websockets` 12→17 / production-VPS Python 3.10→3.11 migration — done and verified live this
  session, but not captured in any automated CI check (a manual VPS operation, out of CI's reach
  by nature).

## How to reproduce this exact state

The public repository is temporarily unavailable, so `git clone` / `git checkout audit-2026-08` do not
work right now. The tag is published as an archive instead:

```bash
curl -fLO https://subrosamessenger.com/subrosa-src-audit-2026-08.tar.gz
echo "fd3d2c37caa5ca85bf773a6ee23a42f7f798caa30170435a1e6cb1f28833264b  subrosa-src-audit-2026-08.tar.gz" | sha256sum -c
tar xzf subrosa-src-audit-2026-08.tar.gz && cd subrosa-audit-2026-08
```

It unpacks the tree of commit `759b26fbce2e2604c4f680eaf6af98d14539db56`. Because the archive is built from the tag, the
copy of this file inside it cannot name its own commit — that is why the Commit row above sends you
to `git rev-list`; with the archive, the commit id in this paragraph is the answer. The checksum is
served by the same host as the archive, so it detects a corrupted or swapped download and nothing
more; `git archive` is also not bit-reproducible across git versions, so treat the checksum as
naming this file and the commit id as naming the tree.
