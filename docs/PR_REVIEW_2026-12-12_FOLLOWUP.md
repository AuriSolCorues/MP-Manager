# PR review follow-up — 2026-12-12 (held cohort + #240/#241)

Follow-up to [PR_REVIEW_2026-12-12.md](PR_REVIEW_2026-12-12.md). Open at
session start: held #222, #224, #236, #238 plus new #240, #241. Also merged
the local unpushed UI-consistency `main` (16 commits) with `origin/main`
(clean `git merge-tree`, exit 0) and removed all stale local branches and
worktrees (every removed local branch tip was an ancestor of `origin/main`
or patch-equivalent per `git cherry`; two untracked leftovers from earlier
repair worktrees were archived outside the repo, not committed).

**Verdict: 5 merged (#222, #224, #236, #240, #241), 1 still held (#238).**
All merges are true merges pushed to `main`, so GitHub closes them as merged.

| PR | Verdict | Notes |
| --- | --- | --- |
| #241 | Merged after test fix | Logic reviewed clean. Its JVM test failed on this Windows host (`setWritable(false)` on a directory returns false / keeps `canWrite()`); test now assume-skips when the host ignores the directory write bit, plus a null guard in `isDirectlyAccessible`. Follow-ups (non-blocking): routing-level instrumented test; new-file-in-RO-dir and delete-in-RO-dir escalation gaps are pre-existing. |
| #240 | Merged after fixes | Dropped the `benchmark` build type (it leaked into `test`/`check`/`connectedAndroidTest` aggregates and CI, and escaped the archive pipeline filter). Release archive dirs now suffix opt-in flags (`-abisplits`/`-r8opt`) and `build-info.json` records `r8Optimize`, so default and opt-in mappings cannot overwrite each other. Accepted explicitly: AAPT2 resource-path shortening is now default for all variants (≈0.35% universal; logical names unchanged, `res/raw/keep.xml` protects drawables) — this reverses the old `gradle.properties` offline-inspection policy. R8 optimization and ABI splits remain opt-in; CI does not set them. No size artifacts were in the PR; claims are author-measured. |
| #222 | Merged after repair | Archive rewrite via `IncrementalZipUpdater` (zip4j fallback preserving method/time/dir entries); encrypted/split archives rejected up front as failed; APK `META-INF` signatures stripped; `Outcome.failed` propagated to the dialog (no success toast on failure); folder cancel caught; regex replacement pre-validated; symlink loops/escapes guarded; new `BatchTextReplaceEngineTest` (11 tests). |
| #224 | Merged after repair | Stacked on fixed #222. Same archive/outcome treatment in `AxmlBulkReplaceEngine` (claims scan via `ZipCompat.ArchiveReader`, bounded reads capped by header size); duplicate pool offsets deduped (shared inline entry, untouched bytes verbatim); two-unit UTF-16 lengths implemented for encode/decode; mode help text corrected (all pool strings, incl. tag/attribute names); new engine tests (7) + patcher tests extended (duplicate-offset, ≥0x8000 UTF-16). |
| #236 | Merged after repair | `libc++_shared.so` pinned deterministically: vendored the RocksDB-copy per ABI (symbol superset for both Rive and RocksDB on all ABIs; hashes match the `DatabaseRuntimeLibs` runtime pins) with a build-time SHA-256 verification task that fails packaging on mismatch. Size accounted: native floor +12.08 MiB APK / +30.44 MiB installed (universal). Rive MIT notice added (`AboutLibrary` + `assets/rive-MIT.txt`). Icon contract completed to 33 kinds (parser test, `ImageSlot.RIVE_ICON`, chooser label test, `builtInSpec` case). Failed thumbnails negative-cached; viewer captures keyed by original path; single synchronized Rive init. `strings.xml` union conflict resolved keeping both blocks. |
| #238 | **Still held** | Author addressed parts (gradle `-PresLocales` is genuinely opt-in; batch-extract dialog replaced; zh completion genuine) but re-review against the original conditions found: (1) render-path rollback semantics were deliberately inverted — render still persists channel-off on transient probe failures (throws/timeouts still cached as unavailable), needing an explicit maintainer decision; no real migration test (ordering bug: migrated flag set before seeding); `shell()` can still probe synchronously on first call and grant callbacks don't invalidate; AppOps fall-through, CommandShell Dhizuku gate and `StartupPrivileges` clearing remain; batch extract parallelizes unbounded on a cached pool, split-path truncation cleanup and cancelled-count reporting still broken, `APKLogger` still lost on single-item extract; zh `font_metrics_paint`/`partition_details_format` format-arg defects still present, string-governance gate lacks format-arg parity, and on the merged tree duplicates run 42 > budget 41 with 71 zh keys missing. Recommended slices and full fix list are in the session review; the PR touches `docs/UI_THEME_CONSISTENCY_PLAN.md` (the one textual conflict) — when it lands, its intake must preserve this plan's checkpoint and only append. |

## UI plan intake

`docs/UI_THEME_CONSISTENCY_PLAN.md` §3 intake updated: #222/#224 entered
Wave C (raw builders/programmatic layouts, `MpFields` migration and
draft/recreation gates open); #236 entered Waves F/C/A (viewer spinners,
thumbnail jank/negative-cache behavior, 33-kind chooser/pack coverage gates
open). #240/#241 add no UI. #238 surfaces stay pending until it lands.
Merging completes none of these migrations.

## Verification (final combined tree)

- Targeted JVM tests for every merged PR area (`BatchTextReplaceEngineTest`,
  `AxmlStringPoolPatcherTest`, `AxmlBulkReplaceEngineTest`,
  `ThemePackParserTest`, `LocalThemesTest`, `FileIconSpecTest`,
  `RiveThumbnailCacheTest`, `RiveSupportTest`,
  `AccessManagerAccessibilityTest`, `WebProjectDetectorTest`):
  **111 tests, 0 failures, 0 errors, 1 skipped** (Windows directory
  write-bit assumption) — `.\gradlew.bat :app:testLiteDebugUnitTest --tests ...`
  exit 0, BUILD SUCCESSFUL.
- Full JVM suite: **1802 tests, 5 failed, 9 skipped**, exit 1 only from the
  five failures verified pre-existing on the pre-merge tree
  (`DirSizeCacheTest`, `ToolRegistrySidebarDefaultsTest`,
  `MpioServeProtocolTest`, `ShizukuDirStatParseTest`,
  `ShizukuListingCacheTest`). No new deterministic failures.
- `:app:assembleLiteDebug :app:assembleLiteDebugAndroidTest -PeditorRegressionBuild`
  exit 0; `:app:assembleFullRelease` exit 0 with the release archive pipeline
  producing `release-optimization/1.1.4-14-<sha>/…` and `build-info.json`
  recording `r8Optimize` (archive dir removed after inspection; git-ignored).
- Instrumented on `medium_phone_2(AVD) - 12` (regression package):
  `ThemeEditorDialogInstrumentedTest` + `WebPreviewDialogsInstrumentedTest`
  **7/7 passed, 0 skipped** — `connectedLiteDebugAndroidTest` exit 0,
  BUILD SUCCESSFUL in 3m 36s. This also exercises the pinned-`libc++`
  verification task in the liteDebug packaging.
- `git diff --check` clean on all merge/fix commits (fixer lanes verified
  per-commit ranges; final docs commit checked before push).

Not run: rooted/Shizuku/Dhizuku device paths (#238 owns that risk; #241's
routing needs a privileged device check), Rive+RocksDB dual-load on a
physical arm64/x86_64 device (the pinned-copy superset argument is static
symbol evidence; no sample `.riv` was available on the emulator), real
TalkBack.
