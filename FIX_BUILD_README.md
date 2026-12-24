# Fix Build: `feat/monika-real-features` (PR #33)

## Status

- Branch: `feat/monika-real-features` (PR #33, base `main`)
- Last commit with build fixes: `2de62f5` (on top of `7db8f2a`)
- **Compile is NOT verified yet.** The fixes were checked statically (grep and brace checks) in an environment without the Android SDK. CI is the source of truth.
- Next step: push the branch and read the Actions log (see "Push and check CI").

## Pinned environment (do not change without a reason)

| Item | Value |
|---|---|
| Gradle (CI log) | 8.2 |
| Kotlin | 1.9.22 |
| Compose compiler extension | 1.5.8 |
| Compose UI | 1.6.0 |
| Compose Material3 | 1.2.0 |
| activity-compose | 1.8.2 |
| lifecycle-runtime-ktx | 2.7.0 |
| compileSdk / targetSdk | 34 |
| minSdk | 26 |
| jvmTarget | 17 |

## Errors from the failing CI run and how they were resolved

| Error (from CI log) | File | Resolution |
|---|---|---|
| `Unresolved reference: Locale` | MainActivity.kt | `import java.util.Locale` |
| `Unresolved reference: LANGUAGE_HINDI` / `LANGUAGE_ENGLISH_US` | MainActivity.kt | These constants do not exist in `TextToSpeech`. Replaced with `java.util.Locale`. |
| `Unresolved reference: availableVoices` | MainActivity.kt | Removed the dependency on the voice list. |
| `Unresolved reference: IntentResult` | MainActivity.kt, DeviceActionHandler.kt | Class is defined in `ai/IntentParser.kt`. Import added. |
| `'when' expression must be exhaustive` | MainActivity.kt | Branches for `Action`, `ReplyOnly`, `Error` |
| `CATEGORY_APP_LAUNCHER`, `ACTION_BLUETOOTH`, `ACTION_MEDIA_PLAY_FROM_SEARCH`, `getTorchMode` | DeviceActionHandler.kt | Removed or replaced. Torch uses `CameraManager.setTorchMode`. |
| `Unresolved reference: isAnswerCallEnabled` | DeviceActionHandler.kt | Removed. Call control uses `TelecomManager`. |
| `ContentScale`, `RoundedCornerShape`, `rememberInfiniteTransition`, `lifecycleScope`, `HapticFeedbackConstants`, `layer`, `FloatProp`, `renderEffect`, `createBlurRenderEffect` | MonikaHomeScreen.kt, MonikaAvatar.kt | Imports added (`androidx.compose.ui.layout.ContentScale`, `androidx.compose.foundation.shape.RoundedCornerShape`, `androidx.compose.animation.core.rememberInfiniteTransition`, `androidx.lifecycle.lifecycleScope`) or the code was removed. Blur helpers were removed. |
| `listening`, `onTalk` unresolved, `@Composable` missing | MonikaHomeScreen.kt | Parameters declared and annotations fixed on `ChatScreen`, `NavItem`. |
| `Int.times` overload ambiguity | MonikaHomeScreen.kt | Not present in the current code. |

Extra fix (runtime, not compile): `DeviceActionHandler.endCall()` returns early below API 28, because `TelecomManager.endCall()` is not available on API 26-27. Commit `2de62f5`.

## Verify locally before pushing

Run these from the repo root. Each check should print nothing or `0`.

```bash
# Identifiers that must no longer exist
grep -rn "LANGUAGE_HINDI\|LANGUAGE_ENGLISH_US\|availableVoices\|CATEGORY_APP_LAUNCHER\|ACTION_BLUETOOTH\|isAnswerCallEnabled\|getTorchMode\|createBlurRenderEffect\|FloatProp" app/src/main/java || echo "OK: none"

# android.speech.tts.Locale does not exist, so it must not be used
grep -rn "android.speech.tts.Locale" app/src/main/java || echo "OK: none"

# Brace and parenthesis balance per Kotlin file
python3 - <<'PY'
import re, pathlib
for p in pathlib.Path("app/src/main/java").rglob("*.kt"):
    s = pathlib.Path(p).read_text(encoding="utf-8")
    t = re.sub(r'"(?:\\.|[^"\\\n])*"', '""', s)
    t = re.sub(r'//[^\n]*', '', t)
    b, q = t.count("{") - t.count("}"), t.count("(") - t.count(")")
    if b or q:
        print("UNBALANCED", p, "braces", b, "parens", q)
print("balance check done")
PY
```

## Push and check CI

```bash
cd ~/Monika-updated            # or the folder you extracted the zip into
git status
git push origin feat/monika-real-features
```

Then on GitHub: **Actions** → latest "Build APK" run on `feat/monika-real-features`.

- **Green:** the APK is built. Merge PR #33 into `main` after you test the APK on the phone.
- **Red:** go to the next section.

## If CI fails again

1. Copy the first few lines that start with `e:` from the log (file, line, message).
2. Open that file at that line. Check the import, then check that the API exists in the pinned library versions above.
3. Fix only the listed errors. No new features in this branch.
4. One commit per error group, then push and check CI again.

Rules of thumb:
- `TextToSpeech` has no `LANGUAGE_*` constants. Use `java.util.Locale`.
- Any Android API newer than `minSdk` (26) needs an `if (Build.VERSION.SDK_INT >= ...)` guard. Examples: `TelecomManager.endCall()` (28), `Settings.Panel` (29).
- Any Compose API that is not in Compose UI 1.6.0 must be replaced with an older equivalent.
- Unused imports only produce warnings. They do not fail the build.

## Known gaps (not compile errors, features still missing)

- `play_music` via a streaming app's search intent was removed.
- Liquid-glass blur helpers were removed. The look must be rebuilt with a compile-safe approach, for example the Haze library or a translucent fallback.
- Avatar redesign is waiting for a new art source. Do not use the old MMD-model frames in a public build.
- WhatsApp call answer, reject, and hang-up are not supported by Android or WhatsApp. This is by design.

## Prompt for OpenCode (fix only, no features)

```
Read FIX_BUILD_README.md. Fix only the compile errors listed in the newest failing CI log.
Do not add features, do not change the Worker, do not touch secrets or mmd_models/.
One commit per error group. After each commit, run the checks in the "Verify locally" section.
Stop and report when those checks pass, with the list of files you changed.
```
