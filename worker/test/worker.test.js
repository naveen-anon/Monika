import assert from "node:assert/strict";
import { afterEach, test } from "node:test";

import worker from "../src/index.js";

const originalFetch = globalThis.fetch;

afterEach(() => {
  globalThis.fetch = originalFetch;
});

function jsonRequest(path, body, headers = {}) {
  return new Request(`https://worker.test${path}`, {
    method: "POST",
    headers: {
      "Content-Type": "application/json",
      ...headers,
    },
    body: JSON.stringify(body),
  });
}

test("POST /chat returns a reply and calls Hugging Face", async () => {
  const calls = [];
  globalThis.fetch = async (url, options) => {
    calls.push({ url, options });
    return new Response(
      JSON.stringify({
        choices: [
          {
            message: {
              role: "assistant",
              content: "Hi! I am here with you.",
            },
          },
        ],
      }),
      {
        status: 200,
        headers: { "Content-Type": "application/json" },
      },
    );
  };

  const response = await worker.fetch(
    jsonRequest("/chat", {
      message: "Hello",
      history: [
        { role: "user", content: "Hi" },
        { role: "assistant", content: "Hello!" },
      ],
    }),
    { HF_TOKEN: "hf_test_token" },
  );

  assert.equal(response.status, 200);
  assert.deepEqual(await response.json(), { reply: "Hi! I am here with you." });
  assert.equal(calls.length, 1);
  assert.equal(
    calls[0].url,
    "https://router.huggingface.co/v1/chat/completions",
  );
  assert.equal(calls[0].options.headers.Authorization, "Bearer hf_test_token");
  assert.ok(calls[0].options.signal instanceof AbortSignal);

  const upstreamBody = JSON.parse(calls[0].options.body);
  assert.equal(upstreamBody.model, "deepseek-ai/DeepSeek-V4.1-Flash");
  assert.equal(upstreamBody.messages[0].role, "system");
  assert.match(upstreamBody.messages[0].content, /female companion/i);
  assert.deepEqual(upstreamBody.messages.slice(1), [
    { role: "user", content: "Hi" },
    { role: "assistant", content: "Hello!" },
    { role: "user", content: "Hello" },
  ]);
});

test("POST /chat returns a generic error for a Hugging Face failure", async () => {
  globalThis.fetch = async () =>
    new Response("hf_test_token was rejected by the provider", { status: 401 });

  const response = await worker.fetch(
    jsonRequest("/chat", { message: "Hello" }),
    { HF_TOKEN: "hf_test_token" },
  );
  const body = await response.json();

  assert.equal(response.status, 502);
  assert.equal(body.error, "Chat service is temporarily unavailable.");
  assert.equal(body.code, "upstream_error");
  assert.doesNotMatch(JSON.stringify(body), /hf_test_token|rejected by/);
});

test("POST /tts returns MP3 bytes and calls ElevenLabs", async () => {
  const calls = [];
  const audio = new Uint8Array([0x49, 0x44, 0x33, 0x04, 0x00, 0x01, 0x02]);
  globalThis.fetch = async (url, options) => {
    calls.push({ url, options });
    return new Response(audio, {
      status: 200,
      headers: { "Content-Type": "audio/mpeg" },
    });
  };

  const response = await worker.fetch(
    jsonRequest("/tts", { text: "Hello from Monika" }),
    { ELEVENLABS_API_KEY: "el_test_key" },
  );

  assert.equal(response.status, 200);
  assert.equal(response.headers.get("Content-Type"), "audio/mpeg");
  assert.equal(
    response.headers.get("Content-Length"),
    String(audio.byteLength),
  );
  assert.deepEqual(new Uint8Array(await response.arrayBuffer()), audio);
  assert.equal(calls.length, 1);
  assert.equal(
    calls[0].url,
    "https://api.elevenlabs.io/v1/text-to-speech/21m00Tcm4TlvDq8ikWAM",
  );
  assert.equal(calls[0].options.headers["xi-api-key"], "el_test_key");
  assert.deepEqual(JSON.parse(calls[0].options.body), {
    text: "Hello from Monika",
    model: "eleven_multilingual_v2",
  });
});

test("a configured shared secret rejects missing and incorrect values", async () => {
  let fetchCalls = 0;
  globalThis.fetch = async () => {
    fetchCalls += 1;
    return new Response(
      JSON.stringify({ choices: [{ message: { content: "Hello" } }] }),
      {
        status: 200,
        headers: { "Content-Type": "application/json" },
      },
    );
  };

  const missing = await worker.fetch(
    jsonRequest("/chat", { message: "Hello" }),
    { HF_TOKEN: "hf_test_token", APP_SHARED_SECRET: "correct-secret" },
  );
  const incorrect = await worker.fetch(
    jsonRequest("/chat", { message: "Hello" }, { "X-App-Secret": "wrong" }),
    { HF_TOKEN: "hf_test_token", APP_SHARED_SECRET: "correct-secret" },
  );

  assert.equal(missing.status, 401);
  assert.equal((await missing.json()).code, "unauthorized");
  assert.equal(incorrect.status, 401);
  assert.equal((await incorrect.json()).code, "unauthorized");
  assert.equal(fetchCalls, 0);
});

test("the shared secret allows exact access and is optional", async () => {
  globalThis.fetch = async () =>
    new Response(
      JSON.stringify({ choices: [{ message: { content: "Hello" } }] }),
      {
        status: 200,
        headers: { "Content-Type": "application/json" },
      },
    );

  const authorized = await worker.fetch(
    jsonRequest(
      "/chat",
      { message: "Hello" },
      { "X-App-Secret": "correct-secret" },
    ),
    { HF_TOKEN: "hf_test_token", APP_SHARED_SECRET: "correct-secret" },
  );
  const unauthenticatedButOpen = await worker.fetch(
    jsonRequest("/chat", { message: "Hello" }),
    { HF_TOKEN: "hf_test_token" },
  );

  assert.equal(authorized.status, 200);
  assert.deepEqual(await authorized.json(), { reply: "Hello" });
  assert.equal(unauthenticatedButOpen.status, 200);
  assert.deepEqual(await unauthenticatedButOpen.json(), { reply: "Hello" });
});

test("GET /health reports configuration without exposing secrets", async () => {
  const response = await worker.fetch(
    new Request("https://worker.test/health"),
    {
      HF_TOKEN: "hf_do_not_expose",
      ELEVENLABS_API_KEY: "el_do_not_expose",
      APP_SHARED_SECRET: "app_do_not_expose",
    },
  );
  const body = await response.json();

  assert.equal(response.status, 200);
  assert.deepEqual(body, {
    status: "ok",
    configured: {
      huggingFaceToken: true,
      elevenLabsApiKey: true,
      appSharedSecret: true,
    },
  });
  assert.doesNotMatch(JSON.stringify(body), /hf_do_not_expose|el_do_not_expose|app_do_not_expose/);
});
