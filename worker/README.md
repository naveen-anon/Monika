# Monika Worker

A dependency-free Cloudflare Worker backend for the Monika Android app. It proxies chat completions to Hugging Face Inference Providers and speech synthesis to ElevenLabs without exposing provider credentials to clients.

## API

### `GET /health`

Returns Worker status and provider configuration flags. It never returns credential values.

```json
{
  "status": "ok",
  "configured": {
    "huggingFaceToken": true,
    "elevenLabsApiKey": true,
    "appSharedSecret": true
  }
}
```

This endpoint is intentionally public and does not require `X-App-Secret`.

### `POST /chat`

Request:

```json
{
  "message": "Hello, Monika",
  "history": [
    { "role": "user", "content": "Hi" },
    { "role": "assistant", "content": "Hello!" }
  ]
}
```

`history` is optional and accepts at most 20 `user`/`assistant` messages. The current `message` is appended after the supplied history.

Success (`application/json`):

```json
{ "reply": "Hi! How can I help?" }
```

Errors use a stable JSON shape:

```json
{ "error": "message must be a non-empty string.", "code": "invalid_request" }
```

### `POST /tts`

Request:

```json
{ "text": "Hello from Monika" }
```

Success is the MP3 byte stream with `Content-Type: audio/mpeg`. Errors use the same JSON shape as `/chat`.

## Authentication

`/chat` and `/tts` accept an optional shared secret in the `X-App-Secret` request header.

- When `APP_SHARED_SECRET` is configured, clients **must** send the exact value in `X-App-Secret`; missing or incorrect values receive `401 Unauthorized`.
- When `APP_SHARED_SECRET` is not configured (including an empty value), requests are allowed without authentication. This makes a newly deployed Worker publicly callable. Configure the secret before exposing the deployment.
- Secret comparison uses a constant-time-ish comparison over the supplied values.
- Provider responses and credentials are never included in API errors or logs.

## Configuration

| Binding | Required | Default | Purpose |
| --- | --- | --- | --- |
| `GROQ_API_KEY` | For `/chat` | None | Groq API key |
| `GROQ_MODEL` | No | `llama-3.1-8b-instant` | Groq chat model |
| `ELEVENLABS_API_KEY` | For `/tts` | None | ElevenLabs API key |
| `ELEVENLABS_VOICE_ID` | No | `21m00Tcm4TlvDq8ikWAM` (Rachel) | ElevenLabs voice override |
| `ELEVENLABS_MODEL` | No | `eleven_multilingual_v2` | ElevenLabs model override |
| `APP_SHARED_SECRET` | No | None | Optional shared secret for `/chat` and `/tts` |
| `CORS_ALLOWED_ORIGINS` | No | `*` | Comma-separated exact allowed origins |

`CORS_ALLOWED_ORIGINS` accepts exact origins, for example:

```text
https://app.example.com,capacitor://localhost,ionic://localhost,null
```

Use `null` when a browser or WebView sends the literal `null` origin. The default wildcard permits mobile and browser clients but does not enable credentialed CORS. Set an exact allowlist for a public production deployment. `OPTIONS` requests are handled without shared-secret authentication so browser preflights work.

## Limits and behavior

- JSON request bodies are limited to 128 KiB.
- Chat messages are limited to 4,000 characters each, with at most 20 history items and 20,000 total history characters.
- TTS text is limited to 5,000 characters.
- Hugging Face requests time out after 30 seconds; ElevenLabs requests time out after 60 seconds.
- Provider failures return generic errors and never echo upstream response bodies.

## Local development

Node.js 20 or newer is required for the built-in test runner.

```bash
cd worker
cp .dev.vars.example .dev.vars
# Fill .dev.vars with local credentials. Never commit it.
npm test
npm run check
npx wrangler dev
```

## Deploy and configure secrets

Run commands from `worker/` so `wrangler.toml` is selected automatically. Do not put credentials in `wrangler.toml` or commit them to the repository.

```bash
cd worker
npx wrangler login
npx wrangler secret put GROQ_API_KEY
npx wrangler secret put ELEVENLABS_API_KEY
npx wrangler secret put APP_SHARED_SECRET
# Optional: choose another ElevenLabs female voice or Groq model.
npx wrangler secret put ELEVENLABS_VOICE_ID
npx wrangler secret put GROQ_MODEL
npx wrangler deploy
```

`GROQ_API_KEY`, `ELEVENLABS_API_KEY`, and `APP_SHARED_SECRET` should always be stored as encrypted Worker secrets. `ELEVENLABS_VOICE_ID` is not secret, but it is also accepted as a secret binding for convenience. Set other non-secret overrides through Wrangler variables if needed.
