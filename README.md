# Monika

Monika is a female companion AI for Android. The app combines a full-body
anime character, conversational chat, voice input and a natural female voice.

## What is included

- **Full-body anime character** — head, hair, torso, arms, hands, skirt, legs
  and shoes are all visible. The old reactor-style treatment and close-up-only
  portrait are gone.
- **Live character animation** — breathing, floating, aura rings, sparkles,
  random blinking, conversational gestures and smooth expression transitions.
- **Working controls** — chat, microphone, AI tools, smart shortcuts, weather,
  schedule, insights, connected devices, trending cards, profile settings,
  voice test, conversation clearing and bottom navigation all respond.
- **Hugging Face chat** — the Worker proxies to Hugging Face Inference Providers
  using `deepseek-ai/DeepSeek-V4.1-Flash` by default.
- **ElevenLabs voice** — replies are synthesized with the female Rachel voice
  (`21m00Tcm4TlvDq8ikWAM`) and `eleven_multilingual_v2` by default. The app
  safely falls back to Android TTS if the voice service is unavailable.

## Architecture

```text
Android app
  ├── POST /chat ──> Cloudflare Worker ──> Hugging Face chat completion
  └── POST /tts  ──> Cloudflare Worker ──> ElevenLabs female voice
```

Provider keys are stored only as Cloudflare Worker secrets. They are never
compiled into the APK. The optional `APP_SHARED_SECRET` is sent as the
`X-App-Secret` header and can be enforced by the Worker.

## Configure and deploy the Worker

From the `worker/` directory:

```bash
cd worker
npx wrangler login
npx wrangler secret put HF_TOKEN
npx wrangler secret put ELEVENLABS_API_KEY
npx wrangler secret put APP_SHARED_SECRET
# Optional: choose another ElevenLabs female voice.
npx wrangler secret put ELEVENLABS_VOICE_ID
npx wrangler deploy
```

`HF_TOKEN` needs the **Make calls to Inference Providers** permission. If
`APP_SHARED_SECRET` is not configured, the Worker accepts public requests;
configure it before production use. See `worker/README.md` for the full API and
security details.

## Build the Android app

Android Gradle Plugin 8.2 requires Java 17:

```bash
./gradlew :app:assembleDebug
```

The debug APK is written to:

```text
app/build/outputs/apk/debug/app-debug.apk
```

On an aarch64 host, Google only ships x86_64 `aapt2`. Run
`tools/setup_aapt2_arm64.sh` once if the build reports an AAPT2 startup error.

## Character assets

The character frames are rendered offline from the local PMX model. The model
files are not committed because their usage rules forbid redistribution.

```bash
pip install pillow numpy
python3 tools/render_realistic.py
```

The default output is 900x1350 with 2x supersampling for smooth edges. Set
`MONIKA_SUPERSAMPLE=1` for a faster single-pass render, or
`MONIKA_MODEL=/path/to/model.pmx` to use another model.

Generated frames:

```text
app/src/main/res/drawable-nodpi/monika_neutral.png
app/src/main/res/drawable-nodpi/monika_blink.png
app/src/main/res/drawable-nodpi/monika_smile.png
app/src/main/res/drawable-nodpi/monika_wink.png
app/src/main/res/drawable-nodpi/monika_talk.png
app/src/main/res/drawable-nodpi/monika_happy.png
app/src/main/res/drawable-nodpi/monika_surprise.png
app/src/main/res/drawable-nodpi/monika_listen.png
```

`tools/pmx.py` parses the model, `tools/pmx_pose.py` applies lightweight bone
posing, and `tools/pmx_render.py` performs transparent software rendering.
`tools/render_realistic.py` uses smooth lighting for the shipped frames.
`tools/make_avatar_assets.py` is the older cel-shaded variant. Every frame uses
the same camera and canvas, so expressions do not jitter.

> The artwork is derived from a third-party model with no-redistribution and
> non-commercial terms. **Keep this repository private.**
> See [THIRD_PARTY_ASSETS.md](THIRD_PARTY_ASSETS.md).

## Tests

```bash
cd worker && npm test && npm run check
python3 -m py_compile tools/pmx.py tools/pmx_pose.py tools/pmx_render.py
```
